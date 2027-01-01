package ua.zentix.destruction.law;

import swift.Sweep;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * A burst that is said ahead: so many seconds of fuse, in which everything is worked on copies as if it had come, the houses nearest to the player first. One second before the burst players take blocks out of some houses.
 * Then the front is worked again; an answer whose inputs (blocks, loads, panes) are still the same stands, the others are worked anew. The end has to be that of a burst over the changed town that nobody announced.
 */
final class Ahead {
    /** kg, player's x and z, threads, houses somebody changes, seconds of fuse... (0: not announced). */
    public static void main(String[] a) throws Exception {
        Solid.strength = .4;
        double kg = Double.parseDouble(a[0]), px = Double.parseDouble(a[1]), pz = Double.parseDouble(a[2]);
        int threads = Integer.parseInt(a[3]), edits = Integer.parseInt(a[4]);
        run(1000, 40, 0, 4, 2, 1);
        run(20000, 40, 0, threads, 2, 0);
        for (int k = 5; k < a.length; k++) System.out.println(run(kg, px, pz, threads, edits, Double.parseDouble(a[k])));
    }

    static final class Job implements Comparable<Job> { Ward.House h; double far, key; Plot p; boolean stale; public int compareTo(Job o) { int c = Double.compare(key, o.key); return c != 0 ? c : Integer.compare(h.id(), o.h.id()); } }

    static String run(double kg, double px, double pz, int threads, int edits, double fuse) throws Exception {
        Ward w = new Ward(200, 24, 14, 1, 319);
        Rest.forget();
        for (Ward.House h : w.houses) Rest.know(h);
        Sweep.Wave wave = Sweep.Wave.tnt(1.8 * kg);
        int reach = Math.min(284, Sweep.reach(1.8 * kg, true));
        float[] arrives = Plot.arrivals(wave, reach + 64);
        long start = System.nanoTime() + (long) (fuse * 1e9);
        List<Job> jobs = new ArrayList<>();
        for (Ward.House h : w.houses) { Job j = new Job(); j.h = h; j.far = Math.hypot(Math.max(0, Math.max(h.x() - px, px - h.x() - h.wide())), Math.max(0, Math.max(h.z() - pz, pz - h.z() - h.deep()))); jobs.add(j); }
        int ready = 0, kept = 0, anew = 0;
        double again = 0;
        long shown = 0;
        Map<Integer, List<float[]>> lost = new ConcurrentHashMap<>();
        if (fuse > 0) {
            List<Plot.Charge> c = front(w, wave, reach, arrives, threads);
            work(jobs, c, threads, start, fuse > 1 ? -1 : 0, lost);
            long left = start - 1_000_000_000L - System.nanoTime();
            if (fuse > 1 && left > 0) Thread.sleep(left / 1_000_000);
            ready = (int) jobs.stream().filter(j -> j.p != null && j.p.done).count();
        }
        // a second before it goes off: blocks taken out of walls, near the player and far from them
        Random r = new Random(5);
        List<Job> order = new ArrayList<>(jobs);
        order.sort(Comparator.comparingDouble(j -> j.far));
        for (int k = 0; k < edits; k++) { Job j = order.get(k % 2 == 0 ? r.nextInt(20) : r.nextInt(order.size())); if (j.h.kind() >= 1000) continue; List<Integer> low = new ArrayList<>(); for (int i = 0; i < j.h.at().size(); i++) { int[] b = j.h.at().get(i); if (b[1] == 1 && (b[0] == 0 || b[2] == 0)) low.add(i); } j.h = w.mined(j.h.id(), low.get(r.nextInt(low.size()))); j.stale = true; }
        double t0 = (System.nanoTime() - start) / 1e9;
        List<Plot.Charge> c = front(w, wave, reach, arrives, threads);
        if (fuse > 0) {
            AtomicInteger next = new AtomicInteger(), k1 = new AtomicInteger(), k2 = new AtomicInteger();
            all(threads, () -> { for (int i; (i = next.getAndIncrement()) < jobs.size(); ) { Job j = jobs.get(i); if (j.p == null) continue; Plot p = new Plot(j.h, c, true); if (p.same(j.p)) k1.incrementAndGet(); else { k2.incrementAndGet(); j.p = p; lost.remove(j.h.id()); } } });
            kept = k1.get();
            anew = k2.get();
            again = (System.nanoTime() - start) / 1e9 - t0;
        }
        double near = work(jobs, c, threads, start, Double.MAX_VALUE, lost), all = (System.nanoTime() - start) / 1e9;
        List<Double> n = new ArrayList<>(), f = new ArrayList<>();
        for (List<float[]> l : lost.values()) for (float[] b : l) (b[2] < 64 ? n : f).add(Math.max(0, b[1] - (double) b[0]));
        Collections.sort(n); Collections.sort(f);
        long sum = 0;
        for (Job j : jobs) for (int i = 0; i < j.p.many; i++) sum = sum * 1000003 + j.p.lost[i] * 31L + Float.floatToIntBits(j.p.when[i]);
        return String.format(Locale.ROOT, "fuse %3.0f s, %d threads: %d of %d houses ready; after %d changes %d answers stand, %d are worked anew (looked through in %.2f s); near the player late by %.2f s in the middle, %.2f for nine in ten, %.2f at most; farther off %.2f, %.2f, %.2f; all done %.1f s after the burst; ruin %016x",
            fuse, threads, ready, jobs.size(), edits, kept, anew, again, Burst.of(n, .5), Burst.of(n, .9), Burst.of(n, 1), Burst.of(f, .5), Burst.of(f, .9), Burst.of(f, 1), Math.max(0, all), sum);
    }

