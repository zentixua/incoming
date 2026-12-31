import java.util.*;

/**
 * Several charges of 5 kg at one place: what is felt, by the gas equations (.5 m, open ground), as so many times what one alone gives; and by {@link #rule}.
 * With "rows": the rule alone for rows of 20 and 50, beside what the examiner of the third round had from the equations on a longer grid.
 */
public final class Two {
    static double[] felt(double[][] at, double kg, double[] off) {
        Euler e = new Euler(World.OPEN, .5, -10, -1, -12, 18, 12, 12);
        for (double[] c : at) e.give(c[0], .5, c[1], 1.1, kg * Parts.DETONATION, kg, kg);
        double[] r = new double[2 * off.length];
        while (e.time < .055) { double dt = e.longest(.45); e.step(dt); for (int i = 0; i < off.length; i++) { double p = e.p(e.at((int) ((off[i] + 10) / .5), 4, 24)) - Flow.P0; r[2 * i] = Math.max(r[2 * i], p); if (p > 0) r[2 * i + 1] += p * dt; } }
        return r;
    }
    static double comes(double r, double kg) { double t = 0; for (double x = .1; x < r; x += .2) t += .2 / (343 * Math.sqrt(1 + 6 * Parts.peak(x, kg) / (7 * Flow.P0))); return t; }
    /** Length of the pressure above the world's, s (Shock.phase). */
    static double phase(double r, double kg) { double w = Math.cbrt(kg), z = r / w, a = z / .02, b = z / .74, c = z / 6.9; return 1e-3 * w * 980 * (1 + Math.pow(z / .54, 10)) / ((1 + a * a * a) * (1 + Math.pow(b, 6)) * Math.sqrt(1 + c * c)); }
    /** How quickly it dies (Friedlander), so that peak, length and push of the curve agree. */
    static double dies(double top, double lasts, double push) { double lo = -5, hi = 60; for (int k = 0; k < 60; k++) { double b = (lo + hi) / 2 + 1e-9; if (top * lasts * (1 / b - (1 - Math.exp(-b)) / b / b) > push) lo = b; else hi = b; } return lo; }
    /**
     * Pressures add up by time, each with the suction behind it; never above the peak that one charge of all that press then would have from the nearest of them, nor, in one push, above that charge's push. A push
     * is over when nothing presses any more.
     */
    static double[] rule(double[][] at, double kg, double off) {
        double w = 1.8 * kg, peak = 0, push = 0, most = 0, dt = 5e-5, near = 1e9;
        int n = at.length;
        double[] r = new double[n], come = new double[n], top = new double[n], lasts = new double[n], b = new double[n];
        boolean[] in = new boolean[n];
        for (int k = 0; k < n; k++) { r[k] = Math.hypot(off - at[k][0], at[k][1]); come[k] = comes(r[k], w); top[k] = Parts.peak(r[k], w); lasts[k] = phase(r[k], w); b[k] = dies(top[k], lasts[k], Parts.impulse(r[k], w)); }
        for (double t = 0; t < .3; t += dt) {
            double p = 0, all = 0, close = 1e9;
            for (int k = 0; k < n; k++) {
                double s = (t - come[k]) / lasts[k];
                if (s < 0) continue;
                p += top[k] * (1 - s) * Math.exp(-b[k] * s);
                if (s < 1) { all += w; close = Math.min(close, r[k]); in[k] = true; }
            }
            if (p <= 0) { Arrays.fill(in, false); push = 0; continue; }
            if (all > 0) p = Math.min(p, Parts.peak(close, all));
            peak = Math.max(peak, p);
            double sum = 0, c = 1e9;
            for (int k = 0; k < n; k++) if (in[k]) { sum += w; c = Math.min(c, r[k]); }
            push += p * dt;
            most = Math.max(most, sum > 0 ? Math.min(push, Parts.impulse(c, sum)) : push);
        }
        return new double[]{peak, most};
    }
    public static void main(String[] a) {
        double[] off = {8, 14};
        for (int n : new int[]{5, 20, 50}) {
            double[][] row = new double[n][];
            for (int k = 0; k < n; k++) row[k] = new double[]{-2 * k, 0};
            double[] p = rule(row, 5, 8), q = rule(row, 5, 14), o = rule(new double[][]{{0, 0}}, 5, 8), u = rule(new double[][]{{0, 0}}, 5, 14);
            System.out.printf(Locale.ROOT, "row of %d behind each other: rule %.2f %.2f at 8 m, %.2f %.2f at 14 m%s%n", n, p[0] / o[0], p[1] / o[1], q[0] / u[0], q[1] / u[1], n == 20 ? " (equations: push 1.32 and 1.51)" : n == 5 ? " (push 1.34 and 1.65)" : "");
        }
        if (a.length > 0) return;
        double[] one = felt(new double[][]{{0, 0}}, 5, off);
        Map<String, double[][]> all = new LinkedHashMap<>();
        all.put("two at one place", new double[][]{{0, 0}, {0, 0}});
        all.put("two, 2 m behind", new double[][]{{0, 0}, {-2, 0}});
        all.put("two, 4 m behind", new double[][]{{0, 0}, {-4, 0}});
        all.put("two, 4 m aside", new double[][]{{0, 2}, {0, -2}});
        all.put("five in a line away, 2 m apart", new double[][]{{0, 0}, {-2, 0}, {-4, 0}, {-6, 0}, {-8, 0}});
        all.put("five in a line across, 2 m apart", new double[][]{{0, 0}, {0, 2}, {0, -2}, {0, 4}, {0, -4}});
        all.put("nine in a heap", new double[][]{{0, 0}, {0, 0}, {0, 0}, {0, 0}, {0, 0}, {0, 0}, {0, 0}, {0, 0}, {0, 0}});
        System.out.println("times one alone: peak and push at 8 m, at 14 m; equations | rule");
        for (var c : all.entrySet()) {
            double[] f = felt(c.getValue(), 5, off);
            StringBuilder b = new StringBuilder(String.format("%-34s", c.getKey()));
            for (int i = 0; i < 2; i++) { double[] r = rule(c.getValue(), 5, off[i]), s = rule(new double[][]{{0, 0}}, 5, off[i]); b.append(String.format(Locale.ROOT, "  %4.0f m: %.2f %.2f | %.2f %.2f", off[i], f[2 * i] / one[2 * i], f[2 * i + 1] / one[2 * i + 1], r[0] / s[0], r[1] / s[1])); }
            System.out.println(b);
        }
    }
}
