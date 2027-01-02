package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** How far off the edge of the worked air has to be (-Dedge, in the charge's size): houses in and before which 2.3, 8 and 19 kg go off. */
final class Rims {
    /** The fifth judge's. */
    static Town longhouse() {
        Stuff B = Stuffs.BOARDS, L = Stuffs.LOG, G = Stuffs.GLASS, A = Stuff.AIR;
        Town t = new Town().box(0, 0, 0, 19, 3, 8, B).box(1, 0, 1, 18, 3, 7, A);
        for (int x : new int[]{0, 5, 10, 15, 19}) for (int z : new int[]{0, 8}) t.box(x, 0, z, x, 3, z, L);
        for (int x : new int[]{5, 10, 15}) t.box(x, 0, 4, x, 3, 4, L);
        t.box(0, 4, 0, 19, 4, 8, B).box(6, 4, 2, 9, 4, 3, A);
        for (int i = 0; i < 4; i++) t.box(0, 5 + i, i, 19, 5 + i, i, B).box(0, 5 + i, 8 - i, 19, 5 + i, 8 - i, B).box(0, 5, i + 1, 0, 5 + i, 7 - i, B).box(19, 5, i + 1, 19, 5 + i, 7 - i, B);
        t.box(0, 9, 4, 19, 9, 4, B).box(7, 0, 0, 8, 1, 0, A).set(2, 1, 0, G).set(12, 1, 0, G).set(13, 1, 8, G).set(3, 1, 8, G);
        return t.box(20, 0, 2, 23, 2, 6, B).box(20, 0, 3, 22, 2, 5, A).box(20, 3, 2, 23, 3, 6, B);
    }
    /** The mark's measure of a step, per cent of charge, for the edge: as it is against twice as far. T2's scenes of a seed and the longhouse from outside and inside. */
    static void mark(long seed) {
        List<Mark.Scene> sc = new ArrayList<>(Mark.scenes(seed));
        for (int[] c : new int[][]{{4, 0, -3}, {12, 0, -2}, {12, 0, 4}}) { Town t = longhouse(); List<int[]> at = Trial.blocks(t); sc.add(new Mark.Scene("longhouse " + Arrays.toString(c), t, at, at.size(), c, new int[]{24, 9})); }
        Mark.law = Joined::lost;
        int n = 10;
        double was = Blown.EDGE, sum = 0, d = Math.log(19) / n;
        List<List<Set<Long>>> r = new ArrayList<>();
        for (double e : new double[]{was, 2 * was}) { Blown.EDGE = e; r.add(IntStream.range(0, sc.size() * n).parallel().mapToObj(i -> Mark.run(sc.get(i / n), null, sc.get(i / n).charge(), Math.pow(19, (i % n + .5) / n), 0, 1)).toList()); }
        int live = 0;
        for (int s = 0; s < sc.size(); s++) {
            List<Set<Long>> x = r.get(0).subList(s * n, s * n + n), y = r.get(1).subList(s * n, s * n + n);
            double k = Mark.K(x), e = 0;
            for (int i = 0; i < n; i++) e += Mark.D(x.get(i), y.get(i));
            boolean on = k >= Math.max(40, sc.get(s).n() / 20.);
            e *= 100 * d / Math.max(1, k);
            if (on) { live++; sum += e; }
            System.out.printf(Locale.ROOT, "  %-46s %s %4.1f %% | %s%n", sc.get(s).name(), on ? "live" : "dead", e, IntStream.range(0, n).mapToObj(i -> x.get(i).size() + "/" + y.get(i).size()).collect(Collectors.joining(" ")));
        }
        System.out.printf(Locale.ROOT, "edge %.1f against %.1f: %.1f %% of charge in the mean of %d live scenes%n", was, 2 * was, sum / live, live);
    }
    public static void main(String[] a) {
        if (a.length > 0) { mark(Long.decode("0x" + a[0])); return; }
        Object[][] q = {{"longhouse, 3 outside", longhouse(), new int[]{4, 0, -3}}, {"longhouse, a fence post 12 behind", longhouse().set(4, 0, -15, Stuffs.FENCE), new int[]{4, 0, -3}}, {"longhouse, in it", longhouse(), new int[]{12, 0, 4}}, {"wooden village, outside", Yard.house(0), new int[]{5, 0, -3}}, {"flats, in them", Mark.scenes(0xabd4b47).get(12).town(), new int[]{16, 0, 6}}};
        long z = System.nanoTime();
        List<String> o = IntStream.range(0, q.length).parallel().mapToObj(i -> String.format("  %-34s %s", q[i][0], IntStream.range(0, 3).parallel().mapToObj(k -> "" + Yard.lost((Town) q[i][1], (int[]) q[i][2], new double[]{2.3, 8, 19}[k], null)).collect(Collectors.joining(" ")))).toList();
        System.out.printf(Locale.ROOT, "edge %s: %.0f s%n%s%n", System.getProperty("edge", "as it is"), (System.nanoTime() - z) / 1e9, String.join("\n", o));
    }
}
