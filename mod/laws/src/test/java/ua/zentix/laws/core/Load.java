package ua.zentix.laws.core;


import java.util.*;

/** What the account costs beside the laws it serves: n events at once. Args: n, workers. Everything is handed over with the first event, as land in memory is. */
final class Load {
    private static long used() { for (int k = 0; k < 3; k++) System.gc(); Runtime r = Runtime.getRuntime(); return r.totalMemory() - r.freeMemory(); }

    public static void main(String[] a) throws Exception {
        int n = Integer.parseInt(a[0]), workers = Integer.parseInt(a[1]);
        Scene s = Scene.many(n);
        for (int warm = 0; warm < 3; warm++) run(Scene.many(Math.min(n, 60)), workers, -1);
        long[] r = run(s, workers, -1);
        System.out.printf(Locale.ROOT, "%d events, %d workers: laws %.0f ms of threads; the account %.0f ms of threads, %.1f %% of them (%d steps, %d in vain, %d looks); the world's thread for us in a tick: middle %.2f ms, longest %.1f, all %.0f; done at tick %d%n",
            n, workers, r[0] / 1e6, r[1] / 1e6, 100. * r[1] / (r[0] + r[1]), r[2], r[3], r[4], r[5] / 1e6, r[6] / 1e6, r[7] / 1e6, r[8]);
        long[] m = run(s, workers, 12);
        System.out.printf(Locale.ROOT, "  in the middle of it, tick 12: %.1f MB held by the account (%.1f KB an event); the record %.2f MB, the log since the start %.2f MB; writing the record %.0f ms; after a kill there read and played again in %.0f ms%n", m[0] / 1e6, m[0] / 1e3 / n, m[1] / 1e6, m[2] / 1e6, m[3] / 1e6, m[4] / 1e6);
    }

    /** @param stop the tick at which to look at memory and disk; below nought: to the end, for time */
    private static long[] run(Scene s, int workers, int stop) throws Exception {
        Watched l = new Watched(q -> { }, q -> { });
        Engine e = new Engine(l);
        Game g = new Game(s, new Game.Ways(1, 0, 0, 0, 0, 1 << 30, true), l, e, new Drive());
        if (stop >= 0) {
            while (e.world() < stop) { g.tick(); do { while (e.work()) { } } while (g.serve()); }
            long z = System.nanoTime(), log = g.journal.logged;
            g.drive.flush();
            g.journal.record();
            long wrote = System.nanoTime() - z, record = g.journal.recorded;
            // once more without a record, by the log alone, as if the power went now
            long with = used();
            g.journal = null; g.engine = e = null;
            long without = used();
            return new long[]{with - without, record, log, wrote, replay(s, workers, stop)};
        }
        List<Long> ticks = new ArrayList<>();
        long worst = 0, at = 0;
        Thread[] t = new Thread[workers];
        boolean[] over = {false};
        Engine f = e;
        for (int k = 0; k < workers; k++) { t[k] = new Thread(() -> { try { while (!over[0]) if (!f.work()) f.rest(1); } catch (InterruptedException x) { Thread.currentThread().interrupt(); } }); t[k].start(); }
        while (!g.over()) { long h = e.heldWorld, w = g.writes; g.tick(); long v = e.heldWorld - h + g.writes - w; ticks.add(v); if (v > worst) { worst = v; at = e.world(); } Thread.sleep(2); }
        over[0] = true;
        for (Thread x : t) x.join();
        if (ticks.size() > 1 && worst > 20_000_000) System.out.printf(Locale.ROOT, "  the longest for us was tick %d, %.0f ms%n", at, worst / 1e6);
        List<Long> sorted = ticks.stream().filter(v -> v > 20_000).sorted().toList();
        return new long[]{l.nanos.get(), e.held, e.steps, e.vain, e.looks, sorted.get(sorted.size() / 2), sorted.getLast(), ticks.stream().mapToLong(v -> v).sum(), e.world()};
    }

    private static long replay(Scene s, int workers, int stop) throws Exception {
        Laws l = Scene.laws();
        Engine e = new Engine(l);
        Game g = new Game(s, new Game.Ways(1, 0, 0, 0, 0, 1 << 30, true), l, e, new Drive());
        while (e.world() < stop) { g.tick(); do { while (e.work()) { } } while (g.serve()); }
        g.drive.flush();
        long z = System.nanoTime();
        Engine again = new Engine(Scene.laws());
        Journal j = new Journal(g.drive, l, again);
        Thread[] t = new Thread[workers];
        for (int k = 0; k < workers; k++) { t[k] = new Thread(() -> { while (again.work()) { } }); t[k].start(); }
        for (Thread x : t) x.join();
        return System.nanoTime() - z;
    }
}
