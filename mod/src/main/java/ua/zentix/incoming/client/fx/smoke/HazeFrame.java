package ua.zentix.incoming.client.fx.smoke;

import java.util.Arrays;

/**
 * Prototype of evaluator (b) of the conventional-smoke design review, CPU side: the smooth smoke of a frame (settled blast
 * clouds and their ground-dust layers) as a table of axis-aligned Gaussians, with each clump's light depths and 16 × 16 px tile
 * lists for the pall ray ({@code fx_pall}: {@code hazeSetup}). Without Minecraft or OpenGL ({@code fx/layer/HazePass} uploads).
 * <ol>
 * <li><b>Source snapshot</b> ({@link #source}): one source's clumps (any {@link SmokeGrid.Sink} segment; a segment becomes the
 * axis-aligned Gaussian of the same second moments) merged within the source where they lie closer than their σ
 * ({@link #merge}), then each clump's optical depths toward the sun, away from it, up and down from its centre through its
 * own source's clumps, closed form ({@link HazeRay#along}): the cloud-scale self-shadow, per source as the puffs' envelope
 * ({@code SmokePuffs.sunThrough}). Cross-source shadow is not counted (prototype limit).</li>
 * <li><b>Frame</b> ({@link #frame}): all snapshots merged again across sources by the same rule (moment-preserving, SCIPUFF-like:
 * centres in one cell of their own σ octave), light depths blended by extinction; eye-relative table.</li>
 * <li><b>Tiles</b> ({@link #bin}): each clump's 3σ box projected; every 16 × 16 full-frame pixel tile keeps at most
 * {@link #PER_TILE} clumps, the strongest by central optical depth along the view (overflow counted: {@link #dropped}).</li>
 * </ol>
 * Texture layout ({@link #texels}, RGBA32F, {@link #WIDTH} texels a row): clump i at texels 4i..4i+3 (eye-relative centre, σh;
 * σv, peak extinction, asymmetry g', 0; albedo ω' rgb, 0; τ to sun, away, up, down); tile lists from row {@link #tileRow}:
 * tile t at texels 4t..4t+3, 16 clump indices (−1 none).
 */
public final class HazeFrame {
    public static final int TILE = 16, PER_TILE = 16, WIDTH = 1024, MAX = 4096, CLUMP_TEXELS = 4;
    /** Clump box half-width in σ for binning (beyond 3σ a Gaussian holds 0.3 % of its column; matches {@code SmokeGrid.REACH}). */
    static final double REACH = 3;
    /** Clumps whose central depth along the view stays below this add nothing visible (8-bit frame) and are not binned. */
    static final double SEEN = 1e-3;

    /**
     * Staged clump fields (doubles): x y z σh² σv² ext Σext·ω'r Σext·ω'g Σext·ω'b Σext·g' Σext·τsun Σext·τaway Σext·τup Σext·τdown,
     * part (0 cap: soot or rising gas; 1 stem: a segment; 2 ground layer).
     */
    static final int F = 15;
    /**
     * A settled source keeps one Gaussian per part (cap, stem, ground layer: moment-matched): its ring of ground-dust sectors,
     * spread by then to σh comparable with the ring's radius, becomes a disc (prototype choice; false: merge only within σ).
     */
    public static boolean COLLAPSE = true;

    /** One source's clumps, merged, with light depths: what a refresh keeps until the next one. */
    public static final class Snapshot {
        public double[] c = new double[F * 64];
        public int n;
        /** Seconds at which it was taken (the refresh order). */
        public double at = Double.NEGATIVE_INFINITY;
    }

    /** Frame output. */
    public final float[] texels = new float[WIDTH * 4 * rows()];
    public int count, tilesX, tilesY;
    public double dropped, binned;
    public int tileRow, overfull, maxList;
    public long nanosMerge, nanosBin;
    private double[] all = new double[F * 1024];
    private int allN;
    private final int[] listN = new int[(4096 / TILE) * (2560 / TILE) + 1];

    /** Texture rows for the table and the largest tile grid ({@code HazePass}). */
    public static int rowsTotal() {
        return rows();
    }

    static int rows() {
        // clump table plus tile lists of a 4096 × 2560 frame (larger frames bin into the same tile count: coarser tiles)
        return MAX * CLUMP_TEXELS / WIDTH + (4096 / TILE) * (2560 / TILE) * 4 / WIDTH + 1;
    }

    /** Sink collecting one source's segments as staged clumps (mass-extinction, albedo and asymmetry as {@link SmokeGrid}). */
    public static final class Collect implements SmokeGrid.Sink {
        double[] c = new double[F * 64];
        int n;

