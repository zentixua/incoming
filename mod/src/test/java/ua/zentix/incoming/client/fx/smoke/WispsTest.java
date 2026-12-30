package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** A wisp of condensed water: a ball of fog of its opacity where it condensed, gone at the end of its life. */
class WispsTest {
    /** Water of a frame, m² of extinction, and the σ it is drawn with. */
    private static double[] drawn(Wisps w, double seconds) {
        var lines = LaidLines.of(w, seconds);
        return new double[]{LaidLines.matter(lines), lines.getFirst().a().sigma};
    }

    @Test
    void aWispIsABallOfItsOpacityAndEnds() {
        Wisps w = Wisps.shared(null, 1);
        try {
            double t0 = SmokeClock.seconds(0);
            w.add(0, 70, 0, 1, 1, 40, 0.5, 2, 0.9);
            double[] young = drawn(w, t0 + 0.05), full = drawn(w, t0 + 0.4);
            assertEquals(0.5, full[1], 1e-9, "σ: half-size over two");
            // a Gaussian ball of centre opacity 0.5 holds ln 2 · 2πσ² of extinction
            assertEquals(Math.log(2) * 2 * Math.PI * 0.25, full[0], 1e-3 * full[0]);
            assertTrue(young[0] > 0 && young[0] < 0.7 * full[0], "grown in over two ticks");
            assertSame(w, Wisps.shared(w, 2), "one source while it draws");
            LaidLines late = new LaidLines();
            assertFalse(w.lines(t0 + 2.1, late));
            assertTrue(late.lines.isEmpty(), "past its life");
            assertTrue(w.ended());
        } finally {
            ThinSmoke.reset();
        }
    }
}
