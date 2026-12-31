package ua.zentix.destruction.law;

import java.util.*;

/**
 * The same law of forces and moments, but the building has its mass: an answer is one step of time (backward Euler), not a rest that never comes. What cracks first is then said by time and not by
 * a rule, a part that hangs free makes no equation unsolvable, and the work of a fall is its length in steps, not the number of its cracks.
 */
final class Timed {
    final Solid s;
    final double dt;
    final double[] v, u, r, z, p, ap, rest;
    long rounds, stale;
    int steps;
    double push;           // m/s2 along x while the ground shakes

    /** {@code dt}: seconds. The building rests under its weight and what it bears is proven. */
    Timed(Town t, List<int[]> at, double dt, double fine) {
        Solid plain = new Solid(t, at, 1);
        plain.solve(1e-6);
        plain.prove(Trial.MARGIN);
        Solid.step = 2 * dt;
        s = new Solid(t, at, 1);
        Solid.step = 0;
        for (int k = 0; k < 3; k++) System.arraycopy(plain.proven[k], 0, s.proven[k], 0, s.faces);
        System.arraycopy(plain.q, 0, s.q, 0, s.q.length);
        this.dt = dt;
        int m = 6 * s.n;
        v = new double[m]; r = new double[m]; z = new double[m]; p = new double[m]; ap = new double[m];
        u = s.q.clone();
        rest = s.f.clone();
    }

    List<Integer> fell = new ArrayList<>();

    /** One step; whether a joint gave. */
    boolean step(double fine) {
        steps++;
        s.release(fell);
        int m = 6 * s.n;
        double[] f = s.f;
        for (int i = 0; i < s.n; i++) {
            if (!s.here[i]) { for (int k = 0; k < 6; k++) { v[6 * i + k] = u[6 * i + k] = f[6 * i + k] = 0; } continue; }
            double w = s.mass[i] / dt / dt;
            for (int k = 0; k < 6; k++) {
                int c = 6 * i + k;
                f[c] = rest[c] + (k == 0 ? s.mass[i] * push : 0) + (k < 3 ? w : w / 6) * (u[c] + dt * v[c]);
                s.q[c] = u[c] + dt * v[c];
            }
        }
        solve(fine);
        for (int c = 0; c < m; c++) { v[c] = (s.q[c] - u[c]) / dt; u[c] = s.q[c]; }
        return s.give();
    }

    private void solve(double fine) {
        Grid g = s.g;
        int m = 6 * s.n;
        now1 = 0;
        double[] q = s.q;
        g.times(q, r);
        double all = 0, off = 0, rz = 0;
        for (int i = 0; i < m; i++) {
            r[i] = g.inv[21 * (i / 6)] == 0 ? 0 : s.f[i] - r[i];
            off += r[i] * r[i];
            all += rest[i] * rest[i];
        }
        for (int it = 0; it < 400 && off > fine * fine * all; it++) {
            if (levels) g.cycle(r, z);
            else for (int i = 0; i < s.n; i++) { int d = 21 * i, c = 6 * i; for (int k = 0; k < 6; k++) { double x = 0; for (int l = 0; l < 6; l++) x += g.inv[d + AT[k][l]] * r[c + l]; z[c + k] = x; } }
            double now = 0, pap = 0;
            for (int i = 0; i < m; i++) now += r[i] * z[i];
            double b = it == 0 ? 0 : now / rz;
            rz = now;
            for (int i = 0; i < m; i++) p[i] = z[i] + b * p[i];
            g.times(p, ap);
            for (int i = 0; i < m; i++) pap += p[i] * ap[i];
            if (!(pap > 0)) break;
            double al = rz / pap;
            off = 0;
            for (int i = 0; i < m; i++) { q[i] += al * p[i]; r[i] -= al * ap[i]; off += r[i] * r[i]; }
            rounds++;
            now1++;
        }
        if (levels && now1 > 14 && s.changed > 0) s.build();
    }
    private int now1;
    static boolean levels;
    static final int[][] AT = new int[6][6];
    static { for (int i = 0; i < 6; i++) for (int j = 0; j < 6; j++) AT[i][j] = Grid.at(i, j); }

    /** Goes on until nothing gave for {@code quiet} seconds. */
    void run(double fine, double quiet, double most) {
        double still = 0;
        for (double t = 0; t < most && still < quiet; t += dt) still = step(fine) ? 0 : still + dt;
        s.release(fell);
        s.unsettled = still < quiet;
    }

    public static void main(String[] a) {
        Object[][] all = {{"five storeys, 4 posts of a corner", Trial.storeys(0), new int[]{0, 0, 0, 5, 3, 5}}, {"bridge, a pier", Buildings.bridge(), new int[]{17, 0, 0, 18, 10, 6}}, {"tower, half of its foot", Buildings.tower(), new int[]{0, 0, 0, 6, 1, 4}}, {"cottage, front half", Buildings.cottage(), new int[]{0, 0, 0, 10, 3, 3}},
            {"flats, end 12 of the ground floor", Buildings.flats(), new int[]{0, 0, 0, 12, 2, 11}}};
        levels = a.length > 0;
        for (double strength : new double[]{.3, 1}) for (Object[] o : all) {
            Town t = (Town) o[1];
            int[] c = (int[]) o[2];
            List<int[]> at = Trial.blocks(t), take = Trial.blocks(t, c[0], c[1], c[2], c[3], c[4], c[5]);
            Solid.strength = strength;
            StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "%s, %d blocks, %.1f of the strength:%n", o[0], at.size(), strength));
            Set<Integer> first = null;
            for (double[] w : new double[][]{{1 / 60.0, 1e-4}, {1 / 60.0, 1e-5}, {1 / 120.0, 1e-4}, {1 / 20.0, 1e-4}}) {
                Timed d = null;
                double ms = 0;
                for (int warm = 0; warm < 2; warm++) {
                    d = new Timed(t, at, w[0], w[1]);
                    for (int[] x : take) d.s.take(d.s.at(x[0], x[1], x[2]));
                    long g = System.nanoTime();
                    d.run(w[1], .5, 6);
                    ms = (System.nanoTime() - g) / 1e6;
                }
                Set<Integer> f = new HashSet<>(d.fell), both = new HashSet<>(f);
                if (first == null) first = f;
                both.retainAll(first);
                b.append(String.format(Locale.ROOT, "    step 1/%.0f s, exact to %.0e: %5d fell (%d as in the first), %.2f s of play, %5.0f ms, %.1f ms a step, %.0f rounds a step%s%n", 1 / w[0], w[1], f.size(), both.size(), d.steps * w[0], ms, ms / d.steps, d.rounds / (double) d.steps, d.s.unsettled ? ", not settled" : ""));
            }
            System.out.print(b);
        }
    }
}
