package ua.zentix.destruction.law;

import java.util.*;

/**
 * What a craft's joints bear. It stands on nothing: it is carried where its mod says it is (a balloon's blocks, wings, wheels), and each part of it takes the same speed up. So of every block its weight's share goes from face to face to
 * what carries it, by the same net as in {@link Stand}, and a joint bears by how it lies to the weight: pressed or pulled across it, shorn along it. How far a block is from what carries it counts by how far that goes across the weight.
 * What no way joins to the rest is a craft of its own; where nothing carries a part it falls whole, and nothing in it is asked.
 */
final class Hull {
    private static final double MARGIN = 2.4, WHOLE = 1, MORE = .5, WORSE = 1.15, REACH = 3.45;
    final Land a;
    final int[] cell;
    private final int[] of;
    final boolean[] here;
    private final double[] lifts;
    private final double[] way0;
    /** How many times its stuff a block's joints have been seen to bear. */
    private double[] spare;
    /** Of every block: which part it is of after the burst, 0 for lost. */
    int[] part;
    int parts, torn;

    /** @param lift kg-weights its mod says each block carries, by cell; none: it floats as it is */
    Hull(Land a, Map<Integer, Double> lift) {
        this.a = a;
        int n = 0;
        of = new int[a.holds.length];
        Arrays.fill(of, -1);
        int[] c = new int[of.length];
        for (int i = 0; i < of.length; i++) if (a.cells.at(a.x(i), a.y(i), a.z(i)) != Stuff.AIR) { of[i] = n; c[n++] = i; }
        cell = Arrays.copyOf(c, n);
        here = new boolean[n];
        Arrays.fill(here, true);
        lifts = new double[n];
        lift.forEach((k, v) -> lifts[of[k]] = v);
        way0 = ways();
        // what it bears as found it is seen to bear, with a margin, as Stand has it
        spare = new double[n];
        Arrays.fill(spare, 1);
        for (int round = 0; round < 400; round++) {
            boolean[] in = stuck(MARGIN);
            if (in == null) break;
            double[] to = spare.clone();
            boolean[] seen = new boolean[n];
            double[] g = down();
            // part by part: the joints out of it bear what it takes, and only they
            for (int s = 0; s < n; s++) if (in[s] && !seen[s]) {
                List<Integer> q = new ArrayList<>(List.of(s));
                Set<Integer> rim = new TreeSet<>();
                seen[s] = true;
                double load = 0, can = 0;
                for (int k = 0; k < q.size(); k++) {
                    int i = q.get(k);
                    load += MARGIN * 9.81 * (now[i] - lifts[i]);
                    for (int d = 0; d < 18; d++) { int j = beside(i, d); if (j < 0) continue; if (in[j]) { if (!seen[j]) { seen[j] = true; q.add(j); } } else { can += bears(i, j, d, g); rim.add(i); rim.add(j); } }
                }
                double by = Math.min(1e6, Math.max(1.02, 1.001 * load / Math.max(1, can)));
                if (round > 60) rim.addAll(q);
                for (int i : rim) to[i] = Math.max(to[i], spare[i] * by);
            }
            spare = to;
        }
    }
    /** kg each block weighs in what it is carried with. */
    private double[] now;
    private Stuff stuff(int i) { int c = cell[i]; return a.cells.at(a.x(c), a.y(c), a.z(c)); }
    private int beside(int i, int k) {
        int c = cell[i], d = k < 6 ? 0 : k - 6, x = k < 6 ? Grids.D[k][0] : E[d][0], y = k < 6 ? Grids.D[k][1] : E[d][1], z = k < 6 ? Grids.D[k][2] : E[d][2], e = a.cell(a.x(c) + x, a.y(c) + y, a.z(c) + z), j = e < 0 ? -1 : of[e];
        if (j < 0 || !here[j]) return -1;
        // corner to corner only what had no neighbour in common as built: blocks do not begin to hold each other when the one between them goes
        if (k > 5) for (int n = 0; n < 3; n++) if (E[d][n] != 0 && built(a.x(c) + (n == 0 ? x : 0), a.y(c) + (n == 1 ? y : 0), a.z(c) + (n == 2 ? z : 0))) return -1;
        return j;
    }
    private boolean built(int x, int y, int z) { int e = a.cell(x, y, z); return e >= 0 && of[e] >= 0; }
    private static final int[][] E = {{1, 1, 0}, {1, -1, 0}, {-1, 1, 0}, {-1, -1, 0}, {1, 0, 1}, {1, 0, -1}, {-1, 0, 1}, {-1, 0, -1}, {0, 1, 1}, {0, 1, -1}, {0, -1, 1}, {0, -1, -1}};

