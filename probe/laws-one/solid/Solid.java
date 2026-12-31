package ua.zentix.destruction.law;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * The law with a direction: blocks are rigid cubes, the faces they share are springs that carry a force and a moment (the rigid body spring model, the applied element method). A joint is judged
 * by what its section bears: pull, crush, shear with friction. {@code cell} above 1: the same on a coarse model, whose nodes are what hangs together in a cell of so many blocks and whose
 * members are the faces between two cells taken as one section that stays plane.
 */
final class Solid {
    /** Young's modulus, pull, crush, cohesion, Pa; section, m2; how far past its limit a joint goes before it is lost. */
    record Mat(double e, double pull, double crush, double hold, double area, double gives) {}

    static final double G = 9.81, RUB = .6;
    /** Set so that a course of one block sticking out, loaded by a brick block on each, breaks half a block past today's reach (4 for brick and boards, 6 for concrete and logs): est., game numbers. */
    static final Map<String, Mat> MATS = Map.ofEntries(mat("brick", 1.5e9, 536e3, 2.5), mat("masonry", 1.8e9, 661e3, 2.5), mat("concrete", 6e9, 1156e3, 10), mat("boards", .5e9, 286e3, 10), mat("log", 2.5e9, 745e3, 10), mat("roof", 1e9, 340e3, 4), mat("goods", .3e9, 190e3, 4), mat("metal", 6e9, 2900e3, 10),
        mat("rock", 8e9, 1900e3, 2.5), mat("terracotta", 1.5e9, 661e3, 2.5), mat("soil", .2e9, 112e3, 2.5), mat("glass", .05e9, 33e3, 1.5), mat("door", .05e9, 33e3, 1.5), mat("firm", 8e9, 1e9, 10), Map.entry("fence", new Mat(1e9, 700e3, 7e6, 700e3, .15, 10)));

    private static Map.Entry<String, Mat> mat(String n, double e, double pull, double gives) {
        return Map.entry(n, new Mat(e, pull, 10 * pull, pull, 1, gives));
    }

    static double strength = 1;
    /** How a joint past its limit goes: times what its material gives before it is lost; only those within this share of the worst give at once. */
    static double tough = Double.parseDouble(System.getProperty("tough", "1")), worstFirst = .9;
    /** Above 0: every block's own inertia is a spring of 4 m / dt2 to where it stands, a step of so many seconds (Newmark). */
    static double step;
    /** Exact answers from a factor kept over many losses (Direct); the worst joint gives first only among those so many blocks round it, 0: in the whole building. */
    static boolean direct;
    static int round;
    Direct factor;
    int factors;

    final int[] x, y, z;
    final Stuff[] stuff;
    final int n, faces, cell;
    final Grid g;
    final boolean[] here, on;
    final double[] mass;
    /** What is left of a joint's stiffness along, across and in bending. */
    final float[] along, across, bend;
    /** What a joint bore when it was proven, over what its material bears: pull, crush, shear; 1 for most. */
    final float[][] proven = new float[3][];
    private final double[] pull, crush, hold, lever, area;
    private final float[] kn, ks, kt, kb;
    final double[] q, f;
    Grid work;
    double[] wq;
    int rounds, solves, changed;
    int usual, last;
    int hung;
    /** Springs from here on are the blocks' own mass and hold nothing up. */
    int inertia;
    private final int[] cellOf;

    static boolean part(Stuff s) {
        return s != null && s.form() != Stuff.Form.VOID && MATS.containsKey(s.name()) && !(s.form() == Stuff.Form.LOOSE && s.hold().weight() == 0);
    }

