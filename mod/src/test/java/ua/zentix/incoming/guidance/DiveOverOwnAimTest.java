package ua.zentix.incoming.guidance;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.strike.WeaponSpec;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A Shahed routed through its own aim point (the scene bench's salvo, {@link ParkedFlightTest}) passes the point and
 * starts its final leg with the aim almost below. Turning from path angle γ to vertical takes R·(1 − sin γ) of
 * horizontal travel (R = v²/a at the dive load): with less horizontal range than that left, the dive would pass over the
 * aim and come down beside it, so the flight flies on and comes back ({@link Autopilot#next}). Every flight hits.
 */
class DiveOverOwnAimTest {
    @Test
    void viaItsOwnAimHits() {
        WeaponSpec.Airframe air = WeaponSpec.DRONE.airframe();
        List<String> misses = new ArrayList<>();
        int n = 0;
        for (long s = 0; s < 80; s += 2) {
            n++;
            List<Vec3> path = ParkedFlightTest.fly(false, s, ParkedFlightTest.Copy.NONE);
            Vec3 aim = ParkedFlightTest.aim(s), end = path.getLast();
            double miss = end.distanceTo(aim);
            if (miss > air.cruiseSpeed() * 2 + air.reachPad()) {
                misses.add(String.format(Locale.ROOT, "seed %d: ended %.1f blocks from the aim (%.1f aside, %.1f above)", s, miss,
                        Math.hypot(end.x - aim.x, end.z - aim.z), end.y - aim.y));
            }
        }
        assertTrue(misses.isEmpty(), misses.size() + " of " + n + " flights missed:\n" + String.join("\n", misses));
    }
}
