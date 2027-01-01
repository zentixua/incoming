package ua.zentix.destruction.law;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.*;

/**
 * Forces and moments through the joints of blocks, followed in time. A block is rigid and has its own mass; each face two blocks share is four small springs at its corners. Every spring holds its strength while it is
 * drawn out and loses it along the way ({@link #TAIL}), so breaking costs work and nothing snaps; pressed it bears until it crushes; it rubs by what presses it. Strength, and how far a joint opens, are the
 * material's own numbers ({@code bend}, {@code thickness}, {@code turn}), no table of this law.
 * <p>
 * The same blocks for every order, turn, mirror and shift, bit by bit: what the joints give a block is added in whole numbers, and inside a joint only sums are used that do not know left from right.
 */
public class Bear {
    static final double G = 9.81;
    static double RUB = .6;
    /** Stiffness of a joint over the mass of its lighter block, 1/s2. It sets the step: a wave from block to block is followed. Real walls are stiffer by hundreds; what bears does not hang on it once joints give. */
    static double STIFF = num("stiff", 4e5);
    /** The step, s: whole steps in a tick. */
    static double STEP = num("step", .0005);
    /** Share of the way a joint opens before its strength begins to go. */
    static double TAIL = num("tail", .5);
    /** What a joint bears at least, whatever its material: this many times what it bore when it was found standing. */
    static double PROOF = num("proof", 2.4);
    /** What dies away: of all motion, 1/s; of what rings between two blocks, s. */
    static double CALM = num("calm", 4), RING = num("ring", 1e-4);
    /** All strengths and all ways, for looking at how much hangs on them. */
    static double STRONG = num("strong", 1), WAY = num("way", 1);
    /** Crush over pull (est.: a brick wall of 0.25 m, 0.9 MN a metre). */
    static double CRUSH = 25;
    static final double QUANT = 1 << 20;

    static double num(String k, double d) { return Double.parseDouble(System.getProperty(k, "" + d)); }

    public final double dt;
    public final int n, m;
    public final int[] x, y, z;
    public final Stuff[] stuff;
    public final double[] mass, q, v;
    /** Outer force on each block, N, by axis. */
    public final double[] outer;
    public final boolean[] here;
    /** Ground, or a shake of it: how fast it moves, added as weight by whoever shakes. */
    public double shakeX, shakeZ;
    final long[] sum;
    final int[] a, b, kind;
    final boolean[] on;
    final int[] first, adj;
    /** By joint: stiffness of one corner along and across, strength of one corner in pull, cohesion, crush; way. */
    final double[] kn, ks, way;
    /** By corner: strengths with what was proven; what it was drawn out to, crushed to, slid (3), how much of it is spent. */
    final double[] pull, hold, crush, set, pressed, slid, spent;
    final int[] body;
    /** Largest part of what hung in the air: its blocks are held by the place. */
    final boolean[] held;
    public final List<Integer> fell = new ArrayList<>();
    public double time, last;
    public long steps;
    boolean dirty = true;
    int walks;

