package ua.zentix.destruction.law;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** A building as it stands: where its weight has moved it, its proof, and how long its step may be. All of it hangs on its own blocks alone, so it is asked once for equal buildings, and before anything happens. */
final class Rest {
    /** Of the longest step that is stable. */
    static final double SAFE = .85;
    private static final Map<Integer, double[][]> KNOWN = new ConcurrentHashMap<>();

    static void forget() { KNOWN.clear(); }
    static void know(Ward.House h) { KNOWN.computeIfAbsent(h.kind(), k -> find(h)); }

    static double[][] find(Ward.House h) {
        Quick q = new Quick(h.town(), h.at(), .8);
        double[][] r = q.s.rest();
        return new double[][]{r[0], r[1], {step(q)}};
    }

    static Quick of(Ward.House h) { return new Quick(h.town(), h.at(), .8, KNOWN.get(h.kind())); }
    static double step(Ward.House h, Quick q) { double[][] r = KNOWN.get(h.kind()); return r == null ? step(q) : r[2][0]; }

    /** Found by rounds: the quickest sway of the whole building with its masses, where Quick takes the sum of all stiffness round its stiffest block. The damping is Quick's. */
    static double step(Quick d) {
        int n = d.n;
        double[] x = new double[6 * n], y = new double[6 * n];
        Random r = new Random(1);
        for (int i = 0; i < x.length; i++) x[i] = r.nextDouble() - .5;
        double l = 0;
        for (int it = 0; it < 400; it++) {
            d.g.times(x, y);
            double s = 0, was = l;
            for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) { double im = d.mi[i] * (k < 3 ? 1 : 6); y[6 * i + k] *= im; s += y[6 * i + k] * y[6 * i + k] / im; }
            l = s = Math.sqrt(s);
            for (int i = 0; i < y.length; i++) x[i] = y[i] / s;
            if (it > 20 && Math.abs(l - was) < 1e-4 * l) break;
        }
        // the rounds come from below; what they may still lack is in SAFE
        double w = Math.sqrt(l), ring = d.beta * w / 2;
        return SAFE * 2 / w * (Math.sqrt(1 + ring * ring) - ring);
    }
}
