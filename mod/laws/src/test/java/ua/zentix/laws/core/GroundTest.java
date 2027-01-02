package ua.zentix.laws.core;

import org.junit.jupiter.api.Test;
import ua.zentix.laws.run.Run;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static ua.zentix.laws.plain.PlainFacts.*;

/** Land, and what grows on it. */
class GroundTest {
    private static Scene field(String name) { Scene s = new Scene(name); s.land(-48, -48, 63, 63); s.until = 120; return s; }
    private static Game play(Scene s, Laws l) {
        Game g = new Game(s, Game.Ways.PLAIN, l, new Engine(l), new Drive());
        while (!g.over()) { g.tick(); do { while (g.engine.work()) { } } while (g.serve()); g.write(); }
        whole(g);
        return g;
    }
    private static void whole(Game g) { assertNull(g.engine.fault, () -> { java.io.StringWriter w = new java.io.StringWriter(); g.engine.fault.printStackTrace(new java.io.PrintWriter(w)); return w.toString(); }); assertTrue(Runs.end(g).whole(), () -> "" + Runs.end(g).count()); }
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
        for (int x = 2; x <= 40; x++) { s.set(x, 0, 0, PLANT); s.set(x, 4, 3, LEAVES); }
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
        for (int x = -10; x < 12; x += 3) s.set(x, 5, 4, PLANT);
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
}
