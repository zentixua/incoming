package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** Is there one strength at which every known building does what one expects of it. A first look at step 0a: what falls, by share of the building, at five strengths. */
final class Table {
    public static void main(String[] a) {
        Timed.levels = true;
        Direct.parallel = false;
        Object[][] all = {{"five storeys lose a corner's posts", Trial.storeys(0), new int[]{0, 0, 0, 5, 3, 5}}, {"bridge loses a pier", Buildings.bridge(), new int[]{17, 0, 0, 18, 10, 6}}, {"tower loses half its foot", Buildings.tower(), new int[]{0, 0, 0, 6, 1, 4}},
            {"cottage loses its front half", Buildings.cottage(), new int[]{0, 0, 0, 10, 3, 3}}, {"cottage loses one block of its foot", Buildings.cottage(), new int[]{3, 0, 0, 3, 0, 0}}, {"five storeys lose one post's foot", Trial.storeys(0), new int[]{0, 0, 0, 0, 0, 0}}, {"flats lose 12 m of the ground floor", Buildings.flats(), new int[]{0, 0, 0, 12, 2, 11}}, {"flats lose one block", Buildings.flats(), new int[]{3, 0, 0, 3, 0, 0}}};
        double[] s = {.2, .3, .4, .5, .7};
        String[] cell = new String[all.length * s.length];
        IntStream.range(0, cell.length).boxed().sorted(Comparator.comparing(k -> -((k / s.length) / 6))).parallel().forEach(k -> {
            Town t = (Town) all[k / s.length][1];
            int[] c = (int[]) all[k / s.length][2];
            List<int[]> at = Trial.blocks(t), take = Trial.blocks(t, c[0], c[1], c[2], c[3], c[4], c[5]);
            Timed d;
            synchronized (Table.class) { Solid.strength = s[k % s.length]; d = new Timed(t, at, 1 / 60.0, 1e-4); }
            for (int[] x : take) if (d.s.at(x[0], x[1], x[2]) >= 0) d.s.take(d.s.at(x[0], x[1], x[2]));
            d.run(1e-4, .3, 2);
            cell[k] = String.format("%5d", d.fell.size()) + (d.s.unsettled ? "+" : " ");
        });
        System.out.println("fallen, at " + Arrays.toString(s) + " of the strength");
        for (int b = 0; b < all.length; b++) System.out.printf("  %-38s of %5d: %s%n", all[b][0], Trial.blocks((Town) all[b][1]).size(), String.join(" ", Arrays.copyOfRange(cell, b * s.length, (b + 1) * s.length)));
    }
}
