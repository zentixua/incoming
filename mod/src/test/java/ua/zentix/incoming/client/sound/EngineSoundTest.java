package ua.zentix.incoming.client.sound;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.scene.sound.Loudness;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.ClientWeaponSpec;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.guidance.Ballistics;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.sound.Noise;
import ua.zentix.base.api.sound.Propagation;
import ua.zentix.incoming.strike.Hearing;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Layers of sound along the entire path of the projectile: volume - from the sound power and path, tone - from revolutions and Doppler. */
class EngineSoundTest {
    private static final UUID ID = UUID.randomUUID();
    private static final Vec3 EAR = Vec3.ZERO;
    private static final Propagation.Weather NIGHT = Propagation.Weather.NIGHT;
    /** Marching speed of the rocket, blocks/tick. */
    private static final double V = WeaponSpec.MISSILE.airframe().cruiseSpeed();
    private static final EngineSound.Layer[] MISSILE = {EngineSound.Layer.MISSILE_FRONT, EngineSound.Layer.MISSILE_REAR,
            EngineSound.Layer.MISSILE_DIVE, EngineSound.Layer.MISSILE_FAR, EngineSound.Layer.MISSILE_WHISTLE};

    /** Projectile weapon {@code w} with {@code from} blocks directly at the listener at a height of {@code y}, {@code ticks} tick, packets once in {@code every}. */
    private static FlightTrack straight(WeaponType w, double from, double y, double v, FlightPhase ph, Vec3 aim, int ticks, int every) {
        FlightTrack t = new FlightTrack(ID, w, false);
        for (int k = 0; k <= ticks; k += every) {
            t.record(k, new S2C.FarFlight(ID, w.id(), false, false, true, new Vec3(from - v * k, y, 0), new Vec3(-v, 0, 0), 90, 0, 0,
                    ph.ordinal(), 200 + k, aim));
        }
        return t;
    }

    private static FlightTrack missile(double from, Vec3 aim, int ticks) {
        return straight(WeaponType.MISSILE, from, 12, V, FlightPhase.CRUISE, aim, ticks, 1);
    }

    private static Emission heard(FlightTrack t, double now, Vec3 ear) {
        double te = Acoustics.emissionTime(t, now, ear.x, ear.y, ear.z);
        return Double.isNaN(te) || !t.covers(te) ? null : Emission.at(t, te, ear, false, NIGHT);
    }

    /** {@code e} without the convective factor: what the layers' handoffs alone do to the sum. */
    private static Emission still(Emission e) {
        return new Emission(e.time(), e.x(), e.y(), e.z(), e.distance(), e.nx(), e.ny(), e.nz(), e.velocity(), e.radial(), e.doppler(),
                e.phase(), e.phaseAge(), e.height(), e.weather(), e.onboard(), 0, new Emission.Heard[Noise.Part.values().length]);
    }

    private static double gain(EngineSound.Layer layer, FlightTrack t, double now, Vec3 ear) {
        Emission e = heard(t, now, ear);
        return e == null ? 0 : layer.tone(t, e).gain();
    }

    /** The volume of the rocket motor - all its records together (by power). */
    private static double engine(FlightTrack t, double now, Vec3 ear) {
        double g = 0;
        for (EngineSound.Layer l : MISSILE) g += Math.pow(gain(l, t, now, ear), 2);
        return Math.sqrt(g);
    }

