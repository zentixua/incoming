package ua.zentix.incoming.client.fx.smoke;

/**
 * The ground under a blast cloud's low dust (the crushed skirt and the wave-lifted ground dust, {@link HeroShape}): a grid of
 * {@link #N} × {@link #N} heights over a square holding both parts' discs, which the volume ray ({@code hero.glsl} heroGround)
 * reads bilinearly, so the dust's density is its profile over the ground under each point (height fog over a heightfield, as the
 * nuclear pall over its {@code PallGround} map). Each node is the lowest dust-carrying surface ({@code FarTerrain.dust}: water
 * and roofs stop it, leaves do not) among the 3 × 3 samples half a cell apart around it: between nodes the ground is then at or
 * below every surface there, so the dust reaches the street between roofs and the floor of a dip, and what lies below the
 * surface is hidden by the world. Unknown columns take the part's own base. A crater dug since the cloud's relief was read
 * ({@link #lower}) lowers the nodes around it to its floor: the crater is the cloud's source and holds its dust.
 * <p>
 * Built on the client thread from the terrain cache ({@code FarBlasts}), kept per cloud and rebuilt when the discs leave its
 * square, outgrow it or after {@link #REFRESH_TICKS} (blocks broken, a crater dug).
 */
public final class LowGround {
    /** Nodes per side. */
    public static final int N = 16;
    /** Table texels per cloud ({@code hero_list.glsl} GROUND_TEXELS): a header (centre x, steepest slope, centre z, half size), then the heights four a texel. */
    public static final int TEXELS = 1 + N * N / 4;
    /** Clouds a table row of 256 texels holds ({@code hero_list.glsl} GROUND_PER_ROW). */
    public static final int PER_ROW = 3;
    /** Ticks a grid stands before it is read again (est.: a crater digs and blocks fall within a second). */
    public static final int REFRESH_TICKS = 20;
    /** Smallest half size, m: a cell of 1 m. */
    static final double HALF_MIN = 7.5;

    /** Absolute surface height (first air above the dust-carrying top) of block column x, z; NaN unknown. */
    @FunctionalInterface
    public interface Surface {
        double at(int x, int z);
    }

    private final float[] y = new float[N * N];
    private double cx, cz, half, min, max, slope;
    private long built = Long.MIN_VALUE;
    private boolean ready;

    public boolean ready() {
        return ready;
    }

    public double half() {
        return half;
    }

    /** Lowest and highest node, absolute. */
    public double min() {
        return min;
    }

    public double max() {
        return max;
    }

    /** Steepest rise between neighbouring nodes, m per m. */
    public double slope() {
        return slope;
    }

    /** Half size for discs spanning {@code need} m from their centre: the next power of two of 1.25 × that, at least {@link #HALF_MIN}. */
    public static double halfFor(double need) {
        double h = HALF_MIN;
        while (h < 1.25 * need) h *= 2;
        return h;
    }

    /**
     * Whether the grid serves discs within [x0, x1] × [z0, z1] (absolute) at {@code tick}: built, covering them, not twice as coarse
     * as they need, and read within {@link #REFRESH_TICKS}.
     */
    public boolean serves(double x0, double z0, double x1, double z1, long tick) {
        if (!ready || tick - built >= REFRESH_TICKS || tick < built) return false;
        double need = 0.5 * Math.max(x1 - x0, z1 - z0);
        return x0 >= cx - half && x1 <= cx + half && z0 >= cz - half && z1 <= cz + half && half <= 2 * halfFor(need);
    }

    /** Whether the grid covers those discs at all (a stale or coarse grid still draws them over their ground until rebuilt). */
    public boolean covers(double x0, double z0, double x1, double z1) {
        return ready && x0 >= cx - half && x1 <= cx + half && z0 >= cz - half && z1 <= cz + half;
    }

