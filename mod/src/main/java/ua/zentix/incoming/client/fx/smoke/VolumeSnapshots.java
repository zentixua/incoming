package ua.zentix.incoming.client.fx.smoke;

/**
 * Clumps of one volume source ({@link SmokeGrid.Source#volume}) between refreshes. A source's model is re-emitted only when due and
 * while the frame's refresh budget lasts ({@link #beginFrame}); every frame the grid gets the last two refreshes crossfaded by mass
 * (the older fades out over the time between them), so a refresh never steps the volume: hundreds of clouds share a fixed CPU cost,
 * and matter only moves and changes as smoothly as its law between two samples.
 * <p>
 * A refresh also merges the clumps the grid cannot tell apart: those whose centres fall in one cell of the cascade that will hold
 * them (cell by eye distance at refresh), by mass and moments (mean position, σ² plus spread of centres), as {@code SmokePuffs}
 * merges puffs. The grid blurs a clump to its cell anyway ({@link SmokeGrid#resolved}), so this loses nothing it could draw and keeps a
 * ring of a hundred dust clumps at a few table rows far away.
 */
public final class VolumeSnapshots {
    /** Numbers per clump: centre, half-segment, σh, σv, soot, dust, water kg, dust albedo rgb, kelvin, rise. */
    static final int W = 16;
    /** Refresh budget a frame, ns (the grid's CPU share; the puff path's preparation has its own 2 ms). */
    static final long FRAME_NANOS = 1_500_000;

    private static long spent;
    private static java.util.function.LongSupplier clock = System::nanoTime;

    /** A new grid frame: refresh budget restarts ({@link SmokeGrid#build}). */
    static void beginFrame() {
        spent = 0;
    }

    /** Test clock. */
    static void clock(java.util.function.LongSupplier c) {
        clock = c;
    }

    /** Model output for a moment: emits clumps, false when the source is exhausted. */
    @FunctionalInterface
    public interface Producer {
        boolean emit(double seconds, SmokeGrid.Sink out);
    }

    private double[] older = new double[W * 32], newer = new double[W * 32], staging = new double[W * 32];
    private int olderCount, newerCount, stagingCount;
    private double olderAt = Double.NaN, newerAt = Double.NaN;
    private final java.util.HashMap<Long, Integer> cells = new java.util.HashMap<>();

    /**
     * Refresh period at source age, s: a young cloud changes within a frame (every frame), an old one over minutes (up to 1.5 s).
     * presentation: the sample rate, not the model.
     */
    static double period(double age) {
        return age < 8 ? 0 : Math.min(1.5, 0.05 + age / 40);
    }

    /**
     * Clumps at {@code seconds} into {@code out}: refresh from {@code p} if due ({@link #period} at {@code age}) and the frame budget
     * allows (a source with no sample yet always refreshes), then the crossfade of the last two samples. False: exhausted.
     */
    public boolean emit(double seconds, double age, double eyeX, double eyeY, double eyeZ, Producer p, SmokeGrid.Sink out) {
        boolean none = Double.isNaN(newerAt) || seconds < newerAt;
        if (none || seconds - newerAt >= period(age) && spent < FRAME_NANOS) {
            long t0 = clock.getAsLong();
            stagingCount = 0;
            boolean alive = p.emit(seconds, STAGE);
            spent += clock.getAsLong() - t0;
            if (!alive) return false;
            merge(eyeX, eyeY, eyeZ);
            double[] s = older;
            older = newer;
            olderCount = newerCount;
            olderAt = none ? Double.NaN : newerAt;
            newer = staging;
            newerCount = stagingCount;
            newerAt = seconds;
            staging = s;
        }
        // the older sample fades out over the time between the two (a young cloud: no older, no fade)
        double w = Double.isNaN(olderAt) ? 1 : Math.clamp((seconds - newerAt) / Math.max(newerAt - olderAt, 1e-3), 0, 1);
        if (w < 1) replay(older, olderCount, 1 - w, out);
        replay(newer, newerCount, w, out);
        return true;
    }

    private static void replay(double[] d, int n, double share, SmokeGrid.Sink out) {
        for (int k = 0; k < n; k++) {
            int i = k * W;
            out.segment(d[i], d[i + 1], d[i + 2], d[i + 3], d[i + 4], d[i + 5], d[i + 6], d[i + 7], d[i + 8] * share, d[i + 9] * share,
                    d[i + 10] * share, (float) d[i + 11], (float) d[i + 12], (float) d[i + 13], d[i + 14], d[i + 15]);
        }
    }