    /**
     * The turbofan spools between the RPM each phase asks for (cruise throttled to the speed flown, pop-up at full
     * power, dive): a phase change never steps the engine's pitch or level from one tick to the next, the RPM still
     * reaches full power during the pop-up and settles back in the dive.
     */
    @Test
    void missileEngineSpoolsBetweenPhases() {
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        Noise.Engine engine = WeaponSpec.MISSILE.airframe().noise().engine();
        FlightPhase[] phases = {FlightPhase.CRUISE, FlightPhase.POP_UP, FlightPhase.TERMINAL};
        int[] lengths = {200, 80, 80};
        int tick = 0;
        for (int p = 0; p < phases.length; p++) {
            double v = phases[p] == FlightPhase.TERMINAL ? WeaponSpec.MISSILE.airframe().diveSpeed() : V;
            for (int age = 0; age < lengths[p]; age++, tick++) {
                t.record(tick, new S2C.FarFlight(ID, WeaponType.MISSILE.id(), false, false, true, new Vec3(-v * tick, 30, 0), new Vec3(v, 0, 0), 90, 0, 0,
                        phases[p].ordinal(), age, Vec3.ZERO));
            }
        }
        double prev = EngineSound.spooled(t, engine, 150), most = 0, top = 0;
        for (int k = 151; k < tick; k++) {
            double n = EngineSound.spooled(t, engine, k);
            most = Math.max(most, Math.abs(n - prev) / prev);
            if (k < 280) top = Math.max(top, n);
            prev = n;
        }
        // a quarter-spool time constant: at most ~8 % RPM (1 semitone, ~1 dB) in one tick
        assertTrue(most < 0.08, "RPM stepped by " + most + " in one tick");
        assertTrue(top > 0.95, "pop-up reached only " + top + " of full RPM");
        double settled = EngineSound.spooled(t, engine, tick - 1), asked = engine.revs(FlightPhase.TERMINAL, 79, WeaponSpec.MISSILE.airframe().diveSpeed());
        assertEquals(asked, settled, 0.02, "dive RPM");
    }

    /** At booster separation the turbofan starts at idle, as asked: the booster phases (engine not yet running) are no history to lag behind. */
    @Test
    void missileEngineStartsAtIdleAfterBooster() {
        FlightTrack t = new FlightTrack(ID, WeaponType.MISSILE, false);
        Noise.Engine engine = WeaponSpec.MISSILE.airframe().noise().engine();
        for (int k = 0; k < 60; k++) {
            FlightPhase ph = k < 40 ? FlightPhase.BOOST : FlightPhase.CLIMB;
            t.record(k, new S2C.FarFlight(ID, WeaponType.MISSILE.id(), false, false, true, new Vec3(-4 * k, 30, 0), new Vec3(4, 0, 0), 90, 0, 0,
                    ph.ordinal(), k < 40 ? k : k - 40, Vec3.ZERO));
        }
        assertEquals(engine.revs(FlightPhase.CLIMB, 0, 4), EngineSound.spooled(t, engine, 40), 1e-9, "RPM at separation");
    }

    /** Golden values from main 55bf4e8aa, before client constants moved into the spec (CL6). */
    @Test
    void clientProfilesKeepMainValues() {
        record Expected(WeaponType weapon, BlastSource.Explosive explosive, double pitch, double ceiling) {}
        var expected = java.util.List.of(
                new Expected(WeaponType.DRONE, BlastSource.Explosive.TNT, 1, -13.5),
                new Expected(WeaponType.MISSILE, BlastSource.Explosive.RDX, 0.9, -13.5),
                new Expected(WeaponType.BUNKER, BlastSource.Explosive.TNT, 1, -13.5),
                new Expected(WeaponType.NUKE, BlastSource.Explosive.TNT, 0.7, -19),
                new Expected(WeaponType.ROCKET, BlastSource.Explosive.TNT, 1.3, -13.5),
                new Expected(WeaponType.LOITER, BlastSource.Explosive.TNT, 1, -13.5),
                new Expected(WeaponType.SHAHED_238, BlastSource.Explosive.TNT, 1, -13.5),
                new Expected(WeaponType.KH_101, BlastSource.Explosive.RDX, 1, -13.5));
        assertEquals(WeaponType.values().length, expected.size());
        for (Expected row : expected) {
            var spec = ClientWeaponSpec.of(row.weapon());
            assertEquals(row.explosive(), spec.explosive(), row.weapon().name());
            assertEquals(row.explosive(), BlastSource.of(row.weapon(), false).explosive());
            assertEquals(row.pitch(), spec.booster().pitch());
            assertEquals(row.ceiling(), spec.loudness().ceilingLufs());
            for (boolean bomber : new boolean[]{false, true}) {
                var track = new FlightTrack(ID, row.weapon(), bomber);
                assertEquals(spec.loudness(), EngineSound.law(track));
                if (EngineSound.noise(track).motor() == null) continue;
                for (double doppler : new double[]{0.5, 1, 2}) {
                    var emission = new Emission(0, 20, 3, 0, 20, -1, 0, 0, Vec3.ZERO,
                            0, doppler, FlightPhase.BOOST.ordinal(), 1, 3, NIGHT, false, 0,
                            new Emission.Heard[Noise.Part.values().length]);
                    var tone = EngineSound.Layer.BOOSTER.tone(track, emission);
                    assertTrue(tone.gain() > 0, row.weapon().name());
                    assertEquals(Math.max(0.5, Math.min(2, doppler * row.pitch())), tone.pitch());
                }
            }
        }
        assertEquals(BlastSource.Explosive.TNT, BlastSource.air(10).explosive());
        assertEquals(BlastSource.Explosive.TNT, BlastSource.buried(40, 64).explosive());
    }

