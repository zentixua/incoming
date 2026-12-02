package ua.zentix.incoming.client.fx.smoke;

import java.util.Arrays;

/**
 * The raid's haze: the blast-cloud matter no volume slot draws (clouds past the slot cap, a slot fading in or out, old clouds
 * past their handover, {@code FarBlasts}), laid on one world-anchored grid drawn in the volume ray ({@code hero.glsl}, a row of
 * kind 3). No life or law of its own: each cloud's matter is its model's at its age (its cached volume shape), weighted by the
 * share its slot leaves, so it thins and ends with the cloud ({@link CloudModel#life}); clouds that overlap add their matter in
 * the cells they share (no merging logic). Without Minecraft.
 * <p>
 * Each part of a cloud's shape ({@link HeroShape} layout) is laid as a Gaussian column of its matter (extinction × volume) with
 * the second moments of its profile: the cap (plateau ellipsoid, variance 0.1903·R² per axis), the stem (tube pieces along its
 * axis), the crushed skirt and the wave-lifted ground dust (flat discs). A cell holds three layers (cap, stem, low dust), each
 * its column extinction per square metre, mean height and vertical σ and soot share, the cell's albedo of non-soot matter, and
 * the three layers' combined moments (the light's samples): {@link #TEXELS_PER_CELL} texels. The grid has {@link #N}² cells of
 * {@link #CELL} around the eye, its origin on whole world cells (the grid does not swim as the eye moves).
 */
public final class HazeField {
    /** Cells per side. */
    public static final int N = 64;
    /** Texels per cell: three layers, the albedo, and the three layers' combined moments (the light's samples read only it). */
    public static final int TEXELS_PER_CELL = 5;
    /** Table rows the grid takes (256 texels a row). */
    public static final int ROWS = N * N * TEXELS_PER_CELL / 256;
    /**
     * The cell, m: fixed, so a cloud's haze never depends on which other clouds are in it (a cell following the farthest
     * contributor jumped 8 → 64 m when a far cloud joined, the near cloud's column ×0.38: Review856HazeTest). The grid, 1 km,
     * centred on the eye on whole world cells, covers a town's raid; a cloud outside it keeps its volume or matter rows.
     */
    public static final double CELL = 16;
    /** Coverage of a cloud by the grid (its centre's distance from the eye along x or z, m): whole within, none past. */
    static final double COVER_FROM = 300, COVER_TO = 450;

    /**
     * The share of a cloud the haze may draw by its place (eye-relative x, z of its centre): 1 well inside the grid, falling
     * smoothly to 0 before its edge (a cloud drifting out hands back to its volume or matter rows without a step).
     */
    public static double coverage(double dx, double dz) {
        double d = Math.max(Math.abs(dx), Math.abs(dz)), u = Math.clamp((d - COVER_FROM) / (COVER_TO - COVER_FROM), 0, 1);
        return 1 - u * u * (3 - 2 * u);
    }
    /** Plateau ellipsoid variance per axis in units of its half-axis² (HeroShape: cap). */
    static final double CAP_VAR = 0.1903;
    /** Pieces a stem is laid in along its axis. */
    static final int STEM_PIECES = 4;
    /** Layers: cap, stem, low dust. */
    static final int CAP = 0, STEM = 1, LOW = 2;

    /** Parts collected this frame: centre x, z (eye-relative), σh, extinction, mean height, σv, soot share, albedo r, g, b, layer. */
    private double[] parts = new double[64 * 11];
    private int count;
    /** Sums per cell and layer: e, e·h, e·(h² + σv²), e·soot; per cell: e·r, e·g, e·b of the non-soot matter. */
    private final double[] sums = new double[N * N * 3 * 4], colour = new double[N * N * 3];
    private final double cell = CELL;
    private double originX, originZ;
    private double minY, maxY;

    /** The eye's world x, z (the grid's cells sit on whole world cells: it does not swim as the eye moves). */
    private double eyeX, eyeZ;

    /** Clears this frame's parts (the grid keeps its cell size); the eye at world (x, z). */
    public void begin(double x, double z) {
        count = 0;
        eyeX = x;
        eyeZ = z;
    }

    /** As {@link #begin(double, double)} with the eye at the world's origin (tests). */
    public void begin() {
        begin(0, 0);
    }

