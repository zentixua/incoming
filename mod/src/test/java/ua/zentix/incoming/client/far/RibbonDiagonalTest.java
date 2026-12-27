package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A ribbon piece's opacity does not depend on which diagonal splits its quad into triangles. A piece whose quad is no
 * parallelogram on screen (a strip widening along the trail, a mitred end, ends moved nearer by different factors) has no
 * affine across coordinate: interpolated linearly per triangle, the Gaussian profile kinks along the diagonal, and every piece of
 * a column draws a straight hard-edged wedge or band: a launch column as a stack of rings, a thin trail as a row of beads. The SAM's
 * boost trail ({@link SamLaunchTrailTest#scene}) rasterised from the layer's own quads with each split ({@link EndOnTrailLightTest#raster}).
 */
class RibbonDiagonalTest {
    /** An opacity difference between the two splits that reads as an edge: 2 % (five 8-bit steps of a dense column). */
    static final double SEAM = 0.02;

    @Tag("manual")
    @Test
    void opacityDoesNotDependOnTheSplit() throws Exception {
        java.util.List<String> bad = new java.util.ArrayList<>();
        for (double seconds : new double[]{2, 4, 6, 8, 12}) {
            SamLaunchTrailTest.scene(true, seconds, (points, quads, view) -> {
                int w = EndOnTrailLightTest.W, h = EndOnTrailLightTest.H;
                double[] la = new double[w * h], aa = new double[w * h], lb = new double[w * h], ab = new double[w * h];
                EndOnTrailLightTest.raster(quads, view, la, aa, false);
                EndOnTrailLightTest.raster(quads, view, lb, ab, true);
                int n = 0, seam = 0;
                double worst = 0;
                for (int i = 0; i < aa.length; i++) {
                    if (Math.max(aa[i], ab[i]) < 0.05) continue;
                    n++;
                    double d = Math.abs(aa[i] - ab[i]);
                    worst = Math.max(worst, d);
                    if (d > SEAM) seam++;
                }
                double share = n > 0 ? seam / (double) n : 0;
                System.out.printf(Locale.ROOT, "SAM trail at %.0f s: %d px of trail, split-dependent over %.0f %% opacity: %.4f of it, worst %.3f%n",
                        seconds, n, 100 * SEAM, share, worst);
                assertTrue(n > 1000, "the trail covers the frame at " + seconds + " s: " + n + " px");
                if (share >= 0.002 || worst >= 0.05) bad.add(String.format(Locale.ROOT, "%.0f s: %.4f of the trail, worst %.3f", seconds, share, worst));
            });
        }
        assertTrue(bad.isEmpty(), "opacity depends on the split: " + bad);
    }
}
