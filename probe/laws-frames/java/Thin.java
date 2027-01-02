package ua.zentix.destruction.law;

import java.util.*;

/** F8: a hull that kept the ground's air gets a hole where the air is thin (8 km: 35.6 kPa, 0.526 kg/m³). On two grids, on one, and by the sum for a vessel that empties through a hole. Args: tilt ... */
final class Thin {
    static final double P = 35600, R = .5258, P1 = 101325, R1 = 1.225;

    /** s until the difference is half, for a hole of a m² that lets by cd of what the sum gives. */
    static double sum(double v, double a, double cd) {
        double p = P1, t = 0, dt = 1e-6;
        while (p - P > .5 * (P1 - P)) {
            double rho = R1 * Math.pow(p / P1, 1 / 1.4), x = Math.max(P / p, Math.pow(2 / 2.4, 3.5)), flow = cd * a * p * Math.sqrt(2 * 1.4 / (.4 * (p / rho)) * (Math.pow(x, 2 / 1.4) - Math.pow(x, 2.4 / 1.4)));
            p -= 1.4 * p / rho * flow / v * dt;
            t += dt;
        }
        return t;
    }
    static double half(Air air, java.util.function.DoubleSupplier mean, double h) {
        double now = 0, last = P1 - P;
        while (now < 1) {
            double k = 2e-4 * h;
            air.on(k, 1);
            now += k;
            double d = mean.getAsDouble();
            if (d < .5 * (P1 - P)) return now - k * (.5 * (P1 - P) - d) / (last - d);
            last = d;
        }
        return Double.NaN;
    }
    public static void main(String[] a) {
        for (int wide : new int[]{1, 2}) {
            Town t = Gas2.hull();
            t.set(0, 1, 2, Gas2.W).set(0, 2, 2, Gas2.W);
            for (int y = 1; y <= wide; y++) for (int z = 1; z <= wide; z++) t.set(0, y, z, Stuff.AIR);
            double v = 63;
            StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "hole of %d m²: by the sum %.1f ms (all of it), %.1f (0.8), %.1f (0.6);", wide * wide, 1e3 * sum(v, wide * wide, 1), 1e3 * sum(v, wide * wide, .8), 1e3 * sum(v, wide * wide, .6)));
            for (double tilt : new double[]{0, 30}) {
                Stance p = new Stance(new double[]{4.5, 2.5, 2.5}, new double[]{.5, .5, .5}).turn(tilt, .3, .5, 1);
                Town sky = new Town(); sky.ground = Stuff.AIR;
                Land hull = new Land("hull", t, Gas2.HULL, p, true), air = new Land("sky", sky, new int[]{-9, -8, -8, 9, 8, 8}, Stance.still(), false);
                Space sp = new Space(hull, air);
                Grids g = new Grids(sp, P, R, new double[]{.5, .5, .5});
                int b = sp.base[Arrays.asList(sp.of).indexOf(hull)];
                List<Integer> in = new ArrayList<>();
                for (int c = 0; c < hull.holds.length; c++) if (hull.holds[c] && !hull.wall(c) && hull.x(c) > 0) in.add(g.piece[b + c]);
                for (int i : in) { g.air.energy[i] = P1 / .4; g.air.mass[i] = R1; }
                s.append(String.format(Locale.ROOT, " turned by %.0f: two grids %.1f", tilt, 1e3 * half(g.air, () -> in.stream().mapToDouble(i -> g.air.over(i)).average().orElse(0), 1)));
                for (double h : new double[]{1, .5}) {
                    Fine f = new Fine(sp, h, P, R, new double[]{.5, .5, .5}, tilt == 0 ? Stance.still() : p);
                    List<Integer> w = new ArrayList<>();
                    for (int c = 0; c < f.piece.length; c++) if (f.piece[c] >= 0 && f.who[c] >= b && f.who[c] < b + hull.holds.length && hull.x(f.who[c] - b) > 0) w.add(f.piece[c]);
                    for (int i : w) { f.air.energy[i] = P1 / .4 * h * h * h; f.air.mass[i] = R1 * h * h * h; }
                    s.append(String.format(Locale.ROOT, ", one of %.1f m %.1f", h, 1e3 * half(f.air, () -> w.stream().mapToDouble(i -> f.air.over(i)).average().orElse(0), h)));
                }
                s.append(" ms;");
            }
            System.out.println(s);
        }
    }
}
