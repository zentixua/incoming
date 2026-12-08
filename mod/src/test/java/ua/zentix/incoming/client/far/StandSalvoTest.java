package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The trails of the scene bench's 100-strike salvo in its 100/outside window ({@link StandSalvo}): what the frame lays holds the
 * counts the render thread's cost follows. A curved piece whose Hermite sub-pieces each laid their own end-on disc (9 strip pieces
 * a disc: 142 discs, 1278 pieces) drew 1174–1217 quads here, and collection and planning took twice the CPU of the trails before
 * end-on discs and curves; one disc a curved piece draws 1039–1066 quads and 450–466 ribbon items.
 */
class StandSalvoTest {
    /** Most quads and ribbon items of a frame in the window's first 1.5 s. */
    static final int QUADS_MAX = 1110, ITEMS_MAX = 500;

    @Test
    void theRaidsTrailsLayNoMoreThanTheirPieces() throws Exception {
        try (StandSalvo s = new StandSalvo()) {
            for (long t = 0; t <= s.window; t++) s.sample(t);
            int frames = 90;
            long[] ns = new long[2], cpu = new long[frames];
            int quads = 0, items = 0;
            double t = s.window;
            for (int k = 0; k < frames; k++) {
                if (k % 3 == 0) s.sample((long) Math.floor(t));
                s.frame(t, ns);
                cpu[k] = ns[0] + ns[1];
                quads = Math.max(quads, s.raid.quads.size());
                items = Math.max(items, SmokeRibbons.lastItems());
                t += 1 / 3.0;
            }
            long[] tail = Arrays.copyOfRange(cpu, frames / 3, frames);
            Arrays.sort(tail);
            // thread CPU time is printed, never checked (a shared runner's caches and clocks)
            System.out.printf(Locale.ROOT, "STANDSALVO 100/outside: quads %d, ribbon items %d, collect + plan median %.3f ms CPU%n",
                    quads, items, tail[tail.length / 2] / 1e6);
            assertTrue(quads > 600 && items > 200, "the salvo's trails are drawn: quads " + quads + ", items " + items);
            assertTrue(quads <= QUADS_MAX, "quads " + quads + " > " + QUADS_MAX);
            assertTrue(items <= ITEMS_MAX, "ribbon items " + items + " > " + ITEMS_MAX);
        }
    }
}
