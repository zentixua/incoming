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
                    for (double f : fbm) passed += Math.exp(-tau * k * BrickNoise.eroded(v, 0.5 + s * (f - 0.5)));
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
        for (double f : fbm) mean += BrickNoise.eroded(v, f);
        mean /= fbm.length;
        assertEquals(1 / mean, at(0, si, vi), 0.03 / mean);
        for (int ti = 1; ti < BrickNoise.KEEP_T; ti++) assertTrue(at(ti, si, vi) >= at(ti - 1, si, vi) - 1e-4, "grows at " + ti);
        // without octaves the noise is flat: the eroded sample is the smooth one wherever the share survives the cut
        double v40 = (40 + 0.5) / BrickNoise.KEEP_V;
        assertEquals(1, at(8, 0, 40) * BrickNoise.eroded(v40, 0.5), 0.02);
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
