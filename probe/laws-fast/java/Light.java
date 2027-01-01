package ua.zentix.destruction.law;

import java.util.*;

/**
 * The law of {@link Quick} in its cheapest form. A joint carries its force along and adds what each step stretches it ({@code force += stiffness x speed x step}), where Quick works it anew out of the places of both ends: the
 * same sum, but one look at the neighbours instead of two. Numbers of 32 bits in flat arrays, eight at once by plain loops; joints past a limit and joints that only lie go one by one. In Java such sums are the same on
 * every machine. What differs from Quick is rounding alone; {@link Same2} holds that against what turning the house does.
 */
final class Light {
    static final int X = 0, Z = 1, Y = 2;
    static final int[][] WAY = {{0, 1, 2}, {2, 0, 1}, {1, 2, 0}};
    final Solid s;
    final int n;
    final double dt;
    final float step, keep, ring;
    /** Cells: first the earth under each block of the lowest row, then the blocks that stand, one that is none at the end. */
    int cells, ground;
    final int[] cell, under;
    final float[][] q = new float[6][], v = new float[6][], load = new float[3][], outer = new float[3][];
    float[] h, h6;
    /** By way, in its own axes (along, two across): stiffness times step along, across, in twist, in bending; what it bears, N: pull, crush, shear; what a moment counts for. */
    final float[][][] k = new float[3][4][], most = new float[3][4][];
    final float[][][] o = new float[3][6][], w = new float[3][6][];
    final int[][] joint = new int[3][], far = new int[3][], near = new int[3][];
    final boolean[] here, on, parted;
    final byte[] way;
    /** Joints that only lie: number, and what has slid, turned and been crushed for good, N and N m. */
    int[] lying = new int[64];
    float[][] gone = new float[64][];
    int lies;
    final int[] odd;
    final float[][] oddO;
    final List<Integer> fell = new ArrayList<>();
    long steps, singles, worked;
    double time, last;
    boolean gave, apart = true, pressed;
    int left;

    Light(Quick d) { this(d, d.dt); }

    /** With a step of its own; what rings is damped as before. */
    Light(Quick d, double dt) {
        s = d.s;
        Grid g = s.g;
        n = d.n;
        this.dt = dt;
        step = (float) dt;
        keep = (float) (1 - d.alpha * dt);
        ring = (float) (d.beta / dt);
        here = s.here.clone();
        on = s.on;
        int m = s.inertia, t = 0;
        parted = new boolean[m];
        way = new byte[m];
        int[] x = new int[m];
        for (int e = 0; e < m; e++) {
            int j = g.b[e];
            float ax = g.nx[e], ay = g.ny[e], az = g.nz[e];
            way[e] = (byte) (ax == 1 && ay == 0 && az == 0 && j >= 0 ? X : az == 1 && ax == 0 && ay == 0 && j >= 0 ? Z : ay == 1 && ax == 0 && az == 0 && j >= 0 ? Y : ay == -1 && j < 0 && e < s.faces ? 3 : -1);
            if (way[e] < 0) x[t++] = e;
        }
        odd = Arrays.copyOf(x, t);
        oddO = new float[t][6];
        double[] f = new double[6];
        for (int e = 0; e < t; e++) { if (!on[odd[e]]) continue; g.joint(odd[e], s.q, f); for (int c = 0; c < 6; c++) oddO[e][c] = (float) f[c]; }
        cell = new int[n];
        under = new int[n];
        for (int i = 0; i < n; i++) if (here[i]) left++;
        lay();
        for (int i = 0; i < n; i++) if (here[i]) { int c = cell[i]; for (int e = 0; e < 6; e++) q[e][c] = (float) s.q[6 * i + e]; }
        for (int e = 0; e < m; e++) if (on[e] && way[e] >= 0) {
            g.joint(e, s.q, f);
            int y = Math.min(way[e], 2), c = at(e), sign = way[e] == 3 ? -1 : 1;
            for (int a = 0; a < 3; a++) { o[y][a][c] = (float) (sign * f[WAY[y][a]]); o[y][3 + a][c] = (float) (sign * f[3 + WAY[y][a]]); }
        }
    }

    private int at(int e) { return way[e] == 3 ? under[s.g.a[e]] : cell[s.g.a[e]]; }
    private int end(int e) { return way[e] == 3 ? cell[s.g.a[e]] : cell[s.g.b[e]]; }

