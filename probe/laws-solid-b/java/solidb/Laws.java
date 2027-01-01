package solidb;

import static ua.zentix.base.api.Material.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/** What must hold whatever the building: charge, same, solver, numbers, hair, strength. */
final class Laws {
    record Spot(String name, Supplier<Site> home, double x, double y, double z) {}

    static final List<Spot> SPOTS = new ArrayList<>();
    static {
        SPOTS.add(new Spot("cabin", Homes::cabin, 4.5, .5, 3.5));
        SPOTS.add(new Spot("hall", Homes::hall, 7.5, .5, 7.5));
        SPOTS.add(new Spot("hall, a corner", Homes::hall, 2.5, .5, 2.5));
        SPOTS.add(new Spot("village", Homes::village, 3.5, 1.5, 3.5));
        SPOTS.add(new Spot("cottage", Homes::cottage, 5.5, .5, 4.5));
        SPOTS.add(new Spot("wood", () -> Homes.house(BOARDS, BOARDS), 4.5, 1.5, 5.5));
        SPOTS.add(new Spot("wood, upstairs", () -> Homes.house(BOARDS, BOARDS), 12.5, 6.5, 5.5));
        SPOTS.add(new Spot("brick", () -> Homes.house(BRICK, CONCRETE), 4.5, 1.5, 5.5));
        SPOTS.add(new Spot("brick, by a wall", () -> Homes.house(BRICK, CONCRETE), 1.5, .5, 9.5));
        SPOTS.add(new Spot("stone", () -> Homes.house(MASONRY, MASONRY), 4.5, 1.5, 5.5));
        SPOTS.add(new Spot("stone, by a wall", () -> Homes.house(MASONRY, MASONRY), 14.5, .5, 8.5));
        SPOTS.add(new Spot("tower", Homes::tower, 3.5, .5, 3.5));
    }

    static TreeSet<Long> blow(Spot p, double kg) { return p.home.get().found().blow(p.x, p.y, p.z, kg).fall().places(); }

    static int apart(TreeSet<Long> a, TreeSet<Long> b) {
        TreeSet<Long> c = new TreeSet<>(a);
        c.removeAll(b);
        int n = c.size();
        c = new TreeSet<>(b);
        c.removeAll(a);
        return n + c.size();
    }

    static void say(String f, Object... o) { System.out.println(String.format(Locale.ROOT, f, o)); }

    static void charge(double from, double to, double by) {
        List<Double> kgs = new ArrayList<>();
        for (double k = from; k <= to * 1.0001; k *= by) kgs.add(k);
        StringBuilder h = new StringBuilder(String.format("%-20s", "kg"));
        for (double k : kgs) h.append(String.format(Locale.ROOT, "%5.1f", k));
        say("%s  deepest drop, share of the loss; blocks a smaller charge took and a greater left", h);
        List<String> rows = SPOTS.parallelStream().map(p -> {
            StringBuilder b = new StringBuilder(String.format("%-20s", p.name));
            int top = 0, back = 0;
            double drop = 0;
            TreeSet<Long> was = new TreeSet<>();
            for (double k : kgs) {
                TreeSet<Long> t = blow(p, k);
                b.append(String.format("%5d", t.size()));
                if (top > 0) drop = Math.max(drop, 1 - t.size() / (double) top);
                top = Math.max(top, t.size());
                for (long l : was) if (!t.contains(l)) back++;
                was = t;
            }
            return b + String.format(Locale.ROOT, "  %5.1f %%  %d", 100 * drop, back);
        }).toList();
        rows.forEach(System.out::println);
    }

    /** What is done in the other trials: blows and losses. */
    static Map<String, java.util.function.Function<Site, Site>> deeds() {
        Map<String, java.util.function.Function<Site, Site>> d = new LinkedHashMap<>();
        for (Spot p : SPOTS) for (double kg : new double[]{1, 5}) d.put(p.name + " " + kg + " kg", null);
        return d;
    }

