package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.RibbonNoise;
import ua.zentix.incoming.client.fx.plume.TrailModel;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A fading trail leaves without a blink: at the visibility threshold its break-up is total and its clumps carry several times
 * the mean depth, so a point dropped there takes up to 0.17 of centre opacity off in one frame (p90 0.063). The strip fades to
 * nothing over the last doubling of depth ({@link FarSprites.Ribbons#end}).
 */
class RibbonFadeTest {
    private static final double PIXEL = Math.toRadians(70) / 1080;

    /** Centre-line opacity the strip draws for law depth tau (σ 3 m at 300 m), over random places, ages and seeds, sorted. */
    private static double[] drawn(double tau, Random r) {
        double sigma = 3, e = tau * Math.sqrt(2 * Math.PI) * sigma;
        FarSprites.End end = FarSprites.Ribbons.end(new FarSprites.End(), 0, 0, 300, sigma, e, 1, 1, 1, 1, 0, 0, 0, PIXEL);
        double[] a = new double[50_000];
        for (int i = 0; i < a.length; i++)
            a[i] = RibbonNoise.alpha(0, RibbonNoise.edge(end.tau), end.tau, r.nextDouble() * 5000, r.nextDouble(), end.sparse, r.nextDouble() * 600,
                    r.nextInt(256));
        Arrays.sort(a);
        return a;
    }

    @Tag("manual")
    @Test
    void aTrailLeavesWithoutABlink() {
        Random r = new Random(11);
        double[] cut = drawn(TrailModel.THRESHOLD * 1.001, r);
        assertTrue(cut[cut.length - 1] < 0.5 / 255, "what the threshold cut takes off in one frame: max " + cut[cut.length - 1]);
        // and no step on the way down: each 2 % thinner the drawn opacity's p99 moves by under 4/255
        double last = Double.NaN;
        for (double tau = 3 * TrailModel.THRESHOLD; tau > TrailModel.THRESHOLD; tau /= 1.02) {
            double[] a = drawn(tau, new Random(11));
            double p99 = a[(int) (0.99 * (a.length - 1))];
            if (!Double.isNaN(last)) assertTrue(Math.abs(p99 - last) < 4.0 / 255, "a smooth fade at τ₀ " + tau + ": " + last + " → " + p99);
            last = p99;
        }
    }
}
