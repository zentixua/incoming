package ua.zentix.incoming.client.sound;

import ua.zentix.blast.client.BlastMix;
import org.junit.jupiter.api.Test;
import ua.zentix.scene.sound.Loudness;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.sound.Noise;
import ua.zentix.base.api.sound.Propagation;
import ua.zentix.incoming.sound.Spectra;
import ua.zentix.base.api.sound.Spectrum;
import ua.zentix.incoming.strike.WeaponType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Loudness measure: the same as in the sound assembly; the volume grows with the level from the ear to the ceiling - a nearby explosion from 1 psi -
 *  and not a single sound rests on the volume of its file before (3.5.0: motor files on the measure, and the impact of igniting a rocket
 *  closer ~ 45 m to launcher, the roar of the accelerator closer ~20 m sounded the same).
 */
class LoudnessTest {
    private static final double[] BIG = {200};

    @Test
    void numbersAreTheBuildScriptOnes() throws IOException {
        String script = Files.readString(Path.of(System.getProperty("user.dir")).getParent().resolve("tools/build_sounds.py"));
        assertEquals(constant(script, "ENGINE_LUFS"), Loudness.ENGINE_LUFS, 1e-9);
        assertEquals(constant(script, "MOTOR_LUFS"), Loudness.MOTOR_LUFS, 1e-9);
        Matcher m = Pattern.compile("(?m)^ROCKET_LAUNCH_LUFS = MOTOR_LUFS - ([\\d.]+)").matcher(script);
        assertTrue(m.find(), "ROCKET_LAUNCH_LUFS to build_sounds.py");
        assertEquals(Loudness.MOTOR_LUFS - Double.parseDouble(m.group(1)), EngineSound.ROCKET_LAUNCH_LUFS, 1e-9);
        // the ceiling of the mix: a close explosion with 1 psi
        Matcher near = Pattern.compile("(?m)^NEAR_LUFS, MID_LUFS, FAR_LUFS, SUB_DB = (-[\\d.]+), (-[\\d.]+), (-[\\d.]+)").matcher(script);
        assertTrue(near.find(), "NEAR_LUFS in build_sounds.py");
        double[] views = {BlastMix.NEAR_LUFS, BlastMix.MID_LUFS, BlastMix.FAR_LUFS};
        for (int i = 0; i < views.length; i++) assertEquals(Double.parseDouble(near.group(i + 1)), views[i], 1e-9);
        assertEquals(BlastMix.NEAR_LUFS, Loudness.BLAST_LUFS, 1e-9);
    }

    private static double constant(String script, String name) {
        Matcher m = Pattern.compile("(?m)^" + name + " = (-?[\\d.]+)").matcher(script);
        assertTrue(m.find(), name + " in build_sounds.py");
        return Double.parseDouble(m.group(1));
    }

    /** A sound of the world 4 dB louder at the ear is 4·SLOPE dB (≈ 1) louder in the game, and so on all the way to the ceiling; on the ceiling is the entire file. */
    @Test
    void motorsGrowUpToTheCeiling() {
        double prev = 0;
        for (double level = Propagation.NIGHT; level <= Loudness.CEILING_LEVEL; level += 4) {
            double v = Loudness.motor(Loudness.gain(level, BIG[0]));
            assertTrue(v > prev, level + " dBA: " + v + " no louder " + prev);
            if (prev > 0) assertEquals(4 * Loudness.SLOPE, 20 * Math.log10(v / prev), 1e-4, level + " dBA");
            prev = v;
        }
        assertEquals(1, Loudness.motor(Loudness.gain(Loudness.CEILING_LEVEL, BIG[0])), 1e-6);
        assertEquals(1, Loudness.motor(Loudness.gain(Loudness.CEILING_LEVEL + 30, BIG[0])), 1e-6);
        assertEquals(Loudness.ENGINE_LUFS, Loudness.MOTOR_LUFS + 20 * Math.log10(Loudness.motor(Loudness.gain(Loudness.REF, BIG[0]))),
                1e-5, "on REF - measure");
    }

    /** An engine is louder in the game with every decibel at the ear, up to the ceiling: over its file by {@link Loudness#LIFT}. */
    @Test
    void enginesGrowUpToTheirCeiling() {
        double prev = 0;
        for (double level = Propagation.NIGHT; level <= Loudness.CEILING_LEVEL; level++) {
            double v = Loudness.motor(Loudness.Law.FLIGHT.gain(level, BIG[0]));
            assertTrue(v > prev, level + " dBA: " + v + " no louder than " + prev);
            prev = v;
        }
        assertEquals(Loudness.LIFT, prev, 1e-6);
        assertEquals(Loudness.NEAR_LUFS, Loudness.ENGINE_LUFS + 20 * Math.log10(Loudness.Law.FLIGHT.map(Loudness.NEAR_LEVEL)), 1e-9);
    }