    @Test
    void missileWhistleWarnsFromWhereItBecomesAudible() {
        // path through packets (once per 2 tick), like a rocket outside the world, from the edge of audibility at night to the listener at the target: whistle
        //  can be heard before the rocket arrives at d (1/v − 1/c), and path history does not lose the audible point
        Noise noise = WeaponSpec.MISSILE.airframe().noise();
        double from = Math.min(Hearing.range(noise, FlightPhase.CRUISE, 200, V, false, 12, NIGHT), 5000);
        int arrival = (int) (from / V);
        FlightTrack t = straight(WeaponType.MISSILE, from, 12, V, FlightPhase.CRUISE, EAR, arrival, 2);
        int first = -1;
        double firstDistance = 0;
        for (int k = 0; k <= arrival && first < 0; k++) {
            Emission e = heard(t, k, EAR);
            if (e != null && EngineSound.Layer.MISSILE_WHISTLE.tone(t, e).gain() >= VoiceBudget.AUDIBLE) {
                first = k;
                firstDistance = e.distance();
            }
        }
        assertTrue(first >= 0, "there was no whistle");
        assertTrue(firstDistance > 0.6 * from, "whistle can be heard from " + Math.round(firstDistance) + " blocks, audibility - up to " + Math.round(from));
        double lead = firstDistance * (1 / V - 1 / Acoustics.SPEED);
        assertTrue(arrival - first >= 0.9 * lead, "whistle for " + (arrival - first) + " tick until the rocket arrives, waiting ~" + Math.round(lead));
        // closer - louder (closer to the howl of a fan - the recording is closer to the front)
        assertTrue(engine(t, arrival - 30, EAR) > engine(t, first + 30, EAR));
    }

    @Test
    void missileEngineDoesNotDipOnPassOrLayerHandoff() {
        // the rocket passes in 12 blocks overhead and goes further: the power of the motor (all its layers are different records,
        //  add up in terms of power) on approach only grows, then only falls - without falling overhead and replacing
        //  near records with distant ones, in front with rear ones
        FlightTrack t = missile(1200, new Vec3(-3000, 0, 0), 600);
        double prev = -1;
        boolean prevApproaching = true;
        int passed = 0;
        for (double now = 5; now <= 600; now += 0.5) {
            Emission e = heard(t, now, EAR);
            if (e == null) continue;
            // the convective factor peaks the approach before overhead by itself (missileApproachBuildsUp): without it
            e = still(e);
            double power = 0;
            for (EngineSound.Layer l : MISSILE) power += Math.pow(l.tone(t, e).gain(), 2);
            if (prev >= 0 && e.approaching() == prevApproaching) {
                String at = "tick " + now + ", " + Math.round(e.distance()) + " blocks, " + (e.approaching() ? "approach" : "following");
                if (e.approaching()) assertTrue(power >= prev * (1 - 1e-9), at + ": quieter than tick before: " + prev + " → " + power);
                else assertTrue(power <= prev * (1 + 1e-9), at + ": louder than tick before: " + prev + " → " + power);
            }
            if (!e.approaching()) passed++;
            prev = power;
            prevApproaching = e.approaching();
        }
        assertTrue(passed > 40, "the rocket went behind the listener: sample following " + passed);
    }

