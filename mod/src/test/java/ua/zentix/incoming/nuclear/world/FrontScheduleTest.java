package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FrontScheduleTest {
    /** Like {@code ChunkPos.asLong}. */
    private static long chunk(int x, int z) {
        return (long) x & 0xFFFFFFFFL | ((long) z & 0xFFFFFFFFL) << 32;
    }

    private static long[] sorted(LongArrayList chunks) {
        long[] out = chunks.toLongArray();
        java.util.Arrays.sort(out);
        return out;
    }

    /** Section DH - 4×4 chunk from a multiple of 4, and along negative coordinates too; the middle is in blocks. */
    @Test
    void sectionsAreFourByFourChunks() {
        assertEquals(chunk(0, 0), FrontSchedule.section(chunk(3, 0)));
        assertEquals(chunk(1, 0), FrontSchedule.section(chunk(4, 3)));
        assertEquals(chunk(-1, -1), FrontSchedule.section(chunk(-1, -4)));
        assertEquals(chunk(-2, 0), FrontSchedule.section(chunk(-5, 2)));
        assertEquals(32.0, FrontSchedule.middle(0));
        assertEquals(-32.0, FrontSchedule.middle(-1));
        assertEquals(96.0, FrontSchedule.middle(1));
    }

    /** Sections - by deadline; chunks of sections - together; before the deadline - nothing. */
    @Test
    void sectionsGoWholeInOrderOfTheirTime() {
        FrontSchedule s = new FrontSchedule();
        s.add(chunk(5, 0), 20);
        s.add(chunk(0, 0), 10);
        s.add(chunk(1, 2), 10);
        s.add(chunk(6, 1), 20);
        assertEquals(4, s.size());
        assertNull(s.head(9, c -> 0));
        LongArrayList first = s.head(10, c -> 0);
        assertEquals(2, first.size());
        assertTrue(java.util.Arrays.equals(new long[] {chunk(0, 0), chunk(1, 2)}, sorted(first)));
        s.pop();
        assertNull(s.head(19, c -> 0));
        assertEquals(2, s.head(25, c -> 0).size());
        s.pop();
        assertNull(s.head(Long.MAX_VALUE, c -> 0));
        assertEquals(0, s.size());
    }

    /** Sections with one term (for 2 kt - the entire zone in the tick of detonation) - in the order of placement: those closest to the epicenter first. */
    @Test
    void sameTimeKeepsOrder() {
        FrontSchedule s = new FrontSchedule();
        s.add(chunk(8, 0), 5);
        s.add(chunk(0, 8), 5);
        s.add(chunk(-8, 0), 5);
        assertEquals(chunk(8, 0), s.head(5, c -> 0).getLong(0));
        s.pop();
        assertEquals(chunk(0, 8), s.head(5, c -> 0).getLong(0));
        s.pop();
        assertEquals(chunk(-8, 0), s.head(5, c -> 0).getLong(0));
    }

    /** Of the sections the wave has reached, the one that changes most to the eye goes first, whatever came before it; one it has not reached waits. */
    @Test
    void ofArrivedSectionsTheMostSeenGoesFirst() {
        FrontSchedule s = new FrontSchedule();
        long yard = chunk(0, 0), tower = chunk(8, 0), house = chunk(16, 0), ahead = chunk(24, 0);
        s.add(yard, 1);
        s.add(house, 2);
        s.add(tower, 3);
        s.add(ahead, 9);
        java.util.function.ToDoubleFunction<LongArrayList> seen = c -> c.contains(tower) ? 5 : c.contains(house) ? 1 : c.contains(ahead) ? 9 : 0;
        assertEquals(yard, s.head(1, seen).getLong(0));
        for (long next : new long[] {tower, house, yard}) {
            assertEquals(next, s.head(3, seen).getLong(0));
            s.pop();
        }
        assertNull(s.head(3, seen));
        assertEquals(1, s.size());
        // a chunk that joins its waiting section late, the tower of a yard's square, brings the section forward
        long wall = chunk(-8, 0), corner = chunk(9, 1);
        s.add(corner, 4);
        s.add(wall, 5);
        java.util.function.ToDoubleFunction<LongArrayList> late = c -> c.contains(tower) ? 5 : c.contains(wall) ? 1 : 0;
        assertEquals(wall, s.head(5, late).getLong(0));
        s.add(tower, 5);
        assertEquals(2, s.head(5, late).size());
        s.pop();
        assertEquals(wall, s.head(5, late).getLong(0));
        s.pop();
        assertEquals(ahead, s.head(9, seen).getLong(0));
    }

    /** The copy, collected after giving its section, leaves immediately - in a new pack with the same (past) date. */
    @Test
    void lateChunkOfReleasedSectionGoesAtOnce() {
        FrontSchedule s = new FrontSchedule();
        s.add(chunk(0, 0), 10);
        s.add(chunk(9, 9), 30);
        assertEquals(1, s.head(10, c -> 0).size());
        s.pop();
        s.add(chunk(1, 1), 10);
        LongArrayList head = s.head(12, c -> 0);
        assertEquals(1, head.size());
        assertEquals(chunk(1, 1), head.getLong(0));
    }

    /** A removed chunk (loaded, evicted) does not go away; the empty section is skipped. */
    @Test
    void removedChunksAreSkipped() {
        FrontSchedule s = new FrontSchedule();
        s.add(chunk(0, 0), 10);
        s.add(chunk(1, 0), 10);
        s.add(chunk(8, 8), 12);
        assertTrue(s.remove(chunk(1, 0)));
        assertFalse(s.remove(chunk(1, 0)));
        assertEquals(1, s.head(10, c -> 0).size());
        assertTrue(s.remove(chunk(0, 0)));
        assertNull(s.head(11, c -> 0));
        assertEquals(chunk(8, 8), s.head(12, c -> 0).getLong(0));
        assertEquals(1, s.size());
    }
}
