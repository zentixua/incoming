package ua.zentix.incoming.client.fx.smoke;

/**
 * The ground under a blast cloud's low dust (the crushed skirt and the wave-lifted ground dust, {@link HeroShape}): a grid of
 * {@link #N} × {@link #N} nodes over a square holding both parts' discs, which the volume ray ({@code hero.glsl} heroGround)
 * reads bilinearly, so the dust's density is its profile over the ground under each point (height fog over a heightfield, as the
 * nuclear pall over its {@code PallGround} map). Each node holds two heights of the dust-carrying surface ({@code FarTerrain.dust}:
 * water and roofs stop it, leaves do not), read on a lattice {@link #step} apart:
 * <ul>
 *   <li>the stand, where the layer's profile stands: the lower sixth of the surface over the node's own cell, the heavy dust's
 *   own rule for the surface under it ({@link GroundDust#UNDER_RANK}): streets between roofs and lower ground count, a pit or a
 *   crater a few percent of the cell does not;</li>
 *   <li>the floor, how deep it pools: the lowest surface over the four cells the node is a corner of and a lattice step past
 *   them, so the bilinear floor is at or below every surface there a step wide or more.</li>
 * </ul>
 * Between floor and stand the dust has its foot's density (a heavy layer fills the hollows under it: a street, a crater, the
 * lower ground past a terrace's edge), above the stand its profile; what lies under a surface is hidden by the world. A floor
 * taken as the stand drops the layer into every pit around it (the dust around a crater 8 m deep lies under the ground there);
 * a stand without the floor leaves a gap of clear air over ground lower than it. Unknown columns take the part's own base. A
 * crater dug since the cloud's relief was read ({@link #lower}) lowers the floor around it and the stand of the cells it fills a
 * sixth of.
 * <p>
 * Built on the client thread from the terrain cache ({@code FarBlasts}) by a {@link Build} that reads its lattice over as many
 * frames as the read budget takes, kept per cloud and rebuilt when the discs leave its square, outgrow it or after
 * {@link #REFRESH_TICKS} (blocks broken, a crater dug); the grid it replaces draws until then.
 */
public final class LowGround {
    /** Nodes per side. */
    public static final int N = 15;
    /**
     * Table texels per cloud ({@code hero_list.glsl} GROUND_TEXELS): a header (centre x, steepest slope, centre z, half size), then
     * each node row in {@link #N} − 1 texels, texel i holding node i's and node i + 1's stand and floor: a bilinear read is two texels.
     */
    public static final int TEXELS = 1 + (N - 1) * N;
    /** Clouds a table row of 256 texels holds ({@code hero_list.glsl} GROUND_PER_ROW). */
    public static final int PER_ROW = 1;
    /** Ticks a grid stands before it is read again (est.: a crater digs and blocks fall within a second). */
    public static final int REFRESH_TICKS = 20;
    /** Smallest half size, m: a cell of about 1 m. */
    static final double HALF_MIN = 7.5;
    /** Lattice steps across the grid's square at most (the read cost: at most 112² columns a build, the footprints a cell and a step past it). */
    static final int LATTICE = 96;

    /** Absolute surface height (first air above the dust-carrying top) of block column x, z; NaN unknown. */
    @FunctionalInterface
    public interface Surface {
        double at(int x, int z);
    }

    private final float[] stand = new float[N * N], floor = new float[N * N];
    private final float[][] both = {stand, floor};
    private double cx, cz, half, min, max, slope;
    private long built = Long.MIN_VALUE;
    private boolean ready;

    public boolean ready() {
        return ready;
    }

    public double half() {
        return half;
    }

    /** Lowest floor and highest stand, absolute. */
    public double min() {
        return min;
    }

    public double max() {
        return max;
    }

    /** Steepest rise of the stand or the floor between neighbouring nodes, m per m. */
    public double slope() {
        return slope;
    }

    /** Half size for discs spanning {@code need} m from their centre: the next power of two of 1.25 × that, at least {@link #HALF_MIN}. */
    public static double halfFor(double need) {
        double h = HALF_MIN;
        while (h < 1.25 * need) h *= 2;
        return h;
    }

    /** Lattice step, m, for a grid of half size {@code half}: a block, or the square over {@link #LATTICE}. */
    static double step(double half) {
        return Math.max(1, 2 * half / LATTICE);
    }

    /**
     * Whether the grid serves discs within [x0, x1] × [z0, z1] (absolute) at {@code tick}: built, covering them, not twice as coarse
     * as they need, and read within {@link #REFRESH_TICKS}.
     */
    public boolean serves(double x0, double z0, double x1, double z1, long tick) {
        if (!ready || tick - built >= REFRESH_TICKS || tick < built) return false;
        double need = 0.5 * Math.max(x1 - x0, z1 - z0);
        return covers(x0, z0, x1, z1) && half <= 2 * halfFor(need);
    }

