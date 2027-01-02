package ua.zentix.destruction.law;

import java.util.*;

/** Front, air and solid joined: where the charge is, the books, and the time. Air [part of a name]. */
final class Air {
    static void say(String what, Site w, int[] c, double... kgs) {
        for (double kg : kgs) {
            long z = System.nanoTime();
            try {
                Stand s = w.stand();
                Joined j = new Joined(w.t, s, c, kg, 1);
                int by = 0; for (boolean q : j.broken) if (q) by++;
                s.blow(j.broken, j.px, j.pz);
                int back = 0; for (int i = 0; i < s.n; i++) if (j.broken[i] && s.here[i]) back++;
                System.out.printf(Locale.ROOT, "%-56s %5.1f kg: front %3d, both %4d, lost %4d of %4d, back again %d; heat %6.1f of %6.1f MJ, missing %.0e, mass %.0e; stand-in blast %d; play %.2f s in %.1f s%n", what, kg, j.byFront, by, s.lost(), s.n, back, j.given / 1e6, kg * 15, j.given == 0 ? 0 : (j.before + j.given - j.paid - j.after) / j.given, j.kgBefore == 0 ? 0 : (j.kgBefore + kg - j.kgAfter) / j.kgBefore, Door.lost(w.t, w.list(), null, c, kg, 0, 1).size(), j.end, (System.nanoTime() - z) / 1e9);
            } catch (RuntimeException e) { System.out.printf("%-56s %5.1f kg: %s at %s%n", what, kg, e, e.getStackTrace().length > 0 ? e.getStackTrace()[0] : ""); }
        }
    }
    public static void main(String[] a) {
        Stuff S = Site.S, B = Site.B, K = Site.K, C = Site.C, O = Site.O;
        String only = a.length > 0 ? a[0] : "";
        LinkedHashMap<String, Runnable> r = new LinkedHashMap<>();
        Site hut = new Site().box(0, 0, 0, 8, 3, 8, K).box(1, 0, 1, 7, 3, 7, O).box(0, 4, 0, 8, 4, 8, B).box(4, 0, 0, 4, 1, 0, O);
        r.put("out", () -> { say("brick hut, outdoors 3 m off", hut, new int[]{4, 0, -3}, 1, 4, 19); say("  outdoors, touching", hut, new int[]{2, 0, -1}, 1, 4); say("  outdoors 3 m off under a lone board overhead", over(hut), new int[]{4, 0, -3}, 1, 4); });
        r.put("vault", () -> { Site v = new Site().box(0, 0, 0, 6, 6, 6, S).box(2, 2, 2, 4, 4, 4, O); say("vault of stone, 2 thick, shut", v, new int[]{3, 3, 3}, .1, 1, 4); Site w = new Site().box(0, 0, 0, 10, 10, 10, S).box(5, 5, 5, 5, 5, 5, O); say("one cell shut in 5 of stone", w, new int[]{5, 5, 5}, 1, 19); });
        r.put("cellar", () -> { Site v = Site.all().get("cellar"); say("cellar under the ground y -3, house over it", v, new int[]{4, -3, 4}, 1, 4, 19); say("  the same house, charge upstairs y 1", v, new int[]{4, 1, 4}, 1, 4); });
        r.put("tunnel", () -> { Site v = new Site().box(0, 0, 0, 4, 4, 30, S).box(1, 0, 1, 3, 3, 30, O); say("tunnel 30 long, one end open, charge at the shut end", v, new int[]{2, 0, 2}, 1, 4); say("  at the open end", v, new int[]{2, 0, 29}, 1, 4); });
        r.put("far", () -> say("hut moved to x 140", hut.moved(0, false, 140, 0), new int[]{144, 0, 4}, 1));
        r.put("minus", () -> say("hut moved to x -140", hut.moved(0, false, -140, 0), new int[]{-136, 0, 4}, 1));
        r.put("home", () -> say("hut, in its middle", hut, new int[]{4, 0, 4}, .25, .5, 1, 2, 4));
        r.put("moved", () -> say("hut moved to x 20, z 30", hut.moved(0, false, 20, 30), new int[]{24, 0, 34}, 1, 4));
        r.put("wall", () -> say("charge inside a wall's block", hut, new int[]{0, 1, 4}, 1));
        r.put("obsidian", () -> say("hut with obsidian in its foot, far charge", new Site().box(0, 0, 0, 8, 3, 8, K).box(1, 0, 1, 7, 3, 7, O).box(0, 4, 0, 8, 4, 8, B).box(0, 0, 0, 8, 0, 0, Stuffs.FIRM), new int[]{4, 0, -3}, .1));
        Site wood = new Site().box(0, 0, 0, 8, 3, 8, B).box(1, 0, 1, 7, 3, 7, O).box(0, 4, 0, 8, 4, 8, B).box(4, 0, 0, 4, 1, 0, O);
        r.put("open", () -> { say("board hut, outdoors 3 m off", wood, new int[]{4, 0, -3}, 1, 4); say("  10 m off", wood, new int[]{4, 0, -10}, 1, 4, 19); say("brick hut, 19 kg touching", hut, new int[]{2, 0, -1}, 19); });
        Site shaft = new Site().box(0, 0, 0, 4, 9, 4, K).box(1, 0, 1, 3, 9, 3, O), lid = new Site().box(0, 0, 0, 4, 9, 4, K).box(1, 0, 1, 3, 9, 3, O).set(2, 9, 2, B);
        r.put("shaft", () -> { say("brick shaft 3x3x10, open above", shaft, new int[]{2, 0, 2}, 1, 2, 4, 8); say("  one board in its mouth, 8 of 9 open", lid, new int[]{2, 0, 2}, 1, 2, 4, 8); });
        r.put("where", () -> { Site v = Site.all().get("cellar"); for (int y : new int[]{-3, 1}) { int[] n = new int[9]; for (int[] p : Joined.lost(v.t, v.list(), null, new int[]{4, y, 4}, 1, 0, 1)) n[p[1] + 4]++; System.out.println("cellar house, 1 kg at y " + y + ": lost at heights -4..4 " + Arrays.toString(n)); n = new int[9]; for (int[] p : Door.lost(v.t, v.list(), null, new int[]{4, y, 4}, 1, 0, 1)) n[p[1] + 4]++; System.out.println("   by the stand-in " + Arrays.toString(n)); }
            Site q = new Site(); for (int[] p : v.list()) q.set(p[0], p[1] + 4, p[2], v.t.at(p[0], p[1], p[2])); int[] n = new int[9]; for (int[] p : Joined.lost(q.t, q.list(), null, new int[]{4, 1, 4}, 1, 0, 1)) n[p[1]]++; System.out.println("the same house lifted by 4, 1 kg in the same cellar (no soil behind): " + Arrays.toString(n)); });
        for (var e : r.entrySet()) if (e.getKey().contains(only)) e.getValue().run();
    }
    static Site over(Site h) { Site s = h.moved(0, false, 0, 0); return s.set(4, 3, -3, Site.B); }
}
