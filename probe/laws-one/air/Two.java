import java.util.*;

/**
 * Several charges of 5 kg at one place: what is felt, by the gas equations (.5 m, open ground), as so many times what one alone gives; and by the rule: the
 * pressures add up by time, but never above what one charge of all that has come would give from the nearest place. No groups.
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
    /** Peak and push of the summed pressures by time, and never above what one charge of all that has come by then would give from the nearest place. */
    static double[] rule(double[][] at, double kg, double off) {
        double w = 1.8 * kg, near = 1e9, peak = 0, push = 0, most = 0, dt = 5e-5;
        for (double[] a : at) near = Math.min(near, Math.hypot(off - a[0], a[1]));
        for (double t = 0; t < .055; t += dt) {
            double p = 0, come = 0;
            for (double[] a : at) {
                double r = Math.hypot(off - a[0], a[1]), s = t - comes(r, w), top = Parts.peak(r, w), lasts = 2 * Parts.impulse(r, w) / top;
                // the triangle of peak and push
                if (s >= 0 && s < lasts) { p += top * (1 - s / lasts); come += w; }
            }
            if (come > 0) p = Math.min(p, Parts.peak(near, come));
            peak = Math.max(peak, p);
            // a push is over when nothing presses any more
            push = p > 0 ? push + p * dt : 0;
            most = Math.max(most, push);
        }
        return new double[]{peak, Math.min(most, Parts.impulse(near, w * at.length))};
    }
    public static void main(String[] a) {
        double[] off = {8, 14};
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