    /** Whether the grid covers those discs at all (a stale or coarse grid still draws them over their ground until rebuilt). */
    public boolean covers(double x0, double z0, double x1, double z1) {
        return ready && x0 >= cx - half && x1 <= cx + half && z0 >= cz - half && z1 <= cz + half;
    }

    /**
     * Reads the grid for discs within [x0, x1] × [z0, z1] (absolute) from {@code surface} at once ({@link Build}). Unknown nodes take
     * {@code fallback} (absolute), the part's own base.
     */
    public void build(Surface surface, double x0, double z0, double x1, double z1, double fallback, long tick) {
        Build b = new Build();
        b.start(this, x0, z0, x1, z1, fallback, tick);
        b.step(surface, Long.MAX_VALUE);
    }

    /**
     * One grid's read, resumable: a square of {@link #halfFor} the discs' half span, its centre on a quarter of its size (a
     * drifting disc keeps its grid until it leaves it), read row by row of its lattice until a deadline, then each node's stand
     * (the lower sixth over its cell) and floor (the lowest over its footprint).
     */
    public static final class Build {
        private LowGround target;
        private double cx, cz, half, fallback, step, from;
        private long tick;
        private int side, row;
        private float[] lattice = new float[0], rows = new float[0], cell = new float[0];
        private final int[] lo = new int[N], hi = new int[N], in = new int[N], out = new int[N];

        /** Drops the read under way (its grid keeps what it had). */
        public void cancel() {
            target = null;
        }

        public void start(LowGround target, double x0, double z0, double x1, double z1, double fallback, long tick) {
            double h = halfFor(0.5 * Math.max(x1 - x0, z1 - z0) + 1), q = 0.25 * h;
            // the snapped square still holds the discs (the snap moves it by at most an eighth of its size, the margin a quarter)
            cx = q * Math.round(0.5 * (x0 + x1) / q);
            cz = q * Math.round(0.5 * (z0 + z1) / q);
            half = h;
            this.fallback = fallback;
            this.tick = tick;
            this.target = target;
            step = LowGround.step(h);
            double c = 2 * h / (N - 1);
            // the lattice spans the outer nodes' footprints, a cell and a step past the square
            from = -h - c - step;
            side = (int) Math.ceil((2 * h + 2 * c + 2 * step) / step) + 1;
            if (lattice.length < side * side) lattice = new float[side * side];
            row = 0;
        }

        /** Reads rows until {@code deadline} ({@link System#nanoTime}); true once the grid is built (then the build is idle). */
        public boolean step(Surface surface, long deadline) {
            if (target == null) return true;
            while (row < side) {
                double z = cz + from + row * step;
                int bz = (int) Math.floor(z), at = row * side;
                for (int i = 0; i < side; i++) lattice[at + i] = (float) surface.at((int) Math.floor(cx + from + i * step), bz);
                row++;
                if (row < side && System.nanoTime() > deadline) return false;
            }
            finish();
            return true;
        }

        private void finish() {
            LowGround g = target;
            target = null;
            double c = 2 * half / (N - 1);
            for (int i = 0; i < N; i++) {
                double node = -half + i * c;
                // the floor's footprint: the four cells the node is a corner of and a step past them, so every point's four corners
                // are at or below any surface there a step wide or more (it overlaps the footprint by a step: the lattice reads it),
                // and so is their bilinear mean
                lo[i] = Math.max((int) Math.ceil((node - c - step - from) / step - 1e-6), 0);
                hi[i] = Math.min((int) Math.floor((node + c + step - from) / step + 1e-6), side - 1);
                // the stand's: the node's own cell
                in[i] = Math.max((int) Math.ceil((node - 0.5 * c - from) / step - 1e-6), 0);
                out[i] = Math.min((int) Math.floor((node + 0.5 * c - from) / step + 1e-6), side - 1);
            }
            // the floor separably: each lattice row's lowest within each node column's footprint, then each node's of those rows
            if (rows.length < side * N) rows = new float[side * N];
            for (int r = 0; r < side; r++)
                for (int i = 0; i < N; i++) rows[r * N + i] = lowest(lattice, r * side, 1, lo[i], hi[i]);
            for (int j = 0; j < N; j++)
                for (int i = 0; i < N; i++) {
                    float f = lowest(rows, i, N, lo[j], hi[j]);
                    float s = under(i, j);
                    if (Float.isNaN(s)) s = (float) fallback;
                    if (Float.isNaN(f)) f = s;
                    g.floor[j * N + i] = Math.min(f, s);
                    g.stand[j * N + i] = s;
                }
            g.cx = cx;
            g.cz = cz;
            g.half = half;
            g.settle();
            g.built = tick;
            g.ready = true;
        }

