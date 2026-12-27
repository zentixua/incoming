package ua.zentix.incoming.guidance;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbitTest {
    private static final Vec3 CENTER = Vec3.ZERO;
    /** Loitering: 1.6 block/tick. */
    private static final double SPEED = 1.6;
    /** The Lancet's cruise heading loop and airframe. */
    private static final Autopilot.Turn TURN = Autopilot.Turn.cruise(ua.zentix.incoming.strike.WeaponSpec.LOITER.airframe().handling());

    private static final ua.zentix.incoming.strike.WeaponSpec.Handling H = ua.zentix.incoming.strike.WeaponSpec.LOITER.airframe().handling();
    private static final ua.zentix.incoming.strike.WeaponSpec.Airframe AIR = ua.zentix.incoming.strike.WeaponSpec.LOITER.airframe();

    /**
     * All radii chosen by the patroller about a still target (the spread of {@link
     * ua.zentix.incoming.strike.WeaponSpec.Airframe#orbitRadius}), both directions of flight, approach from 12 sides, from 60–600 blocks
     *  and with a course past the center to ±40°: entering the circle, and then the craft maintains its line within {@link Orbit#TOLERANCE}.
     */
    @Tag("manual")
    @Test
    void capturesAndHoldsCircleFromAnyApproach() {
        double worst = 0;
        String where = "";
        double spread = H.loiter().orbitSpread();
        for (double share = 1; share <= 1 + spread + 1e-9; share += spread / 4) {
            double radius = AIR.orbitRadius(0, share);
            for (int side : new int[]{1, -1}) {
                for (int dir = 0; dir < 12; dir++) {
                    for (double start : new double[]{60, 150, 600}) {
                        for (double miss : new double[]{-40, 0, 40}) {
                            double a = Math.toRadians(dir * 30);
                            Vec3 pos = new Vec3(Math.sin(a) * start, 0, Math.cos(a) * start);
                            Orbit orbit = new Orbit(radius, side);
                            FlightController flight = new FlightController(FlightController.anglesTo(pos, CENTER)[0] + (float) miss, 0);
                            int captured = -1;
                            for (int t = 0; t < 1500; t++) {
                                orbit.steer(flight, pos, CENTER, Vec3.ZERO, SPEED, TURN);
                                pos = pos.add(flight.forward().scale(SPEED));
                                if (captured < 0 && orbit.captured(pos, CENTER, Vec3.ZERO, SPEED, flight.yaw())) captured = t;
                                if (captured >= 0 && Math.abs(orbit.offset(pos, CENTER)) > Math.abs(worst)) {
                                    worst = orbit.offset(pos, CENTER);
                                    where = "R=" + radius + " side=" + side + " dir=" + dir * 30 + " start=" + start + " miss=" + miss;
                                }
                            }
                            assertTrue(captured >= 0 && captured < (start + 300) / SPEED,
                                    "did not enter the circle: R=" + radius + " side=" + side + " dir=" + dir * 30 + " start=" + start + " miss=" + miss);
                        }
                    }
                }
            }
        }
        assertTrue(Math.abs(worst) <= Orbit.TOLERANCE, "left the circle " + worst + ": " + where);
    }

    /**
     * The circle follows the target's present speed ({@link Orbit#easeTargetSpeed}), as {@code LoiterEntity} flies it:
     * a target sprinting (0.28 blocks/tick) widens the circle and the craft holds it; once the target stops, the circle
     * returns to the still-target radius within a few turn times (r / v); a one-tick 8-block hop moves it by less than
     * two blocks. The tracker smooths the target's steps by 0.3 per tick ({@code TargetTracker}).
     */
    @Test
    void circleFollowsTheTargetsPresentSpeed() {
        double still = AIR.orbitRadius(0, 1), sprint = AIR.orbitRadius(0.28, 1);
        assertTrue(sprint > still, "a sprinting target widens the circle: " + sprint + " vs " + still);
        for (int side : new int[]{1, -1}) {
            Vec3 center = Vec3.ZERO, pos = new Vec3(still, 0, 0), vel = Vec3.ZERO;
            FlightController flight = new FlightController((float) (FlightController.anglesTo(pos, center)[0] - side * 90.0), 0);
            double eased = 0, worst = 0, widest = 0, radius = still;
            int sprintEnd = 600, stopEnd = sprintEnd + (int) Math.ceil(5 * still / SPEED);
            for (int t = 0; t < stopEnd + 400; t++) {
                Vec3 step = t < sprintEnd ? new Vec3(0.28, 0, 0) : t == stopEnd + 200 ? new Vec3(8, 0, 0) : Vec3.ZERO;
                center = center.add(step);
                vel = vel.lerp(step, 0.3);
                eased = Orbit.easeTargetSpeed(eased, vel.horizontalDistance(), radius, SPEED);
                radius = AIR.orbitRadius(eased, 1);
                Orbit orbit = new Orbit(radius, side);
                orbit.steer(flight, pos, center, vel, SPEED, TURN);
                pos = pos.add(flight.forward().scale(SPEED));
                if (t > 100) worst = Math.max(worst, Math.abs(orbit.offset(pos, center)));
                if (t < stopEnd + 200) widest = Math.max(widest, radius);
                if (t == stopEnd) {
                    assertTrue(Math.abs(radius - still) < 1, "side " + side + ": circle after the stop " + radius + ", still " + still);
                }
                if (t > stopEnd + 200) {
                    assertTrue(Math.abs(radius - still) < 2, "side " + side + ": a hop moved the circle to " + radius);
                }
            }
            assertTrue(widest > sprint - 1, "side " + side + ": circle about the sprinting target " + widest + ", needs " + sprint);
            assertTrue(worst <= Orbit.TOLERANCE, "side " + side + ": left the circle by " + worst);
        }
    }

    /** Flight side: +1 and −1 are circling in different directions (heading speed of different sign). */
    @Test
    void sideSetsDirection() {
        for (int side : new int[]{1, -1}) {
            Orbit orbit = new Orbit(40, side);
            Vec3 pos = new Vec3(0, 0, -40);
            FlightController flight = new FlightController((float) (FlightController.anglesTo(pos, CENTER)[0] - side * 90.0), 0);
            double turned = 0;
            for (int t = 0; t < 100; t++) {
                float before = flight.yaw();
                orbit.steer(flight, pos, CENTER, Vec3.ZERO, SPEED, TURN);
                pos = pos.add(flight.forward().scale(SPEED));
                turned += net.minecraft.util.Mth.wrapDegrees(flight.yaw() - before);
            }
            assertTrue(turned * side > 100, "side " + side + ": turned to " + turned);
        }
    }

    /**
     * The center goes (target - mob or player, 0.1–0.6 block/tick, straight or in a circle): craft enters a circle around
     *  him and keeps his line the same as that of a stationary one; at the target, which quickly circles itself (the player is in flight), -
     *  is twice as free: the course field does not predict its turns.
     */
    @Test
    void followsMovingCenter() {
        for (double v : new double[]{0.1, 0.3, 0.6}) {
            for (boolean circling : new boolean[]{false, true}) {
                for (int side : new int[]{1, -1}) {
                    Orbit orbit = new Orbit(AIR.orbitRadius(v, 1), side);
                    Vec3 center = Vec3.ZERO, pos = new Vec3(300, 0, -200);
                    FlightController flight = new FlightController(FlightController.anglesTo(pos, center)[0], 0);
                    int captured = -1;
                    double worst = 0;
                    for (int t = 0; t < 2000; t++) {
                        double heading = circling ? t * v / 16 : 0.7;
                        Vec3 vel = new Vec3(Math.cos(heading) * v, 0, Math.sin(heading) * v);
                        center = center.add(vel);
                        orbit.steer(flight, pos, center, vel, SPEED, TURN);
                        pos = pos.add(flight.forward().scale(SPEED));
                        if (captured < 0 && orbit.captured(pos, center, vel, SPEED, flight.yaw())) captured = t;
                        if (captured >= 0) worst = Math.max(worst, Math.abs(orbit.offset(pos, center)));
                    }
                    String what = "v=" + v + (circling ? " in a circle" : " straight") + " side=" + side;
                    assertTrue(captured >= 0 && captured < 600, "didn't make it to the circle: " + what);
                    double allowed = circling && v > 0.3 ? 2 * Orbit.TOLERANCE : Orbit.TOLERANCE;
                    assertTrue(worst <= allowed, "left the circle " + worst + ": " + what);
                }
            }
        }
    }
}
