package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The trails of the recorded 100-strike salvo in its 100/outside window ({@link StandSalvo}): the frame lays no more quads and
 * ribbon items than its pieces need, the counts the render thread's cost follows. A curved piece lays its end-on share as one
 * capsule ({@code FarSprites.End#lays}): a capsule for each of its Hermite sub-pieces (9 strip pieces each) draws 1174–1217
 * quads here and costs collection and planning 1.4–1.7 times the CPU; one a piece draws 1039–1066 quads and 450–466 items.
 */
class StandSalvoTest {
    /** Most quads and ribbon items of a frame in the window's first 1.5 s. */
    static final int QUADS_MAX = 1110, ITEMS_MAX = 500;

    @Tag("manual")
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