    /** {@code at}: blocks x, y, z; the ground is y below 0. {@code rods}: straight bars between two blocks for hand sums, {a, b, stiffness along, pull}. */
    Solid(Cells c, List<int[]> at, int cell, double[]... rods) {
        List<int[]> in = new ArrayList<>();
        for (int[] b : at) if (part(c.at(b[0], b[1], b[2]))) in.add(b);
        n = in.size();
        this.cell = cell;
        x = new int[n];
        y = new int[n];
        z = new int[n];
        stuff = new Stuff[n];
        mass = new double[n];
        here = new boolean[n];
        Arrays.fill(here, true);
        it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap who = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap(n);
        who.defaultReturnValue(-1);
        double[] px = new double[n], py = new double[n], pz = new double[n];
        int[] cx = new int[n], cy = new int[n], cz = new int[n];
        // counted from the building's own corner: where it stands is no part of the answer
        int lowX = in.stream().mapToInt(b -> b[0]).min().orElse(0), lowZ = in.stream().mapToInt(b -> b[2]).min().orElse(0);
        for (int i = 0; i < n; i++) {
            int[] b = in.get(i);
            x[i] = b[0];
            y[i] = b[1];
            z[i] = b[2];
            px[i] = b[0] - lowX + .5;
            py[i] = b[1] + .5;
            pz[i] = b[2] - lowZ + .5;
            cx[i] = b[0] - lowX + 4096;
            cy[i] = b[1] + 4096;
            cz[i] = b[2] - lowZ + 4096;
            stuff[i] = c.at(b[0], b[1], b[2]);
            mass[i] = stuff[i].mass();
            who.put(Town.key(b[0], b[1], b[2]), i);
        }
        int[] a = new int[9 * n + rods.length], b = new int[a.length];
        double[] nx = new double[a.length], ny = nx.clone(), nz = nx.clone(), len = nx.clone();
        int m = 0;
        for (int i = 0; i < n; i++) {
            for (int[] o : Frame.SIDE) {
                int j = who.get(Town.key(x[i] + o[0], y[i] + o[1], z[i] + o[2]));
                boolean ground = o[1] == -1 && y[i] == 0;
                if (j < 0 && !ground || j >= 0 && j < i) continue;
                a[m] = i;
                b[m] = ground ? -1 : j;
                nx[m] = o[0];
                ny[m] = o[1];
                nz[m] = o[2];
                len[m++] = 1;
            }
            for (int[] o : Frame.EDGE) {
                int j = who.get(Town.key(x[i] + o[0], y[i] + o[1], z[i] + o[2]));
                if (j <= i) continue;
                boolean corner = o[0] != 0 && who.get(Town.key(x[i] + o[0], y[i], z[i])) >= 0 || o[1] != 0 && who.get(Town.key(x[i], y[i] + o[1], z[i])) >= 0 || o[2] != 0 && who.get(Town.key(x[i], y[i], z[i] + o[2])) >= 0;
                if (corner) continue;
                double l = Math.sqrt(2);
                a[m] = i;
                b[m] = j;
                nx[m] = o[0] / l;
                ny[m] = o[1] / l;
                nz[m] = o[2] / l;
                len[m++] = l;
            }
        }
        int bars = m;
        for (double[] rod : rods) {
            int i = (int) rod[0], j = (int) rod[1];
            double dx = x[j] - x[i], dy = y[j] - y[i], dz = z[j] - z[i], l = Math.sqrt(dx * dx + dy * dy + dz * dz);
            a[m] = i;
            b[m] = j;
            nx[m] = dx / l;
            ny[m] = dy / l;
            nz[m] = dz / l;
            len[m++] = l;
        }
        // what hangs in the air is held where it hangs: by one block near its middle for every 16
        int[] own = new int[n];
        int[] fix = hover ? hovers(m, a, b) : hang(m, a, b);
        body = hover ? bodies : null;
        a = Arrays.copyOf(a, m + fix.length);
        b = Arrays.copyOf(b, m + fix.length);
        hung = fix.length;
        for (int k = 0; k < fix.length; k++) {
            a[m + k] = fix[k];
            b[m + k] = -1;
        }
        faces = m;
        m += fix.length;
        int still = m;
        inertia = m;
        if (step > 0) {
            a = Arrays.copyOf(a, m + n);
            b = Arrays.copyOf(b, m + n);
            for (int i = 0; i < n; i++) {
                a[m] = i;
                b[m++] = -1;
            }
        }
        float[] arm = new float[6 * m];
        kn = new float[m];
        ks = new float[m];
        kt = new float[m];
        kb = new float[m];
        area = new double[m];
        lever = new double[m];
        pull = new double[m];
        crush = new double[m];
        hold = new double[m];
        gives = new double[m];
        for (int e = 0; e < m; e++) {
            Mat u = MATS.get(stuff[a[e]].name()), v = b[e] < 0 ? u : MATS.get(stuff[b[e]].name());
            double s = Math.min(u.area, v.area) * (e < faces && len[e] > 1.2 ? .25 : 1), mod = 2 * u.e * v.e / (u.e + v.e), l = e < faces ? len[e] : 1, half = e < faces ? len[e] / 2 : 0;
            area[e] = s;
            lever[e] = Math.pow(s, 1.5) / 6;
            kn[e] = (float) (mod * s / l);
            ks[e] = kn[e] * .35f;
            kb[e] = (float) (mod * s * s / 12 / l);
            kt[e] = kb[e] * .7f;
            pull[e] = Math.min(u.pull, v.pull) * strength;
            crush[e] = Math.min(u.crush, v.crush) * strength;
            hold[e] = Math.min(u.hold, v.hold) * strength;
            gives[e] = Math.max(1.05, Math.min(u.gives, v.gives) * tough);
            if (e >= still) {
                kn[e] = ks[e] = (float) (4 * mass[a[e]] / step / step);
                kt[e] = kb[e] = kn[e] / 6;
            }
            if (e >= bars && e < faces) {
                double[] rod = rods[e - bars];
                kn[e] = (float) rod[2];
                ks[e] = kt[e] = kb[e] = 0;
                pull[e] = crush[e] = rod[3];
                area[e] = 1;
            }
            for (int k = 0; k < 3; k++) {
                double d = k == 0 ? nx[e] : k == 1 ? ny[e] : nz[e];
                arm[6 * e + k] = (float) (d * half);
                arm[6 * e + 3 + k] = (float) (-d * half);
            }
        }
        g = new Grid(n, px, py, pz, cx, cy, cz, m, Arrays.copyOf(a, m), Arrays.copyOf(b, m), arm);
        g.bars = bars;
        g.barsTo = faces;
        g.nx = new float[m];
        g.ny = new float[m];
        g.nz = new float[m];
        for (int e = 0; e < m; e++) {
            g.nx[e] = (float) nx[Math.min(e, nx.length - 1)];
            g.ny[e] = (float) ny[Math.min(e, nx.length - 1)];
            g.nz[e] = (float) nz[Math.min(e, nx.length - 1)];
        }
        g.kn = kn.clone();
        g.ks = ks.clone();
        g.kt = kt.clone();
        g.kb = kb.clone();
        on = new boolean[m];
        Arrays.fill(on, true);
        along = ones(m);
        across = ones(m);
        bend = ones(m);
        for (int k = 0; k < 3; k++) proven[k] = ones(m);
        q = new double[6 * n];
        f = new double[6 * n];
        cellOf = own;
        weigh(0, 0);
        build();
    }