    /**
     * A moving source radiates more power forward ({@link Noise#convective}): the cruise missile's engine heard head-on
     * at its game speed is 5.2 dB louder at the ear than the same engine heard square to its path, receding 3.3 dB
     * quieter; the ICBM keeps the nuclear strike's sound without it.
     */
    @Test
    void approachingEngineIsLouderAhead() {
        FlightTrack t = missile(1200, new Vec3(-3000, 0, 0), 600);
        Emission e = null;
        for (double now = 5; e == null && now < 600; now += 0.5) e = heard(t, now, EAR);
        assertTrue(e != null && e.approaching() && e.radial() > 0.9 * e.velocity().length(), "head-on approach: " + e);
        double v = WeaponType.MISSILE.spec().airframe().cruiseSpeed();
        assertEquals(5.2, Noise.convective(v, v), 0.1, "head-on, Mach " + v * 20 / Noise.SOUND);
        assertEquals(-3.3, Noise.convective(-v, v), 0.1, "receding");
        assertEquals(0, Noise.convective(0, v), 1e-12, "square to the path: as measured");
        assertEquals(Noise.convective(e.radial(), e.velocity().length()), e.moving(), 1e-9);
        assertTrue(e.moving() > 1, "the track's head-on approach is louder: " + e.moving());
        FlightTrack nuke = straight(WeaponType.NUKE, 1200, 12, V, FlightPhase.CRUISE, new Vec3(-3000, 0, 0), 600, 1);
        Emission n = null;
        for (double now = 5; n == null && now < 600; now += 0.5) n = heard(nuke, now, EAR);
        assertTrue(n != null && n.approaching());
        assertEquals(0, n.moving(), 1e-12, "ICBM: no convective factor");
    }

    @Test
    void layersOfOneEngineShareItsPower() {
        // shahed's near and far recordings together sound like one motor: the sum of the powers equals the volume level at the ear
        FlightTrack t = straight(WeaponType.DRONE, 1500, 45, 2.1, FlightPhase.CRUISE, new Vec3(-2000, 0, 0), 700, 1);
        for (int now = 100; now <= 700; now += 10) {
            Emission e = heard(t, now, EAR);
            if (e == null) continue;
            double near = EngineSound.Layer.DRONE_NEAR.tone(t, e).gain(), far = EngineSound.Layer.DRONE_FAR.tone(t, e).gain();
            Emission.Heard h = e.heard(EngineSound.noise(t), Noise.Part.ENGINE, false);
            assertEquals(Loudness.gain(h.level(), h.margin()), Math.sqrt(near * near + far * far), 1e-9, "tick " + now);
        }
    }

    @Test
    void shareKeepsPowerOfTwoLayers() {
        for (double w = 0; w <= 1; w += 0.05) {
            double a = EngineSound.share(w), b = EngineSound.share(1 - w);
            assertEquals(1, a * a + b * b, 1e-12);
        }
    }

    @Test
    void propellerToneFollowsAirspeed() {
        // fixed pitch propeller: speed - according to speed (step is the same), not lower than the speed in place and not higher than the limit
        Noise.Propeller p = (Noise.Propeller) WeaponSpec.DRONE.airframe().noise().engine();
        assertEquals(p.idle(), p.revs(FlightPhase.READY, 0, 0), 1e-12);
        double cruise = WeaponSpec.DRONE.airframe().cruiseSpeed();
        assertEquals(cruise * 20 / p.speed(), p.revs(FlightPhase.CRUISE, 0, cruise), 1e-12);
        assertEquals(p.limit(), p.revs(FlightPhase.TERMINAL, 0, 100), 1e-12);
        // power ∝ n³: 10% more rpm - 1,24 dB louder
        assertEquals(30 * Math.log10(1.1), p.power(FlightPhase.CRUISE, 0, 1.1 * p.speed() / 20) - p.power(FlightPhase.CRUISE, 0, p.speed() / 20), 1e-9);
    }

    @Test
    void rocketHowlsWhereverItIsAboveTheBackground() {
        // mLRS projectile on 1200 blocks (top of the arc ~360 blocks): after burnout, the howl is heard everywhere where the flow around the background is louder than the
        //  background with a margin, and beyond the edge of audibility there is silence
        double range = 1200;
        int ticks = Ballistics.ticksFor(Vec3.ZERO, new Vec3(range, 0, 0), 50, 50);
        Vec3 v0 = Ballistics.launchVelocity(Vec3.ZERO, new Vec3(range, 0, 0), ticks);
        FlightTrack t = new FlightTrack(ID, WeaponType.ROCKET, false);
        for (int k = 0; k <= ticks; k++) {
            Vec3 p = Ballistics.at(Vec3.ZERO, v0, k), v = Ballistics.at(Vec3.ZERO, v0, k + 1).subtract(p);
            FlightPhase ph = k < 40 ? FlightPhase.BOOST : v.y < 0 ? FlightPhase.TERMINAL : FlightPhase.CRUISE;
            t.record(k, new S2C.FarFlight(ID, WeaponType.ROCKET.id(), false, false, true, p, v, 90, 0, 0, ph.ordinal(), k, new Vec3(range, 0, 0)));
        }
        int heard = 0, silent = 0;
        for (double x : new double[] {-10, range / 4, range / 2, range + 5}) {
            Vec3 ear = new Vec3(x, 2, 0);
            for (int now = 0; now <= ticks + 100; now += 5) {
                Emission e = heard(t, now, ear);
                if (e == null || e.time() < 42 || e.time() > ticks) continue;
                Emission.Heard h = e.heard(EngineSound.noise(t), Noise.Part.BODY, false);
                double gain = EngineSound.Layer.ROCKET_AIR.tone(t, e).gain();
                // flow direction - up to −5,2 dB following
                if (h.margin() > Propagation.FADE + 5.3) {
                    assertTrue(gain > 0, "listener " + x + ", tick " + now + ": in " + Math.round(e.distance()) + " blocks howl " + gain);
                    heard++;
                } else if (h.margin() <= 0) {
                    assertEquals(0, gain, 0, "out of earshot");
                    silent++;
                }
            }
        }
        assertTrue(heard > 5 && silent > 5, "audible sample: " + heard + ", beyond the edge - " + silent);
    }

