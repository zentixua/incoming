package ua.zentix.incoming.guidance;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponSpec;

import java.util.Locale;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Shahed-136's nose pitches into its dive without a step: the pitch acceleration (the change of the pitch rate from
 * tick to tick) stays within what the airframe's load onset rate gives at its speed, j / v (plus the turn the same
 * load gains as the speed changes, a·Δv / v²)
 * ({@link WeaponSpec.Handling#loadRate}), over whole flights from every side, direct and routed, flat and hilly.
 * Without the rate (the lag alone) the first dive tick takes 0.283 of the whole dive load at once, ~760 °/s² at cruise
 * speed.
 */
class DiveOnsetTest {
    private static final int FLIGHTS = 80;

    @Tag("manual")
    @Test
    void pitchAccelerationStaysWithinTheAirframe() {
        WeaponSpec.Airframe air = WeaponSpec.DRONE.airframe();
        double jerk = air.handling().dive().jerk();
        double worst = 0, worstDive = 0, worstShare = 0;
        String where = "";
        int hits = 0;
        for (int i = 0; i < FLIGHTS; i++) {
            SplittableRandom r = new SplittableRandom(i * 7919L + 3);
            double hill = r.nextBoolean() ? 0 : r.nextDouble(10, 40);
            AutopilotPropertiesTest.Ground ground = (x, z) -> 64 + hill * Math.sin(x / 90.0) * Math.cos(z / 70.0);
            Vec3 aim = new Vec3(r.nextDouble(-8, 8), 0, r.nextDouble(-8, 8));
            aim = new Vec3(aim.x, ground.at(aim.x, aim.z) + 0.5, aim.z);
            double bearing = r.nextDouble(Math.PI * 2), distance = r.nextDouble(250, 1500);
            Vec3 start = new Vec3(aim.x + Math.sin(bearing) * distance, 0, aim.z + Math.cos(bearing) * distance);
            DroneAutopilot drone = new DroneAutopilot(air);
            start = new Vec3(start.x, drone.airborneAltitude(start, aim, ground.at(start.x, start.z)), start.z);
            AutopilotPropertiesTest.Model c = new AutopilotPropertiesTest.Model(ground, start, air.cruiseSpeed());
            Route route = null;
            if (r.nextBoolean()) {
                Vec3 direct = aim.subtract(start);
                double turn = r.nextDouble(-Math.PI / 3, Math.PI / 3);
                Vec3 approach = new Vec3(direct.x * Math.cos(turn) - direct.z * Math.sin(turn), 0, direct.x * Math.sin(turn) + direct.z * Math.cos(turn));
                route = Route.plan(start, aim, approach, distance * r.nextDouble(1, 1.5), WeaponSpec.DRONE.finalLeg(), r.nextBoolean() ? 1 : -1,
                        air.turnRadius(air.cruiseSpeed()));
            }
            Vec3 first = route != null && route.current() != null ? route.current() : aim;
            c.flight.set(FlightController.anglesTo(start, new Vec3(first.x, start.y, first.z))[0], 0);
            double lastPitch = c.flight.pitch(), lastRate = Double.NaN;
            for (c.tick = 0; c.tick < 20_000; c.tick++) {
                Vec3 nav = aim;
                if (route != null) {
                    route.update(c.pos, c.speed, air.handling(), aim);
                    Vec3 wp = route.current();
                    if (wp != null) nav = new Vec3(wp.x, aim.y, wp.z);
                }
                boolean finalLeg = route == null || route.finished();
                double speed = c.speed;
                drone.fly(c, aim, nav, finalLeg);
                double pitch = c.flight.pitch(), rate = pitch - lastPitch;
                lastPitch = pitch;
                // At the ±89° stop the nose stops turning outright: that is the stop, not the airframe's response.
                boolean free = Math.abs(pitch) < FlightController.MAX_PITCH - 0.5;
                if (free && !Double.isNaN(lastRate)) {
                    double accel = Math.abs(rate - lastRate);
                    // rate = a / v: the load changes by at most j a tick, and the same load turns faster as the speed falls
                    double v = Math.max(Math.min(speed, c.speed), WeaponSpec.MIN_SPEED);
                    double bound = Math.toDegrees(jerk / v + Math.abs(c.flight.normal() * (c.speed - speed)) / (v * v));
                    if (accel > worst) {
                        worst = accel;
                        where = String.format(Locale.ROOT, "flight %d tick %d %s pitch %.1f speed %.2f", i, c.tick, c.phase, pitch, speed);
                    }
                    if (c.phase == FlightPhase.TERMINAL) worstDive = Math.max(worstDive, accel);
                    worstShare = Math.max(worstShare, accel / bound);
                }
                lastRate = free ? rate : Double.NaN;
                if (finalLeg && c.pos.distanceTo(aim) <= c.speed + air.reachPad()) {
                    hits++;
                    break;
                }
                c.pos = c.pos.add(c.flight.forward().scale(c.speed));
                if (c.pos.y < ground.at(c.pos.x, c.pos.z)) {
                    if (c.pos.distanceTo(aim) <= c.speed + air.reachPad()) hits++;
                    break;
                }
            }
        }
        System.out.printf(Locale.ROOT, "DiveOnsetTest: worst pitch acceleration %.0f °/s² (%s), in the dive %.0f °/s², %.2f of the airframe's j/v; %d of %d hit%n",
                worst * 400, where, worstDive * 400, worstShare, hits, FLIGHTS);
        assertTrue(worstShare <= 1.001, String.format(Locale.ROOT, "pitch acceleration %.2f of j/v at %s", worstShare, where));
        assertTrue(hits == FLIGHTS, hits + " of " + FLIGHTS + " hit");
    }
}