    /** Scenario log: parts, cell, the grid's corner (eye-relative) and the extinction it holds. */
    public String describe() {
        return String.format(java.util.Locale.ROOT, "haze parts %d cell %.0f corner %.0f %.0f", count, cell, originX, originZ);
    }

    /** Parts collected this frame. */
    public int parts() {
        return count;
    }

    /** Cell size, m, and the grid's origin (eye-relative, its corner) after {@link #write}. */
    public double cell() {
        return cell;
    }

    /**
     * One cloud's shape ({@link HeroShape#TEXELS} × 4 floats at {@code at}, positions relative to its base point) at weight
     * {@code w} (the share no volume draws), its base point eye-relative at (bx, by, bz).
     */
    public void add(float[] s, int at, double w, double bx, double by, double bz) {
        if (!(w > 1e-4)) return;
        double r = s[at + 3], rv = s[at + 4], torus = s[at + 5], peak = s[at + 6], capSoot = s[at + 7];
        if (peak > 0 && r > 0 && rv > 0) {
            double e = w * peak * HeroShape.capVolume(torus) * r * r * rv;
            double sh = Math.sqrt(CAP_VAR) * r, sv = Math.sqrt(CAP_VAR) * rv;
            part(bx + s[at], bz + s[at + 2], sh, e, by + s[at + 1], sv, capSoot, s, at + 28, CAP);
        }
        double lambda = s[at + 19];
        if (lambda > 0) {
            double ax = s[at + 12], ay = s[at + 13], az = s[at + 14], tx = s[at + 16], ty = s[at + 17], tz = s[at + 18];
            double len = Math.sqrt(sq(tx - ax) + sq(ty - ay) + sq(tz - az)), ra = s[at + 15], rb = s[at + 48], soot = s[at + 49];
            for (int k = 0; k < STEM_PIECES; k++) {
                double f = (k + 0.5) / STEM_PIECES, rr = ra + (rb - ra) * f;
                double piece = len / STEM_PIECES;
                // a tube's cross-section variance rs²/6 per axis (HeroShape.TUBE_SIGMAS), its piece's length along it
                double sh = Math.sqrt(rr * rr / 6 + sq((tx - ax) / STEM_PIECES) / 12 + sq((tz - az) / STEM_PIECES) / 12);
                double sv = Math.sqrt(rr * rr / 6 + sq((ty - ay) / STEM_PIECES) / 12);
                part(bx + ax + (tx - ax) * f, bz + az + (tz - az) * f, sh, w * lambda * piece, by + ay + (ty - ay) * f, sv, soot, s, at + 32, STEM);
            }
        }
        flat(s, at, 5, 6, at + 36, w, bx, by, bz);
        flat(s, at, 13, 14, at + 32, w, bx, by, bz);
    }

    /** A flat part (skirt: texels 5/6, ground dust: 13/14): a superellipsoid disc of radius R and height H. */
    private void flat(float[] s, int at, int centre, int size, int albedo, double w, double bx, double by, double bz) {
        int c = at + centre * 4, z = at + size * 4;
        double rad = s[c + 3], h = s[z], k = s[z + 1];
        if (!(k > 0 && rad > 0 && h > 0)) return;
        double e = w * k * HeroShape.SKIRT_VOLUME * rad * rad * h;
        // a flat (1 − d²)₊ disc: horizontal variance R²/6 per axis, the layer standing on the ground up to H
        part(bx + s[c], bz + s[c + 2], rad / Math.sqrt(6), e, by + s[c + 1] + 0.35 * h, 0.25 * h, 0, s, albedo, LOW);
    }

    private void part(double x, double z, double sh, double e, double y, double sv, double soot, float[] s, int albedo, int layer) {
        if (!(e > 0) || Math.max(Math.abs(x), Math.abs(z)) > 0.5 * N * CELL) return;
        if ((count + 1) * 11 > parts.length) parts = Arrays.copyOf(parts, parts.length * 2);
        int o = count * 11;
        parts[o] = x; parts[o + 1] = z; parts[o + 2] = Math.max(sh, 0.5); parts[o + 3] = e; parts[o + 4] = y; parts[o + 5] = Math.max(sv, 0.5);
        parts[o + 6] = soot; parts[o + 7] = s[albedo]; parts[o + 8] = s[albedo + 1]; parts[o + 9] = s[albedo + 2]; parts[o + 10] = layer;
        count++;
    }

