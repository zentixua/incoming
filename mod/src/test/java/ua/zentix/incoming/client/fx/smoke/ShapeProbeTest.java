package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;

import java.util.Locale;

/**
 * The silhouette a perfect renderer would draw of the cloud's own matter (strike-smoke review, shape round): optical depth
 * of every Gaussian and tube projected on the vertical plane across the view (side view, wind across), measured by the same
 * probe as footage frames: visible edge τ = 0.05, height over widest row, widths at 0.1…0.75 of the height, the narrowest
 * row between 0.05 and 0.6 (a detached cap gives ~0), the lowest visible row, and τ of the column core (0.15–0.40 of the
 * height) against the cap core (0.70–0.90), each split into soot and dust. {@code SHAPE_PROBE=1} prints the table.
 */
class ShapeProbeTest {
    static final CloudModel.Air AIR = new CloudModel.Air(Stability.brunt(3), 3, 0, Stability.alpha(3), 3, 0.5);
    static final double EDGE = 0.05;

    /** Projected optical depth on a grid: [0] soot, [1] dust, rows y from 0 (ground) by {@code step}, columns x centred. */
    static final class Side {
        final double step, x0;
        final int nx, ny;
        final double[][][] tau;

        Side(double step, double halfWidth, double height) {
            this.step = step;
            this.x0 = -halfWidth;
            nx = (int) Math.ceil(2 * halfWidth / step);
            ny = (int) Math.ceil(height / step);
            tau = new double[2][ny][nx];
        }

        /** Gaussian of extinction e (m²) at (x, y) with σ across (h) and up (v), seen along z. */
        void add(int kind, double x, double y, double sh, double sv, double e) {
            if (!(e > 0) || !(sh > 0) || !(sv > 0)) return;
            double peak = e / (2 * Math.PI * sh * sv);
            int i0 = Math.max(0, (int) ((x - 4 * sh - x0) / step)), i1 = Math.min(nx - 1, (int) ((x + 4 * sh - x0) / step));
            int j0 = Math.max(0, (int) ((y - 4 * sv) / step)), j1 = Math.min(ny - 1, (int) ((y + 4 * sv) / step));
            for (int j = j0; j <= j1; j++) {
                double dy = (j + 0.5) * step - y, gy = Math.exp(-0.5 * dy * dy / (sv * sv));
                for (int i = i0; i <= i1; i++) {
                    double dx = x0 + (i + 0.5) * step - x;
                    tau[kind][j][i] += peak * gy * Math.exp(-0.5 * dx * dx / (sh * sh));
                }
            }
        }

        double at(int j, int i) {
            return tau[0][j][i] + tau[1][j][i];
        }
    }

    static boolean skirtOnly;