    private void lay() {
        int c = 0;
        Arrays.fill(cell, -1);
        Arrays.fill(under, -1);
        for (int i = 0; i < n && s.y[i] == 0; i++) if (here[i]) under[i] = c++;
        ground = c;
        for (int i = 0; i < n; i++) if (here[i]) cell[i] = c++;
        cells = c + 1;
        for (int e = 0; e < 6; e++) { q[e] = new float[cells]; v[e] = new float[cells]; }
        for (int e = 0; e < 3; e++) { load[e] = new float[cells]; outer[e] = new float[cells]; }
        h = new float[cells];
        b0 = new float[cells]; b1 = new float[cells]; b2 = new float[cells]; b3 = new float[cells]; b4 = new float[cells]; b5 = new float[cells]; past = new float[cells];
        for (int e = 0; e < 3; e++) { force[e] = new float[cells]; turn[e] = new float[cells]; }
        h6 = new float[cells];
        for (int i = 0; i < n; i++) if (here[i]) { c = cell[i]; h[c] = (float) (dt / s.mass[i]); h6[c] = (float) (6 * dt / s.mass[i]); for (int e = 0; e < 3; e++) load[e][c] = (float) s.f[6 * i + e]; }
        for (int y = 0; y < 3; y++) {
            joint[y] = new int[cells]; far[y] = new int[cells]; near[y] = new int[cells];
            Arrays.fill(joint[y], -1); Arrays.fill(far[y], cells - 1); Arrays.fill(near[y], cells - 1);
            for (int e = 0; e < 4; e++) { k[y][e] = new float[cells]; most[y][e] = new float[cells]; if (e < 3) Arrays.fill(most[y][e], 1e30f); }
            for (int e = 0; e < 6; e++) { w[y][e] = new float[cells]; o[y][e] = new float[cells]; }
        }
        for (int e = 0; e < s.inertia; e++) {
            if (!on[e] || way[e] < 0) continue;
            int y = Math.min(way[e], 2), a = at(e), b = end(e);
            joint[y][a] = e;
            far[y][a] = b;
            near[y][b] = a;
            double[] l = s.limits(e);
            // a little less than it bears: who is near it is looked at by itself
            for (int p = 0; p < 3; p++) most[y][p][a] = (float) (l[p] * l[3] * .9999);
            most[y][3][a] = (float) (l[3] / l[4]);
            set(e);
        }
        for (int y = 0; y < 3; y++) {
            runsFar[y] = runs(far[y], cells);
            runsNear[y] = runs(near[y], cells);
            int[] x = new int[cells];
            int t = 0;
            for (int i = 0; i < cells; i++) if (near[y][i] == cells - 1) x[t++] = i;
            none[y] = Arrays.copyOf(x, t);
        }
    }

    private void squeeze() {
        if (left > .8 * (cells - 1 - ground) || left == 0) return;
        int[] was = cell.clone(), earth = under.clone();
        float[][] q0 = q.clone(), v0 = v.clone(), u0 = outer.clone(), l0 = load.clone();
        float[][][] o0 = {o[0].clone(), o[1].clone(), o[2].clone()};
        lay();
        for (int i = 0; i < n; i++) if (here[i]) {
            int a = was[i], b = cell[i];
            for (int e = 0; e < 6; e++) { q[e][b] = q0[e][a]; v[e][b] = v0[e][a]; for (int y = 0; y < 3; y++) o[y][e][b] = o0[y][e][a]; }
            for (int e = 0; e < 3; e++) { outer[e][b] = u0[e][a]; load[e][b] = l0[e][a]; }
            if (under[i] >= 0) for (int e = 0; e < 6; e++) o[2][e][under[i]] = o0[2][e][earth[i]];
        }
    }

    private void set(int e) {
        int y = way[e];
        if (y < 0) return;
        int c = at(e);
        if (c < 0) return;
        y = Math.min(y, 2);
        Grid g = s.g;
        // one that has parted goes on counting how its faces have moved; what of that is a force lie() says
        boolean whole = on[e];
        if (parted[e]) for (int p = 0; p < 3; p++) most[y][p][c] = 1e30f;
        k[y][0][c] = whole ? g.kn[e] * step : 0;
        k[y][1][c] = whole ? g.ks[e] * step : 0;
        k[y][2][c] = whole ? g.kt[e] * step : 0;
        k[y][3][c] = whole ? g.kb[e] * step : 0;
    }

    private float[] b0, b1, b2, b3, b4, b5, past;
    private final float[][] force = new float[3][], turn = new float[3][];

