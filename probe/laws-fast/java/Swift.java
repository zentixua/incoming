package ua.zentix.destruction.law;

import java.util.*;

/**
 * The very law of {@link Quick}, in the same order of sums, so the same to the last bit, but on flat arrays: every number of a block lies in an array of its own, block after block by height, x and z. What all joints do
 * alike goes eight or four at once by plain loops; the few that are past their limit or have parted go one by one, by the code of {@link Quick}. What has gone is squeezed out of the arrays.
 */
final class Swift {
    /** Joints along +x, +z, +y by the cell at their low end; the ground under a block of the lowest row is a cell of its own, which never moves. */
    static final int X = 0, Z = 1, Y = 2, L = 256;
    static final int[][] WAY = {{0, 1, 2}, {2, 0, 1}, {1, 2, 0}};
    final int n;
    final double dt, alpha, beta, keep;
    /** Cells at work: {@code ground} that are the earth, those of the lowest row up to {@code low}, all to {@code cells}; the last is none. */
    int cells, ground, low;
    /** Cell of a block, or -1; cell of the earth under it. */
    final int[] cell, under;
    final double[][] q = new double[6][], v = new double[6][], load = new double[3][], outer = new double[3][];
    /** By way: stiffness across, along less across, bending, twist less bending; limits pull, crush, shear; section, lever. */
    final double[][][] k = new double[3][4][], h = new double[3][5][], less = new double[3][2][];
    final double[][][] w = new double[3][6][];
    double[] mi;
    final boolean[] here;
    /** Of every joint by way and cell: its number in {@link Solid}, or -1. Where its far end lies; where the joint lies that comes from below. */
    final int[][] joint = new int[3][], far = new int[3][], near = new int[3][];
    final Solid s;
    final boolean[] on, parted;
    final double[][] gone;
    /** Joints that lie only, by number; and those that are no faces: edges and holds, always one by one. */
    int[] lying = new int[64];
    int lies;
    final int[] odd;
    final double[] oddW;
    final int[] oddAt;
    final int[] mixed;
    /** 0 to 2, 3: to the ground, -1: odd. */
    final byte[] wayOf;
    final List<Integer> fell = new ArrayList<>();
    long steps, singles, worked;
    double time, last;
    boolean gave, apart = true;
    int left;

    /** From a {@link Quick} that has just been made and has not moved. */
    Swift(Quick d) {
        s = d.s;
        Grid g = s.g;
        n = d.n;
        dt = d.dt;
        alpha = d.alpha;
        beta = d.beta;
        keep = 1 - alpha * dt;
        here = s.here.clone();
        int m = s.inertia;
        on = s.on;
        parted = new boolean[m];
        gone = new double[m][];
        wayOf = new byte[m];
        int[] o = new int[m];
        int t = 0;
        boolean[] mix = new boolean[n];
        for (int e = 0; e < m; e++) {
            int j = g.b[e];
            float ax = g.nx[e], ay = g.ny[e], az = g.nz[e];
            wayOf[e] = (byte) (ax == 1 && ay == 0 && az == 0 && j >= 0 ? X : az == 1 && ax == 0 && ay == 0 && j >= 0 ? Z : ay == 1 && ax == 0 && az == 0 && j >= 0 ? Y : ay == -1 && j < 0 && e < s.faces ? 3 : -1);
            if (wayOf[e] < 0) { o[t++] = e; mix[g.a[e]] = true; if (j >= 0) mix[j] = true; }
        }
        odd = Arrays.copyOf(o, t);
        oddAt = new int[m];
        for (int e = 0; e < t; e++) oddAt[odd[e]] = e;
        oddW = new double[6 * t];
        t = 0;
        int[] x = new int[n];
        for (int i = 0; i < n; i++) if (mix[i]) x[t++] = i;
        mixed = Arrays.copyOf(x, t);
        cell = new int[n];
        under = new int[n];
        for (int i = 0; i < n; i++) if (here[i]) left++;
        lay(s.q, null, s.f, 6);
    }

