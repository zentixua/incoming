package ua.zentix.laws.core;

import ua.zentix.laws.plain.PlainFacts;
import ua.zentix.laws.run.*;

import java.util.*;

/**
 * Many charges some ticks apart: a heap of them beside a house of two storeys, so many a tick, played by the clock. How far the engine falls behind the world, and when it is level again. Args: charges, charges a tick, workers, distance from the house, kg of each, seconds after which it is left.
 * What goes is written to {@code build/heap/<name>.txt} if a name follows: two runs are held against each other by {@code Heap against a b}.
 */
final class Heap {
    private static final String HOUSE = System.getProperty("house", "brick");
    static Scene scene(int charges, int each, int off, double kg) {
        Scene s = new Scene("heap");
        s.land(-96, -96, 111, 111);
        switch (HOUSE) {
            // build-endure's: boards all round, and nothing in it
            case "cabin" -> { s.box(4, 0, 1, 10, 3, 7, PlainFacts.BOARDS); s.box(5, 0, 2, 9, 2, 6, PlainFacts.AIR); }
            case "concrete" -> s.house(0, 0, 11, 9, 2, PlainFacts.CONCRETE, PlainFacts.CONCRETE);
            default -> s.house(0, 0, 11, 9, 2, PlainFacts.BRICK, PlainFacts.BOARDS);
        }
        int side = (int) Math.ceil(Math.cbrt(charges));
        for (int i = 0; i < charges; i++) s.burst(3 + i / each, 0, 10 + off + i % side, i / side / side, i / side % side, kg);
        s.until = 5; s.back = 1;
        return s;
    }

