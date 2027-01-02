import java.util.*;

/** Is a wall of a room hit twice, by the front and by the gas behind it? Push on the middle of a wall, Pa s, by the full equations and by three ways to join the two. */
public final class Seam {
    static double peak(double r, double w) { return Parts.peak(r, w); }

    public static void main(String[] a) {
        double heat = Parts.DETONATION;
        double[] until = {.005, .01, .02, .05, .1};
        System.out.println("room 12 x 6 x 12, charge in the middle, push on the middle 2 x 2 m of a wall 6 m off, Pa s, from the burst until .005 .01 .02 .05 .1 s");
        for (boolean door : new boolean[]{false, true}) for (double kg : new double[]{1, 5, 20}) {
            World w = (x, y, z) -> !(World.in(x, 0, 11) && World.in(y, 0, 5) && World.in(z, 0, 11)) && !(door && x > 11 && World.in(y, 0, 2) && World.in(z, 4, 6)) && !(door && x > 13);
            double[][] rows = new double[5][until.length];
            for (int fine = 0; fine < 2; fine++) {
                double dx = fine == 0 ? .5 : .25;
                Euler e = new Euler(w, dx, -1, -1, -1, door ? 24 : 13, door ? 12 : 7, 13);
                e.give(6, 3, 6, .6, kg * heat, kg, kg);
                double push = 0;
                for (int c = 0; c < until.length; c++) {
                    while (e.time < until[c] - 1e-9) {
                        double dt = Math.min(until[c] - e.time, e.longest(.45)), p = 0;
                        int n = 0;
                        for (double y = 2 + dx / 2; y < 4; y += dx) for (double x = 5 + dx / 2; x < 7; x += dx) { p += e.p(e.at((int) ((x + 1) / dx), (int) ((y + 1) / dx), (int) Math.round(1 / dx))) - Flow.P0; n++; }
                        push += p / n * dt;
                        e.step(dt);
                    }
                    rows[fine][c] = push;
                }
            }
            // the laws: the front's own curve as a pressure that dies away, the gas from the common air
            double r = 6, pk = peak(r, kg), up = 2 * pk * (7 * Flow.P0 + 4 * pk) / (7 * Flow.P0 + pk), i = Parts.impulse(r, kg) * up / pk, dies = i / up, comes = 0;
            for (double x = .05; x < r; x += .1) comes += .1 / (343 * Math.sqrt(1 + 6 * peak(x, kg) / (7 * Flow.P0)));
            Mesh m = Mesh.of(w, -1, -1, -1, 14, 8, 13, Mesh.even(8), door);
            Flow f = new Flow(m);
            f.give(6, 3, 6, .6, kg * heat, kg, kg);
            double front = 0, sum = 0, top = 0, dt = 1e-4, t = 0;
            int c = 0;
            while (c < until.length) {
                f.step(dt);
                double g = f.over(q -> m.cx[q] < 12), s = t < comes ? 0 : up * Math.exp(-(t - comes) / dies);
                front += s * dt;
                sum += (s + (t < comes ? 0 : g)) * dt;
                top += Math.max(s, t < comes ? 0 : g) * dt;
                t += dt;
                if (t >= until[c] - 1e-9) { rows[2][c] = front; rows[3][c] = sum; rows[4][c++] = top; }
            }
            System.out.printf(Locale.ROOT, "%s, %.0f kg (front %.0f kPa on the wall, comes at %.1f ms; gas at rest %.0f kPa)%n", door ? "door of 3 x 3" : "shut", kg, up / 1000, comes * 1000, .4 * kg * heat / 864 / 1000);
            String[] names = {"equations .5 m", "equations .25 m", "front alone", "front + gas", "greater of the two"};
            for (int k = 0; k < 5; k++) System.out.printf(Locale.ROOT, "   %-20s%s%n", names[k], String.join("", Arrays.stream(rows[k]).mapToObj(v -> String.format(Locale.ROOT, "%8.0f", v)).toList()));
        }
    }
}
