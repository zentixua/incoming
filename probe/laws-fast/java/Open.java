package ua.zentix.destruction.law;

import swift.Sweep;
import java.util.*;

/** What it costs to begin with a building, part by part, ms: one thread, compiled. */
final class Open {
    public static void main(String[] a) {
        Solid.strength = .4;
        Ward w = new Ward(200, 24, 14, 1, 319);
        Sweep.Wave wave = Sweep.Wave.tnt(9000);
        Sweep f = new Sweep(w, 0, 1, 0, 9000, 280);
        f.field((x, y, z, s) -> {});
        float[] arrives = Plot.arrivals(wave, 400);
        double[] sum = new double[7];
        int many = 0;
        for (int round = 0; round < 3; round++) { Arrays.fill(sum, 0); many = 0; for (Ward.House h : w.houses) { if (h.id() % 6 != round) continue;
            long z = System.nanoTime();
            List<int[]> at = Quick.sorted(h.at());
            Solid s = new Solid(h.town(), at, 1); z = add(sum, 0, z);
            s.solve(1e-7); z = add(sum, 1, z); sum[6] += s.rounds;
            s.prove(Quick.MARGIN); z = add(sum, 2, z);
            Quick q = new Quick(h.town(), h.at(), .8); z = add(sum, 3, z);
            new Light(q); z = add(sum, 4, z);
            f.box(h.x(), h.z(), h.x() + h.wide() - 1, h.z() + h.deep() - 1, (x, y, v, r) -> {}); add(sum, 5, z);
            many++;
        } }
        System.out.printf(Locale.ROOT, "%d houses: springs and grids %.1f ms, rest state %.1f (%.0f rounds), proof %.1f, all of Quick %.1f, flat arrays %.1f, the front's box %.1f%n", many, sum[0] / many, sum[1] / many, sum[6] / many, sum[2] / many, sum[3] / many, sum[4] / many, sum[5] / many);
    }
    private static long add(double[] s, int k, long z) { long n = System.nanoTime(); s[k] += (n - z) / 1e6; return n; }
}
