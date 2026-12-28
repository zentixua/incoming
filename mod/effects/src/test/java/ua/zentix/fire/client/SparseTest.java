package ua.zentix.fire.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** What the fallback fire shows of a fire of many thousand blocks. */
class SparseTest {
    private static final int MOST = 4000, WIDE = 90;

    /** A burning square round the eye, a block to each square metre: 32 400 of them. */
    private static int[] square() {
        int[] burn = new int[Sparse.RINGS];
        for (int x = -WIDE; x < WIDE; x++) for (int z = -WIDE; z < WIDE; z++) burn[Sparse.ring(x * x + z * z)]++;
        return burn;
    }

    private static long at(int x, int z) {
        // as the game packs a place
        return (long) x << 38 | (z & 0x3FFFFFFL) << 12 | 64;
    }

    @Test
    void theFarEdgeBurnsToo() {
        double all2 = Sparse.all(square(), 0, MOST);
        int shown = 0, near = 0, missing = 0;
        boolean[] edge = new boolean[36];
        for (int x = -WIDE; x < WIDE; x++) for (int z = -WIDE; z < WIDE; z++) {
            double d2 = x * x + z * z;
            boolean seen = Sparse.shown(at(x, z), d2, all2);
            if (seen) shown++;
            if (d2 < 12 * 12) {
                near++;
                if (!seen) missing++;
            }
            if (seen && d2 > 70 * 70) edge[(int) ((Math.atan2(z, x) + Math.PI) / (2 * Math.PI) * 35.999)] = true;
        }
        assertTrue(shown <= MOST * 1.05 && shown > MOST * .85, "shown " + shown);
        assertTrue(near > 400 && missing == 0, missing + " of " + near + " beside the eye are not shown");
        for (int i = 0; i < edge.length; i++) assertTrue(edge[i], "no flame beyond 70 m towards " + i * 10 + " degrees");
    }

    @Test
    void aSmallFireIsShownWhole() {
        int[] burn = new int[Sparse.RINGS];
        burn[Sparse.ring(100 * 100)] = MOST;
        double all2 = Sparse.all(burn, 0, MOST);
        for (int i = 0; i < 1000; i++) assertTrue(Sparse.shown(i * 31L, 100 * 100, all2));
    }

    @Test
    void aHeapAtOnesFeetIsThinnedToo() {
        int[] burn = new int[Sparse.RINGS];
        burn[0] = 50_000;
        assertTrue(Sparse.shown(burn, Sparse.all(burn, 0, MOST)) <= MOST);
    }

    /** One that is shown stays while the eye comes nearer, and the limit does not swing with a few blocks more or less. */
    @Test
    void flamesDoNotComeAndGo() {
        Random r = new Random(1);
        for (int i = 0; i < 1000; i++) {
            long at = r.nextLong();
            boolean was = false;
            for (double d = 250; d > 1; d *= .97) {
                boolean now = Sparse.shown(at, d * d, 200);
                assertTrue(now || !was);
                was = now;
            }
        }
        int[] burn = square();
        double all2 = Sparse.all(burn, 0, MOST);
        for (int i = 0; i < 50; i++) {
            burn[20] += i % 2 == 0 ? 60 : -60;
            double now = Sparse.all(burn, all2, MOST);
            if (i > 0) assertEquals(all2, now);
            all2 = now;
        }
    }

    @Test
    void ringsAreInOrder() {
        for (double d2 = 1; d2 < 1 << 16; d2 *= 1.1) {
            int ring = Sparse.ring(d2);
            assertTrue(Sparse.begins(ring) <= (float) d2 && Sparse.begins(ring + 1) > d2, d2 + " in ring " + ring);
        }
        assertEquals(0, Sparse.ring(0));
    }
}