    private final double[] gives;

    private static float[] ones(int m) {
        float[] v = new float[m];
        Arrays.fill(v, 1);
        return v;
    }

    private int[] hang(int m, int[] a, int[] b) {
        int[] up = new int[n];
        for (int i = 0; i < n; i++) up[i] = i;
        boolean[] ground = new boolean[n];
        for (int e = 0; e < m; e++) if (b[e] >= 0) {
            int i = root(up, a[e]), j = root(up, b[e]);
            if (i != j) up[Math.max(i, j)] = Math.min(i, j);
        }
        for (int e = 0; e < m; e++) if (b[e] < 0) ground[root(up, a[e])] = true;
        Map<String, double[]> parts = new java.util.TreeMap<>();
        for (int pass = 0; pass < 2; pass++) for (int i = 0; i < n; i++) if (!ground[root(up, i)]) {
            double[] p = parts.computeIfAbsent(root(up, i) + " " + (x[i] >> 4) + " " + (z[i] >> 4), k -> new double[]{0, 0, 0, 0, 1e18, -1});
            if (pass == 0) {
                p[0] += x[i];
                p[1] += y[i];
                p[2] += z[i];
                p[3]++;
            } else {
                double d = Math.pow(x[i] - p[0] / p[3], 2) + Math.pow(y[i] - p[1] / p[3], 2) + Math.pow(z[i] - p[2] / p[3], 2);
                if (d < p[4]) {
                    p[4] = d;
                    p[5] = i;
                }
            }
        }
        return parts.values().stream().mapToInt(p -> (int) p[5]).toArray();
    }

