package ua.zentix.laws.core;


import java.util.*;

/** Adversarial trials. Args: what, from, to, many. */
final class Attack {
    static int runs, bad;
    static final Map<String, Integer> kinds = new TreeMap<>();
    static String first(String d) { return d == null ? null : d.lines().findFirst().orElse(""); }
    static void say(String what, Runs.End e, String err, Runs.End want) {
        runs++;
        String d = err != null ? err : e.against(want);
        if (d == null && !e.whole()) d = "NOT WHOLE off " + e.off() + " lost " + e.lost() + " twice " + e.twice() + " " + e.count();
        else if (d != null && e != null && !e.whole()) d += " [off " + e.off() + " lost " + e.lost() + " twice " + e.twice() + "]";
        if (d == null) return;
        bad++;
        kinds.merge(first(d).replaceAll("[-0-9]+", "#").replaceAll("^(.{60}).*", "$1"), 1, Integer::sum);
        if (bad <= 12) System.out.println("  BAD " + what + ": " + (d.contains("never ends") ? d : first(d)));
    }
    static void sum(String w) { System.out.println(w + ": bad " + bad + " of " + runs + " " + kinds); }
    static String err(Throwable t) { StackTraceElement[] s = t.getStackTrace(); return t + (s.length > 0 ? " @" + s[0] + (s.length > 1 ? " < " + s[1] : "") + (s.length > 2 ? " < " + s[2] : "") : ""); }

    static Engine engine(long seed) { Engine e = new Engine(Scene.laws(), Wait.Rule.valueOf(System.getProperty("rule", "ALL"))); e.chance = new Random(seed); e.latest = seed % 2 == 1; return e; }

    static Scene scene(String kind, int k, int dx, int dz) {
        if (kind.equals("town")) return Scene.of(k, dx, dz);
        if (kind.equals("violent")) return violent(k, dx, dz, false);
        if (kind.equals("twice")) return violent(k, dx, dz, true);
        if (kind.equals("two")) return two(k, dx, dz);
        if (kind.equals("shaken")) return shaken(k, dx, dz);
        if (kind.equals("slam")) return slam(k, dx, dz);
        if (kind.equals("cap")) return cap(k, dx, dz);
        if (kind.equals("border")) return border(k, dx, dz);
        if (kind.equals("rest")) return rest(k, dx, dz);
        if (kind.equals("edge")) return edge(k, dx, dz);
        if (kind.equals("drop")) return drop(k, dx, dz);
        if (kind.equals("top")) return top(k, dx, dz);
        if (kind.equals("creep")) return creep(k, dx, dz);
        if (kind.equals("leap")) return leap(k, dx, dz);
        if (kind.equals("stale")) return stale(k, dx, dz);
        if (kind.equals("far")) return far(k, dx, dz);
        if (kind.equals("quiet")) return quiet(k, dx, dz);
        if (kind.equals("slow")) return slow(k, dx, dz);
        if (kind.equals("dunes")) return dunes(k, dx, dz);
        throw new IllegalArgumentException(kind);
    }

