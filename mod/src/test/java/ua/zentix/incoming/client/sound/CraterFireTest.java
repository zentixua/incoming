package ua.zentix.incoming.client.sound;

import ua.zentix.base.api.SiteAir;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.scene.sound.Loudness;
import ua.zentix.scene.sound.PowerMix;
import ua.zentix.scene.sound.Quarters;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.sound.Noise;
import ua.zentix.base.api.sound.Propagation;
import ua.zentix.incoming.sound.Spectra;
import ua.zentix.base.api.sound.Spectrum;
import ua.zentix.incoming.strike.WeaponType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CraterFireTest {
    private static CloudModel model(WeaponType weapon) {
        return new CloudModel(BlastSource.of(weapon, false), SiteAir.STANDARD);
    }

    @Test
    void burningFuelDoesNotFadeOrGoSilentAtTheOldRecordingBoundaries() {
        for (WeaponType weapon : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE}) {
            CloudModel m = model(weapon);
            assertTrue(m.poolSeconds > 30);
            // The old recording faded after 9 s and restarted every 13 s, with weapon-dependent gaps/overlaps.
            for (double t : new double[]{1, 9, 12.9, 13, 13.1, 26, 30}) {
                assertEquals(m.poolWatts, CraterFire.heat(ua.zentix.incoming.client.fx.FuelBurn.at(m.pool, net.minecraft.core.BlockPos.ZERO), t, 0), 1e-6, weapon + " at " + t);
            }
        }
    }

    @Test
    void envelopeArrivesAtSoundSpeedAndEndsWithTheFuel() {
        CloudModel m = model(WeaponType.DRONE);
        double distance = 2 * Noise.SOUND;
        assertEquals(0, CraterFire.heat(ua.zentix.incoming.client.fx.FuelBurn.at(m.pool, net.minecraft.core.BlockPos.ZERO), 1.9, distance));
        assertEquals(m.poolWatts, CraterFire.heat(ua.zentix.incoming.client.fx.FuelBurn.at(m.pool, net.minecraft.core.BlockPos.ZERO), 2.1, distance), 1e-6);
        assertEquals(m.poolWatts / 2, CraterFire.heat(ua.zentix.incoming.client.fx.FuelBurn.at(m.pool, net.minecraft.core.BlockPos.ZERO), 0.9 * m.poolSeconds + 2, distance), 1e-6);
        assertEquals(0, CraterFire.heat(ua.zentix.incoming.client.fx.FuelBurn.at(m.pool, net.minecraft.core.BlockPos.ZERO), m.poolSeconds + 2, distance));
    }

    /** Fire volume {@code watts} W in {@code d} m on an open path at night - as in {@link CraterFire#tick} (without an obstacle). */
    private static float volume(double watts, double d, Sources.Source source) {
        return Sources.volume(source.power(Sources.poolFlame(watts, source.spectrum())), new Vec3(d, 64, 0), new Vec3(0, 65.62, 0), Propagation.Weather.NIGHT);
    }

    /**
     * Fires in the quarters sound as computed, right up to the game's ceiling, and never rest on the file's loudness
     * (Minecraft plays no louder than the file): fire loops are built at the ceiling (review #456, round 5: built by
     * peak −1 dBFS, −21.6 LUFS, they cut 300 fires of 2 MW at 30 m by 5.1 dB). Their real power sums at the ear and
     * maps once ({@link PowerMix}): n fires play as one fire n times as powerful, not n times its game power. Above
     * the ceiling the ceiling holds for all quarters' sum, not for each. On a quarter's axis and between two.
     */
    @Tag("manual")
    @Test
    void summedFiresPlayAsComputedUpToTheCeiling() throws java.io.IOException {
        double file = SoundAssetsTest.loopMean("blast.fire");
        assertEquals(Loudness.CEILING_LUFS, file, 0.3, "fire loops - on the ceiling");
        double one = CraterFire.ear(Sources.BLAST_FIRE, 2e6, new Vec3(30, 64, 0), new Vec3(0, 65.62, 0), Propagation.Weather.NIGHT).level();
        boolean crossed = false;
        // and the count that reaches the ceiling, 1 dB over it
        int top = (int) Math.ceil(Math.pow(10, (Loudness.CEILING_LEVEL + 1 - one) / 10));
        for (int n : new int[]{1, 10, 100, 300, 1000, top}) {
            // as computed: n fires' summed power at the ear, through the law once
            double ear = one + 10 * Math.log10(n);
            double wanted = Loudness.ENGINE_LUFS + Loudness.SLOPE * (ear - Loudness.REF);
            for (double azimuth : new double[]{0, Math.PI / 4}) {
                Quarters q = new Quarters();
                for (int i = 0; i < n; i++) q.add(azimuth, one, 1, 1);
                double power = 0;
                for (int k = 0; k < Quarters.N; k++) power += Math.pow(q.volume(k, Loudness.Law.QUARTER, Spectra.BLAST_FIRE_LUFS), 2);
                // what it sounds like: files with their real average volume at loop volumes
                double played = file + 10 * Math.log10(power);
                if (wanted <= Loudness.CEILING_LUFS) assertEquals(wanted, played, 0.3, n + " fires, azimuth " + azimuth + ": sum below the ceiling - as computed");
                else assertEquals(Loudness.CEILING_LUFS, played, 0.3, n + " fires, azimuth " + azimuth + ": above the ceiling - the sum has a ceiling");
                crossed |= wanted > Loudness.CEILING_LUFS;
            }
            if (n == 300) assertTrue(wanted < Loudness.CEILING_LUFS, "review scene - below the ceiling: " + wanted);
        }
        assertTrue(crossed, "check reaches the ceiling");
    }

    /**
     * A single fire sounds the same with the current files as with the 6763a1c8 file at the same flame law (the law's own
     * change is {@code CraterFireLevelTest}): the files are louder
     *  (on the ceiling), and the volume in the game is the same, at any distance. It sounds like the real average volume of files at the
     *  volume that the client gives; for 6763a1c8 - its spec (spectrum, −21,6 LUFS) and the average of its files according to the measurement
     *  (−21,726, −21,704, −21,718, −21,712 - circle review 5; for power −21,715).
     */
    @Tag("manual")
    @Test
    void aSingleFireSoundsAsWithThe6763a1c8File() throws java.io.IOException {
        Spectrum before = Spectrum.of(-24.1, -6.5, -6.2, -7.6, -6.3, 0.0, -3.8, -18.7);
        Sources.Source then = new Sources.Source(Double.NaN, before, -21.6);
        double file = SoundAssetsTest.loopMean("blast.fire"), fileThen = -21.715;
        for (double watts : new double[]{2e5, 2e6, 2e7}) {
            for (double d : new double[]{5, 15, 40, 100, 300}) {
                double now = file + 20 * Math.log10(volume(watts, d, Sources.BLAST_FIRE));
                double was = fileThen + 20 * Math.log10(volume(watts, d, then));
                assertEquals(was, now, 0.2, watts + " W in " + d + " m: average volume in game, LUFS");
            }
        }
    }

    /**
     * Whether a fire can be heard is determined by the sound at the ear, not the volume of the file (review R11): the real decision to launch
     *  ({@link CraterFire#volume}, then {@link Quarters#plays}) for 0,2, 2 and 20 MW 5 m – 12 km at night the same file
     *  on the ceiling and the same file collected on 8,1 dB quieter; at the same flame law, nowhere is a fire that sounded with the 6763a1c8
     * file (−21,6 LUFS, gated on {@code AUDIBLE}) now silent; the border is where the fire drowns in the background in all octaves.
     */
    @Test
    void audibilityIsAtTheEarNotInTheFile() {
        Sources.Source quiet = new Sources.Source(Double.NaN, Spectra.BLAST_FIRE, Spectra.BLAST_FIRE_LUFS - 8.1);
        Sources.Source then = new Sources.Source(Double.NaN, Spectrum.of(-24.1, -6.5, -6.2, -7.6, -6.3, 0.0, -3.8, -18.7), -21.6);
        Vec3 ear = new Vec3(0, 65.62, 0);
        for (double watts : new double[]{2e5, 2e6, 2e7}) {
            double last = 0, lastThen = 0;
            for (int d = 5; d <= 12000; d += 5) {
                Vec3 at = new Vec3(d, 64, 0);
                boolean now = plays(Sources.BLAST_FIRE, watts, at, ear);
                assertEquals(now, plays(quiet, watts, at, ear), watts + " W in " + d + " m: the file is quieter - the solution is the same");
                boolean wasPlaying = volume(watts, d, then) >= VoiceBudget.AUDIBLE;
                assertTrue(!wasPlaying || now, watts + " W in " + d + " m: with the 6763a1c8 file at the same law it sounded - it still sounds");
                double gain = Sources.gain(Sources.BLAST_FIRE.power(Sources.poolFlame(watts, Spectra.BLAST_FIRE)), at, ear, Propagation.Weather.NIGHT);
                assertEquals(gain > 0, now, watts + " W in " + d + " m: sounds until it drowns in the background");
                if (now) last = d;
                if (wasPlaying) lastThen = d;
            }
            System.out.printf(java.util.Locale.ROOT, "fire %.0f W heard to %.0f m (6763a1c8 file at the same law: %.0f m)%n", watts, last, lastThen);
            assertTrue(last > 300 && last >= lastThen, watts + " W: audible beyond 300 m and no closer than with the 6763a1c8 file");
        }
    }

    /** The decision to start a loop of one fire of {@code watts} at {@code at}: as {@link CraterFire#hear}, then {@link BlastSounds#fireLoops}. */
    private static boolean plays(Sources.Source source, double watts, Vec3 at, Vec3 ear) {
        Sources.Ear e = CraterFire.ear(source, watts, at, ear, Propagation.Weather.NIGHT);
        Quarters q = new Quarters();
        q.add(0, e.level(), Loudness.fade(e.margin()), 1);
        return q.plays(0);
    }

    @Test
    void noFuelOrWaterMeansNoFireSound() {
        CloudModel dry = model(WeaponType.ROCKET);
        CloudModel water = new CloudModel(BlastSource.of(WeaponType.DRONE, false), SiteAir.STANDARD, true);
        for (CloudModel m : new CloudModel[]{dry, water}) {
            assertEquals(0, CraterFire.heat(ua.zentix.incoming.client.fx.FuelBurn.at(m.pool, net.minecraft.core.BlockPos.ZERO), 1, 0));
            assertEquals(0, CraterFire.heat(ua.zentix.incoming.client.fx.FuelBurn.at(m.pool, net.minecraft.core.BlockPos.ZERO), 30, 0));
        }
    }
}
