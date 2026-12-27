package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** A wisp of condensed water: a ball of fog of its opacity where it condensed, gone at the end of its life. */
class WispsTest {
    /** Water of a frame, m² of extinction, and the σ it is drawn with. */
    private static double[] drawn(Wisps w, double seconds) {
        double[] out = new double[2];
        w.draw(seconds, (ax, ay, az, sa, ka, da, bx, by, bz, sb, kb, db, r, g, b, la, lb, ta, tb) -> {
            out[0] += 0.5 * (da + db) * Math.abs(by - ay) * SmokeOptics.dustK(r, g, b);
            out[1] = sa;
        });
        return out;
    }

    @Test
    void aWispIsABallOfItsOpacityAndEnds() {
        Wisps w = Wisps.shared(null, 1);
        try {
            double t0 = SmokeClock.seconds(0);
            w.add(0, 70, 0, 1, 1, 40, 0.5, 2, 0.9);
            double[] young = drawn(w, t0 + 0.05), full = drawn(w, t0 + 0.4);
            assertEquals(0.5, full[1], 1e-9, "σ: half-size over two");
            // a Gaussian ball of centre opacity 0.5 holds ln 2 · 2πσ² of extinction; its ends are laid as six straight pieces
            assertEquals(Math.log(2) * 2 * Math.PI * 0.25, full[0], 0.1 * full[0]);
            assertTrue(young[0] > 0 && young[0] < 0.7 * full[0], "grown in over two ticks");
            assertSame(w, Wisps.shared(w, 2), "one source while it draws");
            assertFalse(w.draw(t0 + 2.1, (ax, ay, az, sa, ka, da, bx, by, bz, sb, kb, db, r, g, b, la, lb, ta, tb) -> fail("past its life")));
            assertTrue(w.ended());
        } finally {
            ThinSmoke.reset();
        }
    }
}
