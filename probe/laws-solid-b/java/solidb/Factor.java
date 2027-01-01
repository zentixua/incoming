package solidb;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A sparse Cholesky of the building's stiffness, cut by planes of blocks (nested dissection, multifrontal); the plan is made once, the numbers each time. */
final class Factor {
    private final Solid g;
    private final List<Front> fronts = new ArrayList<>();
    private final int[] rank, joints, first;
    private int done;
    long size;

    private static final class Front {
        int[] own, edge, js, pa, pb;
        Front one, two;
        int[] mapOne, mapTwo;
        double[] f, v;
        int s, d;
    }

    Factor(Solid g, int[] in) {
        this.g = g;
        rank = new int[g.n];
        Arrays.fill(rank, -1);
        first = new int[g.n + 1];
        for (int j = 0; j < g.m; j++) if (g.on(j)) { if (g.a[j] >= 0) first[g.a[j] + 1]++; first[g.b[j] + 1]++; }
        for (int i = 0; i < g.n; i++) first[i + 1] += first[i];
        joints = new int[first[g.n]];
        int[] at = first.clone();
        for (int j = 0; j < g.m; j++) if (g.on(j)) { if (g.a[j] >= 0) joints[at[g.a[j]]++] = j; joints[at[g.b[j]]++] = j; }
        // a rigid part touches blocks everywhere: it is worked last
        int b = g.n - g.bodies;
        Front top = cut(Arrays.stream(in).filter(i -> i < b).toArray());
        if (g.bodies > 0) {
            Front f = new Front();
            f.one = top;
            f.own = Arrays.stream(in).filter(i -> i >= b).toArray();
            for (int i : f.own) rank[i] = done++;
            fronts.add(f);
        }
        int[] pos = new int[g.n];
        for (Front f : fronts) {
            int last = rank[f.own[f.own.length - 1]];
            java.util.TreeMap<Integer, Integer> edge = new java.util.TreeMap<>();
            List<Integer> js = new ArrayList<>();
            for (int i : f.own) for (int c = first[i]; c < first[i + 1]; c++) {
                int j = joints[c], o = g.a[j] == i ? g.b[j] : g.a[j];
                int ro = o < 0 ? -1 : rank[o];
                if (ro > last) edge.put(ro, o);
                // a joint belongs to where its first block is worked
                if (ro < 0 || ro > rank[i]) js.add(j);
            }
            for (Front c : new Front[]{f.one, f.two}) if (c != null) for (int i : c.edge) if (rank[i] > last) edge.put(rank[i], i);
            f.edge = edge.values().stream().mapToInt(i -> i).toArray();
            for (int i = 0; i < f.own.length; i++) pos[f.own[i]] = i;
            for (int i = 0; i < f.edge.length; i++) pos[f.edge[i]] = f.own.length + i;
            f.js = js.stream().mapToInt(i -> i).toArray();
            f.pa = Arrays.stream(f.js).map(j -> g.a[j] < 0 || rank[g.a[j]] < 0 ? -1 : pos[g.a[j]]).toArray();
            f.pb = Arrays.stream(f.js).map(j -> rank[g.b[j]] < 0 ? -1 : pos[g.b[j]]).toArray();
            if (f.one != null) f.mapOne = Arrays.stream(f.one.edge).map(i -> pos[i]).toArray();
            if (f.two != null) f.mapTwo = Arrays.stream(f.two.edge).map(i -> pos[i]).toArray();
            f.s = 6 * f.own.length;
            f.d = f.s + 6 * f.edge.length;
            f.f = new double[f.d * f.d];
            f.v = new double[f.d];
            size += f.f.length;
        }
    }

    private Front cut(int[] in) {
        Front f = new Front();
        int[] own = in;
        if (in.length > 12) {
            int[] best = null;
            int plane = 0;
            double size = 1e9;
            for (int[] c : new int[][]{g.x, g.y, g.z}) {
                int[] v = Arrays.stream(in).map(i -> c[i]).sorted().toArray();
                // every plane between a sixth and five sixths; where a building is thin there is least to do
                for (int lo = 0, hi; lo < v.length; lo = hi) {
                    for (hi = lo; hi < v.length && v[hi] == v[lo]; ) hi++;
                    int on = hi - lo, over = v.length - hi;
                    if (Math.min(lo, over) < v.length / 6) continue;
                    double cost = on * (1 + .5 * Math.abs(lo - over) / v.length);
                    if (cost < size) { size = cost; best = c; plane = v[lo]; }
                }
            }
            if (best != null) {
                int[] c = best;
                int p = plane;
                f.one = cut(Arrays.stream(in).filter(i -> c[i] < p).toArray());
                f.two = cut(Arrays.stream(in).filter(i -> c[i] > p).toArray());
                own = Arrays.stream(in).filter(i -> c[i] == p).toArray();
            }
        }
        f.own = own;
        for (int i : own) rank[i] = done++;
        fronts.add(f);
        return f;
    }

    /** The largest parts: own and edge blocks; and the work of one factor. */
    String shape() {
        double flops = 0;
        for (Front f : fronts) for (int c = 0; c < f.s; c++) flops += (double) (f.d - c) * (f.d - c);
        return String.format("%.2f Gflop, largest %s", flops / 1e9, fronts.stream().sorted((a, b) -> b.d - a.d).limit(5).map(f -> f.own.length + "+" + f.edge.length).toList());
    }