    /** What hangs together, by faces and edges as the craft's own mod has it. */
    private int split(int[] to) {
        int p = 0;
        int[] q = new int[cell.length];
        for (int s = 0; s < cell.length; s++) if (here[s] && to[s] == 0) {
            int t = 1;
            to[s] = ++p; q[0] = s;
            for (int k = 0; k < t; k++) for (int d = 0; d < 18; d++) { int j = beside(q[k], d); if (j >= 0 && to[j] == 0 && !cut(q[k], j)) { to[j] = p; q[t++] = j; } }
        }
        return p;
    }
    private static int back(int d) { return d < 6 ? d ^ 1 : 6 + (d - 6 ^ 3); }
    private boolean[] side;
    private boolean cut(int i, int j) { return side != null && side[i] != side[j]; }

    private double[] down() { double[] g = a.pose.in(0, -1, 0); for (int k = 0; k < 3; k++) if (Math.abs(g[k]) < 1e-9) g[k] = 0; return g; }

    /** How far across the weight each block is from what carries it, in reaches (as Stand's: by its stuff, and by the height of the run it is in). */
    private double[] ways() {
        double[] g = down(), w = new double[cell.length];
        Arrays.fill(w, 1e9);
        PriorityQueue<double[]> q = new PriorityQueue<>(Comparator.comparingDouble(v -> v[0]));
        for (int i = 0; i < w.length; i++) if (here[i] && lifts[i] > 0) { w[i] = 0; q.add(new double[]{0, i}); }
        while (!q.isEmpty()) {
            double[] v = q.poll();
            int i = (int) v[1];
            if (v[0] > w[i]) continue;
            for (int d = 0; d < 18; d++) {
                int j = beside(i, d);
                if (j < 0) continue;
                int[] e = d < 6 ? Grids.D[d] : E[d - 6];
                double up = e[0] * g[0] + e[1] * g[1] + e[2] * g[2], across = Math.sqrt(Math.max(0, (d < 6 ? 1 : 2) - up * up));
                double l = v[0] + across * cost(j, g);
                l = Math.rint(l * 1e6) / 1e6;
                if (l < w[j]) { w[j] = l; q.add(new double[]{l, j}); }
            }
        }
        return w;
    }
    private double cost(int j, double[] g) {
        Stuff s = stuff(j);
        if (!s.plate()) return .3;
        // the run along the axis nearest to the weight
        int k = Math.abs(g[1]) >= Math.max(Math.abs(g[0]), Math.abs(g[2])) ? 1 : Math.abs(g[0]) >= Math.abs(g[2]) ? 0 : 2, run = 1;
        for (int d = 2 * k; d < 2 * k + 2; d++) for (int i = j, n; (n = nextBuilt(i, d)) >= 0 && stuff(n).plate(); i = n) run++;
        return Math.sqrt((s.hold().weight() + 1) / Math.max(.01, s.hold().pull())) / (REACH * Math.sqrt(run));
    }
    private int nextBuilt(int i, int d) { int c = cell[i], e = a.cell(a.x(c) + Grids.D[d][0], a.y(c) + Grids.D[d][1], a.z(c) + Grids.D[d][2]); return e < 0 ? -1 : of[e]; }

    /** N a joint bears of a weight that goes along {@code g} (own axes) through a face with the way {@code d}. */
    double bears(int i, int j, int d, double[] g) {
        Stuff s = stuff(i), t = stuff(j);
        // corner to corner: a tenth of what it bears pressed, whichever way it lies, as Stand has it
        if (d > 5) return Math.min(spare[i], spare[j]) * .1 * Math.min(s.thickness() * crush(s), t.thickness() * crush(t));
        double c = Grids.D[d][0] * g[0] + Grids.D[d][1] * g[1] + Grids.D[d][2] * g[2], along = Math.sqrt(Math.max(0, 1 - c * c));
        double crush = Math.min(s.thickness() * crush(s), t.thickness() * crush(t)), pull = Math.min(s.thickness() * pull(s), t.thickness() * pull(t));
        return Math.min(spare[i], spare[j]) / Math.max(Math.abs(c) / (c > 0 ? crush : pull), along / (.1 * crush));
    }
    private static double crush(Stuff s) { return 5e6 * s.hold().crush() / 30; }
    private static double pull(Stuff s) { double p = s.bend() * (s.turn() > 0 ? 1 : .1); return p > 0 ? p : crush(s) / 10; }

