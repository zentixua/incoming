package ua.zentix.laws.core;

import java.util.Random;

/**
 * What comes loose is flown by the game and comes back when the game says so. That hangs on the game's clock, so the blocks may end otherwise from run to run; but whatever is cut when: all that flew has landed, each chest is there once and the sums close.
 * Args: scenes from, to, cuts each. With a fourth, "same": nothing that flew ever comes back, so the order in which steps are taken may change nothing: each run is held against the one that nobody works ahead of its time. A fifth: a kind of scene of {@link Attack}.
 */
final class Outside {
    /** Cut before that write of the disk, if it comes to that. */
    static Game run(Scene s, long seed, int cut) {
        Drive d = new Drive();
        Game g = new Game(s, new Game.Ways(seed, 6, 6, .03, .02, 40, false), Scene.outside(), engine(seed), d);
        g.falls = true;
        int before = d.writes;
        d.cut = before + cut;
        try { Runs.mixed(g, new Random(seed), 12); d.writes -= before; return g; } catch (RuntimeException c) { if (!Drive.gone(c)) throw c; }
        g.journal.drop();
        d.again(new Random(seed));
        g.again(engine(seed + 1));
        Runs.mixed(g, new Random(seed + 1), 12);
        return g;
    }
    private static Engine engine(long seed) { Engine e = new Engine(Scene.outside()); e.chance = new Random(seed); e.latest = seed % 2 == 1; e.late = seed % 3 > 0; return e; }

    private static void same(String kind, int from, int to, int many) {
        int runs = 0, same = 0;
        for (int t = from; t < to; t++) {
            Scene s = Attack.scene(kind, t, 0, 0);
            Runs.settle(s);
            String want = null;
            for (int k = -1; k < many; k++) {
                Engine e = k < 0 ? new Engine(Scene.outside(), Wait.Rule.NONE) : engine(k);
                if (k < 0) e.late = true;
                Game g = new Game(s, k < 0 ? Game.Ways.PLAIN : new Game.Ways(k, 6, 6, 0, 0, 1 << 30, false), Scene.outside(), e, new Drive());
                Random r = new Random(k);
                while (g.engine.world() < s.until + 20 || !e.written()) { g.tick(); if (k < 0) { do { while (e.work()) { } } while (g.serve()); g.write(); } else for (int q = r.nextInt(12); q > 0 && e.work(); q--) { } }
                String got = g.history + " " + g.end();
                if (k < 0) { want = got; continue; }
                runs++;
                if (got.equals(want)) same++; else System.out.println("   NOT THE SAME " + s.name + " seed " + k);
            }
        }
        System.out.printf("flown outside and never back: the same in %d of %d%n", same, runs);
    }

    public static void main(String[] a) {
        if (a.length > 3) { same(a.length > 4 ? a[4] : "town", Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2])); return; }
        int runs = 0, whole = 0, struck = 0;
        for (int t = Integer.parseInt(a[0]); t < Integer.parseInt(a[1]); t++) {
            Scene s = Scene.of(t, 0, 0);
            Runs.settle(s);
            int all = run(s, 1, 1 << 29).drive.writes;
            Random r = new Random(t);
            for (int k = 0; k < Integer.parseInt(a[2]); k++) {
                int cut = k == 0 ? 1 << 29 : 1 + r.nextInt(all);
                String w;
                try {
                    Game g = run(s, k, cut);
                    Runs.End e = Runs.end(g);
                    struck += g.struck;
                    w = e.whole() && g.engine.aloft().isEmpty() && g.engine.faults == 0 ? null : e.count() + ", off " + e.off() + ", chests lost " + e.lost() + ", twice " + e.twice() + ", faults " + g.engine.faults + " " + g.engine.fault;
                } catch (IllegalStateException x) { w = x.toString(); }
                runs++;
                if (w == null) whole++; else System.out.println("   " + s.name + " seed " + k + " cut " + cut + " of " + all + ": " + w.lines().findFirst().orElse(""));
            }
        }
        System.out.printf("flown outside: whole in %d of %d; %d times something was struck%n", whole, runs, struck);
    }
}
