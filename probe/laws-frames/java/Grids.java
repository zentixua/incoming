package ua.zentix.destruction.law;

import java.util.*;

/**
 * The air of several lands at once. A piece is a block's room as far as the land owns it; openings inside a land are its own faces; where a craft's block looks out of the craft, the opening goes to whoever owns the places before it. A block of which less than
 * {@link #LEAST} is left belongs to its neighbour and its other faces are shut: so no gas goes through a hull, and a gap narrower than that is none. Openings are made anew each tick from the pose in its middle; rooms go evenly from what they are at its start to what they are at its end.
 */
final class Grids {
    static final double LEAST = Double.parseDouble(System.getProperty("least", ".3"));
    /** Looks a side at each face and block that two lands may share. */
    static final int LOOKS = Integer.getInteger("looks", 4), DOORS = Integer.getInteger("doors", LOOKS);
    /** So far before a face it is asked whose the place is: past the thinnest slice of a block that the looks may miss, and if that is no one's piece, half a block off. Asked right at the face, a door was shut for a tick each time it passed from block to block. */
    static final double[] OUT = {.5 / LOOKS + .03, .6};
    static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    Space s, then, mid;
    final Air air;
    /** By cell: its piece, or -1; its share that is the land's own now and at the tick's end. */
    int[] piece;
    double[] free, freeThen;
    /** What a cell had when its piece was last taken apart. */
    private double[] cm, ce, cs;
    private long[] name = new long[0];
    private final double[] source;
    private final double[] o = new double[3], w = new double[3], n3 = new double[3];
    /** Openings between two lands, and all; looks asked; the time it took. */
    int between, links, looks;
    long ns;
    private int count;
    private double[] tA, tL;
    private int[] tI, tJ;
    private long[] tN;
    private double[][] tW;

    Grids(Space s, double p0, double rho0, double[] source) {
        this.s = s; this.source = source;
        air = new Air(p0, rho0);
        free = new double[s.cells];
        freeThen = new double[s.cells];
        make(0);
        for (int i = 0; i < air.n; i++) { air.mass[i] = rho0 * air.room[i]; air.energy[i] = air.E0 * air.room[i]; }
    }

    private void shares(Space p, double[] to) {
        int q = LOOKS;
        for (int l = 0; l < p.of.length; l++) {
            Land a = p.of[l];
            for (int c = 0; c < a.holds.length; c++) {
                double f = a.holds[c] && !a.wall(c) ? 1 : 0;
                if (f > 0) {
                    int x = a.x(c), y = a.y(c), z = a.z(c);
                    p.at[l].world(x + .5, y + .5, z + .5, w);
                    if (p.near(l, w[0], w[1], w[2], o)) {
                        int in = 0;
                        for (int i = 0; i < q * q * q; i++) { p.at[l].world(x + (i % q + .5) / q, y + (i / q % q + .5) / q, z + (i / q / q + .5) / q, w); if (p.mine(w[0], w[1], w[2], l, o)) in++; }
                        looks += q * q * q;
                        f = in / (double) (q * q * q);
                    }
                }
                to[p.base[l] + c] = f;
            }
        }
    }

    private void link(int i, int j, double area, long id, Stance pi, Stance pj, double wx, double wy, double wz, double di, double dj) {
        if (count == tA.length) { int m = 2 * count; tA = Arrays.copyOf(tA, m); tL = Arrays.copyOf(tL, m); tI = Arrays.copyOf(tI, m); tJ = Arrays.copyOf(tJ, m); tN = Arrays.copyOf(tN, m); for (int c = 0; c < 9; c++) tW[c] = Arrays.copyOf(tW[c], m); }
        tI[count] = i; tJ[count] = j; tA[count] = area; tL[count] = 1; tN[count] = id;
        double[] p = pi.in(wx, wy, wz), q = pj.in(wx, wy, wz);
        for (int c = 0; c < 3; c++) { p[c] = Math.rint(1e12 * p[c]) / 1e12; q[c] = Math.rint(1e12 * q[c]) / 1e12; }
        for (int c = 0; c < 3; c++) { tW[c][count] = p[c]; tW[3 + c][count] = q[c]; }
        tW[6][count] = di; tW[7][count] = dj; tW[8][count] = wy;
        count++;
    }