    // Plain loops over whole arrays with one index: what the compiler turns into eight at once. Another index in one of them, and it does not.

    /** By way, for the far ends and for the joints that come from below: runs of cells whose neighbours lie in a row too (from, how many, where), and cells that have none. */
    private final int[][] runsFar = new int[3][], runsNear = new int[3][], none = new int[3][];

    int[] runs() { int[] r = new int[6]; for (int y = 0; y < 3; y++) { r[y] = runsFar[y].length / 3; r[3 + y] = runsNear[y].length / 3; } return r; }

    /** Cells without a neighbour take whatever fits the run: their stiffness is nought, or they are set to nought after. */
    private static int[] runs(int[] of, int cells) {
        int[] r = new int[96];
        int t = 0, from = 0, shift = Integer.MIN_VALUE;
        for (int i = 0; i <= cells; i++) {
            if (i < cells && (of[i] == cells - 1 || of[i] - i == shift) && (shift == Integer.MIN_VALUE || i + shift < cells && i + shift >= 0)) continue;
            if (i < cells && shift == Integer.MIN_VALUE && from + of[i] - i >= 0) { shift = of[i] - i; continue; }
            if (t + 3 > r.length) r = Arrays.copyOf(r, 2 * r.length);
            if (shift == Integer.MIN_VALUE) shift = 0;
            r[t++] = from;
            r[t++] = i - from;
            r[t++] = from + shift;
            from = i;
            shift = i < cells && of[i] != cells - 1 ? of[i] - i : Integer.MIN_VALUE;
        }
        return Arrays.copyOf(r, t);
    }

    private static void fetch(int[] runs, float[] x, float[] to) {
        for (int r = 0; r < runs.length; r += 3) {
            int a = runs[r], n = runs[r + 1], b = runs[r + 2];
            if (n >= 8) System.arraycopy(x, b, to, a, n);
            else for (int i = 0; i < n; i++) to[a + i] = x[b + i];
        }
    }

    private void others(boolean next, int y, float[] x0, float[] x1, float[] x2, float[] x3, float[] x4, float[] x5) {
        int[] r = next ? runsFar[y] : runsNear[y];
        fetch(r, x0, b0); fetch(r, x1, b1); fetch(r, x2, b2); fetch(r, x3, b3); fetch(r, x4, b4); fetch(r, x5, b5);
        if (!next) for (int i : none[y]) b0[i] = b1[i] = b2[i] = b3[i] = b4[i] = b5[i] = 0;
    }

    private static void along(int len, float ring, float[] k, float[] a, float[] b, float[] o, float[] w) {
        for (int i = 0; i < len; i++) { float e = k[i] * (b[i] - a[i]), t = o[i] + e; o[i] = t; w[i] = t + ring * e; }
    }

    private static void across(int len, float half, float ring, float[] k, float[] a, float[] ta, float[] b, float[] tb, float[] o, float[] w) {
        for (int i = 0; i < len; i++) b[i] = b[i] - a[i] - half * (tb[i] + ta[i]);
        for (int i = 0; i < len; i++) { float e = k[i] * b[i], t = o[i] + e; o[i] = t; w[i] = t + ring * e; }
    }

    private static void bends(int len, float[] o, float[] m, float[] n, float[] by, float[] pull, float[] crush, float[] past) {
        for (int i = 0; i < len; i++) past[i] = (Math.abs(m[i]) + Math.abs(n[i])) * by[i];
        for (int i = 0; i < len; i++) past[i] = Math.max(past[i] + o[i] - pull[i], past[i] - o[i] - crush[i]);
    }

    private static void shears(int len, float[] o, float[] m, float[] n, float[] t, float[] by, float[] holds, float[] past) {
        for (int i = 0; i < len; i++) past[i] = Math.max(past[i], Math.abs(m[i]) + Math.abs(n[i]) + Math.abs(t[i]) * by[i] * .8f - holds[i] + .5999f * Math.min(0, o[i]));
    }

