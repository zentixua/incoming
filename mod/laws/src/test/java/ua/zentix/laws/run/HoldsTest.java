package ua.zentix.laws.run;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import ua.zentix.laws.core.At;

/** Until when a block has a way to the ground ({@link Holds}). */
class HoldsTest {
    private static final long E = Holds.EVER, NO = Holds.NONE;

    /** {@code at}: x, y, goes, by block; all in one plane, ground under y = 0. */
    private static long[] until(long[][] of) {
        return until(of, -1);
    }

    private static long[] until(long[][] of, int loose) {
        long[] at = new long[of.length], goes = new long[of.length];
        Map<Long, Integer> index = new HashMap<>();
        for (int i = 0; i < of.length; i++) {
            at[i] = At.of((int) of[i][0], (int) of[i][1], 0);
            goes[i] = of[i][2];
            index.put(at[i], i);
        }
        return Holds.until(at, index, goes, i -> At.y(at[i]) == 0, i -> i == loose);
    }

    /** A post goes in tick 5, what is on it was to be pressed out in tick 40, and what lies on that never. */
    @Test
    void nothingWaitsInTheAirForItsOwnMoment() {
        assertArrayEquals(new long[]{5, 5, 5}, until(new long[][]{{0, 0, 5}, {0, 1, 40}, {0, 2, E}}));
    }

    /** Two posts and a beam: it has a way until the later one goes, each part of it until what is between has gone. */
    @Test
    void theLastWayCounts() {
        assertArrayEquals(new long[]{5, 9, 9, 9, 9}, until(new long[][]{{0, 0, 5}, {0, 1, E}, {1, 1, E}, {2, 1, E}, {2, 0, 9}}));
        // the beam breaks in its middle first
        assertArrayEquals(new long[]{5, 7, 7, 9, 9}, until(new long[][]{{0, 0, 5}, {0, 1, E}, {1, 1, 7}, {2, 1, E}, {2, 0, 9}}));
    }

    /** What hung in the air as it was found is nobody's to bring down. */
    @Test
    void whatNeverHadAWayIsLeft() {
        assertArrayEquals(new long[]{E, NO, NO}, until(new long[][]{{0, 0, E}, {5, 5, E}, {6, 5, 8}}));
    }

    /** Blocks that touch along an edge hold each other where they were built so, and not because what joined them has gone. */
    @Test
    void anEdgeHoldsOnlyWhereItWasBuilt() {
        assertArrayEquals(new long[]{E, E}, until(new long[][]{{0, 0, E}, {1, 1, E}}));
        assertArrayEquals(new long[]{E, 6, 6}, until(new long[][]{{0, 0, E}, {0, 1, 6}, {1, 1, E}}));
        // a fence between them was never what held them
        assertArrayEquals(new long[]{E, 6, E}, until(new long[][]{{0, 0, E}, {0, 1, 6}, {1, 1, E}}, 1));
    }
}