    /** Anew for the next {@code dt} s: what belongs to whom, pieces and openings; the gas and its motion stay where they are. */
    void make(double dt) {
        long from = System.nanoTime();
        looks = 0;
        // at the place where things are now, which may be before the end of what it was made for
        shares(s, free);
        if (piece != null) apart();
        then = dt > 0 ? s.as(0).as(0) : s;
        for (int l = 0; dt > 0 && l < s.of.length; l++) then.at[l] = s.at[l].later(dt);
        mid = dt > 0 ? s.as(0) : s;
        for (int l = 0; dt > 0 && l < s.of.length; l++) mid.at[l] = s.at[l].later(dt / 2);
        if (dt > 0) shares(then, freeThen); else System.arraycopy(free, 0, freeThen, 0, free.length);
        int n = s.cells;
        // whole pieces first, then what is left of a block goes to the neighbour it has most of a face with
        int[] to = new int[n];
        Arrays.fill(to, -1);
        int p = 0;
        for (int c = 0; c < n; c++) if (Math.min(free[c], freeThen[c]) >= LEAST) to[c] = p++;
        List<Integer> rest = new ArrayList<>();
        for (int c = 0; c < n; c++) if (to[c] < 0 && Math.max(free[c], freeThen[c]) > 0) rest.add(c);
        while (!rest.isEmpty()) {
            List<Integer> left = new ArrayList<>(), got = new ArrayList<>();
            for (int c : rest) {
                int l = s.land(c), best = -1;
                double most = 0, near = 0;
                for (int d = 0; d < 6; d++) {
                    int e = beside(l, c, d);
                    if (e < 0 || to[e] < 0) continue;
                    double f = open(l, c, d) + 1e-3 * Math.min(free[e], freeThen[e]);
                    if (f <= 1e-3 || f < most - 1e-9) continue;
                    // of two alike the one nearer to the charge, not the one a list has first: that one choice made a scene turned by a quarter lose up to 5 other blocks
                    Land a = s.of[l];
                    int b = e - s.base[l];
                    mid.at[l].world(a.x(b) + .5, a.y(b) + .5, a.z(b) + .5, w);
                    double r = Math.rint(1e6 * ((w[0] - source[0]) * (w[0] - source[0]) + (w[1] - source[1]) * (w[1] - source[1]) + (w[2] - source[2]) * (w[2] - source[2])));
                    // and of two as near, by the smallest land's middle: alike then only where the scene itself is
                    double[] h = mid.at[0].at;
                    r += 1e-9 * Math.rint(1e3 * ((w[0] - h[0]) * (w[0] - h[0]) + (w[1] - h[1]) * (w[1] - h[1]) + (w[2] - h[2]) * (w[2] - h[2])));
                    if (f > most + 1e-9 || r < near) { most = f; near = r; best = e; }
                }
                if (best < 0) left.add(c); else { got.add(c); got.add(to[best]); }
            }
            if (got.isEmpty()) {
                // shut in on all sides: with the nearest piece round it, corners too; a pocket of its own would be squeezed to nothing and press like a charge
                for (int c : left) {
                    int l = s.land(c), b = c - s.base[l], best = -1;
                    Land a = s.of[l];
                    double near = 9;
                    for (int i = 0; i < 27; i++) {
                        int x = i % 3 - 1, y = i / 3 % 3 - 1, z = i / 9 - 1, e = a.cell(a.x(b) + x, a.y(b) + y, a.z(b) + z), r = x * x + y * y + z * z;
                        if (e >= 0 && a.holds[e] && to[s.base[l] + e] >= 0 && Math.min(free[s.base[l] + e], freeThen[s.base[l] + e]) >= LEAST && r < near) { near = r; best = to[s.base[l] + e]; }
                    }
                    to[c] = best;
                }
                break;
            }
            for (int i = 0; i < got.size(); i += 2) to[got.get(i)] = got.get(i + 1);
            rest = left;
        }
        double[][] wide = new double[3][p];
        for (int l = 0; l < s.of.length; l++) for (int g = s.base[l]; g < s.base[l + 1]; g++) if (to[g] >= 0 && Math.min(free[g], freeThen[g]) >= LEAST) for (int k = 0; k < 3; k++) wide[k][to[g]] = Math.max(open(l, g, 2 * k), open(l, g, 2 * k + 1));
        for (double[] v : wide) for (int i = 0; i < p; i++) v[i] = Math.max(v[i], .1);
        air.cross = wide;
        tA = new double[4 * p + 64]; tL = new double[tA.length]; tI = new int[tA.length]; tJ = new int[tA.length]; tN = new long[tA.length]; tW = new double[9][tA.length];
        count = 0;
        between = 0;
        for (int l = 0; l < s.of.length; l++) {
            Land a = s.of[l];
            Stance at = mid.at[l];
            for (int c = 0; c < a.holds.length; c++) {
                int g = s.base[l] + c;
                if (to[g] < 0) continue;
                boolean full = Math.min(free[g], freeThen[g]) >= LEAST;
                for (int d = 0; d < 6; d++) {
                    int x = a.x(c) + D[d][0], y = a.y(c) + D[d][1], z = a.z(c) + D[d][2], e = a.cell(x, y, z);
                    if (e >= 0 && a.holds[e]) {
                        int h = s.base[l] + e;
                        if ((d & 1) == 1 || !full || to[h] < 0 || to[h] == to[g] || Math.min(free[h], freeThen[h]) < LEAST) continue;
                        double f = open(l, g, d);
                        if (f > 0) { double[] v = at.out(D[d][0], D[d][1], D[d][2]); link(to[g], to[h], f, (long) (7 * g + d) << 32, at, at, v[0], v[1], v[2], 0, 0); }
                    } else if (!a.craft) {
                        // the sky: always from the lower to the higher place, as in Gas
                        double f = open(l, g, d);
                        if (f <= 0) continue;
                        boolean up = (d & 1) == 0;
                        link(up ? to[g] : -1, up ? -1 : to[g], f, (long) (7 * g + d) << 32, at, at, D[d][0] * (up ? 1 : -1), D[d][1] * (up ? 1 : -1), D[d][2] * (up ? 1 : -1), 0, 0);
                    } else beyond(l, c, d, to);
                }
            }
        }
        piece = to;
        put(p);
        links = count;
        ns = System.nanoTime() - from;
    }

