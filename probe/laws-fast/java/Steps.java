package ua.zentix.destruction.law;

import swift.Sweep;

import java.util.*;
import java.util.stream.*;

/** Every so many-th house of the town with other steps, by Quick too, and turned round: by how much the ruin moves, in shares of what is lost. kg, every, steps... (in steps of Quick; 99: Quick itself, 0: the building's own, below 0: so much of it). */
final class Steps {
    static List<Set<Integer>> ruins(Ward w, Plot.Charge c, List<Ward.House> l, double step, double[] cost) {
        Plot.LONG = step;
        List<Plot> r = l.parallelStream().map(h -> { Plot p = new Plot(h, List.of(c), step != 99); p.run(); return p; }).toList();
        cost[0] = r.stream().mapToLong(p -> p.ns).sum() / 1e9;
        return r.stream().map(p -> (Set<Integer>) IntStream.range(0, p.many).mapToObj(i -> p.lost[i]).collect(Collectors.toCollection(TreeSet::new))).toList();
    }

    static int off(Set<Integer> a, Set<Integer> b) { Set<Integer> c = new HashSet<>(a); c.retainAll(b); return a.size() + b.size() - 2 * c.size(); }

    public static void main(String[] a) {
        Solid.strength = Double.parseDouble(System.getProperty("strength", ".4"));
        double kg = Double.parseDouble(a[0]);
        int every = Integer.parseInt(a[1]);
        Ward w = new Ward(200, 24, 14, 1, 319);
        Sweep.Wave wave = Sweep.Wave.tnt(1.8 * kg);
        Sweep f = new Sweep(w, 0, 1, 0, 1.8 * kg, Math.min(284, Sweep.reach(1.8 * kg, true)));
        Map<Long, Float> panes = new HashMap<>();
        f.field((x, y, z, s) -> panes.merge(Town.key(x, y, z), s, Math::min));
        float[] arrives = Plot.arrivals(wave, 400);
        List<Ward.House> l = w.houses.stream().filter(h -> h.id() % every == 0).toList();
        for (Ward.House h : l) Rest.know(h);
        List<List<Set<Integer>>> all = new ArrayList<>();
        System.out.printf("%s kg, %d houses%n", a[0], l.size());
        for (int k = 2; k < a.length; k++) {
            double[] cost = new double[1];
            all.add(ruins(w, new Plot.Charge(0, 0, 1, 0, f, wave, arrives, panes), l, Double.parseDouble(a[k]), cost));
            StringBuilder s = new StringBuilder();
            for (int j = 0; j < all.size() - 1; j++) {
                int off = 0, many = 0, most = 0;
                for (int h = 0; h < l.size(); h++) { int o = off(all.get(k - 2).get(h), all.get(j).get(h)); off += o; if (o > .03 * all.get(j).get(h).size() + 1) many++; most = Math.max(most, o); }
                s.append(String.format(Locale.ROOT, "; against %s: %.1f %% of the lost, %d houses by over 3 %%, at most %d blocks", a[2 + j], 100. * off / Math.max(1, all.get(j).stream().mapToInt(Set::size).sum()), many, most));
            }
            System.out.printf(Locale.ROOT, "step %-4s lost %d, %.1f s of threads%s%n", a[k].equals("99") ? "Quick" : a[k], all.getLast().stream().mapToInt(Set::size).sum(), cost[0], s);
        }
    }
}