    private void joints() {
        int len = cells;
        for (int y = 0; y < 3; y++) {
            int p0 = WAY[y][0], p1 = WAY[y][1], p2 = WAY[y][2];
            others(true, y, v[p0], v[p1], v[p2], v[3 + p0], v[3 + p1], v[3 + p2]);
            float[][] o = this.o[y], w = this.w[y], k = this.k[y], m = most[y];
            along(len, ring, k[0], v[p0], b0, o[0], w[0]);
            across(len, .5f, ring, k[1], v[p1], v[3 + p2], b1, b5, o[1], w[1]);
            across(len, -.5f, ring, k[1], v[p2], v[3 + p1], b2, b4, o[2], w[2]);
            along(len, ring, k[2], v[3 + p0], b3, o[3], w[3]);
            along(len, ring, k[3], v[3 + p1], b4, o[4], w[4]);
            along(len, ring, k[3], v[3 + p2], b5, o[5], w[5]);
            bends(len, o[0], o[4], o[5], m[3], m[0], m[1], past);
            shears(len, o[0], o[1], o[2], o[3], m[3], m[2], past);
            for (int i = 0; i < len; i++) if (past[i] > 0) past(y, i);
        }
        for (int t = 0; t < lies; t++) lie(t);
    }

    /** One joint past its limit, as {@link Quick#give}: it bears no more than its limit and is as stiff as that leaves it at this stretch. */
    private void past(int y, int c) {
        int e = joint[y][c];
        if (e < 0 || parted[e] || !on[e]) return;
        singles++;
        float[][] o = this.o[y], w = this.w[y];
        double kn = 1, kv = 1, kb = 1, p = o[0][c];
        double[] r = ratios(e, p, o[1][c], o[2][c], o[3][c], Math.abs(o[4][c]) + Math.abs(o[5][c]));
        if (r[0] <= 1 && r[1] <= 1 && r[2] <= 1) return;
        if (r[0] > 1) { if (p > 0) kn = r[0]; kb = Math.max(1, p > 0 ? r[0] : r[3]); }
        if (r[1] > 1) { kn = Math.max(kn, r[1]); kb = Math.max(kb, r[1]); }
        if (r[2] > 1) kv = r[2];
        if (kn == 1 && kv == 1 && kb == 1) return;
        double[] by = {kn, kv, kv, kv, kb, kb};
        // what rings in it is softened with it
        for (int i = 0; i < 6; i++) { float was = w[i][c] - o[i][c]; o[i][c] = (float) (o[i][c] / by[i]); w[i][c] = o[i][c] + (float) (was / by[i]); }
        s.soften(e, kn, kv, kb);
        gave = true;
        if (!on[e]) part(e, y, c);
        set(e);
    }

    private final double[] ratio = new double[4];
    private double[] ratios(int e, double p, double v1, double v2, double t, double bent) {
        double[] h = s.limits(e);
        double area = h[3], lever = h[4], b = lever == 0 ? 0 : bent / lever, a = p / area, pressed = Math.max(0, -a);
        ratio[0] = (b + a) / h[0];
        ratio[1] = (b - a) / h[1];
        ratio[2] = lever == 0 ? 0 : (Math.sqrt(v1 * v1 + v2 * v2) / area + Math.abs(t) / lever * .8) / (h[2] + Solid.RUB * pressed);
        ratio[3] = b / (h[0] + pressed);
        return ratio;
    }

    /** From here on its two faces only lie on each other, with the force they have if it presses. */
    private void part(int e, int y, int c) {
        s.whole(e);
        parted[e] = true;
        if (lies == lying.length) { lying = Arrays.copyOf(lying, 2 * lies); gone = Arrays.copyOf(gone, 2 * lies); }
        float[] now = new float[6];
        stretch(e, c, end(e), y, q, now);
        if (o[y][0][c] < 0) for (int i = 0; i < 6; i++) now[i] -= o[y][i][c];
        else {
            for (int i = 0; i < 6; i++) { o[y][i][c] = i == 1 || i == 2 ? 0 : now[i]; w[y][i][c] = 0; }
            now[0] = now[3] = now[4] = now[5] = 0;
        }
        gone[lies] = now;
        lying[lies++] = e;
    }

    /** How the ends of a whole joint have moved from each other, times its stiffness, in its own axes. */
    private void stretch(int e, int a, int b, int y, float[][] q, float[] to) {
        int p0 = WAY[y][0], p1 = WAY[y][1], p2 = WAY[y][2];
        Grid g = s.g;
        float kn = g.kn[e], ks = g.ks[e], kt = g.kt[e], kb = g.kb[e], au = q[3 + p1][a], av = q[3 + p2][a], bu = q[3 + p1][b], bv = q[3 + p2][b];
        to[0] = kn * (q[p0][b] - q[p0][a]);
        to[1] = ks * (q[p1][b] - q[p1][a] - .5f * (bv + av));
        to[2] = ks * (q[p2][b] - q[p2][a] + .5f * (bu + au));
        to[3] = kt * (q[3 + p0][b] - q[3 + p0][a]);
        to[4] = kb * (bu - au);
        to[5] = kb * (bv - av);
    }

