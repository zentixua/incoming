package ua.zentix.incoming.util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GridWalkTest {
    /** By squares the walk is the same: every cell in its order, and with squares left out only theirs are missing (lines through exact corners aside). */
    @Test
    void squaresHoldTheSameCells() {
        SplittableRandom r = new SplittableRandom(5);
        for (int run = 0; run < 5000; run++) {
            double ax = r.nextDouble(-300, 300), az = r.nextDouble(-300, 300);
            double bx = run % 7 == 0 ? ax : ax + r.nextDouble(-200, 200), bz = run % 11 == 0 ? az : az + r.nextDouble(-200, 200);
            int unwanted = run % 5;
            List<Long> want = new ArrayList<>(), got = new ArrayList<>();
            GridWalk.walk(ax, az, bx, bz, 1, (x, z) -> {
                if (wanted(x >> 4, z >> 4, unwanted)) want.add(key(x, z));
                return true;
            });
            double[] last = {0};
            GridWalk.walkSquares(ax, az, bx, bz, 4, new GridWalk.Squares() {
                @Override
                public boolean enter(int x, int z, double t) {
                    if (t < last[0] || t > 1) throw new AssertionError("back along the line: " + last[0] + " to " + t);
                    last[0] = t;
                    return wanted(x, z, unwanted);
                }

                @Override
                public void visit(int x, int z) {
                    got.add(key(x, z));
                }
            });
            assertEquals(want, got, ax + " " + az + " to " + bx + " " + bz);
        }
    }

    private static boolean wanted(int x, int z, int unwanted) {
        return unwanted == 0 || Math.floorMod(x * 3 + z, unwanted + 1) == 0;
    }

    private static long key(int x, int z) {
        return (long) x << 32 | z & 0xffffffffL;
    }
}
