package ua.zentix.destruction.law;
import java.util.*;
/** What the solid costs in one house, ms, warm. */
final class Solid1 {
    public static void main(String[] a) {
        double[] sum = new double[6]; int n = 0, rounds = 0, lost = 0;
        for (int turn = 0; turn < 40; turn++) for (int h = 0; h < 3; h++) {
            Town t = (Town) Home.OF[h][1];
            List<int[]> at = Houses.BLOCKS.get(t);
            long z = System.nanoTime(); Stand s = Blown.stand(t, at); long y = System.nanoTime(); boolean in = turn >= 20; if (in) { sum[0] += y - z; n++; }
            Random r = new Random(turn);
            boolean[] broken = new boolean[s.n]; for (int i = 0; i < s.n; i++) broken[i] = s.x[i] < 9 && r.nextInt(4) == 0;
            z = System.nanoTime(); Stand c = new Stand(s); y = System.nanoTime(); if (in) sum[1] += y - z;
            for (int i = 0; i < s.n; i++) if (broken[i]) c.lose(s.x[i], s.y[i], s.z[i]);
            z = System.nanoTime(); c.settle(); y = System.nanoTime(); if (in) { sum[2] += y - z; rounds += c.rounds; lost += c.lost(); }
            c = new Stand(s); z = System.nanoTime(); c.settle(); y = System.nanoTime(); if (in) sum[3] += y - z;
        }
        System.out.printf(Locale.ROOT, "as found %.2f, copied %.3f, settled with a quarter of one half gone %.2f (%d rounds, %d lost), settled whole %.2f%n", sum[0] / n / 1e6, sum[1] / n / 1e6, sum[2] / n / 1e6, rounds / n, lost / n, sum[3] / n / 1e6);
    }
}
