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

    /** Solves that did not arrive, in all runs of a trial: must stay 0. */
    static final java.util.concurrent.atomic.AtomicInteger STUCK = new java.util.concurrent.atomic.AtomicInteger();

    static TreeSet<Long> blow(Spot p, double kg) {
        Site s = p.home.get().found().blow(p.x, p.y, p.z, kg).fall();
        STUCK.addAndGet(s.s.stuck);
        return s.places();
    }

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
                TreeSet<Long> got = s.found().blow(c[0] + .5, p.y, c[1] + .5, kg).fall().places();
                STUCK.addAndGet(s.s.stuck);
                TreeSet<Long> want = new TreeSet<>();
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

    /** The proof by numbers: what cannot be borne, with what was taken, as blocks go one handful after another at random. */
    static void value() {
        SPOTS.parallelStream().filter(p -> !p.name.contains(",")).map(p -> {
            Site s = p.home.get().found();
            Random r = new Random(11);
            double gone = 0, was = s.s.unborne(), least = 1e9, most = 0;
            int steps = 0;
            for (int left = s.s.n; left > s.s.n / 5; steps++) {
                for (int q = 0; q < Math.max(1, s.s.n / 25); q++) { int i = r.nextInt(s.s.n); if (s.s.here[i]) { s.s.here[i] = false; gone += s.s.whole(i); left--; } }
                // what hangs on nothing has no joint to be worked by: all of it is not borne
                double adrift = 0;
                List<Integer> a = s.s.adrift();
                for (int i : a) { s.s.here[i] = false; adrift += s.s.whole(i); }
                s.s.solve(true);
                double now = s.s.unborne() + gone + adrift;
                for (int i : a) s.s.here[i] = true;
                least = Math.min(least, now - was);
                most = Math.max(most, now - was);
                was = now;
            }
            return String.format(Locale.ROOT, "%-12s %d steps; the least growth of what is not borne %.4f kN m, the greatest %.1f", p.name, steps, least, most);
        }).forEachOrdered(System.out::println);
    }

    /** Losses at random in every building: asked only as far as felt against the whole; and a greater loss, the smaller one in it, against the smaller. */
    static void near() {
        Map<String, Supplier<Site>> homes = new LinkedHashMap<>();
        for (Spot p : SPOTS) if (!p.name.contains(",")) homes.put(p.name, p.home);
        homes.put("five storeys on posts", Homes::posts);
        homes.put("bridge", Homes::bridge);
        homes.put("stair", Homes::stair);
        homes.put("barn", () -> Homes.barn(true));
        say("building; of 16 random losses, each then doubled in size: verdicts apart from the whole solve; blocks worked against all; lost by the smaller and the greater; blocks the smaller took and the greater left");
        homes.entrySet().parallelStream().map(e -> {
            int wrong = 0, blocks = 0, small = 0, great = 0, back = 0, backs = 0, lessened = 0;
            double worked = 0, msNear = 0, msAll = 0;
            Site base = e.getValue().get();
            List<Long> keys = new ArrayList<>(new TreeSet<>(base.put.keySet()));
            Random r = new Random(e.getKey().hashCode());
            for (int k = 0; k < 16; k++) {
                long at = keys.get(r.nextInt(keys.size()));
                int x = Site.kx(at), y = Site.ky(at) / (1 + r.nextInt(4)), z = Site.kz(at), h = 1 + r.nextInt(3);
                Site[] q = new Site[4];
                for (int w = 0; w < 4; w++) {
                    final boolean whole = w % 2 == 1;
                    q[w] = e.getValue().get().found();
                    q[w].s.felt = whole ? 0 : .25;
                    int g = w < 2 ? h : 2 * h;
                    q[w].take(x - g / 2, y, z - g / 2, x - g / 2 + g - 1, y + g - 1, z - g / 2 + g - 1).fall();
                }
                for (int w = 0; w < 4; w += 2) {
                    int d = apart(q[w].places(), q[w + 1].places());
                    if (d > 0) wrong++;
                    blocks += d;
                    worked += q[w].s.worked / (double) q[w].s.n;
                    msNear += q[w].msFall;
                    msAll += q[w + 1].msFall;
                }
                for (Site s : q) STUCK.addAndGet(s.s.stuck);
                small += q[1].lost();
                great += q[3].lost();
                TreeSet<Long> left = q[1].places();
                left.removeAll(q[3].places());
                for (int i : q[3].taken) left.remove(Site.key(q[3].s.x[i], q[3].s.y[i], q[3].s.z[i]));
                back += left.size();
                if (!left.isEmpty()) backs++;
                if (q[3].lost() + q[3].taken.size() < .9 * (q[1].lost() + q[1].taken.size())) lessened++;
            }
            return String.format(Locale.ROOT, "%-22s %2d of 32 apart, %3d blocks; worked %3.0f %%, %5.0f ms for %5.0f; lost %5d and %5d; %d blocks in %d cases; less by over a tenth: %d", e.getKey(), wrong, blocks, worked / .32, msNear / 32, msAll / 32, small, great, back, backs, lessened);
        }).forEachOrdered(System.out::println);
    }

    /** Ever more of the lowest three courses taken, from one side and at random, each time from the building as found. */
    static void cuts(String which) {
        Map<String, Supplier<Site>> homes = new LinkedHashMap<>();
        for (Spot p : SPOTS) if (!p.name.contains(",")) homes.put(p.name, p.home);
        homes.put("five storeys on posts", Homes::posts);
        homes.keySet().removeIf(k -> !k.matches(which.equals(".") ? ".*" : which));
        say("at %.2f of the strength: gone with what was taken, in %% of the building, as the cut grows by tenths of the foot; blocks a smaller cut brought down and a greater left standing, in how many steps; deepest drop", Site.strength);
        homes.entrySet().parallelStream().flatMap(e -> java.util.stream.Stream.of("from a side", "at random").map(way -> {
            Site base = e.getValue().get();
            List<Long> foot = new ArrayList<>(new TreeSet<>(base.put.keySet()));
            foot.removeIf(k -> Site.ky(k) > 2);
            if (way.equals("at random")) java.util.Collections.shuffle(foot, new Random(5));
            StringBuilder b = new StringBuilder(String.format("%-22s %-12s", e.getKey(), way));
            TreeSet<Long> before = new TreeSet<>();
            int back = 0, steps = 0, top = 0;
            double drop = 0, msStands = 0, msFalls = 0;
            int stuck = 0;
            for (int t = 1; t <= 10; t++) {
                Site s = e.getValue().get().found();
                TreeSet<Long> gone = new TreeSet<>();
                for (long k : foot.subList(0, foot.size() * t / 10)) { s.take(Site.kx(k), Site.ky(k), Site.kz(k), Site.kx(k), Site.ky(k), Site.kz(k)); gone.add(k); }
                s.fall();
                if (s.fell.size() > 0) msFalls = Math.max(msFalls, s.msFall); else msStands = Math.max(msStands, s.msFall);
                stuck += s.s.stuck;
                STUCK.addAndGet(s.s.stuck);
                gone.addAll(s.places());
                before.removeAll(gone);
                if (!before.isEmpty()) { back += before.size(); steps++; }
                before = gone;
                top = Math.max(top, gone.size());
                drop = Math.max(drop, 1 - gone.size() / (double) top);
                b.append(String.format("%4.0f", 100. * gone.size() / s.size()));
            }
            return b + String.format(Locale.ROOT, "   %4d in %d, %.1f %%; longest ms: stands %.0f, falls %.0f; stuck %d", back, steps, 100 * drop, msStands, msFalls, stuck);
        })).forEachOrdered(System.out::println);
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
        Site.strength = Double.parseDouble(System.getProperty("strength", "1"));
        say("at %.2f of the strength", Site.strength);
        if (a.length > 1 && a[1].contains("/")) { part = a[1].charAt(0) - '0'; parts = a[1].charAt(2) - '0'; }
        switch (a[0]) {
            case "charge" -> charge(.5, 19.1, 1.2);
            case "same" -> same();
            case "solver" -> {
                Map<String, Set> m = new LinkedHashMap<>();
                m.put("exact to 1e-7 kN, not 1e-5", s -> s.exact = 1e-7);
                m.put("exact to 1e-3 kN", s -> s.exact = 1e-3);
                m.put("the first step as soft as it goes", s -> s.gentle = 0);
                m.put("the first step at a thirtieth", s -> s.gentle = .03);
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
                m.put("rubble bears twice as much", s -> s.bits *= 2);
                m.put("rubble weighs nothing", s -> s.weighs = false);
                m.put("joints broken at twice the way", s -> s.gives *= 2);
                m.put("joints broken at half the way", s -> s.gives /= 2);
                vary("the numbers of the law that are not strengths", m, new double[]{1, 5, 12});
            }
            case "hair" -> hair();
            case "near" -> near();
            case "value" -> value();
            case "cuts" -> { part = parts = 1; cuts(a.length > 1 ? a[1] : "."); }
            default -> throw new IllegalArgumentException(a[0]);
        }
        say("%d solves did not arrive; %.0f s", STUCK.get(), (System.nanoTime() - t) / 1e9);
    }
}