    /** Lays the blocks that stand into the arrays, in their order. */
    private void lay(double[] q0, double[] v0, double[] f0, int fs) {
        Grid g = s.g;
        int c = 0;
        Arrays.fill(cell, -1);
        Arrays.fill(under, -1);
        for (int i = 0; i < n && s.y[i] == 0; i++) if (here[i]) under[i] = c++;
        ground = c;
        for (int i = 0; i < n; i++) if (here[i]) { cell[i] = c++; if (s.y[i] == 0) low = c; }
        if (low < ground) low = ground;
        if (ground == 0) low = 0;
        cells = c + 1;
        for (int e = 0; e < 6; e++) { q[e] = new double[cells]; v[e] = new double[cells]; }
        for (int e = 0; e < 3; e++) { load[e] = new double[cells]; outer[e] = new double[cells]; }
        mi = new double[cells];
        for (int i = 0; i < n; i++) if (here[i]) {
            c = cell[i];
            mi[c] = 1 / s.mass[i];
            for (int e = 0; e < 6; e++) { q[e][c] = q0[6 * i + e]; if (v0 != null) v[e][c] = v0[6 * i + e]; }
            for (int e = 0; e < 3; e++) load[e][c] = f0[fs * i + e];
        }
        for (int y = 0; y < 3; y++) {
            joint[y] = new int[cells]; far[y] = new int[cells]; near[y] = new int[cells];
            Arrays.fill(joint[y], -1); Arrays.fill(far[y], cells - 1); Arrays.fill(near[y], cells - 1);
            for (int e = 0; e < 4; e++) k[y][e] = new double[cells];
            for (int e = 0; e < 5; e++) { h[y][e] = new double[cells]; Arrays.fill(h[y][e], e < 3 ? 1e300 : 1); }
            for (int e = 0; e < 2; e++) less[y][e] = new double[cells];
            for (int e = 0; e < 6; e++) w[y][e] = new double[cells];
        }
        for (int e = 0; e < s.inertia; e++) {
            if (!on[e] || wayOf[e] < 0) continue;
            int way = Math.min(wayOf[e], 2), a = at(e), b = wayOf[e] == 3 ? cell[g.a[e]] : cell[g.b[e]];
            joint[way][a] = e;
            far[way][a] = b;
            near[way][b] = a;
            double[] l = s.limits(e);
            for (int p = 0; p < 5; p++) h[way][p][a] = l[p];
            for (int p = 0; p < 2; p++) less[way][p][a] = l[3 + p] == 0 ? 0 : 1 / l[3 + p];
            set(e);
        }
    }

    /** The cell a joint is kept with. */
    private int at(int e) { return wayOf[e] == 3 ? under[s.g.a[e]] : cell[s.g.a[e]]; }

    /** When a fifth has gone. */
    private void squeeze() {
        if (left > .8 * (cells - 1 - ground) || left == 0) return;
        double[] q0 = new double[6 * n], v0 = new double[6 * n], f0 = new double[3 * n];
        double[][] out = outer.clone();
        int[] was = cell.clone();
        for (int i = 0; i < n; i++) if (here[i]) {
            int c = cell[i];
            for (int e = 0; e < 6; e++) { q0[6 * i + e] = q[e][c]; v0[6 * i + e] = v[e][c]; }
            for (int e = 0; e < 3; e++) f0[3 * i + e] = load[e][c];
        }
        lay(q0, v0, f0, 3);
        for (int i = 0; i < n; i++) if (here[i]) for (int e = 0; e < 3; e++) outer[e][cell[i]] = out[e][was[i]];
    }

    private void set(int e) {
        int y = wayOf[e];
        if (y < 0) return;
        int c = at(e);
        if (c < 0) return;
        y = Math.min(y, 2);
        Grid g = s.g;
        boolean whole = on[e] && !parted[e];
        k[y][0][c] = whole ? g.ks[e] : 0;
        k[y][1][c] = whole ? (double) g.kn[e] - (double) g.ks[e] : 0;
        k[y][2][c] = whole ? g.kb[e] : 0;
        k[y][3][c] = whole ? (double) g.kt[e] - (double) g.kb[e] : 0;
    }

