package ua.zentix.incoming.client.fx.smoke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;

/**
 * Experiment E0 of the conventional-smoke design review: does the eye-centred smoke grid ({@link SmokeGrid}, cells 2/8/32 m,
 * and the proposed fourth 128 m cascade) resolve conventional clouds if they were admitted (the guard {@link SmokeGrid#RESOLVE}
 * switched off, as the volume probe's {@code blurs()} does)? CPU mirror of the whole path, no GPU:
 * <ul>
 * <li>cascade choice {@code SmokeGrid.cascade} (checked equal to {@link SmokeGrid#cellFor});</li>
 * <li>fill: σ_e = √(σ² + (cell/2)²), peak 1/((2π)^1.5 σ_e² σ_ev), sampled at cell centres, per-clump {@code SMOKE_CAP}, RGBA16F
 * rounding at each additive blend ({@code fx_smoke_fill});</li>
 * <li>fetch: trilinear between texel centres, l clamped to [0.5, N − 0.5], only inside the cascade's clump box
 * ({@code smoke.glsl smokeFetch});</li>
 * <li>beyond the near volume (256 m along the view axis): the ray march of {@code fx_pall} (jittered start, empty steps of one
 * cell plus jitter, matter steps clamp(0.5/σ, cell/2, 2 cell), no finer than 0.35 of the half-resolution ray pixel), τ averaged
 * over 16 jitters (the history average);</li>
 * <li>within it: the froxel near volume (8-px tiles at HIGH, depth slices unbiased by jitter): the grid's line integral averaged
 * over the tile and read bilinearly between tile centres ({@code fx_pall_froxel}, {@code froxelNear}).</li>
 * </ul>
 * Noise ({@code smokeClumps}, mean 1) is left out: it changes neither the mean width nor the mean depth. The exact reference is
 * the closed-form line integral of the same Gaussians ({@link #exactTau}, checked against quadrature). Pass (design §7): apparent
 * width error ≤ 15 % and peak τ error ≤ 20 % at 500 m.
 */
class SmokeGridE0Test {
    /** Screen: 2560 × 1600, 70° vertical FOV: px per radian at the centre; pall rays at half resolution; froxel tile at HIGH. */
    static final double PX_PER_RAD = 800 / Math.tan(Math.toRadians(35));
    static final double RAY_PIXEL = 2 / PX_PER_RAD, TILE = 8 / PX_PER_RAD;
    static final double VOLUME_FAR = 256;
    static final float SMOKE_CAP = 128;
    static final int JITTERS = 16, PHASES = 4, SAMPLES = 241;

    /** One Gaussian clump: centre, half-segment (zero here), σh, σv, κM (extinction × mass, m²). */
    record Clump(double x, double y, double z, double sh, double sv, double km) {}

    /** Grid as filled for a given eye: clumps per cascade with blurred σ and peak extinction, cascade boxes. */
    static final class Grid {
        final double[] cell;
        final double[] corner;
        final List<List<double[]>> per = new ArrayList<>();
        final double[] lo, hi;
        final double ex, ey, ez;
        int refused;

