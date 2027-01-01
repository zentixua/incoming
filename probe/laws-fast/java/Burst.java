package ua.zentix.destruction.law;

import swift.Sweep;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * One sudden great burst among houses, on so many threads and by the clock on the wall: how late is each block that is lost, and does the order of work change the ruin?
 * Orders: "out" house after house to its end, from the place outwards; "near" the same, nearest to the player first; "time" a little of every house, whoever is most behind what the player should have seen;
 * "doubt" the same, and where nothing has given for a while the building may wait: it seldom loses anything more, and if it does it is only later.
 */
final class Burst {
    static final double TICK = .05, DOUBT = Double.parseDouble(System.getProperty("doubt", "6")), MOST = Double.parseDouble(System.getProperty("most", "2")), AFAR = Double.parseDouble(System.getProperty("afar", "20"));
    final Ward w;
    final double kg, px, pz;
    final int workers;
    final String order;
    /** The rest state of every building: "known" before (it does not hang on the burst), found "once" for equal ones when the burst comes, or for "each" as if no two were alike. */
    final String known;
    final double slice = Double.parseDouble(System.getProperty("slice", ".01"));
    final Map<Integer, Plot> plots = new ConcurrentHashMap<>();
    final ConcurrentLinkedQueue<float[]> lost = new ConcurrentLinkedQueue<>();
    final List<String> parts = Collections.synchronizedList(new ArrayList<>());
    final AtomicLong opening = new AtomicLong(), falling = new AtomicLong();
    double fields, all, nearDone;
    long start;

    Burst(Ward w, double kg, double px, double pz, int workers, String order, String known) { this.w = w; this.kg = kg; this.px = px; this.pz = pz; this.workers = workers; this.order = order; this.known = known; }

    double now() { return (System.nanoTime() - start) / 1e9; }

    private final class Job implements Comparable<Job> {
        final Ward.House h;
        final double far, out;
        Plot p;
        double key;
        Job(Ward.House h, double begins) {
            this.h = h;
            double a = Math.max(0, Math.max(h.x() - px, px - h.x() - h.wide())), b = Math.max(0, Math.max(h.z() - pz, pz - h.z() - h.deep()));
            far = Math.hypot(a, b);
            out = Math.hypot(h.x() + h.wide() / 2., h.z() + h.deep() / 2.);
            key = order.equals("out") ? out : order.equals("near") ? far : due(begins);
        }
        /** When the player should have seen it: two seconds after it happens near by, later the farther off. */
        double due(double t) { return t + (far < 64 ? 0 : AFAR + (far - 64) / 32); }
        public int compareTo(Job o) { int c = Double.compare(key, o.key); return c != 0 ? c : Integer.compare(h.id(), o.h.id()); }
    }

    void run() throws Exception {
        Sweep.Wave wave = Sweep.Wave.tnt(1.8 * kg);
        int reach = Math.min((int) (w.half * 1.42), Sweep.reach(1.8 * kg, true));
        Rest.forget();
        if (known.equals("known")) for (Ward.House h : w.houses) Rest.know(h);
        start = System.nanoTime();
        float[] arrives = Plot.arrivals(wave, reach + 64);
        Sweep f = new Sweep(w, 0, 1, 0, 1.8 * kg, reach);
        Map<Long, Float> panes = new HashMap<>();
        List<Plot.Charge> heap = List.of(new Plot.Charge(0, 0, 1, 0, f, wave, arrives, panes));
        List<Job> jobs = new ArrayList<>();
        for (Ward.House h : w.houses) jobs.add(new Job(h, Plot.at(arrives, Math.max(0, Math.hypot(h.x() + h.wide() / 2., h.z() + h.deep() / 2.) - 10))));
        PriorityBlockingQueue<Job> queue = new PriorityBlockingQueue<>();
        AtomicInteger open = new AtomicInteger(jobs.size());
        int[] level = new int[jobs.size()];
        for (int k = 0; k < level.length; k++) { Ward.House h = jobs.get(k).h; level[k] = f.levelOf(Math.min(reach, 20 + Math.max(Math.max(-h.x(), h.x() + h.wide()), Math.max(-h.z(), h.z() + h.deep())))); }
        try (Crew crew = new Crew(workers)) {
            f.threads = crew;
            // what the houses near the player need comes before all else; the rest of the field after them, if there is any
            for (int k = 0; k < f.levels(); k++) f.level(k, (x, y, z, r) -> panes.merge(Town.key(x, y, z), r, Math::min));
            f.sealed();
        }
        f.threads = null;
        fields = now();
        queue.addAll(jobs);
        Thread[] t = new Thread[workers];
        AtomicInteger nears = new AtomicInteger((int) jobs.stream().filter(j -> j.far < 64).count());
        for (int k = 0; k < workers; k++) (t[k] = new Thread(() -> {
            while (open.get() > 0) {
                Job j = queue.poll();
                if (j == null) { Thread.onSpinWait(); continue; }
                if (j.p == null) {
                    long z = System.nanoTime();
                    if (known.equals("once")) Rest.know(j.h);
                    j.p = new Plot(j.h, heap, true);
                    plots.put(j.h.id(), j.p);
                    opening.addAndGet(System.nanoTime() - z);
                } else {
                    Plot p = j.p;
                    int was = p.many;
                    double to = p.t + slice;
                    while (!p.done && (p.t < to || order.equals("out") || order.equals("near"))) p.step();
                    float at = (float) now();
                    for (int i = was; i < p.many; i++) { int b = p.lost[i]; lost.add(new float[]{p.when[i], at, (float) Math.hypot(j.h.x() + p.s.x[b] - px, j.h.z() + p.s.z[b] - pz)}); }
                }
                if (j.p.done) { open.decrementAndGet(); falling.addAndGet(j.p.ns); if (j.far < 64 && nears.decrementAndGet() == 0) nearDone = now(); continue; }
                if (!order.equals("out") && !order.equals("near")) j.key = j.due(j.p.begins + j.p.t) + (order.equals("doubt") ? Math.min(MOST, DOUBT * Math.max(0, j.p.t - j.p.last - .02)) : 0);
                queue.add(j);
            }
        })).start();
        for (Thread x : t) x.join();
        all = now();
    }

