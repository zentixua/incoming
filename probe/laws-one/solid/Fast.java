package ua.zentix.destruction.law;

import java.util.*;

/** A whole fall by the law of forces and moments: how long, and does a quicker way end the same. */
final class Fast {
    public static void main(String[] a) {
        Object[][] all = {{"five storeys, 4 posts of a corner", Trial.storeys(0), new int[]{0, 0, 0, 5, 3, 5}}, {"bridge, a pier", Buildings.bridge(), new int[]{17, 0, 0, 18, 10, 6}}, {"tower, half of its foot", Buildings.tower(), new int[]{0, 0, 0, 6, 1, 4}}, {"cottage, front half", Buildings.cottage(), new int[]{0, 0, 0, 10, 3, 3}},
            {"flats, end 12 of the ground floor", Buildings.flats(), new int[]{0, 0, 0, 12, 2, 11}}};
        String[] names = {"rounds, worst of all first (the force trial)", "factor kept, worst of all first", "factor kept, worst within 3 first", "factor kept, worst within 6 first"};
        for (Object[] o : all) {
            Town t = (Town) o[1];
            int[] c = (int[]) o[2];
            List<int[]> at = Trial.blocks(t), take = Trial.blocks(t, c[0], c[1], c[2], c[3], c[4], c[5]);
            System.out.println(o[0] + ", " + at.size() + " blocks, 0.3 of the strength");
            Set<Integer> first = null;
            for (int way = 0; way < 4; way++) {
                if (way == 0 && a.length > 0) continue;
                Solid.strength = .3;
                Solid.direct = way > 0;
                Solid.round = way == 2 ? 3 : way == 3 ? 6 : 0;
                double ms = 0; Solid s = null; List<Integer> fell = null; int was = 0; double load = 0;
                for (int warm = 0; warm < (way == 0 ? 1 : 3); warm++) {
                    long g = System.nanoTime();
                    s = new Solid(t, at, 1);
                    s.solve(1e-5);
                    s.prove(Trial.MARGIN);
                    load = (System.nanoTime() - g) / 1e6;
                    for (int[] b : take) s.take(s.at(b[0], b[1], b[2]));
                    was = s.solves;
                    g = System.nanoTime();
                    fell = s.run(1e-5);
                    ms = (System.nanoTime() - g) / 1e6;
                }
                Set<Integer> f = new HashSet<>(fell);
                if (first == null) first = f;
                Set<Integer> both = new HashSet<>(f);
                both.retainAll(first);
                System.out.printf(Locale.ROOT, "  %-46s made and loaded %6.0f ms, the fall %7.0f ms, %4d answers, %3d factors, %d fell, %d of them as in the first%s%n", names[way], load, ms, s.solves - was, s.factors, f.size(), both.size(), s.unsettled ? ", NOT SETTLED" : "");
            }
        }
        Solid.strength = 1;
    }
}
