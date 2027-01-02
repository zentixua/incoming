package ua.zentix.laws.trial;

import ua.zentix.laws.core.*;
import ua.zentix.laws.here.*;

import java.util.*;
import java.util.concurrent.*;

/** Ways of running a scene to its end, and what came out. */
final class Runs {
    private Runs() {}

    /** All that has to be the same. */
    record End(String land, TreeMap<String, String> history, String books, long off, int lost, int twice, String count) {
        /** What is different, by the smallest thing that is; null: nothing. */
        String against(End o) {
            if (!history.equals(o.history)) for (String k : both(history, o.history)) if (!Objects.equals(history.get(k), o.history.get(k))) return "first at tick " + k + ": " + history.get(k) + ", plain " + o.history.get(k);
            if (!land.equals(o.land)) return "other blocks at the end";
            return books.equals(o.books) ? null : "other sums: " + books + " | " + o.books;
        }
        private static List<String> both(Map<String, String> a, Map<String, String> b) { Set<String> s = new HashSet<>(a.keySet()); s.addAll(b.keySet()); List<String> l = new ArrayList<>(s); l.sort(Comparator.<String>comparingInt(k -> Integer.parseInt(k.substring(0, k.indexOf(' ')))).thenComparing(k -> k)); return l; }
        boolean whole() { return count == null && off == 0 && lost == 0 && twice == 0; }
    }
    static End end(Game g) { g.audit(); int[] c = g.chests(); return new End(g.end(), g.history, g.engine.books.toString(), g.off, c[0], c[1], g.count()); }

    /** One thread, tick after tick, nobody waits for anything: what every other way is held against. */
    static Game plain(Scene s) {
        Game g = new Game(s, Game.Ways.PLAIN, new Here(), new Engine(new Here(), Wait.Rule.NONE), new Drive());
        while (!g.over()) {
            g.tick();
            do { while (g.engine.work()) { } } while (g.serve());
            g.write();
        }
        return g;
    }

    /** Changes of the game's that would meet something the event had changed before are another trial's: what is then in a player's hands hangs on when it was written. */
    static Game settle(Scene s) {
        while (true) {
            Game g = plain(s);
            Map<Long, Long> first = new HashMap<>();
            for (String k : g.history.keySet()) { String[] p = k.split(" "); first.merge(At.of(Integer.parseInt(p[1]) + s.dx, Integer.parseInt(p[2]), Integer.parseInt(p[3]) + s.dz), Long.parseLong(p[0]), Math::min); }
            if (!s.changes.removeIf(c -> first.getOrDefault(c.at(), Long.MAX_VALUE) <= c.tick())) return g;
        }
    }

    /** One thread that does now this and now that by a seed, so that it can be run again. */
    static void mixed(Game g, Random r, int most) {
        for (int k = new int[]{0, 30, 90, 320}[r.nextInt(4)]; k > 0; k--) g.tick();
        while (!g.over()) {
            g.tick();
            for (int k = r.nextInt(most + 1); k > 0 && g.engine.work(); k--) { }
        }
    }

    /** One thread that keeps up with the world but for a few ticks now and then. */
    static void keeping(Game g, Random r) {
        while (!g.over()) {
            g.tick();
            if (r.nextInt(5) > 2) while (g.engine.work()) { }
        }
    }

    /** Workers of their own beside the world's thread, whose tick takes so many microseconds. */
    static void threads(Game g, int threads, long tick) throws Exception {
        boolean[] over = {false};
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<?>> f = new ArrayList<>();
            for (int k = 0; k < threads; k++) f.add(pool.submit(() -> { try { while (!over[0]) if (!g.engine.work()) g.engine.rest(1); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } catch (Throwable e) { e.printStackTrace(); throw e; } return null; }));
            long next = System.nanoTime();
            try { while (!g.over()) {
                for (Future<?> x : f) if (x.isDone()) x.get();
                g.tick();
                next += tick * 1000;
                // with nothing held back by chance the world's thread answers in its free time too, as the game's own does with what it is asked between two ticks
                while (g.ways.guards() + g.ways.disk() < 0 && next - System.nanoTime() > 1_000_000) { g.serve(); TimeUnit.MICROSECONDS.sleep(500); }
                long wait = next - System.nanoTime();
                if (wait > 0) TimeUnit.NANOSECONDS.sleep(wait); else next = System.nanoTime();
            } } finally { over[0] = true; }
        }
    }
}