    /** Staging sink of the refresh in progress. */
    private final SmokeGrid.Sink STAGE = new SmokeGrid.Sink() {
        @Override
        public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                            double water, float dr, float dg, float db, double kelvin, double rise) {
            if (soot + dust + water <= 0 || !(sh > 0) || !(sv > 0)) return;
            if ((stagingCount + 1) * W > staging.length) staging = java.util.Arrays.copyOf(staging, staging.length * 2);
            double[] d = staging;
            int i = stagingCount++ * W;
            d[i] = x; d[i + 1] = y; d[i + 2] = z; d[i + 3] = ax; d[i + 4] = ay; d[i + 5] = az; d[i + 6] = sh; d[i + 7] = sv;
            d[i + 8] = soot; d[i + 9] = dust; d[i + 10] = water; d[i + 11] = dr; d[i + 12] = dg; d[i + 13] = db; d[i + 14] = kelvin;
            d[i + 15] = rise;
        }
    };

    /**
     * Cell the grid will hold a clump in at eye distance {@code d}, m: the finest cascade whose half-side keeps it with margin
     * (a clump's three σ inside), the coarsest beyond.
     */
    static double cell(double d) {
        for (int c = 0; c < SmokeGrid.CASCADES - 1; c++) {
            if (d < 0.35 * SmokeGrid.N * SmokeGrid.CELL[c]) return SmokeGrid.CELL[c];
        }
        return SmokeGrid.CELL[SmokeGrid.CASCADES - 1];
    }

    /**
     * Point clumps (no segment) whose centres share a grid cell become one, with the same masses, the mass-weighted centre and
     * σ² = Σ m(σ² + offset²)/Σ m on each axis (horizontal: mean of x and z), albedo by dust mass, temperature and rise by total mass.
     * Segments stay as they are (stem pieces: few, and their axis is their shape).
     */
    void merge(double eyeX, double eyeY, double eyeZ) {
        double[] d = staging;
        int n = stagingCount, out = 0;
        if (merged.length < d.length) merged = new double[d.length];
        if (acc.length < n * 6) acc = new double[n * 6];
        java.util.Arrays.fill(acc, 0, n * 6, 0);
        double[] o = merged;
        cells.clear();
        for (int k = 0; k < n; k++) {
            int i = k * W;
            double m = d[i + 8] + d[i + 9] + d[i + 10];
            if (d[i + 3] != 0 || d[i + 4] != 0 || d[i + 5] != 0) {
                // a segment keeps its axis: copied as it is, its moments marked by zero total
                System.arraycopy(d, i, o, out * W, W);
                out++;
                continue;
            }
            double cell = cell(Math.sqrt(sq(d[i] - eyeX) + sq(d[i + 1] - eyeY) + sq(d[i + 2] - eyeZ)));
            long key = ((((long) Math.floor(d[i] / cell)) & 0xFFFFF) << 40 | (((long) Math.floor(d[i + 1] / cell)) & 0xFFFFF) << 20
                    | (((long) Math.floor(d[i + 2] / cell)) & 0xFFFFF)) * 4 + cellIndex(cell);
            Integer at = cells.get(key);
            int to;
            if (at == null) {
                to = out++;
                cells.put(key, to);
                java.util.Arrays.fill(o, to * W, to * W + W, 0);
            } else {
                to = at;
            }
            int a = to * 6, j = to * W;
            acc[a] += m * d[i];
            acc[a + 1] += m * d[i + 1];
            acc[a + 2] += m * d[i + 2];
            acc[a + 3] += m * (d[i + 6] * d[i + 6] + 0.5 * (d[i] * d[i] + d[i + 2] * d[i + 2]));
            acc[a + 4] += m * (d[i + 7] * d[i + 7] + d[i + 1] * d[i + 1]);
            acc[a + 5] += m;
            o[j + 8] += d[i + 8];
            o[j + 9] += d[i + 9];
            o[j + 10] += d[i + 10];
            o[j + 11] += d[i + 11] * d[i + 9];
            o[j + 12] += d[i + 12] * d[i + 9];
            o[j + 13] += d[i + 13] * d[i + 9];
            o[j + 14] += d[i + 14] * m;
            o[j + 15] += d[i + 15] * m;
        }
        for (int to = 0; to < out; to++) {
            int a = to * 6, j = to * W;
            double m = acc[a + 5];
            if (m <= 0) continue; // a segment row
            double x = acc[a] / m, y = acc[a + 1] / m, z = acc[a + 2] / m;
            double sh2 = acc[a + 3] / m - 0.5 * (x * x + z * z), sv2 = acc[a + 4] / m - y * y;
            o[j] = x;
            o[j + 1] = y;
            o[j + 2] = z;
            o[j + 6] = Math.sqrt(Math.max(sh2, 1e-6));
            o[j + 7] = Math.sqrt(Math.max(sv2, 1e-6));
            double dust = o[j + 9];
            if (dust > 0) {
                o[j + 11] /= dust;
                o[j + 12] /= dust;
                o[j + 13] /= dust;
            }
            o[j + 14] /= m;
            o[j + 15] /= m;
        }
        // the merged rows become the staging sample
        merged = staging;
        staging = o;
        stagingCount = out;
    }

    private double[] merged = new double[W * 32], acc = new double[6 * 32];

    private static int cellIndex(double cell) {
        for (int c = 0; c < SmokeGrid.CASCADES; c++) if (SmokeGrid.CELL[c] == cell) return c;
        return 3;
    }

    private static double sq(double v) {
        return v * v;
    }

    /** Clumps in the newest sample (diagnostics). */
    public int clumps() {
        return newerCount;
    }
}
