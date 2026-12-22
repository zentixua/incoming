package ua.zentix.incoming.client.fx.probe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** A fire plume laid as probe puffs carries the plume law's matter and draws its smooth line ({@link ProbePlumes}). */
class ProbePlumesTest {
    private static ProbePlumes.Plume plume(double from, double to) {
        int n = 9;
        double far = 400;
        double[] rise = new double[n], sy = new double[n], sz = new double[n], lambda = new double[n];
        for (int k = 0; k < n; k++) {
            double x = far * Math.pow(k / 8.0, 2);
            rise[k] = 1.6 * Math.cbrt(2e3) * Math.pow(x, 2.0 / 3) / 5;
            sy[k] = Math.max(1.5, 0.08 * x);
            sz[k] = Math.max(1.5, 0.06 * x);
            lambda[k] = 0.4;
        }
        return new ProbePlumes.Plume(7, 10, 70, -5, 0.6, 0.8, far, from, to, rise, sy, sz, lambda);
    }

    /** The puffs carry lambda over the smoke's path (its window), within the soft edges' rounding. */
    @Test
    void puffsCarryThePlumesMatter() {
        ProbePlumes.Plume p = plume(0, 300);
        float[] out = new float[ProbePlumes.MOST * PuffLedger.STRIDE];
        int n = ProbePlumes.write(p, out, 0, 3);
        assertTrue(n > 20 && n < ProbePlumes.MOST, "puffs " + n);
        assertEquals(0.4 * 300, ProbePlumes.total(out, 0, n), 0.4 * 300 * 0.06);
        for (int i = 0; i < n; i++) {
            int o = i * PuffLedger.STRIDE;
            assertEquals(PuffLedger.FIRE, out[o + PuffLedger.KIND]);
            assertEquals(3, out[o + PuffLedger.HEAVY]);
        }
    }

    /**
     * Under the axis the vertical column of the summed puffs is the line's (lambda / (sqrt(2 pi) sigma_y), at any slope of the
     * rising axis): no beads along the path.
     */
    @Test
    void theLineIsSmooth() {
        ProbePlumes.Plume p = plume(0, 400);
        float[] out = new float[ProbePlumes.MOST * PuffLedger.STRIDE];
        int n = ProbePlumes.write(p, out, 0, 0);
        for (double x = 20; x < 300; x += 0.37) {
            double cx = p.ox() + p.wx() * x, cz = p.oz() + p.wz() * x;
            double col = 0;
            for (int i = 0; i < n; i++) {
                int o = i * PuffLedger.STRIDE;
                double sh = out[o + PuffLedger.SH], dx = cx - out[o + PuffLedger.X], dz = cz - out[o + PuffLedger.Z];
                col += out[o + PuffLedger.SOOT] / (2 * Math.PI * sh * sh) * Math.exp(-(dx * dx + dz * dz) / (2 * sh * sh));
            }
            double line = 0.4 / (Math.sqrt(2 * Math.PI) * ProbePlumes.at(p.sy(), x, p.far()));
            assertEquals(line, col, line * 0.06, "x " + x);
        }
    }

    /** A put-out source's smoke has left the source: nothing near it. */
    @Test
    void aPutOutSourceLeavesNoSmokeAtIt() {
        ProbePlumes.Plume p = plume(120, 400);
        float[] out = new float[ProbePlumes.MOST * PuffLedger.STRIDE];
        int n = ProbePlumes.write(p, out, 0, 0);
        for (int i = 0; i < n; i++) {
            int o = i * PuffLedger.STRIDE;
            double x = Math.hypot(out[o + PuffLedger.X] - p.ox(), out[o + PuffLedger.Z] - p.oz());
            assertTrue(x > 100, "puff at " + x);
        }
    }
}