    private final double[] a0 = new double[L], a1 = new double[L], a2 = new double[L], a3 = new double[L], a4 = new double[L], a5 = new double[L], b0 = new double[L], b1 = new double[L], b2 = new double[L], b3 = new double[L], b4 = new double[L], b5 = new double[L];
    private final double[] o0 = new double[L], o1 = new double[L], o2 = new double[L], o3 = new double[L], o4 = new double[L], o5 = new double[L], d0 = new double[L], d1 = new double[L], d2 = new double[L], d3 = new double[L], d4 = new double[L], d5 = new double[L];
    private final double[] c0 = new double[L], c1 = new double[L], c2 = new double[L], c3 = new double[L], past = new double[L];

    /** What the joints of one way do for a run of cells: how their ends have moved from each other, by the stiffness of each. */
    private void pull(double[][] q, int from, int len, int way, int[] p, double[] o0, double[] o1, double[] o2, double[] o3, double[] o4, double[] o5) {
        System.arraycopy(q[p[0]], from, a0, 0, len); System.arraycopy(q[p[1]], from, a1, 0, len); System.arraycopy(q[p[2]], from, a2, 0, len);
        System.arraycopy(q[3 + p[0]], from, a3, 0, len); System.arraycopy(q[3 + p[1]], from, a4, 0, len); System.arraycopy(q[3 + p[2]], from, a5, 0, len);
        if (way == Z) {
            // the next in z lies next; where there is none its stiffness is nought
            System.arraycopy(q[p[0]], from + 1, b0, 0, len); System.arraycopy(q[p[1]], from + 1, b1, 0, len); System.arraycopy(q[p[2]], from + 1, b2, 0, len);
            System.arraycopy(q[3 + p[0]], from + 1, b3, 0, len); System.arraycopy(q[3 + p[1]], from + 1, b4, 0, len); System.arraycopy(q[3 + p[2]], from + 1, b5, 0, len);
        } else {
            fetch(len, far[way], from, q[p[0]], q[p[1]], q[p[2]], b0, b1, b2);
            fetch(len, far[way], from, q[3 + p[0]], q[3 + p[1]], q[3 + p[2]], b3, b4, b5);
        }
        forces(len, a0, b0, c0, c1, o0);
        across(len, a1, b1, a5, b5, c0, o1);
        against(len, a2, b2, a4, b4, c0, o2);
        forces(len, a3, b3, c2, c3, o3);
        turn(len, a4, b4, c2, o4);
        turn(len, a5, b5, c2, o5);
    }

    private static void fetch(int len, int[] of, int from, double[] x, double[] y, double[] z, double[] a, double[] b, double[] c) {
        for (int i = 0; i < len; i++) { int j = of[from + i]; a[i] = x[j]; b[i] = y[j]; c[i] = z[j]; }
    }

    private static void forces(int len, double[] a, double[] b, double[] s, double[] k, double[] o) {
        for (int i = 0; i < len; i++) { double d = b[i] - a[i]; o[i] = s[i] * d + k[i] * d; }
    }

    private static void across(int len, double[] a, double[] b, double[] ta, double[] tb, double[] s, double[] o) {
        for (int i = 0; i < len; i++) o[i] = s[i] * ((b[i] + tb[i] * -.5) - (a[i] + ta[i] * .5));
    }

    private static void against(int len, double[] a, double[] b, double[] ta, double[] tb, double[] s, double[] o) {
        for (int i = 0; i < len; i++) o[i] = s[i] * ((b[i] - tb[i] * -.5) - (a[i] - ta[i] * .5));
    }

