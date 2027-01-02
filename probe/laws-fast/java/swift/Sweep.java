package swift;

// from #1668, one line changed (laws-one) and the outer names

import java.util.Arrays;

import front.Ways;
import ua.zentix.base.api.Shock;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/**
 * A trial, not the mod's code (docs/design/laws/trial-blast.md): one front for a charge of any size. It is worked shell by shell from the
 * charge outwards; a cell takes from the shell before it along the ray (short characteristics, Kunasz and Auer 1988) and trades with its
 * neighbours across the way (the paraxial form of diffraction: a shade's edge spreads as the root of wave length times way). Cells grow
 * with the way, {@code size = max(1, way / }{@link #N}{@code )} rounded to a power of two; where they are larger than a block, a chunk is
 * looked at again in blocks, with what the large cells say at its rim. No size of charge is asked about anywhere.
 */
public final class Sweep {
    /** Cells from the charge to the rim of a level: what fixes the detail, one block at 64 m, two at 128. */
    public static final int N = 64;
    /** Blocks round a chunk that are looked at with it, on the side the wave comes from and on the others. */
    static final int AHEAD = 16, BESIDE = 6;
    /** Fitted to the Euler equations (tools: trial-blast.md): how fast a shade fills from its edge, in wave lengths times way; of the peak and of the impulse. */
    public static double SPREAD_PEAK = .7, SPREAD_IMPULSE = 2;
    /** The power of the share that is kept as it spreads: 2 would be the energy of the wave. */
    public static double KEEPS_PEAK = 2, KEEPS_IMPULSE = 2;

    static float root(float v, boolean impulse) {
        double n = impulse ? KEEPS_IMPULSE : KEEPS_PEAK;
        return v <= 0 ? 0 : v == 1 || n == 1 ? v : n == 2 ? (float) Math.sqrt(v) : (float) Math.pow(v, 1 / n);
    }

    static float raise(double v, boolean impulse) {
        double n = impulse ? KEEPS_IMPULSE : KEEPS_PEAK;
        return (float) (v <= 0 ? 0 : v == 1 || n == 1 ? v : n == 2 ? v * v : Math.pow(v, n));
    }

    /** UFC 3-340-02, 2-15.3: drag of a face with the wave on both its sides; how long a wall takes to give (as WaveLoad has them). */
    private static final double DRAG = 1.3, FRONT = 10, GIVES = .1;

    /** The land: blocks, {@link Stuff#UNKNOWN} where it is not in memory, and the highest block of a column (or below {@link #low}). */
    public interface Land extends Cells {
        int top(int x, int z);

        int low();

        int high();

        /** Whether the chunk is in memory. */
        default boolean known(int cx, int cz) {
            return true;
        }
    }

    /** The wave in the open as its cause makes it, by metres: overpressure, Pa, and impulse, Pa·s, of a push that falls off evenly. */
    public interface Wave extends Ways.Open {
        double peak(double r);

        double impulse(double r);

        /** TNT in free air: Kinney and Graham 1985. */
        static Wave tnt(double kg) {
            return new Wave() {
                @Override
                public double peak(double r) {
                    return Shock.peak(r, kg);
                }

                @Override
                public double impulse(double r) {
                    return Shock.impulse(r, kg);
                }
            };
        }
    }

    public interface Out {
        void gone(int x, int y, int z, float seconds);
    }

    /** Runs parts 0 to n - 1 on several threads and comes back when all are done; null: one thread. */
    public interface Threads { void run(int n, java.util.function.IntConsumer part); }
    public Threads threads;

    /** By the share of the wave that is left, in 64ths: how far it still breaks a pane. Null: worked to the rim. */
    public int[] faint;
    /** The shell the front ended in. */
    public int ended = Integer.MAX_VALUE;

    /** {@link #faint} of a wave. */
    public static int[] faint(Wave w) {
        int[] r = new int[65];
        for (int k = 1; k <= 64; k++) {
            double q = k / 64.;
            r[k] = reach(new Wave() { public double peak(double x) { return q * w.peak(x); } public double impulse(double x) { return q * w.impulse(x); } }, true);
        }
        return r;
    }

    final Land land;
    final int ox, oy, oz;
    final Wave wave;
    /** Metres to which the weakest thing there gives way. */
    public final int reach;
    private final Field[] levels;
    /** Whether walls keep the front together ({@link Ways}, the rule itself); -Dways=false: as before, for the comparison. */
    private static final boolean WALLS = !"false".equals(System.getProperty("ways"));
    private Ways ways;
    /** Cells worked, blocks the strength law was asked about. */
    public long cells, asked;

    /** @param kg working in free air: the charge with what the ground gives back */
    public Sweep(Land land, int x, int y, int z, double kg, int reach) {
        this(land, x, y, z, Wave.tnt(kg), reach);
    }

    public Sweep(Land land, int x, int y, int z, Wave wave, int reach) {
        this.land = land;
        ox = x;
        oy = y;
        oz = z;
        this.wave = wave;
        this.reach = reach;
        int n = 1;
        while (N << n - 1 < reach) n++;
        levels = new Field[n];
    }

    /** Where a pane, or without panes a boarded wall, still gives way, m. */
    public static int reach(double kg, boolean panes) {
        return reach(Wave.tnt(kg), panes);
    }

    public static int reach(Wave wave, boolean panes) {
        int m = 2;
        for (double r = 2; r < 2e5; r *= 1.02) {
            double p = wave.peak(r), i = wave.impulse(r);
            boolean soft = panes ? pane(p, i) : (p / 1000 - 8) * (i - 95) >= 800 && p > 8000;
            if (!soft) break;
            m = (int) Math.ceil(r * 1.02);
        }
        return m;
    }

    /** Whether the weakest pane breaks when the wave meets it straight, by {@link Break} itself. */
    private static boolean pane(double p, double i) {
        for (int k = 0; k < 40; k++) if (Break.breaks(Break.ask(PANE, k, 0, 0, p, i, 1, 0, 0))) return true;
        return false;
    }

    private static final Stuff GLASS = Stuff.of(ua.zentix.base.api.Material.GLASS, 1);
    private static final Cells PANE = (x, y, z) -> y == 0 && z == 0 ? x % 2 == 0 || x == 39 ? GLASS : Stuff.AIR : Stuff.AIR;

    /** The large cells to the rim, on the caller's thread; the smallest are blocks and give theirs out at once. */
    public void field(Out out) {
        for (int k = 0; k < levels.length; k++) level(k, out);
        sealed();
    }

    /** The finest level that reaches so far, by the farthest axis. */
    public int levelOf(int far) { int k = 0; while (k < levels.length - 1 && far > N << k) k++; return k; }
    public int levels() { return levels.length; }

    /** One level after the other; what lies within it may be looked at once it is done and packed. */
    public void level(int k, Out out) {
        {
            int s = 1 << k, m = Math.min(N, (reach + s - 1) / s);
            int y0 = Math.max(land.low() - 1, k == 0 ? oy - m : Integer.MIN_VALUE), y1 = land.high() + 1;
            int low = Math.max(-m, Math.floorDiv(y0 - oy, s)), top = Math.min(m, Math.ceilDiv(y1 - oy, s));
            // the charge is so high that no land is in this box: all of it is open
            if (top < low) return;
            Field f = new Field(this, s, -m, low, -m, m, top, m);
            f.sky = f.y1 < m;
            f.roofs();
            if (k > 0) f.inherit(levels[k - 1], N / 2);
            long z = System.nanoTime();
            f.run(k == 0 ? 1 : N / 2 + 1, m, k == 0 ? out : null, null);
            if (SAY) System.out.printf("   level %d: %d x %d x %d cells, %d worked, %.0f ms%n", k, 2 * m + 1, top - low + 1, 2 * m + 1, f.worked, (System.nanoTime() - z) / 1e6);
            levels[k] = f;
            if (k == 0 && WALLS) ways = Ways.of(box(f), m, N, this::larger, out == null ? null : out::gone);
            if (k > 0 && levels[k - 1] != null) levels[k - 1].pack();
        }
    }