    /** The openings of a craft's face that looks out of it. */
    private void beyond(int l, int c, int d, int[] to) {
        Land a = s.of[l];
        int q = DOORS, g = s.base[l] + c, many = 0;
        int[] who = new int[q * q], times = new int[q * q];
        for (int i = 0; i < q * q; i++) {
            int t = before(a, c, d, (i % q + .5) / q, (i / q + .5) / q, to);
            if (t >= s.base[l] && t < s.base[l + 1]) continue;
            // an earlier land asks by its own face
            if (t >= 0 && t < s.base[l]) continue;
            int piece = t < 0 ? -1 : to[t];
            if (t >= 0 && piece < 0) continue;
            look(a, c, d, (i % q + .5) / q, (i / q + .5) / q, -1e-3, mid.at[l]);
            if (!mid.mine(w[0], w[1], w[2], l, o)) continue;
            int k = 0;
            while (k < many && who[k] != piece) k++;
            if (k == many) { who[many] = piece; times[many++] = 0; }
            times[k]++;
        }
        double[] v = mid.at[l].out(D[d][0], D[d][1], D[d][2]);
        look(a, c, d, .5, .5, 0, mid.at[l]);
        double[] sp = mid.at[l].speed(w[0], w[1], w[2]);
        double goes = sp[0] * v[0] + sp[1] * v[1] + sp[2] * v[2];
        for (int k = 0; k < many; k++) {
            int land = who[k] < 0 ? s.of.length - 1 : landOf(who[k], to);
            double[] so = mid.at[land].speed(w[0], w[1], w[2]);
            link(to[g], who[k], times[k] / (double) (q * q), (long) (7 * g + d) << 32 | k, mid.at[l], mid.at[land], v[0], v[1], v[2], 0, goes - so[0] * v[0] - so[1] * v[1] - so[2] * v[2]);
            between++;
        }
    }
    /** The cell a place of a face looks into. */
    private int before(Land a, int c, int d, double u, double v, int[] to) {
        int t = -1;
        for (double f : OUT) {
            look(a, c, d, u, v, f, mid.at[landIndex(a)]);
            t = mid.whose(w[0], w[1], w[2], o);
            looks++;
            if (t < 0 || to[t] >= 0 || s.wall(t)) return t;
        }
        return t;
    }
    private int landIndex(Land a) { int l = 0; while (s.of[l] != a) l++; return l; }
    private int[] landOfPiece;
    private int landOf(int p, int[] to) {
        if (landOfPiece == null || stale != to) { int m = 0; for (int t : to) m = Math.max(m, t + 1); landOfPiece = new int[m]; for (int c = 0; c < to.length; c++) if (to[c] >= 0) landOfPiece[to[c]] = s.land(c); stale = to; }
        return landOfPiece[p];
    }
    private int[] stale;

