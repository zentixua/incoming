package front;

import java.util.Arrays;

import ua.zentix.base.api.Shock;
import ua.zentix.destruction.law.Break;

/**
 * The front between walls. One rule: <b>a front weakens by the air it has swept for the strength it carries</b>, and is as strong as in the open at the
 * radius {@code R} of a ball of that much air. In the open that is the way itself. Where walls stop it from spreading the air it sweeps grows slower:
 * {@code R² dR = f ds}, where {@code f}, the width of its way, grows as {@code s²} with both sides free, as {@code s} with one (a street), not at all
 * with none (a tunnel). Nobody is asked what the place is: each block of air knows how far it is from wall to wall along the three axes.
 * <p>At a turn or a fork the strength is shared out among the ways that go on: aside goes what the pressure pushes, straight on what pressure and wind
 * push, {@code p : p + ρu²}; what has only one way takes it whole. A gap in the walls no wider than {@link #ALIKE} ways, a crossing, does not let the front go.
 * The push lasts as long as the way is, not as the ball that is as strong. Derivation, sources and what it was held against: docs/design/laws/front-between-walls.md.
 */
final class Ways {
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
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private final OneFront.Field in;
    private final OneFront.Wave wave;
    /** From wall to wall through each block along x, y, z. */
    private final byte[][] wide = new byte[3][];
    private final int[] stride;
    private final int roof, floor, x0, x1, z0, z1;
    /** Of each block of the box its number here, and by that number: block, way, seconds, and what it has of the open wave at its place. */
    private int[] number;
    private int n;
    private int[] cell = new int[256];
    private double[] way = new double[256];
    private float[] peak, late, time, heads;
    /** How wholly each block lies in a way: so much of the difference to the open front counts. */
    private float[] counts;

    /** What the front does between walls in a box of blocks that it has run through; null where nothing is narrow. */
    static Ways of(OneFront.Field in, OneFront.Out out) {
        Ways w = new Ways(in);
        if (w.roof < w.floor || w.x1 < w.x0 || !w.measure()) return null;
        w.reach();
        if (w.n == 0) return null;
        w.carry();
        w.blend();
        w.strike(out);
        Arrays.fill(w.wide, null);
        w.cell = w.near = null;
        w.gaps = null;
        w.way = null;
        return w;
    }

    private Ways(OneFront.Field in) {
        this.in = in;
        wave = in.of.wave;
        stride = new int[]{in.sx, in.sy, in.sz};
        int top = Integer.MIN_VALUE, low = Integer.MAX_VALUE, nz = in.z1 - in.z0 + 1;
        for (int t : in.tops) { top = Math.max(top, t); low = Math.min(low, t); }
        roof = Math.min(top, in.y1);
        // only where something stands over the lowest ground can a place be narrow, or under the ground; the layers that are all rock are no matter
        int y = in.y0;
        boolean under = false;
        for (; y <= roof && !under; y++) under = airy(y);
        // with one layer of the rock below, or the lowest air would seem to have no floor
        floor = under ? Math.max(in.y0, y - 2) : roof + 1;
        int ax = in.x1, bx = in.x0, az = in.z1, bz = in.z0;
        if (floor > low) for (int k = 0; k < in.tops.length; k++) { if (in.tops[k] <= low) continue; int x = in.x0 + k / nz, z = in.z0 + k % nz; ax = Math.min(ax, x); bx = Math.max(bx, x); az = Math.min(az, z); bz = Math.max(bz, z); }
        else { ax = in.x0; bx = in.x1; az = in.z0; bz = in.z1; }
        x0 = ax; x1 = bx; z0 = az; z1 = bz;
    }

    private boolean airy(int y) {
        for (int x = in.x0; x <= in.x1; x++) for (int i = in.index(x, y, in.z0), e = in.index(x, y, in.z1); i <= e; i += in.sz) if (in.open[i] > 0) return true;
        return false;
    }

    private boolean air(int i) { return in.open[i] > 0; }

    private double away(int x, int y, int z) { return Math.sqrt((double) x * x + (double) y * y + (double) z * z); }