    long mark() {
        long sum = 0;
        for (int id : new TreeSet<>(plots.keySet())) { Plot p = plots.get(id); for (int i = 0; i < p.many; i++) sum = sum * 1000003 + p.lost[i] * 31L + Float.floatToIntBits(p.when[i]); }
        return sum;
    }

    static double of(List<Double> l, double q) { return l.isEmpty() ? 0 : l.get(Math.min(l.size() - 1, (int) (q * l.size()))); }

    /** The world's thread writes at ticks, for 10 ms of each: some 500 blocks (#1668: 1.5 s for 76,547), those near the player first, then the oldest. How late the near ones are then. */
    static List<Double> written(List<float[]> l, double near) {
        List<float[]> by = new ArrayList<>(l);
        by.sort(Comparator.comparingDouble(b -> b[1]));
        Comparator<float[]> first = Comparator.<float[]>comparingInt(b -> b[2] < near ? 0 : 1).thenComparingDouble(b -> b[0]);
        PriorityQueue<float[]> wait = new PriorityQueue<>(first);
        List<Double> late = new ArrayList<>();
        int k = 0;
        for (int tick = 1; k < by.size() || !wait.isEmpty(); tick++) {
            double now = tick * TICK;
            while (k < by.size() && by.get(k)[1] <= now) wait.add(by.get(k++));
            for (int i = 0; i < 500 && !wait.isEmpty(); i++) { float[] b = wait.poll(); if (b[2] < near) late.add(now - b[0]); }
        }
        Collections.sort(late);
        return late;
    }

    String say() {
        List<Double> near = new ArrayList<>(), far = new ArrayList<>();
        // the world's thread writes at ticks, nearest and oldest first, so many a tick
        List<float[]> l = new ArrayList<>(lost);
        for (float[] b : l) (b[2] < 64 ? near : far).add(b[1] - (double) b[0]);
        Collections.sort(near); Collections.sort(far);
        List<Double> written = written(l, 64);
        long late = near.stream().filter(x -> x > 2).count();
        long seen = w.houses.stream().filter(h -> plots.get(h.id()).distance(px, pz) < 64).count();
        return String.format(Locale.ROOT, "%-5s %d threads: fields ready %.2f s; within 64 m of the player %d houses, %d blocks: late by %.2f s in the middle, %.2f for nine in ten, %.2f for 99 in 100, %.2f at most; %.0f %% are over 2 s; written by the world's thread, 500 a tick: %.2f, %.2f, %.2f; farther off %d blocks: %.1f, %.1f, %.1f; near ones at rest %.1f s, all %.1f s; threads: opening %.1f s, falling %.1f; ruin %016x",
            order, workers, fields, seen, near.size(), of(near, .5), of(near, .9), of(near, .99), of(near, 1), near.isEmpty() ? 0 : 100. * late / near.size(), of(written, .5), of(written, .9), of(written, 1), far.size(), of(far, .5), of(far, .9), of(far, 1), nearDone, all, opening.get() / 1e9, falling.get() / 1e9, mark());
    }

    /** kg, player's x and z, threads, known|once|each, orders... */
    public static void main(String[] a) throws Exception {
        Solid.strength = Double.parseDouble(System.getProperty("strength", ".4"));
        // -Dcold: as after a start, when the compiler has done nothing yet
        long warm = System.nanoTime();
        if (!Boolean.getBoolean("cold")) {
        Ward small = new Ward(70, 24, 14, 2, 319);
        for (int k = 0; k < 2; k++) new Burst(small, 1000, 40, 0, 4, "time", "once").run();
        // the fields of a great burst too, or the first after a start would be half a second later than any other
        { Burst b = new Burst(new Ward(110, 24, 14, 3, 319), 20000, 60, 0, Integer.parseInt(a[3]), "time", "known"); b.run(); }
        }
        System.out.printf(Locale.ROOT, "compiled ahead for %.1f s; ", (System.nanoTime() - warm) / 1e9);
        Ward w = new Ward(Integer.getInteger("half", 200), Integer.getInteger("pitch", 24), 14, Integer.getInteger("seed", 1), 319);
        System.out.printf("%s kg, player at %s %s, %d houses, rest states %s%n", a[0], a[1], a[2], w.houses.size(), a[4]);
        for (int k = 5; k < a.length; k++) { Burst b = new Burst(w, Double.parseDouble(a[0]), Double.parseDouble(a[1]), Double.parseDouble(a[2]), Integer.parseInt(a[3]), a[k], a[4]); b.run(); System.out.println(b.say()); }
    }
}