    static void same() {
        int[][] ways = {{0, 0, 0, 0}, {0, 0, 1000000, -700000}, {1, 0, 0, 0}, {2, 0, 0, 0}, {3, 0, 0, 0}, {0, 1, 0, 0}, {1, 1, 0, 0}};
        List<String> rows = SPOTS.parallelStream().flatMap(p -> java.util.stream.Stream.of(1., 5., 12.).map(kg -> {
            TreeSet<Long> ref = blow(p, kg);
            StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "%-20s %4.0f kg  lost %4d; apart:", p.name, kg, ref.size()));
            for (int w = 0; w < ways.length; w++) {
                int[] q = ways[w];
                Site s = p.home.get().moved(q[0], q[1] == 1, q[2], q[3]);
                if (w < 2) s.shuffle = new Random(7 + w);
                // the charge goes along with its cell
                int cx = (int) Math.floor(p.x), cz = (int) Math.floor(p.z);
                int[] c = Site.spot(q[0], q[1] == 1, q[2], q[3], cx, cz);
                TreeSet<Long> got = s.found().blow(c[0] + .5, p.y, c[1] + .5, kg).fall().places(), want = new TreeSet<>();
                for (long l : ref) { int[] r = Site.spot(q[0], q[1] == 1, q[2], q[3], Site.kx(l), Site.kz(l)); want.add(Site.key(r[0], Site.ky(l), r[1])); }
                b.append(String.format("%4d", apart(got, want)));
            }
            return b.toString();
        })).toList();
        say("apart when: shuffled, shuffled and moved 10^6, turned by 1, 2, 3 quarters, mirrored, mirrored and turned");
        rows.forEach(System.out::println);
    }

    interface Set { void on(Solid s); }

    /** A part of the jobs, "1/3": so a long trial runs as several. */
    static int part = 1, parts = 1;

    static void vary(String title, Map<String, Set> sets, double[] kgs) {
        say(title);
        Site.tune = s -> {};
        Map<String, TreeSet<Long>> ref = new java.util.concurrent.ConcurrentHashMap<>();
        record Job(Spot p, double kg) {}
        List<Job> jobs = new ArrayList<>();
        for (Spot p : SPOTS) for (double k : kgs) jobs.add(new Job(p, k));
        jobs.parallelStream().forEach(j -> ref.put(j.p.name + j.kg, blow(j.p, j.kg)));
        int all = ref.values().stream().mapToInt(TreeSet::size).sum();
        int[] nth = {0};
        sets.forEach((name, set) -> {
            if (nth[0]++ % parts != part - 1) return;
            Site.tune = s -> set.on(s);
            int[] d = jobs.parallelStream().mapToInt(j -> apart(ref.get(j.p.name + j.kg), blow(j.p, j.kg))).toArray();
            int worst = IntStream.range(0, d.length).reduce((a, b) -> d[a] >= d[b] ? a : b).getAsInt();
            say("  %-44s %3d of %d the same; apart %4d of %d lost (%.1f %%); worst %d of %d: %s %.0f kg", name, (int) IntStream.of(d).filter(i -> i == 0).count(), d.length, IntStream.of(d).sum(), all,
                100. * IntStream.of(d).sum() / all, d[worst], ref.get(jobs.get(worst).p.name + jobs.get(worst).kg).size(), jobs.get(worst).p.name, jobs.get(worst).kg);
        });
        Site.tune = s -> {};
    }

    static void hair() {
        say("charge up by 1 %% and its place by 5 cm: blocks that change, of the lost");
        List<String> rows = SPOTS.parallelStream().map(p -> {
            int all = 0, kg = 0, place = 0, most = 0, n = 0;
            for (double k : new double[]{1, 2, 3.5, 6, 10, 16}) {
                TreeSet<Long> t = blow(p, k);
                int a = apart(t, blow(p, k * 1.01)), b = apart(t, p.home.get().found().blow(p.x + .05, p.y, p.z, k).fall().places());
                all += t.size(); kg += a; place += b; most = Math.max(most, Math.max(a, b));
                n = p.home.get().put.size();
            }
            return String.format(Locale.ROOT, "%-20s lost in six charges %5d; by 1 %% of charge %4d (%.1f %%), by 5 cm %4d (%.1f %%); most at once %d of a house of %d", p.name, all, kg, 100. * kg / Math.max(1, all), place, 100. * place / Math.max(1, all), most, n);
        }).toList();
        rows.forEach(System.out::println);
    }

    public static void main(String[] a) {
        long t = System.nanoTime();
        if (a.length > 1) { part = a[1].charAt(0) - '0'; parts = a[1].charAt(2) - '0'; }
        switch (a[0]) {
            case "charge" -> charge(.5, 19.1, 1.2);
            case "same" -> same();
            case "solver" -> {
                Map<String, Set> m = new LinkedHashMap<>();
                m.put("exact to 1e-7 kN, not 1e-5", s -> s.exact = 1e-7);
                m.put("exact to 1e-3 kN", s -> s.exact = 1e-3);
                m.put("stages by 0.3, not 0.1", s -> s.stage = .3);
                m.put("stages by 0.03", s -> s.stage = .03);
                vary("the solver's own settings", m, new double[]{1, 5, 12});
            }
            case "numbers" -> {
                Map<String, Set> m = new LinkedHashMap<>();
                m.put("joints half as stiff", s -> s.yield *= 2);
                m.put("joints twice as stiff", s -> s.yield /= 2);
                m.put("ten times stiffer past the limit", s -> s.hard *= 10);
                m.put("ten times softer past the limit", s -> s.hard /= 10);
                m.put("net twice as wide", s -> s.net *= 2);
                m.put("net half as wide", s -> s.net /= 2);
                m.put("loose at 5 % and not at 1", s -> s.shed = .05);
                m.put("loose at 0.2 %", s -> s.shed = .002);
                m.put("joints broken at twice the way", s -> s.gives *= 2);
                m.put("joints broken at half the way", s -> s.gives /= 2);
                vary("the numbers of the law that are not strengths", m, new double[]{1, 5, 12});
            }
            case "hair" -> hair();
            default -> throw new IllegalArgumentException(a[0]);
        }
        say("%.0f s", (System.nanoTime() - t) / 1e9);
    }
}
