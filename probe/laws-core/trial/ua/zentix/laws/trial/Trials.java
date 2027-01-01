package ua.zentix.laws.trial;

import ua.zentix.laws.core.*;
import ua.zentix.laws.here.*;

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
        if (e.whole()) whole++; else System.out.println("   NOT WHOLE " + what + ": off " + e.off() + ", chests lost " + e.lost() + ", twice " + e.twice());
    }
    private static void sum(String line) {
        System.out.printf("%s: the same in %d of %d; the sum closes and no chest is lost or twice in %d; %d looks at the books, all of them together off by %d%n", line, same, runs, whole, audits, off);
        runs = same = whole = 0; audits = off = 0;
    }
    private static Engine engine(Wait.Rule rule, long seed) { Engine e = new Engine(new Here(), rule); e.chance = new Random(seed); return e; }
    /** One thread, drawn order, drawn pace, late guards and disk. */
    private static Game mixed(Scene s, long seed, Wait.Rule rule, int guards, int disk, boolean first) {
        Random r = new Random(seed);
        Game g = new Game(s, new Game.Ways(seed, guards, disk, .05, .03, r.nextBoolean() ? 1 << 30 : 20, first), new Here(), engine(rule, seed), new Drive());
        Runs.mixed(g, r, 2 + r.nextInt(60));
        return g;
    }

    public static void main(String[] a) throws Exception {
        int from = Integer.parseInt(a[1]), to = Integer.parseInt(a[2]);
        switch (a[0]) {
            case "street" -> { Scene s = Scene.street(0, 0); Runs.End want = Runs.end(Runs.settle(s)); for (int k = from; k < to; k++) say("seed " + k, mixed(s, k, Wait.Rule.ALL, 40, 30, k % 2 == 0), want); sum("street, order of input and of work, pace, guards to 40 ticks late, disk to 30"); }
            case "towns" -> { for (int t = from; t < to; t++) { Scene s = Scene.town(t, 0, 0); Runs.End want = Runs.end(Runs.settle(s)); for (int k = 0; k < 4; k++) say(s.name + " seed " + k, mixed(s, k, Wait.Rule.ALL, 40, 30, k % 2 == 0), want); } sum("towns, the same, four ways each"); }
            case "moved" -> { for (int t = from; t < to; t++) { Runs.End want = Runs.end(Runs.settle(t < 0 ? Scene.street(0, 0) : Scene.town(t, 0, 0))); for (int[] d : new int[][]{{5, 11}, {-1000003, 777}}) { Scene s = t < 0 ? Scene.street(d[0], d[1]) : Scene.town(t, d[0], d[1]); Runs.settle(s); say(s.name + " moved " + d[0], mixed(s, t, Wait.Rule.ALL, 9, 9, false), want); } } sum("moved by 5, 11 and by -1000003, 777 blocks"); }
            case "threads" -> {
                for (int t = from; t < to; t++) { Scene s = t < 0 ? Scene.street(0, 0) : Scene.town(t, 0, 0); Runs.End want = Runs.end(Runs.settle(s)); for (int n : new int[]{1, 2, 4, 8}) { Engine e = engine(Wait.Rule.ALL, n); Game g = new Game(s, new Game.Ways(n, 10, 10, .05, .03, 200, false), new Here(), e, new Drive()); Runs.threads(g, n, n % 3 * 500, null); say(s.name + " threads " + n, g, want); } }
                sum("1, 2, 4, 8 threads");
            }
            case "control" -> {
                List<Scene> l = new ArrayList<>(List.of(Scene.street(0, 0)));
                for (int t = from; t < to; t++) l.add(Scene.town(t, 0, 0));
                List<Runs.End> plain = new ArrayList<>();
                for (Scene s : l) plain.add(Runs.end(Runs.settle(s)));
                for (String w : a[3].split(",")) {
                    Wait.Rule rule = Wait.Rule.valueOf(w);
                    int n = 0, street = 0, others = 0;
                    for (Scene s : l) { Runs.End want = plain.get(l.indexOf(s)); for (int k = 0; k < 8; k++) { String d; try { d = Runs.end(mixed(s, k, rule, 20, 20, true)).against(want); } catch (RuntimeException e) { d = e.toString(); } n++; if (d != null) { if (s == l.getFirst()) street++; else others++; } } }
                    System.out.printf("CONTROL %s: noticed in %d of 8 runs of the street, %d of %d of the towns%n", rule, street, others, n - 8);
                }
            }
            default -> throw new IllegalArgumentException(a[0]);
        }
    }
}