    /** What hangs in the air as found is held by the place itself, every block by its share. When it is cut the hold stays with the larger part. */
    static boolean hover;
    int[] body;
    private int[] bodies;
    private int[] hovers(int m, int[] a, int[] b) {
        int[] up = new int[n];
        for (int i = 0; i < n; i++) up[i] = i;
        boolean[] ground = new boolean[n];
        for (int e = 0; e < m; e++) if (b[e] >= 0) { int i = root(up, a[e]), j = root(up, b[e]); if (i != j) up[Math.max(i, j)] = Math.min(i, j); }
        for (int e = 0; e < m; e++) if (b[e] < 0) ground[root(up, a[e])] = true;
        bodies = new int[n];
        for (int i = 0; i < n; i++) bodies[i] = ground[root(up, i)] ? -1 : root(up, i);
        return java.util.stream.IntStream.range(0, n).filter(i -> bodies[i] >= 0).toArray();
    }
    private void parted() {
        int[] up = new int[n], many = new int[n];
        for (int i = 0; i < n; i++) up[i] = i;
        for (int e = 0; e < faces; e++) if (on[e] && g.b[e] >= 0) { int i = root(up, g.a[e]), j = root(up, g.b[e]); if (i != j) up[Math.max(i, j)] = Math.min(i, j); }
        for (int i = 0; i < n; i++) if (here[i]) many[root(up, i)]++;
        Map<Integer, Integer> keeps = new java.util.TreeMap<>();
        for (int i = 0; i < n; i++) if (here[i] && body[i] >= 0) keeps.merge(body[i], root(up, i), (p, q) -> many[q] > many[p] ? q : p);
        for (int e = faces; e < inertia; e++) { int i = g.a[e]; if (on[e] && here[i] && keeps.get(body[i]) != root(up, i)) cut(e); }
    }

    private static int root(int[] up, int i) {
        while (up[i] != i) i = up[i] = up[up[i]];
        return i;
    }

    int at(int px, int py, int pz) {
        for (int i = 0; i < n; i++) if (x[i] == px && y[i] == py && z[i] == pz) return i;
        return -1;
    }

    /** The load: weight, and the same mass pushed along x and z by so many g. */
    void weigh(double gx, double gz) {
        Arrays.fill(f, 0);
        for (int i = 0; i < n; i++) if (here[i]) {
            f[6 * i] = gx * mass[i] * G;
            f[6 * i + 1] = -mass[i] * G;
            f[6 * i + 2] = gz * mass[i] * G;
        }
    }

    void build() {
        changed = 0;
        usual = 0;
        for (int e = 0; e < g.m; e++) set(e);
        work = cell == 1 ? g : g.coarser(cell, 0);
        if (direct) {
            for (int i = 0; i < n; i++) g.diagonal(i);
            factor = new Direct(g);
            factors++;
        } else work.deepen(2, true);
        wq = cell == 1 ? q : new double[6 * work.n];
    }

    private void set(int e) {
        g.kn[e] = on[e] ? kn[e] * along[e] : 0;
        g.ks[e] = on[e] ? ks[e] * across[e] : 0;
        g.kt[e] = on[e] ? kt[e] * across[e] : 0;
        g.kb[e] = on[e] ? kb[e] * bend[e] : 0;
    }

    /** Works out how all moves under {@link #f}, from where it was. */
    int solve(double fine) {
        // the coarser levels are worth making anew when enough has changed: they cost about what five rounds do
        if (changed > 0 && (direct ? last > most1 : cell > 1 || changed > 30 || last > usual * 1.5 + 5)) build();
        int it = last = rounds(fine);
        if (usual == 0) usual = it;
        solves++;
        if (cell > 1) for (int i = 0; i < n; i++) {
            int k = g.into[i], c = 6 * k, o = 6 * i;
            double rx = g.px[i] - work.px[k], ry = g.py[i] - work.py[k], rz = g.pz[i] - work.pz[k];
            q[o] = wq[c] + wq[c + 4] * rz - wq[c + 5] * ry;
            q[o + 1] = wq[c + 1] + wq[c + 5] * rx - wq[c + 3] * rz;
            q[o + 2] = wq[c + 2] + wq[c + 3] * ry - wq[c + 4] * rx;
            System.arraycopy(wq, c + 3, q, o + 3, 3);
        }
        return it;
    }

