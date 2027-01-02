package ua.zentix.laws.front;

import java.util.Arrays;

import ua.zentix.base.api.Shock;
import ua.zentix.destruction.law.Bends;
import ua.zentix.destruction.law.Cells;

/**
 * The front between walls. One rule: <b>a front weakens by the air it has swept for the strength it carries</b>, and is as strong as in the open at the
 * radius {@code R} of a ball of that much air. In the open that is the way itself. Where walls stop it from spreading the air it sweeps grows slower:
 * {@code R² dR = f ds}, where {@code f}, the width of its way, grows as {@code s²} with both sides free, as {@code s} with one (a street), not at all
 * with none (a tunnel). Nobody is asked what the place is: each block of air knows how far it is from wall to wall along the three axes.
 * <p>At a turn or a fork the strength is shared out among the ways that go on: aside goes what the pressure pushes, straight on what pressure and wind
 * push, {@code p : p + ρu²}; what has only one way takes it whole. A gap in the walls no wider than {@link #ALIKE} ways, a crossing, does not let the front go.
 * The push lasts as long as the way is, not as the ball that is as strong. Derivation, sources and what it was held against: docs/design/laws/front-between-walls.md.
 */
public final class Ways {
    /** A way is narrow once the front has gone so many of its widths: where a ball and the filled way hold as much air (in a tunnel 0.69, in a street 0.75). */
    private static final double FILLS = .7;
    /** A way is longer than so many of its widths, and wholly one from one more on; a shorter place is a room: the front is through before the walls have made it even, and its echoes are the gases' matter. */
    private static final double ROOM = 3;
    /** A way goes on as the same one while its section stays within so many times. */
    private static final double ALIKE = 2.5;
    /**
     * So much of the air it sweeps counts where both sides are shut: a flat front is stronger than a round one that has swept as much. Fitted to the Euler
     * equations (probe/laws-ways), not to what the rule is tried on.
     */
    static final double SHUT = Double.parseDouble(System.getProperty("shut", ".5"));
    /** Weaker than this nothing is asked of it, Pa. */
    private static final double FAINT = 500;
    private static final int FREE = 127;
    /** Walls farther from each other never shut a front within 64 blocks of its charge ({@link #FILLS}). */
    private static final int WIDE = 91;
    /** By a width: farther than this it is shut ({@link #FILLS}); what is free never is. */
    private static final double[] FILLED = new double[FREE + 1];
    static {
        for (int w = 0; w <= FREE; w++) FILLED[w] = w == 0 || w == FREE ? Double.POSITIVE_INFINITY : FILLS * w;
    }
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    /** The open wave by metres: overpressure, Pa, and push, Pa s. */
    public interface Open {
        double peak(double r);

        double impulse(double r);
    }

    /** Who is told of a block that breaks, and how far the front has come for it. */
    public interface Gone { void gone(int x, int y, int z, float way); }

    /** A box of blocks that a front has run through, whichever front it is. Places are counted from the charge, at {@code ox, oy, oz} of the land; along y they follow each other, then along z, then x. */
    public static final class Box {
        final Cells land;
        final Open wave;
        final int ox, oy, oz, x0, y0, z0, x1, y1, z1, sz, sx, asked;
        /** The highest block of each column; what goes on from a block, in the measure the front trades it in, and the part of it that is open. */
        final int[] tops;
        final float[] peak, late, open;
        // by the square of the way in blocks: the way, and the open wave there; the same few are asked for over and over
        private double[] aways, peaks, pushes, came;

        public Box(Cells land, Open wave, int ox, int oy, int oz, int x0, int y0, int z0, int x1, int y1, int z1, int[] tops, float[] peak, float[] late, float[] open, int asked) {
            this.land = land; this.wave = wave;
            this.ox = ox; this.oy = oy; this.oz = oz;
            this.x0 = x0; this.y0 = y0; this.z0 = z0; this.x1 = x1; this.y1 = y1; this.z1 = z1;
            sz = y1 - y0 + 1;
            sx = sz * (z1 - z0 + 1);
            this.asked = asked; this.tops = tops; this.peak = peak; this.late = late; this.open = open;
        }

        /** Blocks of air from a place outside on along an axis, as far as anybody asks; FREE: no wall is there. */
        int past(int x, int y, int z, int ax, int az) {
            for (int k = 0; k < WIDE; k++, x += ax, z += az) { var c = land.at(ox + x, oy + y, oz + z); if (c.solid() && c != ua.zentix.destruction.law.Stuff.UNKNOWN) return k; }
            return FREE;
        }

        int index(int x, int y, int z) { return (x - x0) * sx + (z - z0) * sz + y - y0; }

        boolean in(int x, int y, int z) { return x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1; }

        private void remember() {
            int n = Math.max(Math.max(x1, -x0), Math.max(Math.max(z1, -z0), Math.max(y1, -y0)));
            n = 3 * n * n + 1;
            aways = new double[n];
            for (int q = 0; q < n; q++) aways[q] = Math.sqrt(q);
            peaks = new double[n];
            pushes = new double[n];
        }

        double away(int q) { return aways[q]; }

        double peakAt(int q) { return peaks[q] != 0 ? peaks[q] : (peaks[q] = wave.peak(Math.max(.5, aways[q]))); }

        double pushAt(int q) { return pushes[q] != 0 ? pushes[q] : (pushes[q] = wave.impulse(Math.max(.5, aways[q]))); }

        /** When the open wave has come so many metres, s. */
        double arrives(double r) {
            if (came == null) {
                // to the box's far corner, and no way begins beyond
                double[] c = new double[(int) (10 * Math.sqrt(aways.length)) + 20];
                for (int k = 1; k < c.length; k++) c[k] = c[k - 1] + .1 / Shock.front(wave.peak(.1 * k - .05));
                came = c;
            }
            double q = Math.min(10 * r, came.length - 2);
            int k = (int) q;
            return came[k] + (q - k) * (came[k + 1] - came[k]);
        }
    }

    /** What the front trades is the square of the share of the open wave. */
    private static float root(float v) { return v <= 0 ? 0 : v == 1 ? v : (float) Math.sqrt(v); }

