package ua.zentix.laws.core;

import org.junit.jupiter.api.Test;
import ua.zentix.laws.run.Run;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static ua.zentix.laws.plain.PlainFacts.*;

/** Land, and what grows on it. */
class GroundTest {
    private static final ua.zentix.laws.seam.Facts FACTS = new ua.zentix.laws.plain.PlainFacts();
    private static Scene field(String name) { Scene s = new Scene(name); s.land(-48, -48, 63, 63); s.until = 120; return s; }
    private static Game play(Scene s, Laws l) {
        Game g = new Game(s, Game.Ways.PLAIN, l, new Engine(l), new Drive());
        while (!g.over()) { g.tick(); do { while (g.engine.work()) { } } while (g.serve()); g.write(); }
        whole(g);
        return g;
    }
    private static void whole(Game g) { assertNull(g.engine.fault, () -> { java.io.StringWriter w = new java.io.StringWriter(); g.engine.fault.printStackTrace(new java.io.PrintWriter(w)); return w.toString(); }); assertTrue(Runs.end(g).whole(), () -> "" + Runs.end(g).count()); }
    private static void lies(Scene s, long tick, int x, int y, int z, double kg) { s.gives.add(new Scene.Give(tick, 0, Run.lies(FACTS, 1000 + s.gives.size() + 1, At.of(x, y, z), "tnt", kg, -1), 0)); s.burst(tick + 1, 0, x, y, z, kg); }
    private static List<String> of(Game g, String what) { return g.history.keySet().stream().filter(k -> k.endsWith(what)).sorted().toList(); }

    /** What a charge throws out lies somewhere, what it crushes is in bits. */
    @Test
    void soilIsThrownOutAndLies() {
        Scene s = field("dug");
        s.gives.add(new Scene.Give(3, 0, Run.dug(1000, new long[]{At.of(0, -1, 0), At.of(1, -1, 0)}, new double[]{0, 0, 0, 6, 7, 0}, new boolean[]{true, false}), 0));
        Game g = play(s, Scene.laws());
        assertEquals(List.of("3 0 -1 0 BITS"), of(g, "BITS"));
        List<String> lies = of(g, "LAY");
        assertEquals(1, lies.size(), "" + g.history);
        assertEquals(0, g.at(At.of(1, -1, 0)).code());
        int x = Integer.parseInt(lies.getFirst().split(" ")[1]);
        assertTrue(x > 4 && x < 14, "6 m/s for 1.4 s: " + lies);
    }

    /** Leaves and grass near a charge are torn off when the front comes, those far off stay. */
    @Test
    void theFrontTearsLeavesAndGrass() {
        Scene s = field("leaves");
        for (int x = 2; x <= 40; x++) { s.set(x, 0, 0, GRASS); s.set(x, 4, 3, LEAVES); }
        s.burst(3, 0, 0, 0, 0, 19);
        Game g = play(s, Scene.laws());
        int grass = 0, leaves = 0;
        for (int x = 2; x <= 40; x++) { if (g.at(At.of(x, 0, 0)).code() == 0) grass = x; if (g.at(At.of(x, 4, 3)).code() == 0) leaves = x; }
        System.out.println("19 kg tear grass to " + grass + " m, leaves to " + leaves + " " + of(g, "BITS"));
        assertTrue(grass >= 2 && leaves > grass && leaves < 40);
    }

