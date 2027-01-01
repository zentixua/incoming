package ua.zentix.destruction.law;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.RecursiveAction;

/**
 * The stiffness of a building taken apart once, exactly (multifrontal Cholesky, cut by planes of blocks), to answer many loads after it. A joint that softened since then is no reason to do it
 * again: the old factor stays a nearly perfect guess, a few rounds of conjugate gradients mend the rest.
 */
final class Direct {
    final Grid g;
    final List<Front> fronts = new ArrayList<>();
    final int[] rank;
    static boolean parallel = true;

    final class Front extends RecursiveAction {
        int[] own, edge;
        Front one, two;
        double[] a;     // (own + edge) x own columns are kept: L11 over L21, by columns
        double[] up;    // what is left for the parent, edge x edge
        int s, t;

        @Override protected void compute() {
            if (one != null && two != null && parallel) invokeAll(one, two);
            else { if (one != null) one.compute(); if (two != null) two.compute(); }
            s = 6 * own.length;
            t = 6 * edge.length;
            int d = s + t;
            double[] f = new double[d * d];
            int[] at = where();
            double[] w = new double[6], q = new double[6];
            for (int k = 0; k < own.length; k++) {
                int i = own[k];
                double most = 0;
                for (int c = g.first[i]; c < g.first[i + 1]; c++) {
                    int e = g.adj[c], j = g.a[e] == i ? g.b[e] : g.a[e];
                    // a joint between two of this front, or of this one and its edge; one to a node already done went in with that one
                    if (j >= 0 && rank[j] < rank[i]) continue;
                    if (g.kn[e] == 0 && g.ks[e] == 0) continue;
                    int o = 6 * e + (g.a[e] == i ? 0 : 3), oj = 6 * e + (g.a[e] == i ? 3 : 0), pj = j < 0 ? -1 : at[j];
                    for (int h = 0; h < 6; h++) {
                        // node i moved
                        put(f, d, e, o, h, w, q, k, k, o, 1);
                        if (j >= 0) { put(f, d, e, o, h, w, q, pj, k, oj, -1); put(f, d, e, oj, h, w, q, pj, pj, oj, 1); }
                    }
                }
                for (int h = 0; h < 6; h++) most = Math.max(most, f[(6 * k + h) * (d + 1)]);
            }
            at = null;
            for (Front c : new Front[]{one, two}) if (c != null) {
                int[] m = new int[c.edge.length];
                int[] here = where();
                for (int k = 0; k < m.length; k++) m[k] = here[c.edge[k]];
                for (int k = 0; k < m.length; k++) for (int h = 0; h < 6; h++) {
                    int col = 6 * m[k] + h, from = (6 * k + h) * c.t;
                    for (int l = 0; l < m.length; l++) for (int v = 0; v < 6; v++) f[col * d + 6 * m[l] + v] += c.up[from + 6 * l + v];
                }
                c.up = null;
            }
            for (int c = 0; c < s; c++) f[c * (d + 1)] += 1e-3 + f[c * (d + 1)] * 1e-11;
            // by blocks of columns: each block, then all to its right
            int B = 48;
            for (int from = 0; from < s; from += B) {
                int to = Math.min(s, from + B);
                for (int c = from; c < to; c++) {
                    double p = Math.sqrt(Math.max(f[c * (d + 1)], 1e-3)), r = 1 / p;
                    int o = c * d;
                    for (int i = c; i < d; i++) f[o + i] *= r;
                    for (int k = c + 1; k < to; k++) axpy(f, k * d, o, k, d, f[o + k]);
                }
                final int bf = from, bt = to;
                if (parallel && (long) (d - to) * (d - to) * (to - from) > 4_000_000) java.util.stream.IntStream.range(to, d).parallel().forEach(k -> block(f, d, k, bf, bt));
                else for (int k = to; k < d; k++) block(f, d, k, bf, bt);
            }
            a = Arrays.copyOf(f, d * s);
            up = new double[t * t];
            for (int c = 0; c < t; c++) {
                System.arraycopy(f, (s + c) * d + s + c, up, c * t + c, t - c);
                for (int i = c; i < t; i++) up[i * t + c] = up[c * t + i];
            }
        }

        private int[] mark;
        private int[] where() {
            if (mark != null) return mark;
            int[] m = new int[g.n];
            for (int k = 0; k < own.length; k++) m[own[k]] = k;
            for (int k = 0; k < edge.length; k++) m[edge[k]] = own.length + k;
            return mark = m;
        }

        /** Column h of node col's block moved (arm at oc) gives a force on node row (arm at or); into the lower triangle and its mirror. */
        private void put(double[] f, int d, int e, int oc, int h, double[] w, double[] q, int row, int col, int or, int sign) {
            double rx = g.arm[oc], ry = g.arm[oc + 1], rz = g.arm[oc + 2];
            Arrays.fill(q, 0);
            q[h] = 1;
            g.spring(e, q[0] + q[4] * rz - q[5] * ry, q[1] + q[5] * rx - q[3] * rz, q[2] + q[3] * ry - q[4] * rx, q[3], q[4], q[5], w);
            rx = g.arm[or]; ry = g.arm[or + 1]; rz = g.arm[or + 2];
            double[] v = {w[0], w[1], w[2], w[3] + ry * w[2] - rz * w[1], w[4] + rz * w[0] - rx * w[2], w[5] + rx * w[1] - ry * w[0]};
            for (int k = 0; k < 6; k++) {
                f[(6 * col + h) * d + 6 * row + k] += sign * v[k];
                if (row != col) f[(6 * row + k) * d + 6 * col + h] += sign * v[k];
            }
        }
    }

