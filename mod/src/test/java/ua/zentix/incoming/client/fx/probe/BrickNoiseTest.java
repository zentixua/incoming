package ua.zentix.incoming.client.fx.probe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The brick noise's erosion factor and the cap's dome keep ({@code march.fsh} erosion, {@code splat.csh} capLobes). */
class BrickNoiseTest {
    private static byte[] vol;
    private static float[] factor;

    @BeforeAll
    static void build() {
        vol = BrickNoise.volume();
        factor = BrickNoise.factor(vol);
    }

    private static float at(int t, int s, int v) {
        return factor[(t * BrickNoise.KEEP_S + s) * BrickNoise.KEEP_V + v];
    }

    /**
     * An eroded sample passes, on the mean over the noise, the light its smooth matter passes, at every density share,
     * octave spread and optical depth the table holds below its ceiling: speckled matter of the kept mean extinction passed
     * more (the old cloud's thin edge broke into specks at 1 km, 47 % of its visible area).
     */
    @Test
    void erodedSamplesPassTheSmoothSamplesLight() {
        double[] fbm = BrickNoise.fbmSamples(vol, 20000);
        for (int ti = 0; ti < BrickNoise.KEEP_T; ti += 3)
            for (int si = 0; si < BrickNoise.KEEP_S; si += 4)
                for (int vi = 2; vi < BrickNoise.KEEP_V; vi += 15) {
                    double k = at(ti, si, vi);
                    if (k >= BrickNoise.FACTOR_MAX - 1e-3) continue;
                    double tau = BrickNoise.TAU0 * Math.pow(2, ti), v = (vi + 0.5) / BrickNoise.KEEP_V, s = si / (BrickNoise.KEEP_S - 1.0);
                    double passed = 0;
                    for (double f : fbm) passed += Math.exp(-tau * k * BrickNoise.eroded(v, BrickNoise.spread(f, s)));
                    passed /= fbm.length;
                    assertEquals(Math.exp(-tau), passed, 0.01 + 0.02 * Math.exp(-tau),
                            "tau " + tau + " spread " + s + " v " + v + " factor " + k);
                }
    }

    /** At small optical depth the factor keeps the mean extinction (1 over the mean eroded share); it grows with depth. */
    @Test
    void thinSamplesKeepTheMeanExtinction() {
        double[] fbm = BrickNoise.fbmSamples(vol, 4096);
        int si = BrickNoise.KEEP_S - 1, vi = 48;
        double v = (vi + 0.5) / BrickNoise.KEEP_V, mean = 0;
        for (double f : fbm) mean += BrickNoise.eroded(v, BrickNoise.spread(f, 1));
        mean /= fbm.length;
        assertEquals(1 / mean, at(0, si, vi), 0.03 / mean);
        for (int ti = 1; ti < BrickNoise.KEEP_T; ti++) assertTrue(at(ti, si, vi) >= at(ti - 1, si, vi) - 1e-4, "grows at " + ti);
        // without octaves the noise is flat: the eroded sample is the smooth one wherever the share survives the cut
        double v40 = (40 + 0.5) / BrickNoise.KEEP_V;
        assertEquals(1, at(8, 0, 40) * BrickNoise.eroded(v40, 0.5), 0.02);
    }

    /**
     * The stretched octaves span the cut: a puff's thin tail keeps wisps and its core takes holes. Summed raw they spanned
     * 0.39-0.62, every tail under a share of 0.27 vanished and every core over 0.45 stayed whole (a hard silhouette on one
     * isoline, a flat interior). The march takes the same contrast.
     */
    @Test
    void theNoiseSpansTheCutFromTailToCore() throws java.io.IOException {
        double[] fbm = BrickNoise.fbmSamples(vol, 20000);
        double[] f = new double[fbm.length];
        for (int i = 0; i < f.length; i++) f[i] = BrickNoise.spread(fbm[i], 1);
        java.util.Arrays.sort(f);
        assertTrue(f[f.length / 20] < 0.15 && f[f.length * 19 / 20] > 0.85, "5-95 % " + f[f.length / 20] + " " + f[f.length * 19 / 20]);
        int tail = 0, holes = 0;
        for (double x : f) {
            if (BrickNoise.eroded(0.1, x) > 0.05) tail++;
            if (BrickNoise.eroded(0.5, x) < 0.5) holes++;
        }
        assertTrue(tail > f.length / 5, "a tail at a tenth of the peak keeps wisps: " + tail);
        assertTrue(holes > f.length / 20, "a core at half the peak takes thin places: " + holes);
        assertTrue(src(f, 0.1) < 12, "a thin edge's factor stays well under the ceiling (no dark beads): " + src(f, 0.1));
        try (var in = BrickNoiseTest.class.getResourceAsStream("/assets/incoming/shaders/probe/march.fsh")) {
            String src = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(src.contains("NOISE_CONTRAST = " + BrickNoise.CONTRAST + ";"), "march.fsh NOISE_CONTRAST = BrickNoise.CONTRAST");
            assertTrue(src.contains("NOISE_SOFT = " + BrickNoise.SOFT + ";"), "march.fsh NOISE_SOFT = BrickNoise.SOFT");
        }
    }

    /** 1 over the mean eroded share at density share v: the factor a thin sample takes. */
    private static double src(double[] f, double v) {
        double m = 0;
        for (double x : f) m += BrickNoise.eroded(v, x);
        return f.length / m;
    }

    /** The cap's domes shift its edge in and out: their mean keep is near one, as the young cloud's. */
    @Test
    void capDomesKeepNearlyTheCapsMatter() {
        for (double torus : new double[] {0, 0.5, 1}) {
            double keep = BrickNoise.capKeep(vol, torus);
            assertTrue(keep > 0.9 && keep < 1.15, "keep at torus " + torus + ": " + keep);
        }
    }
}