    private int rounds(double fine) {
        int s = 6 * work.n;
        double[] load = f;
        if (cell > 1) {
            load = new double[s];
            for (int i = 0; i < n; i++) {
                int k = g.into[i], c = 6 * k, o = 6 * i;
                double rx = g.px[i] - work.px[k], ry = g.py[i] - work.py[k], rz = g.pz[i] - work.pz[k];
                for (int d = 0; d < 6; d++) load[c + d] += f[o + d];
                load[c + 3] += ry * f[o + 2] - rz * f[o + 1];
                load[c + 4] += rz * f[o] - rx * f[o + 2];
                load[c + 5] += rx * f[o + 1] - ry * f[o];
            }
        }
        double[] r = new double[s], z = new double[s], p = new double[s], ap = new double[s];
        work.times(wq, r);
        double all = 0, off = 0;
        for (int i = 0; i < s; i++) {
            boolean gone = work.inv[21 * (i / 6)] == 0;
            r[i] = gone ? 0 : load[i] - r[i];
            all += load[i] * load[i];
            off += r[i] * r[i];
        }
        double rz = 0;
        int it = 0;
        for (; it < 600 && off > fine * fine * all; it++) {
            if (direct) {
                System.arraycopy(r, 0, z, 0, s);
                factor.solve(z);
            } else work.cycle(r, z);
            double now = 0;
            for (int i = 0; i < s; i++) now += r[i] * z[i];
            double be = it == 0 ? 0 : now / rz;
            rz = now;
            for (int i = 0; i < s; i++) p[i] = z[i] + be * p[i];
            work.times(p, ap);
            double pap = 0;
            for (int i = 0; i < s; i++) pap += p[i] * ap[i];
            if (!(pap > 0)) break;
            double al = rz / pap;
            off = 0;
            for (int i = 0; i < s; i++) {
                wq[i] += al * p[i];
                r[i] -= al * ap[i];
                off += r[i] * r[i];
            }
        }
        rounds += it;
        return it;
    }

    /** Force along the joint (pull above 0), across it, twist, bending in both of its own axes. */
    double[] felt(int e, double[] w) {
        g.joint(e, q, w);
        if (cell > 1) {
            int o = g.of[e];
            if (o < 0) return null;
            for (int k = 0; k < 6; k++) w[k] *= work_eased(o);
        }
        double x = g.nx[e], y = g.ny[e], z = g.nz[e], n = w[0] * x + w[1] * y + w[2] * z, t = w[3] * x + w[4] * y + w[5] * z;
        double vx = w[0] - n * x, vy = w[1] - n * y, vz = w[2] - n * z, bx = w[3] - t * x, by = w[4] - t * y, bz = w[5] - t * z;
        boolean straight = Math.abs(x) + Math.abs(y) + Math.abs(z) < 1.01;
        double bent = straight ? Math.abs(bx) + Math.abs(by) + Math.abs(bz) : Math.sqrt(bx * bx + by * by + bz * bz);
        return new double[]{n, Math.sqrt(vx * vx + vy * vy + vz * vz), Math.abs(t), bent};
    }

    private double work_eased(int o) {
        return g.eased[o];
    }

    /** Shares of what the joint bears: pull, crush, shear. */
    double[] shares(int e, double[] w) {
        double[] v = felt(e, w);
        if (v == null) return null;
        if (lever[e] == 0 || kb[e] == 0) return new double[]{Math.max(0, v[0]) / pull[e], Math.max(0, -v[0]) / crush[e], 0, 0};
        double pressed = Math.max(0, -v[0]) / area[e], b = v[3] / lever[e];
        return new double[]{(b + v[0] / area[e]) / (pull[e] * proven[0][e]), (b - v[0] / area[e]) / (crush[e] * proven[1][e]), (v[1] / area[e] + v[2] / lever[e] * .8) / (hold[e] * proven[2][e] + RUB * pressed), b / (pull[e] * proven[0][e] + pressed)};
    }