    static void axpy(double[] f, int to, int from, int k, int d, double v) {
        for (int i = k; i < d; i++) f[to + i] -= v * f[from + i];
    }

    static void block(double[] f, int d, int k, int from, int to) {
        int c = from, o = k * d;
        for (; c + 3 < to; c += 4) {
            int p = c * d, q = p + d, r = q + d, s = r + d;
            double a = f[p + k], b = f[q + k], e = f[r + k], g = f[s + k];
            for (int i = k; i < d; i++) f[o + i] -= a * f[p + i] + b * f[q + i] + e * f[r + i] + g * f[s + i];
        }
        for (; c < to; c++) axpy(f, o, c * d, k, d, f[c * d + k]);
    }

    Direct(Grid g) {
        this.g = g;
        rank = new int[g.n];
        int[] all = new int[g.n];
        for (int i = 0; i < g.n; i++) all[i] = i;
        Front top = cut(all);
        // edges: what a front's nodes and its children's edges reach that comes later
        for (Front f : fronts) {
            java.util.BitSet seen = new java.util.BitSet();
            java.util.TreeMap<Integer, Integer> in = new java.util.TreeMap<>();
            int last = rank[f.own[f.own.length - 1]];
            for (int i : f.own) for (int c = g.first[i]; c < g.first[i + 1]; c++) {
                int j = g.a[g.adj[c]] == i ? g.b[g.adj[c]] : g.a[g.adj[c]];
                if (j >= 0 && rank[j] > last) in.put(rank[j], j);
            }
            for (Front c : new Front[]{f.one, f.two}) if (c != null) for (int j : c.edge) if (rank[j] > last) in.put(rank[j], j);
            f.edge = in.values().stream().mapToInt(i -> i).toArray();
        }
        if (parallel) java.util.concurrent.ForkJoinPool.commonPool().invoke(top); else top.compute();
        for (Front f : fronts) f.mark = null;
    }

    private Front cut(int[] in) {
        Front f = new Front();
        int[] own = in;
        if (in.length > 40) {
            int[] best = null;
            int size = Integer.MAX_VALUE, plane = 0;
            for (int[] c : new int[][]{g.cx, g.cy, g.cz}) {
                int[] v = Arrays.stream(in).map(i -> c[i]).sorted().toArray();
                for (int p : new int[]{v[v.length * 2 / 5], v[v.length / 2], v[v.length * 3 / 5]}) {
                    int on = 0, lo = 0;
                    for (int i : v) { if (i == p) on++; if (i < p) lo++; }
                    int hi = in.length - on - lo;
                    if (Math.min(lo, hi) < in.length / 6) continue;
                    if (on < size) { size = on; best = c; plane = p; }
                }
            }
            if (best != null && size < in.length / 2) {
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
    private int done;

    /** x = K^-1 x. */
    void solve(double[] x) {
        double[] e = new double[6 * g.n];
        for (Front f : fronts) {
            int s = f.s, t = f.t, d = s + t;
            double[] v = new double[d], a = f.a;
            for (int k = 0; k < f.own.length; k++) System.arraycopy(x, 6 * f.own[k], v, 6 * k, 6);
            for (int c = 0; c < s; c++) {
                double y = v[c] /= a[c * d + c];
                int o = c * d;
                for (int i = c + 1; i < d; i++) v[i] -= y * a[o + i];
            }
            for (int k = 0; k < f.own.length; k++) System.arraycopy(v, 6 * k, x, 6 * f.own[k], 6);
            for (int k = 0; k < f.edge.length; k++) for (int h = 0; h < 6; h++) x[6 * f.edge[k] + h] += v[s + 6 * k + h];
        }
        for (int b = fronts.size() - 1; b >= 0; b--) {
            Front f = fronts.get(b);
            int s = f.s, d = s + f.t;
            double[] v = new double[d], a = f.a;
            for (int k = 0; k < f.own.length; k++) System.arraycopy(x, 6 * f.own[k], v, 6 * k, 6);
            for (int k = 0; k < f.edge.length; k++) System.arraycopy(x, 6 * f.edge[k], v, s + 6 * k, 6);
            for (int c = s - 1; c >= 0; c--) {
                double y = v[c];
                int o = c * d;
                for (int i = c + 1; i < d; i++) y -= a[o + i] * v[i];
                v[c] = y / a[o + c];
            }
            for (int k = 0; k < f.own.length; k++) System.arraycopy(v, 6 * k, x, 6 * f.own[k], 6);
        }
    }

    long size() {
        long l = 0;
        for (Front f : fronts) l += f.a.length;
        return l;
    }
}