    /** A pit dug in sand fills from its sides until they lie as steep as sand does, as much one way as the other; in soil it stays. */
    @Test
    void sandSlidesIntoAPitAndSoilStands() {
        for (int of : new int[]{SAND, SOIL}) {
            Scene s = field("pit");
            s.until = 400;
            s.box(-20, 0, -20, 20, 7, 20, of);
            List<Long> pit = new java.util.ArrayList<>();
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = 1; y <= 7; y++) pit.add(At.of(x, y, z));
            boolean[] bits = new boolean[pit.size()];
            java.util.Arrays.fill(bits, true);
            s.gives.add(new Scene.Give(3, 0, Run.dug(1000, pit.stream().mapToLong(a -> a).toArray(), new double[3 * pit.size()], bits), 0));
            Game g = play(s, Scene.laws());
            int[][] top = new int[41][41];
            for (int x = -20; x <= 20; x++) for (int z = -20; z <= 20; z++) { int y = Scene.HIGH - 1; while (y >= 0 && g.at(At.of(x, y, z)).code() == 0) y--; top[x + 20][z + 20] = y; }
            StringBuilder b = new StringBuilder("pit in " + (of == SAND ? "sand" : "soil") + ", last change " + g.history.keySet().stream().mapToInt(k -> Integer.parseInt(k.split(" ")[0])).max().orElse(0) + ", slid " + of(g, "LAY").size());
            for (int z = 8; z <= 32; z += 2) { b.append('\n'); for (int x = 8; x <= 32; x++) b.append((char) ('0' + top[x][z] + 1)); }
            System.out.println(b);
            if (of == SOIL) { assertEquals(0, of(g, "LAY").size()); continue; }
            for (int x = 3; x < 38; x++) for (int z = 3; z < 38; z++) for (int k = 1; k <= 3; k++) {
                assertTrue(Math.abs(top[x][z] - top[x - k][z]) <= (k == 1 ? 1 : 2) && Math.abs(top[x][z] - top[x][z - k]) <= (k == 1 ? 1 : 2), b + "\nsteep at " + x + " " + z);
            }
        }
    }

    private static Scene beach() {
        Scene s = field("beach");
        s.until = 260;
        s.box(-12, 0, -12, 24, 4, 12, SAND);
        s.box(14, 5, -3, 18, 7, 3, BOARDS);
        for (int x = -10; x < 12; x += 3) s.set(x, 5, 4, GRASS);
        for (int k = 0; k < 3; k++) {
            List<Long> pit = new java.util.ArrayList<>();
            for (int x = 0; x < 4; x++) for (int z = -2; z <= 2; z++) for (int y = 1; y <= 4; y++) pit.add(At.of(x + 5 * k, y, z));
            boolean[] bits = new boolean[pit.size()];
            double[] way = new double[3 * bits.length];
            for (int i = 0; i < bits.length; i++) { bits[i] = i % 3 > 0; way[3 * i] = i % 5 - 2; way[3 * i + 1] = 6; way[3 * i + 2] = i % 7 - 3; }
            s.gives.add(new Scene.Give(3 + 9 * k, 0, Run.dug(2000 + k, pit.stream().mapToLong(a -> a).toArray(), way, bits), 0));
            s.burst(4 + 9 * k, 0, 2 + 5 * k, 6, 0, 3);
        }
        return s;
    }

    /** Three pits in sand beside a hut, one after the other: the same blocks whoever works first, on four threads, and after the lights went out. */
    @Test
    void slidingHangsOnNoOrder() throws Exception {
        Scene s = beach();
        Game first = Runs.settle(s);
        whole(first);
        Runs.End want = Runs.end(first);
        for (int k = 0; k < 4; k++) { Runs.End e = Runs.end(Trials.mixed(s, k, Wait.Rule.ALL, 40, 30, k % 2 == 0)); assertNull(e.against(want), "order " + k); assertTrue(e.whole()); }
        Game g = new Game(s, new Game.Ways(4, 10, 10, .05, .03, 200, false), Scene.laws(), Trials.engine(Wait.Rule.ALL, 4), new Drive());
        Runs.threads(g, 4, 500);
        assertNull(Runs.end(g).against(want), "threads");
        int all = Cuts.run(s, 5, Integer.MAX_VALUE, 0, "each").drive.writes;
        for (int k = 1; k < 7; k++) assertNull(Runs.end(Cuts.run(s, 5, all * k / 7, k, "each")).against(want), "cut " + k);
    }

    /** The same flown by the game: nothing is lost or twice, and it ends. */
    @Test
    void sandFlownOutsideComesBack() {
        Scene s = beach();
        int all = Outside.run(s, 1, 1 << 29).drive.writes;
        for (int k = 0; k < 4; k++) {
            Game g = Outside.run(s, k, 1 + all * k / 4);
            whole(g);
            assertTrue(g.engine.aloft().isEmpty());
        }
    }

    private static void tree(Scene s, int x, int z, int tall) {
        tall += 2;
        for (int y = tall - 3; y <= tall; y++) for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if (y < tall - 1 ? Math.abs(a) + Math.abs(b) < 4 : Math.abs(a) + Math.abs(b) < 2) if (s.blocks.getOrDefault(At.of(x + a, y, z + b), 0L) == 0) s.set(x + a, y, z + b, LEAVES);
        s.box(x, 2, z, x, tall - 1, z, LOG);
    }
    private static Scene wood(double kg) {
        Scene s = field("wood");
        s.until = 200;
        s.box(-30, 0, -30, 30, 1, 30, SOIL);
        for (int x = -24; x <= 24; x += 4) for (int z = -24; z <= 24; z += 4) tree(s, x, z, 5 + Math.floorMod(x * 7 + z * 3, 4));
        s.burst(3, 0, 2, 2, 2, kg);
        return s;
    }

    /** In a wood whose crowns touch each tree is asked by itself: near ones go over whole, with crown and roots, away from the charge; those farther off stand and keep their leaves but for what the front tears. */
    @Test
    void treesGoOverNearAndStandFarOff() {
        double last = 0;
        for (double kg : new double[]{19, 50, 450}) {
            Scene s = wood(kg);
            Laws l = Scene.outside();
            Game g = new Game(s, Game.Ways.PLAIN, l, new Engine(l), new Drive());
            java.util.Map<Write.Piece, Loose> flew = new java.util.LinkedHashMap<>();
            long t = System.nanoTime();
            while (g.engine.world() < 40) { g.tick(); do { while (g.engine.work()) { } } while (g.serve()); for (Loose p : g.engine.aloft()) flew.put(p.piece(), p); g.write(); }
            assertNull(g.engine.fault, () -> "" + java.util.Arrays.toString(g.engine.fault.getStackTrace()));
            double far = 0, near = 99;
            int down = 0;
            java.util.Set<Long> bodies = new java.util.HashSet<>();
            for (int x = -24; x <= 24; x += 4) for (int z = -24; z <= 24; z += 4) {
                double r = Math.hypot(x - 2, z - 2);
                boolean gone = g.at(At.of(x, 4, z)).code() == 0;
                if (gone) { far = Math.max(far, r); down++; } else near = Math.min(near, r);
            }
            for (Loose p : flew.values()) if (p.body() != 0) {
                bodies.add(p.body());
                double away = p.vx() * (At.x(p.body()) - 2) + p.vz() * (At.z(p.body()) - 2);
                assertTrue(away >= -1e-6, "toward the charge: " + p);
            }
            System.out.printf("%.0f kg in a wood: %d trees down, the farthest at %.0f m, the nearest that stands at %.0f m; %d went over whole, %d blocks flew; %.0f ms%n", kg, down, far, near, bodies.size(), flew.size(), (System.nanoTime() - t) / 1e6);
            assertTrue(far >= last);
            last = far;
        }
        assertTrue(last > 8 && last < 30, "450 kg: " + last);
    }

    /** A trunk whose foot is dug away comes down with its own leaves; the crowns that touch it lose none. */
    @Test
    void aCutTreeTakesItsOwnCrown() {
        Scene s = wood(1);
        s.gives.clear();
        s.gives.add(new Scene.Give(3, 0, Run.bored(1000, new long[]{At.of(0, 2, 0)}), 0));
        Laws l = Scene.outside();
        Game g = new Game(s, Game.Ways.PLAIN, l, new Engine(l), new Drive());
        java.util.Map<Write.Piece, Loose> flew = new java.util.LinkedHashMap<>();
        while (g.engine.world() < 20) { g.tick(); do { while (g.engine.work()) { } } while (g.serve()); for (Loose p : g.engine.aloft()) flew.put(p.piece(), p); g.write(); }
        assertNull(g.engine.fault);
        long wood = flew.values().stream().filter(p -> p.code() == LOG).count(), leaves = flew.values().stream().filter(p -> p.code() == LEAVES).count();
        int tall = 5, own = (int) s.blocks.entrySet().stream().filter(e -> e.getValue() == LEAVES && Math.abs(At.x(e.getKey())) + Math.abs(At.z(e.getKey())) < 2).count();
        System.out.println("cut: " + wood + " logs and " + leaves + " leaves come down, " + own + " of them hang right on the trunk");
        assertEquals(tall - 1, wood);
        assertTrue(leaves >= own && leaves < 60, leaves + " of " + own);
        assertEquals(1, flew.values().stream().map(Loose::body).distinct().count(), "one body");
        for (Loose p : flew.values()) assertTrue(Math.abs(At.x(p.piece().at())) <= 2 && Math.abs(At.z(p.piece().at())) <= 2, "" + p);
    }

    /** A charge on soil digs by the one law of craters, and two in one place dig deeper than one: the second finds the pit of the first. */
    @Test
    void aChargeDigsWhereItLies() {
        int[] gone = new int[2];
        for (int n = 1; n <= 2; n++) {
            Scene s = field("crater");
            s.box(-12, 0, -12, 12, 7, 12, SOIL);
            for (int k = 0; k < n; k++) lies(s, 3 + 20 * k, 0, 8, 0, 450);
            Game g = play(s, Scene.laws());
            assertNull(g.engine.fault);
            for (long at : s.blocks.keySet()) if (g.history.containsKey("3 " + At.x(at) + " " + At.y(at) + " " + At.z(at) + " TAKE") || n == 2 && g.history.keySet().stream().anyMatch(k -> k.endsWith(" " + At.x(at) + " " + At.y(at) + " " + At.z(at) + " TAKE"))) gone[n - 1]++;
            System.out.println(n + " of 450 kg dig " + gone[n - 1] + " blocks, the law " + ua.zentix.destruction.law.Crater.of(450, 0, 1).volume() + "; whole ones lie " + of(g, "LAY").size());
        }
        double law = ua.zentix.destruction.law.Crater.of(450, 0, 1).volume();
        assertTrue(gone[0] > .6 * law && gone[0] < 1.5 * law, gone[0] + " of " + law);
        assertTrue(gone[1] > gone[0]);
    }

    /** Forty charges over a field: each its own pit, and as large on average as the law has it. */
    @Test
    void noTwoPitsAreAlike() {
        Scene s = field("pits");
        s.land(-48, -48, 160, 160);
        s.box(0, 0, 0, 120, 3, 80, SOIL);
        for (int k = 0; k < 40; k++) lies(s, 3, 8 + k % 8 * 14, 4, 8 + k / 8 * 14, 150);
        Game g = play(s, Scene.laws());
        java.util.Map<String, Integer> shapes = new java.util.TreeMap<>();
        double gone = 0;
        for (int k = 0; k < 40; k++) {
            StringBuilder b = new StringBuilder();
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int y = 0; y < 4; y++) { int a = 8 + k % 8 * 14 + x, c = 8 + k / 8 * 14 + z; if (g.history.containsKey("3 " + a + " " + y + " " + c + " TAKE")) { gone++; b.append(x).append(y).append(z).append(' '); } }
            shapes.merge(b.toString(), 1, Integer::sum);
        }
        double law = ua.zentix.destruction.law.Crater.of(150, 0, 1).volume();
        System.out.println("150 kg dig " + gone / 40 + " blocks of " + law + ", " + shapes.size() + " shapes of 40");
        assertTrue(shapes.size() > 5, "" + shapes);
        assertEquals(law, gone / 40, .35 * law);
    }

    /** Played for as long as it takes, a minute of the world at most: an endless slide goes on for ever and shows itself by that alone. */
    private static Game ends(Scene s, Laws l, boolean flown) {
        Game g = new Game(s, Game.Ways.PLAIN, l, new Engine(l), new Drive());
        g.falls = flown;
        while (!g.over() && g.engine.world() < 1200) { g.tick(); do { while (g.engine.work()) { } } while (g.serve()); g.write(); }
        assertTrue(g.over(), "it never ends: " + g.history.size() + " writes");
        whole(g);
        return g;
    }
    private static void pit(Scene s, int x0, int x1, int z0, int z1, int y0, int y1) {
        List<Long> at = new java.util.ArrayList<>();
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = y0; y <= y1; y++) at.add(At.of(x, y, z));
        s.gives.add(new Scene.Give(3, 0, Run.bored(2000, at.stream().mapToLong(a -> a).toArray()), 0));
    }

    /** Sand over a claim's border, with grass at its foot that may not be broken: it stays where it is, and that is the end of it. */
    @Test
    void sandStaysWhereAGuardKeepsItsFoot() {
        for (boolean flown : new boolean[]{false, true}) {
            Scene s = field("border");
            s.box(-8, 0, -8, 0, 5, 8, SAND);
            for (int x = 1; x <= 6; x++) for (int z = -8; z <= 8; z++) s.set(x, 0, z, GRASS);
            s.keep(2, -8, 6, 8);
            // what held the slope goes: the sand over it has no lower place but among the kept grass
            pit(s, 0, 0, -3, 3, 1, 4);
            Game g = ends(s, flown ? Scene.outside() : Scene.laws(), flown);
            for (int x = 2; x <= 6; x++) for (int z = -8; z <= 8; z++) assertEquals(GRASS, g.at(At.of(x, 0, z)).code(), "kept grass at " + x + " " + z);
        }
    }

    /** Sand over soil over grass: the soil goes, the sand crushes the grass and lies there. */
    @Test
    void sandFallsOnGrassAndLies() {
        for (boolean flown : new boolean[]{false, true}) {
            Scene s = field("meadow");
            s.set(3, 0, 3, GRASS);
            s.set(3, 1, 3, SOIL);
            s.set(3, 2, 3, SAND);
            pit(s, 3, 3, 3, 3, 1, 1);
            Game g = ends(s, flown ? Scene.outside() : Scene.laws(), flown);
            assertEquals(SAND, g.at(At.of(3, 0, 3)).code());
        }
    }

    /** Random dunes with soil, grass, stores and claims in them, dug and blasted four times: whatever meets there, it comes to rest and the accounts close. */
    @Test
    void whateverSandMeetsItComesToRest() {
        java.util.stream.IntStream.range(0, 60).parallel().forEach(seed -> {
            for (boolean flown : new boolean[]{false, true}) {
                java.util.Random r = new java.util.Random(seed);
                Scene s = field("dunes " + seed);
                for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) {
                    int h = (int) (3 + 2 * Math.sin(x * .4 + seed) + 2 * Math.cos(z * .5 + seed)), top = r.nextInt(10);
                    for (int y = 0; y < h; y++) s.set(x, y, z, r.nextInt(6) == 0 ? SOIL : SAND);
                    if (top < 4) s.set(x, h, z, GRASS); else if (top == 4 && r.nextInt(6) == 0) s.set(x, h, z, STORE);
                }
                for (int k = 0; k < 2; k++) { int x = r.nextInt(16) - 8, z = r.nextInt(16) - 8; s.keep(x, z, x + 5, z + 5); }
                for (int k = 0; k < 2; k++) { int x = r.nextInt(14) - 7, z = r.nextInt(14) - 7; pit(s, x, x + 3, z, z + 3, 1, 5); }
                for (int k = 0; k < 2; k++) s.burst(36 + k * 15, 0, r.nextInt(14) - 7, 8, r.nextInt(14) - 7, 5 + r.nextInt(40));
                ends(s, flown ? Scene.outside() : Scene.laws(), flown);
            }
        });
    }

    private static void deep(Scene s, long tick, int x, int y, int z, double kg, double deep) {
        long deed = 1000 + s.gives.size() + 1;
        s.gives.add(new Scene.Give(tick, 0, Run.lies(FACTS, deed, At.of(x, y, z), "tnt", kg, 3, deep), kg));
        double out = Run.vents(FACTS, "tnt", kg, deep);
        if (out > 0) s.gives.add(new Scene.Give(tick + 1, 0, Run.burst(deed, At.of(x, y, z), "tnt", out), 0));
    }
    private static int top(Game g, int x, int z) { int y = Scene.HIGH - 1; while (y >= 0 && g.at(At.of(x, y, z)).code() == 0) y--; return y; }

    /** In the ground a charge digs by the law of its depth; so deep that nothing is thrown out, the ground over its hollow sinks, and what stands on it with it. */
    @Test
    void aChargeInTheGroundDigsAndDeeperItSinks() {
        for (double[] w : new double[][]{{200, 2}, {2000, 14}}) {
            Scene s = field("deep");
            s.box(-24, 0, -24, 24, 20, 24, SOIL);
            s.box(-1, 21, -1, 1, 23, 1, BRICK);
            deep(s, 3, 3, 21, 3, w[0], w[1]);
            Game g = play(s, Scene.laws());
            ua.zentix.destruction.law.Crater law = ua.zentix.destruction.law.Crater.of(w[0], w[1], 1);
            int low = 0, sunk = 0;
            StringBuilder b = new StringBuilder(w[0] + " kg " + w[1] + " m deep, bowl of the law " + law.radius() + " m, " + law.volume());
            for (int z = -12; z <= 18; z += 2) { b.append('\n'); for (int x = -14; x <= 20; x++) b.append((char) ('a' + Math.clamp(20 - top(g, x, z) + 3, 0, 25))); }
            for (int x = -20; x <= 23; x++) for (int z = -20; z <= 23; z++) { int d = 20 - top(g, x, z); if (d > 0) { sunk++; low = Math.max(low, d); } }
            System.out.println(b + "\n" + sunk + " columns lower, the lowest by " + low + "; thrown or fallen " + of(g, "LAY").size());
            assertTrue(sunk > 8 && low > 0, b + "");
            if (law.radius() == 0) assertTrue(g.history.keySet().stream().filter(k -> k.endsWith("LAY")).allMatch(k -> { String[] q = k.split(" "); return Math.hypot(Integer.parseInt(q[1]) - 3, Integer.parseInt(q[3]) - 3) < 9; }), "nothing is thrown out");
        }
    }

    /** One that has come through to a bunker bursts in there; the same charge where there is none breaks nothing of the like. */
    @Test
    void aChargeThatComesThroughBurstsInTheBunker() {
        int[] broken = new int[2];
        for (int k = 0; k < 2; k++) {
            Scene s = field("bunker");
            s.box(-20, 0, -20, 20, 19, 20, SOIL);
            for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) for (int y = 8; y <= 12; y++) s.blocks.remove(At.of(x, y, z));
            s.box(3, 8, -5, 3, 11, 5, BOARDS);
            // without a hollow in reach: the charge lies to the side, as deep in soil
            deep(s, 3, k == 0 ? 0 : 15, 20, 0, 60, 5);
            Game g = play(s, Scene.laws());
            for (int z = -5; z <= 5; z++) for (int y = 8; y <= 11; y++) if (g.at(At.of(3, y, z)).code() != BOARDS) broken[k]++;
        }
        System.out.println("60 kg 5 m deep break " + broken[0] + " of 44 boards in the bunker under them, " + broken[1] + " from 12 m beside it");
        assertTrue(broken[0] > 22 && broken[1] == 0);
    }

    /** Water takes the blast: a charge on its surface breaks the hut on the bank, the same charge deep in it does not, and none of it breaks anything that stands in the water. */
    @Test
    void waterTakesTheBlast() {
        int[] broken = new int[3];
        for (int k = 0; k < 3; k++) {
            Scene s = field("pond");
            s.box(-20, 0, -20, 20, 5, 20, SOIL);
            s.box(-6, 1, -6, 6, 5, 6, WATER);
            s.box(3, 1, -2, 3, 2, 2, BOARDS);
            s.house(8, -3, 7, 7, 1, BOARDS, BOARDS);
            java.util.Map<Long, Long> up = new java.util.HashMap<>();
            for (int x = 8; x < 15; x++) for (int z = -3; z < 4; z++) for (int y = 0; y < 8; y++) { Long v = s.blocks.remove(At.of(x, y, z)); if (v != null) up.put(At.of(x, y + 6, z), v); }
            s.blocks.putAll(up);
            s.box(8, 0, -3, 14, 5, 3, SOIL);
            s.gives.add(new Scene.Give(3, 0, Run.lies(FACTS, 1001, At.of(0, k == 0 ? 6 : k == 1 ? 5 : 1, 0), "tnt", 50, -1), 50));
            s.gives.add(new Scene.Give(4, 0, Run.burst(1001, At.of(0, k == 0 ? 6 : k == 1 ? 5 : 1, 0), "tnt", 50), 0));
            int had = 0;
            for (long v : s.blocks.values()) if (v == BOARDS) had++;
            Game g = play(s, Scene.laws());
            for (var e : s.blocks.entrySet()) if (e.getValue() == BOARDS && g.at(e.getKey()).code() != BOARDS) broken[k]++;
            for (int y = 1; y <= 2 && k == 2; y++) for (int z = -2; z <= 2; z++) assertEquals(BOARDS, g.at(At.of(3, y, z)).code());
            System.out.println("50 kg " + (k == 0 ? "over" : k == 1 ? "half a metre in" : "four and a half metres in") + " a pond: " + broken[k] + " of " + had + " boards go");
        }
        assertTrue(broken[0] > broken[1] && broken[1] > 0 && broken[2] == 0);
    }

    /** A tower of sand on a field of grass comes down as it does on bare ground, whatever tick it begins in: what was cleared for it is the way it goes. */
    @Test
    void sandGoesTheWayThatWasClearedForIt() {
        for (int t = 3; t < 11; t++) for (int on : new int[]{AIR, GRASS, WATER}) {
            Scene s = field("tower");
            if (on != AIR) s.box(-3, 0, -3, 9, on == WATER ? 6 : 0, 9, on);
            for (int y = 0; y < 5; y++) s.set(3, y, 3, y == 2 ? SOIL : SAND);
            s.gives.add(new Scene.Give(t, 0, Run.bored(2000, new long[]{At.of(3, 2, 3)}), 0));
            Game g = ends(s, Scene.laws(), false);
            assertNotEquals(SAND, g.at(At.of(3, 1, 3)).code(), "in tick " + t + " on " + on);
        }
    }

    /** A burst beside sand that lies in the next chunk, and holes in that sand long after: the same in any order of work. */
    @Test
    void sandBesideABuildingWaitsForItsBurst() {
        for (int t = 4; t < 8; t++) {
            java.util.Random r = new java.util.Random(t);
            Scene s = new Scene("walk " + t);
            s.land(-96, -64, 191, 95);
            int x0 = -4 - r.nextInt(4);
            s.box(x0, 0, 5, x0, 4, 5, BOARDS);
            s.box(x0, 5, 5, 31, 5, 5, BOARDS);
            s.box(32, 0, 2, 41, 5, 8, SAND);
            s.burst(10, 0, x0, 0, 3, 12);
            for (int q = 0; q < 14; q++) s.gives.add(new Scene.Give(40 + r.nextInt(110), 0, Run.bored(3000 + q, new long[]{At.of(35 + r.nextInt(5), 5 - r.nextInt(3), 2 + r.nextInt(7))}), 0));
            s.until = 200;
            s.back = 1;
            String want = null;
            for (int k = -1; k < 4; k++) {
                Engine e = new Engine(Scene.outside(), k < 0 ? Wait.Rule.NONE : Wait.Rule.ALL);
                e.late = true;
                if (k >= 0) { e.chance = new java.util.Random(k); e.latest = k % 2 == 1; }
                Game g = new Game(s, Game.Ways.PLAIN, Scene.outside(), e, new Drive());
                while (k >= 0 && e.world() < 190) g.tick();
                while (e.world() < s.until + 20 || !e.written()) { if (k < 0) { g.tick(); do { while (e.work()) { } } while (g.serve()); g.write(); } else { while (e.work()) g.serve(); g.serve(); g.tick(); } }
                assertNull(e.fault);
                String got = g.history + " " + g.end();
                if (k < 0) want = got; else assertEquals(want, got, "walk " + t + " order " + k);
            }
        }
    }
}