    /** A mono file plays so much lower at the speakers when its source is before the listener, dB (measured, OpenAL Soft in stereo). */
    private static final double AT_THE_SPEAKERS = -1.5;

    private static double passing(WeaponType w, double metres) {
        var a = w.spec().airframe();
        double[] bands = new double[Propagation.BANDS];
        double level = a.noise().hear(FlightPhase.CRUISE, 200, a.cruiseSpeed(), false,
                new Propagation.Path(metres, 30, Propagation.EAR, Propagation.MEADOW, Propagation.Weather.NOON), bands);
        return Loudness.ENGINE_LUFS + 20 * Math.log10(Loudness.Law.FLIGHT.gain(level, Propagation.margin(bands, Propagation.Weather.NOON))) + AT_THE_SPEAKERS;
    }

    /**
     * What flies by near stands over the ordinary sounds of the game as they were measured at its output (Artem, 29.12.2026: far too quiet beside the rest of
     * the game): at 50 m over a creeper's fuse, a zombie, a blow and a cow at arm's length, at 100 m still over the cow and the fuse. With {@link Loudness.Law#QUARTER} a
     * Shahed-136 at 50 m played at −29.5 LUFS, under every one of them.
     */
    @Test
    void nearEnginesStandOverTheGame() {
        for (WeaponType w : List.of(WeaponType.DRONE, WeaponType.SHAHED_238, WeaponType.MISSILE, WeaponType.KH_101)) {
            double near = passing(w, 50), far = passing(w, 100), farther = passing(w, 200);
            assertTrue(near >= Math.max(Loudness.GAME_ZOMBIE_LUFS, Loudness.GAME_HURT_LUFS) + 1, w + " at 50 m: " + near + " LUFS");
            assertTrue(far >= Math.max(Loudness.GAME_COW_LUFS, Loudness.GAME_FUSE_LUFS), w + " at 100 m: " + far + " LUFS");
            assertTrue(near > far + 1.5 && far > farther + 1.5, w + ": quieter with distance " + near + ", " + far + ", " + farther);
        }
    }

    /** A blast at the ceiling plays over the game's own TNT five blocks off, whose file stands at −10 LUFS; its files hold it ({@code SoundAssetsTest}). */
    @Test
    void nearBlastStandsOverTheGamesOwn() {
        double wide = -0.5; // both ears alike ({@link Loud#WIDE}), measured
        double blast = Loudness.BLAST_LUFS + Loudness.LIFT_DB + wide;
        assertTrue(blast >= Loudness.GAME_TNT_LUFS + 2.5, blast + " LUFS");
    }

    /**
     * The impact of the rocket accelerator ignition is louder than {@link Loudness#REF} for tens of meters around (solid propellant rocket motor according to NASA SP-8072) - that
     *  is the very case that rested on the file: in 5 m it sounds louder than in 15 m, and in 15 m it is louder than in 25 m.
     */
    @Test
    void missileLaunchIsLouderUpClose() {
        Noise.Rocket motor = WeaponType.MISSILE.spec().airframe().noise().motor();
        double lw = motor.power(FlightPhase.BOOST, 0);
        double v5 = launchVolume(lw, 5), v15 = launchVolume(lw, 15), v25 = launchVolume(lw, 25);
        assertTrue(Loudness.Law.ROCKET.gain(level(lw, Spectra.LAUNCH_BOOSTER, 25), BIG[0]) > 1, "in 25 m - louder than measurements");
        // and a launch beyond the hill stays there: by the law of engines it played at 400 m as loud as at the launcher
        assertTrue(20 * Math.log10(v25 / launchVolume(lw, 400)) > 5, "far launch");
        assertTrue(v5 > v15 && v15 > v25, "in 5 m " + v5 + ", in 15 m " + v15 + ", in 25 m " + v25);
    }

    private static double launchVolume(double lw, double d) {
        return Loudness.motor(Loudness.Law.ROCKET.gain(level(lw, Spectra.LAUNCH_BOOSTER, d), BIG[0]));
    }

    private static double level(double lw, Spectrum spectrum, double d) {
        double[] bands = new double[Propagation.BANDS];
        return Propagation.level(lw, spectrum, Propagation.Path.over(d, 2, Propagation.Weather.NIGHT), bands);
    }