    /**
     * The grid of this frame's parts: the cells into {@code cells} at {@code cellsAt} (the table's haze rows) and the haze row
     * (kind 3) at {@code rowAt}: texel 0 origin x, z (eye-relative), cell size, N; 7 weight; 9 size for the light's samples; 10/11
     * bounds; 14.z 1; 15 one column box. False: no haze this frame.
     */
    public boolean write(float[] table, int rowAt, float[] cells, int cellsAt) {
        if (count == 0) return false;
        double x0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
        minY = Double.MAX_VALUE;
        maxY = -Double.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            int o = i * 11;
            double reach = 3 * parts[o + 2];
            x0 = Math.min(x0, parts[o] - reach); x1 = Math.max(x1, parts[o] + reach);
            z0 = Math.min(z0, parts[o + 1] - reach); z1 = Math.max(z1, parts[o + 1] + reach);
            minY = Math.min(minY, parts[o + 4] - 3 * parts[o + 5]); maxY = Math.max(maxY, parts[o + 4] + 3 * parts[o + 5]);
        }
        // centred on the eye, the corner on whole world cells (positions are eye-relative)
        originX = Math.floor(eyeX / cell - 0.5 * N) * cell - eyeX;
        originZ = Math.floor(eyeZ / cell - 0.5 * N) * cell - eyeZ;
        Arrays.fill(sums, 0);
        Arrays.fill(colour, 0);
        double[] wx = new double[N], wz = new double[N];
        for (int i = 0; i < count; i++) {
            int o = i * 11;
            // the cells' share of the part's column (separable Gaussian, normalised over the cells it reaches, its matter whole)
            double sh = Math.sqrt(sq(parts[o + 2]) + sq(0.5 * cell));
            int ix0 = Math.max(0, (int) Math.floor((parts[o] - 3 * sh - originX) / cell)), ix1 = Math.min(N - 1, (int) Math.floor((parts[o] + 3 * sh - originX) / cell));
            int iz0 = Math.max(0, (int) Math.floor((parts[o + 1] - 3 * sh - originZ) / cell)), iz1 = Math.min(N - 1, (int) Math.floor((parts[o + 1] + 3 * sh - originZ) / cell));
            if (ix1 < ix0 || iz1 < iz0) continue;
            double sx = 0, sz = 0;
            for (int ix = ix0; ix <= ix1; ix++) sx += wx[ix] = Math.exp(-sq(originX + (ix + 0.5) * cell - parts[o]) / (2 * sh * sh));
            for (int iz = iz0; iz <= iz1; iz++) sz += wz[iz] = Math.exp(-sq(originZ + (iz + 0.5) * cell - parts[o + 1]) / (2 * sh * sh));
            if (!(sx > 0 && sz > 0)) continue;
            double e = parts[o + 3] / (sx * sz * cell * cell), y = parts[o + 4], sv = parts[o + 5], soot = parts[o + 6];
            int layer = (int) parts[o + 10];
            for (int iz = iz0; iz <= iz1; iz++)
                for (int ix = ix0; ix <= ix1; ix++) {
                    double v = e * wx[ix] * wz[iz];
                    int c = iz * N + ix, q = (c * 3 + layer) * 4;
                    sums[q] += v; sums[q + 1] += v * y; sums[q + 2] += v * (y * y + sv * sv); sums[q + 3] += v * soot;
                    double dust = v * (1 - soot);
                    colour[c * 3] += dust * parts[o + 7]; colour[c * 3 + 1] += dust * parts[o + 8]; colour[c * 3 + 2] += dust * parts[o + 9];
                }
        }
        for (int c = 0; c < N * N; c++) {
            double dust = 0, all = 0, allH = 0, allH2 = 0, allSoot = 0;
            for (int l = 0; l < 3; l++) {
                int q = (c * 3 + l) * 4, t = cellsAt + (c * TEXELS_PER_CELL + l) * 4;
                double e = sums[q];
                if (e > 0) {
                    double mean = sums[q + 1] / e, var = Math.max(sums[q + 2] / e - mean * mean, 0.25);
                    cells[t] = (float) e; cells[t + 1] = (float) mean; cells[t + 2] = (float) Math.sqrt(var); cells[t + 3] = (float) (sums[q + 3] / e);
                    dust += e - sums[q + 3];
                    all += e; allH += sums[q + 1]; allH2 += sums[q + 2]; allSoot += sums[q + 3];
                } else {
                    cells[t] = 0; cells[t + 1] = 0; cells[t + 2] = 1; cells[t + 3] = 0;
                }
            }
            int t = cellsAt + (c * TEXELS_PER_CELL + 3) * 4;
            if (dust > 0) {
                cells[t] = (float) (colour[c * 3] / dust); cells[t + 1] = (float) (colour[c * 3 + 1] / dust); cells[t + 2] = (float) (colour[c * 3 + 2] / dust);
            } else {
                cells[t] = cells[t + 1] = cells[t + 2] = 0.5f;
            }
            cells[t + 3] = 0;
            int u = cellsAt + (c * TEXELS_PER_CELL + 4) * 4;
            if (all > 0) {
                double mean = allH / all;
                cells[u] = (float) all; cells[u + 1] = (float) mean; cells[u + 2] = (float) Math.sqrt(Math.max(allH2 / all - mean * mean, 0.25));
                cells[u + 3] = (float) (allSoot / all);
            } else {
                cells[u] = 0; cells[u + 1] = 0; cells[u + 2] = 1; cells[u + 3] = 0;
            }
        }
        Arrays.fill(table, rowAt, rowAt + HeroShape.TEXELS * 4, 0f);
        table[rowAt] = (float) originX; table[rowAt + 1] = (float) originZ; table[rowAt + 2] = (float) cell; table[rowAt + 3] = N;
        // 7: weight 1 (the cells hold the weighted matter), 9: no row-wide soot share (per cell), size for the light's samples
        table[rowAt + 28] = 0.5f; table[rowAt + 29] = 0.5f; table[rowAt + 30] = 0.5f; table[rowAt + 31] = 1f;
        table[rowAt + 36] = 0f; table[rowAt + 37] = (float) Math.max(4 * cell, 8);
        double bx0 = Math.max(x0, originX), bx1 = Math.min(x1, originX + N * cell), bz0 = Math.max(z0, originZ), bz1 = Math.min(z1, originZ + N * cell);
        table[rowAt + 40] = (float) bx0; table[rowAt + 41] = (float) minY; table[rowAt + 42] = (float) bz0; table[rowAt + 43] = 3f;
        table[rowAt + 44] = (float) bx1; table[rowAt + 45] = (float) maxY; table[rowAt + 46] = (float) bz1;
        table[rowAt + 58] = 1f;
        table[rowAt + 60] = (float) (0.5 * (bx0 + bx1)); table[rowAt + 61] = (float) minY; table[rowAt + 62] = (float) (0.5 * (bz0 + bz1));
        table[rowAt + 63] = (float) (0.5 * Math.max(bx1 - bx0, bz1 - bz0));
        return true;
    }

    /**
     * Noise-free extinction at eye-relative p from the written cells (1/m), as {@code hero.glsl} hazeSmooth: the Java twin the
     * tests integrate. Each layer's column, mean height and σ bilinear between the four nearest cell centres, weighted by their
     * columns.
     */
    public static double extinction(float[] table, int rowAt, float[] cells, int cellsAt, double px, double py, double pz) {
        double ox = table[rowAt], oz = table[rowAt + 1], cell = table[rowAt + 2];
        int n = (int) table[rowAt + 3];
        double u = (px - ox) / cell - 0.5, v = (pz - oz) / cell - 0.5;
        int i0 = (int) Math.floor(u), j0 = (int) Math.floor(v);
        double fu = u - i0, fv = v - j0, sum = 0;
        for (int l = 0; l < 3; l++) {
            double e = 0, m = 0, m2 = 0;
            for (int k = 0; k < 4; k++) {
                int i = i0 + (k & 1), j = j0 + (k >> 1);
                if (i < 0 || j < 0 || i >= n || j >= n) continue;
                double w = ((k & 1) == 1 ? fu : 1 - fu) * ((k >> 1) == 1 ? fv : 1 - fv);
                int t = cellsAt + ((j * n + i) * TEXELS_PER_CELL + l) * 4;
                double ce = cells[t] * w;
                e += ce; m += ce * cells[t + 1]; m2 += ce * (sq(cells[t + 1]) + sq(cells[t + 2]));
            }
            if (!(e > 0)) continue;
            double mean = m / e, sd = Math.sqrt(Math.max(m2 / e - mean * mean, 0.25));
            sum += e / (Math.sqrt(2 * Math.PI) * sd) * Math.exp(-Math.min(sq(py - mean) / (2 * sd * sd), 30));
        }
        return sum;
    }

    static double sq(double v) {
        return v * v;
    }
}