    /** Sand dunes with soil in them, grass, trees whose leaves hang over chunk borders, two huts and a store, and charges on and over them here and there: what slides and goes over comes farther than any front, and far ends are at work at once. */
    static Scene dunes(int k, int dx, int dz) {
        Random r = new Random(k * 31L + 7);
        Scene s = new Scene("dunes " + k); s.dx = dx; s.dz = dz; s.land(-64, -64, 143, 95);
        int[][] h = new int[80][32];
        for (int x = 0; x < 80; x++) for (int z = 0; z < 32; z++) {
            h[x][z] = (int) (5.5 + 2.4 * Math.sin(x * .33 + k) + 2 * Math.cos(z * .4 + k));
            for (int y = 0; y < h[x][z]; y++) s.set(x, y, z, r.nextInt(6) == 0 ? ua.zentix.laws.plain.PlainFacts.SOIL : ua.zentix.laws.plain.PlainFacts.SAND);
            if (r.nextInt(3) == 0) s.set(x, h[x][z], z, ua.zentix.laws.plain.PlainFacts.GRASS);
        }
        for (int n = 0; n < 7; n++) {
            int x = 3 + r.nextInt(74), z = 3 + r.nextInt(26), y = h[x][z];
            s.set(x, y - 1, z, ua.zentix.laws.plain.PlainFacts.SOIL);
            s.box(x, y, z, x, y + 4, z, ua.zentix.laws.plain.PlainFacts.LOG);
            for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) for (int c = 3; c <= 5; c++) if (Math.abs(a) + Math.abs(b) < 4 && s.blocks.getOrDefault(At.of(x + a + dx, y + c, z + b + dz), 0L) == 0) s.set(x + a, y + c, z + b, ua.zentix.laws.plain.PlainFacts.LEAVES);
        }
        for (int n = 0; n < 2; n++) { int x = 6 + 40 * n + r.nextInt(20), z = 34; s.house(x, z, 7, 7, 1, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS); }
        if (r.nextBoolean()) s.set(r.nextInt(80), 10, r.nextInt(32), ua.zentix.laws.plain.PlainFacts.STORE);
        for (int n = 0; n < 2; n++) { int x = r.nextInt(74), z = r.nextInt(26); s.keep(x, z, x + 5, z + 5); }
        for (int n = 4 + r.nextInt(4); n > 0; n--) s.burst(2 + r.nextInt(60), r.nextInt(3) == 0 ? r.nextInt(20) : 0, r.nextInt(80), 10 + r.nextInt(2), r.nextInt(32), 2 + r.nextInt(30));
        s.until = 120; s.back = 100; return s;
    }

    /** One house, a charge, a second charge long after the first is over. */
    static Scene two(int k, int dx, int dz) {
        Scene s = new Scene("two " + k); s.dx = dx; s.dz = dz; s.land(-64, -64, 79, 79);
        s.house(2, 2, 9, 8, 1, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS);
        s.burst(3, 0, 6, 0, -1, 3); s.burst(160 + k, 0, 13, 0, 6, 3); s.until = 200; s.back = 1; return s;
    }
    /** A charge; quiet; then two or three charges a few ticks apart at one place. */
    static Scene quiet(int k, int dx, int dz) {
        Random r = new Random(k);
        Scene s = new Scene("quiet " + k); s.dx = dx; s.dz = dz; s.land(-64, -64, 79, 79);
        s.house(2, 2, 9, 8, 1, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS); s.house(20, 2, 9, 8, 1, ua.zentix.laws.plain.PlainFacts.BRICK, ua.zentix.laws.plain.PlainFacts.BOARDS);
        s.burst(3, 0, 6, 0, -1, 1 + r.nextInt(3));
        int t = 160; for (int n = 0; n < 3; n++) { s.burst(t, 0, r.nextInt(28), 0, 12 + n, 1 + r.nextInt(3)); t += 1 + r.nextInt(6); }
        s.until = 230; s.back = 1; return s;
    }
    /** Fires and gifts for later beside gifts of now. */
    static Scene slow(int k, int dx, int dz) {
        Random r = new Random(k);
        Scene s = new Scene("slow " + k); s.dx = dx; s.dz = dz; s.land(-64, -64, 111, 79);
        for (int h = 0; h < 4; h++) { s.house(2 + 16 * h, 2, 8 + r.nextInt(5), 8, 1, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS); if (r.nextBoolean()) s.light(1 + r.nextInt(20), 2 + 16 * h, r.nextInt(3), 3 + r.nextInt(6)); }
        for (int n = 0; n < 5; n++) { int x = r.nextInt(64), t = 20 + r.nextInt(150); s.burst(t, r.nextInt(3) == 0 ? r.nextInt(60) : 0, x, 0, r.nextBoolean() ? -1 : 11, 1 + r.nextInt(2)); }
        s.until = 290; s.back = 1; return s;
    }

    /** Walls and huts over the corner of four chunks, several charges in one tick, a few ticks on again. */
    static Scene slam(int k, int dx, int dz) {
        Random r = new Random(k * 31L + 7);
        Scene s = new Scene("slam " + k); s.dx = dx; s.dz = dz; s.land(-96, -96, 127, 127);
        int[] of = {ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BRICK, ua.zentix.laws.plain.PlainFacts.STONE, ua.zentix.laws.plain.PlainFacts.LOG};
        for (int q = 0; q < 5; q++) {
            int z = 2 + 7 * q, x = r.nextInt(10), w = 4 + r.nextInt(24);
            if (r.nextInt(3) == 0) s.house(x, z, 6 + r.nextInt(8), 5, 1, of[r.nextInt(4)], ua.zentix.laws.plain.PlainFacts.BOARDS); else s.box(x, 0, z, x + w, 1 + r.nextInt(4), z, of[r.nextInt(4)]);
            if (r.nextBoolean()) s.set(x + w + 2, 0, z, ua.zentix.laws.plain.PlainFacts.STORE);
        }
        for (int q = 0, t = 3; q < 3; q++, t += 1 + r.nextInt(14)) for (int b = 2 + r.nextInt(2); b > 0; b--) { int x = r.nextInt(34), z = 7 * r.nextInt(6); while (s.blocks.getOrDefault(At.of(x + dx, 0, z + dz), 0L) != 0) z--; s.burst(t, 0, x, 0, z, 1 + r.nextInt(6)); }
        s.until = 60; s.back = 1; return s;
    }

    /** A pane struck twice in one tick in one chunk; a long wall that begins in that chunk and is struck in that tick at its far end. */
    static Scene cap(int k, int dx, int dz) {
        Scene s = new Scene("cap " + k); s.dx = dx; s.dz = dz; s.land(-96, -96, 175, 127);
        s.box(3, 0, 3, 3, 2, 5, ua.zentix.laws.plain.PlainFacts.GLASS);
        s.box(14, 0, 14, 75, 2, 14, ua.zentix.laws.plain.PlainFacts.BOARDS);
        double kg = .02 * (k + 1); s.burst(3, 0, 5, 0, 4, kg); s.burst(3, 0, 5, 0, 4, kg); s.burst(3, 0, 74, 0, 16, 1);
        s.until = 60; s.back = 1; return s;
    }
    /** A pane flies over the border of a chunk, slowly, onto a house there that burns. */
    static Scene border(int k, int dx, int dz) {
        Random r = new Random(k);
        Scene s = new Scene("border " + k); s.dx = dx; s.dz = dz; s.land(-64, -64, 95, 79);
        s.box(8 + r.nextInt(6), 0, 4, 13, 2 + r.nextInt(4), 10, r.nextBoolean() ? ua.zentix.laws.plain.PlainFacts.GLASS : ua.zentix.laws.plain.PlainFacts.BOARDS);
        s.house(18, 3, 8, 8, 1, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS);
        for (int q = 0; q < 3; q++) s.light(1 + r.nextInt(4), 18, 0, 4 + 2 * q);
        s.burst(3 + r.nextInt(20), 0, 2 + r.nextInt(4), 1, 7, .05 + r.nextDouble());
        s.until = 270; s.back = 1; return s;
    }
    /** Pieces lie down against a long wall that goes at its other end, in another chunk. */
    static Scene rest(int k, int dx, int dz) {
        Random r = new Random(k);
        Scene s = new Scene("rest " + k); s.dx = dx; s.dz = dz; s.land(-96, -96, 127, 111);
        s.box(2, 0, 12, 45, 6, 12, ua.zentix.laws.plain.PlainFacts.BOARDS);
        for (int q = 0; q < 3; q++) s.box(2 + 15 * q, 0, 6 - q, 11 + 15 * q, 5, 6 - q, r.nextBoolean() ? ua.zentix.laws.plain.PlainFacts.GLASS : ua.zentix.laws.plain.PlainFacts.BOARDS);
        for (int q = 0; q < 3; q++) s.burst(3 + r.nextInt(3), 0, 2 + 15 * q + r.nextInt(10), r.nextInt(3), 3 - q, 1 + r.nextInt(3));
        for (int q = 0; q < 6; q++) s.burst(8 + r.nextInt(30), 0, r.nextInt(48), 0, 14 + r.nextInt(3), .5 + 2 * r.nextDouble());
        s.until = 80; s.back = 1; return s;
    }
    /** The land ends, as far as the game ever made it, {@code k} blocks behind a wall. */
    static Scene edge(int k, int dx, int dz) {
        Scene s = new Scene("edge " + k); s.dx = dx; s.dz = dz; s.land(-64, -64, 31, 79);
        s.box(28, 0, 2, 28, 3, 12, ua.zentix.laws.plain.PlainFacts.BOARDS); s.burst(3, 0, 26, 1, 7, 3 + k); s.until = 60; s.back = 1; return s;
    }
    /** One thin post and its panes fall onto one place. */
    static Scene drop(int k, int dx, int dz) {
        Random r = new Random(k);
        Scene s = new Scene("drop " + k); s.dx = dx; s.dz = dz; s.land(-96, -96, 127, 111);
        s.box(4, 0, 4, 4, 7, 4 + r.nextInt(8), ua.zentix.laws.plain.PlainFacts.GLASS); s.burst(3, 0, 2, 0, 5, 1 + r.nextInt(6)); s.until = 60; s.back = 1; return s;
    }
    /** A wall up to the height of the land, rubble thrown on it. */
    static Scene top(int k, int dx, int dz) {
        Scene s = new Scene("top " + k); s.dx = dx; s.dz = dz; s.land(-96, -96, 127, 111);
        s.box(4, 0, 4, 10, Scene.HIGH - 1, 10, ua.zentix.laws.plain.PlainFacts.STONE); s.box(5, Scene.HIGH - 1, 5, 9, Scene.HIGH - 1, 9, ua.zentix.laws.plain.PlainFacts.AIR); s.box(6, Scene.HIGH - 1, 6, 6, Scene.HIGH - 1, 6, ua.zentix.laws.plain.PlainFacts.GLASS);
        s.burst(3, 0, 7, Scene.HIGH - 1, 7, 1 + k); s.until = 60; s.back = 1; return s;
    }

    /** A thin post near the border, pushed weakly: its pieces cross the border slowly and come down by a wall that burns there. */
    static Scene creep(int k, int dx, int dz) {
        Random r = new Random(k);
        Scene s = new Scene("creep " + k); s.dx = dx; s.dz = dz; s.land(-64, -64, 95, 79);
        int z = 7, x = 13 + r.nextInt(2);
        s.box(x, 0, z, x, 5 + r.nextInt(10), z, r.nextBoolean() ? ua.zentix.laws.plain.PlainFacts.GLASS : ua.zentix.laws.plain.PlainFacts.BOARDS);
        if (k >= 1000) { s.blocks.clear(); s.box(x, 0, z, x, 12, z, ua.zentix.laws.plain.PlainFacts.STONE); s.set(x, 13, z, ua.zentix.laws.plain.PlainFacts.GLASS); }
        s.box(17, 0, z - 2, 17 + r.nextInt(3), r.nextInt(3), z + 2, ua.zentix.laws.plain.PlainFacts.BOARDS);
        for (int q = -2; q <= 2; q++) s.light(1 + r.nextInt(25), 17, 0, z + q);
        if (k >= 1000) s.burst(190 + r.nextInt(40), 0, x - 1 - r.nextInt(5), 13, z, .01 + .2 * r.nextDouble()); else s.burst(200 + r.nextInt(40), 0, x - 1 - r.nextInt(5), r.nextInt(4), z, .01 + .3 * r.nextDouble());
        s.until = 280; s.back = 1; return s;
    }

    /** One block on a post two blocks before the border is pushed off weakly and falls on a store just behind the border; one chunk farther a wooden hut burns. */
    static Scene leap(int k, int dx, int dz) {
        Random r = new Random(k);
        Scene s = new Scene("leap " + k); s.dx = dx; s.dz = dz; s.land(-96, -96, 127, 111);
        s.box(14, 0, 7, 14, 12, 7, ua.zentix.laws.plain.PlainFacts.STONE); s.set(14, 13, 7, ua.zentix.laws.plain.PlainFacts.BOARDS);
        s.box(16, 0, 5, 20, 0, 9, ua.zentix.laws.plain.PlainFacts.STORE);
        s.house(34, 3, 8, 8, 1, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS);
        for (int q = 0; q < 6; q++) s.light(1 + r.nextInt(60), 34, r.nextInt(3), 3 + q);
        s.burst(60 + r.nextInt(140), 0, 13 - r.nextInt(4), 13, 7, .02 + .3 * r.nextDouble());
        s.until = 290; s.back = 1; return s;
    }

    /** As leap, but the store stands in the middle of its chunk: whoever does not know of it thinks that the piece can do nothing in the next one. */
    static Scene far(int k, int dx, int dz) {
        Random r = new Random(k);
        Scene s = new Scene("far " + k); s.dx = dx; s.dz = dz; s.land(-96, -96, 127, 111);
        s.box(14, 0, 7, 14, 12, 7, ua.zentix.laws.plain.PlainFacts.STONE); s.set(14, 13, 7, ua.zentix.laws.plain.PlainFacts.BOARDS);
        s.box(17, 0, 5, 21, 0, 9, ua.zentix.laws.plain.PlainFacts.STORE);
        s.house(33, 3, 8, 8, 1, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS);
        for (int q = 0; q < 6; q++) s.light(1 + r.nextInt(60), 33, r.nextInt(3), 3 + q);
        s.burst(60 + r.nextInt(140), 0, 13 - r.nextInt(3), 13, 7, .1 + .6 * r.nextDouble());
        s.until = 290; s.back = 1; return s;
    }

    /** A log burns far off; two charges at one hut a few ticks apart; from 1000 on in land away from memory. */
    static Scene stale(int k, int dx, int dz) {
        Random r = new Random(k);
        Scene s = new Scene("stale " + k); s.dx = dx; s.dz = dz; s.land(-96, -96, 175, 127);
        s.set(8, 0, 8, ua.zentix.laws.plain.PlainFacts.LOG); s.light(2, 8, 0, 8);
        s.house(66, 2, 9, 8, 1, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS);
        if (k >= 1000) { s.away(48, -32, 95, 47); s.burst(4, 0, 70, 0, 14, 2); s.back = 200; }
        int t = (k >= 1000 ? 90 : 50) + r.nextInt(20); s.burst(t, 0, 70, 0, 0, 2); s.burst(t + 2 + r.nextInt(6), 0, 76, 0, 6, 2);
        s.until = 290; s.back = k >= 1000 ? 200 : 1; return s;
    }

    /** Bigger: more houses, long walls over chunk borders, many stores, bigger charges, several at one tick, high ones; twice: a second wave within and after 200 ticks. */
    /** Charges of a quarter of a hundredweight and more on rock among houses of brick and stone: the ground shakes many of them, and those that share a charge's gas each by its own. */
    static Scene shaken(long seed, int dx, int dz) {
        Random r = new Random(seed * 91 + 7);
        Scene s = new Scene("shaken " + seed); s.dx = dx; s.dz = dz;
        s.land(-112, -112, 175, 175);
        int[] of = {ua.zentix.laws.plain.PlainFacts.BRICK, ua.zentix.laws.plain.PlainFacts.STONE, ua.zentix.laws.plain.PlainFacts.BOARDS};
        for (int x = 0; x < 64; x += 16) for (int z = 0; z < 64; z += 16) if (r.nextInt(3) > 0) s.house(x + r.nextInt(4), z + r.nextInt(4), 6 + r.nextInt(4), 6 + r.nextInt(4), 1 + r.nextInt(2), of[r.nextInt(3)], ua.zentix.laws.plain.PlainFacts.BOARDS);
        for (int k = 0; k < 4; k++) s.burst(2 + r.nextInt(40), r.nextInt(2) * r.nextInt(30), 12 + 16 * r.nextInt(4), 0, 12 + 16 * r.nextInt(4), 15 + r.nextInt(35));
        s.until = 120;
        return s;
    }

    static Scene violent(long seed, int dx, int dz, boolean twice) {
        Random r = new Random(seed * 77 + 5);
        Scene s = new Scene((twice ? "twice " : "violent ") + seed); s.dx = dx; s.dz = dz;
        int wide = 70; s.land(-160, -160, wide + 159, wide + 159);
        int[] of = {ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BRICK, ua.zentix.laws.plain.PlainFacts.STONE, ua.zentix.laws.plain.PlainFacts.LOG, ua.zentix.laws.plain.PlainFacts.GLASS};
        List<int[]> at = new ArrayList<>();
        for (int k = 0; k < 90 && at.size() < 9; k++) {
            boolean wall = r.nextInt(3) == 0, along = r.nextBoolean();
            int w = wall ? along ? 12 + r.nextInt(30) : 1 : 5 + r.nextInt(8), d = wall ? along ? 1 : 12 + r.nextInt(30) : 5 + r.nextInt(8), x = r.nextInt(wide - w), z = r.nextInt(wide - d);
            if (at.stream().anyMatch(b -> x < b[0] + b[2] + 1 && b[0] < x + w + 1 && z < b[1] + b[3] + 1 && b[1] < z + d + 1)) continue;
            at.add(new int[]{x, z, w, d});
            if (wall) s.box(x, 0, z, x + w - 1, 2 + r.nextInt(4), z + d - 1, of[r.nextInt(of.length)]); else s.house(x, z, w, d, 1 + r.nextInt(2), of[r.nextInt(of.length)], ua.zentix.laws.plain.PlainFacts.BOARDS);
        }
        for (int k = 0; k < 14; k++) { int x = r.nextInt(wide), z = r.nextInt(wide), y = 0; if (!s.blocks.containsKey(At.of(x + dx, y, z + dz))) s.set(x, y, z, r.nextInt(3) > 0 ? ua.zentix.laws.plain.PlainFacts.STORE : ua.zentix.laws.plain.PlainFacts.CHEST); }
        int n = 3 + r.nextInt(5), t = 2 + r.nextInt(5);
        for (int k = 0; k < n * (twice ? 2 : 1); k++) {
            int[] h = at.get(r.nextInt(at.size()));
            int x = h[0] - 3 + r.nextInt(h[2] + 6), z = h[1] - 3 + r.nextInt(h[3] + 6), y = r.nextInt(4) == 0 ? 8 + r.nextInt(14) : 0;
            if (s.blocks.getOrDefault(At.of(x + dx, y, z + dz), 0L) != 0) y = 12;
            if (twice && k == n) t += r.nextBoolean() ? 100 : 260;
            if (r.nextInt(3) > 0) t += r.nextInt(12);
            s.burst(t, 0, x, y, z, 1 + r.nextInt(r.nextInt(4) == 0 ? 20 : 5));
        }
        for (int k = 0; k < 2; k++) { int x = r.nextInt(wide), z = r.nextInt(wide); s.keep(x, z, x + 7, z + 7); }
        for (int k = 0; k < 3; k++) { int[] h = at.get(r.nextInt(at.size())); s.light(1 + r.nextInt(40), h[0], r.nextInt(3), h[1] + r.nextInt(h[3])); }
        s.until = t + 60; s.back = 100;
        return s;
    }

    private static long by(long at, int dx, int dz) { return At.of(At.x(at) + dx, At.y(at), At.z(at) + dz); }
    /** The very same scene at another place, nothing drawn anew; no land away. */
    static Scene shift(Scene s, int dx, int dz) {
        Scene m = new Scene(s.name); m.dx = dx; m.dz = dz; m.until = s.until; m.back = s.back; m.chests = s.chests;
        s.blocks.forEach((a, v) -> m.blocks.put(by(a, dx, dz), v));
        for (long k : s.kept) m.kept.add(by(k, dx, dz));
        for (long c : s.chunks) for (int q = 0; q < 4; q++) m.chunks.add(At.chunk((At.cx(c) << 4) + dx + 15 * (q & 1) >> 4, (At.cz(c) << 4) + dz + 15 * (q >> 1) >> 4));
        for (Scene.Change c : s.changes) m.changes.add(new Scene.Change(c.tick(), by(c.at(), dx, dz), c.to()));
        for (Scene.Give g : s.gives) {
            long at, d = g.mail().deed(); double kg = 0;
            try { java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); g.mail().write(new java.io.DataOutputStream(o)); java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(o.toByteArray()); b.get(); b.getLong(); at = b.getLong(); if (b.remaining() >= 8) { b.position(b.position() + 2 + b.getShort(b.position())); kg = b.getDouble(); } } catch (java.io.IOException x) { throw new java.io.UncheckedIOException(x); }
            m.gives.add(new Scene.Give(g.tick(), g.in(), kg > 0 ? ua.zentix.laws.run.Run.burst(d, by(at, dx, dz), "tnt", kg) : ua.zentix.laws.run.Run.light(d, by(at, dx, dz)), g.kg()));
        }
        return m;
    }

    /** Cut before each of these writes, one after another, each counted from the start of its life. */
    static Game cut(Scene s, long seed, int[] cuts, double saves, double records, boolean threads) throws Exception {
        Drive d = new Drive();
        Game g = new Game(s, new Game.Ways(seed, 6, 6, saves, records, 40, false), Scene.laws(), engine(seed), d);
        for (int k = 0; ; k++) {
            if (k < cuts.length) d.cut = d.writes + cuts[k];
            try { if (threads && k == cuts.length) Runs.threads(g, 4, 200); else Runs.mixed(g, new Random(seed + k), 12); return g; } catch (RuntimeException c) { if (!Drive.gone(c)) throw c; }
            g.journal.drop();
            d.again(new Random(seed * 31 + k));
            g.again(engine(seed + k + 1));
        }
    }

    public static void main(String[] a) throws Exception {
        String what = a[0], kind = a[1];
        int from = Integer.parseInt(a[2]), to = Integer.parseInt(a[3]), many = Integer.parseInt(a[4]);
        for (int t = from; t < to; t++) {
            Scene s = scene(kind, t, 0, 0);
            if (what.equals("moved")) s.away.clear();
            Runs.End want;
            try { want = Runs.end(Runs.settle(s)); } catch (RuntimeException x) { say(s.name + " PLAIN", null, err(x), null); continue; }
            if (!want.whole()) System.out.println("  plain is not whole: " + s.name + " " + want.off() + " " + want.lost() + " " + want.twice());
            for (int k = 0; k < many; k++) {
                Runs.End e = null; String err = null, name = s.name + " seed " + k;
                try {
                    Random r = new Random(t * 1000L + k);
                    Game g;
                    switch (what) {
                        case "order" -> { g = new Game(s, new Game.Ways(k, 20, 20, .05, .03, r.nextBoolean() ? 1 << 30 : 20, k % 4 < 2), Scene.laws(), engine(k), new Drive()); Runs.mixed(g, r, 1 + r.nextInt(r.nextBoolean() ? 3 : 60)); }
                        case "gaps" -> { Engine en = engine(2L * k); g = new Game(s, new Game.Ways(k, 0, 0, .05, .03, 1 << 30, k % 2 == 0), Scene.laws(), en, new Drive()); while (!g.over()) { for (int q = r.nextInt(40); q >= 0 && !g.over(); q--) g.tick(); do { while (g.engine.work()) { } } while (r.nextInt(3) > 0 && g.serve()); } }
                        case "threads" -> { g = new Game(s, new Game.Ways(k, 5, 5, .05, .03, 200, k % 2 == 0), Scene.laws(), new Engine(Scene.laws()), new Drive()); Runs.threads(g, 2 + k % 4, k % 3 * 400); }
                        case "kill1", "kill2", "kill3", "killt" -> { int n = what.equals("kill3") ? 3 : what.equals("kill2") ? 2 : 1; int[] c = new int[n]; for (int q = 0; q < n; q++) c[q] = 1 + r.nextInt(many > 0 && a.length > 5 ? Integer.parseInt(a[5]) : 120); name += " cuts " + Arrays.toString(c); g = cut(s, k, c, .03, a.length > 6 ? Double.parseDouble(a[6]) : .02, what.equals("killt")); }
                        case "moved" -> { int[] q = {new int[]{-40, -40}[0], -33, -7, 3, 8, -16, -32, 16}; int[][] w = {{5, 11}, {-40, -40}, {-7, 0}, {0, -33}, {-16, -16}, {16, 32}, {3, 8}, {-1000003, 777}}; Scene m = shift(s, w[k % 8][0], w[k % 8][1]); name += " by " + m.dx + "," + m.dz; g = Runs.plain(m); }
                        default -> throw new IllegalArgumentException(what);
                    }
                    e = Runs.end(g);
                } catch (Throwable x) { err = err(x.getCause() != null ? x.getCause() : x); }
                say(name, e, err, want);
            }
        }
        sum(what + " " + kind + " " + from + ".." + to);
    }
}
