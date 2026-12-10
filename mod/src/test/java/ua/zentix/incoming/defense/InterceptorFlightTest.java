package ua.zentix.incoming.defense;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.guidance.Ballistics;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
  * Flight of an anti-aircraft missile without a world ({@link Interceptor#steer}, {@link Interceptor#fuze}) on a
  * straight target: every weapon that SAM hits ({@code Signature.intercept}), missile spec {@link InterceptorSpec#SAM}
  * catches up to self-destruction from the edge of the range at which it is visible - flying towards, past and (except
  * for B-2) SAM. The tick order is as in the world: the target has already moved, the rocket turns to its current
  * place, the fuse looks at the segments of both.
 */
class InterceptorFlightTest {
    private static final InterceptorSpec SPEC = InterceptorSpec.SAM;
    /** Radar and SAM fire ranges (spec). */
    private static final double RADAR = SPEC.radarRange(), ENGAGE = SPEC.engageRange();
    /** The middle of the rocket container at the SAM on the block (0, 64, 0) is {@code SamBlockEntity.rail}. */
    private static final Vec3 RAIL = new Vec3(0.5 - 0.33, 64 + 3.25, 0.5 - 0.33);
    private static final double ALTITUDE = 100;

    /** tick, on which the fuse was triggered, or −1 - the fuel ran out earlier. */
    private static int fly(Vec3 start, Vec3 velocity, double halfLength) {
        Interceptor f = new Interceptor(SPEC, UUID.randomUUID(), null, "test", RAIL, Interceptor.railDirection(RAIL, start, SPEC));
        Vec3 t = start;
        for (int tick = 1; tick <= SPEC.ejectTicks() + SPEC.fuelTicks(); tick++) {
            Vec3 prev = t;
            t = t.add(velocity);
            Vec3 next = f.steer(t, t.subtract(prev));
            if (f.fuze(next, prev, t, halfLength) >= 0) return tick;
            f.moveTo(next);
        }
        return -1;
    }

    private static List<WeaponType> interceptable() {
        List<WeaponType> out = new ArrayList<>();
        for (WeaponType w : WeaponType.values()) if (w.spec().airframe().radar().intercept()) out.add(w);
        return out;
    }

    /**
     * From what horizontal range does the SAM fire at this weapon: firing range, but no further than it can be seen.
     */
    private static double engageFrom(WeaponSpec.Airframe a) {
        return Math.min(ENGAGE, RADAR * a.radar().visibility());
    }

    @Test
    void catchesApproachingAndCrossingTargets() {
        List<WeaponType> types = interceptable();
        assertTrue(types.size() >= 4, "less than four intercepted: " + types);
        for (WeaponType w : types) {
            WeaponSpec.Airframe a = w.spec().airframe();
            double d = engageFrom(a);
            for (double speed : new double[]{a.cruiseSpeed(), a.diveSpeed()}) {
                for (int bearing = 0; bearing < 360; bearing += 45) {
                    double b = Math.toRadians(bearing);
                    Vec3 start = RAIL.add(Math.sin(b) * d, ALTITUDE, -Math.cos(b) * d);
                    Vec3 toward = RAIL.add(0, ALTITUDE, 0).subtract(start).normalize().scale(speed);
                    // on SAM; past - in 300 blocks on the side
                    Vec3 cross = new Vec3(-toward.z, 0, toward.x);
                    Vec3 aside = start.add(cross.normalize().scale(300));
                    int head = fly(start, toward, a.noseLength());
                    int pass = fly(aside, toward, a.noseLength());
                    String what = w + " " + speed + " bl/tick with " + (int) d + " blocks, pall " + bearing;
                    assertTrue(head > 0, what + ": on SAM - didn’t catch up");
                    assertTrue(pass > 0, what + ": past - didn’t catch up");
                }
            }
        }
    }

    /**
      * The outgoing target (except for B-2: the missile is faster than it by 2 block/tick) is also caught up by the
      * missile from the edge of the firing range.
     */
    @Test
    void catchesRecedingSlowTargets() {
        for (WeaponType w : interceptable()) {
            WeaponSpec.Airframe a = w.spec().airframe();
            if (a.cruiseSpeed() > SPEC.maxSpeed() / 2) continue;
            double d = engageFrom(a);
            Vec3 start = RAIL.add(d, ALTITUDE, 0);
            int tick = fly(start, new Vec3(a.cruiseSpeed(), 0, 0), a.noseLength());
            assertTrue(tick > 0, w + " leaves with " + (int) d + " blocks - didn’t catch up");
        }
    }

    /**
      * Where is Shahed via {@code tick} tick: goes at a height of {@code height} above SAM, in 6 blocks on the side,
      * with {@code z0}, with z 0 - dives into the ground at z 100.
     */
    private static Vec3 overhead(double z0, int tick, double height, double cruise, double dive) {
        double z = z0 + cruise * tick;
        if (z <= 0) return RAIL.add(6, height, z);
        Vec3 start = RAIL.add(6, height, 0), ground = RAIL.add(6, -1, 100);
        double s = dive * (tick + z0 / cruise);
        return s >= start.distanceTo(ground) ? ground : start.add(ground.subtract(start).normalize().scale(s));
    }

    /**
      * Shahed passes over the SAM itself and behind it dives into the target in 100 blocks (GameTest {@code
      * shootsDownHostileDrones}): at whatever tick of inspection of the sky the rocket leaves - from the target 50
      * blocks before the SAM to the target above it - it knocks it down to the ground. With one angular speed of
      * rotation, the rocket that came towards him turned around behind him and followed him to the ground ({@link
      * InterceptorSpec#turnLimit}).
     */
    @Test
    void catchesTargetPassingOverhead() {
        WeaponSpec.Airframe a = WeaponType.DRONE.spec().airframe();
        // the window holds where the Shahed is when the motor lights (the SAM fires on that: Radar.atIgnition)
        double ejected = a.cruiseSpeed() * SPEC.ejectTicks();
        for (double z0 = -50 - ejected; z0 <= -ejected; z0 += 0.5) {
            Interceptor f = new Interceptor(SPEC, UUID.randomUUID(), null, "test", RAIL, Interceptor.railDirection(RAIL, overhead(z0, 0, 45, a.cruiseSpeed(),
                    a.diveSpeed()), SPEC));
            int hit = -1;
            for (int tick = 1; tick <= SPEC.ejectTicks() + SPEC.fuelTicks(); tick++) {
                Vec3 prev = overhead(z0, tick - 1, 45, a.cruiseSpeed(), a.diveSpeed()), t = overhead(z0, tick, 45, a.cruiseSpeed(), a.diveSpeed());
                if (t.y <= RAIL.y) break;
                Vec3 next = f.steer(t, t.subtract(prev));
                if (f.fuze(next, prev, t, a.noseLength()) >= 0) {
                    hit = tick;
                    break;
                }
                f.moveTo(next);
            }
            assertTrue(hit > 0, "shahed in " + (int) -(z0 + ejected) + " blocks to SAM at ignition: the missile did not hit it to the ground");
        }
    }

    /**
     * Lead is taken at the same instant as the missile's own position (the target's tick start): against a target
     * flying straight, the missile meets it where the fuze bursts, at a fraction of a block. Leading from the
     * target's end-of-tick position aimed one target step ahead: at real speeds a cruise missile 12.5 blocks per
     * tick ahead, beyond the fuze radius (review of PR #683).
     */
    @Test
    void leadMeetsAStraightTargetAtTheBurst() {
        for (WeaponType w : interceptable()) {
            WeaponSpec.Airframe a = w.spec().airframe();
            double d = Math.min(engageFrom(a), 1200);
            for (int bearing = 0; bearing < 360; bearing += 45) {
                double b = Math.toRadians(bearing);
                Vec3 start = RAIL.add(Math.sin(b) * d, ALTITUDE, -Math.cos(b) * d);
                Vec3 v = RAIL.add(0, ALTITUDE, 0).subtract(start).normalize().scale(a.cruiseSpeed());
                Vec3 aside = start.add(new Vec3(-v.z, 0, v.x).normalize().scale(300));
                Interceptor f = new Interceptor(SPEC, UUID.randomUUID(), null, "test", RAIL, Interceptor.railDirection(RAIL, aside, SPEC));
                Vec3 t = aside;
                double miss = Double.NaN;
                for (int tick = 1; tick <= SPEC.ejectTicks() + SPEC.fuelTicks() && Double.isNaN(miss); tick++) {
                    Vec3 prev = t;
                    t = t.add(v);
                    Vec3 next = f.steer(t, v);
                    double s = f.fuze(next, prev, t, a.noseLength());
                    if (s >= 0) miss = ua.zentix.incoming.guidance.Homing.distanceAt(f.position(), next, prev, t, s);
                    else f.moveTo(next);
                }
                assertTrue(miss < 1, w + " bearing " + bearing + ": burst " + miss + " blocks from the target");
            }
        }
    }

    /** Angle between unit vectors, degrees. */
    private static double angle(Vec3 a, Vec3 b) {
        return Math.toDegrees(Math.acos(Math.min(1, a.dot(b))));
    }

    /** Rotation taking unit {@code a} to unit {@code b}: axis times angle, degrees. */
    private static Vec3 spin(Vec3 a, Vec3 b) {
        Vec3 axis = a.cross(b);
        return axis.lengthSqr() < 1.0e-18 ? Vec3.ZERO : axis.normalize().scale(angle(a, b));
    }

    /**
     * Launch exit as in cold-launch footage, against static targets low on the horizon, at mid height and high, and
     * against a Shahed crossing or flying past on one side: the missile rises along the canister axis, the nose holds
     * it until the missile is clear of the canister, then tips over toward the meeting point while the path stays
     * vertical until the motor lights. The nose (what the model shows) eases into and out of every turn: it turns no
     * faster than {@link InterceptorSpec#turnLimit}, and its angular velocity (axis and rate) changes by no more than
     * the coast (planned at canister exit) or powered angular acceleration a tick. Once lit it is already on the meeting point: it turns at most
     * {@value #AFTER_IGNITION}° over the next second, so the trail carries no second hook. A target low on the horizon
     * takes over 0.75 s of tip-over that ends with ignition. From ignition the path turns no faster
     * than the lateral acceleration allows. With the nose as the path, the model turned 70° in one tick at ignition;
     * with the tip-over aimed at the target itself, a crossing Shahed drew a ~55° hook in the first 0.3 s of burn.
     */
    @Test
    void launchEasesOntoCourse() {
        Vec3 up = new Vec3(0, 1, 0);
        double drone = WeaponType.DRONE.spec().airframe().cruiseSpeed();
        // start offset (x, y, z) from the rail and velocity per tick
        List<Vec3[]> cases = new ArrayList<>();
        for (double[] aim : new double[][]{{1500, 100}, {300, 60}, {150, 400}}) {
            for (int bearing = 0; bearing < 360; bearing += 60) {
                double b = Math.toRadians(bearing);
                cases.add(new Vec3[]{new Vec3(Math.sin(b) * aim[0], aim[1], Math.cos(b) * aim[0]), Vec3.ZERO});
            }
        }
        for (double out : new double[]{120, 200, 300}) {
            cases.add(new Vec3[]{new Vec3(-out, 50, out), new Vec3(drone, 0, 0)});                   // crossing
            cases.add(new Vec3[]{new Vec3(150, 50, out), new Vec3(0, 0, -drone)});                    // past, 150 aside
            cases.add(new Vec3[]{new Vec3(50, 50, out), new Vec3(0, 0, -drone)});                     // past, 50 aside
        }
        // head-on, from 38 to 67 Shahed flight ticks out at launch: closer, it is within the SAM's minimum range (SamPopUpProbeTest)
        for (int ticks : new int[]{38, 48, 57, 67}) cases.add(new Vec3[]{new Vec3(0, 50, ticks * drone), new Vec3(0, 0, -drone)});
        for (Vec3[] c : cases) {
            Vec3 target = RAIL.add(c[0]), velocity = c[1];
            Interceptor f = new Interceptor(SPEC, UUID.randomUUID(), null, "test", RAIL, Interceptor.railDirection(RAIL, target, SPEC));
            String what = "target at " + c[0] + " flying " + velocity + ": ";
            Vec3 lastSpin = Vec3.ZERO;
            double afterIgnition = 0;
            int moving = -1, level = -1, hit = -1;
            for (int i = 1; i <= SPEC.ejectTicks() + 60; i++) {
                Vec3 nose = f.nose(), dir = f.direction();
                double speed = f.speed();
                boolean clear = f.position().distanceTo(RAIL) >= SPEC.clearance();
                Vec3 prev = target;
                target = target.add(velocity);
                Vec3 next = f.steer(target, velocity);
                if (f.fuze(next, prev, target, 1) >= 0) {
                    hit = i;
                    break;
                }
                f.moveTo(next);
                boolean lit = SPEC.litAge(f.age()) >= 0;
                Vec3 spin = spin(nose, f.nose());
                double turn = spin.length();
                assertTrue(turn <= SPEC.turnLimit(speed) + 1e-9, what + "tick " + i + ": nose turned " + turn + "°");
                double accel = lit ? SPEC.bodyAccel() : SPEC.tipAccel();
                double change = spin.subtract(lastSpin).length();
                // + 0.01: the landing step's residual of the discrete braking profile
                assertTrue(change <= accel + 0.01, what + "tick " + i + ": nose angular velocity changed by " + change + "°/tick");
                lastSpin = spin;
                if (!clear) assertEquals(0, angle(up, f.nose()), 1e-9, what + "tick " + i + ": nose left the canister axis inside the canister");
                if (!lit) assertEquals(0, angle(up, f.direction()), 1e-9, what + "tick " + i + ": unpowered path left the vertical");
                else {
                    assertTrue(angle(dir, f.direction()) <= SPEC.pathTurnLimit(speed) + 1e-9, what + "tick " + i + ": path turned " + angle(dir, f.direction()) + "°");
                    if (SPEC.litAge(f.age()) < 20) afterIgnition += turn;
                }
                if (moving < 0 && turn > 0) moving = i;
                if (level < 0 && Math.toDegrees(Math.asin(f.nose().y)) <= 10) level = i;
            }
            assertTrue(afterIgnition <= AFTER_IGNITION, what + "nose turned " + afterIgnition + "° in the first second of burn");
            if (!velocity.equals(Vec3.ZERO)) assertTrue(hit > 0, what + "not hit within three seconds of burn");
            if (velocity.equals(Vec3.ZERO) && c[0].y / c[0].horizontalDistance() < 0.1) {
                assertTrue(level - moving >= 15, what + "nose from vertical to 10° above the horizon in " + (level - moving) + " ticks");
                // the tip-over ends with the motor start: the last 10° take the slew's braking, ~6 ticks
                assertTrue(level >= SPEC.ejectTicks() - 8 && level <= SPEC.ejectTicks() + 3, what + "nose 10° above the horizon at tick " + level + ", motor lit at " + SPEC.ejectTicks());
            }
            System.out.printf(java.util.Locale.ROOT, "launch %s: %.1f° after ignition%n", what, afterIgnition);
        }
    }

    /** Most the nose turns over the first second of burn after the tip-over, degrees. */
    private static final double AFTER_IGNITION = 5;

    /**
     * The coasting tip-over has a visible cause: the nose's angular velocity changes only on a tick the gas-dynamic side jets
     * fire, by the jet law (share × {@code tipAccel}), and each jet's products leave across the body opposite the push on the
     * nose. Toward a target low on the horizon the turn is a start pulse blowing away from the target, a free turn with no jet,
     * and a stop pulse blowing toward it, ending before the motor lights, every pulse tick drawn as a puff ({@code
     * Exhaust.puffs}); no jet fires under power.
     */
    @Test
    void tipOverFollowsTheJets() {
        double drone = WeaponType.DRONE.spec().airframe().cruiseSpeed();
        Vec3[][] cases = {
                {new Vec3(0, 100, 1500), Vec3.ZERO}, {new Vec3(-1500, 60, -300), Vec3.ZERO}, {new Vec3(300, 60, 0), Vec3.ZERO},
                {new Vec3(-200, 50, 200), new Vec3(drone, 0, 0)}, {new Vec3(0, 50, 57 * drone), new Vec3(0, 0, -drone)}};
        for (Vec3[] c : cases) {
            Vec3 target = RAIL.add(c[0]), velocity = c[1];
            Interceptor f = new Interceptor(SPEC, UUID.randomUUID(), null, "test", RAIL, Interceptor.railDirection(RAIL, target, SPEC));
            String what = "target at " + c[0] + " flying " + velocity + ": ";
            Vec3 lastSpin = Vec3.ZERO, away = new Vec3(c[0].x, 0, c[0].z).normalize();
            List<Double> shares = new ArrayList<>();
            List<Double> sides = new ArrayList<>(), along = new ArrayList<>();
            List<Vec3> jets = new ArrayList<>();
            for (int i = 1; i <= SPEC.ejectTicks() + 20; i++) {
                Vec3 nose = f.nose();
                target = target.add(velocity);
                f.moveTo(f.steer(target, velocity));
                Vec3 spin = spin(nose, f.nose()), change = spin.subtract(lastSpin), jet = f.jet();
                // which way the nose is swinging over this tick
                Vec3 swing = lastSpin.add(spin).cross(nose);
                lastSpin = spin;
                if (SPEC.litAge(f.age()) >= 0) {
                    assertEquals(Vec3.ZERO, jet, what + "tick " + i + ": a tip-over jet fired under power");
                    continue;
                }
                double share = jet.length();
                // the nose's angular velocity changes by the jet's impulse and by nothing else
                assertEquals(share * SPEC.tipAccel(), change.length(), 0.02, what + "tick " + i + ": nose angular velocity changed by "
                        + change.length() + "°/tick with a jet of share " + share);
                if (share > 0) {
                    assertTrue(share <= 1 + 1e-9, what + "tick " + i + ": jet above full thrust");
                    assertEquals(0, jet.normalize().dot(nose), 0.05, what + "tick " + i + ": jet not across the body");
                    Vec3 push = change.cross(nose).normalize();
                    assertTrue(push.dot(jet.normalize()) < -0.99, what + "tick " + i + ": products not opposite the push on the nose");
                }
                shares.add(share);
                jets.add(jet);
                sides.add(share > 0 ? jet.normalize().dot(away) : 0);
                along.add(share > 0 && swing.lengthSqr() > 1e-12 ? jet.normalize().dot(swing.normalize()) : 0);
            }
            int first = -1, last = -1;
            for (int i = 0; i < shares.size(); i++) {
                if (shares.get(i) < 0.5) continue;
                if (first < 0) first = i;
                last = i;
            }
            assertTrue(first >= 0, what + "no jet pulse");
            // the start pulse blows against the nose's swing (away from the target), the stop pulse with it
            if (velocity.equals(Vec3.ZERO)) assertTrue(sides.get(first) < -0.9, what + "start pulse blows " + sides.get(first) + " toward the target");
            assertTrue(along.get(first) < -0.9, what + "start pulse blows " + along.get(first) + " along the swing, not against it");
            assertTrue(along.get(last) > 0.9, what + "stop pulse blows " + along.get(last) + " against the swing, not along it");
            // two short pulses and a free turn between them, not a jet held all the way up
            int quiet = 0;
            for (int i = first; i <= last; i++) if (shares.get(i) < 0.5) quiet++;
            assertTrue(quiet >= 3, what + "no free turn between the pulses: " + shares);
            assertTrue(last < SPEC.ejectTicks() - 1, what + "stop pulse still firing as the motor lights: " + shares);
            for (int i = first; i <= last; i++) {
                if (shares.get(i) >= 0.5) assertTrue(ua.zentix.incoming.client.fx.Exhaust.puffs(jets.get(i)), what + "jet " + i + " drawn without a puff");
            }
        }
    }

    /**
      * Where is Shahed via {@code tick} tick: with {@code z0} it goes on 46 blocks above SAM, in 6 blocks on the side,
      * with z −41 - dive 18° to the target at z 100.
     */
    private static Vec3 diving(double z0, int tick, double cruise, double dive) {
        double z = z0 + cruise * tick;
        if (z <= -41) return RAIL.add(6, 46, z);
        Vec3 start = RAIL.add(6, 46, -41), ground = RAIL.add(6, -1, 100);
        double s = dive * (tick - (-41 - z0) / cruise);
        return s >= start.distanceTo(ground) ? ground : start.add(ground.subtract(start).normalize().scale(s));
    }

    /**
      * Shahed GameTest {@code shootsDownHostileDrones}: he starts diving into the target behind SAM even before it
      * (from 46 blocks under 18°) and passes over SAM, descending. A missile that lands at any tick - from a target in
      * 96 blocks to SAM to a target that is already 15 blocks behind it - knocks it down to the ground: on one rail
      * with reloading, the second missile launch, when the second is already above SAM.
     */
    @Test
    void catchesDivingTargetOverhead() {
        WeaponSpec.Airframe a = WeaponType.DRONE.spec().airframe();
        // the window holds where the Shahed is when the motor lights (the SAM fires on that: Radar.atIgnition)
        double ejected = a.cruiseSpeed() * SPEC.ejectTicks();
        for (double z0 = -96 - ejected; z0 <= 15 - ejected; z0 += 0.5) {
            Interceptor f = new Interceptor(SPEC, UUID.randomUUID(), null, "test", RAIL,
                    Interceptor.railDirection(RAIL, diving(z0, 0, a.cruiseSpeed(), a.diveSpeed()), SPEC));
            int hit = -1;
            for (int tick = 1; tick <= SPEC.ejectTicks() + SPEC.fuelTicks(); tick++) {
                Vec3 prev = diving(z0, tick - 1, a.cruiseSpeed(), a.diveSpeed()), t = diving(z0, tick, a.cruiseSpeed(), a.diveSpeed());
                if (t.y <= RAIL.y) break;
                Vec3 next = f.steer(t, t.subtract(prev));
                if (f.fuze(next, prev, t, a.noseLength()) >= 0) {
                    hit = tick;
                    break;
                }
                f.moveTo(next);
            }
            assertTrue(hit > 0, "shahed in " + (z0 + ejected) + " blocks from SAM on course at ignition: the missile did not hit it to the ground");
        }
    }

    /** The fuse on the rail is not armed: the target next to the launcher does not explode the rocket at launch. */
    @Test
    void fuzeIsSafeOnTheRail() {
        Interceptor f = new Interceptor(SPEC, UUID.randomUUID(), null, "test", RAIL, new Vec3(0, 1, 0));
        Vec3 t = RAIL.add(1, 1, 0);
        for (int i = 1; i <= SPEC.ejectTicks() + SPEC.railTicks(); i++) {
            Vec3 next = f.steer(t, Vec3.ZERO);
            assertEquals(-1, f.fuze(next, t, t, 2), 0, "the fuse went off " + i + "-m tick launch");
            f.moveTo(next);
        }
        Vec3 next = f.steer(f.position().add(1, 0, 0), Vec3.ZERO);
        assertTrue(f.fuze(next, f.position().add(1, 0, 0), f.position().add(1, 0, 0), 2) >= 0, "after launch the fuse did not arm");
    }

    /**
      * The fuse explodes the rocket at the moment of closest approach: it has entered the radius, but is still getting
      * closer - waits for the next tick and explodes where it is closest; flying further than the radius does not break
      * (there is no dice roll, the target flies further).
     */
    @Test
    void fuzeFiresAtClosestApproachWithinRadius() {
        Interceptor f = new Interceptor(SPEC, UUID.randomUUID(), null, "test", RAIL, new Vec3(1, 0, 0));
        // the fuse is cocked behind the rail
        for (int i = 1; i <= SPEC.ejectTicks() + SPEC.railTicks() + 1; i++) f.moveTo(f.steer(RAIL.add(1000, 0, 0), Vec3.ZERO));
        Vec3 p0 = f.position(), step = new Vec3(14, 0, 0);
        Vec3 near = p0.add(16, 3, 0), wide = p0.add(16, SPEC.fuse() + 2, 0);
        // end of tick - 3,6 block from the target, but approach is still in progress: wait
        assertEquals(-1, f.fuze(p0.add(step), near, near, 0), 0);
        assertEquals(-1, f.fuze(p0.add(step), wide, wide, 0), 0);
        f.moveTo(p0.add(step));
        double s = f.fuze(p0.add(step).add(step), near, near, 0);
        assertEquals(2.0 / 14, s, 1e-9, "gap - at the nearest point, 3 blocks from the target");
        assertEquals(-1, f.fuze(p0.add(step).add(step), wide, wide, 0), 0, "flying beyond the fuse radius is not a rupture");
    }

    /**
      * launch: SAM rocket - vertically out of the container, rocket with an inclined rail - upward at its angle towards
      * the target; the first tick the course does not change, during acceleration the speed increases.
     */
    @Test
    void leavesTheRailUpwards() {
        Vec3 target = RAIL.add(-800, 50, 600);
        Vec3 dir = Interceptor.railDirection(RAIL, target, SPEC);
        assertEquals(0, dir.subtract(0, 1, 0).length(), 1e-9, "SAM launches vertically");
        InterceptorSpec inclined = new InterceptorSpec(SPEC.radarRange(), SPEC.engageRange(), SPEC.railTicks(), 65, SPEC.launchSpeed(), SPEC.gameBoostTicks(), SPEC.gameBoostAccel(),
                SPEC.gameMaxSpeed(), SPEC.lateralG(), SPEC.bodyRate(), SPEC.bodyAccel(), SPEC.fuelTicks(), SPEC.fuse(), SPEC.noseLength(), SPEC.passport());
        Vec3 slant = Interceptor.railDirection(RAIL, target, inclined);
        assertEquals(65, Math.toDegrees(Math.asin(slant.y)), 1e-9);
        assertEquals(Math.atan2(600, -800), Math.atan2(slant.z, slant.x), 1e-9);
        Interceptor f = new Interceptor(SPEC, UUID.randomUUID(), null, "test", RAIL, dir);
        Vec3 rail = f.direction();
        double speed = f.speed();
        // cold ejection: up the rail course, unpowered, slowing under gravity, lit 30 m up at the rail exit speed (litAge 0 is powered)
        for (int i = 1; i < SPEC.ejectTicks(); i++) {
            f.moveTo(f.steer(target, Vec3.ZERO));
            assertEquals(rail, f.direction(), "ejection course");
            assertTrue(f.speed() < speed, "unpowered ejection slows");
            speed = f.speed();
        }
        assertEquals(RAIL.y + InterceptorSpec.EJECT_HEIGHT, f.position().y, 1.5, "lit about 30 m up");
        assertEquals(SPEC.launchSpeed(), f.speed(), 2 * Ballistics.GRAVITY, "lit at the rail exit speed");
        for (int i = 1; i <= SPEC.railTicks(); i++) {
            f.moveTo(f.steer(target, Vec3.ZERO));
            assertEquals(rail, f.direction(), "rail course");
            assertTrue(f.speed() > speed);
            speed = f.speed();
        }
        for (int i = SPEC.railTicks() + 1; i <= SPEC.fuelTicks(); i++) f.moveTo(f.steer(target, Vec3.ZERO));
        // the motor maintains the highest speed; in the climb to the target above SAM - without exchanging altitude for
        // speed per tick
        assertEquals(SPEC.maxSpeed(), f.speed(), ua.zentix.incoming.strike.WeaponSpec.Handling.TRADE * Ballistics.GRAVITY, "after acceleration - highest speed");
    }
}
