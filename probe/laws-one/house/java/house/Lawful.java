package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** The exam's T2 on the three laws together: the same charge in the same house turned, mirrored, shuffled, moved, and at half and twice the steps; and the account of J, N s and kg. */
final class Lawful {
    public static void main(String[] a) {
        House.quick = a[0].equals("quick");
        Solid.strength = Double.parseDouble(a[1]);
        for (int k = 3; k < a.length; k++) one(House.SCENES[Integer.parseInt(a[2])], Double.parseDouble(a[k]));
    }

    static int off(Set<List<Integer>> x, Set<List<Integer>> y) { Set<List<Integer>> b = new HashSet<>(x); b.retainAll(y); return x.size() + y.size() - 2 * b.size(); }

    static void one(Object[] o, double kg) {
        Town t = (Town) o[1];
        int[] c = (int[]) o[2];
        List<int[]> at = Trial.blocks(t);
        Set<List<Integer>> plain = House.of(t, at, c, kg, 1, null);
        List<String> r = IntStream.range(1, 18).parallel().mapToObj(k -> {
            Set<List<Integer>> f, want = plain;
            String name;
            if (k < 8) {
                name = "turned";
                Town u = new Town();
                for (int[] b : at) { int[] w = Trial.turned(b, k); u.set(w[0], w[1], w[2], t.at(b[0], b[1], b[2])); }
                f = House.of(u, at.stream().map(b -> Trial.turned(b, k)).toList(), Trial.turned(c, k), kg, 1, null);
                want = plain.stream().map(l -> Trial.list(Trial.turned(new int[]{l.get(0), l.get(1), l.get(2)}, k))).collect(Collectors.toSet());
            } else if (k < 10) {
                name = "shuffled";
                List<int[]> p = new ArrayList<>(at);
                Collections.shuffle(p, new Random(k));
                f = House.of(t, p, c, kg, 1, null);
            } else if (k < 15) {
                int d = new int[]{1, 3, 5, 8, 16}[k - 10];
                name = "moved by " + d;
                Town u = new Town();
                for (int[] b : at) u.set(b[0] + d, b[1], b[2] + d, t.at(b[0], b[1], b[2]));
                f = House.of(u, at.stream().map(b -> new int[]{b[0] + d, b[1], b[2] + d}).toList(), new int[]{c[0] + d, c[1], c[2] + d}, kg, 1, null);
                want = plain.stream().map(l -> List.of(l.get(0) + d, l.get(1), l.get(2) + d)).collect(Collectors.toSet());
            } else {
                double fine = new double[]{.5, .25, 1}[k - 15];
                name = "steps x " + fine;
                f = House.of(t, at, c, kg, fine, null);
            }
            return name + " " + f.size() + (off(f, want) == 0 ? " same" : " off " + off(f, want));
        }).toList();
        System.out.println(o[0] + ", " + kg + " kg, strength " + Solid.strength + ": lost " + plain.size() + " of " + at.size() + "; " + String.join(", ", r));
        House h = new House(t, at, c, kg, .8);
        h.account = true;
        double air0 = h.air.before, m0 = h.air.mass();
        double[] p0 = h.motion();
        // of the ground: what the joints to it gave, from the blocks' side
        h.run(12, 1);
        double[] p = h.motion();
        double air = h.air.energy() - air0 - h.air.came;
        System.out.printf(Locale.ROOT, "   J: given %.4g; in the air and gone to the open %.4g, done on the house %.4g, sum off by %.1e of what was given%n", h.given, air, h.work, (air + h.work - h.given) / h.given);
        System.out.printf(Locale.ROOT, "   J in the house: from pressure %.4g, from weight %.4g; left with what came loose %.4g, still moving %.4g; the rest, %.4g, went into bending, breaking and dying away%n", h.work, h.weightWork, h.left, p[3], h.work + h.weightWork - h.left - p[3]);
        System.out.printf(Locale.ROOT, "   kg: smoke given %.4g, in the air and gone %.4g%n", kg, h.air.smoke());
        for (int q = 0; q < 3; q++) System.out.printf(Locale.ROOT, "   N s along %s: pressed %.4g, weight %.4g; left with what came loose %.4g, still moving %.4g, died away %.4g; given by the ground %.4g; sum off by %.1e of what passed%n", "xyz".charAt(q), h.pressed[q], q == 1 ? h.heavy : 0, h.took[q], p[q], h.drag[q], h.ground[q], (h.pressed[q] + (q == 1 ? h.heavy : 0) + h.ground[q] - h.took[q] - p[q] - h.drag[q]) / (Math.abs(h.pressed[q]) + Math.abs(h.ground[q]) + Math.abs(h.took[q])));
    }
}
