package ua.zentix.fire.law;
/** F1: one face of boards under so much heat. */
final class Cone {
    public static void main(String[] a) {
        double dt = .25;
        for (double[] q : new double[][]{{8, 0}, {12, 0}, {25, 78}, {35, 39}, {50, 16}, {65, 14}}) {
            Lot l = new Lot();
            // one face open, as the sample in its holder
            l.put(0, 0, 0, Stuff.BOARDS); for (int[] s : Fire.SIDES) if (s[1] != 1) l.put(s[0], s[1], s[2], Stuff.STONE);
            Fire f = l.start(1, 1);
            f.warm(0, 0, 0, 1e-9, 0);
            double lit = -1, was = 0; StringBuilder b = new StringBuilder();
            double chance = Double.NaN;
            for (double t = 0; t < 1500; t += dt) {
                Cell c = f.at(0, 0, 0);
                c.in = q[0] * 1e3 / 100e3;
                f.step(dt);
                if (lit < 0 && c.stage() == Cell.Stage.BURNS) lit = t;
                for (double at : new double[]{20, 300, 700}) if (lit >= 0 && Math.abs(t - lit - at) < dt / 2) b.append(String.format(" %.0f s: %.0f", at, (f.burnt - was) / 4e3));
                // in the mean of 4 s: a quiet flame is looked at once in some steps
                if (Math.abs((t - lit) % 4) < dt / 2) was = f.burnt;
            }
            System.out.printf("%.0f kW/m2: lights after %.0f s (%.0f);%s kW/m2%n", q[0], lit, q[1], b);
        }
        System.out.println("at 50 measured: 211 at its height, 117 after 300 s, 70 after 700; the draw of the place is .75 to 1.25 of it");
    }
}
