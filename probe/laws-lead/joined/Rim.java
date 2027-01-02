package ua.zentix.destruction.law;
import java.util.*;
/** The edge of the air's grid: a charge of 5 kg two blocks from a wall, in a grid of 7 blocks round it with the edge as it is now and with the edge held at nothing, against one of 45. Peak over, push while over, and the whole push to 0.2 s. */
final class Rim {
    public static void main(String[] a) {
        for (int wall = 0; wall < 2; wall++) {
            int w = wall;
            int[][] at = {{0, 0, 1}, {0, 3, 1}, {3, 0, 1}, {-4, 0, 0}, {0, 4, -3}};
            System.out.println(wall == 0 ? "bare ground" : "a house's wall 9 wide, 5 high, 2 off");
            for (int[] g : new int[][]{{45, 0}, {7, 1}, {5, 1}, {7, 0}, {12, 0}}) {
                int n = g[0];
                Air q = new Air((x, y, z) -> y < 0 || w == 1 && z == 2 && Math.abs(x) < 5 && y < 5, -n, -1, -n, n + 1, n, n + 1);
                if (g[1] == 1) q.from(.5, .5, .5);
                q.give(q.at(0, 0, 0), 5 * Blown.HEAT, 5);
                double[] top = new double[5], plus = new double[5], sum = new double[5];
                for (double now = 0; now < .2; ) {
                    double h = Blown.step(now, 2);
                    if (now < .12) q.burn(5 * Blown.AFTER * Math.min(h, .12 - now) / .12);
                    q.tau = .05 * Blown.step(now, 1); q.on(h); now += h;
                    for (int i = 0; i < 5; i++) { double p = q.over(q.at(at[i][0], at[i][1], at[i][2])); top[i] = Math.max(top[i], p); sum[i] += p * h; if (p > 0) plus[i] += p * h; }
                }
                StringBuilder s = new StringBuilder(String.format("grid of %2d, edge %s:", n, g[1] == 1 ? "lets the wave go" : "held at nothing "));
                for (int i = 0; i < 5; i++) s.append(String.format(Locale.ROOT, "  %6.1f kPa %5.0f %5.0f", top[i] / 1e3, plus[i], sum[i]));
                System.out.println(s);
            }
        }
    }
}