    private Ways.Box box(Field f) { return new Ways.Box(land, wave, ox, oy, oz, f.x0, f.y0, f.z0, f.x1, f.y1, f.z1, f.tops, f.peak, f.late, f.open, Math.min(N, reach)); }

    /** The same front through the blocks to so many of them from the charge; null: no land is in that box. */
    private Ways.Box larger(int m) {
        int low = Math.max(-m, land.low() - 1 - oy), top = Math.min(m, land.high() + 1 - oy);
        if (top < low) return null;
        Field f = new Field(this, 1, -m, low, -m, m, top, m);
        f.sky = f.y1 < m;
        f.roofs();
        f.run(1, m, (x, y, z, r) -> {}, null);
        return box(f);
    }

    public void sealed() { for (Field f : levels) if (f != null && f.peak != null) f.pack(); }

    /** Bytes the fields hold. */
    public long bytes() {
        long n = 0;
        for (Field f : levels) if (f != null) n += f.bytes();
        return n;
    }

    /** Whether the blocks of a chunk are not all given out with the fields. */
    public boolean far(int cx, int cz) {
        int x = cx * 16 - ox, z = cz * 16 - oz;
        return levels.length > 1 && Math.max(Math.max(Math.abs(x), Math.abs(x + 15)), Math.max(Math.max(Math.abs(z), Math.abs(z + 15)), oy - land.low())) > N && nearest(cx, cz) <= reach;
    }

    /** The same charge and fields over the land as it is now: chunks that have come since. */
    public Sweep with(Land now) {
        Sweep f = new Sweep(now, ox, oy, oz, wave, reach);
        System.arraycopy(levels, 0, f.levels, 0, levels.length);
        f.ways = ways;
        return f;
    }

    /** For the trial's own check: a chunk within the smallest cells, looked at as one beyond them, from cells twice as large. */
    void chunkAgain(int cx, int cz, Out out) {
        Sweep f = with(land);
        Field two = new Field(f, 2, -N / 2, Math.floorDiv(land.low() - 1 - oy, 2), -N / 2, N / 2, Math.ceilDiv(land.high() + 1 - oy, 2), N / 2);
        two.sky = true;
        two.inherit(levels[0], 4);
        two.run(5, N / 2, null, null);
        two.pack();
        f.levels[0] = two;
        f.again = true;
        f.chunk(cx, cz, out);
    }

    public static boolean SAY = Boolean.getBoolean("say");
    private boolean again;

    /** The share in blocks at a place relative to the charge's front wall, for the trial's own scenes at x = 0: from the fields. */
    float inside(int x, int y, int z) {
        return share(x, y, z, false);
    }

    /** From the charge to the nearest column of a chunk. */
    public double nearest(int cx, int cz) {
        double x = Math.max(0, Math.max(cx * 16 - ox, ox - cx * 16 - 15)), z = Math.max(0, Math.max(cz * 16 - oz, oz - cz * 16 - 15));
        return Math.sqrt(x * x + z * z);
    }

    /** One chunk in blocks; any thread, any order: it reads the fields, the land and nothing another chunk has done. @return cells worked */
    public long chunk(int cx, int cz, Out out) {
        int x0 = cx * 16 - ox, z0 = cz * 16 - oz, x1 = x0 + 15, z1 = z0 + 15, top = land.low(), low = Integer.MAX_VALUE;
        int ax0 = x0 - (x1 > 0 ? AHEAD : BESIDE), ax1 = x1 + (x0 < 0 ? AHEAD : BESIDE), az0 = z0 - (z1 > 0 ? AHEAD : BESIDE), az1 = z1 + (z0 < 0 ? AHEAD : BESIDE);
        for (int x = ax0; x <= ax1; x++) for (int z = az0; z <= az1; z++) {
            int t = land.top(ox + x, oz + z);
            if (t < land.low()) continue;
            top = Math.max(top, t);
            low = Math.min(low, t);
        }
        if (low > top) return 0;
        Field f = new Field(this, 1, ax0, Math.max(land.low() - 1, low - 6) - oy, az0, ax1, top + 2 - oy, az1);
        f.rim();
        int near = Math.max(1, Math.max(Math.max(ax0, -ax1), Math.max(az0, -az1))), far = Math.max(Math.max(Math.abs(ax0), Math.abs(ax1)), Math.max(Math.max(Math.abs(az0), Math.abs(az1)), Math.max(Math.abs(f.y0), Math.abs(f.y1))));
        f.run(near, far, out, new int[]{x0, z0, x1, z1});
        return f.worked;
    }

    /** What a building is given: a box round it in blocks, as a chunk has it, and of every open place in it the share of the open wave's peak and of its push. */
    public final class Box {
        final Field f;
        Box(Field f) { this.f = f; }
        public float share(int x, int y, int z, boolean impulse) {
            x -= ox; y -= oy; z -= oz;
            if (!f.in(x, y, z)) return Sweep.this.share(x + ox, y + oy, z + oz, impulse);
            int i = f.index(x, y, z);
            return f.open[i] <= 0 ? 0 : greater(x, y, z, impulse, root(f.peak[i] / f.open[i], false), root(f.late[i] / f.open[i], true));
        }
    }

    public Box box(int bx0, int bz0, int bx1, int bz1, Out out) {
        int x0 = bx0 - ox, z0 = bz0 - oz, x1 = bx1 - ox, z1 = bz1 - oz, top = land.low(), low = Integer.MAX_VALUE;
        int ax0 = x0 - (x1 > 0 ? AHEAD : BESIDE), ax1 = x1 + (x0 < 0 ? AHEAD : BESIDE), az0 = z0 - (z1 > 0 ? AHEAD : BESIDE), az1 = z1 + (z0 < 0 ? AHEAD : BESIDE);
        for (int x = ax0; x <= ax1; x++) for (int z = az0; z <= az1; z++) { int t = land.top(ox + x, oz + z); if (t < land.low()) continue; top = Math.max(top, t); low = Math.min(low, t); }
        if (low > top) return null;
        Field f = new Field(this, 1, ax0, Math.max(land.low() - 1, low - 6) - oy, az0, ax1, top + 2 - oy, az1);
        f.rim();
        int near = Math.max(1, Math.max(Math.max(ax0, -ax1), Math.max(az0, -az1))), far = Math.max(Math.max(Math.abs(ax0), Math.abs(ax1)), Math.max(Math.max(Math.abs(az0), Math.abs(az1)), Math.max(Math.abs(f.y0), Math.abs(f.y1))));
        f.run(near, far, out, new int[]{x0, z0, x1, z1});
        return new Box(f);
    }

