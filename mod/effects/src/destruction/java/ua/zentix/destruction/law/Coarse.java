package ua.zentix.destruction.law;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.Arrays;
import java.util.function.IntToDoubleFunction;

/**
 * The load of a building seen from afar: blocks that hang together in one box of the grid move as one, boxes of twice the side over them as one again, up to a
 * few. {@link Frame} asks it for the part of the load that goes from house to house and down a whole tower, which its own rounds, block by block, find after
 * hundreds. Aggregation multigrid as a part of the preconditioner: symmetric, so conjugate gradients stay exact, only sooner.
 */
final class Coarse {
    /** Side of the first boxes, as a power of two, and what is solved outright, parts. */
    private static final int BOX = 2, FEW = 160;

    /** Of each finer node the part it belongs to, and of each finer bond the bond between parts it adds to, -1 within one part. */
    private int[] of, into;
    private final int n, m, fine, bondsIn;
    private final Store store;
    private int[] a, b, first;
    private double[] stiff, held, dg;
    /** What is asked, a sum over each part, and the answer. */
    double[] r, u;
    /** Of an answer half found, what the other parts of the work go by: all of it, before any of them goes on. */
    private double[] was;
    /** Parts of the building in one part of the work. */
    private static final int PART = 1024;
    /** The rows of the matrix without its middle, {@link #first} each: the part on the other side, and the stiffness between. */
    private int[] to;
    private double[] by;
    /** Where each bond stands in the rows of its two parts. */
    private int[] ia, ib;
    /** Finer nodes of each part, from {@link #out} on; and finer bonds of each bond here, from {@link #from} on, made when first asked for. */
    private int[] out, outs;
    private int[] from, froms;
    /** Bonds and parts not as {@link #load} or {@link #alter} last had them. */
    private final IntArrayList bondsNew = new IntArrayList(), partsNew = new IntArrayList();
    private final Coarse next;
    /** Rows of the triangle of the last level. */
    private final double[][] low;

    /** @param x {@code y, z}: place of each node; {@code a, b}: the bonds */
    static Coarse of(int n, int[] x, int[] y, int[] z, int m, int[] a, int[] b, Store store) {
        return n <= FEW ? null : new Coarse(n, x, y, z, m, a, b, BOX, store);
    }

    /** {@link Frame#leave}. */
    void leave() {
        store.back(of, into, outs, froms);
        of = into = a = b = first = to = ia = ib = out = outs = from = froms = null;
        stiff = held = dg = r = u = was = by = null;
        if (next != null) next.leave();
    }

    private Coarse(int fine, int[] x, int[] y, int[] z, int bondsIn, int[] fa, int[] fb, int side, Store store) {
        this.store = store;
        this.fine = fine;
        this.bondsIn = bondsIn;
        int[] root = store.ints(fine);
        for (int i = 0; i < fine; i++) root[i] = i;
        for (int e = 0; e < bondsIn; e++) {
            int i = fa[e], j = fb[e];
            if (x[i] >> side == x[j] >> side && y[i] >> side == y[j] >> side && z[i] >> side == z[j] >> side) root[find(root, i)] = find(root, j);
        }
        of = store.ints(fine);
        int[] number = store.ints(fine), px = store.ints(fine), py = store.ints(fine), pz = store.ints(fine);
        Arrays.fill(number, 0, fine, -1);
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
        store.back(root, number);
        into = store.ints(bondsIn);
        int[] ta = store.ints(bondsIn), tb = store.ints(bondsIn);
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
        store.back(ta, tb);
        first = new int[n + 1];
        for (int e = 0; e < m; e++) {
            first[a[e] + 1]++;
            first[b[e] + 1]++;
        }
        for (int i = 0; i < n; i++) first[i + 1] += first[i];
        to = new int[2 * m];
        by = new double[2 * m];
        ia = new int[m];
        ib = new int[m];
        int[] fill = Arrays.copyOf(first, n);
        for (int e = 0; e < m; e++) {
            to[ia[e] = fill[a[e]]++] = b[e];
            to[ib[e] = fill[b[e]]++] = a[e];
        }
        out = new int[n + 1];
        outs = members(of, fine, out, n);
        was = new double[n > PART ? n : 0];
        stiff = new double[m];
        held = new double[n];
        dg = new double[n];
        r = new double[n];
        u = new double[n];
        // boxes that do not grow together any more, houses apart, are not made fewer by looking from farther
        next = n > FEW && n < fine * .8 ? new Coarse(n, px, py, pz, m, a, b, side + 1, store) : null;
        store.back(px, py, pz);
        low = next == null && n <= 2 * FEW ? new double[n][] : null;
        for (int i = 0; low != null && i < n; i++) low[i] = new double[i + 1];
    }

