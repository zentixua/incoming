package ua.zentix.destruction.law;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.Arrays;

/**
 * The load of a building seen from afar: blocks that hang together in one box of the grid move as one, boxes of twice the side over them as one again, up to a
 * few. {@link Frame} asks it for the part of the load that goes from house to house and down a whole tower, which its own rounds, block by block, find after
 * hundreds. Aggregation multigrid as a part of the preconditioner: symmetric, so conjugate gradients stay exact, only sooner.
 */
final class Coarse {
    /** Side of the first boxes, as a power of two, and what is solved outright, parts. */
    private static final int BOX = 2, FEW = 160;

    /** Of each finer node the part it belongs to, and of each finer bond the bond between parts it adds to, -1 within one part. */
    private final int[] of, into;
    private final int n, m;
    private final int[] a, b, first, bonds;
    private final double[] stiff, held, dg, r, u;
    private final Coarse next;
    /** Rows of the triangle of the last level. */
    private final double[][] low;

    /** @param x {@code y, z}: place of each node; {@code a, b}: the bonds */
    static Coarse of(int n, int[] x, int[] y, int[] z, int m, int[] a, int[] b) {
        return n <= FEW ? null : new Coarse(n, x, y, z, m, a, b, BOX);
    }

    private Coarse(int fine, int[] x, int[] y, int[] z, int bondsIn, int[] fa, int[] fb, int side) {
        int[] root = new int[fine];
        for (int i = 0; i < fine; i++) root[i] = i;
        for (int e = 0; e < bondsIn; e++) {
            int i = fa[e], j = fb[e];
            if (x[i] >> side == x[j] >> side && y[i] >> side == y[j] >> side && z[i] >> side == z[j] >> side) root[find(root, i)] = find(root, j);
        }
        of = new int[fine];
        int[] number = new int[fine], px = new int[fine], py = new int[fine], pz = new int[fine];
        Arrays.fill(number, -1);
        int c = 0;
        for (int i = 0; i < fine; i++) {
            int q = find(root, i);
            if (number[q] < 0) {
                px[c] = x[i];
                py[c] = y[i];
                pz[c] = z[i];
                number[q] = c++;
            }
            of[i] = number[q];
        }
        n = c;
        into = new int[bondsIn];
        int[] ta = new int[bondsIn], tb = new int[bondsIn];
        Long2IntOpenHashMap known = new Long2IntOpenHashMap();
        known.defaultReturnValue(-1);
        c = 0;
        for (int e = 0; e < bondsIn; e++) {
            int i = Math.min(of[fa[e]], of[fb[e]]), j = Math.max(of[fa[e]], of[fb[e]]);
            if (i == j) {
                into[e] = -1;
                continue;
            }
            long k = (long) i << 32 | j;
            int at = known.get(k);
            if (at < 0) {
                known.put(k, at = c);
                ta[c] = i;
                tb[c++] = j;
            }
            into[e] = at;
        }
        m = c;
        a = Arrays.copyOf(ta, m);
        b = Arrays.copyOf(tb, m);
        first = new int[n + 1];
        for (int e = 0; e < m; e++) {
            first[a[e] + 1]++;
            first[b[e] + 1]++;
        }
        for (int i = 0; i < n; i++) first[i + 1] += first[i];
        bonds = new int[2 * m];
        int[] fill = Arrays.copyOf(first, n);
        for (int e = 0; e < m; e++) {
            bonds[fill[a[e]]++] = e;
            bonds[fill[b[e]]++] = e;
        }
        stiff = new double[m];
        held = new double[n];
        dg = new double[n];
        r = new double[n];
        u = new double[n];
        // boxes that do not grow together any more, houses apart, are not made fewer by looking from farther
        next = n > FEW && n < fine * .8 ? new Coarse(n, px, py, pz, m, a, b, side + 1) : null;
        low = next == null && n <= 2 * FEW ? new double[n][] : null;
        for (int i = 0; low != null && i < n; i++) low[i] = new double[i + 1];
    }

    private static int find(int[] root, int i) {
        while (root[i] != i) i = root[i] = root[root[i]];
        return i;
    }

    /** What stands now: stiffness of the finer bonds, 0 for one that is gone, and of the finer nodes' hold on the ground. */
    void load(double[] bond, double[] ground) {
        Arrays.fill(stiff, 0);
        Arrays.fill(held, 0);
        for (int i = 0; i < of.length; i++) held[of[i]] += ground[i];
        for (int e = 0; e < into.length; e++) if (into[e] >= 0) stiff[into[e]] += bond[e];
        System.arraycopy(held, 0, dg, 0, n);
        for (int e = 0; e < m; e++) {
            dg[a[e]] += stiff[e];
            dg[b[e]] += stiff[e];
        }
        if (next != null) next.load(stiff, held);
        if (low == null) return;
        for (double[] row : low) Arrays.fill(row, 0);
        for (int i = 0; i < n; i++) low[i][i] = dg[i];
        for (int e = 0; e < m; e++) low[b[e]][a[e]] -= stiff[e];
        for (int j = 0; j < n; j++) {
            double[] row = low[j];
            for (int k = 0; k <= j; k++) {
                double v = row[k];
                double[] up = low[k];
                for (int q = 0; q < k; q++) v -= row[q] * up[q];
                // a part of which nothing is left
                if (k == j) row[j] = v > 1e-9 * dg[j] && v > 0 ? Math.sqrt(v) : 0;
                else row[k] = up[k] > 0 ? v / up[k] : 0;
            }
        }
    }

    /** Adds to {@code to} what the parts give for the finer {@code rest}, both of the {@code live} nodes that stand; {@code who}: their numbers. */
    void add(double[] rest, double[] to, int[] who, int live) {
        Arrays.fill(r, 0);
        for (int i = 0; i < live; i++) r[of[who[i]]] += rest[i];
        solve();
        for (int i = 0; i < live; i++) to[i] += u[of[who[i]]];
    }

    private void solve() {
        if (low != null) {
            for (int i = 0; i < n; i++) {
                double v = r[i];
                for (int k = 0; k < i; k++) v -= low[i][k] * u[k];
                u[i] = low[i][i] > 0 ? v / low[i][i] : 0;
            }
            for (int i = n - 1; i >= 0; i--) {
                u[i] = low[i][i] > 0 ? u[i] / low[i][i] : 0;
                for (int k = 0; k < i; k++) u[k] -= low[i][k] * u[i];
            }
            return;
        }
        Arrays.fill(u, 0);
        // there and back in the opposite order, or the whole would not be symmetric
        for (int i = 0; i < n; i++) even(i);
        if (next != null) {
            Arrays.fill(next.r, 0);
            for (int i = 0; i < n; i++) next.r[next.of[i]] += dg[i] > 0 ? r[i] - dg[i] * u[i] + pull(i) : 0;
            next.solve();
            for (int i = 0; i < n; i++) u[i] += next.u[next.of[i]];
        }
        for (int i = n - 1; i >= 0; i--) even(i);
    }

    private void even(int i) {
        u[i] = dg[i] > 0 ? (r[i] + pull(i)) / dg[i] : 0;
    }

    private double pull(int i) {
        double v = 0;
        for (int k = first[i]; k < first[i + 1]; k++) {
            int e = bonds[k];
            v += stiff[e] * u[a[e] == i ? b[e] : a[e]];
        }
        return v;
    }
}
