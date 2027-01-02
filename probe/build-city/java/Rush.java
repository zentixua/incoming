package ua.zentix.destruction.law;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * A city of 2 x 2 km under one nuclear burst on the ground, against the clock: fields of the front, every house by {@link Blow}, then the writing by the world's thread.
 * kt, psi at the player (who stands in the middle), workers, order (player | wave | list), [pitch], [half the city's side, m], [how far to the side of the middle the player stands, m]. What is said ahead is the same run begun earlier, so each warning is read off one run.
 */
final class Rush {
    static final double NEAR = 64;
    record Done(City.House h, double due, double at, double took, int lost, boolean near) {}

    public static void main(String[] a) throws Exception {
        double kt = Double.parseDouble(a[0]), psi = Double.parseDouble(a[1]);
        int threads = Integer.parseInt(a[2]), pitch = a.length > 4 ? Integer.parseInt(a[4]) : 20;
        long z = System.nanoTime();
        int half = a.length > 5 ? Integer.parseInt(a[5]) : 1000;
        City c = City.drawn(half, pitch, 1);
        long blocks = c.houses.stream().mapToLong(h -> h.at()[0].length).sum();
        System.out.printf(Locale.ROOT, "%s: %d houses, %d of nine storeys, %.1f million blocks (drawn in %.0f s)%n", String.join(" ", a), c.houses.size(), c.houses.stream().filter(h -> h.high() > 30).count(), blocks / 1e6, (System.nanoTime() - z) / 1e9);
        double pz = a.length > 6 ? Double.parseDouble(a[6]) : 0;
        Nuke w = new Nuke(kt, 0);
        int ox = -(int) Math.round(Nuke.range(psi, 0, kt));
        warm(c, w, ox, threads, half);
        System.gc();
        long before = used();
        long start = System.nanoTime();
        City.Front f = new City.Front(c, ox, 1, 0, w, (int) Math.ceil(Math.hypot(half - ox, half)));
        try (Crew crew = new Crew(threads)) { f.sweep.threads = crew; f.sweep.field(f::note); }
        f.sweep.threads = null;
        double fields = (System.nanoTime() - start) / 1e9;
        List<City.House> l = new ArrayList<>(c.houses);
        Comparator<City.House> wave = Comparator.comparingDouble(h -> h.near(ox, 0));
        if (!a[3].equals("list")) l.sort(a[3].equals("player") ? Comparator.<City.House, Boolean>comparing(h -> h.near(0, pz) >= NEAR).thenComparing(wave) : wave);
        AtomicInteger next = new AtomicInteger();
        AtomicLongArray spent = new AtomicLongArray(4);
        Done[] done = new Done[l.size()];
        int[][] lost = new int[l.size()][];
        Thread[] t = new Thread[threads];
        ConcurrentLinkedQueue<Throwable> bad = new ConcurrentLinkedQueue<>();
        for (int k = 0; k < threads; k++) (t[k] = new Thread(() -> {
            try {
                for (int i; (i = next.getAndIncrement()) < l.size(); ) {
                    City.House h = l.get(i);
                    long y = System.nanoTime();
                    Blow b = Blow.of(f, w, ox, 1, 0, h, c.from(h));
                    long e = System.nanoTime();
                    spent.addAndGet(0, b.box); spent.addAndGet(1, b.walls); spent.addAndGet(2, b.rest); spent.addAndGet(3, b.fall);
                    lost[h.id()] = b.lost;
                    done[i] = new Done(h, w.arrives(h.near(ox, 0)), (e - start) / 1e9, (e - y) / 1e9, b.lost.length, h.near(0, pz) < NEAR);
                }
            } catch (Throwable e) { bad.add(e); }
        })).start();
        for (Thread q : t) q.join();
        if (!bad.isEmpty()) throw new IllegalStateException(bad.peek());
        double all = (System.nanoTime() - start) / 1e9;
        long after = used(), ruin = 0, gone = 0;
        for (int[] q : lost) { ruin = ruin * 1000003 + Arrays.hashCode(q); gone += q.length; }
        double work = Arrays.stream(done).mapToDouble(Done::took).sum();
        System.out.printf(Locale.ROOT, "fields %.2f s (%.0f MB kept); houses %.0f s of threads: box %.0f, walls %.0f, rest %.0f, fall %.0f; a house %.0f ms, the dearest %.0f; %d blocks gone; all worked in %.1f s; memory %.0f MB over the land; ruin %016x%n",
            fields, f.sweep.bytes() / 1e6, work, spent.get(0) / 1e9, spent.get(1) / 1e9, spent.get(2) / 1e9, spent.get(3) / 1e9, 1000 * work / l.size(), 1000 * Arrays.stream(done).mapToDouble(Done::took).max().orElse(0), gone, all, (after - before) / 1e6, ruin);
        Map<String, double[]> kinds = new TreeMap<>();
        for (Done d : done) { double[] v = kinds.computeIfAbsent(d.h.kind().name(), q -> new double[4]); v[0]++; v[1] += d.took; v[2] += d.lost; v[3] += d.h.at()[0].length; }
        kinds.forEach((k, v) -> System.out.printf(Locale.ROOT, "   %-24s %5.0f: %4.0f ms each, %3.0f %% gone%n", k, v[0], 1000 * v[1] / v[0], 100 * v[2] / v[3]));
        double[] own = model(done, fields, threads);
        System.out.printf(Locale.ROOT, "model at %d workers: all in %.1f s (run %.1f)%n", threads, Arrays.stream(own).max().orElse(0), all);
        for (int cores : new int[]{threads, 11}) {
            double[] at = cores == threads ? Arrays.stream(done).mapToDouble(Done::at).toArray() : model(done, fields, 11);
            for (double speed : new double[]{1, .6}) for (double us : new double[]{20, 8}) for (double warn : new double[]{0, 30, 90, 180}) {
                if (warn > 30 && us == 8 || warn > 90 && cores == 11) continue;
                System.out.println(written(done, at, cores + (cores == threads ? " workers" : " workers (reckoned)"), warn, speed, us));
            }
        }
    }

    /** The compiler has done its work before the clock starts: some houses of every kind. */
    static void warm(City c, Nuke w, int ox, int threads, int half) throws Exception {
        City s = new City(150);
        City.Kind[] k = City.kinds();
        for (int i = 0; i < 24; i++) s.put(k[i % k.length], -120 + 40 * (i % 6), -120 + 50 * (i / 6));
        City.Front f = new City.Front(s, -900, 1, 0, new Nuke(15, 0), 1100);
        for (int i = 0; i < 6; i++) { City.Front g = new City.Front(c, ox, 1, 0, w, (int) Math.ceil(Math.hypot(half - ox, half))); try (Crew crew = new Crew(threads)) { g.sweep.threads = crew; g.sweep.field(g::note); } }
        f.sweep.field(f::note);
        long until = System.nanoTime() + 12_000_000_000L;
        Thread[] t = new Thread[threads];
        for (int i = 0; i < threads; i++) (t[i] = new Thread(() -> { while (System.nanoTime() < until) for (City.House h : s.houses) Blow.of(f, new Nuke(15, 0), -900, 1, 0, h, s.from(h)); })).start();
        for (Thread q : t) q.join();
    }
    private static long used() { System.gc(); Runtime r = Runtime.getRuntime(); return r.totalMemory() - r.freeMemory(); }

    /** The same tasks in the same order handed to so many workers, the fields at the price they had. */
    static double[] model(Done[] d, double fields, int workers) {
        PriorityQueue<Double> free = new PriorityQueue<>();
        for (int k = 0; k < workers; k++) free.add(fields);
        double[] at = new double[d.length];
        for (int i = 0; i < d.length; i++) free.add(at[i] = free.poll() + d[i].took);
        return at;
    }

    /** What is ready is written when the front is there, 10 ms of each tick, a house's chunk at a time, near the player first and then by the wave. */
    static String written(Done[] d, double[] at, String who, double warn, double speed, double us) {
        record Part(int of, double due, double ready, boolean near, double cost) {}
        List<Part> l = new ArrayList<>();
        for (int i = 0; i < d.length; i++) {
            if (d[i].lost == 0) continue;
            double due = d[i].due / speed, ready = Math.max(due, at[i] - warn);
            for (int left = d[i].lost; left > 0; left -= 600) l.add(new Part(i, due, ready, d[i].near, Math.min(600, left) * us / 1e6));
        }
        l.sort(Comparator.comparingDouble(Part::ready));
        PriorityQueue<Part> q = new PriorityQueue<>(Comparator.<Part, Boolean>comparing(p -> !p.near).thenComparingDouble(Part::due).thenComparingInt(Part::of));
        List<Double> near = new ArrayList<>(), far = new ArrayList<>();
        double last = 0, longest = 0;
        for (int tick = 0, k = 0; k < l.size() || !q.isEmpty(); tick++) {
            double now = tick * .05, used = 0;
            while (k < l.size() && l.get(k).ready <= now) q.add(l.get(k++));
            while (!q.isEmpty() && used < .010) { Part p = q.poll(); used += p.cost; (p.near ? near : far).add(now + used - p.due); last = now + used; }
            longest = Math.max(longest, used);
        }
        Collections.sort(near); Collections.sort(far);
        return String.format(Locale.ROOT, "%-24s (%d blocks near) said %3.0f s ahead, wave x%.1f, %2.0f us a block: near %.2f s behind in the middle, %.2f the last; the rest %.1f, %.1f; all written after %.0f s; longest in a tick %.0f ms", who, Arrays.stream(d).filter(Done::near).mapToInt(Done::lost).sum(), warn, speed, us, Burst.of(near, .5), Burst.of(near, 1), Burst.of(far, .5), Burst.of(far, 1), last, 1000 * longest);
    }
}
