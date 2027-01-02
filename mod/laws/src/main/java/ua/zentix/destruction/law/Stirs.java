package ua.zentix.destruction.law;

import java.util.ArrayList;
import java.util.List;

/**
 * {@link Stand#wind} and {@link Stand#shake} along their own time. Both rise, and the weakest gives first: the law says at which share of its whole strength each thing goes, and here that is a moment. What they take is the law's alone.
 */
final class Stirs {
    private Stirs() {}
    /** s to its whole strength: a gust of the weather services' three seconds stands highest in its middle; of a longer wind the first gust does it. A shake grows as long, and half its length if it is shorter. */
    private static final double RISES = Stand.GUST / 2;

    /** {@code when}: s after it began. Speeds in m/s. */
    record Gone(int block, double when, boolean fell, double vx, double vz) {}

    static double rises(double seconds) { return Math.min(RISES, seconds / 2); }

    static List<Gone> wind(Stand s, double pa, double wx, double wz, double seconds) {
        double speed = Math.sqrt(pa / .6);
        return told(s, rises(seconds), pa, (i, q) -> {
            // by the work of that wind over its first block of way, and never as quick as the air
            double v = Math.min(speed / 2, Math.sqrt(2 * q / Math.max(1, s.stuff[i].mass())));
            return new double[]{v * wx, v * wz};
        }, () -> s.wind(pa, wx, wz, seconds));
    }

    /** @param way 0 along x, 4 along z */
    static List<Gone> shake(Stand s, double g, int way, double beat, double seconds) {
        // the ground's own speed, to which side hangs on the swing: to the open one
        double v = g * 9.81 / (2 * Math.PI * beat);
        return told(s, rises(seconds), g, (i, q) -> {
            int o = way < 2 ? 1 : 0;
            boolean plus = open(s, i, o, 1 - o), minus = open(s, i, -o, o - 1);
            double u = plus == minus ? 0 : plus ? v * q / g : -v * q / g;
            return new double[]{u * o, u * (1 - o)};
        }, () -> s.shake(g, way, beat, seconds));
    }
    private static boolean open(Stand s, int i, int dx, int dz) { int j = s.at(s.x[i] + dx, s.y[i], s.z[i] + dz); return j < 0 || !s.here[j]; }

    private interface Leaves { double[] with(int block, double strength); }

    private static List<Gone> told(Stand s, double rises, double whole, Leaves leaves, Runnable asks) {
        List<Gone> l = new ArrayList<>();
        boolean[] seen = new boolean[s.n];
        for (int i = 0; i < s.n; i++) seen[i] = !s.here[i];
        double[] at = {0};
        // what has lost its hold by the thing before is found when the next is told, and after the last
        Runnable fell = () -> { for (int i = 0; i < s.n; i++) if (!s.here[i] && !seen[i]) { seen[i] = true; l.add(new Gone(i, at[0], true, 0, 0)); } };
        s.told = (strength, went) -> {
            for (int i = 0; i < s.n; i++) if (!s.here[i] && !seen[i] && !went[i]) { seen[i] = true; l.add(new Gone(i, at[0], true, 0, 0)); }
            at[0] = rises * Math.min(1, strength / whole);
            for (int i = 0; i < s.n; i++) if (went[i] && !seen[i]) { seen[i] = true; double[] v = leaves.with(i, strength); l.add(new Gone(i, at[0], false, v[0], v[1])); }
        };
        try { asks.run(); } finally { s.told = null; }
        fell.run();
        return l;
    }
}