    private static int find(int[] root, int i) {
        while (root[i] != i) i = root[i] = root[root[i]];
        return i;
    }

    /** The part of a finer node. */
    int of(int fine) {
        return of[fine];
    }

    /** What stands now: stiffness of the finer bonds, 0 for one that is gone, and of the finer nodes' hold on the ground. */
    void load(IntToDoubleFunction bond, IntToDoubleFunction ground) {
        bondsNew.clear();
        partsNew.clear();
        Arrays.fill(stiff, 0);
        Arrays.fill(held, 0);
        for (int i = 0; i < fine; i++) held[of[i]] += ground.applyAsDouble(i);
        for (int e = 0; e < bondsIn; e++) if (into[e] >= 0) stiff[into[e]] += bond.applyAsDouble(e);
        System.arraycopy(held, 0, dg, 0, n);
        for (int e = 0; e < m; e++) {
            dg[a[e]] += stiff[e];
            dg[b[e]] += stiff[e];
            by[ia[e]] = by[ib[e]] = stiff[e];
        }
        if (next != null) next.load(e -> stiff[e], i -> held[i]);
        if (low != null) factor(0);
    }

    /** A finer bond is of another stiffness, to be told by {@link #alter}. */
    void changed(int bond) {
        if (into[bond] >= 0) bondsNew.add(into[bond]);
    }

    /** The ground holds a finer node no more. */
    void bared(int node) {
        partsNew.add(of[node]);
    }

    /** The same as {@link #load} where only the bonds and nodes told of have changed: each sum anew in its old order, so nothing adds up over many of them. */
    void alter(IntToDoubleFunction bond, IntToDoubleFunction ground) {
        if (bondsNew.isEmpty() && partsNew.isEmpty()) return;
        if (from == null) {
            from = new int[m + 1];
            froms = members(into, bondsIn, from, m);
        }
        for (int c = 0, t = partsNew.size(); c < t; c++) {
            int i = partsNew.getInt(c);
            double v = 0;
            for (int k = out[i]; k < out[i + 1]; k++) v += ground.applyAsDouble(outs[k]);
            if (v == held[i]) continue;
            held[i] = v;
            if (next != null) next.bared(i);
        }
        for (int c = 0, t = bondsNew.size(); c < t; c++) {
            int e = bondsNew.getInt(c);
            double v = 0;
            for (int k = from[e]; k < from[e + 1]; k++) v += bond.applyAsDouble(froms[k]);
            if (v == stiff[e]) continue;
            stiff[e] = by[ia[e]] = by[ib[e]] = v;
            partsNew.add(a[e]);
            partsNew.add(b[e]);
            if (next != null) next.changed(e);
        }
        int least = n;
        for (int c = 0; c < partsNew.size(); c++) {
            int i = partsNew.getInt(c);
            double v = held[i];
            for (int k = first[i]; k < first[i + 1]; k++) v += by[k];
            dg[i] = v;
            least = Math.min(least, i);
        }
        bondsNew.clear();
        partsNew.clear();
        if (next != null) next.alter(e -> stiff[e], i -> held[i]);
        if (low != null) factor(least);
    }

    /** Of each of the {@code count} numbers in {@code of}, which has {@code size}, the places that have it, one after another; {@code first}: where each begins. */
    private int[] members(int[] of, int size, int[] first, int count) {
        for (int k = 0; k < size; k++) if (of[k] >= 0) first[of[k] + 1]++;
        for (int i = 1; i <= count; i++) first[i] += first[i - 1];
        int[] all = store.ints(first[count]), fill = first.clone();
        for (int k = 0; k < size; k++) if (of[k] >= 0) all[fill[of[k]]++] = k;
        return all;
    }