    double worst() {
        double most = 0;
        double[] w = new double[6];
        for (int e = 0; e < faces; e++) if (on[e]) {
            double[] s = shares(e, w);
            if (s != null) most = Math.max(most, Math.max(s[0], Math.max(s[1], s[2])));
        }
        return most;
    }

    /** What stands is proven to stand: a joint bears at least {@code margin} times what it bears now. How many need more than their material gives. */
    int prove(double margin) {
        int over = 0;
        double[] w = new double[6];
        for (int e = 0; e < faces; e++) if (on[e]) {
            double[] s = shares(e, w);
            if (s == null) continue;
            boolean more = false;
            for (int k = 0; k < 3; k++) if (s[k] * margin > 1) {
                more |= s[k] > 1;
                proven[k][e] *= (float) (s[k] * margin);
            }
            if (more) over++;
        }
        return over;
    }

    void take(int i) {
        here[i] = false;
        for (int k = 0; k < 6; k++) f[6 * i + k] = q[6 * i + k] = 0;
        for (int c = g.first[i]; c < g.first[i + 1]; c++) if (on[g.adj[c]]) cut(g.adj[c]);
        g.diagonal(i);
    }

    private void cut(int e) {
        on[e] = false;
        soften(e);
    }

    private void soften(int e) {
        set(e);
        changed++;
        g.diagonal(g.a[e]);
        if (g.b[e] >= 0) g.diagonal(g.b[e]);
    }

    /** Lets go of what has no way to the ground; how many. */
    int release(List<Integer> fell) {
        if (body != null) parted();
        boolean[] seen = new boolean[n];
        int[] s = new int[n];
        int t = 0;
        for (int e = 0; e < inertia; e++) if (on[e] && g.b[e] < 0 && !seen[g.a[e]]) {
            seen[g.a[e]] = true;
            s[t++] = g.a[e];
        }
        for (int k = 0; k < t; k++) for (int c = g.first[s[k]]; c < g.first[s[k] + 1]; c++) {
            int e = g.adj[c];
            if (!on[e] || g.b[e] < 0) continue;
            int j = g.a[e] == s[k] ? g.b[e] : g.a[e];
            if (!seen[j]) {
                seen[j] = true;
                s[t++] = j;
            }
        }
        int many = 0;
        for (int i = 0; i < n; i++) if (here[i] && !seen[i]) {
            take(i);
            fell.add(i);
            many++;
        }
        return many;
    }

    private double[][] kept;
    /** What a joint bears: pull, crush, shear, Pa, with its proof; its section and lever. */
    double[] limits(int e) {
        if (kept == null) kept = new double[faces][];
        double[] k = kept[e];
        if (k == null) kept[e] = k = new double[]{pull[e] * proven[0][e], crush[e] * proven[1][e], hold[e] * proven[2][e], area[e], lever[e]};
        return k;
    }
    /** As stiff again as it was: two faces that lie on each other. */
    void whole(int e) {
        on[e] = true;
        along[e] = across[e] = bend[e] = 1;
        set(e);
    }
    /** Its stiffness divided so along, across and in bending; lost when little is left. The nodes' own inverses are not kept up: for {@link Quick}. */
    void soften(int e, double n, double v, double b) {
        along[e] /= (float) n;
        across[e] /= (float) v;
        bend[e] /= (float) b;
        if (Math.min(along[e], Math.min(across[e], bend[e])) < 1 / gives[e]) on[e] = false;
        set(e);
    }

    /** Every joint past its limit gives by what it is past; whether one did. For {@link Timed}, where time says what is first. */
    boolean give() {
        boolean any = false;
        double[] w = new double[6];
        for (int e = 0; e < faces; e++) if (on[e]) {
            double[] s = shares(e, w);
            if (s == null || s[0] <= 1.02 && s[1] <= 1.02 && s[2] <= 1.02) continue;
            double n = 1, v = 1, b = 1;
            if (s[0] > 1.02) {
                boolean pulled = felt(e, w)[0] > 0;
                if (pulled) n = s[0];
                b = Math.max(1, pulled ? s[0] : s[3]);
            }
            if (s[1] > 1.02) {
                n = Math.max(n, s[1]);
                b = Math.max(b, s[1]);
            }
            if (s[2] > 1.02) v = s[2];
            along[e] /= (float) n;
            across[e] /= (float) v;
            bend[e] /= (float) b;
            if (Math.min(along[e], Math.min(across[e], bend[e])) < 1 / gives[e]) cut(e);
            else soften(e);
            any |= n > 1 || v > 1 || b > 1;
        }
        return any;
    }

