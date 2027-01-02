package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/**
 * M8: two houses side by side, a charge in each, worked together and each apart with the other standing by: what the other's charge sends is its front, and its gas where it is within so many of its sizes of the building.
 * Args: gaps. -Dfar=0,2,16: the reaches tried; -1: nothing of the other's at all.
 */
final class Seam {
    record Pair(String name, Town town, List<int[]> a, List<int[]> b, int[] ca, int[] cb) {}
    static List<Pair> pairs(int gap) {
        List<Pair> l = new ArrayList<>();
        Object[][] k = {{"wood", Stuffs.BOARDS, Stuffs.BOARDS}, {"brick", Stuffs.BRICK, Stuffs.CONCRETE}};
        for (Object[] x : k) for (Object[] y : k) for (int out = 0; out < 2; out++) {
            if (x != y && x != k[0]) continue;
            Town p = Twenty.village((Stuff) x[1], (Stuff) x[2]), q = Twenty.village((Stuff) y[1], (Stuff) y[2]), t = new Town();
            List<int[]> a = Trial.blocks(p), b = new ArrayList<>();
            for (int[] o : a) t.set(o[0], o[1], o[2], p.at(o[0], o[1], o[2]));
            for (int[] o : Trial.blocks(q)) { int[] w = {o[0] + 13 + gap, o[1], o[2]}; t.set(w[0], w[1], w[2], q.at(o[0], o[1], o[2])); b.add(w); }
            l.add(new Pair(x[0] + " and " + y[0] + (out == 0 ? ", a charge in each" : ", in the one and between"), t, a, b, new int[]{9, 0, 3}, out == 0 ? new int[]{13 + gap + 3, 0, 5} : new int[]{13 + gap / 2, 0, 4}));
        }
        return l;
    }
    static final int N = 6;
    static Set<Long> one(Pair p, List<int[]> at, double far, Many.Charge... c) { return Mark.keys(new Many(p.town, Blown.stand(p.town, at), List.of(c), 1, far).work().answer().stream().map(g -> new int[]{g.x(), g.y(), g.z()}).toList()); }
    static Set<Long> apart(Pair p, double far, double x, double y) {
        Many.Charge a = new Many.Charge(p.ca[0], p.ca[1], p.ca[2], x, 0), b = new Many.Charge(p.cb[0], p.cb[1], p.cb[2], y, 0);
        Set<Long> s = new HashSet<>();
        if (far < 0) { s.addAll(one(p, p.a, 16, a)); s.addAll(one(p, p.b, 16, b)); } else { s.addAll(one(p, p.a, far, a, b)); s.addAll(one(p, p.b, far, a, b)); }
        return s;
    }
    public static void main(String[] v) {
        double[] far = Arrays.stream(System.getProperty("far", "").split(",")).filter(q -> !q.isEmpty()).mapToDouble(Double::parseDouble).toArray();
        for (String g : v) {
            int gap = Integer.parseInt(g);
            List<Pair> l = pairs(gap);
            List<Set<Long>> all = IntStream.range(0, l.size() * N).parallel().mapToObj(i -> { Pair p = l.get(i / N); double kg = Math.pow(19, (i % N + .5) / N); List<int[]> at = new ArrayList<>(p.a); at.addAll(p.b); return one(p, at, 16, new Many.Charge(p.ca[0], p.ca[1], p.ca[2], kg, 0), new Many.Charge(p.cb[0], p.cb[1], p.cb[2], 19 / kg, 0)); }).toList();
            if (Boolean.getBoolean("half")) say(gap + " blocks between, all in one air at half the step", l, all, IntStream.range(0, l.size() * N).parallel().mapToObj(i -> { Pair p = l.get(i / N); double kg = Math.pow(19, (i % N + .5) / N); List<int[]> at = new ArrayList<>(p.a); at.addAll(p.b); return Mark.keys(new Many(p.town, Blown.stand(p.town, at), List.of(new Many.Charge(p.ca[0], p.ca[1], p.ca[2], kg, 0), new Many.Charge(p.cb[0], p.cb[1], p.cb[2], 19 / kg, 0)), .5).work().answer().stream().map(o -> new int[]{o.x(), o.y(), o.z()}).toList()); }).toList());
            for (double f : Arrays.stream(System.getProperty("links", "").split(",")).filter(q -> !q.isEmpty()).mapToDouble(Double::parseDouble).toArray()) {
                int[] joined = {0};
                List<Set<Long>> q = IntStream.range(0, l.size() * N).parallel().mapToObj(i -> { Pair p = l.get(i / N); double kg = Math.pow(19, (i % N + .5) / N); List<int[]> at = new ArrayList<>(p.a); at.addAll(p.b); List<Many.Charge> c = List.of(new Many.Charge(p.ca[0], p.ca[1], p.ca[2], kg, 0), new Many.Charge(p.cb[0], p.cb[1], p.cb[2], 19 / kg, 0));
                    if (Village.events(at, c, f).size() == 1) synchronized (joined) { joined[0]++; }
                    return Mark.keys(Village.burst(p.town, at, c, f, 1).stream().map(o -> new int[]{o.x(), o.y(), o.z()}).toList()); }).toList();
                say(gap + " blocks between, the rule with " + f + " sizes (" + joined[0] + " of " + l.size() * N + " worked as one)", l, all, q);
            }
            for (double f : far) {
                List<Set<Long>> q = IntStream.range(0, l.size() * N).parallel().mapToObj(i -> { double kg = Math.pow(19, (i % N + .5) / N); return apart(l.get(i / N), f, kg, 19 / kg); }).toList();
                say(gap + " blocks between, " + (f < 0 ? "each with its own charge alone" : "the other's front, and its gas within " + f + " sizes"), l, all, q);
            }
        }
    }
    static void say(String title, List<Pair> l, List<Set<Long>> all, List<Set<Long>> q) {
        StringBuilder b = new StringBuilder(); double sum = 0, worst = 0;
        for (int s = 0; s < l.size(); s++) { double e = 0; List<Set<Long>> x = all.subList(s * N, s * N + N); double k = Math.max(40, Mark.K(x)); for (int i = 0; i < N; i++) e += Mark.D(x.get(i), q.get(s * N + i)); e *= 100 * Math.log(19) / N / k; sum += e; worst = Math.max(worst, e); int z = s; b.append(String.format(Locale.ROOT, "    %-42s %5.1f %% | %s%n", l.get(s).name, e, IntStream.range(0, N).mapToObj(i -> x.get(i).size() + "/" + q.get(z * N + i).size()).collect(Collectors.joining(" ")))); }
        System.out.printf(Locale.ROOT, "%s: %.1f %% of charge in the mean, %.1f the worst%n%s", title, sum / l.size(), worst, b);
    }
}