    /** {@link Quick#lie}: pressing, rubbing, tipping; no pull. How far the faces have moved has been added up already, as a force less what has slid for good. */
    private void lie(int t) {
        int e = lying[t], y = Math.min(way[e], 2), c = at(e);
        if (!on[e]) return;
        singles++;
        float[][] w = this.w[y], o = this.o[y];
        float[] was = gone[t];
        Grid g = s.g;
        float p = o[0][c], u = o[1][c], v = o[2][c], su = u + was[1], sv = v + was[2], slips = (float) Quick.SLIPS * g.ks[e];
        if (p + was[0] > Quick.OPEN * g.kn[e] || su * su + sv * sv > slips * slips) {
            on[e] = false;
            s.soften(e, 1, 1, 1);
            set(e);
            gave = apart = true;
            for (int i = 0; i < 6; i++) w[i][c] = o[i][c] = 0;
            return;
        }
        if (p >= 0) { w[0][c] = w[1][c] = w[2][c] = w[3][c] = w[4][c] = w[5][c] = 0; return; }
        float n = o[3][c], a = o[4][c], b = o[5][c], press = Math.min(-p, most(e)), rub = (float) Solid.RUB * press;
        float slip = u * u + v * v, bent = a * a + b * b, kv = slip > rub * rub ? rub / (float) Math.sqrt(slip) : 1, kt = Math.abs(n) > .4f * rub ? .4f * rub / Math.abs(n) : 1, kb = bent > .25f * press * press ? .5f * press / (float) Math.sqrt(bent) : 1;
        float d0 = w[0][c] - p, d1 = w[1][c] - u, d2 = w[2][c] - v;
        was[0] += p + press;
        o[0][c] = -press;
        w[0][c] = -press + Math.min(press, d0);
        if (kv < 1) { o[1][c] = w[1][c] = kv * u; o[2][c] = w[2][c] = kv * v; was[1] += u - kv * u; was[2] += v - kv * v; }
        else { w[1][c] = u + d1; w[2][c] = v + d2; }
        o[3][c] = w[3][c] = kt * n;
        was[3] += n - kt * n;
        w[4][c] = kb * a;
        w[5][c] = kb * b;
    }

    private float most(int e) { double[] h = s.limits(e); return (float) (h[1] * h[3]); }

    private static void differ(int len, float[] w, float[] b, float[] to) { for (int i = 0; i < len; i++) to[i] += w[i] - b[i]; }
    private static void sum(int len, float[] w, float[] b) { for (int i = 0; i < len; i++) b[i] += w[i]; }
    private static void twists(int len, float[] u, float[] v, float[] tu, float[] tv, float[] to) { for (int i = 0; i < len; i++) to[i] += .5f * (tv[i] * v[i] + tu[i] * u[i]); }
    private static void tips(int len, float half, float[] p, float[] v, float[] tu, float[] to) { for (int i = 0; i < len; i++) to[i] += half * v[i] - .5f * (tu[i] * p[i]); }
    private static void speeds(int len, float keep, float[] h, float[] force, float[] v) { for (int i = 0; i < len; i++) v[i] = v[i] * keep + h[i] * force[i]; }
    private static void goes(int len, float step, float[] v, float[] q) { for (int i = 0; i < len; i++) q[i] += step * v[i]; }

    private void move() {
        int len = cells;
        for (int a = 0; a < 3; a++) {
            System.arraycopy(load[a], 0, force[a], 0, len);
            if (pressed) sum(len, outer[a], force[a]);
            Arrays.fill(turn[a], 0);
        }
        for (int y = 0; y < 3; y++) {
            float[][] w = this.w[y];
            int p0 = WAY[y][0], p1 = WAY[y][1], p2 = WAY[y][2];
            others(false, y, w[0], w[1], w[2], w[3], w[4], w[5]);
            differ(len, w[0], b0, force[p0]); differ(len, w[1], b1, force[p1]); differ(len, w[2], b2, force[p2]);
            differ(len, w[3], b3, turn[p0]); differ(len, w[4], b4, turn[p1]); differ(len, w[5], b5, turn[p2]);
            // both ends feel the force by an arm that has turned with the block, so weight over a leaning wall tips it
            sum(len, w[0], b0); sum(len, w[1], b1); sum(len, w[2], b2);
            twists(len, b1, b2, q[3 + p1], q[3 + p2], turn[p0]);
            tips(len, -.5f, b0, b2, q[3 + p1], turn[p1]);
            tips(len, .5f, b0, b1, q[3 + p2], turn[p2]);
        }
        // the earth has no h and stays
        for (int a = 0; a < 3; a++) { speeds(len, keep, h, force[a], v[a]); goes(len, step, v[a], q[a]); speeds(len, keep, h6, turn[a], v[3 + a]); goes(len, step, v[3 + a], q[3 + a]); }
    }

