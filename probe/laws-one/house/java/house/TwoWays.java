package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** The front's quick rule for a wall (a plate and its span, Break) against the joints in time (Bear): what the first takes, does the second take it too. bear strength scene kg... */
final class TwoWays {
    public static void main(String[] a) {
        Solid.strength = Double.parseDouble(a[0]);
        Object[] o = House.SCENES[Integer.parseInt(a[1])];
        Town t = (Town) o[1];
        List<int[]> at = Trial.blocks(t);
        double[] kgs = Arrays.stream(a, 2, a.length).mapToDouble(Double::parseDouble).toArray();
        String[] out = new String[kgs.length];
        House.quick = false;
        List<Set<List<Integer>>> bear = IntStream.range(0, kgs.length).parallel().mapToObj(k -> House.of(t, at, (int[]) o[2], kgs[k], 1, null)).toList();
        House.quick = true;
        for (int k = 0; k < kgs.length; k++) {
            House h = new House(t, at, (int[]) o[2], kgs[k], .8);
            Set<List<Integer>> q = new HashSet<>();
            for (List<Integer> l : h.due.values()) for (int i : l) q.add(List.of(h.d.s.x[i], h.d.s.y[i], h.d.s.z[i]));
            Set<List<Integer>> both = new HashSet<>(q);
            both.retainAll(bear.get(k));
            System.out.printf(Locale.ROOT, "%s, %.1f kg, strength %.1f: the quick rule takes %d, the joints %d of %d; of the quick rule's %d the joints take too%n", o[0], kgs[k], Solid.strength, q.size(), bear.get(k).size(), at.size(), both.size());
        }
    }
}