    public static void main(String[] a) throws Exception {
        if (a[0].equals("against")) { against(a[1], a[2]); return; }
        if (a[0].equals("law")) { law(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]), Double.parseDouble(a[4]), a.length > 5 ? a[5] : null); return; }
        int charges = Integer.parseInt(a[0]), each = Integer.parseInt(a[1]), workers = Integer.parseInt(a[2]), off = Integer.parseInt(a[3]);
        double kg = Double.parseDouble(a[4]), most = Double.parseDouble(a[5]);
        // the thorough compiler has seen the laws by then, as in a game that runs
        play(scene(20, 1, off, kg), 4 + 20, workers, 20, null);
        play(scene(charges, each, off, kg), 3 + (charges - 1) / each, workers, most, a.length > 6 ? a[6] : null);
    }

    /** s between two: what overlapping does is seen by setting them far apart. */
    private static final double GAP = Double.parseDouble(System.getProperty("gap", ".05"));
    /** The same asked of the law itself, in one question. */
    private static void law(int charges, int each, int off, double kg, String name) throws Exception {
        PlainFacts facts = new PlainFacts();
        for (int n : new int[]{20, charges}) {
            Scene s = scene(n, each, off, kg);
            ua.zentix.destruction.law.Cells world = (x, y, z) -> { if (y < 0) return facts.stuff(PlainFacts.SOIL); int c = (int) (s.blocks.getOrDefault(At.of(x, y, z), 0L) & 0xFFFF); return c == 0 ? ua.zentix.destruction.law.Stuff.AIR : facts.stuff(c); };
            List<int[]> blocks = s.blocks.entrySet().stream().filter(b -> (b.getValue() & 0xFFFF) != 0).map(b -> new int[]{At.x(b.getKey()), At.y(b.getKey()), At.z(b.getKey())}).sorted(Arrays::compare).toList();
            List<double[]> of = new ArrayList<>();
            int side = (int) Math.ceil(Math.cbrt(n));
            for (int i = 0; i < n; i++) of.add(new double[]{10 + off + i % side, i / side / side, i / side % side, kg, i / each * GAP});
            Map<List<Integer>, Double> m = ua.zentix.destruction.law.HeapLaw.ask(world, blocks, of);
            Map<Long, Long> gone = new TreeMap<>();
            m.forEach((p, t) -> gone.put(At.of(p.get(0), p.get(1), p.get(2)), 4 + (long) Math.floor(t * 20)));
            if (n == charges && name != null) write(name, gone);
        }
    }

    private static void play(Scene s, long lastGiven, int workers, double most, String name) throws Exception {
        Answers known = new Answers();
        Map<Long, Long> gone = new TreeMap<>();
        Engine[] e = new Engine[1];
        Watched l = new Watched(new Run(ua.zentix.destruction.law.Doors.with(new PlainFacts()), 0, Scene.HIGH, known, true), q -> { }, q -> { synchronized (gone) { if (q.tick <= e[0].world()) for (Write w : q.writes) if (w.what() == Write.What.TAKE || w.what() == Write.What.CLEAR) gone.put(w.at(), q.tick); } });
        e[0] = new Engine(l);
        Game g = new Game(s, new Game.Ways(1, -1, -1, 0, 0, 1 << 30, true), l, e[0], new Drive());
        boolean[] over = {false};
        Thread[] t = new Thread[workers];
        for (int k = 0; k < workers; k++) (t[k] = new Thread(() -> { try { while (!over[0]) if (!e[0].work()) e[0].rest(1); } catch (InterruptedException x) { Thread.currentThread().interrupt(); } })).start();
        e[0].eyes(new int[]{5, 5});
        long began = System.nanoTime(), next = began, behind = 0, level = -1, longest = 0;
        StringBuilder way = new StringBuilder();
        while (e[0].world() <= lastGiven || !e[0].written()) {
            if ((System.nanoTime() - began) / 1e9 > most) { way.append(" LEFT"); break; }
            long z = System.nanoTime();
            g.tick();
            longest = Math.max(longest, System.nanoTime() - z);
            long b = e[0].behind();
            behind = Math.max(behind, b);
            if (e[0].world() % 40 == 0) way.append(' ').append(b);
            if (e[0].world() > lastGiven) { if (b <= 2) { if (level < 0) level = e[0].world() - lastGiven; } else level = -1; }
            next += 50_000_000;
            while (next - System.nanoTime() > 1_000_000) { g.serve(); Thread.sleep(1); }
            next = Math.max(next, System.nanoTime() - 50_000_000);
        }
        over[0] = true;
        for (Thread x : t) x.join();
        System.out.printf(Locale.ROOT, "%d charges: behind %d ticks at most, level %d ticks after the last; %d blocks gone; laws %.1f s of threads, buildings %.1f in %d questions of %d asked; %d steps, %d in vain; longest tick for us %.1f ms; faults %d %s%n  behind every 40 ticks:%s%n",
            s.gives.size(), behind, level, gone.size(), l.nanos.get() / 1e9, known.nanos / 1e9, known.worked, known.asked, e[0].steps, e[0].vain, longest / 1e6, e[0].faults, e[0].fault == null ? "" : e[0].fault, way);
        if (name != null) write(name, gone);
    }
    private static void write(String name, Map<Long, Long> gone) throws Exception {
        var to = java.nio.file.Path.of("build/heap", name + ".txt");
        java.nio.file.Files.createDirectories(to.getParent());
        java.nio.file.Files.write(to, gone.entrySet().stream().map(v -> v.getKey() + " " + v.getValue()).toList());
    }

    private static Map<Long, Long> read(String name) throws Exception { Map<Long, Long> m = new TreeMap<>(); for (String l : java.nio.file.Files.readAllLines(java.nio.file.Path.of("build/heap", name + ".txt"))) { String[] w = l.split(" "); m.put(Long.parseLong(w[0]), Long.parseLong(w[1])); } return m; }
    private static void against(String a, String b) throws Exception {
        Map<Long, Long> p = read(a), q = read(b);
        Set<Long> both = new HashSet<>(p.keySet()), all = new HashSet<>(p.keySet());
        both.retainAll(q.keySet()); all.addAll(q.keySet());
        long[] late = both.stream().mapToLong(k -> q.get(k) - p.get(k)).sorted().toArray();
        System.out.printf(Locale.ROOT, "%s %d, %s %d, in both %d, in one alone %d; later by %s ticks (least, middle, most)%n", a, p.size(), b, q.size(), both.size(), all.size() - both.size(), late.length == 0 ? "-" : late[0] + ", " + late[late.length / 2] + ", " + late[late.length - 1]);
    }
}
