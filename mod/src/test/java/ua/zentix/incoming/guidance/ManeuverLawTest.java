package ua.zentix.incoming.guidance;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponSpec;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shared manoeuvre law ({@link FlightController}, {@link WeaponSpec.Envelope}) as flown by the real autopilots
 * over flat ground and a hilly heightfield with forest canopy and town blocks, with the step of
 * {@code StrikeProjectile.advance} ({@link AutopilotPropertiesTest.Model}). Acceleration from the change of the
 * velocity direction between ticks: a = v·Δθ (blocks/tick², g = {@link Ballistics#GRAVITY}). Each check holds a
 * defect a cruise missile showed: loads of several times its limit, a 5 Hz pitch shake in level cruise, the bank
 * jumping tens of degrees in one tick, and circling over a target it could not dive on.
 */
class ManeuverLawTest {
    private static final int SEEDS = 4;
    /** Pitch rate below this, °/tick, is not a reversal: holding a level path trims by hundredths of a degree. */
    private static final double DEADBAND = 0.25;
    /** Lancet dive pitch acceleration limit, °/tick² (400 °/s²): main's dive peaks at 0.6, the stop slam reached 4.1. */
    private static final double LANCET_PITCH_ACCEL = 1.0;
    /** Load above the envelope allowed for the step: speed changes inside a tick and the turn is measured on the chord. */
    private static final double SLACK = 1.03;
    /** Dive bank of a Shahed or missile on course, degrees: the heading still trims (0.8° at most over these seeds). */
    /** One tick of the flight log. */
    record Tick(int t, FlightPhase phase, double speed, double turnDeg, double dYaw, double dPitch, double bank) {
        double accel() {
            return speed * Math.toRadians(turnDeg);
        }
    }

    @Tag("manual")
    @Test
    void loadStaysInsideTheEnvelope() {
        List<String> faults = new ArrayList<>();
        for (boolean missile : new boolean[] {true, false}) {
            WeaponSpec.Handling h = (missile ? WeaponSpec.MISSILE : WeaponSpec.DRONE).airframe().handling();
            for (int s = 0; s < SEEDS; s++) {
                for (boolean bypass : new boolean[] {false, true}) {
                    List<Tick> log = fly(missile, zearth(s * 7919L + 3), bypass, s, missile ? 4000 : 2500);
                    double worst = 0;
                    Tick at = null;
                    for (Tick k : log) {
                        double limit = (k.phase == FlightPhase.TERMINAL ? h.dive() : h.cruise()).accel();
                        if (k.accel() / limit > worst) {
                            worst = k.accel() / limit;
                            at = k;
                        }
                    }
                    if (worst > SLACK) faults.add(String.format(Locale.ROOT, "%s seed %d %s: %.2f of the limit on tick %d (%s)",
                            missile ? "missile" : "Shahed", s, bypass ? "bypass" : "direct", worst, at.t, at.phase));
                }
            }
        }
        assertTrue(faults.isEmpty(), String.join("\n", faults));
    }

    /** Level cruise over flat ground holds a steady nose: no pitch reversals and no load beyond trim. */
    @Test
    void flatCruiseHoldsSteadyNose() {
        List<String> faults = new ArrayList<>();
        for (int s = 0; s < SEEDS; s++) {
            List<Tick> cruise = fly(true, (x, z) -> 64, false, s, 4000).stream().filter(k -> k.phase == FlightPhase.CRUISE).toList();
            int reversals = 0, sign = 0;
            double maxG = 0;
            for (Tick k : cruise) {
                maxG = Math.max(maxG, k.accel() / Ballistics.GRAVITY);
                int now = Math.abs(k.dPitch) > DEADBAND ? (int) Math.signum(k.dPitch) : 0;
                if (now != 0) {
                    if (sign != 0 && now != sign) reversals++;
                    sign = now;
                }
            }
            if (cruise.size() < 200 || reversals > 0 || maxG >= 0.2) {
                faults.add(String.format(Locale.ROOT, "seed %d: %d cruise ticks, %d pitch reversals, %.2f g", s, cruise.size(), reversals, maxG));
            }
        }
        assertTrue(faults.isEmpty(), String.join("\n", faults));
    }

    /**
     * A dive pulls one way: the nose steepens toward the aim without pitching back and forth (a Shahed whose gain grew
     * as 1/D near the aim flipped its nose at the end; a Lancet tested its stop against another arc than it flew and
     * slammed into 89° at 5.9°/tick).
     */
    @Tag("manual")
    @Test
    void diveHoldsOneSenseOfPitch() {
        List<String> faults = new ArrayList<>();
        for (int s = 0; s < SEEDS; s++) {
            for (boolean missile : new boolean[] {true, false}) {
                List<Tick> log = fly(missile, zearth(s * 7919L + 3), false, s, missile ? 4000 : 2500);
                int n = reversals(log.stream().filter(k -> k.phase == FlightPhase.TERMINAL).toList());
                if (n > 0) faults.add(String.format(Locale.ROOT, "seed %d %s: %d terminal pitch reversals", s, missile ? "missile" : "drone", n));
            }
            List<Tick> dive = lancet(s).stream().filter(k -> k.phase == FlightPhase.TERMINAL).toList();
            int n = reversals(dive);
            double jerk = 0;
            for (int i = 1; i < dive.size(); i++) jerk = Math.max(jerk, Math.abs(dive.get(i).dPitch - dive.get(i - 1).dPitch));
            if (n > 0 || jerk > LANCET_PITCH_ACCEL) {
                faults.add(String.format(Locale.ROOT, "seed %d lancet: %d pitch reversals, pitch accel %.2f°/tick²", s, n, jerk));
            }
        }
        assertTrue(faults.isEmpty(), String.join("\n", faults));
    }

    private static int reversals(List<Tick> log) {
        int reversals = 0, sign = 0;
        for (Tick k : log) {
            int now = Math.abs(k.dPitch) > DEADBAND ? (int) Math.signum(k.dPitch) : 0;
            if (now != 0) {
                if (sign != 0 && now != sign) reversals++;
                sign = now;
            }
        }
        return reversals;
    }

    /** A Lancet flies its orbit over the aim, then dives on it with {@link Dive}. */
    static List<Tick> lancet(long seed) {
        WeaponSpec.Airframe air = WeaponSpec.LOITER.airframe();
        Autopilot.Turn cruiseTurn = Autopilot.Turn.cruise(air.handling());
        SplittableRandom r = new SplittableRandom(seed);
        Vec3 center = new Vec3(0, 64, 0);
        Vec3 pos = new Vec3(r.nextDouble(-200, 200), 64 + air.cruiseHeight(), -300);
        FlightController f = new FlightController((float) r.nextDouble(-180, 180), 0);
        Orbit orbit = new Orbit(air.orbitRadius(0, 1), r.nextBoolean() ? 1 : -1);
        double speed = air.cruiseSpeed();
        List<Tick> log = new ArrayList<>();
        int diveAt = 400 + r.nextInt(200);
        for (int t = 0; t < 2000 && pos.y > 64.5; t++) {
            Vec3 before = f.forward();
            float yaw0 = f.yaw(), pitch0 = f.pitch();
            FlightPhase ph;
            if (t < diveAt) {
                orbit.steer(f, pos, center, Vec3.ZERO, speed, cruiseTurn);
                f.holdPitch(0, speed, air.handling().cruise());
                ph = FlightPhase.CRUISE;
            } else {
                Dive.steer(f, pos, speed, center, Vec3.ZERO, air.handling());
                speed = Math.min(air.diveSpeed(), speed + 0.1);
                ph = FlightPhase.TERMINAL;
            }
            Vec3 dir = f.forward();
            log.add(new Tick(t, ph, speed, angle(before, dir), Mth.wrapDegrees(f.yaw() - yaw0), f.pitch() - pitch0, f.bank()));
            pos = pos.add(dir.scale(speed));
        }
        return log;
    }

    /**
     * The bank turns at the roll rate at most, so the model, drawn between ticks ({@code StrikeProjectile#roll(float)}),
     * never snaps. No flight circles: the heading turns less than a full circle in all, and a dive once begun is flown
     * to its end (hits are {@link AutopilotPropertiesTest}'s).
     */
    @Tag("manual")
    @Test
    void bankRollsAtItsRateAndFlightsDoNotCircle() {
        List<String> faults = new ArrayList<>();
        for (boolean missile : new boolean[] {true, false}) {
            WeaponSpec.Handling h = (missile ? WeaponSpec.MISSILE : WeaponSpec.DRONE).airframe().handling();
            double roll = h.cruise().roll();
            for (int s = 0; s < SEEDS; s++) {
                for (boolean bypass : new boolean[] {false, true}) {
                    List<Tick> log = fly(missile, zearth(s * 7919L + 3), bypass, s, missile ? 4000 : 2500);
                    String name = String.format(Locale.ROOT, "%s seed %d %s", missile ? "missile" : "Shahed", s, bypass ? "bypass" : "direct");
                    double jump = 0, heading = 0;
                    boolean dived = false;
                    for (int i = 1; i < log.size(); i++) {
                        dived |= log.get(i).phase == FlightPhase.TERMINAL;
                        jump = Math.max(jump, Math.abs(log.get(i).bank - log.get(i - 1).bank));
                        heading += Math.abs(log.get(i).dYaw);
                    }
                    if (jump > roll + 1e-3) faults.add(String.format(Locale.ROOT, "%s: bank %.1f° in one tick, limit %.1f", name, jump, roll));
                    if (dived && log.getLast().phase != FlightPhase.TERMINAL) faults.add(name + ": left the dive, ended in " + log.getLast().phase);
                    if (heading > 360) faults.add(String.format(Locale.ROOT, "%s: turned %.0f° in all", name, heading));
                }
            }
        }
        assertTrue(faults.isEmpty(), String.join("\n", faults));
    }

    /**
     * The roll law ({@link FlightController#rollFor}, BTT-90): a level turn banks atan(a/g), a pull or a push alone
     * rolls nothing, a turning pull banks less than a level turn, and the roll stays within ±90°.
     */
    @Test
    void rollFollowsTheLiftTheTurnNeeds() {
        double g = Ballistics.GRAVITY;
        assertEquals(Math.toDegrees(Math.atan(2)), FlightController.rollFor(2 * g, g), 1e-9, "level 2 g turn");
        assertEquals(0, FlightController.rollFor(0, -2 * g), 0, "a push alone");
        assertEquals(0, FlightController.rollFor(0, 3 * g), 0, "a pull alone");
        assertEquals(Math.toDegrees(Math.atan(0.5)), FlightController.rollFor(g, 2 * g), 1e-9, "a turning pull");
        assertEquals(Math.toDegrees(Math.atan(-2)), FlightController.rollFor(2 * g, -g), 1e-9, "a turning push");
        assertEquals(90, FlightController.rollFor(g, 0), 0, "no lift needed: knife edge");
    }

    /**
     * A turn over a crest: a missile in its tightest cruise turn is told to push over hard (the terrain hold after a
     * crest). Its push stops where the lift keeps half of g·cos γ ({@link WeaponSpec.Handling#liftFloor}), so the roll
     * stays below 90° and on the side of the turn, and the heading keeps turning the same way at every tick: the
     * path turns as the roll shows, within the load the pitch plane leaves. With the full 4.5 g push the lift went to −3.5 g, the roll swung past 90° and the
     * path turned apart from it.
     */
    @Test
    void crestKeepsTheLiftAndTheTurn() {
        WeaponSpec.Handling h = WeaponSpec.MISSILE.airframe().handling();
        WeaponSpec.Envelope e = h.cruise();
        double v = WeaponSpec.MISSILE.airframe().cruiseSpeed(), g = Ballistics.GRAVITY;
        Autopilot.Turn turn = Autopilot.Turn.cruise(h);
        FlightController f = new FlightController(0, 0);
        for (int t = 0; t < 200; t++) {
            f.steerYaw(f.yaw() + 120, turn.ticks(), v, e);
            f.holdPitch(0, v, e);
        }
        for (int t = 0; t < 80; t++) {
            f.holdPitch(t < 40 ? 12 : -5, v, e);
            f.steerYaw(f.yaw() + 120, turn.ticks(), v, e);
            double lift = g * Math.cos(Math.toRadians(f.pitch())) - f.normal();
            assertTrue(lift >= (h.liftFloor() - 0.01) * g * Math.cos(Math.toRadians(f.pitch())), "tick " + t + ": lift " + lift / g + " g");
            assertTrue(f.bank() > 0 && f.bank() < 90, "tick " + t + ": roll " + f.bank());
            assertTrue(f.yawRate() > 0, "tick " + t + ": heading rate " + f.yawRate());
            double left = Math.sqrt(e.accel() * e.accel() - f.normal() * f.normal());
            double rolled = Math.max(-left, Math.min(left, lift * Math.tan(Math.toRadians(f.bank()))));
            assertEquals(rolled, v * Math.cos(Math.toRadians(f.pitch())) * Math.toRadians(f.yawRate()), 1e-6,
                    "tick " + t + ": the turn is the roll's, within the load the pitch plane leaves");
        }
    }

    /**
     * A pushover that starts in a turn keeps turning: the dive steers skid-to-turn, so the turn goes on while the
     * cruise roll eases level (a missile banked 65° flew 15 ticks without turning when the dive rolled before it pulled,
     * and missed by 21 blocks, scenario {@code missile_rail.point.hill.0}).
     */
    @Test
    void pushoverInATurnKeepsTurning() {
        WeaponSpec.Handling h = WeaponSpec.MISSILE.airframe().handling();
        double v = WeaponSpec.MISSILE.airframe().cruiseSpeed();
        Autopilot.Turn turn = Autopilot.Turn.cruise(h);
        FlightController f = new FlightController(0, -9);
        for (int t = 0; t < 200; t++) {
            f.steerYaw(f.yaw() + 120, turn.ticks(), v, h.cruise());
            f.holdPitch(-9, v, h.cruise());
        }
        float bank = f.bank();
        assertTrue(bank > 45, "banked into the turn: " + bank);
        for (int t = 0; t < 20; t++) {
            f.steerPitch(5, v, h.dive());
            f.steerYaw(f.yaw() + 120, turn.ticks(), v, h.dive());
            assertTrue(f.yawRate() > 0, "tick " + t + ": heading rate " + f.yawRate() + " at roll " + f.bank());
            assertTrue(f.bank() <= bank && f.bank() >= 0, "tick " + t + ": roll " + f.bank() + " after " + bank);
            bank = f.bank();
        }
        assertTrue(f.normal() > 5 * Ballistics.GRAVITY, "pushing over: " + f.normal() / Ballistics.GRAVITY + " g");
    }

    /**
     * Sustained level turns at the cruise load: the Shahed (bank-to-turn) banks atan(2) = 63.4°; the Lancet
     * (skid-to-turn) turns at its 3 g without rolling. A pull-up or a push-over without a heading change rolls
     * neither.
     */
    @Test
    void steeringDecidesTheRoll() {
        for (WeaponSpec spec : new WeaponSpec[] {WeaponSpec.DRONE, WeaponSpec.LOITER}) {
            WeaponSpec.Handling h = spec.airframe().handling();
            WeaponSpec.Envelope e = h.cruise();
            double v = spec.airframe().cruiseSpeed();
            boolean skid = h.steering() == WeaponSpec.Steering.SKID;
            FlightController f = new FlightController(0, 0);
            Autopilot.Turn turn = Autopilot.Turn.cruise(h);
            for (int t = 0; t < 300; t++) {
                f.steerYaw(f.yaw() + 120, turn.ticks(), v, e);
                f.holdPitch(0, v, e);
            }
            String name = spec == WeaponSpec.DRONE ? "Shahed" : "Lancet";
            assertEquals(skid ? 0 : Math.toDegrees(Math.atan(h.load())), f.bank(), 0.5, name + " bank in a level turn");
            assertEquals(e.accel(), v * Math.toRadians(Math.abs(f.yawRate())), e.accel() * 0.02, name + " load in a level turn");
            for (double pitch : new double[] {-25, 30}) {
                FlightController p = new FlightController(0, 0);
                for (int t = 0; t < 120; t++) {
                    p.steerYaw(0, turn.ticks(), v, e);
                    p.holdPitch(pitch, v, e);
                }
                assertEquals(0, p.bank(), 0, name + " bank pitching to " + pitch);
            }
        }
    }

    /**
     * The dive does not bank for its pitch: the Lancet skids, so its orbit and dive roll nothing (the dive banked up to
     * 86° and swung 14°/tick when bank was atan(a_lat/g) at any pitch); a Shahed's or missile's dive steers skid-to-turn
     * and only eases the roll it entered with toward level (BTT-90 in the dive rolled a 60° line 4.8° for a 0.0001
     * blocks/tick² correction at near zero g).
     */
    @Tag("manual")
    @Test
    void diveOnlyEasesItsRollLevel() {
        List<String> faults = new ArrayList<>();
        for (int s = 0; s < SEEDS; s++) {
            double lancet = lancet(s).stream().mapToDouble(k -> Math.abs(k.bank)).max().orElse(0);
            if (lancet != 0) faults.add(String.format(Locale.ROOT, "seed %d lancet: bank %.1f°", s, lancet));
            for (boolean missile : new boolean[] {true, false}) {
                List<Tick> flight = fly(missile, zearth(s * 7919L + 3), false, s, missile ? 4000 : 2500);
                for (int i = 1; i < flight.size(); i++) {
                    Tick k = flight.get(i);
                    if (k.phase == FlightPhase.TERMINAL && Math.abs(k.bank) > Math.abs(flight.get(i - 1).bank) + 1e-6)
                        faults.add(String.format(Locale.ROOT, "seed %d %s tick %d: dive roll grew to %.2f°", s, missile ? "missile" : "Shahed", k.t, k.bank));
                }
            }
        }
        assertTrue(faults.isEmpty(), String.join("\n", faults));
    }

    /**
     * A dive cancelled by the aim jumping inside the turn circle, or by a retarget, hands the dive envelope over whole:
     * while it is flown the roll never grows (skid-to-turn), and the cruise envelope takes over only once the dive's own
     * law has brought the acceleration strictly inside it: a handover on or past the cruise limit leaves the cruise law
     * to cut the load in one tick (a Shahed cancelled 15 ticks into its dive: from −5.3 g to −2.0 g as its nose comes
     * level).
     */
    @Tag("manual")
    @Test
    void cancelledDiveHandsOverWhole() {
        List<String> faults = new ArrayList<>();
        int handovers = 0;
        for (boolean missileWeapon : new boolean[] {false, true}) {
            WeaponSpec.Airframe air = (missileWeapon ? WeaponSpec.MISSILE : WeaponSpec.DRONE).airframe();
            WeaponSpec.Envelope cruise = air.handling().cruise();
            for (int after = 3; after <= 30; after += 3) {
                for (int jump : missileWeapon ? new int[] {150, 0} : new int[] {40, 60, 90}) {
                    boolean retarget = jump == 0;
                    String name = String.format(Locale.ROOT, "%s cancelled %d ticks in %s", missileWeapon ? "missile" : "Shahed", after, retarget ? "by retarget" : "by a " + jump + "-block jump");
                    Vec3 aim = new Vec3(0, 64.5, 0);
                    Vec3 start = new Vec3(0, 0, missileWeapon ? -3000 : -1200);
                    DroneAutopilot drone = missileWeapon ? null : new DroneAutopilot(air);
                    MissileAutopilot missile = missileWeapon ? new MissileAutopilot(air) : null;
                    double y = drone != null ? drone.airborneAltitude(start, aim, 64) : missile.airborneAltitude(aim, 64);
                    AutopilotPropertiesTest.Model c = new AutopilotPropertiesTest.Model((x, z) -> 64, new Vec3(start.x, y, start.z), air.cruiseSpeed());
                    c.flight.set(FlightController.anglesTo(start, aim)[0], 0);
                    int dived = -1;
                    boolean handed = false;
                    for (c.tick = 0; c.tick < 3000; c.tick++) {
                        if (dived < 0 && c.phase == FlightPhase.TERMINAL) dived = c.tick;
                        if (dived >= 0 && c.tick == dived + after) {
                            if (retarget) missile.retarget(c, aim = aim.add(600, 0, 0));
                            else aim = aim.add(jump, 0, 0);
                        }
                        boolean diveFlown = c.flight.diving();
                        double normal0 = c.flight.normal();
                        float bank0 = c.flight.bank();
                        if (drone != null) drone.fly(c, aim, aim, true);
                        else missile.fly(c, aim, aim, true);
                        if (dived >= 0 && c.tick > dived + after) {
                            boolean cruiseFlown = !c.flight.diving();
                            if (!cruiseFlown && Math.abs(c.flight.bank()) > Math.abs(bank0) + 1e-6)
                                faults.add(String.format(Locale.ROOT, "%s tick %d: roll grew to %.2f° under the dive envelope", name, c.tick, c.flight.bank()));
                            if (diveFlown && cruiseFlown) {
                                handed = true;
                                double normal = c.flight.normal();
                                if (Math.abs(normal) >= cruise.accel() - 1e-9)
                                    faults.add(String.format(Locale.ROOT, "%s tick %d: handed over at %.2f g (%.2f g a tick before), on or past the cruise limit %.2f g",
                                            name, c.tick, normal / Ballistics.GRAVITY, normal0 / Ballistics.GRAVITY, cruise.accel() / Ballistics.GRAVITY));
                            }
                        }
                        if (c.pos.distanceTo(aim) <= c.speed + air.reachPad() || c.pos.y < 64) break;
                        c.pos = c.pos.add(c.flight.forward().scale(c.speed));
                    }
                    if (dived < 0) faults.add(name + ": never dived");
                    if (handed) handovers++;
                }
            }
        }
        assertTrue(faults.isEmpty(), String.join("\n", faults));
        assertTrue(handovers >= 3, "cancelled dives handed over to cruise: " + handovers);
    }

    /**
     * One airframe at two speeds in a sustained level turn: the load reaches its limit at both, and the radius is
     * v²/a, so it grows with the square of the speed.
     */
    @Test
    void turnRadiusScalesWithSpeedSquared() {
        WeaponSpec.Envelope e = WeaponSpec.MISSILE.airframe().handling().cruise();
        double[] radius = new double[2];
        double[] speeds = {6, 8};
        for (int i = 0; i < 2; i++) {
            double v = speeds[i];
            FlightController f = new FlightController(0, 0);
            Autopilot.Turn turn = Autopilot.Turn.cruise(WeaponSpec.MISSILE.airframe().handling());
            for (int t = 0; t < 200; t++) {
                f.steerYaw(f.yaw() + 120, turn.ticks(), v, e);
                f.holdPitch(0, v, e);
            }
            double omega = Math.toRadians(Math.abs(f.yawRate()));
            assertEquals(e.accel(), v * omega, e.accel() * 0.02, "load at " + v + " blocks/tick");
            radius[i] = v / omega;
            assertEquals(e.radius(v), radius[i], e.radius(v) * 0.02, "radius at " + v + " blocks/tick");
        }
        assertEquals(Math.pow(speeds[1] / speeds[0], 2), radius[1] / radius[0], 0.03, "radius ratio");
    }

    /** Zearth-like ground: hills up to ~±55, forest canopy 5-9 above ground, towns of 4-28-high blocks. */
    static AutopilotPropertiesTest.Ground zearth(long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        double p1 = r.nextDouble(7), p2 = r.nextDouble(7), p3 = r.nextDouble(7), p4 = r.nextDouble(7), p5 = r.nextDouble(7);
        return (x, z) -> {
            int ix = Mth.floor(x), iz = Mth.floor(z);
            double g = 64 + 35 * Math.sin(ix / 700.0 + p1) * Math.sin(iz / 650.0 + p2)
                    + 14 * Math.sin(ix / 210.0 + p3) * Math.cos(iz / 190.0 + p4) + 4 * Math.sin(ix / 55.0 + p5) * Math.sin(iz / 61.0);
            g = Math.floor(g);
            double zone = Math.sin(ix / 400.0 + p2) * Math.cos(iz / 380.0 + p3);
            if (zone > 0.45) {
                // town: 16-block lots, 10x10 buildings on the lot's ground
                int lx = Math.floorDiv(ix, 16), lz = Math.floorDiv(iz, 16);
                int ox = Math.floorMod(ix, 16), oz = Math.floorMod(iz, 16);
                long h = hash(lx, lz, seed);
                if (ox >= 3 && ox < 13 && oz >= 3 && oz < 13 && (h & 3) != 0) {
                    int height = 4 + (int) ((h >>> 8) % 17) + ((h >>> 20) % 10 == 0 ? 10 : 0);
                    return g + height;
                }
            } else if (zone < -0.1) {
                // forest: a tree in about half of the 5x5 cells, 3x3 crown
                int cx = Math.floorDiv(ix, 5), cz = Math.floorDiv(iz, 5);
                int ox = Math.floorMod(ix, 5), oz = Math.floorMod(iz, 5);
                long h = hash(cx, cz, seed + 1);
                if ((h & 1) == 0 && ox >= 1 && ox <= 3 && oz >= 1 && oz <= 3) return g + 5 + (h >>> 4) % 5;
            }
            return g;
        };
    }

    static long hash(long a, long b, long seed) {
        long h = a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ seed * 0x165667B19E3779F9L;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return h & Long.MAX_VALUE;
    }

    /** Shahed or missile with the real autopilot from {@code distance} blocks, directly or over a bypass; per-tick log. */
    static List<Tick> fly(boolean missileWeapon, AutopilotPropertiesTest.Ground ground, boolean bypass, long seed, double distance) {
        WeaponSpec spec = missileWeapon ? WeaponSpec.MISSILE : WeaponSpec.DRONE;
        WeaponSpec.Airframe air = spec.airframe();
        SplittableRandom r = new SplittableRandom(seed);
        double bearing = r.nextDouble(Math.PI * 2);
        Vec3 aim = new Vec3(0, 0, 0);
        aim = new Vec3(aim.x, ground.at(aim.x, aim.z) + 0.5, aim.z);
        Vec3 start = new Vec3(Math.sin(bearing) * distance, 0, Math.cos(bearing) * distance);
        double surface = ground.at(start.x, start.z);
        DroneAutopilot drone = missileWeapon ? null : new DroneAutopilot(air);
        MissileAutopilot missile = missileWeapon ? new MissileAutopilot(air) : null;
        double y = drone != null ? drone.airborneAltitude(start, aim, surface) : missile.airborneAltitude(aim, surface);
        start = new Vec3(start.x, y, start.z);
        AutopilotPropertiesTest.Model c = new AutopilotPropertiesTest.Model(ground, start, air.cruiseSpeed());
        Route route = null;
        if (bypass) {
            Vec3 direct = aim.subtract(start);
            double turn = (r.nextBoolean() ? 1 : -1) * r.nextDouble(Math.PI / 3, Math.PI * 2 / 3);
            Vec3 approach = new Vec3(direct.x * Math.cos(turn) - direct.z * Math.sin(turn), 0, direct.x * Math.sin(turn) + direct.z * Math.cos(turn));
            route = Route.plan(start, aim, approach, distance * 1.4, spec.finalLeg(), r.nextBoolean() ? 1 : -1, air.turnRadius(air.cruiseSpeed()));
        }
        Vec3 first = route != null && route.current() != null ? route.current() : aim;
        c.flight.set(FlightController.anglesTo(start, new Vec3(first.x, start.y, first.z))[0], 0);
        if (missile != null) c.pos = new Vec3(c.pos.x, missile.clearAhead(c, first), c.pos.z);
        List<Tick> log = new ArrayList<>();
        for (c.tick = 0; c.tick < 6000; c.tick++) {
            Vec3 nav = aim;
            if (route != null) {
                route.update(c.pos, c.speed, air.handling(), aim);
                Vec3 wp = route.current();
                if (wp != null) nav = new Vec3(wp.x, aim.y, wp.z);
            }
            boolean finalLeg = route == null || route.finished();
            Vec3 before = c.flight.forward();
            float yaw0 = c.flight.yaw(), pitch0 = c.flight.pitch();
            if (drone != null) drone.fly(c, aim, nav, finalLeg);
            else missile.fly(c, aim, nav, finalLeg);
            Vec3 dir = c.flight.forward();
            double turn = angle(before, dir);
            log.add(new Tick(c.tick, c.phase, c.speed, turn, Mth.wrapDegrees(c.flight.yaw() - yaw0), c.flight.pitch() - pitch0,
                    c.flight.bank()));
            if (finalLeg && c.pos.distanceTo(aim) <= c.speed + air.reachPad()) break;
            boolean crashed = false;
            for (double d = 0; d <= c.speed; d += 0.5) {
                Vec3 p = c.pos.add(dir.scale(d));
                if (p.y < ground.at(p.x, p.z)) { crashed = true; break; }
            }
            if (crashed) break;
            c.pos = c.pos.add(dir.scale(c.speed));
        }
        return log;
    }

    /** Angle between directions, degrees: atan2 stays exact for small angles (acos near 1 does not). */
    static double angle(Vec3 a, Vec3 b) {
        return Math.toDegrees(Math.atan2(a.cross(b).length(), a.dot(b)));
    }

    /** Headings wrap as the game wraps them, to the last bit: within one turn, where the shortcut is, at its edges and beyond. */
    @Test
    void headingsWrapAsTheGameDoes() {
        java.util.SplittableRandom r = new java.util.SplittableRandom(1);
        double[] edges = {0, -0.0, 180, -180, 360, -360, 540, -540, 720, Math.nextDown(180.0), Math.nextUp(180.0), Math.nextDown(360.0), Math.nextUp(360.0),
                Double.NaN, Double.POSITIVE_INFINITY};
        for (int i = 0; i < 100_000 + 2 * edges.length; i++) {
            double d = i < 2 * edges.length ? (i % 2 == 0 ? 1 : -1) * edges[i / 2] : r.nextDouble(-1000, 1000);
            float f = (float) d;
            assertEquals(Double.doubleToLongBits(Mth.wrapDegrees(d)), Double.doubleToLongBits(FlightController.wrapDegrees(d)), () -> "double " + d);
            assertEquals(Float.floatToIntBits(Mth.wrapDegrees(f)), Float.floatToIntBits(FlightController.wrapDegrees(f)), () -> "float " + f);
        }
    }
}