    /** From wall to wall. What runs out of the box, or up over the highest block, is free. @return whether any block the front has reached is narrow */
    private boolean measure() {
        int nx = x1 - x0 + 1, ny = roof - floor + 1, nz = z1 - z0 + 1, corner = in.index(x0, floor, z0);
        for (int a = 0; a < 3; a++) wide[a] = new byte[in.open.length];
        int[] many = {nx, ny, nz};
        for (int a = 0; a < 3; a++) {
            int b = a == 0 ? 2 : 0, c = a == 1 ? 2 : 1, s = stride[a], len = many[a];
            byte[] w = wide[a];
            for (int j = 0; j < many[b]; j++) for (int k = 0; k < many[c]; k++) {
                int base = corner + j * stride[b] + k * stride[c];
                for (int i = 0; i < len; ) {
                    if (!air(base + i * s)) { i++; continue; }
                    int e = i;
                    while (e < len && air(base + e * s)) e++;
                    byte v = (byte) (i == 0 || e == len ? FREE : Math.min(FREE, e - i));
                    for (; i < e; i++) w[base + i * s] = v;
                }
            }
        }
        number = null;
        boolean any = false;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = floor, i = in.index(x, y, z); y <= roof; y++, i++) {
            byte a = wide[0][i], b = wide[1][i], c = wide[2][i];
            if (a == 0 || a == FREE && b == FREE && c == FREE || in.peak[i] <= 0) continue;
            double r = away(x, y, z);
            if (shut(i, r) == 0 || wave.peak(Math.max(.5, r)) < FAINT) continue;
            // the first narrow blocks on the way: beside one that is not, nearer the charge
            boolean first = false;
            for (int k = 0; k < 6 && !first; k++) {
                int px = x + D[k][0], py = y + D[k][1], pz = z + D[k][2];
                if (!in.in(px, py, pz)) continue;
                int o = in.index(px, py, pz);
                double q = away(px, py, pz);
                first = q < r && in.peak[o] > 0 && air(o) && shut(o, q) == 0 && crossing(o, q) == 0;
            }
            if (!first) continue;
            if (!any) { any = true; number = new int[in.open.length]; }
            add(i, r);
        }
        return any;
    }

    /** How many of the two sides of its way are shut for a front that has come so far. */
    private int shut(int i, double s) {
        int c = 0;
        for (int a = 0; a < 3; a++) { int w = wide[a][i]; if (w > 0 && w < FREE && FILLS * w < s) c++; }
        return Math.min(2, c);
    }

    /**
     * A gap in the walls that is no wider than the way, a crossing, does not let the front go: it goes over it as one. @return how wide the way is that goes on
     * on both sides of this free block, along any axis; 0: none
     */
    private int crossing(int i, double s) {
        if (gaps == null) gaps = new byte[in.open.length];
        if (gaps[i] == 0) gaps[i] = (byte) (1 + across(i, s));
        return gaps[i] - 1;
    }
    /** Of the blocks asked so far, one more than what {@link #across} said: a block is asked for the way it has, and that changes little. */
    private byte[] gaps;

    private int across(int i, double s) {
        place(i, spot);
        for (int t = 0; t < 3; t++) {
            int c = t == 0 ? spot[0] - x0 : t == 1 ? spot[1] - floor : spot[2] - z0, e = t == 0 ? x1 - spot[0] : t == 1 ? roof - spot[1] : z1 - spot[2];
            int up = 0, down = 0, a = 0, b = 0;
            for (int k = 1; k <= Math.min(e, WIDEST) && a == 0 && air(i + k * stride[t]); k++) { a = between(i + k * stride[t], t, s); up = k; }
            if (a == 0) continue;
            for (int k = 1; k <= Math.min(c, WIDEST) && b == 0 && air(i - k * stride[t]); k++) { b = between(i - k * stride[t], t, s); down = k; }
            if (b > 0 && up + down - 1 <= ALIKE * Math.min(a, b)) return Math.min(a, b);
        }
        return 0;
    }
    /** Sides that hold the front together: shut ones, and in a crossing the one that its gap would take away; what goes into a side way is shared out and does not spread besides. */
    private int sides(int i, double s) { int c = shut(i, s); return c == 0 && crossing(i, s) > 0 ? 1 : c; }

    private static final int WIDEST = 32;

    /** How narrow it is here across an axis, for a front that has come so far; 0: not narrow. */
    private int between(int i, int t, double s) {
        int v = 0;
        for (int a = 0; a < 3; a++) { int w = wide[a][i]; if (a != t && w > 0 && w < FREE && FILLS * w < s && (v == 0 || w < v)) v = w; }
        return v;
    }

    private int add(int i, double s) {
        if (n == cell.length) { cell = Arrays.copyOf(cell, 2 * n); way = Arrays.copyOf(way, 2 * n); }
        cell[n] = i;
        way[n] = s;
        number[i] = ++n;
        return n - 1;
    }

    private int first;
    // a heap of (way, number); what has been bettered since is passed over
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

    /** How far each block is by the air, from the first narrow ones on (fast marching, Sethian 1996), as long as the way is narrow, and one block out of it. */
    private void reach() {
        first = n;
        // what was asked of the straight way is asked anew of the way by the air
        gaps = null;
        for (int k = 0; k < n; k++) push(way[k], k);
        boolean[] fixed = new boolean[256];
        int[] put = new int[3];
        while (held > 0) {
            double s = keys[0];
            int k = pop(), i = cell[k];
            if (k >= fixed.length) fixed = Arrays.copyOf(fixed, Math.max(cell.length, k + 1));
            if (fixed[k]) continue;
            fixed[k] = true;
            if (s > 4 * in.x1 || k >= first && shut(i, s) == 0 && crossing(i, s) == 0) continue;
            place(i, put);
            for (int q = 0; q < 6; q++) {
                int x = put[0] + D[q][0], y = put[1] + D[q][1], z = put[2] + D[q][2];
                if (!in.in(x, y, z) || y > roof) continue;
                int o = in.index(x, y, z), m = number[o] - 1;
                if (!air(o) || m >= 0 && (m < first || m < fixed.length && fixed[m])) continue;
                // what the ball still fills in the open is the open's
                if (m < 0 && in.peak[o] > 0 && shut(o, away(x, y, z)) == 0 && away(x, y, z) < s && crossing(o, s) == 0) continue;
                double a = best(o, x, y, z, 0), b = best(o, x, y, z, 1), c = best(o, x, y, z, 2), v = solve(a, b, c);
                if (m < 0) m = add(o, v);
                else if (v < way[m] - 1e-9) way[m] = v;
                else continue;
                push(way[m], m);
            }
        }
    }

    private double best(int o, int x, int y, int z, int a) {
        double v = Double.MAX_VALUE;
        int c = a == 0 ? x - in.x0 : a == 1 ? y - in.y0 : z - in.z0, e = a == 0 ? in.x1 - in.x0 : a == 1 ? in.y1 - in.y0 : in.z1 - in.z0;
        if (c > 0 && number[o - stride[a]] > 0) v = way[number[o - stride[a]] - 1];
        if (c < e && number[o + stride[a]] > 0) v = Math.min(v, way[number[o + stride[a]] - 1]);
        return v;
    }

    private static double solve(double a, double b, double c) {
        double t;
        if (a > b) { t = a; a = b; b = t; }
        if (b > c) { t = b; b = c; c = t; }
        if (a > b) { t = a; a = b; b = t; }
        double v = a + 1;
        if (v > b) v = .5 * (a + b + Math.sqrt(Math.max(0, 2 - (a - b) * (a - b))));
        if (v > c) { double s = a + b + c; v = (s + Math.sqrt(Math.max(0, s * s - 3 * (a * a + b * b + c * c - 1)))) / 3; }
        return v;
    }

    private void place(int i, int[] to) {
        to[0] = i / in.sx + in.x0;
        to[2] = i % in.sx / in.sz + in.z0;
        to[1] = i % in.sz + in.y0;
    }

    /**
     * Along the ways in the order of their length. What goes together is a piece of the front: blocks that touch and are as far, to a block; the waves that
     * run across a way make it even. A piece shares its strength out among those that lie farther on and lead anywhere: a pocket gives back what comes into it.
     */
    private void carry() {
        neighbours();
        int[] piece = new int[n], from = new int[n + 1], all = new int[n], step = steps();
        // by step, and among those of one by where they lie
        long[] order = new long[n];
        for (int k = 0; k < n; k++) order[k] = (long) Math.min(step[k], 1 << 15) << 46 | (long) cell[k] << 23 | k;
        Arrays.sort(order);
        int many = 0, put = 0;
        Arrays.fill(piece, -1);
        for (long by : order) {
            int k = (int) (by & (1 << 23) - 1);
            if (piece[k] >= 0 || step[k] == Integer.MAX_VALUE) continue;
            from[many] = put;
            all[put++] = k;
            piece[k] = many;
            for (int h = from[many]; h < put; h++) put = touching(all[h], step, piece, many, all, put);
            many++;
        }
        from[many] = put;
        // how far on a piece leads, blocks; what begins farther on was found later
        double[] leads = new double[many];
        int[] at = new int[3];
        for (int w = many - 1; w >= 0; w--) {
            for (int e = from[w]; e < from[w + 1]; e++) {
                int k = all[e], i = cell[k];
                place(i, at);
                if (shut(i, way[k]) == 0 || edge(i, at)) leads[w] = FREE;
                else for (int q = 0; q < 6; q++) { int m = next(i, q); if (m >= 0 && step[m] > step[k] && piece[m] >= 0) leads[w] = Math.max(leads[w], 1 + leads[piece[m]]); }
            }
        }
        // how long the way is that a piece goes through, blocks, before it and after
        float[] middle = new float[many];
        for (int w = 0; w < many; w++) for (int e = from[w]; e < from[w + 1]; e++) middle[w] += (float) (way[all[e]] / (from[w + 1] - from[w]));
        float[] down = new float[many], up = new float[many];
        // how wide it is there from wall to wall; a piece that does not reach them, the first blocks behind a door, is in no way
        double[] wall = new double[many];
        int[] tall = new int[many];
        boolean[] fills = new boolean[many];
        for (int w = 0; w < many; w++) {
            double size = Math.sqrt(from[w + 1] - from[w]), most = ALIKE * size, mean = 0;
            int low = in.sz, high = -1;
            for (int e = from[w]; e < from[w + 1]; e++) {
                int i = cell[all[e]], a = wide[0][i], b = wide[1][i], c = wide[2][i];
                low = Math.min(low, i % in.sz);
                high = Math.max(high, i % in.sz);
                fills[w] |= Math.min(a, Math.min(b, c)) <= ALIKE * size;
                // along the way, and into what leads aside, it is not asked how far
                mean += Math.min(most, Math.min(a, Math.min(b, c))) * Math.min(most, Math.max(Math.min(a, b), Math.min(Math.max(a, b), c))) / (size * size);
            }
            tall[w] = high - low + 1;
            wall[w] = Math.max(size, Math.sqrt(mean));
        }
        for (int w = many - 1; w >= 0; w--) {
            down[w] = .5f;
            for (int e = from[w]; e < from[w + 1]; e++) for (int q = 0; q < 6; q++) { int m = next(cell[all[e]], q); if (edge(cell[all[e]], at)) down[w] = FREE; else if (m >= 0 && piece[m] >= 0 && step[m] > step[all[e]] && fills[w] && fills[piece[m]] && alike(w, piece[m], from)) down[w] = Math.max(down[w], middle[piece[m]] - middle[w] + down[piece[m]]); }
        }
        for (int w = 0; w < many; w++) {
            up[w] = Math.max(.5f, up[w]);
            for (int e = from[w]; e < from[w + 1]; e++) for (int q = 0; q < 6; q++) { int m = next(cell[all[e]], q); if (m >= 0 && piece[m] >= 0 && step[m] > step[all[e]] && fills[w] && fills[piece[m]] && alike(w, piece[m], from)) up[piece[m]] = Math.max(up[piece[m]], middle[piece[m]] - middle[w] + up[w]); }
        }
        counts = new float[n];
        // strength that has come, and summed by it: R³, width of the way, way, seconds, where it goes; and the most any piece before it had
        double[] has = new double[many], cube = new double[many], width = new double[many], far = new double[many], secs = new double[many], before = new double[many], area = new double[many];
        // where the strength in each block goes
        float[] to = heads = new float[3 * n];
        double[] parts = new double[n];
        int[] seen = new int[n];
        peak = new float[n];
        late = new float[n];
        time = new float[n];
        double[] own = own(), pulls = new double[1024];
        for (int w = 0; w < many; w++) {
            int size = from[w + 1] - from[w];
            double mean = 0, narrow = 0, path = !fills[w] ? 0 : longer((up[w] + down[w]) / wall[w]);
            for (int e = from[w]; e < from[w + 1]; e++) {
                int k = all[e], i = cell[k];
                mean += way[k] / size;
                narrow += sides(i, way[k]) / (double) size;
                counts[k] = (float) Math.max(path, gap(i, way[k]));
                if (k >= first) continue;
                begin(i, way[k], own, own == null ? 0 : Math.max(own[5], own[0] < 2 ? 0 : longer((down[w] + way[k]) / Math.sqrt(own[1] * own[2]))), w, has, cube, width, far, secs, to, 3 * k, at);
                parts[k] += Math.min(1, in.peak[i] / in.open[i]);
            }
            if (has[w] <= 0) continue;
            double r3 = cube[w] / has[w], f = width[w] / has[w], s = far[w] / has[w], t = secs[w] / has[w], d, ds = Math.max(0, mean - s);
            // the width of the way grows by the sides that are free; what the piece grows by with it is no sharing out, it is in R already
            double free = 2 - narrow, wide = f * Math.pow(mean / s, free), grown = area[w] > 0 ? Math.max(1, Math.min(wide / f, tall[w] / (area[w] / has[w]))) : 1;
            for (int e = from[w]; e < from[w + 1]; e++) parts[all[e]] *= grown;
            has[w] *= grown;
            d = Math.min(1, has[w] / size);
            // a pocket is as its mouth is
            double pocket = 1 - Math.min(1, leads[w] / Math.sqrt(size));
            d = Math.max(d, pocket * before[w]);
            // a side that is shut keeps the front fuller
            double air = Math.pow(SHUT, Math.max(0, narrow - 1));
            r3 += 1.5 * (f + wide) * ds * air;
            double ball = Math.max(.5, Math.cbrt(r3)), p = wave.peak(ball) * Math.sqrt(d), im = wave.impulse(ball) * Math.sqrt(d) * Math.max(1, mean / ball);
            t += ds / Shock.front(p);
            double wind = 2 * Shock.dynamic(p), even = 1 / Math.sqrt(size), pool = 0, sum = 0;
            int opens = 0;
            boolean alive = false;
            for (int e = from[w]; e < from[w + 1]; e++) {
                int k = all[e], i = cell[k];
                place(i, at);
                double r = Math.max(.5, away(at[0], at[1], at[2]));
                double mine = Math.sqrt(Math.min(1, even * d + (1 - even) * parts[k]) / d);
                peak[k] = (float) (mine * p / wave.peak(r));
                late[k] = (float) (mine * im / wave.impulse(r));
                time[k] = (float) (t + (way[k] - mean) / Shock.front(p));
                if (!alive) for (int q = 0; q < 6; q++) alive |= on(k, q, step, piece) && leads[piece[next(i, q)]] > 0;
            }
            if (p < FAINT) continue;
            // each block gives on what it has; what meets a wall, and what the waves across the way have made even, is the whole piece's to give
            double[] gives = new double[size];
            if (pulls.length < 6 * size) pulls = new double[12 * size];
            for (int e = from[w]; e < from[w + 1]; e++) {
                int k = all[e];
                for (int q = 0; q < 6; q++) {
                    int side = 6 * (e - from[w]) + q;
                    pulls[side] = -1;
                    if (!on(k, q, step, piece)) continue;
                    int m = next(cell[k], q);
                    gives[e - from[w]] += pulls[side] = pull(k, m, q, p, wind, to, piece, from, leads, alive);
                    if (seen[m] != w + 1 && (!alive || leads[piece[m]] > 0)) { seen[m] = w + 1; opens++; }
                    before[piece[m]] = Math.max(before[piece[m]], d);
                }
                sum += gives[e - from[w]];
                pool += parts[k] * (gives[e - from[w]] > 0 ? even : 1);
            }
            if (sum <= 0) continue;
            // through a hole in a wall goes what comes to it and as much again, for the wall throws it back
            double hole = Math.min(1, 2. * opens / size) * Math.min(1, size / has[w]);
            for (int e = from[w]; e < from[w + 1]; e++) {
                int k = all[e];
                double mine = gives[e - from[w]];
                for (int q = 0; q < 6; q++) {
                    double g = pulls[6 * (e - from[w]) + q];
                    if (g < 0) continue;
                    int m = next(cell[k], q), o = piece[m];
                    // a pocket on a way that goes on gets nothing to carry, but must know how the front is that fills it
                    double goes = Math.max(1e-9 * d, g <= 0 ? 0 : hole * (pool * g / sum + (1 - even) * parts[k] * g / mine));
                    parts[m] += goes;
                    has[o] += goes;
                    area[o] += goes * tall[w];
                    cube[o] += goes * r3;
                    width[o] += goes * wide;
                    far[o] += goes * mean;
                    secs[o] += goes * t;
                    for (int a = 0; a < 3; a++) to[3 * m + a] += (float) (goes * D[q][a]);
                }
            }
        }
    }

    /** How wholly a place so many widths long is a way: 0, a room, to 1. */
    private static double longer(double widths) { return Math.clamp(widths - ROOM, 0, 1); }

    /** Whether what was looked at ends here. */
    private boolean edge(int i, int[] at) {
        place(i, at);
        return at[0] == in.x0 || at[0] == in.x1 || at[1] == in.y0 || at[1] == in.y1 || at[2] == in.z0 || at[2] == in.z1;
    }

    private static boolean alike(int a, int b, int[] from) {
        double q = (from[b + 1] - from[b]) / (double) (from[a + 1] - from[a]);
        return q <= ALIKE && q * ALIKE >= 1;
    }

    /** The same of a street, shut in on two sides alone under the open sky: its line against the gap. Between a floor and a ceiling alone it is a room. */
    private double gap(int i, double s) {
        int a = wide[0][i], c = wide[2][i];
        place(i, spot);
        // a room that has just lost its roof is no street
        boolean sky = wide[1][i] == FREE && in.of.land.top(in.of.ox + spot[0], in.of.oz + spot[2]) < in.of.oy + spot[1];
        if (!sky) return 0;
        int n = shut(i, s);
        return n == 0 ? crossing(i, s) > 0 ? 1 : 0 : n > 1 ? 0 : longer(Math.max(a, c) / (double) Math.min(a, c));
    }

    /** Whether a block gives on to the next on that side. */
    private boolean on(int k, int q, int[] step, int[] piece) {
        int m = next(cell[k], q);
        return m >= 0 && piece[m] >= 0 && step[m] > step[k] && way[m] > way[k];
    }

    /** How strongly the front goes over from one block to the next: pressure to all sides, the wind behind it its own way; not into a pocket, if there is anything else. */
    private double pull(int k, int m, int q, double p, double wind, float[] to, int[] piece, int[] from, double[] leads, boolean alive) {
        double x = to[3 * k], y = to[3 * k + 1], z = to[3 * k + 2], l = x * x + y * y + z * z, on = Math.max(0, x * D[q][0] + y * D[q][1] + z * D[q][2]);
        int o = piece[m];
        return (way[m] - way[k]) * (p + (l > 0 ? wind * on * on / l : 0)) * (alive ? Math.min(1, leads[o] / Math.sqrt(from[o + 1] - from[o])) : 1);
    }

    /** Blocks gone from the first narrow ones, one side at a time: across any straight way each row of blocks has one of a step, so a step's blocks are the section of the way. */
    private int[] steps() {
        int[] step = new int[n], now = new int[n], then = new int[n];
        Arrays.fill(step, Integer.MAX_VALUE);
        int low = Integer.MAX_VALUE, high = 0;
        for (int k = 0; k < first; k++) { low = Math.min(low, (int) (way[k] + .5)); high = Math.max(high, (int) (way[k] + .5)); }
        int many = 0;
        for (int g = low; g <= high || many > 0; g++) {
            int next = 0;
            if (g <= high) for (int k = 0; k < first; k++) if ((int) (way[k] + .5) == g && step[k] > g) { step[k] = g; now[many++] = k; }
            for (int h = 0; h < many; h++) for (int q = 0; q < 6; q++) {
                int m = next(cell[now[h]], q);
                if (m >= 0 && step[m] == Integer.MAX_VALUE) { step[m] = g + 1; then[next++] = m; }
            }
            int[] t = now; now = then; then = t;
            many = next;
        }
        return step;
    }

    /** What goes together with a block: beside it, or across an edge with air on both its sides. */
    private int touching(int k, int[] step, int[] piece, int mine, int[] all, int put) {
        int i = cell[k];
        for (int a = 0; a < 6; a++) {
            int m = next(i, a);
            if (m >= 0 && step[m] == step[k] && piece[m] < 0) { piece[m] = mine; all[put++] = m; }
            if (m < 0) continue;
            for (int b = a / 2 * 2 + 2; b < 6; b++) {
                int o = next(i, b), c = next(cell[m], b);
                if (o >= 0 && c >= 0 && step[c] == step[k] && piece[c] < 0) { piece[c] = mine; all[put++] = c; }
            }
        }
        return put;
    }

    /** Whose number is beside a block, or -1. */
    private int next(int i, int q) {
        return near[6 * (number[i] - 1) + q];
    }

    /** All of them, once all blocks have their numbers. */
    private void neighbours() {
        near = new int[6 * n];
        int[] s = {stride[0], -stride[0], stride[1], -stride[1], stride[2], -stride[2]};
        for (int k = 0; k < n; k++) {
            place(cell[k], spot);
            for (int q = 0; q < 6; q++) near[6 * k + q] = in.in(spot[0] + D[q][0], spot[1] + D[q][1], spot[2] + D[q][2]) ? number[cell[k] + s[q]] - 1 : -1;
        }
    }
    private int[] near;

    private final int[] spot = new int[3];

    /** What the open front brings to the first narrow block of a way: to its near face as in the open. */
    private void begin(int i, double s, double[] own, double whole, int w, double[] has, double[] cube, double[] width, double[] far, double[] secs, float[] to, int u, int[] at) {
        place(i, at);
        double d = Math.min(1, in.peak[i] / in.open[i]), r = Math.max(.5, s);
        int most = Math.max(Math.abs(at[0]), Math.max(Math.abs(at[1]), Math.abs(at[2])));
        double face = s * (most - .5) / Math.max(1, most), f = face * face, r3 = face * face * face;
        if (own != null) {
            double c = own[0], as, by;
            if (c == 2) {
                as = own[1] * own[2] * ((face < own[3] ? 1 : 0) + (face < own[4] ? 1 : 0)) / (4 * Math.PI);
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
        secs[w] += d * in.of.arrives(face);
        to[u] += (float) (d * at[0] / r);
        to[u + 1] += (float) (d * at[1] / r);
        to[u + 2] += (float) (d * at[2] / r);
    }

    /** The charge's own place, if it is a way: shut sides, width, height, its two arms, how wholly it is one. */
    private double[] own() {
        if (!in.in(0, 0, 0) || roof < 0) return null;
        int o = in.index(0, 0, 0);
        int[] w = {wide[0][o], wide[1][o], wide[2][o]}, by = {0, 1, 2};
        for (int a = 0; a < 2; a++) for (int b = a + 1; b < 3; b++) if (w[by[b]] < w[by[a]]) { int t = by[a]; by[a] = by[b]; by[b] = t; }
        double a = w[by[0]], b = w[by[1]], l = w[by[2]];
        if (a <= 0 || a >= FREE) return null;
        double two = b >= FREE ? 0 : longer(l / b), one = longer(b / a);
        double[] arm = new double[2];
        for (int k = 0; k < 2; k++) {
            int s = stride[by[2]] * (k == 0 ? 1 : -1), c = k == 0 ? (by[2] == 0 ? in.x1 : by[2] == 1 ? roof : in.z1) : -(by[2] == 0 ? in.x0 : by[2] == 1 ? in.y0 : in.z0), m = 1;
            while (m <= c && air(o + m * s)) m++;
            arm[k] = m > c ? 1e9 : m - .5;
        }
        return one <= 0 ? b >= FREE ? null : new double[]{2, a, b, arm[0], arm[1], two} : new double[]{1, a, b, arm[0], arm[1], one};
    }

    /** In a room the front is the open one; between a room and a way, between the two. */
    private void blend() {
        for (int k = 0; k < n; k++) {
            int i = cell[k];
            float p = in.peak[i] > 0 ? OneFront.root(in.peak[i] / in.open[i], false) : 0, l = in.late[i] > 0 ? OneFront.root(in.late[i] / in.open[i], true) : 0, c = counts[k];
            if (peak[k] <= p || c <= 0) { peak[k] = late[k] = 0; continue; }
            peak[k] = p + c * (peak[k] - p);
            late[k] = l + c * Math.max(0, late[k] - l);
        }
        counts = null;
    }

    /** What stands along a way is asked once more where the front is stronger there than in the open. */
    private void strike(OneFront.Out out) {
        if (out == null) return;
        int[] put = new int[3];
        boolean[] gone = null;
        for (int k = 0; k < n; k++) {
            int i = cell[k];
            place(i, put);
            double r = Math.max(.5, away(put[0], put[1], put[2]));
            if (peak[k] <= OneFront.root(in.peak[i] / in.open[i], false)) continue;
            for (int[] d : D) {
                int x = put[0] + d[0], y = put[1] + d[1], z = put[2] + d[2];
                if (!in.in(x, y, z)) continue;
                int o = in.index(x, y, z);
                if (air(o)) continue;
                if (gone != null && gone[o]) continue;
                OneFront of = in.of;
                if (!Break.breaks(Break.ask(of.land, of.ox + x, of.oy + y, of.oz + z, peak[k] * wave.peak(r), late[k] * wave.impulse(r), d[0], d[1], d[2]))) continue;
                if (gone == null) gone = new boolean[in.open.length];
                gone[o] = true;
                out.gone(of.ox + x, of.oy + y, of.oz + z, (float) way[k]);
            }
        }
    }

    private int at(int x, int y, int z) {
        return in.in(x, y, z) ? number[in.index(x, y, z)] - 1 : -1;
    }

    /** Share of the open wave at a place from the charge; 0 where no narrow way leads. */
    float share(int x, int y, int z, boolean impulse) {
        int k = at(x, y, z);
        return k < 0 ? 0 : impulse ? late[k] : peak[k];
    }

    /** How squarely the front meets a face that looks to a side: cosine of the angle between where it goes and where the face stands; for the places {@link #seconds} knows. */
    double onto(int x, int y, int z, int ax, int ay, int az) {
        int k = 3 * at(x, y, z);
        double u = heads[k], v = heads[k + 1], w = heads[k + 2], l = Math.sqrt(u * u + v * v + w * w);
        return l > 0 ? (u * ax + v * ay + w * az) / l : 0;
    }

    /** Seconds on its way; less than nothing where no narrow way leads. */
    float seconds(int x, int y, int z) {
        int k = at(x, y, z);
        return k < 0 || peak[k] <= 0 ? -1 : time[k];
    }
}