    private void look(Land a, int c, int d, double u, double v, double out, Stance at) {
        int k = d / 2;
        double f = (d & 1) == 0 ? 1 + out : -out;
        at.world(a.x(c) + (k == 0 ? f : u), a.y(c) + (k == 1 ? f : k == 0 ? u : v), a.z(c) + (k == 2 ? f : v), w);
    }

    /** Whether an opening is one between two lands. */
    boolean crosses(int l) { int c = (int) (name[l] >>> 32) / 7, d = (int) (name[l] >>> 32) % 7, k = s.land(c); return s.of[k].craft && beside(k, c, d) < 0; }

    /** The same air among other lands, for a craft has come apart or two have become one: what a block holds goes to whoever owns its places now, by looks. Its motion becomes warmth there. */
    Grids over(Space next) {
        Grids g = new Grids(next, air.P0, air.RHO0, source);
        Air to = g.air;
        double kg = to.total(to.mass), j = to.total(to.energy);
        double[] m = new double[to.n], e = new double[to.n], k = new double[to.n], all = new double[air.n], warm = air.energy.clone();
        for (int l = 0; l < air.k; l++) { int t = air.a[l] >= 0 ? air.a[l] : air.b[l]; warm[t] += air.motion[l]; }
        for (int c = 0; c < s.cells; c++) if (piece[c] >= 0) all[piece[c]] += free[c];
        int q = LOOKS;
        for (int l = 0; l < s.of.length; l++) for (int c = 0; c < s.of[l].holds.length; c++) {
            int p = piece[s.base[l] + c];
            if (p < 0 || free[s.base[l] + c] <= 0) continue;
            Land a = s.of[l];
            int[] who = new int[q * q * q];
            int in = 0;
            for (int i = 0; i < who.length; i++) {
                s.at[l].world(a.x(c) + (i % q + .5) / q, a.y(c) + (i / q % q + .5) / q, a.z(c) + (i / q / q + .5) / q, w);
                who[i] = -1;
                if (!s.mine(w[0], w[1], w[2], l, o)) continue;
                int t = next.whose(w[0], w[1], w[2], o);
                who[i] = t < 0 ? -1 : g.piece[t];
                if (who[i] >= 0) in++;
            }
            double f = free[s.base[l] + c] / all[p];
            if (in == 0) { to.outMass += f * air.mass[p]; to.outEnergy += f * warm[p]; to.outSmoke += f * air.smoke[p]; continue; }
            for (int t : who) if (t >= 0) { m[t] += f / in * air.mass[p]; e[t] += f / in * warm[p]; k[t] += f / in * air.smoke[p]; }
        }
        // where no look fell it is the open air
        for (int i = 0; i < to.n; i++) if (m[i] <= 0) { m[i] = air.RHO0 * to.room[i]; e[i] = air.E0 * to.room[i]; to.newMass += m[i]; to.newEnergy += e[i]; }
        to.mass = m; to.energy = e; to.smoke = k;
        to.outMass += air.outMass; to.outEnergy += air.outEnergy; to.outSmoke += air.outSmoke; to.newMass += air.newMass; to.newEnergy += air.newEnergy; to.work = air.work;
        return g;
    }

