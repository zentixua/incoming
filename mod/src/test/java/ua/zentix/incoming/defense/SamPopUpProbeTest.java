package ua.zentix.incoming.defense;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;

import java.util.UUID;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Cold-launch minimum range (review #858 probe): the missile lights only 27 ticks after launch, 30 m up, while a Shahed covers ~57 blocks.
 * Which close positions are still caught: a Shahed diving at the SAM (46 m up, dive from 41 blocks out) is caught from launch-time
 * positions 34 blocks or more before the SAM, one passing over at 45 m from 19.5 blocks; closer than 19 blocks neither is (the
 * guide's "about 35 blocks"). The paths are {@code InterceptorFlightTest}'s.
 */
class SamPopUpProbeTest {
    /** Launch-time distance before the SAM from which every Shahed is caught, blocks (the guide: "about 35 blocks"). */
    static final double CAUGHT_FROM = 34;
    /** Launch-time distance inside which none is, blocks. */
    static final double LOST_WITHIN = 19;
    static final InterceptorSpec SPEC = InterceptorSpec.SAM;
    static final Vec3 RAIL = new Vec3(0.5 - 0.33, 64 + 3.25, 0.5 - 0.33);

    static Vec3 diving(double z0, int tick, double cruise, double dive) {
        double z = z0 + cruise * tick;
        if (z <= -41) return RAIL.add(6, 46, z);
        Vec3 start = RAIL.add(6, 46, -41), ground = RAIL.add(6, -1, 100);
        double s = dive * (tick - (-41 - z0) / cruise);
        return s >= start.distanceTo(ground) ? ground : start.add(ground.subtract(start).normalize().scale(s));
    }
    static Vec3 overhead(double z0, int tick, double height, double cruise, double dive) {
        double z = z0 + cruise * tick;
        if (z <= 0) return RAIL.add(6, height, z);
        Vec3 start = RAIL.add(6, height, 0), ground = RAIL.add(6, -1, 100);
        double s = dive * (tick + z0 / cruise);
        return s >= start.distanceTo(ground) ? ground : start.add(ground.subtract(start).normalize().scale(s));
    }
    static boolean hit(BiFunction<Double, Integer, Vec3> path, double z0, double half) {
        Interceptor f = new Interceptor(SPEC, UUID.randomUUID(), null, "probe", RAIL, Interceptor.railDirection(RAIL, path.apply(z0, 0), SPEC));
        for (int tick = 1; tick <= SPEC.ejectTicks() + SPEC.fuelTicks(); tick++) {
            Vec3 prev = path.apply(z0, tick - 1), t = path.apply(z0, tick);
            if (t.y <= RAIL.y) return false;
            Vec3 next = f.steer(t, t.subtract(prev));
            if (f.fuze(next, prev, t, half) >= 0) return true;
            f.moveTo(next);
        }
        return false;
    }
    @Test
    void closePositionsCaughtAndLost() {
        WeaponSpec.Airframe a = WeaponType.DRONE.spec().airframe();
        BiFunction<Double, Integer, Vec3> dive = (z, t) -> diving(z, t, a.cruiseSpeed(), a.diveSpeed());
        BiFunction<Double, Integer, Vec3> over = (z, t) -> overhead(z, t, 45, a.cruiseSpeed(), a.diveSpeed());
        for (double z0 = -160; z0 <= 15; z0 += 0.5) {
            for (var path : java.util.List.of(dive, over)) {
                boolean caught = hit(path, z0, a.noseLength());
                String which = (path == dive ? "diving" : "level") + " Shahed " + (-z0) + " blocks before the SAM at launch";
                if (z0 <= -CAUGHT_FROM) assertTrue(caught, which + ": not caught");
                if (z0 >= -LOST_WITHIN) assertFalse(caught, which + ": caught inside the stated minimum range; update the guide");
            }
        }
    }
}
