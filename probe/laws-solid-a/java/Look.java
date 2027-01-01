package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** The eight known cuts of laws-one, at the step, half and a quarter of it. */
final class Look {
    static List<int[]> blocks(Town t) { List<int[]> l = new ArrayList<>(); for (int x = -12; x <= 90; x++) for (int z = -12; z <= 90; z++) for (int y = 0; y <= 120; y++) if (t.at(x, y, z).form() != Stuff.Form.VOID) l.add(new int[]{x, y, z}); return l; }
    static Object[][] all() {
        return new Object[][]{{"five storeys lose a corner's posts", Scenes.storeys(), new int[]{0, 0, 0, 5, 3, 5}}, {"bridge loses a pier", Buildings.bridge(), new int[]{17, 0, 0, 18, 10, 6}}, {"tower loses half its foot", Buildings.tower(), new int[]{0, 0, 0, 6, 1, 4}},
            {"cottage loses its front half", Buildings.cottage(), new int[]{0, 0, 0, 10, 3, 3}}, {"cottage loses one block of its foot", Buildings.cottage(), new int[]{3, 0, 0, 3, 0, 0}}, {"five storeys lose one post's foot", Scenes.storeys(), new int[]{0, 0, 0, 0, 0, 0}},
            {"flats lose 12 m of the ground floor", Buildings.flats(), new int[]{0, 0, 0, 12, 2, 11}}, {"flats lose one block", Buildings.flats(), new int[]{3, 0, 0, 3, 0, 0}}};
    }
    public static void main(String[] a) {
        for (Object[] o : all()) {
            Town t = (Town) o[1]; int[] c = (int[]) o[2];
            List<int[]> at = blocks(t);
            StringBuilder s = new StringBuilder();
            for (double st : a.length > 0 ? new double[]{.0005} : new double[]{.0005, .00025}) {
                if (at.size() > 5000 && st < .0005) continue;
                Bear.STEP = st;
                long z = System.nanoTime();
                Bear b = new Bear(t, at);
                long z1 = System.nanoTime();
                for (int i = 0; i < b.n; i++) if (b.x[i] >= c[0] && b.x[i] <= c[3] && b.y[i] >= c[1] && b.y[i] <= c[4] && b.z[i] >= c[2] && b.z[i] <= c[5]) b.take(i);
                b.run(.5, 15);
                s.append(String.format(Locale.ROOT, " | %5d (%.1f s; rest %d its %d ms, run %d ms)", b.fell.size(), b.time, b.walks, (z1 - z) / 1000000, (System.nanoTime() - z1) / 1000000));
            }
            System.out.printf("%-38s of %5d%s%n", o[0], at.size(), s);
        }
    }
}
