package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** The flats fall whole or not at all at every strength: does that hang on how far a joint gives before it is lost. */
final class Tough {
    public static void main(String[] a) {
        Timed.levels = true;
        Direct.parallel = false;
        Object[][] all = {{"flats lose 12 m of the ground floor", Buildings.flats(), new int[]{0, 0, 0, 12, 2, 11}}, {"five storeys lose a corner's posts", Trial.storeys(0), new int[]{0, 0, 0, 5, 3, 5}}};
        double[][] w = {{.3, 1}, {.3, .4}, {.3, .1}, {.6, .4}, {.6, .1}, {1, .1}};
        String[] r = new String[all.length * w.length];
        IntStream.range(0, r.length).parallel().forEach(k -> {
            Town t = (Town) all[k / w.length][1];
            int[] c = (int[]) all[k / w.length][2];
            List<int[]> at = Trial.blocks(t), take = Trial.blocks(t, c[0], c[1], c[2], c[3], c[4], c[5]);
            Timed d;
            synchronized (Tough.class) { Solid.strength = w[k % w.length][0]; Solid.tough = w[k % w.length][1]; d = new Timed(t, at, 1 / 60.0, 1e-4); }
            for (int[] x : take) d.s.take(d.s.at(x[0], x[1], x[2]));
            d.run(1e-4, .3, 2);
            int far = 0; for (int i : d.fell) far = Math.max(far, d.s.x[i]);
            r[k] = String.format(Locale.ROOT, "  strength %.1f, gives x%.1f: %5d fell of %d, as far as x = %d", w[k % w.length][0], w[k % w.length][1], d.fell.size(), at.size(), far);
        });
        for (int k = 0; k < r.length; k++) System.out.println((k % w.length == 0 ? all[k / w.length][0] + "\n" : "") + r[k]);
    }
}