    private static void turn(int len, double[] a, double[] b, double[] k, double[] o) {
        for (int i = 0; i < len; i++) o[i] = k[i] * (b[i] - a[i]);
    }

    /** So much below its limit a joint is looked at by itself: more than rounding can hide. */
    private static final double SAFE = 1 - 1e-6;

    /** Above 0 where a joint may be past a limit: the same sums as {@link Quick}'s, without its divisions, and what is across a little too great, never too small. */
    private static void past(int len, double[] o0, double[] o1, double[] o2, double[] o3, double[] o4, double[] o5, double[] h0, double[] h1, double[] h2, double[] area, double[] lever, int f, double[] past) {
        for (int i = 0; i < len; i++) {
            double b = (Math.abs(o4[i]) + Math.abs(o5[i])) * lever[f + i], a = o0[i] * area[f + i];
            past[i] = Math.max(b + a - h0[f + i] * SAFE, b - a - h1[f + i] * SAFE);
        }
        for (int i = 0; i < len; i++) {
            double a = o0[i] * area[f + i], t = (Math.abs(o1[i]) + Math.abs(o2[i])) * area[f + i] + Math.abs(o3[i]) * lever[f + i] * .8;
            past[i] = Math.max(past[i], t - (h2[f + i] + Solid.RUB * Math.max(0, -a)) * SAFE);
        }
    }

    private static void damped(int len, double beta, double[] o, double[] d, double[] w, int f) {
        for (int i = 0; i < len; i++) w[f + i] = o[i] + beta * d[i];
    }

    private void joints() {
        int before = lies, end = cells - 1;
        for (int f = 0; f < end; f += L) {
            int len = Math.min(L, end - f);
            for (int y = 0; y < 3; y++) {
                int[] p = WAY[y];
                double[][] w = this.w[y];
                System.arraycopy(k[y][0], f, c0, 0, len); System.arraycopy(k[y][1], f, c1, 0, len); System.arraycopy(k[y][2], f, c2, 0, len); System.arraycopy(k[y][3], f, c3, 0, len);
                pull(q, f, len, y, p, o0, o1, o2, o3, o4, o5);
                past(len, o0, o1, o2, o3, o4, o5, h[y][0], h[y][1], h[y][2], less[y][0], less[y][1], f, past);
                pull(v, f, len, y, p, d0, d1, d2, d3, d4, d5);
                damped(len, beta, o0, d0, w[p[0]], f); damped(len, beta, o1, d1, w[p[1]], f); damped(len, beta, o2, d2, w[p[2]], f);
                damped(len, beta, o3, d3, w[3 + p[0]], f); damped(len, beta, o4, d4, w[3 + p[1]], f); damped(len, beta, o5, d5, w[3 + p[2]], f);
                for (int i = 0; i < len; i++) if (past[i] > 0) single(joint[y][f + i]);
            }
        }
        // those that parted in this very step have been worked
        for (int t = 0; t < before; t++) single(lying[t]);
        for (int e : odd) single(e);
    }

    private final double[] o = new double[6], d = new double[6], r = new double[6];

    /** One joint by itself, as {@link Quick} has it; the ground's is seen from above there, so its signs turn. */
    private void single(int e) {
        singles++;
        boolean was = parted[e];
        if (!on[e]) { Arrays.fill(r, 0); put(e); return; }
        moved(e, q, o);
        if (was) { moved(e, v, d); lie(e); put(e); return; }
        if (e < s.faces) give(e);
        moved(e, v, d);
        for (int i = 0; i < 6; i++) r[i] = o[i] + beta * d[i];
        put(e);
    }

    private void put(int e) {
        int y = wayOf[e];
        if (y < 0) { System.arraycopy(r, 0, oddW, 6 * oddAt[e], 6); return; }
        int c = at(e);
        if (c < 0) return;
        if (y == 3) for (int i = 0; i < 6; i++) w[2][i][c] = -r[i];
        else for (int i = 0; i < 6; i++) w[y][i][c] = r[i];
    }

