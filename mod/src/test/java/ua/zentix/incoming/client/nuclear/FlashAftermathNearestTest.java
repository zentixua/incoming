package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The order in which the flash's surroundings are looked over ({@link FlashAftermath#nearest}): every square in reach once, the nearest first, west and north of zero too. */
class FlashAftermathNearestTest {
    @Test
    void everySquareInReachOnceNearestFirst() {
        for (Vec3 eye : new Vec3[]{new Vec3(3.2, 70, 9.9), new Vec3(-1000.5, 70, -7.25)}) for (double most : new double[]{40, Double.POSITIVE_INFINITY}) {
            Set<Long> seen = new HashSet<>();
            double last = 0;
            for (long at : FlashAftermath.nearest(eye, 6, 9, most)) {
                double far = Math.hypot(((int) (at >> 32) + .5) * 6 - eye.x, ((int) at + .5) * 6 - eye.z);
                assertTrue(far >= last && far <= most);
                assertTrue(seen.add(at));
                last = far;
            }
            int all = 0;
            for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++)
                if (Math.hypot((Math.floor(eye.x / 6) + x + .5) * 6 - eye.x, (Math.floor(eye.z / 6) + z + .5) * 6 - eye.z) <= most) all++;
            assertEquals(all, seen.size());
        }
    }
}