    static Side side(CloudModel m, double t, double step) {
        double top = m.height(t) + 4 * m.sigmaV(t) + 20, half = Math.max(60, 3 * m.sigmaH(t) + 40 + Math.abs(m.driftX(t)) + Math.abs(m.driftZ(t)));
        Side s = new Side(step, half, top);
        // wind along x of the plane: the lean shows (drift's horizontal size)
        m.blobs(t, new CloudModel.Blobs() {
            public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double k, double rise) {
                if (skirtOnly) return;
                double h = Math.hypot(x, z) * Math.signum(x + z);
                s.add(0, h, y, sh, sv, soot * CloudModel.SOOT_K);
                s.add(1, h, y, sh, sv, dust * DustModel.K_MIX);
            }

            public void ground(double x, double y, double z, double sh, double sv, double dust, double k) {
                s.add(1, Math.hypot(x, z) * Math.signum(x + z), y, sh, sv, dust * DustModel.K_MIX);
            }

            public void crushed(double x, double y, double z, double sh, double sv, double dust, double k) {
                s.add(1, Math.hypot(x, z) * Math.signum(x + z), y, sh, sv, dust * DustModel.K_MIX);
            }

            public void stem(double ax, double ay, double az, double sa, double sootA, double dustA, double bx, double by, double bz, double sb,
                             double sootB, double dustB, double k, double rise) {
                if (skirtOnly) return;
                double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
                int n = (int) Math.max(1, Math.ceil(len / (0.5 * Math.min(sa, sb))));
                for (int i = 0; i < n; i++) {
                    double f = (i + 0.5) / n, x = ax + (bx - ax) * f, y = ay + (by - ay) * f, z = az + (bz - az) * f, sg = sa + (sb - sa) * f;
                    double h = Math.hypot(x, z) * Math.signum(x + z);
                    s.add(0, h, y, sg, sg, (sootA + (sootB - sootA) * f) * len / n * CloudModel.SOOT_K);
                    s.add(1, h, y, sg, sg, (dustA + (dustB - dustA) * f) * len / n * DustModel.K_MIX);
                }
            }

            public void tube(double ax, double ay, double az, double sa, double dA, double bx, double by, double bz, double sb, double dB, double k, double rise) {
                stem(ax, ay, az, sa, 0, dA, bx, by, bz, sb, 0, dB, k, rise);
            }
        });
        return s;
    }

    /** The footage probe's numbers on a side map: H, W (m), h/w, w10, w25, w50, w75, neck, foot, τ col (soot, dust), τ cap (soot, dust). */
    static double[] measure(Side s) {
        int top = -1;
        int[] lo = new int[s.ny], hi = new int[s.ny];
        for (int j = 0; j < s.ny; j++) {
            lo[j] = -1;
            for (int i = 0; i < s.nx; i++)
                if (s.at(j, i) > EDGE) {
                    if (lo[j] < 0) lo[j] = i;
                    hi[j] = i;
                }
            if (lo[j] >= 0) top = j;
        }
        if (top < 0) return null;
        int bottom = 0;
        while (lo[bottom] < 0) bottom++;
        double H = (top + 1) * s.step, W = 0;
        for (int j = 0; j <= top; j++) if (lo[j] >= 0) W = Math.max(W, (hi[j] - lo[j] + 1) * s.step);
        double[] r = new double[13];
        r[0] = H;
        r[1] = W;
        r[2] = H / W;
        double[] f = {0.10, 0.25, 0.50, 0.75};
        for (int k = 0; k < 4; k++) r[3 + k] = width(s, lo, hi, (int) (f[k] * H / s.step)) / W;
        double neck = Double.MAX_VALUE;
        for (int j = (int) (0.05 * H / s.step); j <= (int) (0.6 * H / s.step); j++) neck = Math.min(neck, width(s, lo, hi, j) / W);
        r[7] = neck;
        r[8] = bottom * s.step / H;
        double[] col = core(s, lo, hi, 0.15 * H, 0.40 * H), cap = core(s, lo, hi, 0.70 * H, 0.90 * H);
        r[9] = col[0];
        r[10] = col[1];
        r[11] = cap[0];
        r[12] = cap[1];
        return r;
    }

    private static double width(Side s, int[] lo, int[] hi, int j) {
        return j < 0 || j >= s.ny || lo[j] < 0 ? 0 : (hi[j] - lo[j] + 1) * s.step;
    }

    /** Mean soot and dust τ over the middle third of the visible rows between heights a and b. */
    private static double[] core(Side s, int[] lo, int[] hi, double a, double b) {
        double soot = 0, dust = 0;
        int n = 0;
        for (int j = (int) (a / s.step); j <= (int) (b / s.step) && j < s.ny; j++) {
            if (lo[j] < 0) continue;
            int third = (hi[j] - lo[j]) / 3;
            for (int i = lo[j] + third; i <= hi[j] - third; i++) {
                soot += s.tau[0][j][i];
                dust += s.tau[1][j][i];
                n++;
            }
        }
        return n == 0 ? new double[2] : new double[]{soot / n, dust / n};
    }

    static double lastPeakHeight, lastPeak;

    /** The skirt's visible top (τ 0.05 seen from the side), m. */
    static double skirtSeenTop(CloudModel m, double t) {
        skirtOnly = true;
        try {
            double[] r = measure(side(m, t, 0.25));
            return r == null ? 0 : r[0];
        } finally {
            skirtOnly = false;
        }
    }

    /** Largest τ of the skirt at 1 m height (and, kept, the height of its densest row there). */
    static double skirtTau(CloudModel m, double t) {
        skirtOnly = true;
        Side s = side(m, t, 0.5);
        skirtOnly = false;
        double best = 0, bottom = Double.NaN;
        int at = 0;
        for (int i = 0; i < s.nx; i++) if (s.at(2, i) > best) { best = s.at(2, i); at = i; }
        // the lowest row where the skirt's own column (at its densest x) reaches half its peak: a lifted lens has it above the ground
        double peak = 0;
        int pj = 0;
        for (int j = 0; j < s.ny; j++) if (s.at(j, at) > peak) { peak = s.at(j, at); pj = j; }
        lastPeakHeight = (pj + 0.5) * s.step;
        lastPeak = peak;
        return best;
    }

    @Test
    void print() {
        if (System.getenv("SHAPE_PROBE") == null) return;
        Object[][] cases = {{"shahed", BlastSource.of(WeaponType.DRONE, false)}, {"missile", BlastSource.of(WeaponType.MISSILE, false)}};
        for (Object[] c : cases) {
            CloudModel m = new CloudModel((BlastSource) c[1], AIR);
            System.out.printf(Locale.ROOT, "SHAPE %s W=%.0f kg life %.0f s%n", c[0], ((BlastSource) c[1]).chargeKg(), m.capLife());
            for (double t : new double[]{2, 5, 10, 20, 40, 60, 120, 200}) {
                double[] r = measure(side(m, t, 1));
                if (r == null) {
                    System.out.printf(Locale.ROOT, "  t=%4.0f gone%n", t);
                    continue;
                }
                skirtOnly = true;
                double[] k = measure(side(m, t, 0.5));
                skirtOnly = false;
                if (k != null) System.out.printf(Locale.ROOT, "  t=%4.0f skirt visible top %.1f m = %.2f W^1/3, width %.0f m, tau at 1 m %.2f, densest row %.1f m (tau %.2f)%n", t, k[0],
                        k[0] / Math.cbrt(((BlastSource) c[1]).chargeKg()), k[1], skirtTau(m, t), lastPeakHeight, lastPeak);
                System.out.printf(Locale.ROOT, "  t=%4.0f H %4.0f W %4.0f h/w %.2f | w10 %.2f w25 %.2f w50 %.2f w75 %.2f neck %.2f foot %.2f"
                                + " | tau col %.2f+%.2f cap %.2f+%.2f (soot+dust) col/cap %.2f%n", t, r[0], r[1], r[2], r[3], r[4], r[5], r[6], r[7],
                        r[8], r[9], r[10], r[11], r[12], (r[9] + r[10]) / Math.max(r[11] + r[12], 1e-9));
            }
        }
    }
}
