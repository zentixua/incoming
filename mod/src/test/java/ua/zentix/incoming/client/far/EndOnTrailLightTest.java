package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.client.fx.layer.FxQuads;
import ua.zentix.incoming.client.fx.layer.RibbonNoise;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A launcher's trail seen nearly along itself in sunlight (a column climbing toward or away from the eye, here the SAM's boost
 * trail from 100 m, {@link SamLaunchTrailTest#scene}) is one soft body: its light per opacity changes smoothly over the frame. The
 * layer's ribbon quads, lit as {@code fx.fsh} lights them (the strip's own axes, {@code ribbonSun} ↔ {@link RibbonNoise#sunShare};
 * an end-on capsule's mean, {@link FarSprites#capsuleSun}) without the clumps' noise, composited far to near. Each capsule lit across
 * its own axes on screen (the wobble of the piece's direction, turning from one capsule to the next) laid its dark half another way
 * than its neighbour: a column seen along itself drew as a stack of crescents with hard rims (rings, beads).
 */
class EndOnTrailLightTest {
    static final int W = 1920, H = 1080;
    /** The direct light's share of the frame's light ({@code FxSun.w}): noon's. */
    static final double SUN_W = 0.8;
    /** A step of light per opacity within one pixel that reads as a rim: 4 % of white (ten 8-bit steps). */
    static final double RIM = 0.04;

    @Test
    void aColumnSeenAlongItselfHasNoRims() throws Exception {
        for (double seconds : new double[]{4, 6, 8, 10, 12}) {
            SamLaunchTrailTest.scene(true, seconds, (points, quads, view) -> {
                double[] light = new double[W * H], alpha = new double[W * H];
                raster(quads, view, light, alpha);
                double[] m = rims(light, alpha);
                System.out.printf(Locale.ROOT, "SAM trail along the view at %.0f s: %d px of column, rims %.4f of it, steepest step %.3f%n",
                        seconds, (int) m[0], m[1], m[2]);
                assertTrue(m[0] > 2000, "the trail covers the frame at " + seconds + " s: " + m[0] + " px");
                // each capsule lit across its own axes: 1.8 % of the column at 4 s in rims, steps of up to 0.11 of white in one
                // pixel (0.055 at 6 s); one light per capsule around its axis: none, 0.011
                assertTrue(m[1] < 0.002, "rims over " + m[1] + " of the column at " + seconds + " s");
                assertTrue(m[2] < 0.03, "the light steps by " + m[2] + " in one pixel at " + seconds + " s");
            });
        }
    }

    /**
     * Rims in the column: {opaque pixels (opacity over a half, with their four neighbours), share of them whose light per opacity
     * steps by more than {@link #RIM} to a neighbour, the steepest such step}.
     */
    static double[] rims(double[] light, double[] alpha) {
        int n = 0, rim = 0;
        double steepest = 0;
        for (int y = 1; y < H - 1; y++) {
            for (int x = 1; x < W - 1; x++) {
                int i = y * W + x;
                if (alpha[i] < 0.5 || alpha[i + 1] < 0.5 || alpha[i + W] < 0.5) continue;
                n++;
                double l = light[i] / alpha[i];
                double step = Math.max(Math.abs(light[i + 1] / alpha[i + 1] - l), Math.abs(light[i + W] / alpha[i + W] - l));
                steepest = Math.max(steepest, step);
                if (step > RIM) rim++;
            }
        }
        return new double[]{n, n > 0 ? rim / (double) n : 0, steepest};
    }

    /**
     * The layer's ribbon quads on a W × H screen, far to near by their sort key, lit grey: light (premultiplied) and opacity per pixel.
     */
    static void raster(FxQuads quads, FarView view, double[] light, double[] alpha) throws Exception {
        raster(quads, view, light, alpha, false);
    }

    /** {@link #raster(FxQuads, FarView, double[], double[])} with each quad split along its other diagonal when {@code flip}. */
    static void raster(FxQuads quads, FarView view, double[] light, double[] alpha, boolean flip) throws Exception {
        Field stage = FxQuads.class.getDeclaredField("stage"), keyField = FxQuads.class.getDeclaredField("keys");
        stage.setAccessible(true);
        keyField.setAccessible(true);
        long data = stage.getLong(quads);
        float[] keys = (float[]) keyField.get(quads);
        Integer[] order = new Integer[quads.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        Arrays.sort(order, (p, q) -> Float.compare(keys[q], keys[p]));
        double pixel = view.pixel();
        for (int q : order) {
            long start = data + q * 4L * FxQuads.VERTEX;
            if (MemoryUtil.memGetByte(start + 33) != FxQuads.RIBBON) continue;
            // per vertex: screen x, y, 1/depth; across u, along, share, centre depth, sun parts across, away, along, s
            double[][] v = new double[4][11];
            boolean front = true;
            for (int k = 0; k < 4; k++) {
                long p = start + k * (long) FxQuads.VERTEX;
                double x = MemoryUtil.memGetFloat(p), y = MemoryUtil.memGetFloat(p + 4), z = MemoryUtil.memGetFloat(p + 8);
                double d = x * view.forward().x + y * view.forward().y + z * view.forward().z;
                if (d <= 0) {
                    front = false;
                    break;
                }
                v[k][0] = W / 2.0 - (x * view.left().x + y * view.left().y + z * view.left().z) / (d * pixel);
                v[k][1] = H / 2.0 - (x * view.up().x + y * view.up().y + z * view.up().z) / (d * pixel);
                v[k][2] = 1 / d;
                v[k][3] = MemoryUtil.memGetFloat(p + 12);
                v[k][4] = MemoryUtil.memGetFloat(p + 16);
                v[k][5] = (MemoryUtil.memGetByte(p + 23) & 255) / 255.0;
                v[k][6] = RibbonNoise.tau(MemoryUtil.memGetByte(p + 35) & 255);
                short ux = MemoryUtil.memGetShort(p + 28), uy = MemoryUtil.memGetShort(p + 30);
                v[k][7] = (((uy & 255) ^ 128) - 128) / 127.0;
                v[k][8] = (ux >> 8) / 127.0;
                v[k][9] = (uy >> 8) / 127.0;
                v[k][10] = MemoryUtil.memGetByte(p + 32) / 127.0;
            }
            if (!front) continue;
            double minX = W, minY = H, maxX = 0, maxY = 0;
            for (double[] a : v) {
                minX = Math.min(minX, a[0]);
                maxX = Math.max(maxX, a[0]);
                minY = Math.min(minY, a[1]);
                maxY = Math.max(maxY, a[1]);
            }
            for (int y = Math.max(0, (int) minY); y <= Math.min(H - 1, (int) maxY + 1); y++) {
                for (int x = Math.max(0, (int) minX); x <= Math.min(W - 1, (int) maxX + 1); x++) {
                    int o = flip ? 1 : 0;
                    double[] at = interpolate(v[o], v[o + 1], v[(o + 2) & 3], x + .5, y + .5);
                    if (at == null) at = interpolate(v[o], v[(o + 2) & 3], v[(o + 3) & 3], x + .5, y + .5);
                    if (at == null) continue;
                    double u = Math.abs(at[3]), tau = at[6], k = RibbonNoise.edge(tau);
                    if (u >= 1) continue;
                    double a = at[5] * (1 - Math.exp(-tau * RibbonNoise.profile(u * k, u)));
                    if (a < 0.002) continue;
                    double lit = 1 - SUN_W + SUN_W * sun(at, k);
                    int i = y * W + x;
                    light[i] = lit * a + (1 - a) * light[i];
                    alpha[i] = a + (1 - a) * alpha[i];
                }
            }
        }
    }

    /** The direct light's share at a fragment as {@code fx.fsh} takes it: an end-on capsule's mean, else the strip's law. */
    private static double sun(double[] at, double edge) {
        if (at[9] < -1.004) return Math.clamp(at[8], 0, 1);
        double f = Math.hypot(at[7], at[8]), sp = f > 1e-4 ? at[7] / f : 1, sv = f > 1e-4 ? at[8] / f : 0;
        return RibbonNoise.sunShare(at[3] * edge, at[6], sp, sv, Math.min(f, 1), at[10], 1, 0);
    }

    /** Perspective interpolation of a triangle's vertex values (from index 3) at screen (x, y); null outside it. */
    private static double[] interpolate(double[] a, double[] b, double[] c, double x, double y) {
        double den = (b[1] - c[1]) * (a[0] - c[0]) + (c[0] - b[0]) * (a[1] - c[1]);
        if (Math.abs(den) < 1e-12) return null;
        double u = ((b[1] - c[1]) * (x - c[0]) + (c[0] - b[0]) * (y - c[1])) / den;
        double v = ((c[1] - a[1]) * (x - c[0]) + (a[0] - c[0]) * (y - c[1])) / den, w = 1 - u - v;
        if (Math.min(u, Math.min(v, w)) < -1e-8) return null;
        double d = u * a[2] + v * b[2] + w * c[2];
        double[] out = new double[a.length];
        for (int i = 3; i < a.length; i++) out[i] = (u * a[i] * a[2] + v * b[i] * b[2] + w * c[i] * c[2]) / d;
        return out;
    }
}
