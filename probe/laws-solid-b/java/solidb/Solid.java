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
    /** How far a loss is asked about: till no joint at the border is loaded more by over this share of what it has to spare. 0: always the whole building, and that is the law: the referee's beam on leaves
     * (Referee.java) is said to stand by 0.25 and falls. */
    double felt = 0;
    /** Places as found, and the part now worked; null: all. */
    private double[] was;
    /** The last so many are not blocks but rigid parts of the building; how far each joint's faces were moved by what is not worked. */
    int bodies;
    private double @org.jetbrains.annotations.Nullable [] at;
    /** Blocks worked in the last settle, the most at once. */
    int worked;
    /** Push on each block, kN, and how the last solve ended. */
    final double[] push;
    double[] u, left;
    int rounds, newtons;
    double off;
    /** What of its secant stiffness (limit over way) a joint past its limit is given at first when the next step is worked out, 0..1; the solver's: it changes the way, not the place. */
    double gentle = 1;
    private double lean;
    /** The search begins at once with the law; if it has not arrived after so many steps, with joints that stay this stiff past their limits, and goes down to the law by this factor each time. The solver's. */
    private static final double[][] ROADS = {{0, 1, 120}, {1e-3, .03, 300}, {1e-2, .1, 300}, {1e-1, .1, 400}, {1, .3, 600}};
    private double first, ease;
    /** Solves that did not get there. */
    int stuck;
    private int most;

    Solid(int[] x, int[] y, int[] z, double[] w, int[] a, int[] b, double[] k, double[] up, double[] down, double[] ra, double[] rb) {
        n = x.length; m = a.length;
        this.x = x; this.y = y; this.z = z; this.w = w; this.a = a; this.b = b; this.k = k; this.up = up; this.down = down; this.ra = ra; this.rb = rb;
        here = new boolean[n]; ghost = new boolean[n]; spent = new boolean[n]; held = new boolean[n]; push = new double[3 * n];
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
        double[] up0 = up.clone(), down0 = down.clone();
        boolean[] stood = here.clone();
        if (weighs) for (int i = 0; i < n; i++) if (!here[i] && !spent[i]) here[i] = ghost[i] = true;
        for (int j = 0; j < m; j++) if (a[j] >= 0 && (ghost[a[j]] || ghost[b[j]])) {
            if (ghost[a[j]] && ghost[b[j]]) {
                // never stronger than rubble on a standing block, or more rubble could hold up what less did not
                for (int c = 0; c < 6; c++) { int o = 6 * j + c; double most = bits * Math.min(w[a[j]], w[b[j]]); up[o] = Math.min(up[o], most); down[o] = Math.min(down[o], most); }
                continue;
            }
            // rubble hangs on what stands and weighs on it; it holds next to nothing ({@link #bits}): of the forces between them only the one that presses what stands down is left, and what turns the rubble's own weight over the face
            boolean low = ghost[a[j]];
            double own = w[low ? a[j] : b[j]];
            for (int c = 0; c < 6; c++) {
                int o = 6 * j + c;
                double most = bits * own;
                // force on the lower-numbered side is +s: it lifts rubble a if s > 0, rubble b if s < 0
                up[o] = Math.min(up[o], c == 1 && !low ? 0 : most);
                down[o] = Math.min(down[o], c == 1 && low ? 0 : most);
            }
        } else if (a[j] < 0 && ghost[b[j]]) for (int c = 0; c < 6; c++) {
            int o = 6 * j + c;
            up[o] = Math.min(up[o], bits * w[b[j]]);
            down[o] = Math.min(down[o], bits * w[b[j]]);
        }
        List<Integer> gone = letGo();
        System.arraycopy(up0, 0, up, 0, up.length);
        System.arraycopy(down0, 0, down, 0, down.length);
        for (int i = 0; i < n; i++) { if (ghost[i]) here[i] = false; if (!here[i]) spent[i] = true; ghost[i] = false; }
        // the rubble is gone now, as weight, as counterweight and as prop: what is left must carry itself without it
        if (weighs) { int r = rounds; gone.addAll(letGo()); rounds += r; }
        for (int i = 0; i < n; i++) if (!here[i]) spent[i] = true;
        gone.removeIf(i -> !stood[i]);
        return gone;
    }

    /** What was taken goes on weighing until this event is settled; which blocks do so now, and which did in an event before. */
    boolean weighs = true;
    final boolean[] ghost, spent;
    /** What joints of rubble bear, by the weight of its blocks: enough to hang on what stands, far too little to hold it. */
    double bits = 6;

    private List<Integer> letGo() {
        List<Integer> gone = new ArrayList<>();
        for (rounds = 0; ; rounds++) {
            for (int i : adrift()) { here[i] = false; gone.add(i); }
            reach();
            boolean stands = true;
            for (int i = 0; i < n; i++) stands &= !free(i) || ghost[i] || left[i] <= shed;
            if (stands) return gone;
            int had = gone.size();
            for (int i : parted()) { here[i] = false; gone.add(i); }
            if (gone.size() == had) for (int i = 0; i < n; i++) if (free(i) && !ghost[i] && left[i] > shed) { here[i] = false; gone.add(i); }
        }
    }

    /** Solves all, unless what is round the loss shows already that nothing falls. */
    private void reach() {
        boolean calm = was != null && felt > 0;
        for (double p : push) calm &= p == 0;
        if (calm) for (int far = 5; far <= 10; far += 5) {
            int says = near(far);
            if (says > 0) { left = new double[n]; return; }
            // it gives way though all round it is rigid: so it does in the whole as well
            if (says < 0) break;
        }
        worked = n;
        solve(true);
    }

    /**
     * Says "stands" (1), "something falls" (-1) or nothing (0), never what falls: the blocks within {@code far} of the loss are worked, every part beyond that has no way to the ground but through them is one rigid body with its whole
     * weight, and what goes on to the ground elsewhere stays where it was. It stands if nothing gives way and no joint at the border is loaded more by over {@link #felt} of what it has to spare.
     */
    private int near(int far) {
        boolean[] in = new boolean[n];
        int count = 0, all = 0;
        for (int q = 0; q < n; q++) if (!here[q] || ghost[q]) for (int i = 0; i < n; i++) if (here[i] && !in[i] && Math.abs(x[q] - x[i]) <= far && Math.abs(y[q] - y[i]) <= far && Math.abs(z[q] - z[i]) <= far) { in[i] = true; count++; }
        for (int i = 0; i < n; i++) if (here[i]) all++;
        if (count > all * .6) return 0;
        int[] p = new int[n + 1], to = new int[n];
        for (int i = 0; i <= n; i++) p[i] = i;
        for (int i = 0; i < n; i++) if (here[i] && !in[i] && held[i]) p[root(p, i)] = root(p, n);
        for (int j = 0; j < m; j++) if (on(j) && !in[b[j]] && (a[j] < 0 || !in[a[j]])) p[root(p, a[j] < 0 ? n : a[j])] = root(p, b[j]);
        List<Integer> own = new ArrayList<>();
        java.util.Map<Integer, Integer> bodies = new java.util.TreeMap<>();
        for (int i = 0; i < n; i++) if (here[i] && in[i]) { to[i] = own.size(); own.add(i); }
        int blocks = own.size();
        for (int i = 0; i < n; i++) if (here[i] && !in[i]) {
            int r = root(p, i);
            to[i] = r == root(p, n) ? -1 : bodies.computeIfAbsent(r, q -> blocks + bodies.size());
        }
        int c = blocks + bodies.size(), x0 = Arrays.stream(x).min().orElse(0), y0 = Arrays.stream(y).min().orElse(0), z0 = Arrays.stream(z).min().orElse(0);
        double[] cw = new double[c], cx = new double[c], cy = new double[c], cz = new double[c];
        for (int i = 0; i < n; i++) if (here[i] && to[i] >= 0) { int q = to[i]; cw[q] += w[i]; cx[q] += w[i] * (x[i] - x0); cy[q] += w[i] * (y[i] - y0); cz[q] += w[i] * (z[i] - z0); }
        int[] sx = new int[c], sy = new int[c], sz = new int[c];
        for (int q = 0; q < c; q++) { cx[q] /= cw[q]; cy[q] /= cw[q]; cz[q] /= cw[q]; if (q < blocks) { sx[q] = x[own.get(q)] - x0; sy[q] = y[own.get(q)] - y0; sz[q] = z[own.get(q)] - z0; } }
        int[] js = java.util.stream.IntStream.range(0, m).filter(j -> on(j) && (in[b[j]] || a[j] >= 0 && in[a[j]])).toArray();
        int k0 = js.length;
        int[] sa = new int[k0], sb = new int[k0];
        double[] sk = new double[6 * k0], su = new double[6 * k0], sd = new double[6 * k0], ar = new double[3 * k0], br = new double[3 * k0], at = new double[6 * k0], d = new double[6];
        double[] only = new double[6 * n];
        for (int i = 0; i < n; i++) if (here[i] && !in[i]) System.arraycopy(was, 6 * i, only, 6 * i, 6);
        for (int q = 0; q < k0; q++) {
            int j = js[q], A = a[j] < 0 ? -1 : to[a[j]], B = to[b[j]];
            System.arraycopy(k, 6 * j, sk, 6 * q, 6); System.arraycopy(up, 6 * j, su, 6 * q, 6); System.arraycopy(down, 6 * j, sd, 6 * q, 6);
            way(j, only, d);
            System.arraycopy(d, 0, at, 6 * q, 6);
            for (int e = 0; e < 3; e++) {
                int[] l = e == 0 ? x : e == 1 ? y : z;
                int l0 = e == 0 ? x0 : e == 1 ? y0 : z0;
                double[] m0 = e == 0 ? cx : e == 1 ? cy : cz;
                ar[3 * q + e] = ra[3 * j + e] + (A < 0 ? 0 : l[a[j]] - l0 - m0[A]);
                br[3 * q + e] = rb[3 * j + e] + (B < 0 ? 0 : l[b[j]] - l0 - m0[B]);
            }
            sa[q] = A;
            sb[q] = B;
            if (B < 0) {
                // the ground is always the first of the two: the joint is turned round
                sa[q] = -1;
                sb[q] = A;
                for (int e = 0; e < 3; e++) { br[3 * q + e] = ar[3 * q + e]; ar[3 * q + e] = 0; }
                for (int e = 0; e < 6; e++) { double h = su[6 * q + e]; su[6 * q + e] = sd[6 * q + e]; sd[6 * q + e] = h; at[6 * q + e] = -at[6 * q + e]; }
            }
        }
        Solid s = new Solid(sx, sy, sz, cw, sa, sb, sk, su, sd, ar, br);
        s.bodies = bodies.size();
        s.at = at;
        s.yield = yield; s.hard = hard; s.net = net; s.shed = shed; s.exact = exact; s.gentle = gentle;
        for (int i = 0; i < blocks; i++) s.held[i] = held[own.get(i)];
        s.solve(true);
        newtons += s.newtons;
        worked = Math.max(worked, blocks);
        if (s.stuck > 0) return 0;
        for (int i = 0; i < c; i++) if (s.left[i] > shed && (i >= blocks || !ghost[own.get(i)])) return -1;
        double[] f0 = new double[6], f1 = new double[6];
        for (int q = 0; q < k0; q++) {
            int j = js[q];
            if (a[j] < 0 || in[a[j]] == in[b[j]]) continue;
            way(j, was, f0);
            s.way(q, s.u, f1);
            boolean turned = to[b[j]] < 0;
            for (int e = 0; e < 6; e++) {
                double kk = k[6 * j + e], g0 = f0[e] * kk, g1 = (turned ? -f1[e] : f1[e]) * kk;
                if (g1 > 0 && g1 - Math.max(0, g0) > felt * (up[6 * j + e] - Math.max(0, g0)) || g1 < 0 && Math.min(0, g0) - g1 > felt * (down[6 * j + e] + Math.min(0, g0))) return 0;
            }
        }
        return 1;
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
            // who bears more than his material could is of better stuff, and that whichever way he is loaded next
            double most = 1;
            for (int c = 0; c < 6; c++) most = Math.max(most, margin * Math.abs(s[c]) / (s[c] > 0 ? up[6 * j + c] : down[6 * j + c]));
            for (int c = 0; c < 6; c++) { up[6 * j + c] *= most; down[6 * j + c] *= most; }
        }
        if (!all) solve(true);
        was = u.clone();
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
    void way(int j, double[] u, double[] d) {
        if (at == null) Arrays.fill(d, 0); else System.arraycopy(at, 6 * j, d, 0, 6);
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
                if (t > p) { s[c] = p + hard * (t - p); kk *= Math.max(hard, lean * p / t); } else if (t < q) { s[c] = q + hard * (t - q); kk *= Math.max(hard, lean * q / t); } else s[c] = t;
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

    /** The least place, by Newton's steps with an exact search along each.*/
    void solve(boolean nets) {
        for (double[] road : ROADS) {
            first = road[0];
            ease = road[1];
            most = (int) road[2];
            seek(nets);
            if (off < exact) return;
        }
        stuck++;
    }

    private void seek(boolean nets) {
        off = 0;
        u = new double[6 * n];
        left = new double[n];
        int[] work = java.util.stream.IntStream.range(0, n).filter(this::free).toArray();
        if (work.length == 0) return;
        Factor f = new Factor(this, work);
        double[] r = new double[6 * n], kt = new double[6 * m], nt = new double[2 * n], d = new double[6 * n], v = new double[6 * n], q = new double[6 * n];
        double[] full = new double[6 * n];
        boolean cut = false;
        int it = 0;
        lean = gentle;
        double law = hard;
        hard = Math.max(law, first);
        for (; it < most; it++) {
            rest(u, nets, r, kt, nt);
            off = 0;
            for (double e : r) off = Math.max(off, Math.abs(e));
            if (off < (hard > law ? .1 : exact)) {
                if (hard <= law) break;
                hard = Math.max(law, hard * ease);
                cut = false;
                continue;
            }
            if (cut) across(nets, u, full, kt, nt);
            f.take(kt, nt);
            System.arraycopy(r, 0, d, 0, r.length);
            f.solve(d);
            double at = along(nets, r, d, v, q);
            cut = at < .5;
            if (cut) for (int i = 0; i < full.length; i++) full[i] = u[i] + d[i];
            System.arraycopy(v, 0, u, 0, u.length);
            // a step that had to be cut asks for more stiffness next time, one that went through for less
            lean = at < .2 ? Math.min(1, Math.max(lean, 1e-4) * 8) : at > .6 ? (lean < 1e-5 ? 0 : lean / 8) : lean;
        }
        hard = law;
        newtons += it;
        for (int i : work) {
            double px = push[3 * i], py = push[3 * i + 1], pz = push[3 * i + 2], p = Math.sqrt(px * px + py * py + pz * pz);
            left[i] = Math.max(1 - load(-u[6 * i + 1]), p > 0 ? 1 - load((u[6 * i] * px + u[6 * i + 1] * py + u[6 * i + 2] * pz) / p) : 0);
        }
    }

    /** What the joints cannot bear, kN m: loads' work less joints' at the least place. Never less after more is taken, the whole load of what was taken counted ({@link #whole}). */
    double unborne() {
        double e = 0;
        double[] s = new double[6];
        for (int j = 0; j < m; j++) if (on(j)) {
            way(j, u, s);
            for (int c = 0; c < 6; c++) {
                int o = 6 * j + c;
                double v = Math.abs(s[c]), l = s[c] > 0 ? up[o] : down[o], y = l / k[o];
                e -= v <= y ? k[o] * v * v / 2 : l * y / 2 + l * (v - y) + hard * k[o] * (v - y) * (v - y) / 2;
            }
        }
        for (int i = 0; i < n; i++) if (free(i)) {
            double v = -u[6 * i + 1];
            e += w[i] * (v <= 1 ? v : v >= 1 + net ? 1 + net / 2 : v - (v - 1) * (v - 1) / (2 * net));
        }
        return e;
    }

    /** The same of a block that nothing bears. */
    double whole(int i) {
        return w[i] * (1 + net / 2);
    }

    /**
     * A step that was cut met joints that turn stiff again on its way, which the stiffness where it began does not show. So each joint and net gets what it has on the whole between here and where the
     * step wanted to go, if that is more.
     */
    private void across(boolean nets, double[] u, double[] to, double[] kt, double[] nt) {
        double[] s = new double[6], e = new double[6];
        for (int j = 0; j < m; j++) if (on(j)) {
            way(j, u, s);
            way(j, to, e);
            for (int c = 0; c < 6; c++) {
                int o = 6 * j + c;
                double w = e[c] - s[c];
                if (Math.abs(w) > 1e-15) kt[o] = Math.min(k[o], Math.max(kt[o], (force(o, e[c]) - force(o, s[c])) / w));
            }
        }
        if (nets) for (int i = 0; i < n; i++) if (free(i)) {
            double a = -u[6 * i + 1], b = -to[6 * i + 1];
            if (Math.abs(b - a) > 1e-15) nt[2 * i] = Math.max(nt[2 * i], w[i] * (load(a) - load(b)) / (b - a));
        }
    }

    private double force(int o, double way) {
        double t = way * k[o], p = up[o], q = -down[o];
        return t > p ? p + hard * (t - p) : t < q ? q + hard * (t - q) : t;
    }

    /** The least place on the line from {@link #u} along {@code d}, into {@code v}; how far along it is. */
    private double along(boolean nets, double[] r, double[] d, double[] v, double[] q) {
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
        return at;
    }

    private static double dot(double[] a, double[] b) {
        double s = 0;
        for (int i = 0; i < a.length; i++) s += a[i] * b[i];
        return s;
    }
}
