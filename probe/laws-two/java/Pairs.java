package ua.zentix.destruction.law;

import java.util.*;
import java.util.function.*;
import java.util.stream.*;

/**
 * M4 to M7: two charges and more in and before T2's houses. Parts: order (listings, halves), turns, step, rough, later (0 to 10 s), gram. Args: seed, parts. The measure is T2's (docs/design/laws/mark-t2.md): D by regions of 4 blocks
 * over K of the scene's sweep, in per cent of charge.
 */
final class Pairs {
    record Two(String name, Mark.Scene s, int[] a, int[] b) {}
    static Many.Charge c(int[] p, double kg, double at) { return new Many.Charge(p[0], p[1], p[2], kg, at); }
    /** For each of T2's buildings its four places taken two and two: ground floor with the inner wall, ground floor with the upper one, upper floor with outside. */
    static List<Two> scenes(long seed) {
        List<Mark.Scene> q = Mark.scenes(seed);
        List<Two> l = new ArrayList<>();
        for (int b = 0; b < 4; b++) for (int[] p : new int[][]{{0, 1}, {0, 2}, {2, 3}}) {
            Mark.Scene x = q.get(4 * b + p[0]), y = q.get(4 * b + p[1]);
            l.add(new Two(x.name().replaceAll(" \\[.*", "") + " and" + y.name().replaceAll(".*, | \\[.*", " "), x, x.charge(), y.charge()));
        }
        return l;
    }
    static Set<Long> lost(Town t, List<int[]> at, double fine, Many.Charge... c) { return Mark.keys(new Many(t, Blown.stand(t, at), List.of(c), fine).work().answer().stream().map(g -> new int[]{g.x(), g.y(), g.z()}).toList()); }
    static final int N = Integer.getInteger("charges", 8);
    static final double DELTA = Math.log(19) / N;
    static double kg(int i) { return Math.pow(19, (i + .5) / N); }

    /** Each scene's sweep by one way against its sweep by another: per cent of charge in the live scenes. */
    static double[] against(String title, List<Two> sc, double[][] xy, BiFunction<Two, Double, Set<Long>> x, BiFunction<Two, Double, Set<Long>> y) {
        int S = sc.size();
        List<Set<Long>> p = IntStream.range(0, S * N).parallel().mapToObj(i -> x.apply(sc.get(i / N), kg(i % N))).toList(), q; if (xy != null) Many.SUM = xy[0][0] == 1; if (xy != null) Many.KEEP = xy[0][0] == 2; q = IntStream.range(0, S * N).parallel().mapToObj(i -> y.apply(sc.get(i / N), kg(i % N))).toList();
        Many.SUM = Many.KEEP = false;
        double sum = 0, worst = 0; int live = 0;
        StringBuilder b = new StringBuilder();
        for (int s = 0; s < S; s++) {
            List<Set<Long>> u = p.subList(s * N, s * N + N), v = q.subList(s * N, s * N + N);
            double k = Mark.K(u), e = 0;
            for (int i = 0; i < N; i++) e += Mark.D(u.get(i), v.get(i));
            boolean on = k >= Math.max(40, sc.get(s).s.n() / 20.);
            e *= 100 * DELTA / Math.max(1, k);
            if (on) { live++; sum += e; worst = Math.max(worst, e); }
            b.append(String.format(Locale.ROOT, "  %-46s %s %4.1f %% | %s%n", sc.get(s).name, on ? "live" : "dead", e, IntStream.range(0, N).mapToObj(i -> u.get(i).size() + "/" + v.get(i).size()).collect(Collectors.joining(" "))));
        }
        System.out.printf(Locale.ROOT, "%s: %.1f %% of charge in the mean of %d live scenes, %.1f the worst%n%s", title, sum / Math.max(1, live), live, worst, b);
        return new double[]{sum / live, worst};
    }

