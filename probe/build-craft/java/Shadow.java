package ua.zentix.destruction.law;

import java.nio.file.*;
import java.util.*;

/** The front's shade against the full equations (results/shade-*.txt, judge/Shade): a hull alone in the open, a charge beside it. The front in the hull's axes, then with the hull turned in the front's; blocks, or four cells a block. Only what the charge does not see: there all comes round a corner. Args: cell of the equations, cells a block ... */
final class Shadow {
    static final double[][] CHARGES = {{-3.5, 2.5, 2.5}, {5, 9, 2.5}, {12.5, 8, 9}};
    static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    static Town hull() { Town t = new Town(); t.ground = Stuff.AIR; return t.box(0, 0, 0, 8, 4, 4, Stuffs.BOARDS).box(1, 1, 1, 7, 3, 3, Stuff.AIR).box(0, 1, 2, 0, 2, 2, Stuff.AIR); }

    public static void main(String[] a) throws Exception {
        for (int j = 1; j < a.length; j++) {
            int q = Integer.parseInt(a[j]);
            double[] all = new double[8];
            for (int c = 0; c < 3; c++) {
                List<double[]> ref = new ArrayList<>();
                for (String l : Files.readAllLines(Path.of("results/shade-" + c + "-" + a[0] + ".txt"))) ref.add(Arrays.stream(l.split(" ")).mapToDouble(Double::parseDouble).toArray());
                if (q > 0) for (double[] turn : new double[][]{{0, 0, 0, 1}, {15, 0, 0, 1}, {30, 0, 0, 1}, {45, 0, 0, 1}, {30, .3, .5, 1}, {45, .3, .5, 1}, {45, 0, 1, 0}, {45, 1, 0, 0}}) {
                    Stance p = new Stance(new double[]{4.5, 2.5, 2.5}, new double[]{0, 0, 0}).turn(turn[0], turn[1], turn[2], turn[3]);
                    Town air = new Town(); air.ground = Stuff.AIR;
                    Space s = new Space(new Land("hull", hull(), new int[]{0, 0, 0, 8, 4, 4}, p, true), new Land("sky", air, new int[]{-17, -17, -17, 16, 16, 16}, Stance.still(), false));
                    double[] w = new double[3], x = new double[3];
                    p.world(CHARGES[c][0], CHARGES[c][1], CHARGES[c][2], w);
                    Meets m = new Meets(s, Stance.still(), w, 1, q, 20);
                    // by side and behind: the mean of all its places, as factor; and by place, root of the mean square of its logarithm
                    double[][] sum = new double[8][5];
                    for (double[] r : ref) {
                        int k = (int) r[0];
                        if (k < 6) { double see = 0; for (int i = 0; i < 3; i++) see += D[k][i] * (CHARGES[c][i] - r[1 + i] + .5 * D[k][i]); if (see > 1e-6) continue; }
                        p.world(r[1], r[2], r[3], x);
                        double pk = m.share(x[0], x[1], x[2], false), im = m.share(x[0], x[1], x[2], true);
                        sum[k][0] += r[4]; sum[k][1] += pk; sum[k][2] += r[5]; sum[k][3] += im; sum[k][4]++;
                    }
                    StringBuilder b = new StringBuilder();
                    for (int k = 0; k < 8; k++) if (sum[k][4] > 0) b.append(String.format(Locale.ROOT, " | %s %.2f %.2f, %.2f %.2f", k > 5 ? "behind " + (2 * k - 6) : "side " + k, sum[k][0] / sum[k][4], sum[k][1] / sum[k][4], sum[k][2] / sum[k][4], sum[k][3] / sum[k][4]));
                    System.out.printf(Locale.ROOT, "%d a block, charge %d, %2.0f about %.1f %.1f %.1f: peak of the equations and of the front, push likewise%s%n", q, c, turn[0], turn[1], turn[2], turn[3], b);
                }
            }
        }
    }
}
