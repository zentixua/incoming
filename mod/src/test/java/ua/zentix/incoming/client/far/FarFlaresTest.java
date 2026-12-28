package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.guidance.Ballistics;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Decoy flares ({@link FarFlares}): a pair parts to both sides, falls behind the missile and sinks at a steady speed. */
class FarFlaresTest {
    @AfterEach
    void clear() {
        FarFlares.reset();
    }

    @Test
    void pairPartsFallsBehindAndSinks() {
        Vec3 v = new Vec3(0, 0, -8);
        FarFlares.pair(new Vec3(100, 300, 50), v, new Random(1)::nextDouble);
        assertEquals(2, FarFlares.burning().size());
        double[] a = new double[3], b = new double[3];
        var left = FarFlares.burning().get(0);
        var right = FarFlares.burning().get(1);
        FarFlares.at(left, 0, a);
        assertEquals(300, a[1], 1e-9, "starts at the missile");
        FarFlares.at(left, 40, a);
        FarFlares.at(right, 40, b);
        assertTrue((a[0] - 100) * (b[0] - 100) < 0, "one to each side: " + a[0] + ", " + b[0]);
        assertTrue(a[2] > 50 - 8 * 40 * 0.5, "falls behind the missile: " + a[2]);
        assertTrue(a[1] < 300 && b[1] < 300, "sinks: " + a[1] + ", " + b[1]);
        double terminal = Ballistics.GRAVITY / FarFlares.DRAG;
        FarFlares.at(left, 400, a);
        FarFlares.at(left, 401, b);
        assertEquals(terminal, a[1] - b[1], 0.01 * terminal, "steady sinking speed, blocks/tick");
        assertTrue(left.life >= FarFlares.LIFE && left.life <= FarFlares.LIFE + FarFlares.LIFE_SPREAD, "life " + left.life);
    }
}