    private final Box in;
    /*
     * All of it lies in one grid as the field's, up to the highest block, with one place more on every side, so nobody asks where it ends. Of each place there:
     */
    private final int nx, ny, nz, sx, sz;
    private final double perX, perZ;
    private final int[] beside;
    private final int roof, floor, x0, x1, z0, z1;
    private static final byte STANDS = 0, AIR = 1, OUT = 2;
    private byte[] what;
    /** From wall to wall along x, y and z, and of the three the narrowest and the next. */
    private byte[] wideX, wideY, wideZ, least, next;
    /** Of the places asked so far, one more than what {@link #across} said: a place is asked for the way it has, and that changes little. */
    private byte[] gaps;
    /** How far it is by the air, blocks; MAX_VALUE: no way leads there. */
    private double[] gone;
    /** Number of a block in a way, in the order the front comes to them, and one more; 0: in none. */
    private int[] number;
    private int n;
    /** The blocks of all ways as they were found, those first where the front comes into one. */
    private int[] blocks = new int[256];
    private int led, found;

    /** And by that number, from 0 on: place here and in the field, square of the way straight from the charge, way, whether the way begins there, seconds, and what it has of the open wave at its place. */
    private int[] cell, field, apart;
    private double[] way;
    private boolean[] begins;
    private float[] peak, late, time, heads;
    /** How wholly each block lies in a way: so much of the difference to the open front counts. */
    private float[] counts;
    /** How many of its sides are shut ({@link #shut}). */
    private double[] sides;

    /** What the front does between walls in a box of blocks that it has run through; null where nothing is narrow. */
    /**
     * @param m blocks from the charge to the rim of the box at hand
     * @param most the farthest a box may reach
     * @param larger a box that reaches so far, run through by the same front; null: there is none. Asked for where an answer hangs on what lies past the one at hand, so that it never shows how far the asker looks. The land alone would not do:
     * a front that comes into a way out there is a part of this one
     */
    public static Ways of(Box in, int m, int most, java.util.function.IntFunction<Box> larger, Gone out) {
        Ways w = of(in, out, m < most);
        while (w != null && w.unsure) {
            m = Math.min(most, 2 * m);
            Box next = larger.apply(m);
            w = next == null ? of(in, out, false) : of(in = next, out, m < most);
        }
        return w;
    }

    private static Ways of(Box in, Gone out, boolean more) {
        Ways w = new Ways(in);
        if (w.roof < w.floor || w.x1 < w.x0 || !w.measure()) return null;
        w.reach();
        w.carry(more);
        if (w.unsure &= more) return w;
        w.blend();
        w.strike(out);
        w.what = w.wideX = w.wideY = w.wideZ = w.least = w.next = w.gaps = null;
        w.sides = null;
        w.cell = w.field = w.apart = w.links = w.from = null;
        w.way = w.gone = null;
        w.begins = null;
        w.blocks = w.whose = w.piece = w.firstLink = w.firstPair = w.pairs = null;
        w.keys = null;
        return w;
    }

    private Ways(Box in) {
        this.in = in;
        int top = Integer.MIN_VALUE, low = Integer.MAX_VALUE, deep = in.z1 - in.z0 + 1;
        for (int t : in.tops) { top = Math.max(top, t); low = Math.min(low, t); }
        roof = Math.min(top, in.y1);
        // only where something stands over the lowest ground can a place be narrow, or under the ground; the layers that are all rock are no matter
        int y = in.y0;
        boolean under = false;
        for (; y <= roof && !under; y++) under = airy(y);
        // with one layer of the rock below, or the lowest air would seem to have no floor
        floor = under ? Math.max(in.y0, y - 2) : roof + 1;
        int ax = in.x1, bx = in.x0, az = in.z1, bz = in.z0;
        if (floor > low) for (int k = 0; k < in.tops.length; k++) { if (in.tops[k] <= low) continue; int x = in.x0 + k / deep, z = in.z0 + k % deep; ax = Math.min(ax, x); bx = Math.max(bx, x); az = Math.min(az, z); bz = Math.max(bz, z); }
        else { ax = in.x0; bx = in.x1; az = in.z0; bz = in.z1; }
        x0 = ax; x1 = bx; z0 = az; z1 = bz;
        nx = in.x1 - in.x0 + 1; ny = Math.max(0, roof - in.y0 + 1); nz = deep;
        sz = ny + 2;
        sx = sz * (nz + 2);
        perX = 1. / sx; perZ = 1. / sz;
        beside = new int[]{sx, -sx, 1, -1, sz, -sz};
    }

    private boolean airy(int y) {
        for (int x = in.x0; x <= in.x1; x++) for (int i = in.index(x, y, in.z0), e = in.index(x, y, in.z1); i <= e; i += in.sz) if (in.open[i] > 0) return true;
        return false;
    }

    private int at(int x, int y, int z) { return (x - in.x0 + 1) * sx + (z - in.z0 + 1) * sz + y - in.y0 + 1; }

    // where a place lies; the halves keep the quotient off the whole numbers, so it is the right one
    private int px, py, pz;
    private void place(int i) {
        int x = (int) ((i + .5) * perX), rest = i - x * sx, z = (int) ((rest + .5) * perZ);
        px = x - 1 + in.x0;
        pz = z - 1 + in.z0;
        py = rest - z * sz - 1 + in.y0;
    }