    private int beside(int l, int g, int d) {
        Land a = s.of[l];
        int c = g - s.base[l], e = a.cell(a.x(c) + D[d][0], a.y(c) + D[d][1], a.z(c) + D[d][2]);
        return e < 0 || !a.holds[e] ? -1 : s.base[l] + e;
    }

    /** Share of a face of the land's own that no other land covers. */
    private double open(int l, int g, int d) {
        Land a = s.of[l];
        int c = g - s.base[l], q = LOOKS, in = 0;
        look(a, c, d, .5, .5, 0, mid.at[l]);
        if (!mid.near(l, w[0], w[1], w[2], o)) return 1;
        for (int i = 0; i < q * q; i++) {
            // on both sides of the face, for one that lies just on another land's edge is in it or not by a rounding
            look(a, c, d, (i % q + .5) / q, (i / q + .5) / q, 1e-3, mid.at[l]);
            if (!mid.mine(w[0], w[1], w[2], l, o)) continue;
            look(a, c, d, (i % q + .5) / q, (i / q + .5) / q, -1e-3, mid.at[l]);
            if (mid.mine(w[0], w[1], w[2], l, o)) in++;
        }
        looks += 2 * q * q;
        return in / (double) (q * q);
    }

    /** Who presses on a face: pieces and the share of the face each has; what is shut off is no one's. {@code to}: piece, share, piece, share ... */
    int pressing(int l, int c, int d, int q, int[] who, double[] share) {
        Land a = s.of[l];
        int e = a.cell(a.x(c) + D[d][0], a.y(c) + D[d][1], a.z(c) + D[d][2]);
        look(a, c, d, .5, .5, 0, mid.at[l]);
        if (e >= 0 && a.holds[e] && (!mid.near(l, w[0], w[1], w[2], o))) { int p = piece[s.base[l] + e]; if (p < 0) return 0; who[0] = p; share[0] = 1; return 1; }
        int many = 0;
        for (int i = 0; i < q * q; i++) {
            int t = before(a, c, d, (i % q + .5) / q, (i / q + .5) / q, piece);
            int p = t < 0 ? -1 : piece[t];
            if (t >= 0 && p < 0) continue;
            int k = 0;
            while (k < many && who[k] != p) k++;
            if (k == many) { who[many] = p; share[many++] = 0; }
            share[k] += 1. / (q * q);
        }
        return many;
    }

    private void apart() {
        int n = s.cells;
        cm = new double[n]; ce = new double[n]; cs = new double[n];
        double[] all = new double[air.n], left = new double[air.n];
        for (int c = 0; c < n; c++) if (piece[c] >= 0) add(all, left, piece[c], free[c] + 1e-9);
        sum(all, left);
        for (int c = 0; c < n; c++) if (piece[c] >= 0 && all[piece[c]] > 0) { int p = piece[c]; double f = (free[c] + 1e-9) / all[p]; cm[c] = f * air.mass[p]; ce[c] = f * air.energy[p]; cs[c] = f * air.smoke[p]; }
    }