    /** The worst share among joints whose first ends lie within {@link #round} blocks. */
    private double nearest(List<double[]> gave, double[] o) {
        double most = 0;
        int e = (int) o[0], r = 2 * round;
        for (double[] p : gave) {
            int d = (int) p[0];
            if (Math.abs(mid(x, e) - mid(x, d)) <= r && Math.abs(mid(y, e) - mid(y, d)) <= r && Math.abs(mid(z, e) - mid(z, d)) <= r) most = Math.max(most, p[4]);
        }
        return most;
    }

    /** Twice where the joint is; the ground lies half a block below. */
    private int mid(int[] v, int e) {
        return v[g.a[e]] + (g.b[e] >= 0 ? v[g.b[e]] : v[g.a[e]] - (v == y ? 1 : 0));
    }

    boolean unsettled;
    static int most1 = 12;
    static int most = 400;

    /** Joints past their limit give and break, what they held falls, until all that is left stands. */
    List<Integer> run(double fine) {
        List<Integer> fell = new ArrayList<>();
        double[] w = new double[6];
        for (int k = 0; k < most; k++) {
            release(fell);
            solve(fine);
            boolean any = false;
            double peak = 0;
            List<double[]> gave = new ArrayList<>();
            for (int e = 0; e < faces; e++) if (on[e]) {
                double[] s = shares(e, w);
                if (s == null || s[0] <= 1.02 && s[1] <= 1.02 && s[2] <= 1.02) continue;
                double n = 1, v = 1, b = 1;
                if (s[0] > 1.02) {
                    // pressed together a joint that has cracked goes on bearing by its edge
                    boolean pulled = felt(e, w)[0] > 0;
                    if (pulled) n = s[0];
                    b = Math.max(1, pulled ? s[0] : s[3]);
                }
                if (s[1] > 1.02) {
                    n = Math.max(n, s[1]);
                    b = Math.max(b, s[1]);
                }
                if (s[2] > 1.02) v = s[2];
                gave.add(new double[]{e, n, v, b, Math.max(s[0], Math.max(s[1], s[2]))});
                peak = Math.max(peak, gave.getLast()[4]);
            }
            for (double[] o : gave) {
                if (o[4] < worstFirst * (round > 0 ? nearest(gave, o) : peak)) continue;
                int e = (int) o[0];
                along[e] /= (float) o[1];
                across[e] /= (float) o[2];
                bend[e] /= (float) o[3];
                if (Math.min(along[e], Math.min(across[e], bend[e])) < 1 / gives[e]) cut(e);
                else soften(e);
                any = true;
            }
            if (!any) return fell;
        }
        unsettled = true;
        release(fell);
        return fell;
    }