    /** From wall to wall. What runs out of the box, or up over the highest block, is free. @return whether any block the front has reached is narrow */
    private boolean measure() {
        in.remember();
        int all = sx * (nx + 2);
        byte[] what = this.what = new byte[all];
        Arrays.fill(what, OUT);
        for (int x = in.x0; x <= in.x1; x++) for (int z = in.z0; z <= in.z1; z++) for (int y = 0, i = at(x, in.y0, z), f = in.index(x, in.y0, z); y < ny; y++) what[i + y] = in.open[f + y] > 0 ? AIR : STANDS;
        byte[] a = wideX = new byte[all], b = wideY = new byte[all], c = wideZ = new byte[all];
        int rows = roof - floor + 1, y0 = floor;
        // there: how long it has been air; back: what it came to at the end of the air. What begins or ends with the box is free
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int i = at(x, floor, z), e = i + rows, s = i; i < e; i++) if (what[i] == AIR) {
            // past the box the land goes on: where it ends must not show
            a[i] = x == x0 ? more((byte) in.past(in.x0 - 1, y0 + i - s, z, -1, 0), x0 - in.x0) : more(a[i - sx]);
            c[i] = z == z0 ? more((byte) in.past(x, y0 + i - s, in.z0 - 1, 0, -1), z0 - in.z0) : more(c[i - sz]);
            b[i] = i == s ? FREE : more(b[i - 1]);
        }
        for (int x = x1; x >= x0; x--) for (int z = z1; z >= z0; z--) for (int i = at(x, roof, z), e = i - rows, s = i; i > e; i--) if (what[i] == AIR) {
            byte u = x == x1 ? joined(a[i], in.past(in.x1 + 1, y0 + i - e - 1, z, 1, 0) + in.x1 - x1) : a[i + sx], w = z == z1 ? joined(c[i], in.past(x, y0 + i - e - 1, in.z1 + 1, 0, 1) + in.z1 - z1) : c[i + sz], v = i == s ? FREE : b[i + 1];
            if (u != 0) a[i] = u;
            if (v != 0) b[i] = v;
            if (w != 0) c[i] = w;
        }
        // a wall is more than one row of blocks: of three rows beside each other the middle one, across and up, if that is the wider. An opening stays one, however small: what a gap does has its own rule ({@link #crossing})
        a = wideX = even(even(a, 1), sz);
        c = wideZ = even(even(c, 1), sx);
        b = wideY = freer(even(even(b, sx), sz), even(even(b, sz), sx));
        byte[] least = this.least = new byte[all], next = this.next = new byte[all];
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int i = at(x, floor, z), e = i + rows; i < e; i++) {
            byte u = a[i], v = b[i], w = c[i], low = (byte) Math.min(u, v), high = (byte) Math.max(u, v);
            least[i] = (byte) Math.min(low, w);
            next[i] = (byte) Math.max(low, Math.min(high, w));
        }
        boolean any = false;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = floor, i = at(x, y, z), f = in.index(x, y, z), flat = x * x + z * z; y <= roof; y++, i++, f++) {
            if (least[i] == 0 || least[i] == FREE || in.peak[f] <= 0) continue;
            double r = in.away(flat + y * y);
            if (FILLED[least[i]] >= r || in.peakAt(flat + y * y) < FAINT || shut(i, r, x, y, z) < HALF) continue;
            // the first narrow blocks on the way: beside one that is not, nearer the charge
            boolean first = false;
            for (int k = 0; k < 6 && !first; k++) {
                int o = i + beside[k];
                if (what[o] == STANDS) continue;
                int px = x + D[k][0], py = y + D[k][1], pz = z + D[k][2];
                if (!in.in(px, py, pz) || in.peak[in.index(px, py, pz)] <= 0) continue;
                double q = in.away(px * px + py * py + pz * pz);
                // over the highest block there is nothing narrow and nothing to cross
                first = q < r && (what[o] == OUT || shut(o, q, px, py, pz) < HALF && crossing(o, q) == 0);
            }
            if (!first) continue;
            if (!any) { any = true; gone = new double[all]; Arrays.fill(gone, Double.MAX_VALUE); }
            gone[i] = r;
            if (led == blocks.length) blocks = Arrays.copyOf(blocks, 2 * led);
            blocks[led++] = i;
            push(r, i);
        }
        return any;
    }

    /** Of each place and the two beside it along an axis the middle width, where that is wider than its own; beside what stands there is none, and its own counts. */
    private byte[] even(byte[] w, int step) {
        byte[] to = w.clone();
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int i = at(x, floor, z), e = i + roof - floor + 1; i < e; i++) {
            byte v = w[i], u = w[i - step], q = w[i + step];
            if (v == 0 || u == v || q == v) continue;
            if (u == 0) u = what[i - step] == STANDS ? v : FREE;
            if (q == 0) q = what[i + step] == STANDS ? v : FREE;
            to[i] = (byte) Math.max(v, Math.min(Math.max(u, v), q));
        }
        return to;
    }

    private static byte[] freer(byte[] a, byte[] b) {
        for (int i = 0; i < a.length; i++) if (b[i] > a[i]) a[i] = b[i];
        return a;
    }

    private static byte more(byte v) { return v >= WIDE ? FREE : (byte) (v + 1); }
    private static byte more(byte v, int by) { return v == FREE || v + by >= WIDE ? FREE : (byte) (v + by + 1); }
    private static byte joined(byte v, int past) { return v == FREE || v + past > WIDE ? FREE : (byte) (v + past); }

    /**
     * How many of the two sides of its way are shut for a front that has come so far and goes along (x, y, z): a wall it runs along counts whole, one it runs towards not at all, for that is the way's end and no side of it.
     */
    private double shut(int i, double s, double x, double y, double z) {
        if (FILLED[least[i]] >= s) return 0;
        double a = x * x, b = y * y, c = z * z, all = a + b + c;
        if (all == 0) return 0;
        return ((FILLED[wideX[i]] < s ? b + c : 0) + (FILLED[wideY[i]] < s ? a + c : 0) + (FILLED[wideZ[i]] < s ? a + b : 0)) / all;
    }

    /** The same of a front on its way by the air: it goes from where it was before. */
    private double shut(int i) {
        double s = gone[i];
        if (FILLED[least[i]] >= s) return 0;
        double x = from(i, sx), y = from(i, 1), z = from(i, sz);
        // the first of a way: straight from the charge
        if (x + y + z == 0) { place(i); x = px; y = py; z = pz; }
        return shut(i, s, x, y, z);
    }
    private double from(int i, int step) { return Math.max(0, gone[i] - Math.min(gone[i - step], gone[i + step])); }
    /** One side is shut from here on. */
    private static final double HALF = .5;

    /**
     * A gap in the walls that is no wider than the way, a crossing, does not let the front go: it goes over it as one. @return how wide the way is that goes on
     * on both sides of this free block, along any axis; 0: none. What the place is does not hang on who asks; whether its front fills the way does
     */
    private int crossing(int i, double s) {
        if (gaps == null) gaps = new byte[what.length];
        if (gaps[i] == 0) gaps[i] = (byte) (1 + across(i));
        int w = gaps[i] - 1;
        return FILLED[w] < s ? w : 0;
    }

    private int across(int i) {
        int best = 0;
        for (int t = 0; t < 3; t++) {
            int a = 0, b = 0, up = 1, down = 1, step = beside[2 * t];
            while (a == 0 && up <= WIDEST && what[i + up * step] == AIR) { a = between(i + up * step, t); if (up > ALIKE * a) a = 0; up++; }
            // over the highest block there is sky
            if (a == 0 && (t == 1 || what[i + up * step] != OUT)) continue;
            while (b == 0 && down <= WIDEST && what[i - down * step] == AIR) { b = between(i - down * step, t); if (down > ALIKE * b) b = 0; down++; }
            // of what begins past the edge nothing is known
            if (a == 0 || b == 0) { int c = Math.max(a, b); if (c > 0 && what[a == 0 ? i + up * step : i - down * step] == OUT && (t != 1 || a > 0) && up + down - 3 <= ALIKE * c) edge(i); continue; }
            int w = Math.min(a, b);
            if (up + down - 3 <= ALIKE * w && (best == 0 || w < best)) best = w;
        }
        return best;
    }

    /** What is asked for here hangs on what lies past the box; of no matter where nobody asks. */
    private void edge(int i) { if (asked(i)) unsure = true; }
    private boolean asked(int i) { place(i); return Math.max(Math.abs(px), Math.max(Math.abs(py), Math.abs(pz))) <= in.asked; }
    /** Whether an answer where it was asked for hangs on what lies past the box: then it wants a larger one. */
    private boolean unsure;

    /** Sides that hold the front together: shut ones, and in a crossing the one that its gap would take away; what goes into a side way is shared out and does not spread besides. */
    private double sides(int k) { double c = Math.min(2, sides[k]); return c < 1 && crossing(cell[k], way[k]) > 0 ? 1 : c; }

    private static final int WIDEST = 32;
    /** Longer than this, blocks, no way is followed: four times as far as a box goes. */
    private static final int FARTHEST = 256;

    /** How narrow it is here across an axis; 0: free. */
    private int between(int i, int t) {
        int a = t == 0 ? wideY[i] : wideX[i], b = t == 2 ? wideY[i] : wideZ[i], v = Math.min(a, b);
        return v == FREE ? 0 : v;
    }

    /**
     * How far the walls go on, not how far one can see: blocks along an axis over which the place across it stays as wide, to {@code ALIKE} times, over gaps no wider than the way as well. Looked for no farther than makes it wholly a way.
     * Into {@link #ahead} and {@link #behind}; where the box ends first, {@link #cut}.
     */
    private double along(int i, int t, int w, byte[] wide) {
        cut = false;
        double whole = (ROOM + 1) * w;
        ahead = go(i, beside[2 * t], w, wide, whole);
        behind = go(i, beside[2 * t + 1], w, wide, whole);
        return ahead + behind - 1;
    }
    private int ahead, behind;
    private boolean cut;

    private int go(int i, int step, int w, byte[] wide, double most) {
        int last = 1;
        for (int k = 1, o = i + step; last < most && k - last < ALIKE * w; k++, o += step) {
            if (what[o] == OUT) { cut = true; break; }
            if (what[o] != AIR) break;
            int v = wide[o];
            if (v <= ALIKE * w && v * ALIKE >= w) last = k + 1;
        }
        return last;
    }

    private double[] keys = new double[256];
    private int[] whose = new int[256];
    private int held;

    private void push(double k, int v) {
        if (held == keys.length) { keys = Arrays.copyOf(keys, 2 * held); whose = Arrays.copyOf(whose, 2 * held); }
        int i = held++;
        while (i > 0 && keys[i - 1 >> 1] > k) { keys[i] = keys[i - 1 >> 1]; whose[i] = whose[i - 1 >> 1]; i = i - 1 >> 1; }
        keys[i] = k;
        whose[i] = v;
    }

    private int pop() {
        int v = whose[0], w = whose[--held];
        double k = keys[held];
        int i = 0;
        for (int c; (c = 2 * i + 1) < held; i = c) { if (c + 1 < held && keys[c + 1] < keys[c]) c++; if (keys[c] >= k) break; keys[i] = keys[c]; whose[i] = whose[c]; }
        keys[i] = k;
        whose[i] = w;
        return v;
    }

    /** How wide it is across the way a front goes through a block: into {@link #thin} and {@link #thick}; and how many of its sides are shut, into {@link #sides}. */
    private void breadth(int k) {
        int i = cell[k];
        if (least[i] == FREE || least[i] == 0) { thin = thick = FREE; return; }
        double x = from(i, sx), y = from(i, 1), z = from(i, sz);
        if (x + y + z == 0) { place(i); sides[k] = shut(i, way[k], px, py, pz); } else sides[k] = shut(i, way[k], x, y, z);
        double most = Math.max(x, Math.max(y, z)) - 1e-6;
        int a = wideX[i], b = wideY[i], c = wideZ[i], along = -1, far = -1;
        // where it goes as much one way as another the wider of them is taken for its own
        if (x >= most && a > far) { far = a; along = 0; }
        if (y >= most && b > far) { far = b; along = 1; }
        if (z >= most && c > far) { far = c; along = 2; }
        int u = along == 0 ? b : a, v = along == 2 ? b : c;
        thin = Math.min(u, v);
        thick = Math.max(u, v);
        // on the slant, where nothing is shut but what it half runs towards, that is its side
        if (thin == FREE) thin = least[i];
    }
    private int thin, thick;

    /** How far each block is by the air, from the first narrow ones on (fast marching, Sethian 1996), as long as the way is narrow, and one block out of it. */
    private void reach() {
        // what was asked of the straight way is asked anew of the way by the air
        gaps = null;
        found = led;
        byte[] fixed = new byte[what.length];
        for (int k = 0; k < led; k++) fixed[blocks[k]] = START;
        double[] gone = this.gone;
        while (held > 0) {
            double s = keys[0];
            int i = pop();
            if (fixed[i] == FIXED) continue;
            boolean start = fixed[i] == START;
            fixed[i] = FIXED;
            if (s > FARTHEST || !start && shut(i) < HALF && crossing(i, s) == 0) continue;
            for (int q = 0; q < 6; q++) {
                int o = i + beside[q];
                if (what[o] != AIR || fixed[o] != 0) continue;
                boolean fresh = gone[o] == Double.MAX_VALUE;
                double v = solve(Math.min(gone[o - sx], gone[o + sx]), Math.min(gone[o - 1], gone[o + 1]), Math.min(gone[o - sz], gone[o + sz]));
                // what the ball still fills in the open is the open's
                if (fresh) {
                    place(i);
                    int x = px + D[q][0], y = py + D[q][1], z = pz + D[q][2];
                    double r = in.away(x * x + y * y + z * z);
                    if (r < s && in.peak[in.index(x, y, z)] > 0 && shut(o, r, x, y, z) < HALF && crossing(o, v) == 0) continue;
                }
                if (!fresh && v >= gone[o] - 1e-9) continue;
                gone[o] = v;
                if (fresh) {
                    if (found == blocks.length) blocks = Arrays.copyOf(blocks, 2 * found);
                    blocks[found++] = o;
                }
                push(v, o);
            }
        }
    }
    private static final byte START = 1, FIXED = 2;

    private static double solve(double a, double b, double c) {
        double x = Math.min(a, b), y = Math.max(a, b), z = Math.min(y, c);
        a = Math.min(x, z);
        b = Math.max(x, z);
        c = Math.max(y, c);
        double v = a + 1;
        if (v > b) v = .5 * (a + b + Math.sqrt(Math.max(0, 2 - (a - b) * (a - b))));
        if (v > c) { double s = a + b + c; v = (s + Math.sqrt(Math.max(0, s * s - 3 * (a * a + b * b + c * c - 1)))) / 3; }
        return v;
    }

    /** Blocks gone from the first narrow ones, one side at a time: across any straight way each row of blocks has one of a step, so a step's blocks are the section of the way. */
    private short[] steps() {
        short[] step = new short[what.length];
        int[] now = new int[256], then = new int[256];
        int low = Integer.MAX_VALUE, high = 0;
        for (int k = 0; k < led; k++) { int g = (int) (gone[blocks[k]] + .5); low = Math.min(low, g); high = Math.max(high, g); }
        int many = 0;
        last = low;
        for (int g = low; g <= high || many > 0; g++) {
            int put = 0;
            if (many + led > now.length) now = Arrays.copyOf(now, 2 * (many + led));
            if (g <= high) for (int k = 0; k < led; k++) { int i = blocks[k]; if ((int) (gone[i] + .5) == g && step[i] == 0) { step[i] = (short) g; now[many++] = i; } }
            if (many > 0) last = g;
            n += many;
            if (6 * many > then.length) then = new int[12 * many];
            for (int h = 0; h < many; h++) for (int q = 0; q < 6; q++) {
                int o = now[h] + beside[q];
                if (gone[o] != Double.MAX_VALUE && step[o] == 0) { step[o] = (short) (g + 1); then[put++] = o; }
            }
            int[] t = now; now = then; then = t;
            many = put;
        }
        return step;
    }
    private int last;

    // pieces of the front, in the order it comes to them: where the blocks of each begin; of each block those it gives on to, six sides and the number; of each piece the pieces it leads to
    private int many;
    private int[] from, piece, firstLink, links, firstPair, pairs;

    /** What goes together is a piece of the front: blocks that touch and are as far, to a block; the waves that run across a way make it even. */
    private void pieces() {
        short[] step = steps();
        // by step, and among those of one by where they lie
        int[] begin = new int[last + 2], order = new int[n];
        for (short g : step) if (g > 0) begin[g + 1]++;
        for (int g = 1; g < begin.length; g++) begin[g] += begin[g - 1];
        for (int i = 0; i < step.length; i++) if (step[i] > 0) order[begin[step[i]]++] = i;
        int[] number = this.number = new int[what.length], all = cell = new int[n], beside = this.beside;
        piece = new int[n];
        from = new int[n + 1];
        int put = 0;
        for (int i : order) {
            if (number[i] != 0) continue;
            from[many] = put;
            all[put++] = i;
            number[i] = put;
            int g = step[i];
            for (int h = from[many]; h < put; h++) {
                int k = all[h];
                piece[h] = many;
                // beside it, or across an edge with air on both its sides
                for (int a = 0; a < 6; a++) {
                    int m = k + beside[a];
                    if (step[m] == 0) continue;
                    if (step[m] == g && number[m] == 0) { all[put++] = m; number[m] = put; }
                    for (int b = a / 2 * 2 + 2; b < 6; b++) {
                        int c = m + beside[b];
                        if (step[c] == g && number[c] == 0 && step[k + beside[b]] != 0) { all[put++] = c; number[c] = put; }
                    }
                }
            }
            many++;
        }
        from[many] = put;
        way = new double[n];
        field = new int[n];
        apart = new int[n];
        for (int k = 0; k < n; k++) {
            way[k] = gone[all[k]];
            place(all[k]);
            field[k] = in.index(px, py, pz);
            apart[k] = px * px + py * py + pz * pz;
        }
        begins = new boolean[n];
        for (int k = 0; k < led; k++) begins[number[blocks[k]] - 1] = true;
        firstLink = new int[n + 1];
        firstPair = new int[many + 1];
        links = new int[2 * n + 6];
        pairs = new int[2 * many + 6];
        int[] met = new int[many];
        int l = 0, p = 0;
        for (int w = 0; w < many; w++) {
            firstPair[w] = p;
            for (int k = from[w]; k < from[w + 1]; k++) {
                firstLink[k] = l;
                int i = all[k], g = step[i];
                if (l + 6 > links.length) links = Arrays.copyOf(links, 2 * l + 6);
                for (int q = 0; q < 6; q++) {
                    int o = i + beside[q];
                    if (step[o] <= g) continue;
                    int m = number[o] - 1, to = piece[m];
                    if (way[m] > way[k]) links[l++] = m << 3 | q;
                    if (met[to] == w + 1) continue;
                    met[to] = w + 1;
                    if (p == pairs.length) pairs = Arrays.copyOf(pairs, 2 * p);
                    pairs[p++] = to;
                }
            }
        }
        firstLink[n] = l;
        firstPair[many] = p;
    }

    /**
     * Along the ways in the order of their length. A piece shares its strength out among those that lie farther on and lead anywhere: a pocket gives back what comes into it.
     */
    private void carry(boolean more) {
        pieces();
        int[] piece = this.piece, from = this.from, links = this.links;
        double[] way = this.way;
        boolean[] hidden = lengths();
        // too small a box: what comes of it is not wanted
        if (more) for (int k = 0; k < n && !unsure; k++) if (hidden[k]) edge(cell[k]);
        if (more && unsure) return;
        // of each piece: how far on it leads, blocks, and that against its size; how tall it is
        double[] leads = new double[many], leastOn = new double[many], goesOn = new double[many];
        int[] tall = new int[many];
        boolean[] dark = new boolean[many];
        for (int w = 0; w < many; w++) {
            int low = sz, high = -1;
            for (int k = from[w]; k < from[w + 1]; k++) {
                int i = cell[k];
                if (ends(i)) leads[w] = FREE;
                if (sides[k] < HALF) leads[w] = leastOn[w] = FREE;
                low = Math.min(low, py - in.y0);
                high = Math.max(high, py - in.y0);
            }
            tall[w] = high - low + 1;
        }
        for (int w = many - 1; w >= 0; w--) {
            for (int e = firstPair[w]; e < firstPair[w + 1]; e++) {
                int o = pairs[e];
                leads[w] = Math.max(leads[w], Math.min(FREE, 1 + leads[o]));
                leastOn[w] = Math.max(leastOn[w], Math.min(FREE, 1 + leastOn[o]));
            }
            double size = Math.sqrt(from[w + 1] - from[w]);
            goesOn[w] = Math.min(1, leads[w] / size);
            dark[w] = goesOn[w] - Math.min(1, leastOn[w] / size) > 1e-3;
        }
        float[] counts = this.counts;
        // strength that has come, and summed by it: R³, width of the way, way, seconds, where it goes; and the most any piece before it had
        double[] has = new double[many], cube = new double[many], width = new double[many], far = new double[many], secs = new double[many], before = new double[many], area = new double[many];
        // where the strength in each block goes
        float[] to = heads = new float[3 * n], peak = this.peak = new float[n], late = this.late = new float[n], time = this.time = new float[n];
        double[] parts = new double[n], own = own(), pulls = new double[1024], gives = new double[256];
        int[] seen = new int[n];
        for (int w = 0; w < many; w++) {
            int a0 = from[w], a1 = from[w + 1], size = a1 - a0;
            double mean = 0, narrow = 0;
            for (int k = a0; k < a1; k++) {
                int i = cell[k];
                double c = sides(k);
                mean += way[k] / size;
                narrow += c / size;
                if (!unsure && dark[w]) edge(i);
                if (!begins[k]) continue;
                place(i);
                int f = field[k];
                begin(f, way[k], own, own == null || !inOwn() ? 0 : own[5], w, has, cube, width, far, secs, to, 3 * k);
                parts[k] += Math.min(1, in.peak[f] / in.open[f]);
            }
            if (has[w] <= 0) continue;
            double r3 = cube[w] / has[w], f = width[w] / has[w], s = far[w] / has[w], t = secs[w] / has[w], d, ds = Math.max(0, mean - s);
            // the width of the way grows by the sides that are free; what the piece grows by with it is no sharing out, it is in R already
            double free = 2 - narrow, wide = f * Math.pow(mean / s, free), grown = area[w] > 0 ? Math.max(1, Math.min(wide / f, tall[w] / (area[w] / has[w]))) : 1;
            if (grown != 1) for (int k = a0; k < a1; k++) parts[k] *= grown;
            has[w] *= grown;
            d = Math.min(1, has[w] / size);
            // a pocket is as its mouth is
            double pocket = 1 - goesOn[w];
            d = Math.max(d, pocket * before[w]);
            // a side that is shut keeps the front fuller
            double air = Math.pow(SHUT, Math.max(0, narrow - 1));
            r3 += 1.5 * (f + wide) * ds * air;
            double ball = Math.max(.5, Math.cbrt(r3)), p = in.wave.peak(ball) * Math.sqrt(d), im = in.wave.impulse(ball) * Math.sqrt(d) * Math.max(1, mean / ball), speed = Shock.front(p);
            t += ds / speed;
            double wind = 2 * Shock.dynamic(p), even = 1 / Math.sqrt(size), pool = 0, sum = 0;
            int opens = 0;
            boolean alive = false;
            for (int k = a0; k < a1; k++) {
                int q = apart[k];
                double mine = Math.sqrt(Math.min(1, even * d + (1 - even) * parts[k]) / d);
                peak[k] = (float) (mine * p / in.peakAt(q));
                late[k] = (float) (mine * im / in.pushAt(q));
                time[k] = (float) (t + (way[k] - mean) / speed);
                for (int e = firstLink[k]; !alive && e < firstLink[k + 1]; e++) alive = leads[piece[links[e] >> 3]] > 0;
            }
            if (p < FAINT) continue;
            // each block gives on what it has; what meets a wall, and what the waves across the way have made even, is the whole piece's to give
            int l0 = firstLink[a0];
            if (gives.length < size) gives = new double[2 * size];
            if (pulls.length < firstLink[a1] - l0) pulls = new double[2 * (firstLink[a1] - l0)];
            for (int k = a0; k < a1; k++) {
                double mine = 0;
                int e = firstLink[k], e1 = firstLink[k + 1];
                if (e < e1) {
                    // pressure to all sides, the wind behind it its own way; not into a pocket, if there is anything else
                    double x = to[3 * k], y = to[3 * k + 1], z = to[3 * k + 2], l = x * x + y * y + z * z;
                    for (; e < e1; e++) {
                        int m = links[e] >> 3, q = links[e] & 7, o = piece[m];
                        double v = q < 2 ? x : q < 4 ? y : z, on = Math.max(0, (q & 1) == 0 ? v : -v);
                        mine += pulls[e - l0] = (way[m] - way[k]) * (p + (l > 0 ? wind * on * on / l : 0)) * (alive ? goesOn[o] : 1);
                        if (seen[m] != w + 1 && (!alive || leads[o] > 0)) { seen[m] = w + 1; opens++; }
                        before[o] = Math.max(before[o], d);
                    }
                }
                gives[k - a0] = mine;
                sum += mine;
                pool += parts[k] * (mine > 0 ? even : 1);
            }
            if (sum <= 0) continue;
            // through a hole in a wall goes what comes to it and as much again, for the wall throws it back
            double hole = Math.min(1, 2. * opens / size) * Math.min(1, size / has[w]);
            for (int k = a0; k < a1; k++) for (int e = firstLink[k]; e < firstLink[k + 1]; e++) {
                double g = pulls[e - l0];
                int m = links[e] >> 3, q = links[e] & 7, o = piece[m];
                // a pocket on a way that goes on gets nothing to carry, but must know how the front is that fills it
                double goes = Math.max(1e-9 * d, g <= 0 ? 0 : hole * (pool * g / sum + (1 - even) * parts[k] * g / gives[k - a0]));
                parts[m] += goes;
                has[o] += goes;
                area[o] += goes * tall[w];
                cube[o] += goes * r3;
                width[o] += goes * wide;
                far[o] += goes * mean;
                secs[o] += goes * t;
                to[3 * m + (q >> 1)] += (float) ((q & 1) == 0 ? goes : -goes);
            }
        }
    }

    /** How wholly a place so many widths long is a way: 0, a room, to 1. */
    private static double longer(double widths) { return Math.clamp(widths - ROOM, 0, 1); }

    /** Whether the box ends at a block. */
    private boolean ends(int i) { place(i); return py == in.y0 || py == in.y1 || px == in.x0 || px == in.x1 || pz == in.z0 || pz == in.z1; }

    /**
     * How wholly each block lies in a way and no room, into {@link #counts}: how long the way is that the front goes through there, before it and after, against how wide it is from wall to wall. Of all the ways through a block the longest counts, and where one
     * widens or narrows to another thing it ends by degrees, so no single block decides. Under the open sky the width is the gap's; between a floor and a ceiling it is the mean of both. @return of which blocks it hangs on what lies past the box
     */
    private boolean[] lengths() {
        float[] up = new float[n], down = new float[n], least = new float[n], wide = new float[n], face = new float[n];
        boolean[] hidden = new boolean[n];
        counts = new float[n];
        sides = new double[n];
        for (int k = 0; k < n; k++) {
            int i = cell[k];
            breadth(k);
            if (sides[k] < HALF) { thin = crossing(i, way[k]); thick = FREE; }
            if (thin > 0 && thin < FREE) {
                wide[k] = thick == FREE && sky(i) ? thin : (float) Math.sqrt(thin * (double) thick);
                face[k] = (float) (thin * Math.min(thick, ALIKE * thin));
            }
        }
        // the block just out of a way is as the widest of those it comes from
        for (int k = 0; k < n; k++) if (wide[k] > 0) for (int e = firstLink[k]; e < firstLink[k + 1]; e++) { int m = links[e] >> 3; if (wide[m] <= 0) { wide[m] = Math.min(wide[m], -wide[k]); face[m] = Math.min(face[m], -face[k]); } }
        for (int k = 0; k < n; k++) { wide[k] = Math.abs(wide[k]); face[k] = Math.abs(face[k]); }
        for (int k = 0; k < n; k++) {
            up[k] = Math.max(.5f, up[k]);
            for (int e = firstLink[k]; e < firstLink[k + 1]; e++) { int m = links[e] >> 3; up[m] = Math.max(up[m], alike(face[k], face[m]) * (up[k] + (float) (way[m] - way[k]))); }
        }
        for (int k = n - 1; k >= 0; k--) {
            // where the box ends nobody knows whether the way does
            least[k] = .5f;
            down[k] = ends(cell[k]) ? FREE : .5f;
            for (int e = firstLink[k]; e < firstLink[k + 1]; e++) {
                int m = links[e] >> 3;
                float same = alike(face[k], face[m]), on = (float) (way[m] - way[k]);
                down[k] = Math.max(down[k], same * (on + down[m]));
                least[k] = Math.max(least[k], same * (on + least[m]));
            }
            if (wide[k] == 0) continue;
            counts[k] = (float) longer((up[k] + down[k]) / wide[k]);
            hidden[k] = counts[k] - longer((up[k] + least[k]) / wide[k]) > 1e-3;
        }
        return hidden;
    }

    /** How much of a way goes on where its face changes from one size to another: all of it within {@code ALIKE} times, nothing from twice that on. */
    private static float alike(float a, float b) {
        if (a == 0 || b == 0) return 0;
        float q = a > b ? a / b : b / a;
        return (float) Math.clamp(2 - q / ALIKE, 0, 1);
    }

    /** Whether there is nothing over a block. */
    private boolean sky(int i) { place(i); return wideY[i] == FREE && in.tops[(px - in.x0) * nz + pz - in.z0] < py; }

    /** What the open front brings to the first narrow block of a way, {@code i} of the field, where {@link #place} has just been: to its near face as in the open. */
    private void begin(int i, double s, double[] own, double whole, int w, double[] has, double[] cube, double[] width, double[] far, double[] secs, float[] to, int u) {
        double d = Math.min(1, in.peak[i] / in.open[i]), r = Math.max(.5, s);
        int most = Math.max(Math.abs(px), Math.max(Math.abs(py), Math.abs(pz)));
        double face = s * (most - .5) / Math.max(1, most), f = face * face, r3 = face * face * face;
        if (own != null) {
            double c = own[0], as, by;
            if (c == 2) {
                as = own[1] * own[2] * Math.max(1, (face < own[3] ? 1 : 0) + (face < own[4] ? 1 : 0)) / (4 * Math.PI);
                by = own[1] * own[2] * (Math.min(face, own[3]) + Math.min(face, own[4])) * 3 / (4 * Math.PI) * SHUT;
            } else {
                as = .5 * own[1] * face;
                by = .75 * own[1] * face * face;
            }
            r3 += whole * (Math.min(r3, by) - r3);
            f += whole * (Math.min(f, as) - f);
        }
        has[w] += d;
        cube[w] += d * r3;
        width[w] += d * f;
        far[w] += d * face;
        secs[w] += d * in.arrives(face);
        to[u] += (float) (d * px / r);
        to[u + 1] += (float) (d * py / r);
        to[u + 2] += (float) (d * pz / r);
    }

    /** The charge's own place, if it is a way: shut sides, width, height, its two arms, how wholly it is one; and into {@link #mine} where that way is. */
    private double[] own() {
        if (!in.in(0, 0, 0) || roof < 0) return null;
        int o = at(0, 0, 0);
        byte[][] wide = {wideX, wideY, wideZ};
        int a = 0;
        for (int t = 1; t < 3; t++) if (wide[t][o] < wide[a][o]) a = t;
        int w = wide[a][o];
        // on a crossing of streets it is the open front: by the air it sweeps four arms hold it no more than open ground until it is one and a half of their widths on
        if (w == 0 || w == FREE) return null;
        // along which of the other two it goes on, and whether the third is shut as well: that is the way with the greatest length against its width
        double best = 0;
        double[] own = null;
        for (int l = 0; l < 3; l++) {
            if (l == a) continue;
            int c = 3 - a - l, v = wide[c][o];
            boolean two = v < FREE && v <= ALIKE * ALIKE * w;
            // between a floor and a ceiling alone it is a room
            if (!two && a == 1) continue;
            double size = two ? Math.sqrt((double) w * v) : w, goes = along(o, l, w, wide[a]), x = ahead, y = behind;
            boolean hides = cut;
            if (two) { goes = Math.min(goes, along(o, l, v, wide[c])); x = Math.min(x, ahead); y = Math.min(y, behind); hides |= cut; }
            double whole = longer(goes / size);
            if (hides && whole < 1) unsure = true;
            if (whole <= best) continue;
            best = whole;
            own = new double[]{two ? 2 : 1, w, two ? v : FREE, x - .5, y - .5, whole};
            for (int t = 0; t < 3; t++) {
                int s = beside[2 * t], up = 0, down = 0;
                if (t == l) { up = (int) x; down = (int) y; }
                else if (t == a || two) { while (what[o + (up + 1) * s] == AIR) up++; while (what[o - (down + 1) * s] == AIR) down++; }
                else up = down = FREE;
                mine[2 * t] = up;
                mine[2 * t + 1] = -down;
            }
        }
        return own;
    }
    private final int[] mine = new int[6];

    /** Whether the block {@link #place} has just been at lies in the charge's own way; what the front comes to over open ground it comes to as in the open. */
    private boolean inOwn() { return px <= mine[0] && px >= mine[1] && py <= mine[2] && py >= mine[3] && pz <= mine[4] && pz >= mine[5]; }

    /** In a room the front is the open one; between a room and a way, between the two. */
    private void blend() {
        for (int k = 0; k < n; k++) {
            int i = field[k];
            float p = in.peak[i] > 0 ? root(in.peak[i] / in.open[i]) : 0, c = counts[k];
            if (peak[k] <= p || c <= 0) { peak[k] = late[k] = 0; continue; }
            float l = in.late[i] > 0 ? root(in.late[i] / in.open[i]) : 0;
            peak[k] = p + c * (peak[k] - p);
            late[k] = l + c * Math.max(0, late[k] - l);
            if (peak[k] <= p) counts[k] = 0;
        }
    }

    /** What stands along a way is asked once more where the front is stronger there than in the open. */
    private void strike(Gone out) {
        if (out == null) return;
        for (int f = 0; f < found; f++) {
            int i = blocks[f], k = number[i] - 1;
            if (k < 0 || peak[k] <= 0 || counts[k] <= 0) continue;
            boolean asked = false;
            double p = 0, push = 0;
            for (int q = 0; q < 6; q++) {
                int o = i + beside[q];
                if (what[o] != STANDS) continue;
                if (!asked) {
                    asked = true;
                    place(i);
                    p = peak[k] * in.peakAt(apart[k]);
                    push = late[k] * in.pushAt(apart[k]);
                }
                int[] d = D[q];
                int x = in.ox + px + d[0], y = in.oy + py + d[1], z = in.oz + pz + d[2];
                int fx = px + d[0], fy = py + d[1], fz = pz + d[2];
                if (fx * fx + fy * fy + fz * fz > in.asked * in.asked) continue;
                if (!Bends.breaks(Bends.ask(in.land, x, y, z, p, push, d[0], d[1], d[2]))) continue;
                what[o] = OUT;
                out.gone(x, y, z, (float) way[k]);
            }
        }
        counts = null;
    }

    private int number(int x, int y, int z) {
        return y <= roof && in.in(x, y, z) ? number[at(x, y, z)] - 1 : -1;
    }

    /** Share of the open wave at a place from the charge; 0 where no narrow way leads. */
    public float share(int x, int y, int z, boolean impulse) {
        int k = number(x, y, z);
        return k < 0 ? 0 : impulse ? late[k] : peak[k];
    }

    /** How squarely the front meets a face that looks to a side: cosine of the angle between where it goes and where the face stands; for the places {@link #seconds} knows. */
    public double onto(int x, int y, int z, int ax, int ay, int az) {
        int k = 3 * number(x, y, z);
        double u = heads[k], v = heads[k + 1], w = heads[k + 2], l = Math.sqrt(u * u + v * v + w * w);
        return l > 0 ? (u * ax + v * ay + w * az) / l : 0;
    }

    /** Seconds on its way; less than nothing where no narrow way leads. */
    public float seconds(int x, int y, int z) {
        int k = number(x, y, z);
        return k < 0 || peak[k] <= 0 ? -1 : time[k];
    }
}