    @Test
    void whistleFadesThroughThePassInsteadOfCuttingOff() {
        // the rocket passes in 60 blocks from the side: the howl of the fan, which carries forward, subsides over the flight, and does not break off
        Vec3 ear = new Vec3(0, 12, 60);
        FlightTrack t = missile(600, new Vec3(-700, 0, 0), 300);
        double prev = -1, peak = 0, worst = 0;
        for (double now = 40; now <= 220; now += 1) {
            double g = 0;
            Emission e = heard(t, now, ear);
            if (e != null) for (EngineSound.Layer l : MISSILE) g += Math.pow(l.tone(t, e).gain(), 2);
            g = Math.sqrt(g);
            if (prev >= 0) worst = Math.max(worst, Math.abs(g - prev));
            peak = Math.max(peak, g);
            prev = g;
        }
        assertTrue(peak > 0.05, "rocket in flight " + peak);
        assertTrue(worst < 0.15 * peak, "volume jump per tick " + worst + " at peak " + peak);
    }

    @Test
    void supersonicRoundCracksBeforeItIsHeard() {
        // a projectile at 1,4 M (synthetic speed: there is no supersonic in the current flight) passes in 100 blocks above the
        //  listener: until the Mach cone reaches, it is not audible at all; at tick, when he reaches it, there is a N wave, and only with it
        //  the howl begins
        double v = 1.4 * Acoustics.SPEED;
        FlightTrack t = straight(WeaponType.ROCKET, 3000, 100, v, FlightPhase.TERMINAL, new Vec3(-5000, 0, 0), 300, 1);
        double[] roots = new double[1];
        boolean reached = false;
        int boomAt = -1;
        for (int now = 0; now <= 300; now++) {
            boolean r = Acoustics.emissions(t, now, 0, 0, 0, roots) > 0;
            if (!r) assertEquals(0, gain(EngineSound.Layer.ROCKET_AIR, t, now, EAR), 0, "tick " + now + ": howl before the cone arrives");
            if (r && !reached) {
                Booms.Crack c = Booms.crack(t, roots[0], EAR, NIGHT);
                assertNotNull(c, "the cone arrived without the N wave");
                assertTrue(c.wave().pressure() > 50 && c.volume() > 0, "wave " + c.wave() + ", volume " + c.volume());
                boomAt = now;
            }
            reached |= r;
        }
        // beyond the last entry the path will only reach the speed - there is no cotton there
        assertNull(Booms.crack(t, t.lastTick() + 1, EAR, NIGHT));
        // the cone catches up with the ear when the projectile passes h·√(M² − 1) behind it
        double overhead = 3000 / v, expected = overhead + 100 * Math.sqrt(1.4 * 1.4 - 1) / v;
        assertEquals(expected, boomAt, 1.5, "N-wave on tick");
        // subsonic projectile does not pop
        FlightTrack slow = straight(WeaponType.ROCKET, 600, 100, 4, FlightPhase.TERMINAL, new Vec3(-5000, 0, 0), 300, 1);
        for (int now = 0; now <= 300; now++) {
            if (Acoustics.emissions(slow, now, 0, 0, 0, roots) > 0) {
                assertNull(Booms.crack(slow, roots[0], EAR, NIGHT));
                break;
            }
        }
    }
}
