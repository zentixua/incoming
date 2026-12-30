package ua.zentix.matter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The land under a burst to come is asked once, the nearest first, however little a tick has time for. */
class SpiralTest {
    @Test
    void everyChunkOnceTheNearestFirst() {
        Spiral s = new Spiral(6);
        Set<List<Integer>> met = new HashSet<>();
        int[] far = {0}, left = {0};
        Spiral.Chunk to = (x, z) -> {
            int d = Math.max(Math.abs(x - 100), Math.abs(z + 7));
            assertTrue(d >= far[0], "nearest first");
            far[0] = d;
            assertTrue(met.add(List.of(x, z)), "twice " + x + " " + z);
        };
        int ticks = 0;
        for (boolean all = false; !all; ticks++) {
            left[0] = 5;
            all = s.go(100, -7, 0, () -> --left[0] <= 0, to);
        }
        assertEquals(13 * 13, met.size());
        assertEquals(34, ticks, "five a tick");
        assertTrue(s.go(100, -7, 0, () -> false, (x, z) -> { throw new AssertionError("asked again"); }));
        int[] again = {0};
        assertFalse(s.go(100, -7, 1, () -> true, (x, z) -> again[0]++), "what was known is dropped: from the beginning");
        assertFalse(s.go(101, -7, 1, () -> true, (x, z) -> assertEquals(101, x)));
        assertEquals(1, again[0]);
    }
}
