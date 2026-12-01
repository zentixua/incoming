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
 * seen from the beach, 1.4-1.55 of the rise time) filmed the falling column as a white slab with straight vertical sides and
 * a flat top: its thirteen near-coaxial jets (cone 2.7°) were rows of equal puffs on one straight line each, so their union
 * was a cylinder. The column's 0.5-opacity outline is measured on its opacity image through the fall: the side edges'
 * scatter about their straight fit and the top edge's scatter, both in the column's half-width. The drawn column
 * ({@link WaterBlast#jetLook}, {@link WaterBlast#band}) stays within the law's.
 */
class WaterColumnOutlineTest {
    static final int W = 960, H = 540;
    /**
     * Least scatter of the side edges about a straight line and of the top edge, in the column's half-width, from the apex
     * to 1.6 of the rise time. The law's equal jets (the box) give at most 0.053 and 0.070 there; the drawn column 0.118 and
     * 0.093 (seed 7; eleven seeds: sides 0.074-0.171, top 0.072-0.165). Here the half-width is 33-50 px, so the bounds are
     * 2.3-4 px rms; in the rig's close-water frame the column is several times wider on screen.
     */
    static final double SIDES = 0.07, TOP = 0.08;
    /** Widest row of the drawn column over the law's, px (0.31 m each here; eleven seeds: up to 1.5 px). */
    static final double SLACK = 2;

    /** Side and top scatter, mean and widest half-width (px) at age t of the missile's column, 150 m from the eye and 15 m above the water. */
    static double[] outline(WaterBlast w, double t, float[][][] alpha, long seed) {
        FarView view = SmokeFillTest.view(new Vec3(0, 15, 150), new Vector3f(0, 45, -150));
        SmokeGrid.Source s = new SmokeGrid.Source() {
            // as {@code FarBlasts.Event} lays a water strike's spray (without the burst's cloud)
            @Override public boolean emit(double seconds, SmokeGrid.Sink sink) {
                return w.blobs(seconds, sink, 0, 0, 0, 0, 1, seed);
            }

            @Override public double puffGrowth(double seconds) { return 1; }

            @Override public long seed() { return seed; }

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
        if (top < 0) return new double[]{0, 0, 0, 0};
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
        double widest = 0;
        for (int j = top; j <= bottom; j++) {
            int l = -1, r = -1;
            for (int i = 0; i < W; i++) if (img[j * W + i] > 0.5) { if (l < 0) l = i; r = i; }
            if (l >= 0) widest = Math.max(widest, 0.5 * (r - l + 1));
        }
        return new double[]{sides, topSpread, half, widest};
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
        double leastSides = Double.MAX_VALUE, leastTop = Double.MAX_VALUE, over = -Double.MAX_VALUE;
        // from the apex through the rig's frames
        for (int i = 0; i <= 12; i++) {
            double t = (1 + 0.05 * i) * w.rise;
            double[] r = outline(w, t, alpha, 7), law = outline(w, t, alpha, WaterBlast.LAW_JETS);
            leastSides = Math.min(leastSides, r[0]);
            leastTop = Math.min(leastTop, r[1]);
            over = Math.max(over, r[3] - law[3]);
        }
        String got = String.format(Locale.ROOT, "least side scatter %.3f, least top scatter %.3f of the half-width, widest row over the law's %.1f px",
                leastSides, leastTop, over);
        System.out.println("COLUMN " + got);
        assertTrue(leastSides > SIDES && leastTop > TOP, got);
        assertTrue(over <= SLACK, got);
    }
}
