package solidb;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * What stands, by equilibrium alone. Blocks are rigid, the joint of two blocks bears forces and moments up to its limits, and under every block
 * hangs a net: the load of a block acts until the block has given way by one unit of length, then the net has it. Of all ways in which the joints can
 * bear, the one is taken that leaves the least load to the nets. Whoever hands load to its net is loose.
 * <p>
 * Said as mathematics: the least, over all u (place and turn of each block), of  sum of joints' work - sum of loads' work, a convex function with one least place. So
 * the answer is a property of the building and not of the way to it: {@link #solve} may be replaced by any other that finds the least.
 * Forces in kN, moments in kN m, a block is 1 m.
 */
final class Solid {
    // ---- numbers of the law; Sens.java shows what they do
    /** Share of the unit in which a joint reaches its pull: how stiff joints are. */
    double yield = 1e-4;
    /** Stiffness left past the limit, share: only so that the least place is one. */
    double hard = 1e-6;
    /** Over what way more a net takes the whole load. */
    double net = .1;
    /** Who leaves more than this share of its load to the net is loose. */
    double shed = .01;
    /** A joint bears this times what it bore as found, if that is more than its material's. */
    double margin = 2.4;
    /** A joint is broken once its faces moved apart by this, m or rad: far above what joints within their limits move, far below what a falling part does. */
    double gives = 3e-3;
    /** Largest force left over anywhere, kN: the solver's, not the law's. */
    double exact = 1e-5;

    final int n, m;
    final int[] x, y, z;
    final double[] w;
    /** Joints: lower and upper block, -1 the ground; axis 0..2, or 3.. over an edge; limits up and down by component: forces x y z, moments x y z. */
    final int[] a, b;
    final double[] k, up, down, ra, rb;
    /** Block takes part; a block held from outside. */
    final boolean[] here, held;
    /** Push on each block, kN, and how the last solve ended. */
    final double[] push;
    double[] u, left;
    int rounds, newtons;
    double off;
    static boolean trace;
    /** How much softer each stage of the search is than the one before; solver's. */
    double stage = .1;
    /** Solves that did not get there. */
    int stuck;
    static int most = 400;

    Solid(int[] x, int[] y, int[] z, double[] w, int[] a, int[] b, double[] k, double[] up, double[] down, double[] ra, double[] rb) {
        n = x.length; m = a.length;
        this.x = x; this.y = y; this.z = z; this.w = w; this.a = a; this.b = b; this.k = k; this.up = up; this.down = down; this.ra = ra; this.rb = rb;
        here = new boolean[n]; held = new boolean[n]; push = new double[3 * n];
        Arrays.fill(here, true);
    }

    boolean on(int j) {
        return (a[j] < 0 || here[a[j]]) && here[b[j]];
    }

    private boolean free(int i) {
        return i >= 0 && here[i] && !held[i];
    }

    /** Blocks with no way to the ground or to what is held. */
    List<Integer> adrift() {
        int[] p = new int[n + 1];
        for (int i = 0; i <= n; i++) p[i] = i;
        for (int j = 0; j < m; j++) if (on(j)) p[root(p, a[j] < 0 || held[a[j]] ? n : a[j])] = root(p, held[b[j]] ? n : b[j]);
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < n; i++) if (here[i] && !held[i] && root(p, i) != root(p, n)) out.add(i);
        return out;
    }

    static int root(int[] p, int i) {
        while (p[i] != i) i = p[i] = p[p[i]];
        return i;
    }

    /**
     * Lets go of what does not stand, until all that is left carries itself. Returns the blocks gone. Whether all stands, the nets say. What falls if not, the joints
     * say: weight does not end as a push does, so all goes that broken joints part from the ground, not just as much as would do to save the rest.
     */
    List<Integer> settle() {
        List<Integer> gone = new ArrayList<>();
        for (rounds = 0; ; rounds++) {
            for (int i : adrift()) { here[i] = false; gone.add(i); }
            solve(true);
            boolean stands = true;
            for (int i = 0; i < n; i++) stands &= !free(i) || left[i] <= shed;
            if (stands) return gone;
            int had = gone.size();
            for (int i : parted()) { here[i] = false; gone.add(i); }
            if (gone.size() == had) for (int i = 0; i < n; i++) if (free(i) && left[i] > shed) { here[i] = false; gone.add(i); }
        }
    }

    /** What hangs together with the ground by no joint that is whole. */
    private List<Integer> parted() {
        int[] p = new int[n + 1];
        for (int i = 0; i <= n; i++) p[i] = i;
        double[] s = new double[6];
        for (int j = 0; j < m; j++) if (on(j)) {
            way(j, u, s);
            double most = 0;
            for (double e : s) most = Math.max(most, Math.abs(e));
            if (most < gives) p[root(p, a[j] < 0 || held[a[j]] ? n : a[j])] = root(p, held[b[j]] ? n : b[j]);
        }
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < n; i++) if (free(i) && root(p, i) != root(p, n)) out.add(i);
        return out;
    }

    /** Learns what each joint bears as found; what bears more than its material could keeps that, with the margin. True if all stood by its material. */
    boolean prove() {
        solve(true);
        boolean all = true;
        for (int i = 0; i < n; i++) all &= !free(i) || left[i] <= shed;
        if (!all) { double h = hard; hard = .01; solve(false); hard = h; }
        double[] s = new double[6];
        for (int j = 0; j < m; j++) if (on(j)) {
            bears(j, all ? hard : .01, s);
            for (int c = 0; c < 6; c++) {
                up[6 * j + c] = Math.max(up[6 * j + c], margin * s[c]);
                down[6 * j + c] = Math.max(down[6 * j + c], -margin * s[c]);
            }
        }
        return all;
    }

    private void bears(int j, double h, double[] s) {
        way(j, u, s);
        for (int c = 0; c < 6; c++) {
            double t = s[c] * k[6 * j + c], p = up[6 * j + c], q = -down[6 * j + c];
            s[c] = t > p ? p + h * (t - p) : t < q ? q + h * (t - q) : t;
        }
    }

    /** How far the two faces of a joint moved from each other. */
    private void way(int j, double[] u, double[] d) {
        Arrays.fill(d, 0);
        for (int e = 0; e < 2; e++) {
            int i = e == 0 ? a[j] : b[j];
            if (!free(i)) continue;
            double[] r = e == 0 ? ra : rb;
            int o = 6 * i, q = 3 * j;
            double s = e == 0 ? -1 : 1, rx = r[q], ry = r[q + 1], rz = r[q + 2], tx = u[o + 3], ty = u[o + 4], tz = u[o + 5];
            d[0] += s * (u[o] + ty * rz - tz * ry); d[1] += s * (u[o + 1] + tz * rx - tx * rz); d[2] += s * (u[o + 2] + tx * ry - ty * rx);
            d[3] += s * tx; d[4] += s * ty; d[5] += s * tz;
        }
    }

    /** What is left over at each block: the downhill way of the whole. {@code kt}, {@code nt}: how stiff joints and nets are there. */
    private void rest(double[] u, boolean nets, double[] r, double[] kt, double[] nt) {
        Arrays.fill(r, 0);
        double[] s = new double[6];
        for (int j = 0; j < m; j++) if (on(j)) {
            way(j, u, s);
            for (int c = 0; c < 6; c++) {
                int o = 6 * j + c;
                double t = s[c] * k[o], p = up[o], q = -down[o], kk = k[o];
                if (t > p) { s[c] = p + hard * (t - p); kk *= hard; } else if (t < q) { s[c] = q + hard * (t - q); kk *= hard; } else s[c] = t;
                if (kt != null) kt[o] = kk;
            }
            for (int e = 0; e < 2; e++) {
                int i = e == 0 ? a[j] : b[j];
                if (!free(i)) continue;
                double[] v = e == 0 ? ra : rb;
                int o = 6 * i, q = 3 * j;
                double g = e == 0 ? 1 : -1, rx = v[q], ry = v[q + 1], rz = v[q + 2];
                r[o] += g * s[0]; r[o + 1] += g * s[1]; r[o + 2] += g * s[2];
                r[o + 3] += g * (s[3] + ry * s[2] - rz * s[1]); r[o + 4] += g * (s[4] + rz * s[0] - rx * s[2]); r[o + 5] += g * (s[5] + rx * s[1] - ry * s[0]);
            }
        }
        for (int i = 0; i < n; i++) if (free(i)) {
            double f = nets ? load(-u[6 * i + 1]) : 1;
            r[6 * i + 1] -= w[i] * f;
            if (nt != null) { nt[2 * i] = f > 0 && f < 1 ? w[i] / net : 0; nt[2 * i + 1] = 0; }
            double px = push[3 * i], py = push[3 * i + 1], pz = push[3 * i + 2], p = Math.sqrt(px * px + py * py + pz * pz);
            if (p > 0) {
                double s1 = (u[6 * i] * px + u[6 * i + 1] * py + u[6 * i + 2] * pz) / p, g = nets ? load(s1) : 1;
                r[6 * i] += px * g; r[6 * i + 1] += py * g; r[6 * i + 2] += pz * g;
                if (nt != null && g > 0 && g < 1) nt[2 * i + 1] = 1 / (net * p);
            }
        }
    }

    private double load(double way) {
        return way <= 1 ? 1 : way >= 1 + net ? 0 : 1 - (way - 1) / net;
    }

    /** The least place, by Newton's steps with an exact search along each. */
    void solve(boolean nets) {
        u = new double[6 * n];
        left = new double[n];
        int[] in = java.util.stream.IntStream.range(0, n).filter(this::free).toArray();
        if (in.length == 0) return;
        Factor f = new Factor(this, in);
        double[] r = new double[6 * n], kt = new double[6 * m], nt = new double[2 * n], d = new double[6 * n], v = new double[6 * n], q = new double[6 * n];
        int it = 0;
        double law = hard;
        // first as if joints only softened past their limits, then less and less stiff there: the last stage is the law, the ones before only lead to it
        for (double h = nets || law < .01 ? stage : law; ; h = Math.max(law, h * stage)) {
            hard = Math.max(h, law);
            for (int in1 = 0; it < most; it++, in1++) {
                rest(u, nets, r, kt, nt);
                off = 0;
                for (double e : r) off = Math.max(off, Math.abs(e));
                if (off < (hard > law ? 1e-2 : exact)) break;
                if (hard > law && in1 >= 12) break;
                f.take(kt, nt);
                System.arraycopy(r, 0, d, 0, r.length);
                f.solve(d);
                double g0 = dot(r, d), lo = 0, gl = g0, hi = -1, gh = 0, at = 1;
                for (int s = 0; s < 60; s++) {
                    for (int i = 0; i < v.length; i++) v[i] = u[i] + at * d[i];
                    rest(v, nets, q, null, null);
                    double g = dot(q, d);
                    if (Math.abs(g) <= .05 * g0) break;
                    if (g > 0) { lo = at; gl = g; } else { hi = at; gh = g; }
                    // between the two by the slope, every third time by halves
                    at = hi < 0 ? at * 2 : s % 3 == 2 ? (lo + hi) / 2 : lo + (hi - lo) * Math.min(.95, Math.max(.05, gl / (gl - gh)));
                }
                System.arraycopy(v, 0, u, 0, u.length);
                if (trace) System.out.printf("%d hard %.0e off %.3g at %.3g%n", it, hard, off, at);
            }
            if (hard <= law || it >= most) break;
            // nothing past its limit: the softer stages are the same
            if (off < exact && calm(kt)) break;
        }
        hard = law;
        if (off >= exact) stuck++;
        newtons += it;
        for (int i : in) {
            double px = push[3 * i], py = push[3 * i + 1], pz = push[3 * i + 2], p = Math.sqrt(px * px + py * py + pz * pz);
            left[i] = Math.max(1 - load(-u[6 * i + 1]), p > 0 ? 1 - load((u[6 * i] * px + u[6 * i + 1] * py + u[6 * i + 2] * pz) / p) : 0);
        }
    }

    private boolean calm(double[] kt) {
        for (int j = 0; j < m; j++) if (on(j)) for (int c = 0; c < 6; c++) if (kt[6 * j + c] < k[6 * j + c]) return false;
        return true;
    }

    private static double dot(double[] a, double[] b) {
        double s = 0;
        for (int i = 0; i < a.length; i++) s += a[i] * b[i];
        return s;
    }
}