    void take(double[] kt, double[] nt) {
        double[] G = new double[72], K = new double[144];
        for (Front f : fronts) {
            int d = f.d, s = f.s;
            double[] A = f.f;
            Arrays.fill(A, 0);
            for (int q = 0; q < f.js.length; q++) joint(A, d, f.js[q], f.pa[q], f.pb[q], kt, G, K);
            for (int k = 0; k < f.own.length; k++) {
                int i = f.own[k], o = 6 * k;
                A[(o + 1) * d + o + 1] += nt[2 * i];
                double t = nt[2 * i + 1];
                if (t > 0) for (int c = 0; c < 3; c++) for (int r = c; r < 3; r++) A[(o + c) * d + o + r] += t * g.push[3 * i + c] * g.push[3 * i + r];
                for (int c = 0; c < 6; c++) A[(o + c) * d + o + c] += 1e-7;
            }
            if (f.one != null) add(A, d, f.one, f.mapOne);
            if (f.two != null) add(A, d, f.two, f.mapTwo);
            for (int from = 0; from < s; from += 24) {
                int to = Math.min(s, from + 24);
                for (int c = from; c < to; c++) {
                    int o = c * d;
                    double p = 1 / Math.sqrt(Math.max(A[o + c], 1e-9));
                    for (int i = c; i < d; i++) A[o + i] *= p;
                    for (int k = c + 1; k < to; k++) minus1(A, k * d, o, k, d, A[o + k]);
                }
                for (int k = to; k < d; k++) minus(A, d, k, from, to);
            }
        }
    }

    private static void add(double[] A, int d, Front c, int[] map) {
        int cd = c.d, s = c.s;
        for (int k = 0; k < map.length; k++) for (int h = 0; h < 6; h++) {
            int from = (s + 6 * k + h) * cd + s, col = 6 * map[k] + h;
            for (int l = k; l < map.length; l++) {
                int row = 6 * map[l];
                for (int v = l == k ? h : 0; v < 6; v++) {
                    double e = c.f[from + 6 * l + v];
                    // order of blocks is kept from child to parent, so this stays in the lower half
                    A[col * d + row + v] += e;
                }
            }
        }
    }

    private static void minus1(double[] f, int to, int from, int k, int d, double v) {
        for (int i = k; i < d; i++) f[to + i] -= v * f[from + i];
    }

    private static void minus(double[] f, int d, int k, int from, int to) {
        int c = from, o = k * d;
        for (; c + 3 < to; c += 4) {
            int p = c * d, q = p + d, r = q + d, s = r + d;
            double a = f[p + k], b = f[q + k], e = f[r + k], g = f[s + k];
            for (int i = k; i < d; i++) f[o + i] -= a * f[p + i] + b * f[q + i] + e * f[r + i] + g * f[s + i];
        }
        for (; c < to; c++) minus1(f, o, c * d, k, d, f[c * d + k]);
    }

    private void joint(double[] A, int d, int j, int pa, int pb, double[] kt, double[] G, double[] K) {
        Arrays.fill(G, 0);
        for (int e = 0; e < 2; e++) {
            double[] r = e == 0 ? g.ra : g.rb;
            double s = e == 0 ? -1 : 1, rx = r[3 * j], ry = r[3 * j + 1], rz = r[3 * j + 2];
            int o = 6 * e;
            for (int c = 0; c < 6; c++) G[12 * c + o + c] = s;
            G[o + 4] = s * rz; G[o + 5] = -s * ry; G[12 + o + 5] = s * rx; G[12 + o + 3] = -s * rz; G[24 + o + 3] = s * ry; G[24 + o + 4] = -s * rx;
        }
        Arrays.fill(K, 0);
        for (int c = 0; c < 6; c++) {
            double t = kt[6 * j + c];
            for (int p = 0; p < 12; p++) {
                double v = G[12 * c + p] * t;
                if (v != 0) for (int q = 0; q < 12; q++) K[12 * p + q] += v * G[12 * c + q];
            }
        }
        for (int p = 0; p < 12; p++) {
            int P = p < 6 ? pa : pb;
            if (P < 0) continue;
            int col = 6 * P + p % 6;
            for (int q = 0; q < 12; q++) {
                int Q = q < 6 ? pa : pb;
                if (Q < 0) continue;
                int row = 6 * Q + q % 6;
                if (row >= col) A[col * d + row] += K[12 * p + q];
            }
        }
    }

    void solve(double[] x) {
        double[] e = new double[x.length];
        for (Front f : fronts) {
            int s = f.s, d = f.d;
            double[] v = f.v, a = f.f;
            for (int k = 0; k < f.own.length; k++) for (int h = 0; h < 6; h++) v[6 * k + h] = x[6 * f.own[k] + h] + e[6 * f.own[k] + h];
            Arrays.fill(v, s, d, 0);
            for (int c = 0; c < s; c++) {
                double y = v[c] *= 1 / a[c * d + c];
                for (int i = c + 1, o = c * d; i < d; i++) v[i] -= y * a[o + i];
            }
            for (int k = 0; k < f.own.length; k++) System.arraycopy(v, 6 * k, x, 6 * f.own[k], 6);
            for (int k = 0; k < f.edge.length; k++) for (int h = 0; h < 6; h++) e[6 * f.edge[k] + h] += v[s + 6 * k + h];
        }
        for (int b = fronts.size() - 1; b >= 0; b--) {
            Front f = fronts.get(b);
            int s = f.s, d = f.d;
            double[] v = f.v, a = f.f;
            for (int k = 0; k < f.own.length; k++) System.arraycopy(x, 6 * f.own[k], v, 6 * k, 6);
            for (int k = 0; k < f.edge.length; k++) System.arraycopy(x, 6 * f.edge[k], v, s + 6 * k, 6);
            for (int c = s - 1; c >= 0; c--) {
                double y = v[c];
                for (int i = c + 1, o = c * d; i < d; i++) y -= a[o + i] * v[i];
                v[c] = y / a[c * d + c];
            }
            for (int k = 0; k < f.own.length; k++) System.arraycopy(v, 6 * k, x, 6 * f.own[k], 6);
        }
    }
}
