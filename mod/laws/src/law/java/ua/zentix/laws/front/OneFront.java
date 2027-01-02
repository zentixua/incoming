package ua.zentix.laws.front;

// from #1668, one line changed (laws-one) and the outer names

import java.util.Arrays;

import ua.zentix.base.api.Shock;
import ua.zentix.destruction.law.Bends;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/**
 * A trial, not the mod's code (docs/design/laws/trial-blast.md): one front for a charge of any size. It is worked shell by shell from the
 * charge outwards; a cell takes from the shell before it along the ray (short characteristics, Kunasz and Auer 1988) and trades with its
 * neighbours across the way (the paraxial form of diffraction: a shade's edge spreads as the root of wave length times way). Cells grow
 * with the way, {@code size = max(1, way / }{@link #N}{@code )} rounded to a power of two; where they are larger than a block, a chunk is
 * looked at again in blocks, with what the large cells say at its rim. No size of charge is asked about anywhere.
 */
public final class OneFront {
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

        /** The same land for who looks farther than it was made for. */
        default Land wider(int reach) { return this; }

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

    public interface Out extends Ways.Gone {}

    final Land land;
    final int ox, oy, oz;
    final Wave wave;
    /** Metres to which the weakest thing there gives way. */
    public final int reach;
    private final Field[] levels;
    /** Whether walls keep the front together ({@link Ways}); -Dways=true. Off until it is cheaper: a village of a hundred charges is twice as late by it. */
    static final boolean WALLS = Boolean.getBoolean("ways");
    private Ways ways;
    /** Cells worked, blocks the strength law was asked about. */
    public long cells, asked;

    /** @param kg working in free air: the charge with what the ground gives back */
    public OneFront(Land land, int x, int y, int z, double kg, int reach) {
        this(land, x, y, z, Wave.tnt(kg), reach);
    }

