package ua.zentix.laws.core;


import java.util.*;
import java.util.stream.*;

/** The lines of the mark. Args: which, then towns or runs from, to. Each run is printed only if it is not the same; then how many were. */
final class Trials {
    private static int runs, same, whole;
    private static long audits, off;
    private static void say(String what, Game g, Runs.End want) {
        Runs.End e = Runs.end(g);
        String d = e.against(want);
        runs++; audits += g.audits; off += e.off();
        if (d == null) same++; else System.out.println("   NOT THE SAME " + what + ": " + d.lines().findFirst().orElse(""));
        // a step whose law has failed ends empty, and then all else it says here follows from that
        if (g.engine.faults > 0) System.out.println("   FAULTS " + what + ": " + g.engine.faults + ", the last " + g.engine.fault);
        if (e.whole()) whole++; else System.out.println("   NOT WHOLE " + what + ": off " + e.off() + ", chests lost " + e.lost() + ", twice " + e.twice() + ", " + e.count());
    }
    private static void sum(String line) {
        System.out.printf("%s: the same in %d of %d; the sum closes and no chest is lost or twice in %d; %d looks at the books, all of them together off by %d%n", line, same, runs, whole, audits, off);
        runs = same = whole = 0; audits = off = 0;
    }
    static Engine engine(Wait.Rule rule, long seed) { Engine e = new Engine(Scene.laws(), rule); e.chance = new Random(seed); e.latest = seed % 4 > 1; e.late = true; return e; }
    /** One thread, drawn order, drawn pace, late guards and disk. */
    static Game mixed(Scene s, long seed, Wait.Rule rule, int guards, int disk, boolean first) {
        Random r = new Random(seed);
        Game g = new Game(s, new Game.Ways(seed, guards, disk, .05, .03, r.nextBoolean() ? 1 << 30 : 20, first), Scene.laws(), engine(rule, seed), new Drive());
        Runs.mixed(g, r, 2 + r.nextInt(60));
        return g;
    }

    /** One thread that keeps up with the world but for a few ticks now and then; guards and disk answer at once. */
    private static Game keeping(Scene s, long seed, Wait.Rule rule) {
        Game g = new Game(s, new Game.Ways(seed, 0, 0, .05, .03, 1 << 30, true), Scene.laws(), engine(rule, 4 * seed), new Drive());
        Runs.keeping(g, new Random(seed));
        return g;
    }

    public static void main(String[] a) throws Exception {
        int from = Integer.parseInt(a[1]), to = Integer.parseInt(a[2]), many = a.length > 3 && !a[0].equals("control") ? Integer.parseInt(a[3]) : 0;
        if (a[0].equals("control")) { for (int t = from; t < to; t++) control(Scene.of(t, 0, 0), a[3]); return; }
        for (int t = from; t < to; t++) {
            Scene s = Scene.of(t, 0, 0, !a[0].equals("moved"));
            Runs.End want = Runs.end(Runs.settle(s));
            switch (a[0]) {
                case "order" -> { for (int k = 0; k < many; k++) say(s.name + " seed " + k, mixed(s, k, Wait.Rule.ALL, 40, 30, k % 2 == 0), want); }
                case "together" -> { for (int k = 0; k < many; k++) { Engine e = engine(Wait.Rule.ALL, k); e.together = true; Game g = new Game(s, new Game.Ways(k, 10, 10, .05, .03, 200, false), Scene.laws(), e, new Drive()); Runs.mixed(g, new Random(k), 30); say(s.name + " seed " + k, g, want); } }
                case "keeping" -> { for (int k = 0; k < many; k++) say(s.name + " seed " + k, keeping(s, k, Wait.Rule.ALL), want); }
                // said ahead by chance and by the clock, so a run that fails cannot be run again alike: the answers taken again are what is tried here
                case "ahead" -> { for (int k = 0; k < many; k++) { Engine e = engine(Wait.Rule.ALL, k); e.late = false; Game g = new Game(s, new Game.Ways(k, 10, 10, .05, .03, 200, k % 2 == 0), Scene.laws(), e, new Drive()); if (k % 2 == 0) Runs.keeping(g, new Random(k)); else Runs.threads(g, 3, 700); say(s.name + " seed " + k, g, want); } }
                case "moved" -> { for (int[] d : new int[][]{{5, 11}, {-40, -40}, {-1000003, 777}}) { Scene m = Scene.of(t, d[0], d[1], false); Runs.settle(m); say(s.name + " moved " + d[0], mixed(m, t & 3, Wait.Rule.ALL, 9, 9, false), want); } }
                case "threads" -> { for (int n : new int[]{1, 2, 4, 8}) { Engine e = engine(Wait.Rule.ALL, n); Game g = new Game(s, new Game.Ways(n, 10, 10, .05, .03, 200, false), Scene.laws(), e, new Drive()); Runs.threads(g, n, n % 3 * 500); say(s.name + " threads " + n, g, want); } }
                default -> throw new IllegalArgumentException(a[0]);
            }
            System.out.flush();
        }
        sum(a[0] + " " + Scene.of(from, 0, 0).name + " to " + Scene.of(to - 1, 0, 0).name);
    }

    private static void control(Scene s, String rules) {
        Runs.End want = Runs.end(Runs.settle(s));
        for (String w : rules.split(",")) {
            boolean keeps = w.equals("OLD_LOOK_HOLDS");
            int n = 0, runs = keeps ? 60 : 8;
            String first = "";
            for (int k = 0; k < runs; k++) { String d; try { d = Runs.end(keeps ? keeping(s, k, Wait.Rule.valueOf(w)) : mixed(s, k, Wait.Rule.valueOf(w), 20, 20, k % 2 == 0)).against(want); } catch (RuntimeException e) { d = e.toString(); } if (d != null && n++ == 0) first = d.lines().findFirst().orElse(""); }
            System.out.printf("CONTROL %s, %s: noticed in %d of %d runs %s%n", w, s.name, n, runs, first);
        }
    }
}