    private final double[] d6 = new double[6];
    private final double[] vi = new double[12];

    /** Joints by an edge, and holds: worked with the speeds before the step, given to the blocks after it. */
    private float[][] oddW;
    private void odds() {
        if (oddW == null) oddW = new float[odd.length][6];
        Grid g = s.g;
        for (int t = 0; t < odd.length; t++) {
            int e = odd[t];
            float[] w = oddW[t], o = oddO[t];
            if (!on[e]) { Arrays.fill(w, 0); continue; }
            moved(e, v, d6);
            double x = g.nx[e], y = g.ny[e], z = g.nz[e];
            if (!parted[e]) {
                for (int i = 0; i < 6; i++) o[i] += (float) (d6[i] * dt);
                if (e < s.faces && strained(e, o)) {
                    double p = o[0] * x + o[1] * y + o[2] * z, a = o[3] * x + o[4] * y + o[5] * z;
                    double vx = o[0] - p * x, vy = o[1] - p * y, vz = o[2] - p * z, bx = o[3] - a * x, by = o[4] - a * y, bz = o[5] - a * z;
                    double[] r = ratios(e, p, Math.sqrt(vx * vx + vy * vy + vz * vz), 0, a, Math.sqrt(bx * bx + by * by + bz * bz));
                    double kn = 1, kv = 1, kb = 1;
                    if (r[0] > 1) { if (p > 0) kn = r[0]; kb = Math.max(1, p > 0 ? r[0] : r[3]); }
                    if (r[1] > 1) { kn = Math.max(kn, r[1]); kb = Math.max(kb, r[1]); }
                    if (r[2] > 1) kv = r[2];
                    if (kn > 1 || kv > 1 || kb > 1) {
                        o[0] = (float) (p * x / kn + vx / kv); o[1] = (float) (p * y / kn + vy / kv); o[2] = (float) (p * z / kn + vz / kv);
                        o[3] = (float) (a * x / kv + bx / kb); o[4] = (float) (a * y / kv + by / kb); o[5] = (float) (a * z / kv + bz / kb);
                        s.soften(e, kn, kv, kb);
                        gave = true;
                        if (!on[e]) {
                            s.whole(e);
                            parted[e] = true;
                            double[] now = new double[6];
                            moved(e, q, now);
                            double f = o[0] * x + o[1] * y + o[2] * z;
                            if (f < 0) for (int i = 0; i < 6; i++) now[i] -= o[i];
                            else { double c = now[0] * x + now[1] * y + now[2] * z; now[0] -= c * x; now[1] -= c * y; now[2] -= c * z; now[3] = now[4] = now[5] = 0; Arrays.fill(o, 0); }
                            if (oddGone == null) oddGone = new double[odd.length][];
                            oddGone[t] = now;
                        }
                        moved(e, v, d6);
                    }
                }
                for (int i = 0; i < 6; i++) w[i] = (float) (o[i] + ring * step * d6[i]);
            } else oddLie(e, t, x, y, z, w);
        }
    }

    /** Whether it can be past a limit at all. */
    private boolean strained(int e, float[] o) {
        double[] h = s.limits(e);
        return (Math.abs(o[0]) + Math.abs(o[1]) + Math.abs(o[2])) / h[3] + (Math.abs(o[3]) + Math.abs(o[4]) + Math.abs(o[5])) / h[4] > Math.min(h[0], Math.min(h[1], h[2]));
    }

