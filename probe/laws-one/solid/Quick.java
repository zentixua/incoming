package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.IntStream;

/**
 * The fall in time, by small steps that need no equations solved (central differences, as collapse codes do it). A step is as long as the stiffest joint allows a wave to be followed, some 0.2 ms, so a crack is
 * followed while it opens: what a joint has lost follows from how far it has been stretched and not from how often it was asked. Every block moves by the forces of its own joints alone, so the work cuts over threads.
 */
final class Quick {
    final Solid s;
    final Grid g;
    final int n, m, inertia;
    final double dt;
    final double[] v, f, w, load, mi;
    final List<Integer> fell = new ArrayList<>();
    long steps;
    double push, time, last;
    static int threads = Integer.getInteger("threads", 1);
    /** What presses on each block from outside, N by axis, or null. */
    double[] outer;
    /** What stood before bears this much more than it bore. */
    static final double MARGIN = Double.parseDouble(System.getProperty("margin", "2.4"));
    /** Joints that have parted: the two faces still lie on each other. They press and rub, they do not pull; bending only as far as the pressing force stays within the face. Gone when they have moved from each other by so much, m. */
    final boolean[] parted;
    static final boolean LIES = !Boolean.getBoolean("vanish");
    static final double OPEN = Double.parseDouble(System.getProperty("open", ".1")), SLIPS = Double.parseDouble(System.getProperty("slips", ".1"));
    /** Of critical, for a sway of 5 a second; and for what rings from block to block. */
    static final double SWAY = .05, RING = .1;
    final double alpha, beta;

    Quick(Town t, List<int[]> at, double fine) {
        // one order, whoever lists them: by height, then x, then z
        s = new Solid(t, sorted(at), 1);
        s.solve(1e-7);
        s.prove(MARGIN);
        g = s.g;
        // the answer at rest comes from rounds whose last digits hang on the order
        for (int i = 0; i < s.q.length; i++) s.q[i] = Math.rint(s.q[i] * 1e9) / 1e9;
        n = s.n; m = s.faces; inertia = s.inertia;
        parted = new boolean[m]; gone = new double[m][]; v = new double[6 * n]; f = new double[6 * n]; w = new double[6 * g.m]; load = s.f.clone(); mi = new double[n];
        double most = 0;
        double[] k = new double[n], r = new double[n];
        for (int e = 0; e < inertia; e++) for (int i : new int[]{g.a[e], g.b[e]}) if (i >= 0) { k[i] += g.kn[e]; r[i] += (g.kb[e] + g.kt[e] + .5 * g.ks[e]); }
        for (int i = 0; i < n; i++) { mi[i] = 1 / s.mass[i]; most = Math.max(most, Math.max(2 * k[i] * mi[i], 2 * r[i] * mi[i] * 6)); }
        double omega = Math.sqrt(most);
        alpha = 2 * SWAY * 2 * Math.PI * 5;
        beta = 2 * RING / omega;
        dt = fine * 2 / omega * (Math.sqrt(1 + RING * RING) - RING);
    }

    static List<int[]> sorted(List<int[]> at) {
        List<int[]> l = new ArrayList<>(at);
        l.sort(Comparator.<int[]>comparingInt(b -> b[1]).thenComparingInt(b -> b[0]).thenComparingInt(b -> b[2]));
        return l;
    }

    /** Of three, the same whichever is called x. */
    static double length(double x, double y, double z) {
        x *= x; y *= y; z *= z;
        double a = Math.max(x, Math.max(y, z)), c = Math.min(x, Math.min(y, z)), b = x == a ? (y == c ? z : y) : y == a ? (x == c ? z : x) : x == c ? y : x;
        return Math.sqrt(a + b + c);
    }

    private void joints(int from, int to) {
        double[] o = new double[6], d = new double[6];
        for (int e = from; e < to; e++) {
            int c = 6 * e;
            if (!s.on[e]) { for (int k = 0; k < 6; k++) w[c + k] = 0; continue; }
            g.joint(e, s.q, o);
            if (e < m && parted[e]) { g.joint(e, v, d); lie(e, o, d, c); continue; }
            if (e < m) give(e, o);
            g.joint(e, v, d);
            for (int k = 0; k < 6; k++) w[c + k] = o[k] + beta * d[k];
        }
    }

