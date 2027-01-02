import ua.zentix.laws.warm.Draft;
/** F2: Steckler's room in its own sizes, its layers as many as asked. */
final class Steckler {
    static final double[][] ROWS = { // width, sill, kW, kg/s, K above, yard
        {.24, 0, 62.9, .251, 190, 26}, {.49, 0, 62.9, .457, 141, 22}, {.74, 0, 62.9, .563, 129, 29}, {.99, 0, 62.9, .677, 109, 22},
        {.74, 0, 31.6, .446, 86, 29}, {.74, 0, 105.3, .624, 183, 35}, {.74, 0, 158, .688, 243, 36}, {.74, .91, 62.9, .302, 177, 26}};
    public static void main(String[] a) {
        int layers = Integer.parseInt(a[0]);
        double loss = Double.parseDouble(a[1]), dt = Double.parseDouble(a[2]);
        if (a.length > 3) Draft.LEANS = Double.parseDouble(a[3]);
        int good = 0, fair = 0;
        for (double[] r : ROWS) {
            Draft d = new Draft();
            d.world = 273 + r[5];
            double h = 2.18 / layers;
            int[] above = new int[layers];
            for (int i = 0; i < layers; i++) { d.piece(2.8 * 2.8 * h, i * h, (i + 1) * h); above[i] = i + 1 < layers ? i + 1 : -1; }
            for (int i = 0; i + 1 < layers; i++) d.floor(i, i + 1, 2.8 * 2.8, (i + 1) * h, true);
            int[] door = new int[layers];
            for (int i = 0; i < layers; i++) { double lo = Math.max(r[1], i * h), hi = Math.min(1.83, (i + 1) * h); door[i] = hi > lo + 1e-9 ? d.side(i, -1, r[0], lo, hi) : -1; }
            long t0 = System.nanoTime();
            double walls = 0;
            int n = (int) (1800 / dt);
            for (int s = 0; s < n; s++) {
                // a third of a methane flame's heat goes by sight to the walls, which are as warm as what they lose
                double q = r[2] * 1000 * .75;
                int top = d.plume(0, 0, .3, q, above, dt);
                d.heat(top, q * dt);
                for (int i = 0; i < layers; i++) {
                    // at the end nothing is stored: a wall passes on what the flame's light and the air give it
                    double area = 4 * 2.8 * h + (i == 0 || i == layers - 1 ? 2.8 * 2.8 : 0), sight = r[2] * 1000 * .25 / (6 * 2.8 * 2.8), touch = 10;
                    double wall = (sight + touch * d.warmth(i) + loss * d.world) / (touch + loss), e = touch * area * (d.warmth(i) - wall) * dt;
                    d.heat(i, -e); walls += e;
                }
                d.on(dt);
            }
            double in = 0, hot = 0, cold = 0; for (int i = 0; i < layers; i++) if (door[i] >= 0) in += back(d, door[i]);
            hot = (d.warmth(layers - 1) + (layers > 3 ? d.warmth(layers - 2) : d.warmth(layers - 1))) / 2 - 273; cold = d.warmth(0) - 273;
            double miss = Math.abs(in / r[3] - 1), warm = Math.abs((hot - r[5]) / (r[4] - r[5]) - 1);
            if (Math.max(miss, warm) <= .2) good++; if (Math.max(miss, warm) <= .3) fair++;
            StringBuilder b = new StringBuilder(); for (int i = 0; i < layers; i++) b.append(String.format(" %.0f", d.warmth(i) - 273));
            System.out.printf("w %.2f sill %.2f %5.1f kW: air %.3f (%.3f) %+.0f%%, above %.0f (%.0f) %+.0f%%, foot %.0f; account %.1e; %.1f ms, %.1f rounds a step;%s%n", r[0], r[1], r[2], in, r[3], 100 * (in / r[3] - 1), hot, r[4], 100 * ((hot - r[5]) / (r[4] - r[5]) - 1), cold,
                (d.given - d.outJ - (d.holds() - 2.8 * 2.8 * 2.18 * Draft.P0 / .4)) / (r[2] * 1000 * 1800), (System.nanoTime() - t0) / 1e6, d.rounds / (double) d.steps, b);
        }
        System.out.println(good + " within 20 %, " + fair + " within 30 %, of 8");
    }
    static double back(Draft d, int l) { return d.in(l); }
}