        Grid(double[] cell, double ex, double ey, double ez, List<Clump> clumps) {
            this.cell = cell;
            this.ex = ex;
            this.ey = ey;
            this.ez = ez;
            int n = cell.length;
            corner = new double[3 * n];
            lo = new double[3 * n];
            hi = new double[3 * n];
            for (int c = 0; c < n; c++) {
                corner[3 * c] = Math.floor(ex / cell[c] - SmokeGrid.N / 2.0) * cell[c];
                corner[3 * c + 1] = Math.floor(ey / cell[c] - SmokeGrid.N / 2.0) * cell[c];
                corner[3 * c + 2] = Math.floor(ez / cell[c] - SmokeGrid.N / 2.0) * cell[c];
                per.add(new ArrayList<>());
                for (int a = 0; a < 3; a++) {
                    lo[3 * c + a] = Double.MAX_VALUE;
                    hi[3 * c + a] = -Double.MAX_VALUE;
                }
            }
            for (Clump b : clumps) {
                int c = cascade(cell, corner, b);
                if (cell.length == SmokeGrid.CASCADES) {
                    double[] main = new double[9];
                    SmokeGrid.corners(ex, ey, ez, main);
                    assertEquals(c < 0 ? 0 : cell[c], SmokeGrid.cellFor(main, b.x, b.y, b.z, 0, 0, 0, b.sh, b.sv), 1e-9, "mirror of cascade()");
                }
                if (c < 0) {
                    refused++;
                    continue;
                }
                double half = 0.5 * cell[c], h = Math.sqrt(b.sh * b.sh + half * half), v = Math.sqrt(b.sv * b.sv + half * half);
                double peak = b.km / (Math.pow(2 * Math.PI, 1.5) * h * h * v);
                per.get(c).add(new double[] {b.x, b.y, b.z, h, v, (float) peak});
                double[] reach = {SmokeGrid.REACH * h, SmokeGrid.REACH * v, SmokeGrid.REACH * h}, at = {b.x, b.y, b.z};
                double span = SmokeGrid.N * cell[c];
                for (int a = 0; a < 3; a++) {
                    double from = corner[3 * c + a];
                    lo[3 * c + a] = Math.min(lo[3 * c + a], Math.max(at[a] - reach[a], from));
                    hi[3 * c + a] = Math.max(hi[3 * c + a], Math.min(at[a] + reach[a], from + span));
                }
            }
        }

        boolean in(int c, double x, double y, double z) {
            return !per.get(c).isEmpty() && x >= lo[3 * c] && x <= hi[3 * c] && y >= lo[3 * c + 1] && y <= hi[3 * c + 1]
                    && z >= lo[3 * c + 2] && z <= hi[3 * c + 2];
        }

        /** Texel (i, j, k) of cascade c: Σ capped clump extinction at the cell centre, half-float after each blend. */
        float texel(int c, int i, int j, int k) {
            double x = corner[3 * c] + (i + 0.5) * cell[c], y = corner[3 * c + 1] + (j + 0.5) * cell[c], z = corner[3 * c + 2] + (k + 0.5) * cell[c];
            float sum = 0;
            for (double[] b : per.get(c)) {
                double qx = (x - b[0]) / b[3], qy = (y - b[1]) / b[4], qz = (z - b[2]) / b[3];
                float e = (float) (b[5] * Math.exp(-0.5 * (qx * qx + qy * qy + qz * qz)));
                e = Math.min(e, SMOKE_CAP);
                sum = Float.float16ToFloat(Float.floatToFloat16(sum + e));
            }
            return sum;
        }

        /** smokeSigma at world point: sum over cascades whose boxes contain it, trilinear between texel centres. */
        double sigma(double x, double y, double z) {
            double s = 0, n = SmokeGrid.N;
            for (int c = 0; c < cell.length; c++) {
                if (!in(c, x, y, z)) continue;
                double lx = clamp((x - corner[3 * c]) / cell[c], 0.5, n - 0.5) - 0.5;
                double ly = clamp((y - corner[3 * c + 1]) / cell[c], 0.5, n - 0.5) - 0.5;
                double lz = clamp((z - corner[3 * c + 2]) / cell[c], 0.5, n - 0.5) - 0.5;
                int i = (int) Math.floor(lx), j = (int) Math.floor(ly), k = (int) Math.floor(lz);
                double fx = lx - i, fy = ly - j, fz = lz - k;
                int i1 = Math.min(i + 1, SmokeGrid.N - 1), j1 = Math.min(j + 1, SmokeGrid.N - 1), k1 = Math.min(k + 1, SmokeGrid.N - 1);
                double c00 = lerp(texel(c, i, j, k), texel(c, i1, j, k), fx), c10 = lerp(texel(c, i, j1, k), texel(c, i1, j1, k), fx);
                double c01 = lerp(texel(c, i, j, k1), texel(c, i1, j, k1), fx), c11 = lerp(texel(c, i, j1, k1), texel(c, i1, j1, k1), fx);
                s += lerp(lerp(c00, c10, fy), lerp(c01, c11, fy), fz);
            }
            return s;
        }

        /** smokeCell: finest cascade cell whose box contains the point (else the last). */
        double cellAt(double x, double y, double z) {
            for (int c = 0; c < cell.length; c++) if (in(c, x, y, z)) return cell[c];
            return cell[cell.length - 1];
        }