    /** What the two faces have slid, turned and been crushed for good, as the force it would have cost: so the force goes on from what it was, and nothing slid springs back. */
    private final double[][] gone;
    private void lie(int e, double[] o, double[] d, int c) {
        double x = g.nx[e], y = g.ny[e], z = g.nz[e], far = o[0] * x + o[1] * y + o[2] * z;
        double ax = o[0] - far * x, ay = o[1] - far * y, az = o[2] - far * z;
        if (far / g.kn[e] > OPEN || length(ax, ay, az) / g.ks[e] > SLIPS) { s.on[e] = false; s.soften(e, 1, 1, 1); gave = true; for (int k = 0; k < 6; k++) w[c + k] = 0; return; }
        double[] h = s.limits(e), was = gone[e];
        for (int k = 0; k < 6; k++) o[k] -= was[k];
        double p = o[0] * x + o[1] * y + o[2] * z;
        if (p >= 0) { for (int k = 0; k < 6; k++) w[c + k] = 0; return; }
        double press = Math.min(-p, h[1] * h[3]), vx = o[0] - p * x, vy = o[1] - p * y, vz = o[2] - p * z, slip = length(vx, vy, vz);
        double t = o[3] * x + o[4] * y + o[5] * z, bx = o[3] - t * x, by = o[4] - t * y, bz = o[5] - t * z, bent = length(bx, by, bz);
        double rub = Solid.RUB * press, kv = slip > rub ? rub / slip : 1, kt = Math.abs(t) > .4 * rub ? .4 * rub / Math.abs(t) : 1, kb = bent > .5 * press ? .5 * press / bent : 1;
        double back = Math.min(press, beta * (d[0] * x + d[1] * y + d[2] * z));
        for (int k = 0; k < 3; k++) {
            double q = k == 0 ? x : k == 1 ? y : z, f = -press * q + kv * (o[k] - p * q), b = kt * t * q + kb * (o[3 + k] - t * q);
            // rubbing and crushing are for good; tipping on an edge is not
            was[k] += o[k] - f;
            was[3 + k] += (1 - kt) * t * q;
            w[c + k] = f + back * q + (kv < 1 ? 0 : beta * (d[k] - (d[0] * x + d[1] * y + d[2] * z) * q));
            w[c + 3 + k] = b;
        }
    }

    /** Past its limit a joint bears no more than its limit: its stiffness is what that leaves at this stretch, and never comes back. */
    private boolean gave;
    private void give(int e, double[] o) {
        double[] h = s.limits(e);
        double x = g.nx[e], y = g.ny[e], z = g.nz[e], p = o[0] * x + o[1] * y + o[2] * z, t = o[3] * x + o[4] * y + o[5] * z;
        double vx = o[0] - p * x, vy = o[1] - p * y, vz = o[2] - p * z, bx = o[3] - t * x, by = o[4] - t * y, bz = o[5] - t * z;
        boolean straight = Math.abs(x) + Math.abs(y) + Math.abs(z) < 1.01;
        double bent = straight ? Math.abs(bx) + Math.abs(by) + Math.abs(bz) : length(bx, by, bz);
        double area = h[3], lever = h[4], b = lever == 0 ? 0 : bent / lever, a = p / area, pressed = Math.max(0, -a);
        double pull = (b + a) / h[0], crush = (b - a) / h[1], shear = lever == 0 ? 0 : (length(vx, vy, vz) / area + Math.abs(t) / lever * .8) / (h[2] + Solid.RUB * pressed), edge = b / (h[0] + pressed);
        if (pull <= 1 && crush <= 1 && shear <= 1) return;
        double kn = 1, kv = 1, kb = 1;
        if (pull > 1) { if (p > 0) kn = pull; kb = Math.max(1, p > 0 ? pull : edge); }
        if (crush > 1) { kn = Math.max(kn, crush); kb = Math.max(kb, crush); }
        if (shear > 1) kv = shear;
        if (kn == 1 && kv == 1 && kb == 1) return;
        for (int k = 0; k < 3; k++) { double q = k == 0 ? x : k == 1 ? y : z, along = p * q, across = o[k] - along, twist = t * q, bend = o[3 + k] - twist; o[k] = along / kn + across / kv; o[3 + k] = twist / kv + bend / kb; }
        s.soften(e, kn, kv, kb);
        gave = true;
        if (!s.on[e]) {
            if (LIES) {
                // from here on they only lie on each other, with the force they have if it presses
                s.whole(e);
                parted[e] = true;
                double q = o[0] * x + o[1] * y + o[2] * z;
                double[] now = new double[6];
                g.joint(e, s.q, now);
                gone[e] = now;
                if (q < 0) for (int k = 0; k < 6; k++) now[k] -= o[k]; else { double r = now[0] * x + now[1] * y + now[2] * z; for (int k = 0; k < 3; k++) now[k] = now[k] - r * (k == 0 ? x : k == 1 ? y : z); Arrays.fill(now, 3, 6, 0); Arrays.fill(o, 0); }
            } else Arrays.fill(o, 0);
        }
    }

