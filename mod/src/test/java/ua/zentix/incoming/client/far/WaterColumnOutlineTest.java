package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.client.fx.smoke.WaterBlast;
import ua.zentix.incoming.strike.WeaponType;

import java.io.IOException;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The falling spray column of a water strike is not a box. The rig (soft d9e01e560, close-water 13.7-14.3 s, a cruise missile
 * seen from the beach) filmed the falling column as a white slab with straight vertical sides and a flat top: its thirteen
 * near-coaxial jets (cone 2.7°) were rows of equal puffs on one straight line each, so their union was a cylinder. The
 * column's outline is measured on its opacity image through the fall: the side edges' scatter about their straight fit and
 * the top edge's scatter, both in the column's half-width.
 */
class WaterColumnOutlineTest {
    static final boolean DEBUG = true;
    static final int W = 960, H = 540;
    /** Least scatter of the side edges about a straight line and of the top edge, in the column's half-width. */
    static final double SIDES = 0.06, TOP = 0.1;

    /** Side and top scatter at age t of the missile's column, 150 m from the eye and 15 m above the water. */
    static double[] outline(WaterBlast w, double t, float[][][] alpha) {
        FarView view = SmokeFillTest.view(new Vec3(0, 15, 150), new Vector3f(0, 45, -150));
        SmokeGrid.Source s = new SmokeGrid.Source() {
            // as {@code FarBlasts.Event} lays a water strike's spray (without the burst's cloud)
            @Override public boolean emit(double seconds, SmokeGrid.Sink sink) {
                return w.blobs(seconds, sink, 0, 0, 0, 0, 1, true, 7);
            }

            @Override public double puffGrowth(double seconds) { return 1; }

            @Override public long seed() { return 7; }

            @Override public boolean drawsGlow() { return true; }

            @Override public boolean sprayClubs() { return true; }
        };
        SmokePuffs.resetBudget();
        FarFlightView.reset();
        WaterSalvoTest.Screen out = new WaterSalvoTest.Screen(view);
        try {
            SmokePuffs.budget = 1000;
            FarFlightView.budget();
            s.emit(t, SmokePuffs.sink(view, out, s, t));
            SmokePuffs.flush();
        } finally {
            SmokePuffs.budget = SmokePuffs.FILL_BUDGET;
            SmokePuffs.resetBudget();
            FarFlightView.reset();
        }
        out.quads.removeIf(q -> q[6] < 0.5);
        float[] img = new float[W * H];
        for (int j = 0; j < H; j++) {
            for (int i = 0; i < W; i++) {
                double u = -SmokeFillTest.W + (i + 0.5) * 2 * SmokeFillTest.W / W, v = SmokeFillTest.H - (j + 0.5) * 2 * SmokeFillTest.H / H, clear = 1;
                for (double[] q : out.quads) {
                    double a = (u - q[0]) / q[2], b = (v - q[1]) / q[3];
                    if (Math.abs(a) >= 1 || Math.abs(b) >= 1) continue;
                    if (q[7] > 0.5) a = -a;
                    int tx = (int) Math.min(127, (a + 1) / 2 * 128), ty = (int) Math.min(127, (1 - b) / 2 * 128);
                    clear *= 1 - q[4] * alpha[(int) q[6]][(int) q[5]][ty * 128 + tx];
                }
                img[j * W + i] = (float) (1 - clear);
            }
        }
        // rows the column fills: its top row down to the water line (the frame's lowest row it reaches)
        int top = -1, bottom = -1;
        for (int j = 0; j < H; j++) {
            for (int i = 0; i < W; i++) {
                if (img[j * W + i] > 0.5) {
                    if (top < 0) top = j;
                    bottom = j;
                    break;
                }
            }
        }
        if (top < 0) return new double[]{0, 0, 0};
        // side edges over the middle of the column's height: scatter about their own straight fit
        int from = top + (bottom - top) / 4, to = bottom - (bottom - top) / 4, n = 0;
        double[] ys = new double[H], ls = new double[H], rs = new double[H];
        double half = 0;
        for (int j = from; j <= to; j++) {
            int l = -1, r = -1;
            for (int i = 0; i < W; i++) if (img[j * W + i] > 0.5) { if (l < 0) l = i; r = i; }
            if (l < 0) continue;
            ys[n] = j;
            ls[n] = l;
            rs[n] = r;
            half += 0.5 * (r - l + 1);
            n++;
        }
        half /= Math.max(n, 1);
        double sides = 0.5 * (residual(ys, ls, n) + residual(ys, rs, n)) / half;
        // top edge over the middle half of the column's width at its top quarter
        int mid = (int) Math.round(0.5 * (ls[0] + rs[0])), m = 0;
        double sum = 0, sum2 = 0;
        for (int i = (int) (mid - half / 2); i <= mid + half / 2; i++) {
            int y = -1;
            for (int j = 0; j < H; j++) if (img[j * W + i] > 0.5) { y = j; break; }
            if (y < 0) continue;
            sum += y;
            sum2 += (double) y * y;
            m++;
        }
        double mean = sum / Math.max(m, 1), topSpread = Math.sqrt(Math.max(0, sum2 / Math.max(m, 1) - mean * mean)) / half;
        return new double[]{sides, topSpread, half};
    }

    /** Root-mean-square distance of the points (y, x) from their least-squares line x(y). */
    static double residual(double[] y, double[] x, int n) {
        double my = 0, mx = 0;
        for (int i = 0; i < n; i++) { my += y[i]; mx += x[i]; }
        my /= n;
        mx /= n;
        double syy = 0, sxy = 0;
        for (int i = 0; i < n; i++) { syy += (y[i] - my) * (y[i] - my); sxy += (y[i] - my) * (x[i] - mx); }
        double k = syy > 0 ? sxy / syy : 0, e = 0;
        for (int i = 0; i < n; i++) { double d = x[i] - mx - k * (y[i] - my); e += d * d; }
        return Math.sqrt(e / n);
    }

    @Test
    void fallingColumnHasARaggedTopAndIrregularSides() throws IOException {
        CloudModel.Air air = new CloudModel.Air(0.012, 0, -4, 0.14, 2, 0.6);
        WaterBlast w = new WaterBlast(WeaponType.MISSILE.spec().charge(), 0, 1e9, air);
        float[][][] alpha = WaterSalvoTest.alpha();
        double leastSides = Double.MAX_VALUE, leastTop = Double.MAX_VALUE;
        // from the apex until the column is a third of its height
        for (double f = 1; f <= 1.75; f += 0.05) {
            double[] r = outline(w, f * w.rise, alpha);
            if (DEBUG) System.out.printf(Locale.ROOT, "DBG t %.2f s sides %.3f top %.3f half %.1f px%n", f * w.rise, r[0], r[1], r[2]);
            leastSides = Math.min(leastSides, r[0]);
            leastTop = Math.min(leastTop, r[1]);
        }
        String got = String.format(Locale.ROOT, "least side scatter %.3f, least top scatter %.3f of the half-width", leastSides, leastTop);
        System.out.println("COLUMN " + got);
        assertTrue(leastSides > SIDES && leastTop > TOP, got);
    }
}
