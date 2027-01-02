package ua.zentix.destruction.law;
import java.util.*;
/** What a house costs by the moment of play it has come to, ms of a thread, warm: mean of 27 houses. */
final class When {
    public static void main(String[] a) {
        double[] at = {.0025, .005, .01, .02, .03, .04, .06, .08, .1, .118, .2, .3, .5, 1, 9};
        int[][] c = {{4, 1, 5}, {12, 0, 3}, {2, 5, 7}};
        for (double kg : new double[]{1, 19}) {
            double[] sum = new double[at.length + 2]; long[] steps = new long[at.length];
            for (int turn = 0; turn < 12; turn++) for (int h = 0; h < 9; h++) {
                Town t = (Town) Home.OF[h % 3][1];
                long z = System.nanoTime();
                Blown b = Blown.begin(t, Houses.BLOCKS.get(t), c[h / 3][0], c[h / 3][1], c[h / 3][2], kg);
                long y = System.nanoTime(); if (turn > 8) sum[0] += y - z; z = y;
                Air air = (Air) Spent.get(b, "air");
                long was = 0;
                for (int i = 0; i < at.length; i++) { b.on(at[i]); y = System.nanoTime(); if (turn > 8) { sum[i + 1] += y - z; steps[i] += air.steps - was; } z = y; was = air.steps; }
                b.answer(); if (turn > 8) sum[at.length + 1] += System.nanoTime() - z;
            }
            StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "%.0f kg: begin %.1f", kg, sum[0] / 27e6));
            for (int i = 0; i < at.length; i++) s.append(String.format(Locale.ROOT, " | to %.4f %.1f (%d steps)", at[i], sum[i + 1] / 27e6, steps[i] / 27));
            System.out.println(s + String.format(Locale.ROOT, " | answer %.1f | all %.1f", sum[at.length + 1] / 27e6, Arrays.stream(sum).sum() / 27e6));
        }
    }
}