        /** Eye-relative ray interval of all clump boxes (SmokeMin/SmokeMax, pallBox). */
        double[] span(double dx, double dy, double dz) {
            double[] mn = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE}, mx = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
            for (int c = 0; c < cell.length; c++) {
                if (per.get(c).isEmpty()) continue;
                for (int a = 0; a < 3; a++) {
                    mn[a] = Math.min(mn[a], lo[3 * c + a]);
                    mx[a] = Math.max(mx[a], hi[3 * c + a]);
                }
            }
            double[] o = {ex, ey, ez}, d = {dx, dy, dz};
            double t0 = 0, t1 = 1e9;
            for (int a = 0; a < 3; a++) {
                if (Math.abs(d[a]) < 1e-12) {
                    if (o[a] < mn[a] || o[a] > mx[a]) return new double[] {1, 0};
                    continue;
                }
                double u = (mn[a] - o[a]) / d[a], w = (mx[a] - o[a]) / d[a];
                t0 = Math.max(t0, Math.min(u, w));
                t1 = Math.min(t1, Math.max(u, w));
            }
            return new double[] {t0, t1};
        }

        boolean empty() {
            for (List<double[]> l : per) if (!l.isEmpty()) return false;
            return true;
        }

        /** Exact line integral of the grid's own field (fine quadrature): what the froxel slices average to. */
        double lineIntegral(double dx, double dy, double dz) {
            double[] s = span(dx, dy, dz);
            if (s[1] <= s[0]) return 0;
            double step = Math.min(cell[0] / 8, (s[1] - s[0]) / 400), tau = 0;
            for (double t = s[0] + 0.5 * step; t < s[1]; t += step) tau += sigma(ex + dx * t, ey + dy * t, ez + dz * t) * step;
            return tau;
        }

