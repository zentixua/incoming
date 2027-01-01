package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** laws-one's own House at one place of Indoors, the charge a hair more or less: does a ruin far off from it lie within its own chance. House, place. */
final class Nudge {
    public static void main(String[] a) {
        Solid.strength = .4;
        Town t = (Town) Home.OF[Integer.parseInt(a[0])][1];
        List<int[]> at = Trial.blocks(t);
        double[] kg = {.94, .96, .98, .99, 1, 1.01, 1.02, 1.04, 1.06};
        System.out.println(IntStream.range(0, 2 * kg.length).parallel().mapToObj(k -> String.format(Locale.ROOT, "%.2f kg x%s: %d", kg[k / 2], k % 2 == 0 ? "1" : "1/4", House.of(t, at, Places.AT[Integer.parseInt(a[1])], kg[k / 2], k % 2 == 0 ? 1 : .25, null).size())).collect(Collectors.joining("; ")));
    }
}