    private double[][] oddGone;
    private final double[] od = new double[6];
    private void oddLie(int e, int t, double x, double y, double z, float[] w) {
        Grid g = s.g;
        double[] o = od, d = d6, was = oddGone[t];
        moved(e, q, o);
        Arrays.fill(w, 0);
        double far = o[0] * x + o[1] * y + o[2] * z;
        if (far / g.kn[e] > Quick.OPEN || Quick.length(o[0] - far * x, o[1] - far * y, o[2] - far * z) / g.ks[e] > Quick.SLIPS) { on[e] = false; s.soften(e, 1, 1, 1); gave = apart = true; return; }
        for (int k = 0; k < 6; k++) o[k] -= was[k];
        double p = o[0] * x + o[1] * y + o[2] * z;
        if (p >= 0) return;
        double[] h = s.limits(e);
        double press = Math.min(-p, h[1] * h[3]), slip = Quick.length(o[0] - p * x, o[1] - p * y, o[2] - p * z), a = o[3] * x + o[4] * y + o[5] * z, bent = Quick.length(o[3] - a * x, o[4] - a * y, o[5] - a * z);
        double beta = ring * step, rub = Solid.RUB * press, kv = slip > rub ? rub / slip : 1, kt = Math.abs(a) > .4 * rub ? .4 * rub / Math.abs(a) : 1, kb = bent > .5 * press ? .5 * press / bent : 1, v = d[0] * x + d[1] * y + d[2] * z, back = Math.min(press, beta * v);
        for (int k = 0; k < 3; k++) {
            double q = k == 0 ? x : k == 1 ? y : z, f = -press * q + kv * (o[k] - p * q), b = kt * a * q + kb * (o[3 + k] - a * q);
            was[k] += o[k] - f;
            was[3 + k] += (1 - kt) * a * q;
            w[k] = (float) (f + back * q + (kv < 1 ? 0 : beta * (d[k] - v * q)));
            w[3 + k] = (float) b;
        }
    }

    private void moved(int e, float[][] q, double[] to) {
        Grid g = s.g;
        int i = cell[g.a[e]], j = g.b[e] < 0 ? -1 : cell[g.b[e]], o = 6 * e;
        double rx = g.arm[o], ry = g.arm[o + 1], rz = g.arm[o + 2], ax = q[3][i], ay = q[4][i], az = q[5][i];
        double dx = -(q[0][i] + ay * rz - az * ry), dy = -(q[1][i] + az * rx - ax * rz), dz = -(q[2][i] + ax * ry - ay * rx), tx = -ax, ty = -ay, tz = -az;
        if (j >= 0) {
            rx = g.arm[o + 3]; ry = g.arm[o + 4]; rz = g.arm[o + 5];
            ax = q[3][j]; ay = q[4][j]; az = q[5][j];
            dx += q[0][j] + ay * rz - az * ry; dy += q[1][j] + az * rx - ax * rz; dz += q[2][j] + ax * ry - ay * rx;
            tx += ax; ty += ay; tz += az;
        }
        g.spring(e, dx, dy, dz, tx, ty, tz, to);
    }

    private void oddsMove() {
        Grid g = s.g;
        for (int t = 0; t < odd.length; t++) {
            int e = odd[t];
            if (!on[e]) continue;
            float[] w = oddW[t];
            for (int side = 0; side < 2; side++) {
                int i = side == 0 ? g.a[e] : g.b[e], k = side == 0 ? 1 : -1, c, o = 6 * e + 3 * side;
                if (i < 0) continue;
                c = cell[i];
                double ax = g.arm[o], ay = g.arm[o + 1], az = g.arm[o + 2], ox = q[3][c], oy = q[4][c], oz = q[5][c];
                double rx = ax + (oy * az - oz * ay), ry = ay + (oz * ax - ox * az), rz = az + (ox * ay - oy * ax);
                double[] f = vi;
                f[0] = w[0]; f[1] = w[1]; f[2] = w[2];
                f[3] = 6 * (w[3] + (ry * w[2] - rz * w[1])); f[4] = 6 * (w[4] + (rz * w[0] - rx * w[2])); f[5] = 6 * (w[5] + (rx * w[1] - ry * w[0]));
                for (int a = 0; a < 6; a++) { float u = (float) (k * h[c] * f[a]); v[a][c] += u; q[a][c] += step * u; }
            }
        }
    }

    void step() {
        if (odd.length > 0) odds();
        joints();
        move();
        if (odd.length > 0) oddsMove();
        steps++;
        worked += cells;
        time += dt;
        if (gave) { last = time; gave = false; }
    }

