package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** Where a building's limit lies, to 0.1 %, at the step, a half and a quarter of it: by halving between two strengths (or shakings), of which one leaves it and the other fells a tenth of it. Scenes by number. */
final class Limit {
    public static void main(String[] a) {
        Object[][] all = {{"flats of four storeys, 12 m of their foot gone, strength", Mark.flats4(), new int[]{0, 0, 0, 12, 2, 11}, .2, 2.}, {"five storeys, a corner's posts gone, strength", Scenes.storeys(), new int[]{0, 0, 0, 5, 3, 5}, .05, 1.}, {"bridge, a pier gone, strength", Buildings.bridge(), new int[]{17, 0, 0, 18, 10, 6}, .5, 8.},
            {"wooden house, its front half's foot gone, strength", Scenes.home(0), new int[]{0, 0, 0, 16, 3, 5}, .01, 1.}, {"brick house, the same, strength", Scenes.home(1), new int[]{0, 0, 0, 16, 3, 5}, .05, 3.}, {"hall, half its foot gone, strength", Scenes.hall(), new int[]{0, 0, 0, 14, 4, 7}, .02, 2.},
            {"wooden house, shaken, g", Scenes.home(0), null, 6., .4}, {"cabin of brick, shaken, g", Scenes.cabin(Stuffs.BRICK, Stuffs.BRICK, Stuffs.CONCRETE), null, 8., .3}, {"five storeys, shaken, g", Scenes.storeys(), null, 3., .1}, {"chimney, shaken, g", Scenes.chimney(), null, 3., .05}};
        int[] pick = a.length == 0 ? IntStream.range(0, all.length).toArray() : Arrays.stream(a).mapToInt(Integer::parseInt).toArray();
        double[][] r = IntStream.range(0, 3 * pick.length).parallel().mapToObj(j -> {
            Object[] o = all[pick[j / 3]];
            Town t = (Town) o[1];
            List<int[]> at = Look.blocks(t);
            double fine = 1. / (1 << j % 3), fells = (double) o[3], leaves = (double) o[4];
            int[] box = (int[]) o[2];
            int big = 0;
            while (Math.abs(Math.log(fells / leaves)) > .001) {
                double mid = Math.sqrt(fells * leaves);
                Bear d = new Bear(t, at, Bear.STEP * fine, box == null ? 1 : mid);
                if (box != null) { d.mine(box); d.run(.5, 60); } else Quake.shake(d, mid);
                if (d.fell.size() > d.n / 10) { fells = mid; big = d.fell.size(); } else leaves = mid;
            }
            return new double[]{Math.sqrt(fells * leaves), big, at.size()};
        }).toArray(double[][]::new);
        for (int i = 0; i < pick.length; i++) { double x = r[3 * i][0], y = r[3 * i + 1][0], z = r[3 * i + 2][0]; System.out.printf(Locale.ROOT, "%-58s limit %.4f / %.4f / %.4f: half the step moves it %+.2f %%, a quarter %+.2f %%; just past it %.0f / %.0f / %.0f of %.0f fall%n", all[pick[i]][0], x, y, z, 100 * (y / x - 1), 100 * (z / y - 1), r[3 * i][1], r[3 * i + 1][1], r[3 * i + 2][1], r[3 * i][2]); }
    }
}
