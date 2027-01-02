package ua.zentix.destruction.law;
import java.util.*;
/** What a house costs by the moment of play it has come to, ms of a thread, warm: nine houses with a charge, their mean. */
final class When {
    public static void main(String[] a) {
        double[] at = {.0025, .005, .01, .02, .03, .04, .06, .08, .1, .118, .2, .3, .5, 1, 9};
        int[][] c = {{4, 1, 5}, {12, 0, 3}, {2, 5, 7}};
        for (double kg : new double[]{1, 19}) {
            // the best of nine turns for each part of each house: a rented machine has slow spells
            double[][] best = new double[9][at.length + 2]; for (double[] b : best) Arrays.fill(b, 1e18); long[] steps = new long[at.length];
            for (int turn = 0; turn < 18; turn++) for (int h = 0; h < 9; h++) {
                Town t = (Town) Home.OF[h % 3][1];
                double[] to = turn > 8 ? best[h] : new double[at.length + 2];
                long z = System.nanoTime();
                Blown b = Blown.begin(t, Houses.BLOCKS.get(t), c[h / 3][0], c[h / 3][1], c[h / 3][2], kg);
                long y = System.nanoTime(); to[0] = Math.min(to[0], y - z); z = y;
                Air air = (Air) Spent.get(b, "air");
                long was = 0;
                for (int i = 0; i < at.length; i++) { b.on(at[i]); y = System.nanoTime(); to[i + 1] = Math.min(to[i + 1], y - z); if (turn == 17) steps[i] += air.steps - was; z = y; was = air.steps; }
                b.answer(); to[at.length + 1] = Math.min(to[at.length + 1], System.nanoTime() - z);
            }
            double[] sum = new double[at.length + 2]; for (double[] b : best) for (int i = 0; i < sum.length; i++) sum[i] += b[i] / 9e6;
            StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "%.0f kg: begin %.1f", kg, sum[0]));
            for (int i = 0; i < at.length; i++) s.append(String.format(Locale.ROOT, " | to %.4f %.1f (%d steps)", at[i], sum[i + 1], steps[i] / 9));
            System.out.println(s + String.format(Locale.ROOT, " | answer %.1f | all %.1f", sum[at.length + 1], Arrays.stream(sum).sum()));
        }
    }
}