    private void move(int from, int to) {
        double keep = 1 - alpha * dt;
        for (int i = from; i < to; i++) {
            if (!s.here[i]) continue;
            double x = load[6 * i] + push / mi[i], y = load[6 * i + 1], z = load[6 * i + 2], tx = 0, ty = 0, tz = 0;
            if (outer != null) { x += outer[3 * i]; y += outer[3 * i + 1]; z += outer[3 * i + 2]; }
            // the block is where it has turned to: weight over a leaning wall tips it
            double ox = s.q[6 * i + 3], oy = s.q[6 * i + 4], oz = s.q[6 * i + 5];
            for (int c = g.first[i]; c < g.first[i + 1]; c++) {
                int e = g.adj[c], o = 6 * e, q = o;
                double k = 1;
                if (g.a[e] != i) { k = -1; q += 3; }
                double ax = g.arm[q], ay = g.arm[q + 1], az = g.arm[q + 2], a = w[o], b = w[o + 1], d = w[o + 2];
                double rx = ax + (oy * az - oz * ay), ry = ay + (oz * ax - ox * az), rz = az + (ox * ay - oy * ax);
                x += k * a; y += k * b; z += k * d;
                tx += k * (w[o + 3] + (ry * d - rz * b)); ty += k * (w[o + 4] + (rz * a - rx * d)); tz += k * (w[o + 5] + (rx * b - ry * a));
            }
            double h = dt * mi[i];
            int j = 6 * i;
            v[j] = v[j] * keep + h * x; v[j + 1] = v[j + 1] * keep + h * y; v[j + 2] = v[j + 2] * keep + h * z;
            v[j + 3] = v[j + 3] * keep + 6 * h * tx; v[j + 4] = v[j + 4] * keep + 6 * h * ty; v[j + 5] = v[j + 5] * keep + 6 * h * tz;
            for (int k = 0; k < 6; k++) s.q[j + k] += dt * v[j + k];
        }
    }

    void step() {
        if (threads == 1) { joints(0, inertia); move(0, n); }
        else {
            IntStream.range(0, threads).parallel().forEach(k -> joints((int) ((long) inertia * k / threads), (int) ((long) inertia * (k + 1) / threads)));
            IntStream.range(0, threads).parallel().forEach(k -> move((int) ((long) n * k / threads), (int) ((long) n * (k + 1) / threads)));
        }
        steps++;
        time += dt;
        if (gave) { last = time; gave = false; }
    }

    /** Nothing moves any more: without this what tips slowly, and cracks nothing on its way, was taken for standing. */
    boolean still() {
        for (int i = 0; i < n; i++) if (s.here[i] && Math.abs(v[6 * i]) + Math.abs(v[6 * i + 1]) + Math.abs(v[6 * i + 2]) > .05) return false;
        return true;
    }

    /** Until nothing has given for so long, or so long in all. What hangs on nothing is let go 240 times a second. */
    void run(double quiet, double most) {
        double look = 0;
        while (time < most && (time - last < quiet || !still())) {
            if (time >= look) { s.release(fell); look += 1 / 240.; }
            step();
        }
        s.release(fell);
        s.unsettled = time - last < quiet;
    }

    static Object[][] all() {
        return new Object[][]{{"five storeys, a corner's posts", Trial.storeys(0), new int[]{0, 0, 0, 5, 3, 5}}, {"bridge, a pier", Buildings.bridge(), new int[]{17, 0, 0, 18, 10, 6}}, {"tower, half its foot", Buildings.tower(), new int[]{0, 0, 0, 6, 1, 4}}, {"cottage, its front half", Buildings.cottage(), new int[]{0, 0, 0, 10, 3, 3}}, {"flats, 12 m of the ground floor", Buildings.flats(), new int[]{0, 0, 0, 12, 2, 11}}};
    }

    /** strength from, to, by; then the buildings by number. */
    public static void main(String[] a) {
        double from = Double.parseDouble(a[0]), to = Double.parseDouble(a[1]), by = Double.parseDouble(a[2]);
        double[] fine = threads > 1 ? new double[]{.8} : new double[]{.8, .4, .2};
        List<double[]> work = new ArrayList<>();
        for (int k = 3; k < a.length; k++) for (double st = from; st <= to + 1e-9; st += by) for (double h : fine) work.add(new double[]{Integer.parseInt(a[k]), st, h});
        String[] out = new String[work.size()];
        (threads > 1 ? IntStream.range(0, out.length) : IntStream.range(0, out.length).parallel()).forEach(k -> {
            double[] q = work.get(k);
            Object[] o = all()[(int) q[0]];
            Town t = (Town) o[1];
            int[] c = (int[]) o[2];
            List<int[]> at = Trial.blocks(t), take = Trial.blocks(t, c[0], c[1], c[2], c[3], c[4], c[5]);
            Quick d;
            synchronized (Quick.class) { Solid.strength = q[1]; d = new Quick(t, at, q[2]); }
            for (int[] x : take) d.s.take(d.s.at(x[0], x[1], x[2]));
            long z = System.nanoTime();
            d.run(.5, Double.parseDouble(System.getProperty("most", "20")));
            out[k] = String.format(Locale.ROOT, "%5d%s (%.2f ms, %.1f s in %.1f s)", d.fell.size(), d.s.unsettled ? "+" : " ", d.dt * 1e3, d.time, (System.nanoTime() - z) / 1e9);
        });
        if (threads > 1) for (int k = 0; k < out.length; k++) System.out.println(all()[(int) work.get(k)[0]][0] + ", " + threads + " threads: " + out[k]);
        else for (int k = 0; k < out.length; k += 3) System.out.printf(Locale.ROOT, "%-32s strength %.3f: %s | %s | %s%n", all()[(int) work.get(k)[0]][0], work.get(k)[1], out[k], out[k + 1], out[k + 2]);
    }
}