    void take(int i) {
        if (!here[i]) return;
        Grid g = s.g;
        for (int a = g.first[i]; a < g.first[i + 1]; a++) {
            int e = g.adj[a];
            if (!on[e]) continue;
            on[e] = false;
            set(e);
            if (way[e] >= 0) { int y = Math.min(way[e], 2), c = at(e); for (int p = 0; p < 6; p++) o[y][p][c] = w[y][p][c] = 0; }
        }
        here[i] = false;
        s.here[i] = false;
        int c = cell[i];
        h[c] = h6[c] = 0;
        for (int e = 0; e < 6; e++) { q[e][c] = 0; v[e][c] = 0; }
        for (int e = 0; e < 3; e++) { load[e][c] = 0; outer[e][c] = 0; }
        left--;
        apart = true;
    }

    private boolean[] seen;
    private int[] stack;

    /** Lets go of what has no way to the ground; looked at only when something has come apart since. */
    int release() {
        if (!apart) return 0;
        if (seen == null) { seen = new boolean[n]; stack = new int[n]; }
        Grid g = s.g;
        Arrays.fill(seen, false);
        int t = 0;
        for (int e = 0; e < s.inertia; e++) if (on[e] && g.b[e] < 0 && !seen[g.a[e]]) { seen[g.a[e]] = true; stack[t++] = g.a[e]; }
        for (int k = 0; k < t; k++) for (int c = g.first[stack[k]]; c < g.first[stack[k] + 1]; c++) {
            int e = g.adj[c];
            if (!on[e] || g.b[e] < 0) continue;
            int j = g.a[e] == stack[k] ? g.b[e] : g.a[e];
            if (!seen[j]) { seen[j] = true; stack[t++] = j; }
        }
        int many = 0;
        for (int i = 0; i < n; i++) if (here[i] && !seen[i]) { take(i); fell.add(i); many++; }
        int m = 0;
        for (int k = 0; k < lies; k++) if (on[lying[k]]) { lying[m] = lying[k]; gone[m++] = gone[k]; }
        lies = m;
        apart = false;
        squeeze();
        return many;
    }

    void run(double quiet, double most) {
        double look = 0;
        while (time < most && time - last < quiet) {
            if (time >= look) { release(); look += 1 / 240.; }
            step();
        }
        release();
    }

    /** The known cases by Quick and by this. Strengths. */
    public static void main(String[] a) {
        // once without looking, so that the compiler has done its work
        for (int k = 0; k < 2; k++) for (Object[] o : Quick.all()) { Solid.strength = .4; Town t = (Town) o[1]; int[] c = (int[]) o[2]; List<int[]> at = Trial.blocks(t); if (at.size() > 1200) continue; Quick q = new Quick(t, at, .8); for (int[] b : Trial.blocks(t, c[0], c[1], c[2], c[3], c[4], c[5])) q.s.take(q.s.at(b[0], b[1], b[2])); new Light(q).run(.5, .5); }
        for (String x : a) for (Object[] o : Quick.all()) {
            Solid.strength = Double.parseDouble(x);
            Town t = (Town) o[1];
            int[] c = (int[]) o[2];
            List<int[]> at = Trial.blocks(t), take = Trial.blocks(t, c[0], c[1], c[2], c[3], c[4], c[5]);
            if (at.size() > 3000 && !Boolean.getBoolean("flats")) continue;
            Quick p = new Quick(t, at, .8), two = new Quick(t, at, .8);
            for (int[] b : take) { p.s.take(p.s.at(b[0], b[1], b[2])); two.s.take(two.s.at(b[0], b[1], b[2])); }
            Light f = new Light(two);
            double most = Double.parseDouble(System.getProperty("most", "3"));
            long z = System.nanoTime();
            p.run(.5, most);
            double slow = (System.nanoTime() - z) / 1e9;
            z = System.nanoTime();
            f.run(.5, most);
            double fast = (System.nanoTime() - z) / 1e9;
            Set<Integer> both = new HashSet<>(p.fell);
            both.retainAll(new HashSet<>(f.fell));
            System.out.printf(Locale.ROOT, "%-32s strength %.2f: lost %d and %d, %d of them the same; %.2f and %.2f s of play: %.2f s and %.2f s, %.1f times; %.1f and %.1f us a step; %d blocks, %d cells worked, single joints a step %.1f, %.0f ns a cell%n", o[0], Solid.strength, p.fell.size(), f.fell.size(), both.size(), p.time, f.time, slow, fast, slow / p.time / (fast / f.time), slow / p.steps * 1e6, fast / f.steps * 1e6, p.n, f.worked / f.steps, f.singles / (double) f.steps, fast * 1e9 / f.worked);
        }
    }
}