    /**
     * The answer near an event alone: what lies within {@code r} blocks of it moves, all else stays where it was. {@link #q} is moved so. Returns blocks in it and the greatest force its border
     * takes over, as a share of all that was out of balance: small when nothing farther has to be asked.
     */
    double[] near(int ex, int ey, int ez, int r, double fine) {
        int[] in = new int[n], who = new int[n];
        int c = 0;
        for (int i = 0; i < n; i++) {
            who[i] = -1;
            if (here[i] && Math.abs(x[i] - ex) <= r && Math.abs(y[i] - ey) <= r && Math.abs(z[i] - ez) <= r) {
                who[i] = c;
                in[c++] = i;
            }
        }
        double[] px = new double[c], py = new double[c], pz = new double[c];
        int[] cx = new int[c], cy = new int[c], cz = new int[c], a = new int[9 * c], b = new int[9 * c], from = new int[9 * c];
        int m = 0;
        for (int k = 0; k < c; k++) {
            int i = in[k];
            px[k] = g.px[i];
            py[k] = g.py[i];
            pz[k] = g.pz[i];
            cx[k] = g.cx[i];
            cy[k] = g.cy[i];
            cz[k] = g.cz[i];
            for (int o = g.first[i]; o < g.first[i + 1]; o++) {
                int e = g.adj[o], j = g.a[e] == i ? g.b[e] : g.a[e];
                if (!on[e] || j >= 0 && who[j] >= 0 && g.a[e] != i) continue;
                if (m == a.length) {
                    a = Arrays.copyOf(a, 2 * m);
                    b = Arrays.copyOf(b, 2 * m);
                    from = Arrays.copyOf(from, 2 * m);
                }
                a[m] = k;
                b[m] = j < 0 ? -1 : who[j];
                from[m++] = e;
            }
        }
        float[] arm = new float[6 * m];
        float[][] v = new float[7][m];
        double[] left = new double[6 * c], w = new double[6];
        for (int s = 0; s < m; s++) {
            int e = from[s], side = g.a[e] == in[a[s]] ? 0 : 3;
            System.arraycopy(g.arm, 6 * e + side, arm, 6 * s, 3);
            System.arraycopy(g.arm, 6 * e + 3 - side, arm, 6 * s + 3, 3);
            float[][] of = {g.nx, g.ny, g.nz, g.kn, g.ks, g.kt, g.kb};
            for (int k = 0; k < 7; k++) v[k][s] = of[k][e];
        }
        Grid d = new Grid(c, px, py, pz, cx, cy, cz, m, Arrays.copyOf(a, m), Arrays.copyOf(b, m), arm);
        d.nx = v[0];
        d.ny = v[1];
        d.nz = v[2];
        d.kn = v[3];
        d.ks = v[4];
        d.kt = v[5];
        d.kb = v[6];
        // what is out of balance now
        for (int k = 0; k < c; k++) {
            int i = in[k];
            System.arraycopy(f, 6 * i, left, 6 * k, 6);
            for (int o = g.first[i]; o < g.first[i + 1]; o++) {
                int e = g.adj[o], q0 = 6 * e + (g.a[e] == i ? 0 : 3);
                if (!on[e]) continue;
                g.joint(e, q, w);
                double s = g.a[e] == i ? 1 : -1, rx = g.arm[q0], ry = g.arm[q0 + 1], rz = g.arm[q0 + 2];
                left[6 * k] += s * w[0];
                left[6 * k + 1] += s * w[1];
                left[6 * k + 2] += s * w[2];
                left[6 * k + 3] += s * (w[3] + ry * w[2] - rz * w[1]);
                left[6 * k + 4] += s * (w[4] + rz * w[0] - rx * w[2]);
                left[6 * k + 5] += s * (w[5] + rx * w[1] - ry * w[0]);
            }
        }
        d.deepen(2, true);
        double[] move = new double[6 * c];
        int it = conjugate(d, left, move, fine);
        double off = 0, border = 0;
        for (double l : left) off = Math.max(off, Math.abs(l));
        for (int s = 0; s < m; s++) if (b[s] < 0 && g.b[from[s]] >= 0) {
            d.joint(s, move, w);
            for (double l : w) border = Math.max(border, Math.abs(l));
        }
        for (int k = 0; k < c; k++) for (int o = 0; o < 6; o++) q[6 * in[k] + o] += move[6 * k + o];
        return new double[]{c, border / Math.max(off, 1e-9), it};
    }

    private static int conjugate(Grid d, double[] f, double[] u, double fine) {
        int s = 6 * d.n, it = 0;
        double[] r = f.clone(), z = new double[s], p = new double[s], ap = new double[s];
        double all = 0, off, rz = 0;
        for (double l : f) all += l * l;
        off = all;
        for (; it < 200 && off > fine * fine * all; it++) {
            d.cycle(r, z);
            double now = 0, pap = 0;
            for (int i = 0; i < s; i++) now += r[i] * z[i];
            for (int i = 0; i < s; i++) p[i] = z[i] + (it == 0 ? 0 : now / rz) * p[i];
            rz = now;
            d.times(p, ap);
            for (int i = 0; i < s; i++) pap += p[i] * ap[i];
            if (!(pap > 0)) break;
            off = 0;
            for (int i = 0; i < s; i++) {
                u[i] += rz / pap * p[i];
                r[i] -= rz / pap * ap[i];
                off += r[i] * r[i];
            }
        }
        return it;
    }
}