    /** The blocks whose weight does not get to what carries them, each part for itself; null: none. Whole newtons, a greatest flow (Edmonds and Karp 1972). */
    private boolean[] stuck(double times) {
        double[] g = down();
        int n = cell.length;
        int[] to = new int[n];
        int p = split(to);
        double[] kg = new double[p + 1], up = new double[p + 1];
        for (int i = 0; i < n; i++) if (here[i]) { kg[to[i]] += stuff(i).mass(); up[to[i]] += lifts[i]; }
        long[] has = new long[n], out = new long[n];
        long[][] cap = new long[n][18];
        now = new double[n];
        for (int i = 0; i < n; i++) if (here[i]) now[i] = stuff(i).mass() * up[to[i]] / kg[to[i]];
        for (int i = 0; i < n; i++) if (here[i] && up[to[i]] > 0) {
            // every block takes the same speed up: its load is its share of what lifts the part; what whole numbers leave over, half a one a block, finds room
            has[i] = Math.round(981 * times * stuff(i).mass() * up[to[i]] / kg[to[i]]);
            out[i] = lifts[i] > 0 ? Math.round(981 * times * lifts[i]) + n : 0;
            for (int d = 0; d < 18; d++) { int j = beside(i, d); if (j >= 0) cap[i][d] = Math.round(100 * bears(i, j, d, g)); }
        }
        long short_ = 0;
        int[] from = new int[n], q = new int[n];
        for (int s = 0; s < n; s++) while (has[s] > 0) {
            Arrays.fill(from, -1);
            from[s] = 6;
            int t = 1, end = -1;
            q[0] = s;
            for (int k = 0; k < t && end < 0; k++) {
                int i = q[k];
                if (out[i] > 0) { end = i; break; }
                for (int d = 0; d < 18; d++) { int j = cap[i][d] > 0 ? beside(i, d) : -1; if (j >= 0 && from[j] < 0) { from[j] = d; q[t++] = j; } }
            }
            if (end < 0) break;
            long f = Math.min(has[s], out[end]);
            for (int i = end; i != s; i = beside(i, back(from[i]))) f = Math.min(f, cap[beside(i, back(from[i]))][from[i]]);
            for (int i = end; i != s; ) { int b = beside(i, back(from[i])); cap[b][from[i]] -= f; cap[i][back(from[i])] += f; i = b; }
            has[s] -= f; out[end] -= f;
        }
        boolean[] in = new boolean[n];
        int t = 0;
        for (int i = 0; i < n; i++) if (has[i] > 60) { in[i] = true; q[t++] = i; }
        if (t == 0) return null;
        for (int k = 0; k < t; k++) for (int d = 0; d < 18; d++) { int j = cap[q[k]][d] > 0 ? beside(q[k], d) : -1; if (j >= 0 && !in[j]) { in[j] = true; q[t++] = j; } }
        return in;
    }

    /** Blocks are gone: what then lets go, and the parts that are left. */
    void after(boolean[] gone) {
        for (int i = 0; i < cell.length; i++) if (gone[cell[i]]) here[i] = false;
        side = new boolean[cell.length];
        for (int round = 0; round < 50; round++) {
            boolean[] in = stuck(1);
            boolean any = false;
            if (in != null) for (int i = 0; i < in.length; i++) if (in[i] && !side[i]) { side[i] = true; torn++; any = true; }
            double[] w = ways();
            int[] to = new int[cell.length];
            int p = split(to);
            boolean[] carried = new boolean[p + 1];
            for (int i = 0; i < w.length; i++) if (here[i] && lifts[i] > 0) carried[to[i]] = true;
            for (int i = 0; i < w.length; i++) if (here[i] && !side[i] && carried[to[i]] && way0[i] < 1e9 && w[i] > Math.max(WHOLE, way0[i] * WORSE + MORE)) { side[i] = true; torn++; any = true; }
            if (!any) break;
            // what is torn off hangs on no more: for the next look it is not there
            for (int i = 0; i < side.length; i++) if (side[i]) here[i] = false;
        }
        for (int i = 0; i < here.length; i++) here[i] = !gone[cell[i]];
        part = new int[cell.length];
        parts = split(part);
    }
    double mass(int p) { double m = 0; for (int i = 0; i < part.length; i++) if (part[i] == p) m += stuff(i).mass(); return m; }
}