    private void moved(int e, double[][] q, double[] to) {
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

    private void lie(int e) {
        Grid g = s.g;
        double x = g.nx[e], y = g.ny[e], z = g.nz[e], far = o[0] * x + o[1] * y + o[2] * z;
        double ax = o[0] - far * x, ay = o[1] - far * y, az = o[2] - far * z;
        Arrays.fill(r, 0);
        if (far / g.kn[e] > Quick.OPEN || Quick.length(ax, ay, az) / g.ks[e] > Quick.SLIPS) { on[e] = false; s.soften(e, 1, 1, 1); gave = apart = true; return; }
        double[] h = s.limits(e), was = gone[e];
        for (int k = 0; k < 6; k++) o[k] -= was[k];
        double p = o[0] * x + o[1] * y + o[2] * z;
        if (p >= 0) return;
        double press = Math.min(-p, h[1] * h[3]), vx = o[0] - p * x, vy = o[1] - p * y, vz = o[2] - p * z, slip = Quick.length(vx, vy, vz);
        double t = o[3] * x + o[4] * y + o[5] * z, bx = o[3] - t * x, by = o[4] - t * y, bz = o[5] - t * z, bent = Quick.length(bx, by, bz);
        double rub = Solid.RUB * press, kv = slip > rub ? rub / slip : 1, kt = Math.abs(t) > .4 * rub ? .4 * rub / Math.abs(t) : 1, kb = bent > .5 * press ? .5 * press / bent : 1;
        double back = Math.min(press, beta * (d[0] * x + d[1] * y + d[2] * z));
        for (int k = 0; k < 3; k++) {
            double q = k == 0 ? x : k == 1 ? y : z, f = -press * q + kv * (o[k] - p * q), b = kt * t * q + kb * (o[3 + k] - t * q);
            was[k] += o[k] - f;
            was[3 + k] += (1 - kt) * t * q;
            r[k] = f + back * q + (kv < 1 ? 0 : beta * (d[k] - (d[0] * x + d[1] * y + d[2] * z) * q));
            r[3 + k] = b;
        }
    }

    private void give(int e) {
        Grid g = s.g;
        double[] h = s.limits(e);
        double x = g.nx[e], y = g.ny[e], z = g.nz[e], p = o[0] * x + o[1] * y + o[2] * z, t = o[3] * x + o[4] * y + o[5] * z;
        double vx = o[0] - p * x, vy = o[1] - p * y, vz = o[2] - p * z, bx = o[3] - t * x, by = o[4] - t * y, bz = o[5] - t * z;
        boolean straight = Math.abs(x) + Math.abs(y) + Math.abs(z) < 1.01;
        double bent = straight ? Math.abs(bx) + Math.abs(by) + Math.abs(bz) : Quick.length(bx, by, bz);
        double area = h[3], lever = h[4], b = lever == 0 ? 0 : bent / lever, a = p / area, pressed = Math.max(0, -a);
        double pull = (b + a) / h[0], crush = (b - a) / h[1], shear = lever == 0 ? 0 : (Quick.length(vx, vy, vz) / area + Math.abs(t) / lever * .8) / (h[2] + Solid.RUB * pressed), edge = b / (h[0] + pressed);
        if (pull <= 1 && crush <= 1 && shear <= 1) return;
        double kn = 1, kv = 1, kb = 1;
        if (pull > 1) { if (p > 0) kn = pull; kb = Math.max(1, p > 0 ? pull : edge); }
        if (crush > 1) { kn = Math.max(kn, crush); kb = Math.max(kb, crush); }
        if (shear > 1) kv = shear;
        if (kn == 1 && kv == 1 && kb == 1) return;
        for (int k = 0; k < 3; k++) { double q = k == 0 ? x : k == 1 ? y : z, along = p * q, across = o[k] - along, twist = t * q, bend = o[3 + k] - twist; o[k] = along / kn + across / kv; o[3 + k] = twist / kv + bend / kb; }
        s.soften(e, kn, kv, kb);
        gave = true;
        if (!on[e]) {
            s.whole(e);
            parted[e] = true;
            if (wayOf[e] >= 0) { if (lies == lying.length) lying = Arrays.copyOf(lying, 2 * lies); lying[lies++] = e; }
            double q = o[0] * x + o[1] * y + o[2] * z;
            double[] now = new double[6];
            moved(e, this.q, now);
            gone[e] = now;
            if (q < 0) for (int k = 0; k < 6; k++) now[k] -= o[k];
            else { double r = now[0] * x + now[1] * y + now[2] * z; for (int k = 0; k < 3; k++) now[k] = now[k] - r * (k == 0 ? x : k == 1 ? y : z); Arrays.fill(now, 3, 6, 0); Arrays.fill(o, 0); }
        }
        set(e);
    }

    private final double[] fx = new double[L], fy = new double[L], fz = new double[L], tx = new double[L], ty = new double[L], tz = new double[L], h3 = new double[L], h4 = new double[L], h5 = new double[L];

    /** Adds what one side's joints do to the cells: {@code sign} -1 where the cell is the far end. In the axes of the way: p along, u, v across. */
    private void side(int y, int f, int len, double sign) {
        int[] p = WAY[y];
        double[][] w = this.w[y];
        double arm = .5 * sign;
        if (sign > 0 || y == Z) {
            int o = sign < 0 ? f - 1 : f;
            System.arraycopy(w[p[0]], o, a0, 0, len); System.arraycopy(w[p[1]], o, a1, 0, len); System.arraycopy(w[p[2]], o, a2, 0, len);
            System.arraycopy(w[3 + p[0]], o, a3, 0, len); System.arraycopy(w[3 + p[1]], o, a4, 0, len); System.arraycopy(w[3 + p[2]], o, a5, 0, len);
        } else {
            fetch(len, near[y], f, w[p[0]], w[p[1]], w[p[2]], a0, a1, a2);
            fetch(len, near[y], f, w[3 + p[0]], w[3 + p[1]], w[3 + p[2]], a3, a4, a5);
        }
        double[] fp = p[0] == 0 ? fx : p[0] == 1 ? fy : fz, fu = p[1] == 0 ? fx : p[1] == 1 ? fy : fz, fv = p[2] == 0 ? fx : p[2] == 1 ? fy : fz;
        double[] tp = p[0] == 0 ? tx : p[0] == 1 ? ty : tz, tu = p[1] == 0 ? tx : p[1] == 1 ? ty : tz, tv = p[2] == 0 ? tx : p[2] == 1 ? ty : tz;
        double[] ou = p[1] == 0 ? h3 : p[1] == 1 ? h4 : h5, ov = p[2] == 0 ? h3 : p[2] == 1 ? h4 : h5;
        add(len, sign, a0, fp); add(len, sign, a1, fu); add(len, sign, a2, fv);
        // the arm has turned with the block: (arm, ov arm, -ou arm)
        for (int i = 0; i < len; i++) tp[i] += sign * (a3[i] + (ov[i] * arm * a2[i] - -(ou[i] * arm) * a1[i]));
        for (int i = 0; i < len; i++) tu[i] += sign * (a4[i] + (-(ou[i] * arm) * a0[i] - arm * a2[i]));
        for (int i = 0; i < len; i++) tv[i] += sign * (a5[i] + (arm * a1[i] - ov[i] * arm * a0[i]));
    }

    private static void add(int len, double sign, double[] a, double[] to) {
        for (int i = 0; i < len; i++) to[i] += sign * a[i];
    }

    boolean pressed;
    private void move() {
        for (int f = ground, to; f < cells - 1; f = to) {
            to = Math.min(f + L, cells - 1);
            // the lowest row of blocks adds the ground last, all others what is below first: the order of Quick
            if (f < low && to > low) to = low;
            int len = to - f;
            System.arraycopy(load[0], f, fx, 0, len); System.arraycopy(load[1], f, fy, 0, len); System.arraycopy(load[2], f, fz, 0, len);
            if (pressed) { System.arraycopy(outer[0], f, a0, 0, len); add(len, 1, a0, fx); System.arraycopy(outer[1], f, a0, 0, len); add(len, 1, a0, fy); System.arraycopy(outer[2], f, a0, 0, len); add(len, 1, a0, fz); }
            Arrays.fill(tx, 0, len, 0); Arrays.fill(ty, 0, len, 0); Arrays.fill(tz, 0, len, 0);
            System.arraycopy(q[3], f, h3, 0, len); System.arraycopy(q[4], f, h4, 0, len); System.arraycopy(q[5], f, h5, 0, len);
            boolean low = f < this.low;
            if (!low) side(Y, f, len, -1);
            side(X, f, len, -1); side(Z, f, len, -1);
            side(X, f, len, 1); side(Z, f, len, 1); side(Y, f, len, 1);
            if (low) side(Y, f, len, -1);
            on(f, len, fx, 0, 1); on(f, len, fy, 1, 1); on(f, len, fz, 2, 1); on(f, len, tx, 3, 6); on(f, len, ty, 4, 6); on(f, len, tz, 5, 6);
        }
        for (int i : mixed) if (here[i]) again(i);
        for (int i : mixed) if (here[i]) { int c = cell[i]; for (int e = 0; e < 6; e++) { v[e][c] = kept[6 * i + e]; q[e][c] = kept[6 * n + 6 * i + e]; } }
    }

    private void on(int f, int len, double[] force, int c, double by) {
        double[] v = this.v[c], q = this.q[c], mi = this.mi;
        double keep = this.keep, dt = this.dt;
        if (by == 1) for (int i = 0; i < len; i++) v[f + i] = v[f + i] * keep + dt * mi[f + i] * force[i];
        else for (int i = 0; i < len; i++) v[f + i] = v[f + i] * keep + 6 * (dt * mi[f + i]) * force[i];
        for (int i = 0; i < len; i++) q[f + i] += dt * v[f + i];
    }

    /** What blocks with a joint by an edge, or a hold, were before the loops went over them, and are after the step. */
    private double[] kept;

    private void keep() {
        if (kept == null) kept = new double[12 * n];
        for (int i : mixed) if (here[i]) { int c = cell[i]; for (int e = 0; e < 6; e++) { kept[6 * i + e] = v[e][c]; kept[6 * n + 6 * i + e] = q[e][c]; } }
    }

    /** One block with all its joints, in the order of their numbers. */
    private void again(int i) {
        Grid g = s.g;
        int ci = cell[i], j = 6 * i, h6 = 6 * n + j;
        double x = load[0][ci], y = load[1][ci], z = load[2][ci], tx = 0, ty = 0, tz = 0;
        if (pressed) { x += outer[0][ci]; y += outer[1][ci]; z += outer[2][ci]; }
        double ox = kept[h6 + 3], oy = kept[h6 + 4], oz = kept[h6 + 5];
        for (int c = g.first[i]; c < g.first[i + 1]; c++) {
            int e = g.adj[c], q = 6 * e, t = wayOf[e];
            double k = 1;
            if (g.a[e] != i) { k = -1; q += 3; }
            if (t < 0) System.arraycopy(oddW, 6 * oddAt[e], r, 0, 6);
            else if (on[e]) for (int p = 0; p < 6; p++) r[p] = t == 3 ? -w[2][p][at(e)] : w[t][p][at(e)];
            else Arrays.fill(r, 0);
            double ax = g.arm[q], ay = g.arm[q + 1], az = g.arm[q + 2], a = r[0], b = r[1], d = r[2];
            double rx = ax + (oy * az - oz * ay), ry = ay + (oz * ax - ox * az), rz = az + (ox * ay - oy * ax);
            x += k * a; y += k * b; z += k * d;
            tx += k * (r[3] + (ry * d - rz * b)); ty += k * (r[4] + (rz * a - rx * d)); tz += k * (r[5] + (rx * b - ry * a));
        }
        double h = dt * mi[ci];
        kept[j] = kept[j] * keep + h * x; kept[j + 1] = kept[j + 1] * keep + h * y; kept[j + 2] = kept[j + 2] * keep + h * z;
        kept[j + 3] = kept[j + 3] * keep + 6 * h * tx; kept[j + 4] = kept[j + 4] * keep + 6 * h * ty; kept[j + 5] = kept[j + 5] * keep + 6 * h * tz;
        for (int k = 0; k < 6; k++) kept[h6 + k] += dt * kept[j + k];
    }

    void step() {
        keep();
        joints();
        move();
        steps++;
        worked += cells;
        time += dt;
        if (gave) { last = time; gave = false; }
    }

    void take(int i) {
        if (!here[i]) return;
        Grid g = s.g;
        for (int a = g.first[i]; a < g.first[i + 1]; a++) { int e = g.adj[a]; if (on[e]) { on[e] = false; set(e); zero(e); } }
        here[i] = false;
        s.here[i] = false;
        int c = cell[i];
        mi[c] = 0;
        for (int e = 0; e < 6; e++) { q[e][c] = 0; v[e][c] = 0; }
        for (int e = 0; e < 3; e++) { load[e][c] = 0; outer[e][c] = 0; }
        left--;
        apart = true;
    }

    private void zero(int e) { Arrays.fill(r, 0); put(e); }

    private boolean[] seen;
    private int[] stack;

    /** Lets go of what has no way to the ground; looked at only when something has come apart since. */
    int release() {
        if (!apart) return 0;
        apart = false;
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
        for (int k = 0; k < lies; k++) if (on[lying[k]]) lying[m++] = lying[k];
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

    /** Against {@link Quick}: every known case, block for block in the same order, and every place and speed to the last bit. Strengths. */
    public static void main(String[] a) {
        for (String x : a) for (Object[] o : Quick.all()) {
            Solid.strength = Double.parseDouble(x);
            Town t = (Town) o[1];
            int[] c = (int[]) o[2];
            List<int[]> at = Trial.blocks(t), take = Trial.blocks(t, c[0], c[1], c[2], c[3], c[4], c[5]);
            if (at.size() > 3000 && !Boolean.getBoolean("flats")) continue;
            Quick p = new Quick(t, at, .8);
            for (int[] b : take) p.s.take(p.s.at(b[0], b[1], b[2]));
            Quick two = new Quick(t, at, .8);
            for (int[] b : take) two.s.take(two.s.at(b[0], b[1], b[2]));
            Swift f = new Swift(two);
            double most = Double.parseDouble(System.getProperty("most", "3"));
            long z = System.nanoTime();
            p.run(.5, most);
            double slow = (System.nanoTime() - z) / 1e9;
            z = System.nanoTime();
            f.run(.5, most);
            double fast = (System.nanoTime() - z) / 1e9;
            long off = 0;
            for (int i = 0; i < p.n; i++) if (p.s.here[i]) for (int e = 0; e < 6; e++) if (p.s.q[6 * i + e] != f.q[e][f.cell[i]] || p.v[6 * i + e] != f.v[e][f.cell[i]]) off++;
            System.out.printf(Locale.ROOT, "%-32s strength %.2f: lost %d and %d, %s, numbers that differ %d; %d steps, %.2f s of play: %.2f s and %.2f s, %.1f times; %.1f and %.1f us a step; %d blocks, %d cells worked, single joints a step %.1f%n", o[0], Solid.strength, p.fell.size(), f.fell.size(), p.fell.equals(f.fell) ? "the same" : "NOT THE SAME", off, p.steps, p.time, slow, fast, slow / fast, slow / p.steps * 1e6, fast / f.steps * 1e6, p.n, f.worked / f.steps, f.singles / (double) f.steps);
        }
    }
}