    /** Share of the open wave's peak (or impulse) at metres from the charge, by the cells of that range. */
    float at(int dx, int dy, int dz, boolean impulse) {
        int m = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))), k = 0;
        while (k < levels.length - 1 && m > N << k && !again) k++;
        return levels[k] == null ? 1 : levels[k].mean(dx, dy, dz, impulse);
    }

    /** The share at a place of the world, for tests and bodies: the cells' own, in large cells their mean. */
    public float share(int x, int y, int z, boolean impulse) {
        x -= ox; y -= oy; z -= oz;
        return ways == null ? at(x, y, z, impulse) : greater(x, y, z, impulse, at(x, y, z, false), at(x, y, z, true));
    }

    /** The greater of the two fronts, the open one and the one between walls: peak and push of the same one. */
    private float greater(int x, int y, int z, boolean impulse, float peak, float late) {
        float p = ways == null ? 0 : ways.share(x, y, z, false);
        return p <= peak ? impulse ? late : peak : impulse ? Math.max(late, ways.share(x, y, z, true)) : p;
    }

    /** When the front comes to a place of the world by a way between walls, s; less than nothing where the open front is the stronger: that comes straight. */
    public double seconds(int x, int y, int z) {
        x -= ox; y -= oy; z -= oz;
        return ways == null || ways.share(x, y, z, false) <= at(x, y, z, false) ? -1 : ways.seconds(x, y, z);
    }

    /** How squarely the front meets what stands beside a place on that side, as a cosine: along its way where it came by one, else straight from the charge. */
    public double onto(int x, int y, int z, int ax, int ay, int az) {
        double dx = x - ox, dy = y - oy, dz = z - oz;
        if (seconds(x, y, z) >= 0) return Math.max(0, ways.onto(x - ox, y - oy, z - oz, ax, ay, az));
        return Math.max(0, (dx * ax + dy * ay + dz * az) / Math.max(.5, Math.sqrt(dx * dx + dy * dy + dz * dz)));
    }

    /** A box of cells of one size and the wave in it. Cells are counted from the charge, which is in the middle of one. */
    static final class Field {
        final Sweep of;
        final int s, x0, y0, z0, x1, y1, z1, sx, sy, sz;
        /** What a cell sends on, share of the open wave times the part of its face it goes through, and that part. */
        float[] peak, late, open;
        /** 0: not looked at, 1: given from outside, 2: worked. */
        byte[] done;
        /** In a box of blocks: what stands there. */
        Stuff[] what;
        /** What the standing blocks let round them, of the peak: is there a wave behind a wall? */
        private float [] behind, shown;
        private int [] tops;
        private boolean peakOnly;
        boolean sky;
        long worked;

        /** Below this a cell is dark. */
        private static final float DARK = 4e-6f;

        /** What one thread needs for itself. */
        private static final class Work {
            float[] up = new float[8], diag = new float[8], ringU = new float[8], ringA = new float[8];
            double fill;
            int sx, sy, sz;
            long worked, asked;
            int[] gone = new int[0];
            float[] far = new float[0];
            int many;
            float[] less = new float[0], more = new float[0];
            final float[][] taps = new float[12][0], sums = new float[3][0];
            void line(int n) { if (less.length >= n) return; less = new float[n]; more = new float[n]; for (int k = 0; k < 12; k++) taps[k] = new float[n]; for (int k = 0; k < 3; k++) sums[k] = new float[n]; }
            void room(int n) { if (up.length < n) { up = new float[n]; diag = new float[n]; } if (ringU.length < n + 1) { ringU = new float[n + 1]; ringA = new float[n + 1]; } }
        }

        private final Work own = new Work();
        private Work[] works;

        /** What does not read each other goes to all threads at once; what breaks is told afterwards, in the one order. */
        private void all(int many, java.util.function.BiConsumer<Work, Integer> part, Out out) {
            if (of.threads == null || many == 1) { for (int k = 0; k < many; k++) part.accept(own, k); tell(own, out); return; }
            if (works == null || works.length < many) { works = new Work[many]; for (int k = 0; k < many; k++) works[k] = new Work(); }
            of.threads.run(many, k -> part.accept(works[k], k));
            for (int k = 0; k < many; k++) tell(works[k], out);
        }

        private void tell(Work w, Out out) {
            worked += w.worked;
            of.asked += w.asked;
            w.worked = w.asked = 0;
            for (int k = 0; k < w.many; k++) out.gone(w.gone[3 * k], w.gone[3 * k + 1], w.gone[3 * k + 2], w.far[k]);
            w.many = 0;
        }

        Field(Sweep of, int s, int x0, int y0, int z0, int x1, int y1, int z1) {
            this.of = of;
            this.s = s;
            this.x0 = x0;
            this.y0 = y0;
            this.z0 = z0;
            this.x1 = x1;
            this.y1 = y1;
            this.z1 = z1;
            sy = 1;
            sz = y1 - y0 + 1;
            sx = sz * (z1 - z0 + 1);
            int n = sx * (x1 - x0 + 1);
            peak = new float[n];
            late = new float[n];
            open = new float[n];
            done = new byte[n];
            what = s == 1 ? new Stuff[n] : null;
            tops = s == 1 ? new int[(x1 - x0 + 1) * (z1 - z0 + 1)] : null;
            if (tops != null) for (int x = x0, k = 0; x <= x1; x++) for (int z = z0; z <= z1; z++) tops[k++] = of.land.top(of.ox + x, of.oz + z) - of.oy;
        }

        long bytes() {
            return peak != null ? peak.length * (13L + (what == null ? 0 : 4)) : 3L * kept.length;
        }

        /** What is asked of it from now on, in three bytes a cell: shares and the open part, in 255ths. */
        private byte [] kept, keptLate, keptOpen;

        void pack() {
            int n = peak.length;
            kept = new byte[n];
            keptLate = new byte[n];
            keptOpen = new byte[n];
            int parts = of.threads == null ? 1 : 2 * PARTS;
            all(parts, (w, p) -> {
                for (int i = (int) ((long) n * p / parts), e = (int) ((long) n * (p + 1) / parts); i < e; i++) if (done[i] != 0 && open[i] > 0) {
                    if (peak[i] == 1 && late[i] == 1 && open[i] == 1) { kept[i] = keptLate[i] = keptOpen[i] = -1; continue; }
                    kept[i] = (byte) Math.round(255 * Math.min(1, root(peak[i] / open[i], false)));
                    keptLate[i] = (byte) Math.round(255 * Math.min(1, root(late[i] / open[i], true)));
                    keptOpen[i] = (byte) Math.max(1, Math.round(255 * open[i]));
                }
            }, null);
            peak = late = open = null;
            Arrays.fill(faces, null);
            side = null;
            column = null;
            trade = null;
            works = null;
            behind = shown = null;
            done = null;
            what = null;
            tops = null;
            roofs = null;
        }

        int index(int x, int y, int z) {
            return (x - x0) * sx + (z - z0) * sz + y - y0;
        }

        boolean in(int x, int y, int z) {
            return x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1;
        }

        /** Mean share of the open part of the cells round a place, m from the charge. */
        float mean(int dx, int dy, int dz, boolean impulse) {
            float[] f = impulse ? late : peak;
            double fx = dx / (double) s, fy = dy / (double) s, fz = dz / (double) s, sum = 0, of = 0;
            int ix = (int) Math.floor(fx), iy = (int) Math.floor(fy), iz = (int) Math.floor(fz);
            for (int k = 0; k < 8; k++) {
                int x = ix + (k & 1), y = iy + (k >> 1 & 1), z = iz + (k >> 2);
                double g = (1 - Math.abs(fx - x)) * (1 - Math.abs(fy - y)) * (1 - Math.abs(fz - z));
                if (g <= 0) continue;
                if (!in(x, y, z)) {
                    if (y > y1) {
                        sum += g;
                        of += g;
                    }
                    continue;
                }
                int i = index(x, y, z);
                if (f == null) {
                    double part = (keptOpen[i] & 255) / 255.0;
                    sum += g * part * raise(((impulse ? keptLate[i] : kept[i]) & 255) / 255.0, impulse);
                    of += g * part;
                    continue;
                }
                if (done[i] == 0) continue;
                sum += g * f[i];
                of += g * open[i];
            }
            return of < 1e-6 ? 0 : root((float) (sum / of), impulse);
        }

        /** The shell where the level inside ends. */
        void inherit(Field in, int shell) {
            for (int x = Math.max(x0, -shell); x <= Math.min(x1, shell); x++) for (int z = Math.max(z0, -shell); z <= Math.min(z1, shell); z++) {
                boolean side = Math.max(Math.abs(x), Math.abs(z)) == shell;
                for (int y = Math.max(y0, -shell); y <= Math.min(y1, shell); y += side || y == shell ? 1 : Math.max(1, shell - Math.max(y, -shell))) {
                    if (!side && Math.abs(y) != shell) continue;
                    int i = index(x, y, z);
                    solid(own, x, y, z, Math.abs(x) == shell ? 0 : Math.abs(z) == shell ? 2 : 1);
                    open[i] = (float) (1 - own.fill);
                    peak[i] = raise(in == null ? 1 : in.mean(x * s, y * s, z * s, false), false) * open[i];
                    late[i] = raise(in == null ? 1 : in.mean(x * s, y * s, z * s, true), true) * open[i];
                    done[i] = 1;
                }
            }
        }

        /** The outermost cells of a chunk's box, from the large cells. */
        void rim() {
            for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
                boolean side = x == x0 || x == x1 || z == z0 || z == z1;
                for (int y = y0; y <= y1; y += side ? 1 : Math.max(1, y1 - y0)) {
                    int i = index(x, y, z);
                    done[i] = 1;
                    if (stuff(i, x, y, z).solid()) continue;
                    open[i] = 1;
                    peak[i] = raise(of.at(x, y, z, false), false);
                    late[i] = raise(of.at(x, y, z, true), true);
                }
            }
        }

        private Stuff stuff(int i, int x, int y, int z) {
            Stuff c = what[i];
            if (c == null) {
                // over the highest block of the column there is air, or nothing is known
                c = y > tops[(x - x0) * (z1 - z0 + 1) + z - z0] ? Stuff.AIR : of.land.at(of.ox + x, of.oy + y, of.oz + z);
                // what is not in memory shades nothing: nobody knows of it
                what[i] = c == Stuff.UNKNOWN && of.oy + y >= of.land.low() ? c = Stuff.AIR : c;
            }
            return c;
        }

        /** In large cells: the highest block under each, so that nobody looks for blocks in the open sky. */
        private int[] roofs;
        private void roofs() {
            if (s == 1) return;
            int nx = x1 - x0 + 1, nz = z1 - z0 + 1;
            roofs = new int[nx * nz];
            for (int x = x0, k = 0; x <= x1; x++) for (int z = z0; z <= z1; z++, k++) {
                int t = Integer.MIN_VALUE, px = of.ox + x * s - s / 2, pz = of.oz + z * s - s / 2;
                for (int i = 0; i < s; i++) for (int j = 0; j < s; j++) t = Math.max(t, of.land.top(px + i, pz + j));
                roofs[k] = t;
            }
        }

        /** Whether all of a cell lies over what stands there. */
        private boolean over(int x, int y, int z) {
            int k = (x - x0) * (z1 - z0 + 1) + z - z0;
            return s == 1 ? y > tops[k] : of.oy + y * s - s / 2 > Math.max(roofs[k], of.land.low() - 1);
        }

        /** Into the thread's own work: share of a large cell's face that is blocked along an axis, by at most four looks a side; and a block of what blocks it that could break. */
        private boolean solid(Work k_, int x, int y, int z, int axis) {
            k_.fill = 0;
            if (what != null) {
                Stuff c = stuff(index(x, y, z), x, y, z);
                k_.fill = c.solid() ? 1 : 0;
                return false;
            }
            if (roofs != null && over(x, y, z)) return false;
            // four lines a side, each looked along block by block: a wall one block thick is not missed
            int n = Math.min(4, s), step = s / n, x0 = of.ox + x * s - s / 2, y0 = of.oy + y * s - s / 2, z0 = of.oz + z * s - s / 2, half = step / 2, shut = 0;
            boolean soft = false;
            for (int i = 0; i < n; i++) for (int k = 0; k < n; k++) for (int j = 0; j < s; j++) {
                int px = x0 + (axis == 0 ? j : i * step + half), py = y0 + (axis == 1 ? j : (axis == 0 ? i : k) * step + half), pz = z0 + (axis == 2 ? j : k * step + half);
                if (axis == 1 && j == 0) {
                    int t = of.land.top(px, pz);
                    if (t < y0) break;
                } else if (axis != 1 && of.land.top(px, pz) < py) continue;
                Stuff c = of.land.at(px, py, pz);
                if (!c.solid() || c == Stuff.UNKNOWN && py >= of.land.low()) continue;
                shut++;
                if (!c.natural() && !soft) {
                    soft = true;
                    k_.sx = px;
                    k_.sy = py;
                    k_.sz = pz;
                }
                break;
            }
            k_.fill = shut / (double) (n * n);
            return soft;
        }

        /** @param core blocks beyond the fields are given out only in these columns; null: all */
        void run(int from, int to, Out out, int [] core) {
            if (from == 1 && s == 1 && in(0, 0, 0)) {
                int i = index(0, 0, 0);
                peak[i] = late[i] = open[i] = 1;
                done[i] = 1;
            }
            if (sky) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
                int i = index(x, y1, z);
                if (done[i] != 0) continue;
                peak[i] = late[i] = open[i] = 1;
                done[i] = 1;
            }
            // a wave still there when the reflected blow has cleared asks what is behind a wall: once more over the standing blocks, first
            if (out != null && lasts(to)) {
                peakOnly = true;
                for (int m = from; m <= to; m++) { shell(m, null, null, false); if (of.faint != null && core == null && !(WALLS && s == 1) && faint(m)) break; }
                peakOnly = false;
                // that answer stays as it is beside the second; what was given from outside is given again
                behind = peak;
                shown = open;
                peak = new float[behind.length];
                open = new float[behind.length];
                int parts = of.threads == null ? 1 : 2 * PARTS, n = done.length;
                all(parts, (w, p) -> {
                    for (int i = (int) ((long) n * p / parts), e = (int) ((long) n * (p + 1) / parts); i < e; i++) {
                        if (done[i] == 1) { peak[i] = behind[i]; open[i] = shown[i]; } else done[i] = 0;
                    }
                }, null);
            }
            for (int m = from; m <= to; m++) { shell(m, out, core, true); if (of.faint != null && s == 1 && core == null && !WALLS && faint(m)) { of.ended = m; break; } }
        }

        /** Whether at the rim the push outlasts the clearing of a face one block wide: below that nothing depends on what is behind. */
        private boolean lasts(int to) {
            double p = of.wave.peak(to * s), i = of.wave.impulse(to * s);
            return 2 * i / p > 3 / Shock.front(p);
        }

        /** One side of a shell at work: what comes to its cells, their open part, where they lie. */
        private static final class Face {
            float[] v = new float[0], w = new float[0], a = new float[0];
            int[] at = new int[0];
            int axis, sign, b, b0, b1, c, c0, c1, nb, nc;
            /** By line: the place from which on it is open sky up to {@link #skyTo}, all worked at once. */
            int[] skyFrom = new int[0], skyTo = new int[0];
            boolean even, there;
            final boolean[] evens = new boolean[PARTS];
            final float[] firsts = new float[PARTS];
            void joined(int parts) {
                even = true;
                float first = Float.NaN;
                for (int p = 0; p < parts; p++) { even &= evens[p]; if (firsts[p] != firsts[p]) continue; if (first != first) first = firsts[p]; else if (firsts[p] != first) even = false; }
            }
        }

        private final Face[] faces = {new Face(), new Face(), new Face(), new Face(), new Face(), new Face()};

        /** Parts a face is cut into for the threads, by its lines. */
        private static final int PARTS = 3;

        /** Whether nothing of this shell could break a pane any more, wherever it goes: then the front ends here. */
        private boolean faint(int m) {
            float most = 0;
            for (Face f : faces) if (f.there) for (int q = 0, e = f.nb * f.nc; q < e; q++) if (f.a[q] > 0) most = Math.max(most, Math.max(f.v[q], peakOnly ? 0 : f.w[q]));
            return m >= of.faint[(int) Math.min(64, Math.ceil(64 * Math.sqrt(most)))];
        }

        private void shell(int m, Out out, int [] core, boolean breaks) {
            boolean even = true;
            float first = Float.NaN;
            int there = 0;
            int[] list = new int[6];
            for (int k = 0; k < 6; k++) {
                // round the charge: +x, +z, -x, -z; then below and above
                Face f = faces[k];
                if (k < 4) {
                    int axis = k % 2 == 0 ? 0 : 2, sign = k < 2 ? 1 : -1;
                    f.there = sign * m >= low(axis) && sign * m <= high(axis);
                    if (f.there) lay(f, axis, sign, m, 1, y0, y1, m, 2 - axis, low(2 - axis), high(2 - axis), axis == 0 ? m : m - 1);
                } else {
                    int sign = k == 4 ? -1 : 1;
                    f.there = sign * m >= y0 && sign * m <= y1;
                    if (f.there) lay(f, 1, sign, m, 2, z0, z1, m - 1, 0, x0, x1, m - 1);
                }
                if (f.there) list[there++] = k;
            }
            if (there == 0) return;
            int parts = of.threads == null ? 1 : PARTS;
            all(there * parts, (w, k) -> { Face f = faces[list[k / parts]]; int p = k % parts; gather(w, f, m, p, f.nc * p / parts, f.nc * (p + 1) / parts); }, out);
            for (int k = 0; k < 6; k++) if (faces[k].there) faces[k].joined(parts);
            for (int k = 0; k < 4; k++) {
                Face f = faces[k];
                if (!f.there) continue;
                even &= f.even;
                for (int q = 0; q < f.nb * f.nc; q++) if (f.a[q] > 0) {
                    if (first != first) first = f.v[q];
                    even &= Math.abs(f.v[q] - first) <= 1e-4f;
                    break;
                }
            }
            double r = m * s, len = 2 * of.wave.impulse(r) / of.wave.peak(r) * Shock.SOUND;
            if (!even) {
                round(m, false, (float) (SPREAD_PEAK * len / s));
                if (!peakOnly) round(m, true, (float) (SPREAD_IMPULSE * len / s));
            }
            for (int k = 4; k < 6; k++) if (faces[k].there && !faces[k].even) {
                spread(faces[k], faces[k].v, (float) (SPREAD_PEAK * len / s));
                if (!peakOnly) spread(faces[k], faces[k].w, (float) (SPREAD_IMPULSE * len / s));
            }
            // side after side: at its corners one looks at a cell of the next in this very shell, and whether that is worked yet is part of the answer. Below and above nobody looks at the other
            for (int k = 0; k < 5; k++) {
                Face f = faces[k], g = k == 4 ? faces[5] : f;
                if (!f.there && !g.there) continue;
                int many = f.there && g.there && f != g ? 2 * parts : parts;
                all(many, (w, q) -> { Face h = many > parts ? q < parts ? f : g : f.there ? f : g; int p = q % parts; finish(w, h, m, out, core, breaks, h.nc * p / parts, h.nc * (p + 1) / parts); }, out);
            }
        }

        // the ring of a shell, all round: which side and column each place is, how well it trades with the next
        private byte[] side = new byte[0];
        private int[] column = new int[0];
        private float[] trade = new float[0];

        /** Across the way: round the charge from side to side, then up and down. On the slant a step is a shorter way aside and the shell a longer way on. */
        private void round(int m, boolean impulse, float k) {
            int most = 8;
            boolean whole = true;
            for (int f = 0; f < 4; f++) {
                int lim = f % 2 == 0 ? m : m - 1;
                whole &= faces[f].there && faces[f].c0 == -lim && faces[f].c1 == lim;
                if (faces[f].there) most += faces[f].nc;
            }
            if (side.length < most) {
                side = new byte[most];
                column = new int[most];
                trade = new float[most];
            }
            int room = Math.max(most, y1 - y0 + 1);
            // the places there are, with one that is shut wherever the ring is broken
            int n = 0, from = 0;
            for (int f = 0; f < 4; f++) {
                if (!faces[f].there) continue;
                int lim = f % 2 == 0 ? m : m - 1;
                // +x runs up z, +z down x, -x down z, -z up x
                boolean rises = f == 0 || f == 3;
                if (!(rises ? faces[f].c0 == -lim : faces[f].c1 == lim) || !reaches(f + 3 & 3, m)) {
                    side[n++] = -1;
                    from = n;
                }
                for (int t = 0; t < faces[f].nc; t++, n++) {
                    int c = rises ? faces[f].c0 + t : faces[f].c1 - t;
                    double sec = Math.sqrt(1 + (double) c * c / ((double) m * m));
                    trade[n] = (float) (k * sec * sec * sec);
                    side[n] = (byte) f;
                    column[n] = (c - faces[f].c0) * faces[f].nb;
                }
            }
            if (from == n) from = 0;
            int rows = 0;
            for (int f = 0; f < 4; f++) if (faces[f].there) rows = faces[f].nb;
            int parts = of.threads == null ? 1 : 2 * PARTS, many = n, begin = from, high = rows;
            boolean closed = whole;
            all(parts, (w, p) -> { w.room(room); rings(w, m, impulse, many, begin, closed, high * p / parts, high * (p + 1) / parts); }, null);
            all(4 * parts, (w, q) -> {
                Face f = faces[q / parts];
                if (!f.there) return;
                w.room(room);
                int p = q % parts;
                for (int j = f.nc * p / parts; j < f.nc * (p + 1) / parts; j++) {
                    int c = f.c0 + j;
                    line(w, f.a, impulse ? f.w : f.v, j * f.nb, 1, f.nb, (float) (k * Math.sqrt(1 + (double) c * c / ((double) m * m))));
                }
            }, null);
        }

        private void rings(Work work, int m, boolean impulse, int n, int from, boolean whole, int row0, int row1) {
            float[] ringU = work.ringU, ringA = work.ringA;
            for (int y = row0; y < row1; y++) {
                int start = from;
                if (whole) {
                    // begin behind something shut, if there is anything on this ring
                    for (int j = 0; j < n; j++) if (faces[side[j]].a[column[j] + y] <= 0) {
                        start = (j + 1) % n;
                        break;
                    }
                }
                float lo = Float.MAX_VALUE, hi = -1;
                for (int j = 0, q = start; j < n; j++, q = q + 1 == n ? 0 : q + 1) {
                    if (side[q] < 0) {
                        ringA[j] = 0;
                        continue;
                    }
                    Face f = faces[side[q]];
                    ringA[j] = f.a[column[q] + y];
                    float x = ringU[j] = (impulse ? f.w : f.v)[column[q] + y];
                    if (ringA[j] > 0) {
                        lo = Math.min(lo, x);
                        hi = Math.max(hi, x);
                    }
                }
                if (hi - lo <= 1e-4f) continue;
                boolean shut = ringA[n - 1] <= 0 || side[start == 0 ? n - 1 : start - 1] < 0 || ringA[0] <= 0;
                if (shut) solve(work, n, start);
                else {
                    // an open ring: its ends trade too (Sherman and Morrison)
                    float ends = .5f * (trade[start == 0 ? n - 1 : start - 1] + trade[start]) * Math.min(ringA[0], ringA[n - 1]);
                    float[] u = Arrays.copyOf(ringU, n);
                    Arrays.fill(ringU, 0, n, 0);
                    // the unit pull between the ends; solve() multiplies by the open part
                    ringU[0] = 1 / ringA[0];
                    ringU[n - 1] = -1 / ringA[n - 1];
                    solve(work, n, start);
                    float[] g = Arrays.copyOf(ringU, n);
                    System.arraycopy(u, 0, ringU, 0, n);
                    solve(work, n, start);
                    float pull = ends * (ringU[0] - ringU[n - 1]) / (1 + ends * (g[0] - g[n - 1]));
                    for (int j = 0; j < n; j++) ringU[j] -= pull * g[j];
                }
                for (int j = 0, q = start; j < n; j++, q = q + 1 == n ? 0 : q + 1) if (side[q] >= 0 && ringA[j] > 0) {
                    Face f = faces[side[q]];
                    (impulse ? f.w : f.v)[column[q] + y] = Math.max(0, ringU[j]);
                }
            }
        }

        /** Whether a side is there to its last place, where the next one begins. */
        private boolean reaches(int f, int m) {
            int lim = f % 2 == 0 ? m : m - 1;
            return faces[f].there && (f == 0 || f == 3 ? faces[f].c1 == lim : faces[f].c0 == -lim);
        }

        /** One row of the ring, from {@code start} on. */
        private void solve(Work work, int n, int start) {
            float[] ringU = work.ringU, ringA = work.ringA, up = work.up, diag = work.diag;
            float before = 0;
            int q = start;
            for (int j = 0; j < n; j++, q = q + 1 == n ? 0 : q + 1) {
                float own = ringA[j];
                if (own <= 0) {
                    before = 0;
                    up[j] = 0;
                    diag[j] = 0;
                    continue;
                }
                // laws-one: by the mean of the two, or the wave would differ by which way round it is counted
                float on = j + 1 < n ? .5f * (trade[q] + trade[q + 1 == n ? 0 : q + 1]) * Math.min(own, ringA[j + 1]) : 0, e = own + before + on;
                if (before > 0) e -= before * up[j - 1];
                up[j] = on / e;
                float x = (own * ringU[j] + (before > 0 ? before * diag[j - 1] : 0)) / e;
                diag[j] = Math.abs(x) < 1e-12f ? 0 : x;
                before = on;
            }
            for (int j = n - 1; j >= 0; j--) if (ringA[j] > 0) ringU[j] = diag[j] = up[j] > 0 ? diag[j] + up[j] * diag[j + 1] : diag[j];
        }

        private int stride(int axis) {
            return axis == 0 ? sx : axis == 1 ? sy : sz;
        }

        private void lay(Face f, int axis, int sign, int m, int b, int b0, int b1, int bm, int c, int c0, int c1, int cm) {
            b0 = Math.max(b0, -bm);
            b1 = Math.min(b1, bm);
            c0 = Math.max(c0, -cm);
            c1 = Math.min(c1, cm);
            int nb = b1 - b0 + 1, nc = c1 - c0 + 1;
            if (nb <= 0 || nc <= 0) {
                f.there = false;
                return;
            }
            if (f.v.length < nb * nc) {
                f.v = new float[nb * nc];
                f.w = new float[nb * nc];
                f.a = new float[nb * nc];
                f.at = new int[nb * nc];
            }
            if (f.skyFrom.length < nc) { f.skyFrom = new int[nc]; f.skyTo = new int[nc]; }
            f.axis = axis;
            f.sign = sign;
            f.b = b;
            f.b0 = b0;
            f.b1 = b1;
            f.c = c;
            f.c0 = c0;
            f.c1 = c1;
            f.nb = nb;
            f.nc = nc;
        }

        private void gather(Work work, Face f, int m, int part, int from, int to) {
            int axis = f.axis, sign = f.sign, b = f.b, b0 = f.b0, b1 = f.b1, c = f.c, c0 = f.c0, nb = f.nb;
            float[] v = f.v, w = f.w, a = f.a;
            int[] at = f.at;
            int sa = stride(axis), sb = stride(b), sc = stride(c), base = (axis == 0 ? sign * m - x0 : axis == 1 ? sign * m - y0 : sign * m - z0) * sa - low(b) * sb - low(c) * sc;
            double t = (m - 1) / (double) m;
            boolean even = true;
            float first = Float.NaN;
            int known = 0;
            // upright lines lie in a row: where the line under it is the one before, all of it is summed at once
            int low = Math.max(b0 + 1, 1), n = b1 - low + 1;
            boolean rows = sb == 1 && n > 8;
            if (rows) {
                work.line(n);
                for (int i = low; i <= b1; i++) { double qb = i * t; int ib = (int) Math.floor(qb); rows &= ib == i - 1; work.more[i - low] = (float) (qb - ib); work.less[i - low] = 1 - work.more[i - low]; }
            }
            for (int j = c0 + from, q = from * nb; j < c0 + to; j++) {
                f.skyFrom[j - c0] = f.skyTo[j - c0] = Integer.MAX_VALUE;
                int fast = Integer.MAX_VALUE, end = b1;
                if (rows) {
                    int o = base + low * sb + j * sc;
                    if (done[o + n - 1] == 1) end--;
                    if (done[o] != 1 && done[o + n - 2] != 1) { fast = low; sums(work, o, n, sign * sa, sc, j * t, c, j); }
                }
                int x = axis == 0 ? sign * m : j, z = axis == 2 ? sign * m : j, sky = Integer.MAX_VALUE;
                if (fast != Integer.MAX_VALUE) {
                    sky = low;
                    while (sky <= end && !over(x, sky, z)) sky++;
                    if (sky > end) sky = Integer.MAX_VALUE;
                }
                for (int i = b0; i <= b1; i++, q++) {
                if (i == sky) {
                    int len = end - sky + 1, r = sky - low;
                    Arrays.fill(a, q, q + len, 1);
                    float[] p = work.sums[0], l = work.sums[1], face = work.sums[2];
                    for (int k = 0; k < len; k++) { float over = Math.max(1, face[r + k]); v[q + k] = p[r + k] / over; w[q + k] = l[r + k] / over; }
                    for (int k = 0; k < len && even; k++) { if (first != first) first = v[q + k]; else if (Math.abs(v[q + k] - first) > 1e-4f) even = false; }
                    if (what != null) Arrays.fill(what, base + sky + j * sc, base + sky + j * sc + len, Stuff.AIR);
                    f.skyFrom[j - c0] = sky;
                    f.skyTo[j - c0] = end;
                    i += len - 1;
                    q += len - 1;
                    continue;
                }
                int o = at[q] = base + i * sb + j * sc;
                if (done[o] == 1) {
                    a[q] = open[o];
                    v[q] = a[q] > 0 ? peak[o] / a[q] : 0;
                    w[q] = a[q] > 0 ? late[o] / a[q] : 0;
                    known++;
                } else {
                    double qb = i * t, qc = j * t;
                    int ib = (int) Math.floor(qb), ic = (int) Math.floor(qc);
                    float fb = (float) (qb - ib), fc = (float) (qc - ic), p = 0, l = 0, face = 0;
                    int u = o - sign * sa + (ib - i) * sb + (ic - j) * sc;
                    for (int k = 0; k < 4; k++) {
                        float g = ((k & 1) == 0 ? 1 - fb : fb) * ((k & 2) == 0 ? 1 - fc : fc);
                        if (g <= 0) continue;
                        int jb = ib + (k & 1), jc = ic + (k >> 1);
                        if (jb < low(b) || jb > high(b) || jc < low(c) || jc > high(c)) continue;
                        int e = u + (k & 1) * sb + (k >> 1) * sc;
                        p += g * peak[e];
                        l += g * late[e];
                        face += g * open[e];
                    }
                    if (axis == 1) { x = j; z = i; }
                    solid(work, x, axis == 1 ? sign * m : i, z, axis);
                    a[q] = (float) (1 - work.fill);
                    // what was open and is so still is lit as before; what opens behind something is lit by what came past it
                    float over = Math.max(Math.max(a[q], face), 1e-6f);
                    v[q] = p / over;
                    w[q] = l / over;
                    // a solid cell keeps in v what came to it straight
                }
                if (a[q] > 0) {
                    if (first != first) first = v[q];
                    else if (Math.abs(v[q] - first) > 1e-4f) even = false;
                }
                }
            }
            work.worked += nb * (to - from) - known;
            f.evens[part] = even;
            f.firsts[part] = first;
        }

        /** What comes to an upright line from the two lines before it, each block from the block under it and the one beside: the same sums as one by one. */
        private void sums(Work work, int o, int n, int back, int sc, double qc, int c, int j) {
            int ic = (int) Math.floor(qc);
            float fc = (float) (qc - ic), lo = 1 - fc;
            int u = o - back - 1 + (ic - j) * sc;
            boolean here = ic >= low(c) && ic <= high(c) && lo > 0, next = ic + 1 >= low(c) && ic + 1 <= high(c) && fc > 0;
            float[] less = work.less, more = work.more;
            for (int k = 0; k < 3; k++) {
                float[] of = k == 0 ? peak : k == 1 ? late : open, a = work.taps[4 * k], b = work.taps[4 * k + 1], d = work.taps[4 * k + 2], e = work.taps[4 * k + 3];
                if (here) { System.arraycopy(of, u, a, 0, n); System.arraycopy(of, u + 1, b, 0, n); } else { Arrays.fill(a, 0, n, 0); Arrays.fill(b, 0, n, 0); }
                if (next) { System.arraycopy(of, u + sc, d, 0, n); System.arraycopy(of, u + sc + 1, e, 0, n); } else { Arrays.fill(d, 0, n, 0); Arrays.fill(e, 0, n, 0); }
                weigh(n, lo, fc, less, more, a, b, d, e, work.sums[k]);
            }
        }

        private static void weigh(int n, float lo, float fc, float[] less, float[] more, float[] a, float[] b, float[] d, float[] e, float[] to) {
            for (int i = 0; i < n; i++) to[i] = less[i] * lo * a[i] + more[i] * lo * b[i] + less[i] * fc * d[i] + more[i] * fc * e[i];
        }

        private void finish(Work work, Face f, int m, Out out, int [] core, boolean breaks, int from, int to) {
            int axis = f.axis, sign = f.sign, b = f.b, b0 = f.b0, b1 = f.b1, c = f.c, c0 = f.c0, c1 = f.c1, nb = f.nb, sa = stride(axis);
            float[] v = f.v, w = f.w, a = f.a;
            int[] at = f.at;
            int base = (axis == 0 ? sign * m - x0 : axis == 1 ? sign * m - y0 : sign * m - z0) * sa - low(b) * stride(b) - low(c) * stride(c);
            for (int j = c0 + from, q = from * nb; j < c0 + to; j++) for (int i = b0; i <= b1; i++, q++) {
                if (i == f.skyFrom[j - c0]) {
                    int len = f.skyTo[j - c0] - i + 1, o = base + i + j * stride(c);
                    Arrays.fill(done, o, o + len, (byte) 2);
                    System.arraycopy(a, q, open, o, len);
                    System.arraycopy(v, q, peak, o, len);
                    System.arraycopy(w, q, late, o, len);
                    i += len - 1;
                    q += len - 1;
                    continue;
                }
                int o = at[q];
                if (done[o] == 1) continue;
                done[o] = 2;
                open[o] = a[q];
                float p = v[q], l = w[q];
                if (a[q] >= 1) {
                    if (what != null && what[o] != Stuff.AIR) {
                        // grass, fences, leaves: they let part of it by and may be torn off
                        int x = axis == 0 ? sign * m : c == 0 ? j : i, y = axis == 1 ? sign * m : i, z = axis == 2 ? sign * m : axis == 0 ? j : i;
                        double cover = what[o].cover();
                        if (breaks && p > DARK) {
                            long ans = strike(work, o, x, y, z, root(p, false), root(l, true), 0, out, core);
                            peak[o] = p * raise(Break.peakShare(ans), false);
                            late[o] = l * raise(Break.impulseShare(ans), true);
                        } else {
                            peak[o] = p * raise(1 - cover, false);
                            late[o] = l * raise(1 - cover, true);
                        }
                    } else {
                        peak[o] = p;
                        late[o] = l;
                    }
                    continue;
                }
                peak[o] = p * a[q];
                late[o] = l * a[q];
                if (!breaks) continue;
                int x = axis == 0 ? sign * m : c == 0 ? j : i, y = axis == 1 ? sign * m : i, z = axis == 2 ? sign * m : axis == 0 ? j : i;
                if (what != null) {
                    // a face is met by the whole wave in front of it, whatever shades the block's neighbours in the wall
                    int before = o - sign * sa;
                    int bestSide = axis * 2 + (sign > 0 ? 1 : 0);
                    if (open[before] <= 0) p = l = 0;
                    else {
                        p = peak[before];
                        l = late[before];
                    }
                    if (i > b0 && a[q - 1] >= 1 && v[q - 1] > p) {
                        p = v[q - 1];
                        l = w[q - 1];
                        bestSide = b * 2 + 1;
                    }
                    if (i < b1 && a[q + 1] >= 1 && v[q + 1] > p) {
                        p = v[q + 1];
                        l = w[q + 1];
                        bestSide = b * 2;
                    }
                    if (j > c0 && a[q - nb] >= 1 && v[q - nb] > p) {
                        p = v[q - nb];
                        l = w[q - nb];
                        bestSide = c * 2 + 1;
                    }
                    if (j < c1 && a[q + nb] >= 1 && v[q + nb] > p) {
                        p = v[q + nb];
                        l = w[q + nb];
                        bestSide = c * 2;
                    }
                    if (p <= DARK) continue;
                    long ans = strike(work, o, x, y, z, root(p, false), root(l, true), bestSide, out, core);
                    if (Break.breaks(ans)) {
                        open[o] = 1;
                        peak[o] = p * raise(Break.peakShare(ans), false);
                        late[o] = l * raise(Break.impulseShare(ans), true);
                    }
                } else if (p > DARK && solid(work, x, y, z, axis)) {
                    // what blocks a large cell gives way or not as one block of it does
                    double d = Math.sqrt((double) x * x + (double) y * y + (double) z * z) * s;
                    work.asked++;
                    long ans = Break.ask(of.land, work.sx, work.sy, work.sz, of.wave.peak(d) * root(p, false), of.wave.impulse(d) * root(l, true), x * s / d, y * s / d, z * s / d);
                    if (Break.breaks(ans)) {
                        peak[o] += p * (1 - a[q]) * raise(Break.peakShare(ans), false);
                        late[o] += l * (1 - a[q]) * raise(Break.impulseShare(ans), true);
                        open[o] = 1;
                    }
                }
            }
        }

        private int low(int axis) {
            return axis == 0 ? x0 : axis == 1 ? y0 : z0;
        }

        private int high(int axis) {
            return axis == 0 ? x1 : axis == 1 ? y1 : z1;
        }

        /** Across the way, along both sides of the plane: an implicit step, so a long wave may heal a shade at once; walls let nothing by. */
        private void spread(Face f, float[] u, float k) {
            int nb = f.nb, nc = f.nc, parts = of.threads == null ? 1 : 2 * PARTS;
            float[] a = f.a;
            all(parts, (w, p) -> { w.room(Math.max(nb, nc)); for (int j = nc * p / parts; j < nc * (p + 1) / parts; j++) line(w, a, u, j * nb, 1, nb, k); }, null);
            all(parts, (w, p) -> { w.room(Math.max(nb, nc)); for (int i = nb * p / parts; i < nb * (p + 1) / parts; i++) line(w, a, u, i, nb, nc, k); }, null);
        }

        /** Thomas' way through one line. */
        private void line(Work work, float[] a, float[] u, int from, int step, int n, float k) {
            float[] up = work.up, diag = work.diag;
            int start = 0;
            while (start < n) {
                while (start < n && a[from + start * step] <= 0) start++;
                int end = start;
                float lo = Float.MAX_VALUE, hi = -1;
                while (end < n && a[from + end * step] > 0) {
                    float x = u[from + end * step];
                    lo = Math.min(lo, x);
                    hi = Math.max(hi, x);
                    end++;
                }
                if (end - start > 1 && hi - lo > 1e-4f) {
                    float before = 0;
                    for (int i = start; i < end; i++) {
                        int q = from + i * step;
                        float own = a[q], on = i + 1 < end ? k * Math.min(own, a[q + step]) : 0, e = own + before + on;
                        if (i > start) e -= before * up[i - 1];
                        up[i] = on / e;
                        float x = (own * u[q] + (i > start ? before * diag[i - 1] : 0)) / e;
                        // a processor is a hundred times slower with numbers next to nothing
                        diag[i] = x < 1e-12f ? 0 : x;
                        before = on;
                    }
                    for (int i = end - 1; i >= start; i--) u[from + i * step] = diag[i] = i + 1 < end ? diag[i] + up[i] * diag[i + 1] : diag[i];
                }
                start = end;
            }
        }

        /** What the wave does to one block: the blow until it clears, then the push of what is before it less what is behind. */
        private long strike(Work work, int o, int x, int y, int z, float p, float l, int side, Out out, int [] core) {
            double d = Math.max(.5, Math.sqrt((double) x * x + (double) y * y + (double) z * z)), near = Math.max(.5, d - .5);
            double pa = of.wave.peak(near) * p, im = of.wave.impulse(near) * l, wx = x / d, wy = y / d, wz = z / d, phase = 2 * im / pa;
            Cells cells = of.land;
            int bx = of.ox + x, by = of.oy + y, bz = of.oz + z;
            long ans;
            double size = 1;
            work.worked++;
            if (behind == null) ans = Break.ask(cells, bx, by, bz, pa, im, wx, wy, wz);
            else {
                size = rise(bx, by, bz);
                double q = Shock.dynamic(pa), turned = Math.max(0, side < 2 ? (side == 0 ? -wx : wx) : side < 4 ? (side == 2 ? -wy : wy) : side == 4 ? -wz : wz);
                double back = Math.min(1, back(x, y, z, side) / Math.max(1e-3, p)), hold = pa * (1 - back) + q * (back * DRAG + (1 - back) * turned);
                double face = Shock.reflected(pa), clears = 3 * size / Shock.front(pa);
                double blow = (Math.max(0, face - hold) * Math.min(phase, clears) / 2 + Math.min(face, hold) * Math.min(phase / 2, Math.max(phase < clears ? phase / 2 : 0, GIVES))) * pa / face;
                ans = Break.ask(cells, bx, by, bz, pa, Math.min(im, blow), wx, wy, wz);
                // the push that stays when the blow is over
                if (!Break.breaks(ans) && phase > clears) {
                    long held = Break.ask(cells, bx, by, bz, hold, hold * phase / 2, 0, 0, 0);
                    if (Break.breaks(held)) ans = held;
                }
            }
            if (Break.breaks(ans) && out != null && mine(x, y, z, core)) {
                if (work.many == work.far.length) { work.far = Arrays.copyOf(work.far, 2 * work.many + 16); work.gone = Arrays.copyOf(work.gone, 3 * work.far.length); }
                work.gone[3 * work.many] = bx; work.gone[3 * work.many + 1] = by; work.gone[3 * work.many + 2] = bz;
                work.far[work.many++] = (float) d;
            }
            return ans;
        }

        private boolean mine(int x, int y, int z, int [] core) {
            if (core == null) return (double) x * x + y * y + z * z <= (double) of.reach * of.reach;
            return x >= core[0] && x <= core[2] && z >= core[1] && z <= core[3] && (of.again || Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) > N) && (double) x * x + (double) z * z <= (double) of.reach * of.reach;
        }

        /** Of the wave, what stands behind the plate the block is in, on the side away from {@code side}. */
        private float back(int x, int y, int z, int side) {
            int dx = side == 0 ? -1 : side == 1 ? 1 : 0, dy = side == 2 ? -1 : side == 3 ? 1 : 0, dz = side == 4 ? -1 : side == 5 ? 1 : 0;
            for (int k = 1; k <= Break.DEEP; k++) {
                int px = x + dx * k, py = y + dy * k, pz = z + dz * k;
                if (!in(px, py, pz)) return 0;
                int i = index(px, py, pz);
                if (!stuff(i, px, py, pz).solid()) return shown[i] > 0 ? root(behind[i] / shown[i], false) : 0;
            }
            return 0;
        }

        /** Height of what stands there over the land round it, m: how soon the blow clears. */
        private double rise(int x, int y, int z) {
            int t = of.land.top(x, z), low = y;
            for (int k = 0; k < 4; k++) {
                int g = of.land.top(x + (k == 0 ? 6 : k == 1 ? -6 : 0), z + (k == 2 ? 6 : k == 3 ? -6 : 0));
                if (g >= of.land.low()) low = Math.min(low, g);
            }
            return Math.min(FRONT, Math.max(1, t - low));
        }
    }
}