    // ---- shapes of a joint: normal, and its four corners from the middle of the face ----
    static final double R2 = Math.sqrt(.5);
    static final int[][] WAYS = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}, {1, 1, 0}, {1, -1, 0}, {0, 1, 1}, {0, 1, -1}, {1, 0, 1}, {1, 0, -1}};
    static final double[][] N = new double[9][3], AT = new double[9][12];
    static {
        for (int k = 0; k < 9; k++) {
            int[] w = WAYS[k];
            double s = k < 3 ? 1 : R2;
            for (int i = 0; i < 3; i++) N[k][i] = w[i] * s;
            double[] t = new double[3], u = new double[3];
            if (k < 3) { t[(k + 1) % 3] = .5; u[(k + 2) % 3] = .5; }
            else {
                // along the edge half a block each way, across it a quarter
                int along = w[0] == 0 ? 0 : w[1] == 0 ? 1 : 2;
                t[along] = .5;
                int p = along == 0 ? 1 : 0, r = along == 2 ? 1 : 2;
                u[p] = .25 * s * w[p]; u[r] = -.25 * s * w[r];
            }
            for (int c = 0; c < 4; c++) for (int i = 0; i < 3; i++) AT[k][3 * c + i] = (c == 0 || c == 2 ? t[i] : -t[i]) + (c == 0 || c == 3 ? u[i] : -u[i]);
        }
        // corners 0 and 1 lie across from each other, and 2 and 3: (0 + 1) + (2 + 3) is the same sum whichever side is called first
    }

    static boolean part(Stuff s) { return s != null && s.form() != Stuff.Form.VOID && s.form() != Stuff.Form.CROWN && !(s.form() == Stuff.Form.LOOSE && s.hold().weight() == 0); }

    /** N that one whole face bears in pull: two times the moment the element of this block bears, for the moment works on a lever of a block. */
    static double strength(Stuff s) {
        if (s.form() == Stuff.Form.FIRM) return 1e9;
        if (s.form() == Stuff.Form.LOOSE) return 2000;
        return 2 * s.bend() * s.thickness() * s.thickness() / 6;
    }
    /** m that a corner opens until it is lost: the turn of the element at its hold, over a block; brittle ones lean on their own thickness over a span of four. */
    static double opens(Stuff s) { return Math.max(s.turn(), s.form() == Stuff.Form.PANE ? .03 : Math.min(.3, s.thickness()) / 4); }

    public Bear(Cells c, List<int[]> at) { this(c, at, STEP); }
    public Bear(Cells c, List<int[]> at, double dt) { this(c, at, dt, STRONG); }
    private final int x0, z0;
    /** Counted from the building's own corner: how far out in the world it stands is no matter. */
    private long key(int x, int y, int z) { return Town.key(x - x0, y, z - z0); }
    public Bear(Cells c, List<int[]> at, double dt, double strong) {
        this.dt = dt;
        look = LOOK;
        List<int[]> in = new ArrayList<>();
        for (int[] p : at) if (part(c.at(p[0], p[1], p[2]))) in.add(p);
        in.sort(Comparator.<int[]>comparingInt(p -> p[1]).thenComparingInt(p -> p[0]).thenComparingInt(p -> p[2]));
        n = in.size();
        x = new int[n]; y = new int[n]; z = new int[n]; stuff = new Stuff[n]; mass = new double[n]; here = new boolean[n]; held = new boolean[n];
        Arrays.fill(here, true);
        q = new double[6 * n]; v = new double[6 * n]; outer = new double[3 * n]; sum = new long[6 * n]; ghost = new long[6 * n];
        x0 = in.stream().mapToInt(p -> p[0]).min().orElse(0); z0 = in.stream().mapToInt(p -> p[2]).min().orElse(0);
        who = new Long2IntOpenHashMap(n);
        blow = new long[n]; lies = new long[n]; extra = new double[n];
        who.defaultReturnValue(-1);
        for (int i = 0; i < n; i++) {
            int[] p = in.get(i);
            x[i] = p[0]; y[i] = p[1]; z[i] = p[2]; stuff[i] = c.at(p[0], p[1], p[2]); mass[i] = Math.max(5, stuff[i].mass());
            who.put(key(p[0], p[1], p[2]), i);
        }
        int[] ja = new int[9 * n], jb = new int[9 * n], jk = new int[9 * n];
        int e = 0;
        for (int i = 0; i < n; i++) {
            if (y[i] == 0) { ja[e] = -1; jb[e] = i; jk[e++] = 1; }
            for (int k = 0; k < 9; k++) {
                int[] w = WAYS[k];
                int j = who.get(key(x[i] + w[0], y[i] + w[1], z[i] + w[2]));
                if (j < 0) continue;
                if (k > 2) {
                    boolean faced = false;
                    for (int q = 0; q < 3; q++) if (w[q] != 0 && who.get(key(x[i] + (q == 0 ? w[0] : 0), y[i] + (q == 1 ? w[1] : 0), z[i] + (q == 2 ? w[2] : 0))) >= 0) faced = true;
                    if (faced) continue;
                }
                ja[e] = i; jb[e] = j; jk[e++] = k;
            }
        }
        m = e;
        a = Arrays.copyOf(ja, m); b = Arrays.copyOf(jb, m); kind = Arrays.copyOf(jk, m);
        on = new boolean[m];
        Arrays.fill(on, true);
        kn = new double[m]; ks = new double[m]; way = new double[m];
        pull = new double[4 * m]; hold = new double[4 * m]; crush = new double[4 * m]; set = new double[4 * m]; pressed = new double[4 * m]; slid = new double[12 * m]; spent = new double[4 * m];
        first = new int[n + 1];
        for (int k = 0; k < m; k++) { if (a[k] >= 0) first[a[k] + 1]++; first[b[k] + 1]++; }
        for (int i = 0; i < n; i++) first[i + 1] += first[i];
        adj = new int[first[n]];
        int[] f = first.clone();
        for (int k = 0; k < m; k++) { if (a[k] >= 0) adj[f[a[k]]++] = k; adj[f[b[k]]++] = k; }
        for (int k = 0; k < m; k++) {
            Stuff t = stuff[b[k]], s = a[k] < 0 ? t : stuff[a[k]];
            double part = kind[k] < 3 ? 1 : .5, kg = Math.min(mass[b[k]], a[k] < 0 ? 1e9 : mass[a[k]]);
            kn[k] = STIFF * kg * part / 4; ks[k] = .4 * kn[k];
            double p = Math.min(strength(s), strength(t)) * strong * part / 4;
            way[k] = Math.min(opens(s), opens(t)) * WAY;
            for (int c4 = 4 * k; c4 < 4 * k + 4; c4++) { pull[c4] = p; hold[c4] = p; crush[c4] = CRUSH * p; }
        }
        qv = new double[6 * n]; lean = new double[3 * n]; tied = new boolean[n]; left = new boolean[n + 1]; torn = new boolean[n]; Arrays.fill(tied, true); found = new double[6 * n]; bore = new double[n]; whole = new boolean[m]; leastPull = new double[m]; leastHold = new double[m]; leastCrush = new double[m];
        // what has no way to the ground as found is held by its place
        body = new int[n];
        int[] up = parts();
        boolean[] stands = new boolean[n];
        for (int k = 0; k < m; k++) if (a[k] < 0) stands[root(up, b[k])] = true;
        for (int i = 0; i < n; i++) { int r = root(up, i); body[i] = stands[r] ? -1 : r; held[i] = !stands[r]; }
        rest();
    }

    // ---- at rest, as found ----

    /** How all sags under its weight, everything whole: conjugate gradients, added in whole numbers so that no order shows. Then what each corner bears is proven. */
    private void rest() {
        double[] f = new double[6 * n], r, s, p, ap = new double[6 * n], d = new double[6 * n];
        for (int i = 0; i < n; i++) f[6 * i + 1] = -mass[i] * G;
        long[] dl = new long[2 * n];
        for (int k = 0; k < m; k++) for (int i : new int[]{a[k], b[k]}) if (i >= 0) {
            dl[2 * i] += (long) (4 * (kn[k] + 2 * ks[k]) / 3 * QUANT);
            dl[2 * i + 1] += (long) ((kn[k] + 2 * ks[k]) * QUANT);
        }
        for (int i = 0; i < n; i++) { if (held[i]) dl[2 * i] += (long) (4 * STIFF * mass[i] * QUANT); for (int k = 0; k < 6; k++) d[6 * i + k] = QUANT / Math.max(1, dl[2 * i + (k < 3 ? 0 : 1)]); }
        r = f.clone(); s = new double[6 * n]; p = new double[6 * n];
        double rz = 0, begun = 0;
        for (walks = 0; walks < 6000; walks++) {
            for (int i = 0; i < 6 * n; i++) s[i] = d[i] * r[i];
            double now = dot(r, s);
            if (walks == 0) begun = now;
            if (!(now > begun * 1e-12 * (dt / .0005) * (dt / .0005))) break;
            double be = walks == 0 ? 0 : now / rz;
            rz = now;
            for (int i = 0; i < 6 * n; i++) p[i] = s[i] + be * p[i];
            stiff(p, ap);
            double al = rz / dot(p, ap);
            for (int i = 0; i < 6 * n; i++) { q[i] += al * p[i]; r[i] -= al * ap[i]; }
        }
        // a block is of one stuff: what it has shown to bear at one face it bears at every face. A joint is as good as the weaker of its two
        double[] w = new double[16], shown = new double[3 * n];
        for (int pass = 0; pass < 2; pass++) for (int k = 0; k < m; k++) {
            double part = kind[k] < 3 ? 1 : .5;
            int i = 3 * a[k], j = 3 * b[k];
            if (pass == 0) {
                open(k, q, w);
                double[] t = {0, 0, 0};
                for (int c = 0; c < 4; c++) {
                    double o = kn[k] * w[4 * c] / part;
                    t[0] = Math.max(t[0], o); t[1] = Math.max(t[1], -o);
                    t[2] = Math.max(t[2], ks[k] / part * Math.sqrt((w[4 * c + 1] * w[4 * c + 1] + w[4 * c + 3] * w[4 * c + 3]) + w[4 * c + 2] * w[4 * c + 2]));
                }
                for (int c = 0; c < 3; c++) { if (i >= 0) shown[i + c] = Math.max(shown[i + c], t[c]); shown[j + c] = Math.max(shown[j + c], t[c]); }
                continue;
            }
            for (int c = 4 * k; c < 4 * k + 4; c++) {
                pull[c] = Math.max(pull[c], PROOF * part * (i < 0 ? shown[j] : Math.min(shown[i], shown[j])));
                crush[c] = Math.max(crush[c], PROOF * part * (i < 0 ? shown[j + 1] : Math.min(shown[i + 1], shown[j + 1])));
                hold[c] = Math.max(hold[c], PROOF * part * (i < 0 ? shown[j + 2] : Math.min(shown[i + 2], shown[j + 2])));
            }
            int c = 4 * k;
            whole[k] = true;
            leastPull[k] = Math.min(Math.min(pull[c], pull[c + 1]), Math.min(pull[c + 2], pull[c + 3]));
            leastHold[k] = Math.min(Math.min(hold[c], hold[c + 1]), Math.min(hold[c + 2], hold[c + 3]));
            leastCrush[k] = Math.min(Math.min(crush[c], crush[c + 1]), Math.min(crush[c + 2], crush[c + 3]));
        }
        System.arraycopy(q, 0, found, 0, 6 * n);
        Arrays.fill(q, 0);
        for (int i = 0; i < n; i++) if (held[i]) bore[i] = 4 * STIFF * mass[i] * Math.sqrt((found[6 * i] * found[6 * i] + found[6 * i + 2] * found[6 * i + 2]) + found[6 * i + 1] * found[6 * i + 1]);
    }

    static double dot(double[] p, double[] r) {
        double top = 0;
        for (int i = 0; i < p.length; i++) top = Math.max(top, Math.abs(p[i] * r[i]));
        if (top == 0) return 0;
        double s = Math.scalb(1.0, 40 - Math.getExponent(top));
        long l = 0;
        for (int i = 0; i < p.length; i++) l += (long) (p[i] * r[i] * s);
        return l / s;
    }

    private void stiff(double[] p, double[] to) {
        double top = 0;
        for (double d : p) top = Math.max(top, Math.abs(d));
        double s = top == 0 ? 1 : Math.scalb(1.0, 24 - Math.getExponent(top));
        Arrays.fill(sum, 0);
        double[] w = new double[16], f = new double[12];
        for (int k = 0; k < m; k++) {
            open(k, p, w);
            double[] nn = N[kind[k]];
            for (int c = 0; c < 4; c++) for (int i = 0; i < 3; i++) f[3 * c + i] = kn[k] * w[4 * c] * nn[i] + ks[k] * w[4 * c + 1 + i];
            give(k, f, null, s);
        }
        for (int i = 0; i < 6 * n; i++) to[i] = -sum[i] / s;
        for (int i = 0; i < n; i++) if (held[i]) for (int k = 0; k < 3; k++) to[6 * i + k] += 4 * STIFF * mass[i] * p[6 * i + k];
    }

    /** How the four corners of a joint stand apart: along its normal, then the rest as a vector. */
    void open(int k, double[] q, double[] w) {
        double[] nn = N[kind[k]], at = AT[kind[k]];
        double nx = nn[0], ny = nn[1], nz = nn[2], l = kind[k] < 3 ? .5 : R2, hx = nx * l, hy = ny * l, hz = nz * l;
        int j = 6 * b[k], i = 6 * a[k];
        double bx = q[j + 3], by = q[j + 4], bz = q[j + 5];
        double dx = q[j] - (by * hz - bz * hy), dy = q[j + 1] - (bz * hx - bx * hz), dz = q[j + 2] - (bx * hy - by * hx), ox = bx, oy = by, oz = bz;
        if (i >= 0) {
            double ax = q[i + 3], ay = q[i + 4], az = q[i + 5];
            dx -= q[i] + (ay * hz - az * hy); dy -= q[i + 1] + (az * hx - ax * hz); dz -= q[i + 2] + (ax * hy - ay * hx);
            ox -= ax; oy -= ay; oz -= az;
        }
        for (int c = 0; c < 4; c++) {
            double rx = at[3 * c], ry = at[3 * c + 1], rz = at[3 * c + 2];
            double ex = dx + (oy * rz - oz * ry), ey = dy + (oz * rx - ox * rz), ez = dz + (ox * ry - oy * rx);
            double o = (ex * nx + ez * nz) + ey * ny;
            w[4 * c] = o; w[4 * c + 1] = ex - o * nx; w[4 * c + 2] = ey - o * ny; w[4 * c + 3] = ez - o * nz;
        }
    }

    /** Hands the forces at four corners to the two blocks. {@code q}: where the blocks have turned to, so that weight over a leaning wall tips it. */
    private void give(int k, double[] f, double[] q, double s) {
        double[] nn = N[kind[k]], at = AT[kind[k]];
        double l = kind[k] < 3 ? .5 : R2, hx = nn[0] * l, hy = nn[1] * l, hz = nn[2] * l;
        double fx = f[0] + f[3] + (f[6] + f[9]), fy = f[1] + f[4] + (f[7] + f[10]), fz = f[2] + f[5] + (f[8] + f[11]);
        double tx = t(at, f, 0, 1, 2), ty = t(at, f, 1, 2, 0), tz = t(at, f, 2, 0, 1);
        int i = 6 * a[k], j = 6 * b[k];
        if (i >= 0) put(i, 1, hx, hy, hz, fx, fy, fz, tx, ty, tz, q, s);
        put(j, -1, -hx, -hy, -hz, fx, fy, fz, tx, ty, tz, q, s);
    }

    private static double t(double[] at, double[] f, int o, int p, int r) {
        return (at[p] * f[r] - at[r] * f[p]) + (at[3 + p] * f[3 + r] - at[3 + r] * f[3 + p]) + ((at[6 + p] * f[6 + r] - at[6 + r] * f[6 + p]) + (at[9 + p] * f[9 + r] - at[9 + r] * f[9 + p]));
    }

    private void put(int i, double sg, double hx, double hy, double hz, double fx, double fy, double fz, double tx, double ty, double tz, double[] q, double s) {
        double rx = hx, ry = hy, rz = hz;
        if (q != null) {
            double ox = q[i / 2], oy = q[i / 2 + 1], oz = q[i / 2 + 2];
            rx += oy * hz - oz * hy; ry += oz * hx - ox * hz; rz += ox * hy - oy * hx;
        }
        double g = sg * s;
        sum[i] += (long) (fx * g); sum[i + 1] += (long) (fy * g); sum[i + 2] += (long) (fz * g);
        sum[i + 3] += (long) ((tx + (ry * fz - rz * fy)) * g); sum[i + 4] += (long) ((ty + (rz * fx - rx * fz)) * g); sum[i + 5] += (long) ((tz + (rx * fy - ry * fx)) * g);
    }

    // ---- in time ----

    private final double[] w = new double[16], f = new double[12];
    private final double[] qv, lean;
    /** How its own weight had bent it when it was found: what its joints bore then is in here, the shape it was found in is its straight one ({@link #q} is 0 there). */
    final double[] found;
    /** What the hold of a block in the air bore when it was found, N. */
    private final double[] bore;
    /** Joints on a face that have spent nothing, and the least their corners bear: most of a building, and for them six stiffnesses say the same as four corners. */
    final boolean[] whole;
    private final double[] leastPull, leastHold, leastCrush;

    private boolean easy(int k) {
        int j = 6 * b[k], i = 6 * a[k], ax = kind[k];
        double[] q = qv;
        double bx = q[j + 3], by = q[j + 4], bz = q[j + 5], dx = q[j], dy = q[j + 1], dz = q[j + 2], ox = bx, oy = by, oz = bz, mx = bx, my = by, mz = bz;
        if (i >= 0) {
            double cx = q[i + 3], cy = q[i + 4], cz = q[i + 5];
            dx -= q[i]; dy -= q[i + 1]; dz -= q[i + 2]; ox -= cx; oy -= cy; oz -= cz; mx += cx; my += cy; mz += cz;
        }
        double sn = kn[k], ss = ks[k], fx, fy, fz, tx, ty, tz, o, sh, bend, twist;
        if (ax == 0) { dy -= .5 * mz; dz += .5 * my; o = dx; sh = Math.sqrt(dz * dz + dy * dy); bend = .5 * (Math.abs(oz) + Math.abs(oy)); twist = Math.abs(ox); fx = 4 * sn * dx; fy = 4 * ss * dy; fz = 4 * ss * dz; tx = 2 * ss * ox; ty = sn * oy; tz = sn * oz; }
        else if (ax == 1) { dx += .5 * mz; dz -= .5 * mx; o = dy; sh = Math.sqrt(dx * dx + dz * dz); bend = .5 * (Math.abs(ox) + Math.abs(oz)); twist = Math.abs(oy); fx = 4 * ss * dx; fy = 4 * sn * dy; fz = 4 * ss * dz; tx = sn * ox; ty = 2 * ss * oy; tz = sn * oz; }
        else { dy += .5 * mx; dx -= .5 * my; o = dz; sh = Math.sqrt(dx * dx + dy * dy); bend = .5 * (Math.abs(ox) + Math.abs(oy)); twist = Math.abs(oz); fx = 4 * ss * dx; fy = 4 * ss * dy; fz = 4 * sn * dz; tx = sn * ox; ty = sn * oy; tz = 2 * ss * oz; }
        if (sn * (o + bend) > leastPull[k] || sn * (bend - o) > leastCrush[k] || ss * (sh + .7072 * twist) > leastHold[k]) return false;
        double[] u = lean;
        if (i >= 0) near(i, 1, ax, fx, fy, fz, tx, ty, tz, u);
        near(j, -1, ax, fx, fy, fz, tx, ty, tz, u);
        return true;
    }

    /** The same as {@link #put} on a face: the lever is half a block along one axis, turned with the block. */
    private void near(int i, double sg, int ax, double fx, double fy, double fz, double tx, double ty, double tz, double[] q) {
        double h = .5 * sg, ox = q[i / 2] * h, oy = q[i / 2 + 1] * h, oz = q[i / 2 + 2] * h, rx, ry, rz, g = sg * QUANT;
        if (ax == 0) { rx = h; ry = oz; rz = -oy; } else if (ax == 1) { rx = -oz; ry = h; rz = ox; } else { rx = oy; ry = -ox; rz = h; }
        sum[i] += (long) (fx * g); sum[i + 1] += (long) (fy * g); sum[i + 2] += (long) (fz * g);
        sum[i + 3] += (long) ((tx + (ry * fz - rz * fy)) * g); sum[i + 4] += (long) ((ty + (rz * fx - rx * fz)) * g); sum[i + 5] += (long) ((tz + (rx * fy - ry * fx)) * g);
    }

    /** m: no joint opens further in one part of a step, or it would lose a large share of its way at once. Goes with the step, so that half a step halves all. */
    static double FAR = num("far", .002);
    static final int PARTS = Integer.getInteger("parts", 16);
    public long parted;

    /** One step, in as many equal parts as the quickest joint asks: what is thrown by a blast is followed finer than what sags. */
    public void step() {
        if (!fades.isEmpty()) fade();
        double top = 0, pushed = 0, far = FAR * (dt / .001);
        for (int i = 0; i < n; i++) if (here[i]) pushed = Math.max(pushed, Math.max(Math.abs(outer[3 * i]), Math.max(Math.abs(outer[3 * i + 1]), Math.abs(outer[3 * i + 2]))) * dt / mass[i]);
        for (int k = 0; k < m; k++) {
            int j = 6 * b[k], i = 6 * a[k];
            if (!on[k]) continue;
            if (i < 0) top = Math.max(top, Math.max(Math.abs(v[j]), Math.max(Math.abs(v[j + 1]), Math.abs(v[j + 2]))));
            else top = Math.max(top, Math.max(Math.abs(v[j] - v[i]), Math.max(Math.abs(v[j + 1] - v[i + 1]), Math.abs(v[j + 2] - v[i + 2]))));
        }
        int s = 1;
        while (s < PARTS && (top + pushed) * dt > far * s) s *= 2;
        if (DROPS) for (int i = 0; i < n; i++) if (here[i] && (lies[i] | blow[i]) != 0) { double give = blow[i] * Math.min(1, dt / SOFT); blow[i] -= (long) give; extra[i] = lies[i] / QUANT * G + give / QUANT / dt; }
        for (int k = 0; k < s; k++) part(dt / s);
        parted += s;
        steps++;
        time = steps * dt;
    }

    private void ask(int k) { if (kind[k] > 2) joint(k); else if (!whole[k] || !easy(k)) face(k); }

    private static double eased(double v, double by) { return v + (v * by > 0 ? 1 - FREE : 1 + FREE) * by; }

    private void part(double dt) {
        System.arraycopy(ghost, 0, sum, 0, 6 * n);
        for (int i = 0; i < 6 * n; i++) qv[i] = found[i] + q[i] + RING * v[i];
        for (int i = 0; i < n; i++) {
            double c = tied[i] ? 0 : 1, ox = q[6 * i + 3], oy = q[6 * i + 4], oz = q[6 * i + 5];
            lean[3 * i] = c * ox; lean[3 * i + 1] = c * oy; lean[3 * i + 2] = c * oz;
        }
        for (int k = 0; k < m; k++) if (on[k]) ask(k);
        double kept = 1 - CALM * dt, unit = 1 / QUANT;
        for (int i = 0; i < n; i++) {
            if (!here[i]) continue;
            int j = 6 * i;
            double h = dt / mass[i], t = 6 * h * unit, keep = kept;
            double fx = sum[j] * unit + outer[3 * i] + shakeX * mass[i], fy = sum[j + 1] * unit + outer[3 * i + 1] - mass[i] * G - extra[i], fz = sum[j + 2] * unit + outer[3 * i + 2] + shakeZ * mass[i];
            if (held[i]) {
                double kk = 4 * STIFF * mass[i], ax = kk * (found[j] + q[j]), ay = kk * (found[j + 1] + q[j + 1]), az = kk * (found[j + 2] + q[j + 2]), most = Math.max(PROOF * mass[i] * G, PROOF * bore[i]);
                if ((ax * ax + az * az) + ay * ay > most * most) { torn[i] = true; held[i] = false; dirty = true; } else { fx -= ax; fy -= ay; fz -= az; }
            }
            if (tied[i]) {
                v[j] = v[j] * keep + h * fx; v[j + 1] = v[j + 1] * keep + h * fy; v[j + 2] = v[j + 2] * keep + h * fz;
                v[j + 3] = v[j + 3] * keep + t * sum[j + 3]; v[j + 4] = v[j + 4] * keep + t * sum[j + 4]; v[j + 5] = v[j + 5] * keep + t * sum[j + 5];
            } else {
                v[j] = eased(v[j], h * fx); v[j + 1] = eased(v[j + 1], h * fy); v[j + 2] = eased(v[j + 2], h * fz);
                v[j + 3] = eased(v[j + 3], t * sum[j + 3]); v[j + 4] = eased(v[j + 4], t * sum[j + 4]); v[j + 5] = eased(v[j + 5], t * sum[j + 5]);
            }
            for (int c = j; c < j + 6; c++) q[c] += dt * v[c];
        }
    }

    /** From here the faces are off each other for good: slid by half a block, or turned so far that they no longer face. */
    static final double OFF = .5, TURNED = .35, GAP = .02;

    private void joint(int k) {
        open(k, qv, w);
        double[] nn = N[kind[k]];
        double sn = kn[k], ss = ks[k], lost = way[k];
        boolean any = false;
        double gone = 0;
        for (int c = 0; c < 4; c++) {
            int i = 4 * k + c, j = 12 * k + 3 * c, o = 4 * c;
            double at = w[o], d = spent[i], left = d <= TAIL ? 1 : d >= 1 ? 0 : (1 - d) / (1 - TAIL), t;
            if (at < 0) {
                t = sn * (at - pressed[i]);
                if (t > 0) t = 0;
                else if (t < -crush[i]) { t = -crush[i]; double to = at + crush[i] / sn; d += (pressed[i] - to) / .25; pressed[i] = to; }
            } else {
                t = sn * (at - set[i]);
                double most = pull[i] * left;
                if (t < 0 || d >= 1) t = 0;
                else if (t > most) { t = most; double to = at - most / sn; d += (to - set[i]) / lost; set[i] = to; }
            }
            double px = w[o + 1] - slid[j], py = w[o + 2] - slid[j + 1], pz = w[o + 3] - slid[j + 2];
            double far = Math.sqrt((px * px + pz * pz) + py * py), most = hold[i] * left + (t < 0 ? -RUB * t : 0), g = ss;
            if (ss * far > most) {
                g = most / far;
                double go = 1 - g / ss;
                slid[j] += go * px; slid[j + 1] += go * py; slid[j + 2] += go * pz;
                d += go * far / lost;
            }
            if (d > spent[i]) { gain = Math.max(gain, Math.min(1, d) - spent[i]); spent[i] = Math.min(1, d); whole[k] = false; }
            if (d < 1 || w[o] < GAP) any = true;
            gone = Math.max(gone, (slid[j] * slid[j] + slid[j + 2] * slid[j + 2]) + slid[j + 1] * slid[j + 1]);
            f[3 * c] = t * nn[0] + g * px; f[3 * c + 1] = t * nn[1] + g * py; f[3 * c + 2] = t * nn[2] + g * pz;
        }
        int j = 6 * b[k], i = 6 * a[k];
        double ox = q[j + 3], oy = q[j + 4], oz = q[j + 5];
        if (i >= 0) { ox -= q[i + 3]; oy -= q[i + 4]; oz -= q[i + 5]; }
        if (!any || (ox * ox + oz * oz) + oy * oy > TURNED * TURNED || gone > OFF * OFF) { on[k] = false; dirty = true; return; }
        give(k, f, lean, QUANT);
    }

    /** {@link #joint} on a face, written out: the same law, the sums in the same order of left and right. */
    private void face(int k) {
        int j = 6 * b[k], i = 6 * a[k], ax = kind[k];
        double[] q = qv;
        double ox = q[j + 3], oy = q[j + 4], oz = q[j + 5], dx = q[j], dy = q[j + 1], dz = q[j + 2], mx = ox, my = oy, mz = oz;
        if (i >= 0) {
            double cx = q[i + 3], cy = q[i + 4], cz = q[i + 5];
            dx -= q[i]; dy -= q[i + 1]; dz -= q[i + 2]; ox -= cx; oy -= cy; oz -= cz; mx += cx; my += cy; mz += cz;
        }
        // n along the normal, u and w in the face; turns about them; for a wall u is up, for a floor u and w are alike
        double dn, du, dw, on_, ou, ow;
        if (ax == 0) { dn = dx; du = dy - .5 * mz; dw = dz + .5 * my; on_ = ox; ou = oy; ow = oz; }
        else if (ax == 1) { dn = dy; du = dz - .5 * mx; dw = dx + .5 * mz; on_ = oy; ou = oz; ow = ox; }
        else { dn = dz; du = dx - .5 * my; dw = dy + .5 * mx; on_ = oz; ou = ox; ow = oy; }
        double sn = kn[k], ss = ks[k], lost = way[k], gone = 0, hu = .5 * ou, hw = .5 * ow, hn = .5 * on_;
        boolean any = false;
        double n0 = 0, n1 = 0, n2 = 0, n3 = 0, u0 = 0, u1 = 0, u2 = 0, u3 = 0, w0 = 0, w1 = 0, w2 = 0, w3 = 0;
        for (int c = 0; c < 4; c++) {
            // corners (+,+) (-,-) (+,-) (-,+) in u and w
            boolean pu = (c & 1) == 0, pw = c == 0 || c == 3;
            double at = dn + ((pw ? hu : -hu) - (pu ? hw : -hw)), eu = du - (pw ? hn : -hn), ew = dw + (pu ? hn : -hn);
            int e = 4 * k + c, l = 3 * e;
            double d = spent[e], full = d <= TAIL ? 1 : d >= 1 ? 0 : (1 - d) / (1 - TAIL), t;
            if (at < 0) {
                t = sn * (at - pressed[e]);
                if (t > 0) t = 0;
                else if (t < -crush[e]) { t = -crush[e]; double to = at + crush[e] / sn; d += (pressed[e] - to) / .25; pressed[e] = to; }
            } else {
                t = sn * (at - set[e]);
                double most = pull[e] * full;
                if (t < 0 || d >= 1) t = 0;
                else if (t > most) { t = most; double to = at - most / sn; d += (to - set[e]) / lost; set[e] = to; }
            }
            double su = slid[l], sw = slid[l + 1], pu1 = eu - su, pw1 = ew - sw, far2 = pu1 * pu1 + pw1 * pw1, most = hold[e] * full + (t < 0 ? -RUB * t : 0), g = ss;
            if (ss * ss * far2 > most * most) {
                double far = Math.sqrt(far2), go;
                g = most / far; go = 1 - g / ss;
                su += go * pu1; sw += go * pw1;
                slid[l] = su; slid[l + 1] = sw;
                d += go * far / lost;
            }
            if (d > spent[e]) { double to = Math.min(1, d); gain = Math.max(gain, to - spent[e]); spent[e] = to; whole[k] = false; }
            if (d < 1 || at < GAP) any = true;
            gone = Math.max(gone, su * su + sw * sw);
            double fu = g * pu1, fw = g * pw1;
            switch (c) { case 0 -> { n0 = t; u0 = fu; w0 = fw; } case 1 -> { n1 = t; u1 = fu; w1 = fw; } case 2 -> { n2 = t; u2 = fu; w2 = fw; } default -> { n3 = t; u3 = fu; w3 = fw; } }
        }
        double[] r = this.q;
        double tx = r[j + 3], ty = r[j + 4], tz = r[j + 5];
        if (i >= 0) { tx -= r[i + 3]; ty -= r[i + 4]; tz -= r[i + 5]; }
        if (!any || (tx * tx + tz * tz) + ty * ty > TURNED * TURNED || gone > OFF * OFF) { on[k] = false; dirty = true; return; }
        // u x w = n: moment about n is ru fw - rw fu, about u is rw fn, about w is -ru fn
        double fn = (n0 + n1) + (n2 + n3), fu = (u0 + u1) + (u2 + u3), fw = (w0 + w1) + (w2 + w3);
        double mn = .5 * (((w0 - w1) + (w2 - w3)) - ((u0 - u1) - (u2 - u3))), mu = .5 * ((n0 - n1) - (n2 - n3)), mw = -.5 * ((n0 - n1) + (n2 - n3));
        double[] o = lean;
        double fx, fy, fz, gx, gy, gz;
        if (ax == 0) { fx = fn; fy = fu; fz = fw; gx = mn; gy = mu; gz = mw; } else if (ax == 1) { fy = fn; fz = fu; fx = fw; gy = mn; gz = mu; gx = mw; } else { fz = fn; fx = fu; fy = fw; gz = mn; gx = mu; gy = mw; }
        if (i >= 0) near(i, 1, ax, fx, fy, fz, gx, gy, gz, o);
        near(j, -1, ax, fx, fy, fz, gx, gy, gz, o);
    }

    // ---- what falls on what stands ----

    /** What has come loose falls on what stands below it and lies there: its blow and then its weight. A plain stand-in for the part of the engine that moves pieces (each block by itself, no turning); false: it vanishes. */
    static boolean DROPS = !Boolean.getBoolean("vanish");
    /** s over which a heap of rubble gives its blow (est.). */
    static double SOFT = .02;
    private static final class Piece { int x, z; double ax, y, az, vx, vy, vz, kg; }
    private final List<Piece> air = new ArrayList<>();
    private final Long2IntOpenHashMap who;
    /** By block: blow still to be given, N s, and what lies on it, kg, in whole numbers. */
    private final long[] blow, lies;
    private double looked;
    private final double[] extra;

    private void drop(int i) {
        if (!DROPS) return;
        loosen(x[i], y[i], z[i], mass[i], v[6 * i], v[6 * i + 1], v[6 * i + 2]);
    }
    private void loosen(int x, int y, int z, double kg, double vx, double vy, double vz) { Piece p = new Piece(); p.x = x; p.z = z; p.y = y; p.kg = kg; p.vx = vx; p.vy = vy; p.vz = vz; air.add(p); }

    private void falls() {
        double h = time - looked;
        looked = time;
        // what lay on a block that is gone falls on
        for (int i = 0; i < n; i++) if (!here[i] && lies[i] != 0) { loosen(x[i], y[i], z[i], lies[i] / QUANT, 0, 0, 0); lies[i] = 0; }
        for (Iterator<Piece> it = air.iterator(); it.hasNext(); ) {
            Piece p = it.next();
            p.vy -= G * h;
            int cx = p.x + (int) Math.rint(p.ax + p.vx * h), cz = p.z + (int) Math.rint(p.az + p.vz * h), row = (int) Math.ceil(p.y);
            int wall = who.get(key(cx, row, cz));
            if (wall >= 0 && here[wall] && (cx != p.x + (int) Math.rint(p.ax) || cz != p.z + (int) Math.rint(p.az))) { p.vx = p.vz = 0; cx = p.x + (int) Math.rint(p.ax); cz = p.z + (int) Math.rint(p.az); }
            p.ax += p.vx * h; p.az += p.vz * h;
            double to = p.y + p.vy * h;
            boolean down = false;
            for (int r = row - 1; r >= (int) Math.floor(to) && r >= 0; r--) {
                int i = who.get(key(cx, r, cz));
                if (i < 0 || !here[i]) continue;
                blow[i] += (long) (p.kg * -p.vy * QUANT);
                lies[i] += (long) (p.kg * QUANT);
                down = true;
                last = time;
                break;
            }
            p.y = to;
            if (down || to <= -1) it.remove();
        }
        if (!air.isEmpty()) last = time;
    }

    // ---- what hangs on nothing ----

    private int[] parts() {
        int[] up = new int[n];
        for (int i = 0; i < n; i++) up[i] = i;
        for (int k = 0; k < m; k++) if (on[k] && a[k] >= 0) { int i = root(up, a[k]), j = root(up, b[k]); if (i != j) up[Math.max(i, j)] = Math.min(i, j); }
        return up;
    }
    private static int root(int[] up, int i) { while (up[i] != i) i = up[i] = up[up[i]]; return i; }

    public void take(int i) {
        here[i] = false;
        for (int c = first[i]; c < first[i + 1]; c++) { int k = adj[c]; on[k] = false; }
        dirty = true;
        last = time;
    }

    /** s over which a block that is mined lets go of its neighbours (est.; a pick takes longer). What a blast takes is gone at once. */
    static double PICK = num("pick", .25);
    private record Fade(double from, int[] at, long[] push) {}
    private final List<Fade> fades = new ArrayList<>();
    private final long[] ghost;

    /** Taken by hand, all of them together: what they gave their neighbours dies away over {@link #PICK}. */
    public void mine(Collection<Integer> l) {
        Set<Integer> gone = new HashSet<>(l);
        for (int i = 0; i < 6 * n; i++) qv[i] = found[i] + q[i] + RING * v[i];
        Arrays.fill(sum, 0);
        Set<Integer> beside = new TreeSet<>();
        for (int i : l) for (int c = first[i]; c < first[i + 1]; c++) { int k = adj[c], j = a[k] == i ? b[k] : a[k]; if (on[k] && j >= 0 && !gone.contains(j)) { ask(k); beside.add(j); } }
        int[] at = beside.stream().mapToInt(i -> i).toArray();
        long[] push = new long[6 * at.length];
        for (int i = 0; i < at.length; i++) System.arraycopy(sum, 6 * at[i], push, 6 * i, 6);
        fades.add(new Fade(time, at, push));
        for (int i : l) take(i);
    }
    /** A box mined away; how many blocks. */
    public int mine(int[] o) { List<Integer> l = new ArrayList<>(); for (int i = 0; i < n; i++) if (here[i] && Door.in(this, i, o)) l.add(i); mine(l); return l.size(); }
    private void fade() {
        Arrays.fill(ghost, 0);
        for (Iterator<Fade> it = fades.iterator(); it.hasNext(); ) {
            Fade f = it.next();
            double left = 1 - (time - f.from) / PICK;
            if (left <= 0) { it.remove(); continue; }
            last = time;
            for (int i = 0; i < f.at.length; i++) for (int c = 0; c < 6; c++) ghost[6 * f.at[i] + c] += (long) (f.push[6 * i + c] * left);
        }
    }

    int at2(int x, int y, int z) { return who.get(key(x, y, z)); }
    public int at(int px, int py, int pz) { for (int i = 0; i < n; i++) if (x[i] == px && y[i] == py && z[i] == pz) return i; return -1; }

    /** What has no way to the ground is let go. A hold in the air stays with the larger part. */
    public void release() {
        if (!dirty) return;
        dirty = false;
        int[] up = parts(), many = new int[n], low = new int[n];
        boolean[] stands = new boolean[n];
        Arrays.fill(low, Integer.MAX_VALUE);
        for (int i = 0; i < n; i++) if (here[i]) { int r = root(up, i); many[r]++; low[r] = Math.min(low[r], y[i]); }
        for (int k = 0; k < m; k++) if (on[k] && a[k] < 0) stands[root(up, b[k])] = true;
        // the largest part keeps the hold, of equal ones the one that reaches lowest; where that is equal too, all of them: no choice by number
        long[] best = new long[n];
        for (int i = 0; i < n; i++) if (here[i] && body[i] >= 0) { int r = root(up, i); best[body[i]] = Math.max(best[body[i]], (long) many[r] << 32 | 0x7FFFFFFF - low[r]); }
        for (int i = 0; i < n; i++) if (here[i]) {
            int r = root(up, i);
            held[i] = !torn[i] && body[i] >= 0 && best[body[i]] == ((long) many[r] << 32 | 0x7FFFFFFF - low[r]);
            if (held[i]) stands[r] = true;
        }
        for (int i = 0; i < n; i++) if (here[i] && !stands[root(up, i)]) { fell.add(i); drop(i); take(i); }
        dirty = false;
    }

    /** Until nothing has given for {@code quiet} s, or so long in all. */
    public void run(double quiet, double most) {
        while (time < most && time - last < quiet) turn();
        release();
    }

    /** A step, and two hundred times a second a look at what hangs on nothing and whether all is over: no joint has spent anything, and what no whole joint ties to the ground lies still. What only sways is over. */
    public void turn() {
        // while anything gives, what has come loose goes at once: a board thrown by a blast is half a block away in the time of ten steps, and the gas behind it out
        if (steps % look == 0 || gain > 0 && steps % 2 == 0) {
            release();
            if (DROPS) falls();
            if (loose() | gain > 1e-5) last = time;
            gain = 0;
        }
        step();
    }
    private final long look;
    static int LOOK = Integer.getInteger("look", 10);
    private double gain;
    /** m/s: what moves slower has come to rest. */
    static final double STILL = .005;

    /** Tied to the ground by joints that have hardly begun to open ({@link #FLOWS}): what sways there runs off into the ground and dies ({@link #CALM}); what has cracked free of it keeps its motion ({@link #FREE}). */
    private final boolean[] tied;
    /** What has cracked free: this share of whatever is out of balance is lost while it speeds a block up, and added while it slows it down (local damping, as in the block codes UDEC and PFC): a sway dies in a few swings, a fall is only so much slower. */
    /** A joint that has spent more of its way than this is flowing and ties nothing. */
    static double FLOWS = num("flows", .1);
    static double FREE = num("free", .3);

    private final boolean[] left;
    /** Its hold in the air has given: it was pushed from its place with more than {@link #PROOF} times its weight. */
    private final boolean[] torn;
    private boolean loose() {
        int[] up = new int[n + 1];
        for (int i = 0; i <= n; i++) up[i] = i;
        for (int k = 0; k < m; k++) if (on[k]) {
            int c = 4 * k;
            if (!whole[k] && Math.max(Math.max(spent[c], spent[c + 1]), Math.max(spent[c + 2], spent[c + 3])) > FLOWS) continue;
            int i = root(up, a[k] < 0 ? n : a[k]), j = root(up, b[k]);
            if (i != j) up[Math.min(i, j)] = Math.max(i, j);
        }
        // a cracked-free body of which one block has come half a block from its place cannot be shown where it was: it goes as one, whoever moves pieces has it from here
        boolean gone = false;
        for (int i = 0; i < n; i++) if (here[i] && !held[i] && (q[6 * i] * q[6 * i] + q[6 * i + 2] * q[6 * i + 2]) + q[6 * i + 1] * q[6 * i + 1] > OFF * OFF) { int r = root(up, i); if (r != n && up[r] >= 0) { left[r] = true; gone = true; } }
        if (gone) {
            for (int i = 0; i < n; i++) if (here[i] && left[root(up, i)]) { fell.add(i); drop(i); take(i); }
            Arrays.fill(left, false);
        }
        double top = 0;
        for (int i = 0; i < n; i++) if (here[i]) {
            tied[i] = held[i] || root(up, i) == n;
            if (!tied[i]) top = Math.max(top, Math.max(Math.abs(v[6 * i]), Math.max(Math.abs(v[6 * i + 1]), Math.abs(v[6 * i + 2]))));
        }
        // slow is not still: what begins to tip gathers speed
        most = Math.max(most, top);
        boolean grows = false;
        if (time - since > .25) { grows = most > before + 1e-6; before = most; most = 0; since = time; }
        return top > STILL || grows;
    }
    private double most, before, since;

    public Set<Long> lost() { Set<Long> s = new HashSet<>(); for (int i : fell) s.add(Town.key(x[i], y[i], z[i])); return s; }
}
