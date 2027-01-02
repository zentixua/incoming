package ua.zentix.destruction.law;

import java.util.*;

/** How long a step could be: the quickest sway a building really has, found by rounds, against the bound Quick takes. */
final class Stiff {
    public static void main(String[] a) {
        Solid.strength = .4;
        Object[][] of = {{"wood", Home.OF[0][1]}, {"brick", Home.OF[1][1]}, {"masonry", Home.OF[2][1]}, {"storeys", Trial.storeys(2)}, {"cottage", Buildings.cottage()}, {"tower", Buildings.tower()}, {"bridge", Buildings.bridge()}};
        for (Object[] o : of) {
            Quick d = new Quick((Town) o[1], Trial.blocks((Town) o[1]), 1);
            int n = d.n;
            double[] x = new double[6 * n], y = new double[6 * n];
            Random r = new Random(1);
            for (int i = 0; i < x.length; i++) x[i] = r.nextDouble() - .5;
            double l = 0;
            int it = 0;
            for (; it < 3000; it++) {
                d.g.times(x, y);
                double s = 0, was = l;
                // in the coordinates in which the mass is one: sqrt(m) x
                for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) { double im = d.mi[i] * (k < 3 ? 1 : 6); y[6 * i + k] *= im; s += y[6 * i + k] * y[6 * i + k] / im; }
                s = Math.sqrt(s);
                l = s;
                for (int i = 0; i < y.length; i++) x[i] = y[i] / s;
                if (it > 50 && Math.abs(l - was) < 1e-6 * l) break;
            }
            double R = Quick.RING, real = 2 / Math.sqrt(l) * (Math.sqrt(1 + R * R) - R);
            System.out.printf(Locale.ROOT, "%-8s the bound allows %.4f ms, the building itself %.4f: %.2f times (%d rounds)%n", o[0], d.dt * 1e3, real * 1e3, real / d.dt, it);
        }
    }
}
