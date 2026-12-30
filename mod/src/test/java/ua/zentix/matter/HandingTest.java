package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;

import static org.junit.jupiter.api.Assertions.*;

/** The driver's compiling, one program at a time and each waited for, left the first burst of a new player without dust for 40 s. */
class HandingTest {
    private static final int ALL = 55;

    /** A driver that is at a program for {@code turns} turns of the game, with as many threads as it is given programs. */
    private static final class Driver {
        final ArrayDeque<Integer> at = new ArrayDeque<>(); int given, most, now; final int turns;
        Driver(int turns) { this.turns = turns; }
        boolean next() { if (given == ALL) return false; given++; at.add(now + turns); most = Math.max(most, at.size()); return true; }
        int coming() { at.removeIf(t -> t <= now); return at.size(); }
        int runs(Handing h, boolean apart, long each) {
            for (; now < 10_000; now++) { long[] spent = {0}; if (h.on(() -> { spent[0] += each; return next(); }, this::coming, apart, () -> spent[0])) return now; }
            return fail("they never came");
        }
    }

    @Test
    void severalAreUnderWayAtOnce() {
        Driver d = new Driver(10); int turns = d.runs(new Handing(), true, 1000);
        assertEquals(ALL, d.given); assertEquals(Handing.ABREAST, d.most, "threads are left to the game's own"); assertTrue(turns <= 10 * (ALL / Handing.ABREAST + 1), turns + " turns");
    }

    /** All that a driver has in its cache are there in one turn. */
    @Test
    void whatItKnowsIsThereAtOnce() { assertEquals(0, new Driver(0).runs(new Handing(), true, 1000)); }

    /** A driver that holds the thread for each gets one a turn, and no frame gets two. */
    @Test
    void whatHoldsTheThreadIsOneATurn() {
        assertEquals(ALL, new Driver(0).runs(new Handing(), false, 1000)); assertEquals(ALL, new Driver(0).runs(new Handing(), true, Handing.TURN + 1));
    }

    @Test
    void nothingIsReadyWhileOneIsMissing() {
        Handing h = new Handing(); int[] left = {1};
        assertFalse(h.on(() -> false, () -> left[0], true, () -> 0)); left[0] = 0; assertTrue(h.on(() -> false, () -> left[0], true, () -> 0));
    }
}