    /**
     * The clap of the accelerator compartment and the catapult are assembled on the measure ({@link Loudness#ENGINE_LUFS}): louder than {@link Loudness#REF}
     *  they do not exist in a meter - otherwise their file would cut off the volume.
     */
    @Test
    void quietLaunchCuesNeverReachTheirFile() {
        double sep = WeaponType.MISSILE.spec().airframe().noise().separation() - Spectra.BOOSTER_SEPARATE.aWeighting();
        double cat = WeaponType.LOITER.spec().airframe().noise().catapult() - Spectra.LOITER_LAUNCH.aWeighting();
        assertTrue(level(sep, Spectra.BOOSTER_SEPARATE, 2) < Loudness.REF, "separation in 2 m (it pops in flight)");
        assertTrue(level(cat, Spectra.LOITER_LAUNCH, 1) < Loudness.REF, "catapult in 1 m");
    }

    /**
     * The sounds of the world according to the law of the source: the file is not quieter than how loud the source sounds a meter away (or the ceiling, if that
     *  is lower) - otherwise everything closer would sound the same.
     */
    @Test
    void sourceFilesHoldTheirLoudestLevel() {
        for (Sources.Source s : List.of(Sources.SIREN, Sources.GRID_FAIL, Sources.GRID_SPARK, Sources.GRID_HUM,
                Sources.GRID_POWER_DOWN, Sources.GRID_POWER_UP)) {
            double l = level(s.lwA() - s.spectrum().aWeighting(), s.spectrum(), 1);
            double want = Math.min(s.law().ceilingLufs(), Loudness.ENGINE_LUFS + s.law().slope * (l - s.law().ref));
            assertTrue(s.fileLufs() >= want - 0.05, s + ": file " + s.fileLufs() + " LUFS, and in the meter you need " + want);
        }
        assertEquals(1, Loudness.fileGain(Loudness.ENGINE_LUFS), 1e-12);
    }

    /**
     * A Shahed-136 or a cruise missile flying past 80 m away at its game cruise speed (Artem's report 10.12: nearly
     * silent at 80 m outdoors) stands over the daytime ambience the player hears by at least the law's share of its
     * real margin over the daytime background: a sound 37 dB over the background outside plays 9 dB over the
     * ambience in game. A law that played both at the ambience itself (−43.5 and −42 LUFS) fails this.
     */
    @Test
    void passingEnginesPlayOverTheAmbience() {
        for (WeaponType w : List.of(WeaponType.DRONE, WeaponType.MISSILE)) {
            var a = w.spec().airframe();
            double[] bands = new double[Propagation.BANDS];
            double level = a.noise().hear(FlightPhase.CRUISE, 200, a.cruiseSpeed(), false,
                    new Propagation.Path(80, Math.min(80, a.cruiseHeight()), Propagation.EAR, Propagation.MEADOW, Propagation.Weather.NOON), bands);
            double lufs = Loudness.ENGINE_LUFS + 20 * Math.log10(Loudness.Law.FLIGHT.gain(level, Propagation.margin(bands, Propagation.Weather.NOON)));
            double over = Loudness.SLOPE * (level - Propagation.DAY);
            assertTrue(over > 6, w + ": a clear margin outside");
            assertTrue(lufs - Loudness.AMBIENCE_DAY_LUFS >= over, w + " at 80 m: " + level + " dBA at the ear plays " + lufs
                    + " LUFS, ambience " + Loudness.AMBIENCE_DAY_LUFS + ", wanted at least " + over + " dB over it");
        }
    }

    /**
     * The nuclear strike's sounds keep the law they were accepted with ({@code docs/DESIGN-nuke.md}): half the
     * decibels, 126.04 dBA at the reference −19 LUFS, ceiling −19 LUFS, its world sounds and the ICBM under it.
     */
    @Test
    void nuclearLawKeepsItsNumbers() {
        for (Sources.Source s : List.of(Sources.NUKE_ALARM, Sources.NUKE_COLLAPSE, Sources.RUIN_DEBRIS, Sources.NUKE_LAUNCH,
                Sources.RUIN_GLASS, Sources.RUIN_CLATTER, Sources.NUKE_FIRE)) {
            assertEquals(Loudness.Law.HALF, s.law(), s.toString());
        }
        assertEquals(Loudness.Law.HALF, ua.zentix.incoming.client.ClientWeaponSpec.of(WeaponType.NUKE).loudness());
        assertEquals(-19, Loudness.Law.HALF.ceilingLufs(), 1e-12);
        for (double level = 100; level < 180; level += 5) {
            double fixed = Math.min(1, Math.pow(10, (level - 126.0412) / 40));
            assertEquals(fixed, Loudness.Law.HALF.gain(level, BIG[0]), 1e-5, level + " dBA");
            assertEquals(Math.min(1, fixed * Loudness.fileGain(Spectra.NUKE_LAUNCH_LUFS)),
                    Loudness.volume(Loudness.Law.HALF.gain(level, BIG[0]), Spectra.NUKE_LAUNCH_LUFS), 1e-5);
        }
    }
}