        public void clear() {
            n = 0;
        }

        @Override
        public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                            double water, float dr, float dg, float db, double kelvin, double rise) {
            double ks = SmokeGrid.SOOT_K * soot, kd = SmokeGrid.dustK(dr, dg, db) * dust, kw = SmokeGrid.DROP_K * water, ext = ks + kd + kw;
            if (!(ext > 0) || !(sh > 0) || !(sv > 0)) return;
            if ((n + 1) * F > c.length) c = Arrays.copyOf(c, c.length * 2);
            int at = n++ * F;
            c[at] = x;
            c[at + 1] = y;
            c[at + 2] = z;
            // a segment ±a holds variance a²/3 along it: horizontal parts averaged over the two horizontal axes
            c[at + 3] = sh * sh + (ax * ax + az * az) / 6;
            c[at + 4] = sv * sv + ay * ay / 3;
            c[at + 5] = ext;
            c[at + 6] = ks * SmokeGrid.SOOT_W + kd * dr + kw * SmokeGrid.DROP_W;
            c[at + 7] = ks * SmokeGrid.SOOT_W + kd * dg + kw * SmokeGrid.DROP_W;
            c[at + 8] = ks * SmokeGrid.SOOT_W + kd * db + kw * SmokeGrid.DROP_W;
            c[at + 9] = ks * SmokeGrid.SOOT_G + kd * SmokeGrid.DUST_G + kw * SmokeGrid.DROP_G;
            c[at + 14] = ax != 0 || ay != 0 || az != 0 ? 1 : soot > 0 || rise > 0 ? 0 : 2;
            for (int f = 10; f < 14; f++) c[at + f] = 0;
        }
    }

    /**
     * Source snapshot from collected clumps ({@code in}): merged within the source, then light depths toward the sun
     * (sx, sy, sz unit, up) through the source's own clumps.
     */
    public static void source(Collect in, double sx, double sy, double sz, double seconds, Snapshot out) {
        if (out.c.length < in.c.length) out.c = new double[in.c.length];
        System.arraycopy(in.c, 0, out.c, 0, in.n * F);
        out.n = COLLAPSE ? collapse(out.c, in.n) : merge(out.c, in.n);
        out.at = seconds;
        lightDepths(out.c, out.n, sx, sy, sz);
    }

    /** Light depths (τ sun, away, up, down) at each clump centre through the given clumps (closed form). */
    static void lightDepths(double[] c, int n, double sx, double sy, double sz) {
        float[] g = new float[n * HazeRay.STRIDE];
        for (int i = 0; i < n; i++) {
            int at = i * F, gt = i * HazeRay.STRIDE;
            double sh = Math.sqrt(c[at + 3]), sv = Math.sqrt(c[at + 4]);
            g[gt] = (float) c[at];
            g[gt + 1] = (float) c[at + 1];
            g[gt + 2] = (float) c[at + 2];
            g[gt + 3] = (float) sh;
            g[gt + 4] = (float) sv;
            g[gt + 5] = (float) (c[at + 5] / (Math.pow(2 * Math.PI, 1.5) * sh * sh * sv));
        }
        double[] o = new double[4];
        double[][] dirs = {{sx, sy, sz}, {-sx, -sy, -sz}, {0, 1, 0}, {0, -1, 0}};
        for (int i = 0; i < n; i++) {
            int at = i * F;
            for (int d = 0; d < 4; d++) {
                double tau = 0;
                for (int k = 0; k < n; k++) {
                    HazeRay.along(g, k * HazeRay.STRIDE, g[i * HazeRay.STRIDE], g[i * HazeRay.STRIDE + 1], g[i * HazeRay.STRIDE + 2], dirs[d][0],
                            dirs[d][1], dirs[d][2], 0, 1e9, o);
                    tau += o[0];
                }
                c[at + 10 + d] = c[at + 5] * tau;
            }
        }
    }

    /**
     * Moment-preserving merge of clumps whose centres share one cell of their σ octave (horizontal cell 2^⌊log2 σh⌋, vertical
     * 2^⌊log2 σv⌋, same octaves): merged clumps lie within about one σ of each other, where the sum of the Gaussians is
     * itself nearly one Gaussian. Fields are summed by extinction (light depths, albedo, asymmetry ride along). Returns the
     * new count (in place, order of first appearance).
     */
    private static int merge(double[] c, int n, boolean byPart) {
        java.util.HashMap<Long, Integer> cells = new java.util.HashMap<>(Math.max(16, n * 2));
        int out = 0;
        // accumulate raw moments in place: mass, Σm·x, Σm·(x² + σ²) …; first pass writes sums into slots
        double[] acc = new double[n * 10];
        int[] slot = new int[n];
        int[] head = new int[n];
        for (int i = 0; i < n; i++) {
            int at = i * F;
            double sh = Math.sqrt(c[at + 3]), sv = Math.sqrt(c[at + 4]);
            int kh = Math.getExponent(sh), kv = Math.getExponent(sv);
            double ch = Math.scalb(1.0, kh), cv = Math.scalb(1.0, kv);
            long key = ((long) (kh & 0x3f) << 58) ^ ((long) (kv & 0x3f) << 52) ^ (((long) Math.floor(c[at] / ch) & 0xfffffL) << 32)
                    ^ (((long) Math.floor(c[at + 2] / ch) & 0xfffffL) << 12) ^ ((long) Math.floor(c[at + 1] / cv) & 0xfffL);
            if (byPart) key = (long) c[at + 14];
            else key = key * 3 + (long) c[at + 14];
            Integer s = cells.get(key);
            if (s == null) {
                s = out++;
                cells.put(key, s);
                head[s] = i;
            }
            slot[i] = s;
            double m = c[at + 5];
            int a = s * 10;
            acc[a] += m;
            acc[a + 1] += m * c[at];
            acc[a + 2] += m * c[at + 1];
            acc[a + 3] += m * c[at + 2];
            acc[a + 4] += m * (c[at] * c[at] + c[at + 2] * c[at + 2] + 2 * c[at + 3]);
            acc[a + 5] += m * (c[at + 1] * c[at + 1] + c[at + 4]);
        }
        double[] merged = new double[out * F];
        for (int i = 0; i < n; i++) {
            int s = slot[i], at = i * F, to = s * F;
            for (int f = 6; f < 14; f++) merged[to + f] += c[at + f];
            merged[to + 14] = c[at + 14];
        }
        for (int s = 0; s < out; s++) {
            int a = s * 10, to = s * F;
            double m = acc[a], x = acc[a + 1] / m, y = acc[a + 2] / m, z = acc[a + 3] / m;
            merged[to] = x;
            merged[to + 1] = y;
            merged[to + 2] = z;
            merged[to + 3] = Math.max((acc[a + 4] / m - x * x - z * z) / 2, 1e-4);
            merged[to + 4] = Math.max(acc[a + 5] / m - y * y, 1e-4);
            merged[to + 5] = m;
        }
        System.arraycopy(merged, 0, c, 0, out * F);
        return out;
    }

    /** One Gaussian per part ({@link #F} field 14), moment-preserving (as {@link #merge} with one cell per part). */
    static int collapse(double[] c, int n) {
        return merge(c, n, true);
    }

    static int merge(double[] c, int n) {
        return merge(c, n, false);
    }

    /** Frame from source snapshots: global merge and eye-relative clump table; then {@link #bin}. */
    public void frame(Snapshot[] sources, int n, double ex, double ey, double ez) {
        long t0 = System.nanoTime();
        allN = 0;
        for (int k = 0; k < n; k++) {
            Snapshot s = sources[k];
            if ((allN + s.n) * F > all.length) all = Arrays.copyOf(all, Math.max(all.length * 2, (allN + s.n) * F));
            System.arraycopy(s.c, 0, all, allN * F, s.n * F);
            allN += s.n;
        }
        allN = merge(all, allN);
        // farthest-from-eye clumps beyond the table: dropped whole (counted)
        count = Math.min(allN, MAX);
        if (allN > MAX) {
            Integer[] order = new Integer[allN];
            for (int i = 0; i < allN; i++) order[i] = i;
            final double[] a = all;
            Arrays.sort(order, (p, q) -> Double.compare(dist2(a, p, ex, ey, ez), dist2(a, q, ex, ey, ez)));
            double[] kept = new double[MAX * F];
            for (int i = 0; i < MAX; i++) System.arraycopy(all, order[i] * F, kept, i * F, F);
            all = kept;
            allN = MAX;
        }
        for (int i = 0; i < count; i++) {
            int at = i * F, tx = i * CLUMP_TEXELS * 4;
            double m = all[at + 5], sh = Math.sqrt(all[at + 3]), sv = Math.sqrt(all[at + 4]);
            texels[tx] = (float) (all[at] - ex);
            texels[tx + 1] = (float) (all[at + 1] - ey);
            texels[tx + 2] = (float) (all[at + 2] - ez);
            texels[tx + 3] = (float) sh;
            texels[tx + 4] = (float) sv;
            texels[tx + 5] = (float) (m / (Math.pow(2 * Math.PI, 1.5) * sh * sh * sv));
            texels[tx + 6] = (float) (all[at + 9] / m);
            texels[tx + 7] = 0;
            texels[tx + 8] = (float) (all[at + 6] / m);
            texels[tx + 9] = (float) (all[at + 7] / m);
            texels[tx + 10] = (float) (all[at + 8] / m);
            texels[tx + 11] = 0;
            for (int d = 0; d < 4; d++) texels[tx + 12 + d] = (float) (all[at + 10 + d] / m);
        }
        nanosMerge = System.nanoTime() - t0;
    }

    private static double dist2(double[] a, int i, double ex, double ey, double ez) {
        double dx = a[i * F] - ex, dy = a[i * F + 1] - ey, dz = a[i * F + 2] - ez;
        return dx * dx + dy * dy + dz * dz;
    }

    /**
     * Tile lists for a w × h full frame and the eye-relative view-projection {@code vp} (column-major 4 × 4, as JOML
     * {@code get(float[])}). Eye on the view axis {@code fx, fy, fz} (unit) for the near-plane test.
     */
    public void bin(float[] vp, int w, int h) {
        long t0 = System.nanoTime();
        int tile = TILE;
        // frames wider than the table's tile grid bin with coarser tiles (the shader reads the same width)
        while ((w + tile - 1) / tile * ((h + tile - 1) / tile) > listN.length - 1) tile *= 2;
        tilesX = (w + tile - 1) / tile;
        tilesY = (h + tile - 1) / tile;
        tileSize = tile;
        int tiles = tilesX * tilesY;
        tileRow = (count * CLUMP_TEXELS + WIDTH - 1) / WIDTH;
        int base = tileRow * WIDTH * 4;
        Arrays.fill(listN, 0, tiles, 0);
        Arrays.fill(texels, base, base + tiles * PER_TILE, -1f);
        if (prio.length < tiles * PER_TILE) prio = new float[tiles * PER_TILE];
        dropped = 0;
        binned = 0;
        faint = 0;
        outside = 0;
        maxTau = 0;
        overfull = 0;
        maxList = 0;
        for (int i = 0; i < count; i++) {
            int tx = i * CLUMP_TEXELS * 4;
            double cx = texels[tx], cy = texels[tx + 1], cz = texels[tx + 2], sh = texels[tx + 3], sv = texels[tx + 4], k = texels[tx + 5];
            double d = Math.sqrt(cx * cx + cy * cy + cz * cz);
            // central depth along the view (σ along the eye ray: horizontal or vertical share of the direction)
            double uy = d > 0 ? Math.abs(cy) / d : 0, along = Math.sqrt((1 - uy * uy) * sh * sh + uy * uy * sv * sv);
            double tau = k * 2.5066283 * along;
            maxTau = Math.max(maxTau, tau);
            if (i == 0) first = String.format(java.util.Locale.ROOT, "first (%.0f %.0f %.0f) sh %.1f sv %.1f k %.2e tau %.3g", cx, cy, cz, sh, sv, k, tau);
            if (tau < SEEN) {
                faint++;
                continue;
            }
            double rx = REACH * sh, ry = REACH * sv;
            if (!rect(vp, w, h, tile, cx, cy, cz, rx, ry, rect)) {
                outside++;
                continue;
            }
            int x0 = rect[0], y0 = rect[1], x1 = rect[2], y1 = rect[3];
            x0 = Math.max(x0, 0);
            y0 = Math.max(y0, 0);
            x1 = Math.min(x1, tilesX - 1);
            y1 = Math.min(y1, tilesY - 1);
            for (int ty = y0; ty <= y1; ty++) {
                for (int txi = x0; txi <= x1; txi++) add(base, ty * tilesX + txi, i, (float) tau);
            }
        }
        for (int t = 0; t < tiles; t++) maxList = Math.max(maxList, listN[t]);
        nanosBin = System.nanoTime() - t0;
    }

    public int tileSize = TILE;
    /** Diagnostics of the last {@link #bin}: clumps too faint to bin, wholly off screen; the largest central depth; clump 0. */
    public int faint, outside;
    public double maxTau;
    public String first = "";
    private final int[] rect = new int[4];
    private final double[] clip = new double[8 * 4];

    /**
     * Tile rectangle of the box centre ± (rx, ry, rx) (eye-relative) under {@code vp}: the projected corners in front of the near
     * plane (w ≥ {@link #NEAR_W}) and the points where the box's 12 edges cross it; an eye inside the box takes the whole frame.
     * False: nothing in front of the eye.
     */
    boolean rect(float[] vp, int w, int h, int tile, double cx, double cy, double cz, double rx, double ry, int[] out) {
        if (Math.abs(cx) <= rx && Math.abs(cy) <= ry && Math.abs(cz) <= rx) {
            out[0] = 0;
            out[1] = 0;
            out[2] = Integer.MAX_VALUE;
            out[3] = Integer.MAX_VALUE;
            return true;
        }
        for (int q = 0; q < 8; q++) {
            double px = cx + ((q & 1) == 0 ? -rx : rx), py = cy + ((q & 2) == 0 ? -ry : ry), pz = cz + ((q & 4) == 0 ? -rx : rx);
            clip[q * 4] = vp[0] * px + vp[4] * py + vp[8] * pz + vp[12];
            clip[q * 4 + 1] = vp[1] * px + vp[5] * py + vp[9] * pz + vp[13];
            clip[q * 4 + 3] = vp[3] * px + vp[7] * py + vp[11] * pz + vp[15];
        }
        double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
        boolean any = false;
        for (int q = 0; q < 8; q++) {
            // the corner itself, if in front
            if (clip[q * 4 + 3] >= NEAR_W) {
                double sx = clip[q * 4] / clip[q * 4 + 3], sy = clip[q * 4 + 1] / clip[q * 4 + 3];
                x0 = Math.min(x0, sx);
                x1 = Math.max(x1, sx);
                y0 = Math.min(y0, sy);
                y1 = Math.max(y1, sy);
                any = true;
            }
            // edges to the corners differing in one bit (each edge once): where they cross w = NEAR_W
            for (int bit = 1; bit < 8; bit <<= 1) {
                int o = q | bit;
                if (o == q) continue;
                double wa = clip[q * 4 + 3], wb = clip[o * 4 + 3];
                if ((wa < NEAR_W) == (wb < NEAR_W)) continue;
                double f = (NEAR_W - wa) / (wb - wa);
                double sx = (clip[q * 4] + f * (clip[o * 4] - clip[q * 4])) / NEAR_W;
                double sy = (clip[q * 4 + 1] + f * (clip[o * 4 + 1] - clip[q * 4 + 1])) / NEAR_W;
                x0 = Math.min(x0, sx);
                x1 = Math.max(x1, sx);
                y0 = Math.min(y0, sy);
                y1 = Math.max(y1, sy);
                any = true;
            }
        }
        if (!any || x1 < -1 || x0 > 1 || y1 < -1 || y0 > 1) return false;
        out[0] = (int) Math.floor(Math.max((x0 * 0.5 + 0.5) * w, 0) / tile);
        out[1] = (int) Math.floor(Math.max((y0 * 0.5 + 0.5) * h, 0) / tile);
        out[2] = (int) Math.floor(Math.min((x1 * 0.5 + 0.5) * w, w - 1) / tile);
        out[3] = (int) Math.floor(Math.min((y1 * 0.5 + 0.5) * h, h - 1) / tile);
        return true;
    }

    /** Clip w of the near plane for binning (eye-relative metres along the view: the pall rays start at the eye). */
    static final double NEAR_W = 0.05;
    private float[] prio = new float[0];

    /** Tile t keeps the PER_TILE strongest clumps; a weaker one replaces nothing and is counted as dropped. */
    private void add(int base, int t, int clump, float tau) {
        int n = listN[t], at = t * PER_TILE;
        binned += tau;
        if (n < PER_TILE) {
            texels[base + at + n] = clump;
            prio[at + n] = tau;
            listN[t] = n + 1;
            return;
        }
        if (n == PER_TILE) overfull++;
        listN[t] = PER_TILE + 1;
        int weakest = 0;
        for (int k = 1; k < PER_TILE; k++) if (prio[at + k] < prio[at + weakest]) weakest = k;
        if (prio[at + weakest] < tau) {
            dropped += prio[at + weakest];
            texels[base + at + weakest] = clump;
            prio[at + weakest] = tau;
        } else {
            dropped += tau;
        }
    }

    /** Tile list entries in use ({@code PER_TILE + 1} means overfull) — for tests and the log line. */
    public int listCount(int t) {
        return Math.min(listN[t], PER_TILE);
    }

    public int clumps() {
        return allN;
    }

    public double[] staged() {
        return all;
    }
}