    /** Adds with the rounding kept beside it ({@link Air}), so that the order is no part of the answer. */
    private static void add(double[] s, double[] c, int i, double v) { double a = s[i], t = a + v; c[i] += Math.abs(a) >= Math.abs(v) ? a - t + v : v - t + a; s[i] = t; }
    private static void sum(double[] s, double[] c) { for (int i = 0; i < s.length; i++) s[i] += c[i]; }
    private double[] roomNow, roomThen;
    private void put(int p) {
        roomNow = new double[p]; roomThen = new double[p];
        double[] m = new double[p], e = new double[p], k = new double[p], mc = new double[p], ec = new double[p], kc = new double[p], ra = new double[p], rb = new double[p];
        boolean first = cm == null;
        double lostM = 0, lostE = 0, lostS = 0;
        for (int c = 0; c < s.cells; c++) {
            int t = piece[c];
            if (t >= 0) { add(roomNow, ra, t, free[c]); add(roomThen, rb, t, freeThen[c]); }
            if (first || cm[c] == 0 && ce[c] == 0) {
                // what was solid and is none now: the open air's comes into it
                if (!first && t >= 0 && free[c] > 0 && !had[c]) { add(m, mc, t, air.RHO0 * free[c]); add(e, ec, t, air.E0 * free[c]); air.newMass += air.RHO0 * free[c]; air.newEnergy += air.E0 * free[c]; }
                continue;
            }
            if (t < 0) { int l = s.land(c); for (int d = 0; d < 6 && t < 0; d++) { int b = beside(l, c, d); if (b >= 0) t = piece[b]; } }
            if (t < 0) { lostM += cm[c]; lostE += ce[c]; lostS += cs[c]; } else { add(m, mc, t, cm[c]); add(e, ec, t, ce[c]); add(k, kc, t, cs[c]); }
        }
        sum(roomNow, ra); sum(roomThen, rb); sum(k, kc); sum(m, mc);
        air.outMass += lostM; air.outEnergy += lostE; air.outSmoke += lostS; lost += lostE;
        for (int t = 0; t < p; t++) { roomNow[t] = Math.max(roomNow[t], .02); roomThen[t] = Math.max(roomThen[t], .02); }
        if (had == null) had = new boolean[s.cells];
        for (int c = 0; c < s.cells; c++) had[c] = piece[c] >= 0;
        // by face: m², m³/s, J of all its openings together
        Map<Integer, double[]> was = new HashMap<>();
        for (int l = 0; l < name.length; l++) { double[] f = was.computeIfAbsent((int) (name[l] >>> 32), i -> new double[10]); double[] v = {air.area[l], air.area[l] * air.u[l], air.motion[l], air.moved == null ? 0 : air.area[l] * air.moved[l]}; for (int i = 0; i < 4; i++) { double a = f[i], t = a + v[i]; f[5 + i] += Math.abs(a) >= Math.abs(v[i]) ? a - t + v[i] : v[i] - t + a; f[i] = t; } }
        for (double[] f : was.values()) for (int i = 0; i < 4; i++) f[i] += f[5 + i];
        double[] u = new double[count], mo = new double[count], mv = new double[count], aw = new double[count], co = new double[count];
        Map<Integer, Double> wide = new HashMap<>();
        for (int l = 0; l < count; l++) wide.merge((int) (tN[l] >>> 32), tA[l], Double::sum);
        for (int l = 0; l < count; l++) {
            int face = (int) (tN[l] >>> 32);
            double[] f = was.get(face);
            // what a hull has shut until now went with the hull: there the air begins as fast as it
            double new_ = wide.get(face) - (f == null ? 0 : f[0]);
            if (!first && new_ > 1e-9 && tI[l] >= 0 && tJ[l] >= 0) {
                int c = face / 7, k0 = s.land(c);
                look(s.of[k0], c - s.base[k0], face % 7, .5, .5, 0, mid.at[k0]);
                double x = w[0], y = w[1], z = w[2], sp = 0;
                for (int q = 0; q < k0; q++) { mid.at[q].own(x, y, z, o); Land a = s.of[q]; if (o[0] < a.x0 - 1.5 || o[1] < a.y0 - 1.5 || o[2] < a.z0 - 1.5 || o[0] > a.x0 + a.nx + 1.5 || o[1] > a.y0 + a.ny + 1.5 || o[2] > a.z0 + a.nz + 1.5) continue; double[] v = mid.at[q].speed(x, y, z), n = mid.at[k0].out(D[face % 7][0], D[face % 7][1], D[face % 7][2]); sp = v[0] * n[0] + v[1] * n[1] + v[2] * n[2]; break; }
                u[l] += sp * new_ / wide.get(face);
            }
            if (f == null) continue;
            double all = wide.get((int) (tN[l] >>> 32)), keeps = Math.min(1, all / f[0]);
            u[l] += f[1] / Math.max(f[0], all); mv[l] = f[3] / f[0];
            mo[l] = f[2] * keeps * tA[l] / all;
            f[4] = keeps;
        }
        // the motion of openings that are no more, or narrower, becomes warmth where they were
        for (var f : was.entrySet()) if (f.getValue()[4] < 1 && f.getValue()[2] > 0) { int t = piece[f.getKey() / 7]; double j = f.getValue()[2] * (1 - f.getValue()[4]); if (t >= 0) add(e, ec, t, j); else air.outEnergy += j; }
        sum(e, ec);
        for (int l = 0; l < count; l++) if (tI[l] < 0 || tJ[l] < 0) {
            int c = (int) (tN[l] >>> 32) / 7, d = (int) (tN[l] >>> 32) % 7, k0 = s.land(c);
            look(s.of[k0], c - s.base[k0], d, .5, .5, 0, mid.at[k0]);
            double x = w[0] - source[0], y = w[1] - source[1], z = w[2] - source[2], r = Math.max(1, Math.sqrt(x * x + y * y + z * z));
            Stance pa = mid.at[k0];
            double[] nn = pa.out(D[d][0], D[d][1], D[d][2]);
            // to a billionth: whence it is seen is no part of it
            aw[l] = Math.rint(1e9 * r) / 1e9; co[l] = Math.rint(1e9 * Math.max(.2, Math.abs(x * nn[0] + y * nn[1] + z * nn[2]) / r)) / 1e9;
        }
        air.shape(p, count);
        air.room = roomNow; air.will = roomThen; air.mass = m; air.energy = e; air.smoke = k;
        air.a = Arrays.copyOf(tI, count); air.b = Arrays.copyOf(tJ, count); air.area = Arrays.copyOf(tA, count); air.len = Arrays.copyOf(tL, count);
        for (int c = 0; c < 3; c++) { air.wa[c] = Arrays.copyOf(tW[c], count); air.wb[c] = Arrays.copyOf(tW[3 + c], count); }
        air.da = Arrays.copyOf(tW[6], count); air.db = Arrays.copyOf(tW[7], count); air.up = Arrays.copyOf(tW[8], count);
        air.u = u; air.motion = mo; air.moved = mv; air.away = aw; air.cos = co;
        name = Arrays.copyOf(tN, count);
    }
    double lost;
    private boolean[] had;

    /** The time has gone by for which it was made. */
    void after() { s = then; }
    /** So much of it has gone by. */
    void after(double dt) { Space n = s.as(0); for (int l = 0; l < s.of.length; l++) n.at[l] = s.at[l].later(dt); s = n; }

    void give(double x, double y, double z, double joules, double kg) {
        int c = s.whose(x, y, z, o), p = c < 0 ? -1 : piece[c];
        if (p < 0) { air.outEnergy += joules; return; }
        air.energy[p] += joules; air.mass[p] += kg; air.smoke[p] += kg;
    }
    double over(double x, double y, double z) { int c = s.whose(x, y, z, o); return c < 0 || piece[c] < 0 ? 0 : air.over(piece[c]); }
}
