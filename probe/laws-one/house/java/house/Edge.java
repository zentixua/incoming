package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** Is what half a step changes more than what a hundredth of the charge changes? bear, strength, scene, kg from, to, many. */
final class Edge {
    public static void main(String[] a) {
        House.quick = a[0].equals("quick");
        Solid.strength = Double.parseDouble(a[1]);
        Object[] o = House.SCENES[Integer.parseInt(a[2])];
        Town t = (Town) o[1];
        double from = Double.parseDouble(a[3]), to = Double.parseDouble(a[4]);
        int many = Integer.parseInt(a[5]);
        List<int[]> at = Trial.blocks(t);
        List<List<Set<List<Integer>>>> r = IntStream.range(0, 4 * many).parallel().mapToObj(k -> {
            double kg = from * Math.pow(to / from, (k / 4) / (many - 1.));
            return House.of(t, at, (int[]) o[2], k % 4 == 2 ? kg * 1.01 : k % 4 == 3 ? kg * .99 : kg, k % 4 == 1 ? .5 : 1, null);
        }).collect(Collectors.collectingAndThen(Collectors.toList(), l -> IntStream.range(0, many).mapToObj(i -> l.subList(4 * i, 4 * i + 4)).toList()));
        int step = 0, cause = 0, close = 0, near = 0;
        StringBuilder s = new StringBuilder();
        for (var q : r) {
            int x = Lawful.off(q.get(0), q.get(1)), y = Math.max(Lawful.off(q.get(0), q.get(2)), Lawful.off(q.get(0), q.get(3)));
            step += x; cause += y;
            if (x <= .03 * at.size()) close++;
            if (y <= .03 * at.size()) near++;
            s.append(' ').append(q.get(0).size()).append('/').append(x).append('/').append(y);
        }
        System.out.printf(Locale.ROOT, "%s, strength %.2f, %d charges from %.2f to %.2f kg: other blocks by half the step %.1f %% of the house in the mean, by 1 %% more or less of the charge %.1f %%; within 3 %%: %d and %d of %d%n   lost / other by the step / other by the charge:%s%n",
            o[0], Solid.strength, many, from, to, 100. * step / many / at.size(), 100. * cause / many / at.size(), close, near, many, s);
    }
}