    public OneFront(Land land, int x, int y, int z, Wave wave, int reach) {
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

    /** Whether the weakest pane breaks when the wave meets it straight, by {@link Bends} itself. */
    private static boolean pane(double p, double i) {
        for (int k = 0; k < 40; k++) if (Bends.breaks(Bends.ask(PANE, k, 0, 0, p, i, 1, 0, 0))) return true;
        return false;
    }

    private static final Stuff GLASS = Stuff.of(ua.zentix.base.api.Material.GLASS, 1).even();
    private static final Cells PANE = (x, y, z) -> y == 0 && z == 0 ? x % 2 == 0 || x == 39 ? GLASS : Stuff.AIR : Stuff.AIR;

    /** The large cells to the rim, on the caller's thread; the smallest are blocks and give theirs out at once. */
    public void field(Out out) {
        for (int k = 0; k < levels.length; k++) {
            int s = 1 << k, m = Math.min(N, (reach + s - 1) / s);
            int y0 = Math.max(land.low() - 1, k == 0 ? oy - m : Integer.MIN_VALUE), y1 = land.high() + 1;
            int low = Math.max(-m, Math.floorDiv(y0 - oy, s)), top = Math.min(m, Math.ceilDiv(y1 - oy, s));
            // the charge is so high that no land is in this box: all of it is open
            if (top < low) continue;
            Field f = new Field(this, s, -m, low, -m, m, top, m);
            f.sky = f.y1 < m;
            if (k > 0) f.inherit(levels[k - 1], N / 2);
            f.run(k == 0 ? 1 : N / 2 + 1, m, k == 0 ? out : null, null);
            levels[k] = f;
            if (k == 0 && WALLS) { Field[] last = {f}; ways = Ways.of(box(f, land), m, N, q -> larger(last, q), out); }
            if (k > 0 && levels[k - 1] != null) levels[k - 1].pack();
        }
        if (levels[levels.length - 1] != null) levels[levels.length - 1].pack();
    }

    private Ways.Box box(Field f, Land l) { return new Ways.Box(l, wave, ox, oy, oz, f.x0, f.y0, f.z0, f.x1, f.y1, f.z1, f.tops, f.peak, f.late, f.open, Math.min(N, reach)); }

    /** The same front through the blocks to so many of them from the charge, going on from where it stopped; null: no land is in that box. */
    private Ways.Box larger(Field[] last, int m) {
        OneFront more = new OneFront(land.wider(m), ox, oy, oz, wave, m);
        Field f = more.ground(m), g = f == null ? null : last[0].on(f, last[0].x1 + 1, m);
        if (f == null) return null;
        if (g == null) f.run(1, m, (x, y, z, r) -> {}, null);
        last[0] = f;
        return box(f, more.land);
    }

    private Field ground(int m) {
        int low = Math.max(-m, land.low() - 1 - oy), top = Math.min(m, land.high() + 1 - oy);
        if (top < low) return null;
        Field f = new Field(this, 1, -m, low, -m, m, top, m);
        f.sky = f.y1 < m;
        return f;
    }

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
    public OneFront with(Land now) {
        OneFront f = new OneFront(now, ox, oy, oz, wave, reach);
        System.arraycopy(levels, 0, f.levels, 0, levels.length);
        f.ways = ways;
        return f;
    }

    /** For the trial's own check: a chunk within the smallest cells, looked at as one beyond them, from cells twice as large. */
    void chunkAgain(int cx, int cz, Out out) {
        OneFront f = with(land);
        Field two = new Field(f, 2, -N / 2, Math.floorDiv(land.low() - 1 - oy, 2), -N / 2, N / 2, Math.ceilDiv(land.high() + 1 - oy, 2), N / 2);
        two.sky = true;
        two.inherit(levels[0], 4);
        two.run(5, N / 2, null, null);
        two.pack();
        f.levels[0] = two;
        f.again = true;
        f.chunk(cx, cz, out);
    }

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

    /** Share of the open wave's peak (or impulse) at metres from the charge, by the cells of that range. */
    float at(int dx, int dy, int dz, boolean impulse) {
        int m = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))), k = 0;
        while (k < levels.length - 1 && m > N << k && !again) k++;
        return levels[k] == null ? 1 : levels[k].mean(dx, dy, dz, impulse);
    }

    /** The share at a place of the world, for tests and bodies: the cells' own, in large cells their mean. */
    public float share(int x, int y, int z, boolean impulse) {
        float open = at(x - ox, y - oy, z - oz, impulse);
        // the greater of the two fronts, peak and impulse of the same one
        if (ways == null || ways.share(x - ox, y - oy, z - oz, false) <= (impulse ? at(x - ox, y - oy, z - oz, false) : open)) return open;
        return impulse ? Math.max(open, ways.share(x - ox, y - oy, z - oz, true)) : ways.share(x - ox, y - oy, z - oz, false);
    }

    /** When the front comes to a place of the world by a way between walls, s; less than nothing where the open front is the stronger: that comes straight. */
    public double seconds(int x, int y, int z) {
        return ways == null || ways.share(x - ox, y - oy, z - oz, false) <= open(x, y, z, false) ? -1 : ways.seconds(x - ox, y - oy, z - oz);
    }

    /** How squarely the front meets what stands beside a place on that side, as a cosine: along its way where it came by one, else straight from the charge. */
    public double onto(int x, int y, int z, int ax, int ay, int az) {
        if (seconds(x, y, z) >= 0) return Math.max(0, ways.onto(x - ox, y - oy, z - oz, ax, ay, az));
        double dx = x - ox, dy = y - oy, dz = z - oz;
        return Math.max(0, (dx * ax + dy * ay + dz * az) / Math.max(.5, Math.sqrt(dx * dx + dy * dy + dz * dz)));
    }

    /** The share of what came straight or round an edge, as in the open: with it came the open's gas. */
    public float open(int x, int y, int z, boolean impulse) {
        return at(x - ox, y - oy, z - oz, impulse);
    }

    /** A box of cells of one size and the wave in it. Cells are counted from the charge, which is in the middle of one. */
    static final class Field {
        final OneFront of;
        final int s, x0, y0, z0, x1, y1, z1, sx, sy, sz;
        /** What a cell sends on, share of the open wave times the part of its face it goes through, and that part. */
        float[] peak, late, open;
        /** 0: not looked at, 1: given from outside, 2: worked. */
        byte[] done;
        /** In a box of blocks: what stands there. */
        Stuff[] what;
        /** What the standing blocks let round them, of the peak: is there a wave behind a wall? */
        private float [] behind, shown;
        int[] tops;
        private boolean peakOnly;
        boolean sky;
        long worked;

        /** Below this a cell is dark. */
        private static final float DARK = 4e-6f;

        // one plane at work
        private float[] up = new float[0], diag = new float[0];
        private final double[] fill = new double[3];

        Field(OneFront of, int s, int x0, int y0, int z0, int x1, int y1, int z1) {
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

        /** To the nearest; what lies halfway but for the last digits of a sum goes the same way in whatever order it was summed, so for a house turned as well. */
        private static long near(double v) { return Math.round(Math.rint(v * 1e3) / 1e3); }

        /** What is asked of it from now on, in six bytes a cell: shares and the open part, in 65535ths (in 255ths a house turned got other numbers in some cells). */
        private short[] kept, keptLate, keptOpen;

        void pack() {
            int n = peak.length;
            kept = new short[n];
            keptLate = new short[n];
            keptOpen = new short[n];
            for (int i = 0; i < n; i++) if (done[i] != 0 && open[i] > 0) {
                kept[i] = (short) near(65535 * Math.min(1, root(peak[i] / open[i], false)));
                keptLate[i] = (short) near(65535 * Math.min(1, root(late[i] / open[i], true)));
                keptOpen[i] = (short) Math.max(1, near(65535 * open[i]));
            }
            peak = late = open = null;
            Arrays.fill(faces, null);
            side = null;
            column = null;
            trade = ringU = ringA = up = diag = part = null;
            from = second = null;
            behind = shown = null;
            done = null;
            what = null;
            tops = null;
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
                    double part = (keptOpen[i] & 65535) / 65535.0;
                    sum += g * part * raise(((impulse ? keptLate[i] : kept[i]) & 65535) / 65535.0, impulse);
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
                    solid(x, y, z, Math.abs(x) == shell ? 0 : Math.abs(z) == shell ? 2 : 1);
                    open[i] = (float) (1 - fill[0]);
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

        /** Into {@link #fill}: share of a large cell's face that is blocked along an axis, by at most four looks a side; and a block of what blocks it that could break. */
        private boolean solid(int x, int y, int z, int axis) {
            fill[0] = 0;
            if (what != null) {
                Stuff c = stuff(index(x, y, z), x, y, z);
                fill[0] = c.solid() ? 1 : 0;
                return false;
            }
            // four lines a side, each looked along block by block from the charge outwards: a wall one block thick is not missed. Level ways evenly about the cell's middle, its outermost lines shared with the next cell, or a house mirrored would lie a block
            // otherwise on the grid
            int n = Math.min(4, s), step = s / n, half = step / 2, more = half == 0 ? 1 : 0, cx = of.ox + x * s, y0 = of.oy + y * s - s / 2, cz = of.oz + z * s;
            double shut = 0;
            long best = Long.MAX_VALUE;
            boolean soft = false;
            for (int i = 0; i < n + (axis == 1 ? more : 0); i++) for (int k = 0; k < n + more; k++) {
                // along x: height, z; along z: height, x; upright: x, z
                int a = i * step + half, b = k * step + half;
                double part = (axis == 1 && (i == 0 || i == n) ? 1 - .5 * more : 1) * (k == 0 || k == n ? 1 - .5 * more : 1);
                for (int j = 0; j < s; j++) {
                    int on = (axis == 0 ? x : z) < 0 ? s / 2 - j : j - s / 2;
                    int px = axis == 0 ? cx + on : axis == 1 ? cx + a - s / 2 : cx + b - s / 2, py = axis == 1 ? y0 + j : y0 + a, pz = axis == 2 ? cz + on : cz + b - s / 2;
                    if (axis == 1 && j == 0) {
                        int t = of.land.top(px, pz);
                        if (t < y0) break;
                    } else if (axis != 1 && of.land.top(px, pz) < py) continue;
                    Stuff c = of.land.at(px, py, pz);
                    if (!c.solid() || c == Stuff.UNKNOWN && py >= of.land.low()) continue;
                    shut += part;
                    if (!c.natural()) {
                        // the one nearest to the charge speaks for the cell, whichever way the house is turned
                        long dx = px - of.ox, dy = py - of.oy, dz = pz - of.oz, far = (dx * dx + dy * dy + dz * dz << 12) + dy + 2048;
                        if (far < best) { best = far; soft = true; sx_ = px; sy_ = py; sz_ = pz; }
                    }
                    break;
                }
            }
            fill[0] = shut / (n * n);
            return soft;
        }

        private int sx_, sy_, sz_;

        /** @param core blocks beyond the fields are given out only in these columns; null: all */
        void run(int from, int to, Out out, int [] core) {
            if (from == 1 && s == 1 && in(0, 0, 0)) {
                int i = index(0, 0, 0);
                peak[i] = late[i] = open[i] = 1;
                done[i] = 1;
            }
            if (sky) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
                int i = index(x, y1, z);
                if (done[i] != 0 || !clear(x, y1, z)) continue;
                peak[i] = late[i] = open[i] = 1;
                done[i] = 1;
            }
            // a wave still there when the reflected blow has cleared asks what is behind a wall: once more over the standing blocks, first
            if (out != null && lasts(to)) {
                float[] p = peak, o = open;
                if (behind == null) { behind = p.clone(); shown = o.clone(); } else for (int i = 0; i < done.length; i++) if (done[i] == 1) { behind[i] = p[i]; shown[i] = o[i]; }
                peak = behind;
                open = shown;
                peakOnly = true;
                for (int m = from; m <= to; m++) shell(m, null, null, false);
                peakOnly = false;
                // that answer stays as it is beside the second
                peak = p;
                open = o;
                for (int i = 0; i < done.length; i++) if (done[i] == 2 && apart(i) >= from) done[i] = 0;
            }
            for (int m = from; m <= to; m++) shell(m, out, core, true);
        }

        /** Whether the line from the charge to that cell goes over all that stands: then the open wave is there. What lies under a roof is no such place, and is worked as any other. */
        private boolean clear(int x, int y, int z) {
            int n = Math.max(Math.abs(y), Math.max(Math.abs(x), Math.abs(z)));
            for (int k = 0; k < n; k++) {
                double f = (double) k * s / n;
                if (of.land.top(of.ox + (int) Math.rint(x * f), of.oz + (int) Math.rint(z * f)) >= of.oy + Math.rint(y * f)) return false;
            }
            return true;
        }

        /** The shell a place lies in. */
        private int apart(int i) { int x = i / sx, rest = i - x * sx, z = rest / sz; return Math.max(Math.abs(x + x0), Math.max(Math.abs(z + z0), Math.abs(rest - z * sz + y0))); }

        /** The same front going on in a larger box from the rim of this one; null: what this one has will not do for it. */
        Field on(Field g, int from, int to) {
            if (g.y0 != y0 || g.y1 != y1 || behind == null && g.lasts(to)) return null;
            if (behind != null) { g.behind = new float[g.peak.length]; g.shown = new float[g.peak.length]; }
            for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
                int i = index(x, y0, z), o = g.index(x, y0, z);
                System.arraycopy(peak, i, g.peak, o, sz);
                System.arraycopy(late, i, g.late, o, sz);
                System.arraycopy(open, i, g.open, o, sz);
                System.arraycopy(done, i, g.done, o, sz);
                System.arraycopy(what, i, g.what, o, sz);
                if (behind != null) { System.arraycopy(behind, i, g.behind, o, sz); System.arraycopy(shown, i, g.shown, o, sz); }
            }
            g.run(from, to, (x, y, z, r) -> {}, null);
            return g;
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
            boolean even, there;
        }

        private final Face[] faces = {new Face(), new Face(), new Face(), new Face(), new Face()};

        private void shell(int m, Out out, int [] core, boolean breaks) {
            boolean even = true;
            float first = Float.NaN;
            for (int k = 0; k < 4; k++) {
                // round the charge: +x, +z, -x, -z
                int axis = k % 2 == 0 ? 0 : 2, sign = k < 2 ? 1 : -1;
                Face f = faces[k];
                f.there = sign * m >= low(axis) && sign * m <= high(axis);
                if (!f.there) continue;
                gather(f, axis, sign, m, 1, y0, y1, m, 2 - axis, low(2 - axis), high(2 - axis), axis == 0 ? m : m - 1);
                if (!f.there) continue;
                even &= f.even;
                for (int q = 0; q < f.nb * f.nc; q++) if (f.a[q] > 0) {
                    if (first != first) first = f.v[q];
                    even &= Math.abs(f.v[q] - first) <= 1e-4f;
                    break;
                }
            }
            if (!even) {
                double r = m * s, len = 2 * of.wave.impulse(r) / of.wave.peak(r) * Shock.SOUND;
                round(m, false, (float) (SPREAD_PEAK * len / s));
                if (!peakOnly) round(m, true, (float) (SPREAD_IMPULSE * len / s));
            }
            // all four sides as the wave came to them, then what of them breaks, then that it is gone: a corner lies before the next side's first block, and which side is called first must not show
            for (int k = 0; k < 4; k++) if (faces[k].there) lay(faces[k]);
            for (int k = 0; k < 4; k++) if (faces[k].there) finish(faces[k], m, out, core, breaks);
            settle();
            for (int sign = -1; sign <= 1; sign += 2) {
                if (sign * m < y0 || sign * m > y1) continue;
                Face f = faces[4];
                f.there = true;
                gather(f, 1, sign, m, 2, z0, z1, m - 1, 0, x0, x1, m - 1);
                if (!f.there) continue;
                if (!f.even) {
                    double r = m * s, len = 2 * of.wave.impulse(r) / of.wave.peak(r) * Shock.SOUND;
                    spread(f, f.v, (float) (SPREAD_PEAK * len / s), m);
                    if (!peakOnly) spread(f, f.w, (float) (SPREAD_IMPULSE * len / s), m);
                }
                lay(f);
                finish(f, m, out, core, breaks);
                settle();
            }
        }

        // the ring of a shell, all round: which side and column each place is, how well it trades with the next
        private byte[] side = new byte[0];
        private int[] column = new int[0];
        private float[] trade = new float[0], ringU = new float[0], ringA = new float[0];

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
                ringU = new float[most + 1];
                ringA = new float[most + 1];
            }
            if (up.length < Math.max(most, y1 - y0 + 1)) {
                up = new float[Math.max(most, y1 - y0 + 1)];
                diag = new float[up.length];
            }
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
            for (int y = 0; y < rows; y++) {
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
                if (shut) solve(n, start);
                else {
                    // an open ring: its ends trade too (Sherman and Morrison)
                    float ends = .5f * (trade[start == 0 ? n - 1 : start - 1] + trade[start]) * Math.min(ringA[0], ringA[n - 1]);
                    float[] u = Arrays.copyOf(ringU, n);
                    Arrays.fill(ringU, 0, n, 0);
                    // the unit pull between the ends; solve() multiplies by the open part
                    ringU[0] = 1 / ringA[0];
                    ringU[n - 1] = -1 / ringA[n - 1];
                    solve(n, start);
                    float[] g = Arrays.copyOf(ringU, n);
                    System.arraycopy(u, 0, ringU, 0, n);
                    solve(n, start);
                    float pull = ends * (ringU[0] - ringU[n - 1]) / (1 + ends * (g[0] - g[n - 1]));
                    for (int j = 0; j < n; j++) ringU[j] -= pull * g[j];
                }
                for (int j = 0, q = start; j < n; j++, q = q + 1 == n ? 0 : q + 1) if (side[q] >= 0 && ringA[j] > 0) {
                    Face f = faces[side[q]];
                    (impulse ? f.w : f.v)[column[q] + y] = Math.max(0, ringU[j]);
                }
            }
            for (int f = 0; f < 4; f++) if (faces[f].there) for (int j = 0; j < faces[f].nc; j++) {
                int c = faces[f].c0 + j;
                line(faces[f].a, impulse ? faces[f].w : faces[f].v, j * faces[f].nb, 1, faces[f].nb, k, faces[f].b0, c, m);
            }
        }

        /** Whether a side is there to its last place, where the next one begins. */
        private boolean reaches(int f, int m) {
            int lim = f % 2 == 0 ? m : m - 1;
            return faces[f].there && (f == 0 || f == 3 ? faces[f].c1 == lim : faces[f].c0 == -lim);
        }

        /** One row of the ring, from {@code start} on. */
        private void solve(int n, int start) {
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

        private int[] from = new int[0], second = from;
        private float[] part = new float[0];

        private void gather(Face f, int axis, int sign, int m, int b, int b0, int b1, int bm, int c, int c0, int c1, int cm) {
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
            float[] v = f.v, w = f.w, a = f.a;
            int[] at = f.at;
            if (up.length < Math.max(nb, nc)) {
                up = new float[Math.max(nb, nc)];
                diag = new float[Math.max(nb, nc)];
            }
            int sa = stride(axis), sb = stride(b), sc = stride(c), base = (axis == 0 ? sign * m - x0 : axis == 1 ? sign * m - y0 : sign * m - z0) * sa - low(b) * sb - low(c) * sc;
            double t = (m - 1) / (double) m;
            boolean even = true;
            float first = Float.NaN;
            int known = 0;
            // a ray comes from between two places nearer the middle: where along this side, and how far to the second. One that has no part in it is never looked at
            if (from.length < nb) { from = new int[nb]; second = new int[nb]; part = new float[nb]; }
            int lb = low(b), hb = high(b), lc = low(c), hc = high(c);
            for (int i = b0; i <= b1; i++) {
                double qb = i * t;
                int ib = (int) Math.floor(qb);
                from[i - b0] = ib - i;
                part[i - b0] = (float) (qb - ib);
                second[i - b0] = part[i - b0] > 0 ? sb : 0;
            }
            // in a box that holds the charge's own row every ray comes from inside it
            boolean inside = lb <= 0 && hb >= 0 && lc <= 0 && hc >= 0;
            float[] peak = this.peak, late = this.late, open = this.open;
            byte[] done = this.done;
            Stuff[] what = this.what;
            for (int j = c0, q = 0; j <= c1; j++) {
                double qc = j * t;
                int ic = (int) Math.floor(qc), row = base + j * sc, back = (ic - j) * sc - sign * sa;
                float fc = (float) (qc - ic), ec = 1 - fc;
                int nextc = fc > 0 ? sc : 0;
                for (int i = b0; i <= b1; i++, q++) {
                    int o = at[q] = row + i * sb;
                    if (done[o] == 1) {
                        a[q] = open[o];
                        v[q] = a[q] > 0 ? peak[o] / a[q] : 0;
                        w[q] = a[q] > 0 ? late[o] / a[q] : 0;
                        known++;
                    } else {
                        int x = axis == 0 ? sign * m : c == 0 ? j : i, y = axis == 1 ? sign * m : i, z = axis == 2 ? sign * m : axis == 0 ? j : i;
                        float part;
                        if (what != null) {
                            Stuff here = what[o];
                            if (here == null) here = stuff(o, x, y, z);
                            // what comes to a block that stands is read from before it
                            if (here != Stuff.AIR && here.solid()) { a[q] = v[q] = w[q] = 0; continue; }
                            part = 1;
                        } else {
                            solid(x, y, z, axis);
                            part = (float) (1 - fill[0]);
                        }
                        a[q] = part;
                        float fb = this.part[i - b0], eb = 1 - fb, p = 0, l = 0, face = 0;
                        int e = o + back + from[i - b0] * sb;
                        if (inside) {
                            int e1 = e + second[i - b0], e2 = e + nextc, e3 = e1 + nextc;
                            float g0 = eb * ec, g1 = fb * ec, g2 = eb * fc, g3 = fb * fc;
                            face = g0 * open[e] + g1 * open[e1] + g2 * open[e2] + g3 * open[e3];
                            p = g0 * peak[e] + g1 * peak[e1] + g2 * peak[e2] + g3 * peak[e3];
                            if (!peakOnly) l = g0 * late[e] + g1 * late[e1] + g2 * late[e2] + g3 * late[e3];
                        } else for (int k = 0; k < 4; k++) {
                            float g = ((k & 1) == 0 ? eb : fb) * ((k & 2) == 0 ? ec : fc);
                            if (g <= 0) continue;
                            int jb = i + from[i - b0] + (k & 1), jc = ic + (k >> 1);
                            if (jb < lb || jb > hb || jc < lc || jc > hc) continue;
                            int n = e + (k & 1) * sb + (k >> 1) * sc;
                            p += g * peak[n];
                            l += g * late[n];
                            face += g * open[n];
                        }
                        // what was open and is so still is lit as before; what opens behind something is lit by what came past it
                        float over = Math.max(Math.max(part, face), 1e-6f);
                        v[q] = p / over;
                        w[q] = l / over;
                    }
                    if (a[q] > 0) {
                        if (first != first) first = v[q];
                        else if (Math.abs(v[q] - first) > 1e-4f) even = false;
                    }
                }
            }
            worked += nb * nc - known;
            f.even = even;
        }

        private void lay(Face f) {
            for (int q = 0; q < f.nb * f.nc; q++) {
                int o = f.at[q];
                if (done[o] == 1) continue;
                done[o] = 2;
                open[o] = f.a[q];
                peak[o] = f.v[q] * f.a[q];
                late[o] = f.w[q] * f.a[q];
            }
        }

        private int[] which = new int[64];
        private float[] gets = new float[128];
        private int many;
        private void later(int o, float p, float l) {
            if (many == which.length) {
                which = Arrays.copyOf(which, 2 * many);
                gets = Arrays.copyOf(gets, 4 * many);
            }
            which[many] = o;
            gets[2 * many] = p;
            gets[2 * many++ + 1] = l;
        }
        private void settle() {
            for (int k = 0; k < many; k++) {
                open[which[k]] = 1;
                peak[which[k]] = gets[2 * k];
                late[which[k]] = gets[2 * k + 1];
            }
            many = 0;
        }

        private void finish(Face f, int m, Out out, int [] core, boolean breaks) {
            int axis = f.axis, sign = f.sign, b = f.b, b0 = f.b0, b1 = f.b1, c = f.c, c0 = f.c0, c1 = f.c1, nb = f.nb, sa = stride(axis);
            float[] v = f.v, w = f.w, a = f.a;
            int[] at = f.at;
            for (int j = c0, q = 0; j <= c1; j++) for (int i = b0; i <= b1; i++, q++) {
                int o = at[q];
                if (done[o] == 1) continue;
                float p = v[q], l = w[q];
                if (a[q] >= 1) {
                    if (what != null && what[o] != Stuff.AIR) {
                        // grass, fences, leaves: they let part of it by and may be torn off
                        int x = axis == 0 ? sign * m : c == 0 ? j : i, y = axis == 1 ? sign * m : i, z = axis == 2 ? sign * m : axis == 0 ? j : i;
                        double cover = what[o].cover();
                        if (breaks && p > DARK) {
                            long ans = strike(o, x, y, z, root(p, false), root(l, true), 0, out, core);
                            later(o, p * raise(Bends.peakShare(ans), false), l * raise(Bends.impulseShare(ans), true));
                        } else {
                            later(o, p * raise(1 - cover, false), l * raise(1 - cover, true));
                        }
                    }
                    continue;
                }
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
                    // the corners are laid with the sides along x; who stands beside one on the other sides is met from there as well, or a house turned would break otherwise
                    if (axis == 2) for (int e = -1; e <= 1; e += 2) {
                        if (j != e * (m - 1) || e * m < x0 || e * m > x1) continue;
                        int corner = o + e * sx;
                        if (open[corner] >= 1 && peak[corner] > p) {
                            p = peak[corner];
                            l = late[corner];
                            bestSide = e < 0 ? 1 : 0;
                        }
                    }
                    if (p <= DARK) continue;
                    long ans = strike(o, x, y, z, root(p, false), root(l, true), bestSide, out, core);
                    if (Bends.breaks(ans)) {
                        later(o, p * raise(Bends.peakShare(ans), false), l * raise(Bends.impulseShare(ans), true));
                    }
                } else if (p > DARK && solid(x, y, z, axis)) {
                    // what blocks a large cell gives way or not as one block of it does
                    double d = Math.sqrt((double) x * x + (double) y * y + (double) z * z) * s;
                    of.asked++;
                    long ans = Bends.ask(of.land, sx_, sy_, sz_, of.wave.peak(d) * root(p, false), of.wave.impulse(d) * root(l, true), x * s / d, y * s / d, z * s / d);
                    if (Bends.breaks(ans)) {
                        later(o, peak[o] + p * (1 - a[q]) * raise(Bends.peakShare(ans), false), late[o] + l * (1 - a[q]) * raise(Bends.impulseShare(ans), true));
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
        private void spread(Face f, float[] u, float k, int m) {
            int nb = f.nb, nc = f.nc;
            float[] a = f.a;
            // one way and then the other, and the other way about: the mean of both, or a house turned by a quarter is lit otherwise
            float[] w = Arrays.copyOf(u, nb * nc);
            for (int j = 0; j < nc; j++) line(a, u, j * nb, 1, nb, k, f.b0, f.c0 + j, m);
            for (int i = 0; i < nb; i++) line(a, u, i, nb, nc, k, f.c0, f.b0 + i, m);
            for (int i = 0; i < nb; i++) line(a, w, i, nb, nc, k, f.c0, f.b0 + i, m);
            for (int j = 0; j < nc; j++) line(a, w, j * nb, 1, nb, k, f.b0, f.c0 + j, m);
            for (int q = 0; q < nb * nc; q++) u[q] = .5f * (u[q] + w[q]);
        }

        /**
         * Thomas' way through one line of a side {@code m} off, from place {@code b0} on, {@code c} to the other side. On the slant places of a flat side lie closer together as the wave sees them, and its way from one side to the next is longer:
         * by (1 + b²) and by the root of 1 + b² + c², b and c over m.
         */
        private void line(float[] a, float[] u, int from, int step, int n, float k, int b0, int c, int m) {
            double mm = (double) m * m, cc = c * (double) c / mm;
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
                        float own = a[q], on = i + 1 < end ? slant(k, b0 + i + .5, cc, mm) * Math.min(own, a[q + step]) : 0, e = own + before + on;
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

        private static float slant(float k, double b, double cc, double mm) { double bb = b * b / mm; return (float) (k * (1 + bb) * Math.sqrt(1 + bb + cc)); }

        /** What the wave does to one block: the blow until it clears, then the push of what is before it less what is behind. */
        private long strike(int o, int x, int y, int z, float p, float l, int side, Out out, int [] core) {
            double d = Math.max(.5, Math.sqrt((double) x * x + (double) y * y + (double) z * z)), near = Math.max(.5, d - .5);
            double pa = of.wave.peak(near) * p, im = of.wave.impulse(near) * l, wx = x / d, wy = y / d, wz = z / d, phase = 2 * im / pa;
            Cells cells = of.land;
            int bx = of.ox + x, by = of.oy + y, bz = of.oz + z;
            long ans;
            double size = 1;
            worked++;
            if (behind == null) ans = Bends.ask(cells, bx, by, bz, pa, im, wx, wy, wz);
            else {
                size = rise(bx, by, bz);
                double q = Shock.dynamic(pa), turned = Math.max(0, side < 2 ? (side == 0 ? -wx : wx) : side < 4 ? (side == 2 ? -wy : wy) : side == 4 ? -wz : wz);
                double back = Math.min(1, back(x, y, z, side) / Math.max(1e-3, p)), hold = pa * (1 - back) + q * (back * DRAG + (1 - back) * turned);
                double face = Shock.reflected(pa), clears = 3 * size / Shock.front(pa);
                double blow = (Math.max(0, face - hold) * Math.min(phase, clears) / 2 + Math.min(face, hold) * Math.min(phase / 2, Math.max(phase < clears ? phase / 2 : 0, GIVES))) * pa / face;
                ans = Bends.ask(cells, bx, by, bz, pa, Math.min(im, blow), wx, wy, wz);
                // the push that stays when the blow is over
                if (!Bends.breaks(ans) && phase > clears) {
                    long held = Bends.ask(cells, bx, by, bz, hold, hold * phase / 2, 0, 0, 0);
                    if (Bends.breaks(held)) ans = held;
                }
            }
            if (Bends.breaks(ans) && out != null && mine(x, y, z, core)) out.gone(bx, by, bz, (float) d);
            return ans;
        }

        private boolean mine(int x, int y, int z, int [] core) {
            if (core == null) return (double) x * x + y * y + z * z <= (double) of.reach * of.reach;
            return x >= core[0] && x <= core[2] && z >= core[1] && z <= core[3] && (of.again || Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) > N) && (double) x * x + (double) z * z <= (double) of.reach * of.reach;
        }

        /** Of the wave, what stands behind the plate the block is in, on the side away from {@code side}. */
        private float back(int x, int y, int z, int side) {
            int dx = side == 0 ? -1 : side == 1 ? 1 : 0, dy = side == 2 ? -1 : side == 3 ? 1 : 0, dz = side == 4 ? -1 : side == 5 ? 1 : 0;
            for (int k = 1; k <= Bends.DEEP; k++) {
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