    static List<Plot.Charge> front(Ward w, Sweep.Wave wave, int reach, float[] arrives, int threads) {
        Sweep f = new Sweep(w, 0, 1, 0, wave, reach);
        Map<Long, Float> panes = new HashMap<>();
        try (Crew crew = new Crew(threads)) { f.threads = crew; f.field((x, y, z, r) -> panes.merge(Town.key(x, y, z), r, Math::min)); }
        f.threads = null;
        return List.of(new Plot.Charge(0, 0, 1, 0, f, wave, arrives, panes));
    }

    static void all(int threads, Runnable r) throws InterruptedException { Thread[] t = new Thread[threads]; for (int k = 0; k < threads; k++) (t[k] = new Thread(r)).start(); for (Thread x : t) x.join(); }

    /** Until all are done, or so many seconds from the burst. @return when the last near the player was */
    static double work(List<Job> jobs, List<Plot.Charge> c, int threads, long start, double until, Map<Integer, List<float[]>> lost) throws InterruptedException {
        PriorityBlockingQueue<Job> queue = new PriorityBlockingQueue<>();
        AtomicInteger open = new AtomicInteger();
        for (Job j : jobs) if (j.p == null || !j.p.done) { j.key = key(j); queue.add(j); open.incrementAndGet(); }
        double[] near = new double[1];
        all(threads, () -> {
            while (open.get() > 0 && (System.nanoTime() - start) / 1e9 < until) {
                Job j = queue.poll();
                if (j == null) { Thread.onSpinWait(); continue; }
                if (j.p == null) j.p = new Plot(j.h, c, true);
                else {
                    Plot p = j.p;
                    int was = p.many;
                    double to = p.t + .01;
                    while (!p.done && p.t < to) p.step();
                    float now = (float) ((System.nanoTime() - start) / 1e9);
                    if (p.many > was) { List<float[]> l = lost.computeIfAbsent(j.h.id(), k -> new ArrayList<>()); for (int i = was; i < p.many; i++) { int b = p.lost[i]; l.add(new float[]{p.when[i], now, (float) Math.hypot(j.h.x() + p.s.x[b] - 0, 0)}); l.getLast()[2] = (float) j.far; } }
                }
                if (j.p.done) { open.decrementAndGet(); continue; }
                j.key = key(j);
                queue.add(j);
            }
        });
        return near[0];
    }

    private static double key(Job j) { Plot p = j.p; return (j.far < 64 ? 0 : 20 + (j.far - 64) / 32) + (p == null ? j.far / 340 : p.begins + p.t + Math.min(2, 6 * Math.max(0, p.t - p.last - .02))); }
}