    public static void main(String[] a) {
        List<Two> sc = scenes(Long.decode("0x" + a[0]));
        Set<String> part = new HashSet<>(Arrays.asList(a).subList(1, a.length));
        BiFunction<Two, Double, Set<Long>> both = (t, kg) -> lost(t.s.town(), t.s.at(), 1, c(t.a, kg, 0), c(t.b, kg / 2, 0));
        if (part.contains("order")) {
            int[] off = new int[2];
            IntStream.range(0, sc.size() * 10).parallel().forEach(i -> {
                Two t = sc.get(i / 10); Random r = new Random(i); double kg = Math.pow(19, r.nextDouble());
                List<Many.Charge> l = new ArrayList<>(List.of(c(t.a, kg, 0), c(t.b, kg / 3, 0), c(t.a, kg / 7, .05), c(new int[]{t.a[0], t.a[1] + 1, t.a[2]}, kg / 5, .2)));
                Set<Long> x = lost(t.s.town(), t.s.at(), 1, l.toArray(new Many.Charge[0]));
                Collections.shuffle(l, r);
                List<int[]> at = new ArrayList<>(t.s.at()); Collections.shuffle(at, r);
                if (!x.equals(lost(t.s.town(), at, 1, l.toArray(new Many.Charge[0])))) synchronized (off) { off[0]++; }
                if (!lost(t.s.town(), t.s.at(), 1, c(t.a, kg, 0)).equals(lost(t.s.town(), t.s.at(), 1, c(t.a, kg / 2, 0), c(t.a, kg / 2, 0)))) synchronized (off) { off[1]++; }
            });
            System.out.printf("four charges listed otherwise: %d of %d differ; two halves at one place against the whole: %d of %d differ%n", off[0], 10 * sc.size(), off[1], 10 * sc.size());
        }
        BiFunction<Two, Double, Set<Long>> one = (t, kg) -> lost(t.s.town(), t.s.at(), 1, c(t.a, kg, 0));
        List<Two> single = IntStream.of(0, 3, 6, 9).mapToObj(sc::get).toList(), up = IntStream.of(2, 5, 8, 11).mapToObj(sc::get).toList();
        List<Two> places = Stream.concat(single.stream(), up.stream()).toList();
        if (part.contains("halves")) {
            against("two halves one above the other against the whole", places, null, one, (t, kg) -> lost(t.s.town(), t.s.at(), 1, c(t.a, kg / 2, 0), c(new int[]{t.a[0], t.a[1] + 1, t.a[2]}, kg / 2, 0)));
            against("the whole one higher, for comparison", places, null, one, (t, kg) -> lost(t.s.town(), t.s.at(), 1, c(new int[]{t.a[0], t.a[1] + 1, t.a[2]}, kg, 0)));
            against("two halves a millisecond apart against the whole", places, null, one, (t, kg) -> lost(t.s.town(), t.s.at(), 1, c(t.a, kg / 2, 0), c(t.a, kg / 2, .001)));
        }
        if (part.contains("gram")) for (double d : Arrays.stream(System.getProperty("at", "0,.02,.1,.5,2").split(",")).mapToDouble(Double::parseDouble).toArray()) against("a gram " + d + " s later, against none", places, null, one, (t, kg) -> lost(t.s.town(), t.s.at(), 1, c(t.a, kg, 0), c(t.b, .001, d)));
        if (part.contains("sides")) for (int k : new int[]{1, 2}) {
            BiFunction<Two, Double, Set<Long>> f = (t, kg) -> { Many m = new Many(t.s.town(), Blown.stand(t.s.town(), t.s.at()), List.of(c(t.a, kg, 0)), 1); m.sides2 = k; return Mark.keys(m.work().answer().stream().map(g -> new int[]{g.x(), g.y(), g.z()}).toList()); };
            against("one charge, the far side of a wall counted " + (k == 1 ? "where it is pressed" : "pressed or sucked"), places, null, one, f);
        }
        if (part.contains("rough")) {
            List<List<Set<Long>>> r = Stream.of(1., 1.01, .99).map(f -> IntStream.range(0, sc.size() * N).parallel().mapToObj(i -> both.apply(sc.get(i / N), f * kg(i % N))).toList()).toList();
            double sum = 0; int live = 0, backs = 0;
            for (int s = 0; s < sc.size(); s++) {
                List<Set<Long>> u = r.get(0).subList(s * N, s * N + N);
                double k = Mark.K(u), e = 0; int back = 0;
                for (int i = 0; i < N; i++) { e += .5 * (Mark.D(u.get(i), r.get(1).get(s * N + i)) + Mark.D(u.get(i), r.get(2).get(s * N + i))); for (int j = 0; j < i; j++) if (u.get(j).size() - u.get(i).size() > Math.max(20, .1 * u.get(j).size())) back = 1; }
                backs += back;
                if (k >= Math.max(40, sc.get(s).s.n() / 20.)) { live++; sum += DELTA * e / (.01 * k); }
                System.out.printf(Locale.ROOT, "  %-46s T %.1f%s | %s%n", sc.get(s).name, DELTA * e / (.01 * k), back > 0 ? ", goes back" : "", u.stream().map(q -> "" + q.size()).collect(Collectors.joining(" ")));
            }
            System.out.printf(Locale.ROOT, "roughness %.1f in the mean of %d live scenes; rows that go back by a tenth: %d of %d%n", sum / live, live, backs, sc.size());
        }
        if (part.contains("turns")) {
            int[] off = new int[3];
            IntStream.range(0, sc.size() * 14).parallel().forEach(i -> {
                Two t = sc.get(i / 14); int k = 1 + i % 7; boolean m = k > 3; double kg = new double[]{2.5, 7}[i % 14 / 7];
                java.util.function.UnaryOperator<int[]> to = q -> { int x = q[0], z = q[2]; if (m) x = 24 - x; for (int j = 0; j < k % 4; j++) { int w = x; x = 24 - z; z = w; } return new int[]{x, q[1], z}; };
                Town u = new Town(); List<int[]> at = new ArrayList<>(); Map<Long, Long> home = new HashMap<>();
                for (int[] q : t.s.at()) { int[] w = to.apply(q); u.set(w[0], w[1], w[2], t.s.town().at(q[0], q[1], q[2])); at.add(w); home.put(Town.key(w[0], w[1], w[2]), Town.key(q[0], q[1], q[2])); }
                Set<Long> x = lost(t.s.town(), t.s.at(), 1, c(t.a, kg, 0), c(t.b, kg / 2, .1)), y = lost(u, at, 1, c(to.apply(t.a), kg, 0), c(to.apply(t.b), kg / 2, .1)).stream().map(home::get).collect(Collectors.toSet());
                int d = Mark.apart(x, y);
                synchronized (off) { off[0]++; off[2] = Math.max(off[2], d); if (d > Math.max(2, .01 * Math.max(x.size(), y.size()))) off[1]++; }
            });
            System.out.printf("turned and mirrored: %d of %d out of the mark, at most %d blocks%n", off[1], off[0], off[2]);
        }
        // for the trial, a switch is thrown between the two sweeps
        if (part.contains("bare")) {
            BiFunction<Two, Double, Set<Long>> next = (t, kg) -> lost(t.s.town(), t.s.at(), 1, c(t.a, kg / 2, 0), c(new int[]{t.a[0], t.a[1] + 1, t.a[2]}, kg / 2, 0));
            against("bare ground of two places added up, against worked together", sc, new double[][]{{1}}, both, both);
            against("the same for two halves one above the other", places, new double[][]{{1}}, next, next);
        }
        // many charges: a heap of eight in a cube of two, a row of ten before the long side of the house
        if (part.contains("heap")) {
            BiFunction<Two, Double, Set<Long>> heap = (t, kg) -> { Many.Charge[] l = new Many.Charge[8]; for (int i = 0; i < 8; i++) { int[] q = {t.a[0] + (i & 1), t.a[1] + (i >> 1 & 1), t.a[2] + (i >> 2)}; l[i] = c(t.s.town().at(q[0], q[1], q[2]).solid() ? t.a : q, kg / 8, 0); } return lost(t.s.town(), t.s.at(), 1, l); };
            against("a heap of eight against one charge of all", single, null, one, heap);
            against("a heap of eight, bare ground added up against worked together", single, new double[][]{{1}}, heap, heap);
            BiFunction<Two, Double, Set<Long>> row = (t, kg) -> lost(t.s.town(), t.s.at(), 1, IntStream.range(0, 6).mapToObj(i -> c(new int[]{1 + i, 0, -2}, kg, 0)).toArray(Many.Charge[]::new));
            against("a row of six before the house, bare ground added up against worked together", single, new double[][]{{1}}, row, row);
        }
        if (part.contains("keep")) for (double d : new double[]{1.5, 3}) { BiFunction<Two, Double, Set<Long>> f = (t, kg) -> lost(t.s.town(), t.s.at(), 1, c(t.a, kg / 2, 0), c(t.b, kg, d)); against("the first's hot air kept until the second " + d + " s later, against fresh air", sc, new double[][]{{2}}, f, f); }
        if (part.contains("step")) { against("half the step", sc, null, both, (t, kg) -> lost(t.s.town(), t.s.at(), .5, c(t.a, kg, 0), c(t.b, kg / 2, 0))); }
        if (part.contains("quarter")) { against("a quarter of the step against half", sc, null, (t, kg) -> lost(t.s.town(), t.s.at(), .5, c(t.a, kg, 0), c(t.b, kg / 2, 0)), (t, kg) -> lost(t.s.town(), t.s.at(), .25, c(t.a, kg, 0), c(t.b, kg / 2, 0))); }
        if (part.contains("later")) {
            double[] d = {0, .01, .03, .1, .2, .3, .5, 1, 3, 10};
            for (double kg : new double[]{2, 8}) for (Two t : sc) {
                int[] n = Arrays.stream(d).parallel().mapToInt(q -> lost(t.s.town(), t.s.at(), 1, c(t.a, kg, 0), c(t.b, kg, q)).size()).toArray();
                Set<Long> f = lost(t.s.town(), t.s.at(), 1, c(t.a, kg, 0));
                Town r = new Town(); List<int[]> at = new ArrayList<>();
                for (int[] p : t.s.at()) if (!f.contains(Town.key(p[0], p[1], p[2]))) { r.set(p[0], p[1], p[2], t.s.town().at(p[0], p[1], p[2])); at.add(p); }
                int g = at.isEmpty() ? 0 : lost(r, at, 1, c(t.b, kg, 0)).size();
                System.out.printf(Locale.ROOT, "  %-46s %2.0f kg each: the first alone %d, the second alone %d, %s; the ruin as found %d%n", t.name, kg, f.size(), lost(t.s.town(), t.s.at(), 1, c(t.b, kg, 0)).size(), IntStream.range(0, d.length).mapToObj(i -> d[i] + " s " + n[i]).collect(Collectors.joining(", ")), f.size() + g);
            }
        }
    }
}
