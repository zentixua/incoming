package ua.zentix.blast.law;

/**
 * How quick a pressure drives a chest in: what lungs bear is told by that, whatever the pressure does in time, one front, front and echo off a wall, or the long push of gas in a room (Axelsson and Yelverton 1996, a wall on a spring and the
 * air behind it, a man of 70 kg; made for bursts in rooms, where a peak and a length say nothing).
 */
public final class Chest {
    /** m² of the wall, kg of it, m³ of air behind it, N s/m and N/m that hold it, how the air is squeezed. */
    private static final double AREA = .082, MASS = 2.03, AIR = .00182, DAMPS = 696, SPRING = 989, SQUEEZED = 1.2, P0 = 101_325;
    /** s a step; and after so long a pressure that only falls drives it no quicker. */
    private static final double STEP = 2e-5, SOON = .02;

    private Chest() {}

    /** The quickest it goes, m/s. {@code p}: over the open air's at these moments, Pa, straight between them. */
    public static double speed(double[] seconds, double[] p, int n) {
        double in = 0, v = 0, most = 0;
        for (int i = 0; i + 1 < n; i++) {
            double h = seconds[i + 1] - seconds[i];
            int m = (int) Math.ceil(h / STEP);
            double d = h / m;
            // at rest and nothing presses
            if (p[i] <= 0 && p[i + 1] <= 0 && in <= 0 && v <= 0) continue;
            for (int k = 0; k < m; k++) {
                double over = p[i] + (p[i + 1] - p[i]) * k / m;
                v += d * (AREA * (over + P0 - P0 * Math.pow(AIR / (AIR - AREA * in), SQUEEZED)) - DAMPS * v - SPRING * in) / MASS;
                in = Math.min(in + d * v, .95 * AIR / AREA);
                most = Math.max(most, v);
            }
        }
        return most;
    }

    /** A front's push as it falls off, Pa, {@code t} s after it came; {@code lasts} s in all. */
    static double falls(double peak, double lasts, double t) {
        double u = t / lasts;
        return u < 0 || u >= 1 ? 0 : peak * (1 - u) * Math.exp(-u);
    }

    private static final int PEAKS = 72, LENGTHS = 56;
    private static final double LOW = Math.log(2e3), HIGH = Math.log(2e8), SHORT = Math.log(2e-5), LONG = Math.log(10);
    private static final float[] KNOWN = new float[PEAKS * LENGTHS];

    static {
        double[] t = new double[202], p = new double[202];
        for (int a = 0; a < PEAKS; a++) for (int b = 0; b < LENGTHS; b++) {
            double peak = Math.exp(LOW + (HIGH - LOW) * a / (PEAKS - 1)), lasts = Math.exp(SHORT + (LONG - SHORT) * b / (LENGTHS - 1)), till = Math.min(lasts, SOON);
            for (int i = 0; i < 201; i++) p[i] = falls(peak, lasts, t[i] = till * i / 200);
            t[201] = till + 1e-4;
            p[201] = p[200];
            KNOWN[a * LENGTHS + b] = (float) Math.log(Math.max(1e-6, speed(t, p, 202)));
        }
    }

    /** The same for one front alone, looked up: a crowd asks it thousands of times. */
    public static double speed(double peak, double lasts) {
        if (peak <= 2e3) return 0;
        double a = Math.clamp((Math.log(peak) - LOW) / (HIGH - LOW), 0, 1) * (PEAKS - 1), b = Math.clamp((Math.log(lasts) - SHORT) / (LONG - SHORT), 0, 1) * (LENGTHS - 1);
        int i = Math.min(PEAKS - 2, (int) a), k = Math.min(LENGTHS - 2, (int) b), at = i * LENGTHS + k;
        double x = a - i, y = b - k;
        return Math.exp((1 - x) * ((1 - y) * KNOWN[at] + y * KNOWN[at + 1]) + x * ((1 - y) * KNOWN[at + LENGTHS] + y * KNOWN[at + LENGTHS + 1]));
    }
}
