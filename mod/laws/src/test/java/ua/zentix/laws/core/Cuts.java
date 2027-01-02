package ua.zentix.laws.core;


import java.util.*;

/**
 * Stops and kills. An orderly stop saves every chunk and the record and goes on in a new engine. A kill takes the power before any one write of the disk: what the game and the engine had in memory is gone, and of what was added to the log and not made sure any
 * first part may be there. Then both begin again from the disk and go on to the end, which has to be the one of the run nobody stopped.
 * Args: stop | kill | each | lax | bare, scenes from, to, how many a scene (each: one run of a scene is cut before every one of its writes; then: parts, which part; the parts' cuts together are all the writes, and each says both counts). one, scene, write, seed: all that is different in that run.
 */
final class Cuts {
    public static void main(String[] a) {
        int from = Integer.parseInt(a[1]), to = Integer.parseInt(a[2]), many = Integer.parseInt(a[3]), part = a.length > 4 ? Integer.parseInt(a[4]) : 0;
        if (a[0].equals("one")) {
            Scene s = Scene.of(from, 0, 0);
            Runs.End want = Runs.end(Runs.settle(s)), e = Runs.end(run(s, 5, to, many, "each"));
            Set<String> k = new TreeSet<>(Comparator.<String>comparingInt(q -> Integer.parseInt(q.substring(0, q.indexOf(' ')))).thenComparing(q -> q));
            k.addAll(want.history().keySet()); k.addAll(e.history().keySet());
            for (String q : k) if (!Objects.equals(want.history().get(q), e.history().get(q))) System.out.println(q + ": " + e.history().get(q) + ", plain " + want.history().get(q));
            return;
        }
        int runs = 0, good = 0, lost = 0, twice = 0, broke = 0, off = 0, writes = 0;
        String first = "";
        for (int t = from; t < to; t++) {
            Scene s = Scene.of(t, 0, 0);
            Runs.End want = Runs.end(Runs.settle(s));
            int all = a[0].equals("stop") ? 0 : run(s, 5, Integer.MAX_VALUE, 0, a[0]).drive.writes;
            writes += all;
            Random r = new Random(t);
            for (int k = a[0].equals("each") ? part : 0; k < (a[0].equals("each") ? all : many); k += a[0].equals("each") ? many : 1) {
                int cut = a[0].equals("each") ? k + 1 : 1 + r.nextInt(Math.max(1, all));
                Runs.End e = null;
                String d;
                try {
                    Game g = a[0].equals("stop") ? stopped(s, k, 1 + (int) (scene(s) * (k + .5) / many)) : run(s, a[0].equals("each") ? 5 : 5 + 0 * k, cut, k, a[0]);
                    if (g.drive.cut != Integer.MAX_VALUE) throw new IllegalStateException("the power never went");
                    e = Runs.end(g);
                    d = e.against(want);
                } catch (IllegalStateException x) { d = x.getMessage(); broke++; }
                runs++;
                if (e != null) { lost += e.lost(); twice += e.twice(); if (e.off() != 0) off++; }
                if (d == null && e.whole()) good++; else if (first.isEmpty()) first = s.name + ", " + (a[0].equals("stop") ? "stop " + k : "before write " + cut + " of " + all + ", seed " + k) + ": " + (d == null && e != null ? e.count() + "" : String.valueOf(d)).lines().findFirst().orElse("");
            }
        }
        System.out.printf("%s, %s to %s: the same end in %d of %d; chests lost %d, twice %d; the sum open in %d; stopped by a contradiction %d%s%s%n", a[0], Scene.of(from, 0, 0).name, Scene.of(to - 1, 0, 0).name, good, runs, lost, twice, off, broke, a[0].equals("each") ? "; cut before " + runs + " of " + writes + " writes" : "", first.isEmpty() ? "" : "; the first: " + first);
    }
    private static long scene(Scene s) { return s.until; }

    private static Engine engine(Scene s, long seed) { Engine e = new Engine(s.low()); e.chance = new Random(seed); e.latest = seed % 2 == 1; e.late = true; return e; }

    /** The whole of it hangs on the seed; cut once before that write, then on to the end. */
    static Game run(Scene s, long seed, int cut, long then, String how) {
        Drive d = new Drive();
        d.lax = how.equals("lax");
        Game g = new Game(s, new Game.Ways(seed, 6, 6, .03, .02, 40, false), s.low(), engine(s, seed), d);
        g.forgets = g.journal.bare = how.equals("bare");
        int before = d.writes;
        if (cut != Integer.MAX_VALUE) d.cut = before + cut;
        d.writes = before;
        try { Runs.mixed(g, new Random(seed), 12); d.writes -= before; return g; } catch (RuntimeException c) { if (!Drive.gone(c)) throw c; }
        g.journal.drop();
        d.again(new Random(then));
        g.again(engine(s, then));
        Runs.mixed(g, new Random(then), 12);
        return g;
    }

    static Game stopped(Scene s, long seed, int at) {
        Game g = new Game(s, new Game.Ways(seed, 6, 6, .03, .02, 40, false), s.low(), engine(s, seed), new Drive());
        Random r = new Random(seed);
        while (g.engine.world() < at) { g.tick(); for (int k = r.nextInt(8); k > 0 && g.engine.work(); k--) { } }
        g.stop();
        g.drive.again(r);
        g.again(engine(s, seed + 1));
        Runs.mixed(g, r, 12);
        return g;
    }
}