    /**
     * Reads the grid for discs within [x0, x1] × [z0, z1] (absolute) from {@code surface}: a square of {@link #halfFor} their half
     * span, its centre on a quarter of its size (a drifting disc keeps its grid until it leaves it). Unknown nodes take
     * {@code fallback} (absolute), the part's own base.
     */
    public void build(Surface surface, double x0, double z0, double x1, double z1, double fallback, long tick) {
        double h = halfFor(0.5 * Math.max(x1 - x0, z1 - z0) + 1), q = 0.25 * h;
        double mx = 0.5 * (x0 + x1), mz = 0.5 * (z0 + z1);
        double gx = q * Math.round(mx / q), gz = q * Math.round(mz / q);
        // the snapped square still holds the discs (the snap moves it by at most an eighth of its size, the margin a quarter)
        cx = gx;
        cz = gz;
        half = h;
        double cell = 2 * h / (N - 1), step = 0.5 * cell;
        int fine = 2 * N + 1;
        double[] s = FINE.get();
        for (int j = 0; j < fine; j++)
            for (int i = 0; i < fine; i++) {
                double x = cx - h - step + i * step, z = cz - h - step + j * step;
                s[j * fine + i] = surface.at((int) Math.floor(x), (int) Math.floor(z));
            }
        min = Double.MAX_VALUE;
        max = -Double.MAX_VALUE;
        for (int j = 0; j < N; j++)
            for (int i = 0; i < N; i++) {
                double low = Double.NaN;
                for (int b = 0; b < 3; b++)
                    for (int a = 0; a < 3; a++) {
                        double v = s[(2 * j + b) * fine + 2 * i + a];
                        if (!Double.isNaN(v) && !(v >= low)) low = v;
                    }
                if (Double.isNaN(low)) low = fallback;
                y[j * N + i] = (float) low;
            }
        settle();
        built = tick;
        ready = true;
    }

    /** A flat grid at {@code level} (absolute) over those discs: until the first read, or with no terrain at all. */
    public void flat(double x0, double z0, double x1, double z1, double level) {
        cx = 0.5 * (x0 + x1);
        cz = 0.5 * (z0 + z1);
        half = halfFor(0.5 * Math.max(x1 - x0, z1 - z0) + 1);
        java.util.Arrays.fill(y, (float) level);
        settle();
        built = Long.MIN_VALUE;
        ready = true;
    }

    /**
     * The crater dug since the relief was read (centre x, z, radius r, floor {@code bottom}, absolute): every node of a cell the
     * crater reaches goes down to its floor, so the ground between them is at or below it over the whole crater.
     */
    public void lower(double x, double z, double r, double bottom) {
        if (!ready || !(r > 0) || !(bottom < Double.MAX_VALUE)) return;
        double cell = 2 * half / (N - 1), reach = r + cell * Math.sqrt(2);
        boolean moved = false;
        for (int j = 0; j < N; j++)
            for (int i = 0; i < N; i++) {
                double nx = cx - half + i * cell, nz = cz - half + j * cell;
                if (Math.hypot(nx - x, nz - z) > reach || !(bottom < y[j * N + i])) continue;
                y[j * N + i] = (float) bottom;
                moved = true;
            }
        if (moved) settle();
    }

    private void settle() {
        double cell = 2 * half / (N - 1);
        min = Double.MAX_VALUE;
        max = -Double.MAX_VALUE;
        slope = 0;
        for (int j = 0; j < N; j++)
            for (int i = 0; i < N; i++) {
                double v = y[j * N + i];
                min = Math.min(min, v);
                max = Math.max(max, v);
                if (i + 1 < N) slope = Math.max(slope, Math.abs(y[j * N + i + 1] - v) / cell);
                if (j + 1 < N) slope = Math.max(slope, Math.abs(y[(j + 1) * N + i] - v) / cell);
            }
        // the bilinear surface inside a cell rises no faster than its edges' sum across the diagonal
        slope *= Math.sqrt(2);
    }

    /** The ground at absolute x, z, as the shader reads it ({@code heroGround}: bilinear, clamped to the grid). */
    public double at(double x, double z) {
        double u = Math.clamp(((x - cx) / half * 0.5 + 0.5), 0, 1) * (N - 1), v = Math.clamp(((z - cz) / half * 0.5 + 0.5), 0, 1) * (N - 1);
        int i = Math.min((int) u, N - 2), j = Math.min((int) v, N - 2);
        double fu = u - i, fv = v - j;
        double a = y[j * N + i] + (y[j * N + i + 1] - y[j * N + i]) * fu;
        double b = y[(j + 1) * N + i] + (y[(j + 1) * N + i + 1] - y[(j + 1) * N + i]) * fu;
        return a + (b - a) * fv;
    }

    /** The grid into {@code out} at {@code at} ({@link #TEXELS} texels), positions relative to (ox, oy, oz): the eye. */
    public void write(float[] out, int at, double ox, double oy, double oz) {
        out[at] = (float) (cx - ox);
        out[at + 1] = (float) slope;
        out[at + 2] = (float) (cz - oz);
        out[at + 3] = (float) half;
        for (int k = 0; k < N * N; k++) out[at + 4 + k] = (float) (y[k] - oy);
    }

    private static final ThreadLocal<double[]> FINE = ThreadLocal.withInitial(() -> new double[(2 * N + 1) * (2 * N + 1)]);
}
