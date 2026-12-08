package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.material.DustMaterial;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A still camera's far haze over a shore, frame after frame, as the dust pass reconstructs it (fx_dustwall: one ray per
 * march pixel of {@code DIV} screen pixels, moved inside it every frame by an R2 sequence from a per-pixel hash, its samples
 * along the ray offset every frame; fx_dustwall_resolve: history weight 0.9, clamped to the 3 × 3 neighbourhood's mean ±
 * 1.5 σ with the pixel's own sample; the composite's bilinear gather). The haze over land is a thick layer, over water
 * none, and each sample's extinction takes its own ground's water share ({@link DustMaterialTiles#share}, as
 * {@code dwDustDensity}). Where the share has a razor edge on 64-block cells, a march pixel straddling it lands on either
 * side frame by frame and the clamp admits both (the edge crawls by a march pixel), and the drift carries the razor edge
 * across pixels (every pixel along it changes). Measured as the share of far-band pixels whose display value changes by
 * more than 8 levels in one second at 37 fps; a camera over haze without a shore is the floor. This reconstruction alone
 * gives the cells 0.2–0.4 % over 300-block bays (a still client frame pair in play measured 3.9–4.8 % with more shore in
 * view); the spread haze gives none, as the floor.
 */
class DustShoreShimmerProbeTest {
    /** Screen (the reported client), vertical field of view, march divisor at the haze-only floor rung. */
    static final int W = 2560, H = 1600, DIV = 14;
    static final double FOV = Math.toRadians(70), EYE = 450;
    /** The haze layer: top and vertical optical depth over land (est. of a 2-minute 10 kt haze held under ln 100). */
    static final double TOP = 60, TAU = 3;
    /** Display values: bare water, haze lit by the sky. */
    static final double WATER = 60, HAZE = 180;
    static final int FPS = 37, SAMPLES = 8;
    /** The far band: screen rows (the frame's 800–1000 of 1600 at a 449-block eye). */
    static final int ROW0 = 800, ROW1 = 1000;
    static final double PITCH = Math.toRadians(-12);
    /** The dust's drift (PallField.DRIFT 0.5 × a 5 m/s wind), blocks a second, across the view. */
    static final double DRIFT = 2.5;

    private final DustMaterialTiles coast, inland;

    DustShoreShimmerProbeTest() {
        Detonation d = new Detonation(1, Vec3.ZERO, 0, 15, true, 0, 0, 0, 20000, 7, 1f, false, 0.35f);
        // bays: 300-block strips of water every 700 blocks at 45° to the view (shores across the whole far band)
        coast = tiles(d, (x, z) -> Math.floorMod(x - z, 700) < 300 ? DustMaterial.WATER : DustMaterial.SOIL);
        inland = tiles(d, (x, z) -> DustMaterial.SOIL);

    }

    private static DustMaterialTiles tiles(Detonation d, java.util.function.BiFunction<Integer, Integer, DustMaterial> m) {
        DustMaterialTiles t = new DustMaterialTiles(d, new SourceMaterial(d, null, m::apply));
        for (int i = 0; i < 200; i++) t.fill();
        return t;
    }

    /** The ray of screen point (u, v): unit direction (x right, y up, z forward). */
    private static double[] ray(double u, double v) {
        double f = 0.5 * H / Math.tan(0.5 * FOV), x = u - 0.5 * W, y = 0.5 * H - v;
        double cy = Math.cos(PITCH), sy = Math.sin(PITCH);
        double dy = y * cy + f * sy, dz = -y * sy + f * cy, n = Math.sqrt(x * x + dy * dy + dz * dz);
        return new double[]{x / n, dy / n, dz / n};
    }

    /** Transmittance through the haze to the ground along the ray at screen point (u, v), samples offset by o (0..1). */
    private static double transmit(DustMaterialTiles t, double age, double u, double v, double o, double drift, boolean spread) {
        double[] r = ray(u, v);
        if (r[1] >= -1e-4) return 1;
        double t1 = (EYE - TOP) / -r[1], t0 = EYE / -r[1], dt = (t0 - t1) / SAMPLES, tau = 0;
        for (int k = 0; k < SAMPLES; k++) {
            double s = t1 + (k + o) * dt;
            tau += TAU / TOP * (1 - t.share(r[0] * s - drift, r[2] * s, 0, spread ? age : 0)) * dt;
        }
        return Math.exp(-tau);
    }

    private static double hash(int x, int y, int k) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ k * 0x165667B19E3779F9L;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }

    /** Far-band pixels changing by more than 8 levels over a second, share. */
    static double shimmer(DustMaterialTiles t, double age, double driftSpeed, boolean spread) {
        int mx = W / DIV, y0 = ROW0 / DIV - 2, y1 = ROW1 / DIV + 3, my = y1 - y0;
        double[][] hist = new double[my][mx], cur = new double[my][mx];
        boolean[][] has = new boolean[my][mx];
        int frames = 40 + FPS;
        double[][] first = null;
        for (int f = 0; f < frames; f++) {
            for (int j = 0; j < my; j++) {
                for (int i = 0; i < mx; i++) {
                    double su = (hash(i, j + y0, 1) + 0.7548777 * f) % 1, sv = (hash(i, j + y0, 2) + 0.5698403 * f) % 1;
                    double o = (hash(i, j + y0, 3) + 0.618034 * f) % 1;
                    double a = age + (f - 40.0) / FPS;
                    cur[j][i] = transmit(t, a, (i + su) * DIV, (j + y0 + sv) * DIV, o, driftSpeed * a, spread);
                }
            }
            for (int j = 0; j < my; j++) {
                for (int i = 0; i < mx; i++) {
                    double m1 = 0, m2 = 0;
                    int n = 0;
                    for (int b = -1; b <= 1; b++) {
                        for (int a = -1; a <= 1; a++) {
                            int jj = Math.clamp(j + b, 0, my - 1), ii = Math.clamp(i + a, 0, mx - 1);
                            m1 += cur[jj][ii];
                            m2 += cur[jj][ii] * cur[jj][ii];
                            n++;
                        }
                    }
                    m1 /= n;
                    double sd = Math.sqrt(Math.max(m2 / n - m1 * m1, 0)), c = cur[j][i];
                    double h = has[j][i] ? Math.clamp(hist[j][i], Math.min(m1 - 1.5 * sd, c), Math.max(m1 + 1.5 * sd, c)) : c;
                    hist[j][i] = h + 0.1 * (c - h);
                    has[j][i] = true;
                }
            }
            if (f == 40) first = copy(hist);
        }
        // the composite's gather (bilinear between march pixel centres) to the far band's screen pixels
        int changed = 0, all = 0;
        for (int v = ROW0; v < ROW1; v++) {
            for (int u = 0; u < W; u++) {
                double a = display(first, u, v, y0, mx, my), b = display(hist, u, v, y0, mx, my);
                if (Math.abs(a - b) > 8) changed++;
                all++;
            }
        }
        return (double) changed / all;
    }

    private static double display(double[][] g, int u, int v, int y0, int mx, int my) {
        double x = (u + 0.5) / DIV - 0.5, y = (v + 0.5) / DIV - 0.5 - y0;
        int i = Math.clamp((int) Math.floor(x), 0, mx - 2), j = Math.clamp((int) Math.floor(y), 0, my - 2);
        double fx = Math.clamp(x - i, 0, 1), fy = Math.clamp(y - j, 0, 1);
        double tr = (1 - fy) * ((1 - fx) * g[j][i] + fx * g[j][i + 1]) + fy * ((1 - fx) * g[j + 1][i] + fx * g[j + 1][i + 1]);
        return tr * WATER + (1 - tr) * HAZE;
    }

    private static double[][] copy(double[][] g) {
        double[][] c = new double[g.length][];
        for (int i = 0; i < g.length; i++) c[i] = g[i].clone();
        return c;
    }

    @Test
    void aStillShoreDoesNotShimmerOnceTheDustHasSpread() {
        // the cells as drawn without the spread (a young column reads them so), the haze at two and ten minutes, no shore
        // (a 2-minute haze read at level 0 alone: the cells as drawn without the spread)
        double cells = shimmer(coast, 120, 0, false), cellsDrift = shimmer(coast, 120, DRIFT, false);
        double two = shimmer(coast, 120, 0, true), twoDrift = shimmer(coast, 120, DRIFT, true), ten = shimmer(coast, 600, DRIFT, true);
        double floor = shimmer(inland, 120, DRIFT, true);
        System.out.println(String.format(Locale.ROOT, "SHIMMER far band, changed > 8 levels in 1 s: cells %.4f (drifting %.4f), "
                + "2 min %.4f (drifting %.4f), 10 min drifting %.4f, no shore %.4f", cells, cellsDrift, two, twoDrift, ten, floor));
        assertTrue(cellsDrift > 0.002, "the probe sees the cells' edges move: " + cellsDrift);
        for (double v : new double[]{two, twoDrift, ten}) assertTrue(v < 0.002 && v < 0.1 * cellsDrift, "the spread haze's shore shimmers: " + v);
    }
}