    /** The triangle from this row on: those before it depend on nothing that comes after. */
    private void factor(int from) {
        for (int j = from; j < n; j++) {
            double[] row = low[j];
            Arrays.fill(row, 0);
            for (int k = first[j]; k < first[j + 1]; k++) if (to[k] < j) row[to[k]] = -by[k];
            row[j] = dg[j];
            // nothing before a row's first bond
            int none = 0;
            while (none < j && row[none] == 0) none++;
            for (int k = none; k <= j; k++) {
                double v = row[k];
                double[] up = low[k];
                for (int q = none; q < k; q++) v -= row[q] * up[q];
                // a part of which nothing is left
                if (k == j) row[j] = v > 1e-9 * dg[j] && v > 0 ? Math.sqrt(v) : 0;
                else row[k] = up[k] > 0 ? v / up[k] : 0;
            }
        }
    }

    /** How many things {@link #gather} is. */
    int parts() {
        return Split.parts(n, PART);
    }

    /** {@link #r} of some of the parts, by what each finer node still lacks: {@code rest} at its {@code seat}. */
    void gather(int part, double[] rest, int[] seat) {
        for (int i = part * PART, end = Math.min(n, i + PART); i < end; i++) {
            double v = 0;
            for (int k = out[i]; k < out[i + 1]; k++) v += rest[seat[outs[k]]];
            r[i] = v;
        }
    }

    void clear() {
        Arrays.fill(r, 0);
    }

    /**
     * {@link #u} for {@link #r}. Going over the parts of the building one after another, each by the newest answer of those before it, evens out what lies near (Gauss-Seidel); where the work is cut a
     * part goes by what was before the cut (Jacobi between blocks). For a matrix like this one, where no row gives more than it holds, that comes to rest as well, a little later.
     */
    void solve(Split.Crew crew) {
        double[] r = this.r, u = this.u, dg = this.dg, was = this.was;
        if (low != null) {
            for (int i = 0; i < n; i++) {
                double v = r[i];
                double[] row = low[i];
                for (int k = 0; k < i; k++) v -= row[k] * u[k];
                u[i] = row[i] > 0 ? v / row[i] : 0;
            }
            for (int i = n - 1; i >= 0; i--) {
                double[] row = low[i];
                double v = u[i] = row[i] > 0 ? u[i] / row[i] : 0;
                if (v != 0) for (int k = 0; k < i; k++) u[k] -= row[k] * v;
            }
            return;
        }
        int parts = parts();
        // there and back in the opposite order, or the whole would not be symmetric
        crew.each(parts, (part, to, number) -> {
            int from = part * PART, end = Math.min(n, from + PART);
            for (int i = from; i < end; i++) {
                double v = r[i];
                for (int k = first[i]; k < first[i + 1]; k++) if (this.to[k] >= from && this.to[k] < i) v += by[k] * u[this.to[k]];
                u[i] = dg[i] > 0 ? v / dg[i] : 0;
            }
        });
        if (next != null) {
            crew.each(next.parts(), (part, to, number) -> {
                for (int c = part * PART, end = Math.min(next.n, c + PART); c < end; c++) {
                    double v = 0;
                    for (int q = next.out[c]; q < next.out[c + 1]; q++) {
                        int i = next.outs[q];
                        if (dg[i] > 0) v += pull(i, r[i] - dg[i] * u[i]);
                    }
                    next.r[c] = v;
                }
            });
            next.solve(crew);
        }
        crew.each(parts, (part, to, number) -> {
            for (int i = part * PART, end = Math.min(n, i + PART); i < end; i++) {
                if (next != null) u[i] += next.u[next.of[i]];
                if (parts > 1) was[i] = u[i];
            }
        });
        crew.each(parts, (part, to, number) -> {
            int from = part * PART, end = Math.min(n, from + PART);
            for (int i = end - 1; i >= from; i--) {
                double v = r[i];
                for (int k = first[i]; k < first[i + 1]; k++) {
                    int j = this.to[k];
                    v += by[k] * (j >= from && j < end ? u[j] : was[j]);
                }
                u[i] = dg[i] > 0 ? v / dg[i] : 0;
            }
        });
    }

    /** What the parts beside it give, and {@code rest}. */
    private double pull(int i, double rest) {
        double v = 0;
        for (int k = first[i], end = first[i + 1]; k < end; k++) v += by[k] * u[to[k]];
        return rest + v;
    }
}
