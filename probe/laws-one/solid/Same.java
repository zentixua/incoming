package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** Is a fall followed in time the same fall whatever the order, the axes and the place; and an earthquake by the same law. */
final class Same {
    static Set<List<Integer>> fell(Town t, List<int[]> at, List<int[]> take) {
        Quick d;
        synchronized (Same.class) { d = new Quick(t, at, .8); }
        for (int[] x : take) d.s.take(d.s.at(x[0], x[1], x[2]));
        d.run(.4, 20);
        Set<List<Integer>> out = new HashSet<>();
        for (int i : d.fell) out.add(List.of(d.s.x[i], d.s.y[i], d.s.z[i]));
        return out;
    }

    public static void main(String[] a) {
        if (a[0].equals("quake")) { quake(Double.parseDouble(a[1])); return; }
        Solid.strength = Double.parseDouble(a[0]);
        for (Object[] o : Arrays.copyOf(Quick.all(), 4)) {
            Town t = (Town) o[1];
            int[] c = (int[]) o[2];
            List<int[]> at = Trial.blocks(t), take = Trial.blocks(t, c[0], c[1], c[2], c[3], c[4], c[5]);
            Set<List<Integer>> plain = fell(t, at, take);
            List<String> r = IntStream.range(1, 12).parallel().mapToObj(k -> {
                Set<List<Integer>> f, want = plain;
                if (k < 8) {
                    Town u = new Town();
                    for (int[] b : at) { int[] w = Trial.turned(b, k); u.set(w[0], w[1], w[2], t.at(b[0], b[1], b[2])); }
                    f = fell(u, at.stream().map(b -> Trial.turned(b, k)).toList(), take.stream().map(b -> Trial.turned(b, k)).toList());
                    want = plain.stream().map(l -> Trial.list(Trial.turned(new int[]{l.get(0), l.get(1), l.get(2)}, k))).collect(Collectors.toSet());
                } else if (k < 10) {
                    List<int[]> p = new ArrayList<>(at);
                    Collections.shuffle(p, new Random(k));
                    f = fell(t, p, take);
                } else {
                    int d = k == 10 ? 1 : 3;
                    Town u = new Town();
                    for (int[] b : at) u.set(b[0] + d, b[1], b[2] + d, t.at(b[0], b[1], b[2]));
                    f = fell(u, at.stream().map(b -> new int[]{b[0] + d, b[1], b[2] + d}).toList(), take.stream().map(b -> new int[]{b[0] + d, b[1], b[2] + d}).toList());
                    want = plain.stream().map(l -> List.of(l.get(0) + d, l.get(1), l.get(2) + d)).collect(Collectors.toSet());
                }
                Set<List<Integer>> both = new HashSet<>(f);
                both.retainAll(want);
                int off = f.size() + want.size() - 2 * both.size();
                return (k < 8 ? "turned " : k < 10 ? "shuffled " : "moved ") + f.size() + (off == 0 ? " same" : " off by " + off);
            }).toList();
            System.out.println(o[0] + ": fell " + plain.size() + "; " + String.join(", ", r));
        }
    }

    /** The ground shakes along x for 4 s, twice a second. By the trial at rest the bare frame goes at .31 g. */
    static void quake(double strength) {
        Solid.strength = strength;
        Town t = Trial.storeys(0);
        List<int[]> at = Trial.blocks(t);
        Town hut = Buildings.cottage();
        List<int[]> low = Trial.blocks(hut);
        IntStream.range(0, 8).parallel().mapToObj(k -> {
            double g = new double[]{.1, .2, .3, .5}[k % 4];
            Quick d;
            synchronized (Same.class) { d = k < 4 ? new Quick(t, at, .8) : new Quick(hut, low, .8); }
            long from = System.nanoTime();
            double first = -1;
            for (double look = 0; d.time < 4; ) {
                if (d.time >= look) { d.s.release(d.fell); look += 1 / 240.; if (first < 0 && !d.fell.isEmpty()) first = d.time; }
                d.push = 9.81 * g * Math.sin(2 * Math.PI * 2 * d.time);
                d.step();
            }
            return String.format(Locale.ROOT, "%s, %.1f g twice a second for 4 s: %d of %d fell, first at %.1f s; %.0f ms", k < 4 ? "five storeys on posts" : "cottage", g, d.fell.size(), d.s.n, first, (System.nanoTime() - from) / 1e6);
        }).toList().forEach(System.out::println);
    }
}