        /** Node (i, j)'s stand: the lower sixth of the known surface over its cell ({@link GroundDust#UNDER_RANK}); NaN when none is known. */
        private float under(int i, int j) {
            int n = (out[i] - in[i] + 1) * (out[j] - in[j] + 1);
            if (cell.length < n) cell = new float[n];
            n = 0;
            for (int r = in[j]; r <= out[j]; r++)
                for (int k = in[i]; k <= out[i]; k++) {
                    float v = lattice[r * side + k];
                    if (!Float.isNaN(v)) cell[n++] = v;
                }
            if (n == 0) return Float.NaN;
            java.util.Arrays.sort(cell, 0, n);
            return cell[Math.min(n - 1, n / GroundDust.UNDER_RANK)];
        }

        /** The lowest known of a[at + k·stride] for k in [from, to]; NaN when none is known. */
        private static float lowest(float[] a, int at, int stride, int from, int to) {
            float low = Float.NaN;
            for (int k = from; k <= to; k++) {
                float v = a[at + k * stride];
                if (!Float.isNaN(v) && !(v >= low)) low = v;
            }
            return low;
        }
    }

    /** A flat grid at {@code level} (absolute) over those discs: until the first read, or with no terrain at all. */
    public void flat(double x0, double z0, double x1, double z1, double level) {
        cx = 0.5 * (x0 + x1);
        cz = 0.5 * (z0 + z1);
        half = halfFor(0.5 * Math.max(x1 - x0, z1 - z0) + 1);
        java.util.Arrays.fill(stand, (float) level);
        java.util.Arrays.fill(floor, (float) level);
        settle();
        built = Long.MIN_VALUE;
        ready = true;
    }

    /**
     * The crater dug since the relief was read (centre x, z, radius r, floor {@code bottom}, absolute), as the read would take it:
     * the floor of every node whose footprint it reaches goes down to its floor, and the stand of every node whose cell it fills a
     * sixth of or more ({@link GroundDust#UNDER_RANK}).
     */
    public void lower(double x, double z, double r, double bottom) {
        if (!ready || !(r > 0) || !(bottom < Double.MAX_VALUE)) return;
        double c = 2 * half / (N - 1), reach = c + step(half);
        boolean moved = false;
        for (int j = 0; j < N; j++)
            for (int i = 0; i < N; i++) {
                int k = j * N + i;
                double nx = cx - half + i * c, nz = cz - half + j * c;
                if (bottom < floor[k] && Math.hypot(Math.max(Math.abs(nx - x) - reach, 0), Math.max(Math.abs(nz - z) - reach, 0)) <= r) {
                    floor[k] = (float) bottom;
                    moved = true;
                }
                if (bottom < stand[k] && filled(nx, nz, c, x, z, r) * GroundDust.UNDER_RANK >= 1) {
                    stand[k] = (float) bottom;
                    moved = true;
                }
            }
        if (moved) settle();
    }

    /** Share of the cell c wide around (nx, nz) inside the disc of radius r around (x, z), on 8 × 8 points. */
    private static double filled(double nx, double nz, double c, double x, double z, double r) {
        if (Math.abs(nx - x) > r + c || Math.abs(nz - z) > r + c) return 0;
        int inside = 0;
        for (int b = 0; b < 8; b++)
            for (int a = 0; a < 8; a++)
                if (Math.hypot(nx + c * ((a + 0.5) / 8 - 0.5) - x, nz + c * ((b + 0.5) / 8 - 0.5) - z) <= r) inside++;
        return inside / 64.0;
    }

    private void settle() {
        double c = 2 * half / (N - 1);
        min = Double.MAX_VALUE;
        max = -Double.MAX_VALUE;
        slope = 0;
        for (int j = 0; j < N; j++)
            for (int i = 0; i < N; i++) {
                min = Math.min(min, floor[j * N + i]);
                max = Math.max(max, stand[j * N + i]);
                // the stand's and the floor's (the ray's step below the floor follows it, heroGap)
                for (float[] y : both) {
                    if (i + 1 < N) slope = Math.max(slope, Math.abs(y[j * N + i + 1] - y[j * N + i]) / c);
                    if (j + 1 < N) slope = Math.max(slope, Math.abs(y[(j + 1) * N + i] - y[j * N + i]) / c);
                }
            }
        // the bilinear surface inside a cell rises no faster than its edges' sum across the diagonal
        slope *= Math.sqrt(2);
    }

    /** The stand at absolute x, z, as the shader reads it ({@code heroGround}.x: bilinear, clamped to the grid). */
    public double at(double x, double z) {
        return bilinear(stand, x, z);
    }

    /** The floor at absolute x, z ({@code heroGround}.y). */
    public double floorAt(double x, double z) {
        return bilinear(floor, x, z);
    }

    private double bilinear(float[] y, double x, double z) {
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
        int t = at + 4;
        for (int j = 0; j < N; j++)
            for (int i = 0; i + 1 < N; i++, t += 4) {
                int k = j * N + i;
                out[t] = (float) (stand[k] - oy);
                out[t + 1] = (float) (floor[k] - oy);
                out[t + 2] = (float) (stand[k + 1] - oy);
                out[t + 3] = (float) (floor[k + 1] - oy);
            }
    }
}
