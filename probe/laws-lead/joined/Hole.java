package ua.zentix.destruction.law;
import java.util.*;
/** How quickly a room empties by a hole: 63 m3 at 101 kPa over the open air by 1 m2 of a wall one block thick, until half of it is left; by hand, with a discharge of 1 and 0.7. */
final class Hole {
    static double by(double cd) { double v = 63, p0 = 101325, p = 2 * p0, rho = 1.225 * 2, t = 0, dt = 1e-5; while (p > 1.5 * p0) { double r = Math.max(.5283, p0 / p), m = cd * Math.sqrt(2 * 1.4 / .4 * p * rho * (Math.pow(r, 2 / 1.4) - Math.pow(r, 2.4 / 1.4))); double f = 1 - m * dt / (rho * v); rho *= f; p *= Math.pow(f, 1.4); t += dt; } return t; }
    public static void main(String[] a) {
        Air g = new Air((x, y, z) -> !(x >= 0 && x < 7 && y >= 0 && y < 3 && z >= 0 && z < 3) && !(x == 7 && y == 1 && z == 1) && x <= 7 && y < 6, -3, -3, -3, 16, 8, 8);
        g.from(8.5, 1.5, 1.5);
        for (int x = 0; x < 7; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 3; z++) g.give(g.at(x, y, z), 101325 / .4, 1.225);
        double t = 0;
        while (t < 1) { double s = 0; for (int x = 0; x < 7; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 3; z++) s += g.over(g.at(x, y, z)) / 63; if (s < 101325 / 2.) break; g.tau = .05 * Blown.step(t, 1); g.on(5e-4); t += 5e-4; }
        System.out.printf(Locale.ROOT, "half of it left after %.0f ms; by hand %.0f with no loss, %.0f with 0.7%n", t * 1e3, by(1) * 1e3, by(.7) * 1e3);
    }
}
