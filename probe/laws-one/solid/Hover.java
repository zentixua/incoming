package ua.zentix.destruction.law;

import java.util.*;

/** A floating island with a house on it: a creeper, a cut, a long arm. */
final class Hover {
    public static void main(String[] a) {
        Solid.hover = true;
        Timed.levels = true;
        for (double strength : new double[]{.3, 1}) {
            Solid.strength = strength;
            for (int k = 0; k < 4; k++) {
                Town t = new Town().box(0, 40, 0, 23, 41, 11, Stuffs.BRICK).box(3, 42, 3, 8, 45, 8, Stuffs.LOG).box(24, 41, 5, 33, 41, 5, Stuffs.LOG);
                List<int[]> at = Trial.blocks(t);
                List<int[]> take = switch (k) {
                    case 0 -> at.stream().filter(b -> Math.pow(b[0] - 14, 2) + Math.pow(b[1] - 41, 2) + Math.pow(b[2] - 6, 2) < 9).toList();
                    case 1 -> at.stream().filter(b -> b[0] == 15 && b[1] < 42).toList();
                    case 2 -> at.stream().filter(b -> b[0] == 26).toList();
                    default -> at.stream().filter(b -> b[1] == 40).toList();
                };
                Timed d = new Timed(t, at, 1 / 60.0, 1e-4);
                for (int[] b : take) d.s.take(d.s.at(b[0], b[1], b[2]));
                d.run(1e-4, .4, 4);
                System.out.printf(Locale.ROOT, "strength %.1f, %d blocks, %s: %d taken, %d fell%n", strength, at.size(), new String[]{"a creeper in its middle", "cut in two, 8 of 24 rows on one side", "its arm of ten cut after two", "its whole lower half mined away"}[k], take.size(), d.fell.size());
            }
        }
    }
}