        /** fx_pall ray march (smoke part), jitter j ∈ [0, 1); returns Σ σ·ds (the τ the ray accumulates). */
        double march(double dx, double dy, double dz, double j, double nearT) {
            double[] s = span(dx, dy, dz);
            double s0 = Math.max(s[0], nearT), s1 = s[1];
            if (s1 <= s0) return 0;
            double ts = s0 + j * Math.min(cellAt(ex + dx * s0, ey + dy * s0, ez + dz * s0), 0.25 * (s1 - s0));
            double tau = 0;
            int matter = 0, empty = 0, steps = 48 + 16, emptyMax = 3 * SmokeGrid.N;
            while (ts < s1 && matter < steps && empty < emptyMax) {
                double x = ex + dx * ts, y = ey + dy * ts, z = ez + dz * ts;
                double sigma = sigma(x, y, z), cell = cellAt(x, y, z), cone = ts * RAY_PIXEL, ds;
                boolean gap = sigma < 1e-5;
                // smokeGap inside a box is one cell; outside all boxes the distance to the next box (never here: one cloud)
                ds = gap ? cell + j * cell : clamp(0.5 / Math.max(sigma, 1e-6), 0.5 * cell, 2 * cell);
                ds = Math.min(Math.max(ds, 0.35 * cone), Math.max(s1 - ts, 1e-3));
                if (!gap) tau += sigma * ds;
                ts += ds;
                if (gap) empty++;
                else matter++;
            }
            return tau;
        }
    }

    static double clamp(double v, double a, double b) {
        return Math.max(a, Math.min(b, v));
    }

    static double lerp(double a, double b, double f) {
        return a + (b - a) * f;
    }

    /** SmokeGrid.cascade for any cell list (the main three or the proposed four). */
    static int cascade(double[] cell, double[] corner, Clump b) {
        for (int k = 0; k < cell.length; k++) {
            double half = 0.5 * cell[k], h = Math.sqrt(b.sh * b.sh + half * half), v = Math.sqrt(b.sv * b.sv + half * half);
            double span = SmokeGrid.N * cell[k];
            if (k == cell.length - 1) {
                boolean inside = b.x >= corner[3 * k] && b.x < corner[3 * k] + span && b.z >= corner[3 * k + 2] && b.z < corner[3 * k + 2] + span
                        && b.y >= corner[3 * k + 1] && b.y < corner[3 * k + 1] + span;
                return inside ? k : -1;
            }
            double rx = SmokeGrid.REACH * h, ry = SmokeGrid.REACH * v;
            boolean inside = b.x - rx >= corner[3 * k] && b.x + rx <= corner[3 * k] + span && b.z - rx >= corner[3 * k + 2]
                    && b.z + rx <= corner[3 * k + 2] + span && b.y - ry >= corner[3 * k + 1] && b.y + ry <= corner[3 * k + 1] + span;
            if (inside && Math.max(h, v) <= SmokeGrid.SPAN * cell[k]) return k;
        }
        return -1;
    }

    /** Closed-form τ of axis-aligned Gaussians along the ray from (ox, oy, oz), unit (dx, dy, dz), t ∈ [0, ∞). */
    static double exactTau(List<Clump> clumps, double ox, double oy, double oz, double dx, double dy, double dz) {
        double tau = 0;
        float[] c = new float[HazeRay.STRIDE];
        double[] out = new double[4];
        for (Clump b : clumps) {
            // eye-relative centre: float storage, as the shader's clump table
            c[0] = (float) (b.x - ox);
            c[1] = (float) (b.y - oy);
            c[2] = (float) (b.z - oz);
            c[3] = (float) b.sh;
            c[4] = (float) b.sv;
            c[5] = (float) (b.km / (Math.pow(2 * Math.PI, 1.5) * b.sh * b.sh * b.sv));
            HazeRay.along(c, 0, 0, 0, 0, dx, dy, dz, 0, 1e9, out);
            tau += out[0];
        }
        return tau;
    }

    /** One measured case: profile across screen x (yaw) or y (pitch) through the cloud's centre. */
    record Result(double widthRatio, double peakRatio, double exactPeak, double gridPeak, double exactWidthPx, int refused, double cell, int inGrid) {}

    static Result measure(List<Clump> clumps, double d, boolean vertical, double[] cells, long seed) {
        java.util.Random r = new java.util.Random(seed);
        double wr = 0, pr = 0, ep = 0, gp = 0, ew = 0, cellUsed = 0;
        int refused = 0, inGrid = 0;
        // centre of the matter (κM-weighted): the eye looks at it horizontally from distance d (eye at its height)
        double cx = 0, cy = 0, cz = 0, m = 0, sMax = 0;
        for (Clump b : clumps) {
            cx += b.km * b.x;
            cy += b.km * b.y;
            cz += b.km * b.z;
            m += b.km;
        }
        cx /= m;
        cy /= m;
        cz /= m;
        for (Clump b : clumps) sMax = Math.max(sMax, vertical ? Math.abs(b.y - cy) + 3 * b.sv : Math.hypot(b.x - cx, b.z - cz) + 3 * b.sh);
        for (int p = 0; p < PHASES; p++) {
            // eye at d from the centre (−z), at a random sub-cell phase of every cascade
            double ex = 1000 + r.nextDouble() * 512, ey = 70 + r.nextDouble() * 128, ez = 3000 + r.nextDouble() * 512;
            List<Clump> placed = new ArrayList<>();
            for (Clump b : clumps) placed.add(new Clump(b.x - cx + ex, b.y - cy + ey, b.z - cz + ez + d, b.sh, b.sv, b.km));
            Grid g = new Grid(cells, ex, ey, ez, placed);
            refused = Math.max(refused, g.refused);
            for (int c = 0; c < cells.length; c++) if (!g.per.get(c).isEmpty()) cellUsed = Math.max(cellUsed, cells[c]);
            // angular extent: the blurred cloud's reach, at least 12 ray pixels
            double reach = Math.atan((sMax + 2 * cellUsed + 1) / Math.max(d - sMax, 0.5 * d));
            reach = Math.max(reach, 12 * RAY_PIXEL);
            double[] exact = new double[SAMPLES], grid = new double[SAMPLES], ang = new double[SAMPLES];
            boolean froxel = d < VOLUME_FAR;
            for (int s = 0; s < SAMPLES; s++) {
                double a = -reach + 2 * reach * s / (SAMPLES - 1);
                ang[s] = a;
                double dx = vertical ? 0 : Math.sin(a), dy = vertical ? Math.sin(a) : 0, dz = Math.cos(a);
                exact[s] = exactTau(placed, ex, ey, ez, dx, dy, dz);
                if (g.empty()) continue;
                if (froxel) {
                    grid[s] = g.lineIntegral(dx, dy, dz);
                } else {
                    double sum = 0;
                    for (int k = 0; k < JITTERS; k++) sum += g.march(dx, dy, dz, (k + 0.5) / JITTERS, VOLUME_FAR / dz);
                    grid[s] = sum / JITTERS;
                }
            }
            if (froxel && !g.empty()) grid = tile(ang, grid, r.nextDouble());
            double we = fwhm(ang, exact), pe = max(exact), pg = max(grid);
            ep += pe;
            ew += we * PX_PER_RAD;
            // a phase whose eye puts the cloud beyond the last cascade (its edge 1024 m from the eye) has no grid matter
            if (g.empty() || pg <= 0) continue;
            inGrid++;
            wr += fwhm(ang, grid) / we;
            pr += pg / pe;
            gp += pg;
        }
        int k = Math.max(inGrid, 1);
        return new Result(wr / k, pr / k, ep / PHASES, gp / k, ew / PHASES, refused, inGrid == 0 ? 0 : cellUsed, inGrid);
    }

    /** Froxel near volume across one screen axis: box average over each 8-px tile, then linear between tile centres. */
    static double[] tile(double[] ang, double[] v, double phase) {
        int n = ang.length;
        double da = ang[1] - ang[0], first = ang[0] + phase * TILE;
        int tiles = (int) Math.ceil((ang[n - 1] - first) / TILE) + 2;
        double[] centre = new double[tiles], mean = new double[tiles];
        for (int k = 0; k < tiles; k++) {
            double a0 = first + (k - 1) * TILE, a1 = a0 + TILE, sum = 0;
            int cnt = 0;
            for (int s = 0; s < n; s++) {
                if (ang[s] >= a0 && ang[s] < a1) {
                    sum += v[s];
                    cnt++;
                }
            }
            centre[k] = 0.5 * (a0 + a1);
            mean[k] = cnt > 0 ? sum / cnt : 0;
            if (cnt == 0 && TILE < da) mean[k] = v[(int) clamp(Math.round((centre[k] - ang[0]) / da), 0, n - 1)];
        }
        double[] out = new double[n];
        for (int s = 0; s < n; s++) {
            double f = (ang[s] - centre[0]) / TILE;
            int k = (int) clamp(Math.floor(f), 0, tiles - 2);
            out[s] = lerp(mean[k], mean[k + 1], clamp(f - k, 0, 1));
        }
        return out;
    }

    static double max(double[] v) {
        double m = 0;
        for (double x : v) m = Math.max(m, x);
        return m;
    }

    /** Full width at half maximum, linear between samples (rad). */
    static double fwhm(double[] a, double[] v) {
        double h = 0.5 * max(v);
        if (h <= 0) return Double.NaN;
        int i = 0, j = v.length - 1;
        while (i < v.length && v[i] < h) i++;
        while (j >= 0 && v[j] < h) j--;
        if (i == 0 || j == v.length - 1) return a[v.length - 1] - a[0];
        double left = a[i - 1] + (a[i] - a[i - 1]) * (h - v[i - 1]) / (v[i] - v[i - 1]);
        double right = a[j] + (a[j + 1] - a[j]) * (v[j] - h) / (v[j] - v[j + 1]);
        return right - left;
    }

    /** Model clumps of a weapon's cloud at age t: the cap (soot-bearing layers) or the ground-dust ring with the thinnest σv. */
    static List<Clump> clumps(WeaponType w, double t, boolean ring) {
        CloudModel model = new CloudModel(BlastSource.of(w, false), CloudModel.Air.STANDARD);
        float wd = SmokeGrid.dustAlbedo(0.6f);
        double dk = SmokeGrid.dustK(wd, wd, wd);
        List<Clump> cap = new ArrayList<>(), rings = new ArrayList<>();
        model.blobs(t, new CloudModel.Blobs() {
            @Override
            public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double kelvin, double rise) {
                double km = SmokeGrid.SOOT_K * soot + dk * dust + SmokeGrid.DROP_K * water;
                if (km > 0) cap.add(new Clump(x, y, z, sh, sv, km));
            }

            @Override
            public void ground(double x, double y, double z, double sh, double sv, double dust, double kelvin) {
                if (dust > 0) rings.add(new Clump(x, y, z, sh, sv, dk * dust));
            }

            @Override
            public void crushed(double x, double y, double z, double sh, double sv, double dust, double kelvin) {}

            @Override
            public void tube(double ax, double ay, double az, double sa, double dustA, double bx, double by, double bz, double sb, double dustB,
                             double kelvin, double rise) {}
        });
        if (!ring) return cap;
        Clump thin = null;
        for (Clump b : rings) if (thin == null || b.sv < thin.sv) thin = b;
        return thin == null ? List.of() : List.of(thin);
    }

    @Test
    void gridDoesNotResolveConventionalClouds() throws IOException {
        double[] main = {2, 8, 32}, four = {2, 8, 32, 128};
        double[] distances = {40, 150, 500, 1000, 3000};
        WeaponType[] weapons = {WeaponType.ROCKET, WeaponType.DRONE, WeaponType.MISSILE};
        double[] ages = {10, 20, 60};
        StringBuilder out = new StringBuilder();
        out.append("E0: SmokeGrid path vs exact Gaussian (width = FWHM ratio grid/exact, tau = peak ratio grid/exact; mean of ")
                .append(PHASES).append(" sub-cell phases, ").append(JITTERS).append(" jitters)\n");
        out.append("case | axis | d m | cascades | cell m | phases in grid | exact FWHM px | exact peak tau | width x | tau x\n");
        int fails500 = 0, cases500 = 0;
        long seed = 1;
        for (boolean ring : new boolean[] {false, true}) {
            for (WeaponType w : weapons) {
                for (double t : ages) {
                    List<Clump> c = clumps(w, t, ring);
                    if (c.isEmpty()) continue;
                    String name = String.format(Locale.ROOT, "%s %s %.0fs (sh %.1f sv %.2f)", w.name(), ring ? "ring" : "cap", t, c.get(0).sh, c.get(0).sv);
                    for (boolean vertical : ring ? new boolean[] {true} : new boolean[] {false, true}) {
                        for (double d : distances) {
                            for (double[] cells : d >= 1000 ? new double[][] {main, four} : new double[][] {main}) {
                                Result res = measure(c, d, vertical, cells, seed++);
                                boolean none = res.cell == 0;
                                out.append(String.format(Locale.ROOT, "%s | %s | %.0f | %d | %s | %d/%d | %.1f | %.3g | %s | %s\n", name, vertical ? "v" : "h", d,
                                        cells.length, none ? "-" : String.format(Locale.ROOT, "%.0f", res.cell), res.inGrid, PHASES, res.exactWidthPx, res.exactPeak,
                                        none ? "not in grid" : String.format(Locale.ROOT, "%.2f", res.widthRatio),
                                        none ? "-" : String.format(Locale.ROOT, "%.3f", res.peakRatio)));
                                if (d == 500 && cells.length == 3) {
                                    cases500++;
                                    if (none || Math.abs(res.widthRatio - 1) > 0.15 || Math.abs(res.peakRatio - 1) > 0.20) fails500++;
                                }
                            }
                        }
                    }
                }
            }
        }
        out.append(String.format(Locale.ROOT, "500 m: %d of %d cases fail the pass rule (width <= 15 %%, peak tau <= 20 %%)\n", fails500, cases500));
        Path file = Path.of("build/reports/e0-smokegrid.txt");
        Files.createDirectories(file.getParent());
        Files.writeString(file, out.toString());
        System.out.println(out);
        assertTrue(fails500 > 0, "E0 verdict recorded in the report");
    }

    /**
     * Where the grid loses the Grad cap at 500 m: σ_e blur alone (analytic), then the filled field's exact line integral
     * (trilinear between half-float texel centres, no march), then the march's steps (what the ray draws).
     */
    @Test
    void decomposeTheLoss() throws IOException {
        StringBuilder out = new StringBuilder("E0 decomposition, horizontal profile through the cap (mean of 4 phases):\n"
                + "case | d m | blur only width x / tau x | field line integral width x / tau x | march width x / tau x\n");
        double[] cells = {2, 8, 32};
        for (Object[] c : new Object[][] {{WeaponType.ROCKET, 20.0, 500.0}, {WeaponType.DRONE, 20.0, 500.0}, {WeaponType.ROCKET, 20.0, 150.0}}) {
            List<Clump> cl = clumps((WeaponType) c[0], (Double) c[1], false);
            double d = (Double) c[2];
            java.util.Random r = new java.util.Random(3);
            double wf = 0, tf = 0, wm = 0, tm = 0, cellUsed = 0;
            for (int p = 0; p < PHASES; p++) {
                double ex = 1000 + r.nextDouble() * 512, ey = 70 + r.nextDouble() * 128, ez = 3000 + r.nextDouble() * 512;
                double cx = 0, cy = 0, cz = 0, m = 0;
                for (Clump b : cl) { cx += b.km * b.x; cy += b.km * b.y; cz += b.km * b.z; m += b.km; }
                List<Clump> placed = new ArrayList<>();
                for (Clump b : cl) placed.add(new Clump(b.x - cx / m + ex, b.y - cy / m + ey, b.z - cz / m + ez + d, b.sh, b.sv, b.km));
                Grid g = new Grid(cells, ex, ey, ez, placed);
                for (int k = 0; k < 3; k++) if (!g.per.get(k).isEmpty()) cellUsed = cells[k];
                double reach = Math.atan(80 / d);
                double[] ang = new double[SAMPLES], ex0 = new double[SAMPLES], fl = new double[SAMPLES], mr = new double[SAMPLES];
                for (int s = 0; s < SAMPLES; s++) {
                    double a = -reach + 2 * reach * s / (SAMPLES - 1);
                    ang[s] = a;
                    double dx = Math.sin(a), dz = Math.cos(a);
                    ex0[s] = exactTau(placed, ex, ey, ez, dx, 0, dz);
                    fl[s] = g.lineIntegral(dx, 0, dz);
                    double sum = 0;
                    for (int k = 0; k < JITTERS; k++) sum += g.march(dx, 0, dz, (k + 0.5) / JITTERS, d < VOLUME_FAR ? 0 : VOLUME_FAR / dz);
                    mr[s] = sum / JITTERS;
                }
                double we = fwhm(ang, ex0), pe = max(ex0);
                wf += fwhm(ang, fl) / we / PHASES;
                tf += max(fl) / pe / PHASES;
                wm += fwhm(ang, mr) / we / PHASES;
                tm += max(mr) / pe / PHASES;
            }
            // blur alone: every clump σ → √(σ² + (cell/2)²), same mass; analytic profile of the cap
            List<Clump> blurred = new ArrayList<>();
            double half = cellUsed / 2;
            for (Clump b : cl) blurred.add(new Clump(b.x, b.y, b.z + d, Math.sqrt(b.sh * b.sh + half * half), Math.sqrt(b.sv * b.sv + half * half), b.km));
            List<Clump> sharp = new ArrayList<>();
            for (Clump b : cl) sharp.add(new Clump(b.x, b.y, b.z + d, b.sh, b.sv, b.km));
            double reach = Math.atan(80 / d);
            double[] ang = new double[SAMPLES], e1 = new double[SAMPLES], e2 = new double[SAMPLES];
            double cy = 0, m = 0;
            for (Clump b : cl) { cy += b.km * b.y; m += b.km; }
            for (int s = 0; s < SAMPLES; s++) {
                double a = -reach + 2 * reach * s / (SAMPLES - 1);
                ang[s] = a;
                e1[s] = exactTau(sharp, 0, cy / m, 0, Math.sin(a), 0, Math.cos(a));
                e2[s] = exactTau(blurred, 0, cy / m, 0, Math.sin(a), 0, Math.cos(a));
            }
            out.append(String.format(Locale.ROOT, "%s cap %.0fs (cell %.0f m) | %.0f | %.2f / %.3f | %.2f / %.3f | %.2f / %.3f\n", c[0], (Double) c[1], cellUsed, d,
                    fwhm(ang, e2) / fwhm(ang, e1), max(e2) / max(e1), wf, tf, wm, tm));
        }
        Path file = Path.of("build/reports/e0-decomposition.txt");
        Files.writeString(file, out.toString());
        System.out.println(out);
    }
}
