package ua.zentix.incoming.client.far;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.FxAtlas;

/** The flipbook's tube strips change their look without a step (rig gate: no twitch). */
class FlipbookTubesTest {
    /** Fractional frame shown at time t: frame + mix. */
    private static double shown(long tube, double t) {
        double[] f = new double[2];
        FlipbookTubes.now = t;
        FlipbookTubes.frame(tube, f);
        assertTrue(f[0] >= 0 && f[0] <= FxAtlas.PUFF6_FRAMES - 2 && f[1] >= 0 && f[1] <= 1, "frame " + f[0] + " mix " + f[1]);
        return f[0] + f[1];
    }

    @Test
    void framesMoveContinuouslyThroughTheTurns() {
        for (long tube : new long[]{0, 7, -123456789L}) {
            double last = shown(tube, 0);
            // a 60-frame/s clock over two whole back-and-forth cycles: never more than its rate a frame
            double dt = 1 / 60.0, rate = dt / FlipbookTubes.FRAME_SECONDS;
            for (double t = dt; t < 4 * (FxAtlas.PUFF6_FRAMES - 1) * FlipbookTubes.FRAME_SECONDS; t += dt) {
                double x = shown(tube, t);
                assertTrue(Math.abs(x - last) <= rate + 1e-9, "tube " + tube + " t " + t + ": " + last + " -> " + x);
                last = x;
            }
        }
    }

    @Test
    void budgetWeightIsSmooth() {
        // no threshold: everything drawn
        assertTrue(FlipbookTubes.weight(0.01, 0) == 1);
        double last = FlipbookTubes.weight(0, 0.5);
        for (double r = 0.001; r < 2; r += 0.001) {
            double w = FlipbookTubes.weight(r, 0.5);
            assertTrue(w >= last && w - last < 0.01, "rank " + r);
            last = w;
        }
        assertTrue(FlipbookTubes.weight(0.3, 0.5) == 0 && FlipbookTubes.weight(0.7, 0.5) == 1);
    }
}
