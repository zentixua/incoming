package ua.zentix.laws.core;

import org.junit.jupiter.api.Test;
import ua.zentix.laws.run.Run;

import java.util.*;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;
import static ua.zentix.laws.plain.PlainFacts.*;

/** What falls without a burst: blocks taken, blocks that have weakened, what is put on top. */
class HoldTest {
    private static final long DEED = 77;

    private static Scene scene() {
        Scene s = new Scene("hold");
        s.land(-48, -48, 63, 63);
        s.until = 200;
        s.back = 10;
        return s;
    }
    /** A floor of these, 7 wide and 3 deep, on a log under each corner. */
    private static Scene table(int floor) {
        Scene s = scene();
        for (int x : new int[]{0, 6}) for (int z : new int[]{0, 2}) s.box(x, 0, z, x, 2, z, LOG);
        s.box(0, 3, 0, 6, 3, 2, floor);
        return s;
    }
    private static Game game(Scene s) { return new Game(s, Game.Ways.PLAIN, Scene.laws(), new Engine(Scene.laws()), new Drive()); }
    private static void ticks(Game g, int n) { for (; n > 0; n--) { g.tick(); do { while (g.engine.work()) { } } while (g.serve()); g.write(); } }
    private static void over(Game g) { while (!g.over()) ticks(g, 1); assertEquals(0, g.engine.faults, () -> "" + g.engine.fault); for (long v : g.engine.audit()) assertEquals(0, v); }
    private static void sets(Game g, long at, int to) { int was = g.at(at).code(); Held now = to == 0 ? Held.NOTHING : new Held(to, null); g.journal.hear(new Line.Set(at, was, now, 0)); g.set(at, now); }
    private static long[] box(int x0, int y0, int z0, int x1, int y1, int z1) { LongStream.Builder b = LongStream.builder(); for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) b.add(At.of(x, y, z)); return b.build().toArray(); }
    private static long took(Game g, int y) { return g.history.keySet().stream().filter(k -> k.endsWith("TAKE") && Integer.parseInt(k.split(" ")[2]) == y).count(); }

    /** Taken by name, two far apart in one tick: what stood on them comes down; what somebody else took between them in that tick is his own affair. */
    @Test
    void whatIsNamedIsJudgedAndNothingBeside() {
        Scene s = table(BOARDS);
        for (int x = 20; x <= 26; x += 6) for (int z : new int[]{0, 2}) s.box(x, 0, z, x, 2, z, LOG);
        s.box(20, 3, 0, 26, 3, 2, BOARDS);
        Game g = game(s);
        ticks(g, 3);
        long[] mine = {At.of(0, 1, 0), At.of(0, 1, 2), At.of(6, 1, 0), At.of(6, 1, 2)};
        for (long a : mine) sets(g, a, 0);
        for (int x = 20; x <= 26; x += 6) for (int z : new int[]{0, 2}) sets(g, At.of(x, 1, z), 0);
        g.journal.hear(new Line.Give(0, Run.took(DEED, mine, false)));
        over(g);
        assertEquals(21, took(g, 3));
        assertTrue(g.history.keySet().stream().noneMatch(k -> Integer.parseInt(k.split(" ")[1]) >= 20), () -> "" + g.history);
    }

    /** A post mined out of a house that was just shaken is a loss like any other; out of one nobody has touched it is none, whatever goes on elsewhere. */
    @Test
    void whoMinesInAShakenHouseIsJudged() {
        for (boolean shaken : new boolean[]{false, true}) {
            Scene s = table(BOARDS);
            s.set(3, 4, 1, GLASS);
            // something is under way all the time
            for (int t = 5; t < 120; t += 4) s.burst(t, 0, 50, 0, 50, .1);
            Game g = game(s);
            ticks(g, 3);
            if (shaken) { sets(g, At.of(3, 4, 1), 0); g.journal.hear(new Line.Give(0, Run.took(DEED, new long[]{At.of(3, 4, 1)}, false))); }
            ticks(g, 20);
            assertEquals(0, took(g, 3));
            for (long a : new long[]{At.of(0, 1, 0), At.of(0, 1, 2), At.of(6, 1, 0), At.of(6, 1, 2)}) sets(g, a, 0);
            over(g);
            assertEquals(shaken ? 21 : 0, took(g, 3));
        }
    }

    /** A thousand blocks dug out of and built into three houses, a bridge and a mound while something goes on all the time elsewhere: nothing falls, for nobody has shaken them. */
    @Test
    void whoWorksOnHisHouseIsLeftAlone() {
        Scene s = scene();
        s.house(0, 0, 9, 9, 2, BOARDS, BOARDS);
        s.house(12, 0, 9, 9, 2, BRICK, CONCRETE);
        s.house(0, 14, 9, 9, 1, STONE, BOARDS);
        for (int x = 14; x <= 34; x += 10) s.box(x, 0, 20, x, 4, 22, STONE);
        s.box(12, 5, 20, 36, 5, 22, STONE);
        s.until = 320;
        for (int t = 5; t < 300; t += 4) s.burst(t, 0, 55, 0, 55, .1);
        Game g = game(s);
        ticks(g, 4);
        Random r = new Random(5);
        for (int k = 0; k < 290; k++) { g.player(r); ticks(g, 1); }
        over(g);
        assertTrue(g.hands > 350, g.hands + " times a hand was in it");
        assertTrue(g.history.keySet().stream().noneMatch(k -> k.endsWith("TAKE")), () -> g.history.toString());
    }

    /** A fire takes one post after the other: a house that is awake remembers each, and all together are too many. */
    @Test
    void whatBurnsThroughOneByOneIsAddedUp() {
        Game g = game(table(BOARDS));
        ticks(g, 3);
        long[] posts = {At.of(0, 1, 0), At.of(0, 1, 2), At.of(6, 1, 0), At.of(6, 1, 2)};
        for (long a : posts) { sets(g, a, 0); g.journal.hear(new Line.Give(0, Run.took(DEED, new long[]{a}, true))); ticks(g, 3); }
        over(g);
        assertEquals(21, took(g, 3));
    }

    /** Who wants nothing to come down takes the posts of a shaken house: its floor hangs, and hangs on when something else comes to it later. */
    @Test
    void whoSparesFallsHasNothingFallInAShakenHouse() {
        for (boolean spares : new boolean[]{false, true}) {
            Scene s = table(BOARDS);
            s.set(3, 4, 1, GLASS);
            for (int t = 5; t < 120; t += 4) s.burst(t, 0, 50, 0, 50, .1);
            Game g = game(s);
            ticks(g, 3);
            sets(g, At.of(3, 4, 1), 0);
            g.journal.hear(new Line.Give(0, Run.took(DEED, new long[]{At.of(3, 4, 1)}, false)));
            ticks(g, 10);
            long[] posts = {At.of(0, 1, 0), At.of(0, 1, 2), At.of(6, 1, 0), At.of(6, 1, 2)};
            for (long a : posts) sets(g, a, 0);
            if (spares) g.journal.hear(new Line.Holds(78));
            g.journal.hear(new Line.Give(0, Run.took(78, posts, false)));
            ticks(g, 10);
            g.journal.hear(new Line.Give(0, Run.asks(DEED, new long[]{At.of(3, 3, 1)})));
            over(g);
            assertEquals(spares ? 0 : 21, took(g, 3));
        }
    }

    /** With nothing under way the clock stands. Who digs then, in a house that was shaken an hour ago, is not asked for it, not now and not when something happens to it later. */
    @Test
    void whatIsDugAtRestIsAsFound() {
        Scene s = table(BOARDS);
        s.set(3, 4, 1, GLASS);
        Game g = game(s);
        ticks(g, 3);
        sets(g, At.of(3, 4, 1), 0);
        g.journal.hear(new Line.Give(0, Run.took(DEED, new long[]{At.of(3, 4, 1)}, false)));
        ticks(g, 5);
        assertTrue(g.engine.still(), "for a look alone nobody is kept busy");
        g.journal.hear(new Line.Sleeps());
        for (long a : new long[]{At.of(0, 1, 0), At.of(0, 1, 2), At.of(6, 1, 0), At.of(6, 1, 2)}) sets(g, a, 0);
        ticks(g, 5);
        assertTrue(g.engine.still(), "something waits for the next event");
        g.journal.hear(new Line.Give(0, Run.asks(DEED, new long[]{At.of(3, 3, 1)})));
        over(g);
        assertEquals(0, took(g, 3));
    }

    /** A mod has said something for a minute, so the clock goes on at rest and nobody works: the look at the shaken house comes due, and the server fell over it ten seconds later. */
    @Test
    void theClockMayGoOnAtRest() {
        Scene s = table(BOARDS);
        s.set(3, 4, 1, GLASS);
        Game g = game(s);
        ticks(g, 3);
        sets(g, At.of(3, 4, 1), 0);
        g.journal.hear(new Line.Give(0, Run.took(DEED, new long[]{At.of(3, 4, 1)}, false)));
        ticks(g, 5);
        assertTrue(g.engine.still());
        for (int k = 0; k < 200; k++) g.journal.hear(new Line.Tick());
        assertFalse(g.engine.still(), "the look is due");
        g.journal.hear(new Line.Sleeps());
        assertTrue(g.engine.still());
        ticks(g, 5);
        assertEquals(0, took(g, 3));
    }

    /** Of sixty bridges these went wrong. Stone is put on one end of a bridge that has lost posts while something hits the other, all in one tick: whichever of the two is come to first, the stone is no part of what hangs together there. */
    @Test
    void whatIsPutOnTopIsNoPartOfItInWhateverOrderTheTickIsWorked() {
        for (long seed : new long[]{1, 16, 37, 38, 43, 44}) {
            Set<String> want = bridge(seed, true, 0);
            for (long order = 0; order < 4; order++) assertEquals(want, bridge(seed, false, order), "bridge " + seed + ", order " + order);
        }
    }
    private static Set<String> bridge(long seed, boolean together, long order) {
        Random dice = new Random(seed);
        Scene s = scene();
        for (int x = 0; x <= 40; x += 5) for (int z = 0; z < 3; z += 2) s.box(x, 0, z, x, 2, z, LOG);
        s.box(0, 3, 0, 40, 3, 2, BOARDS);
        Engine e = new Engine(Scene.laws());
        e.together = together;
        if (order > 0) e.chance = new Random(order);
        Game g = new Game(s, Game.Ways.PLAIN, Scene.laws(), e, new Drive());
        ticks(g, 3);
        for (int k = 3 + dice.nextInt(4); k > 0; k--) {
            long p = At.of(5 * dice.nextInt(9), 1, 2 * dice.nextInt(2));
            if (g.at(p).code() == 0) continue;
            sets(g, p, 0);
            g.journal.hear(new Line.Give(0, Run.took(70 + k, new long[]{p}, false)));
            ticks(g, 1 + dice.nextInt(6));
        }
        int on = 38 - dice.nextInt(3), hit = dice.nextInt(12), high = 1 + dice.nextInt(3);
        for (int y = 4; y < 4 + high; y++) for (int z = 0; z < 3; z++) if (g.at(At.of(on, 3, z)).code() != 0) sets(g, At.of(on, y, z), STONE);
        g.journal.hear(new Line.Give(0, Run.touched(DEED, At.of(on, 3, 0), At.of(on, 20, 2))));
        g.journal.hear(new Line.Give(0, Run.knock(DEED + 1, At.of(hit, 3, 1), 3, 3000, 100, 5)));
        over(g);
        return new TreeSet<>(g.history.keySet());
    }

    /** Somebody mends a shaken house and takes a board every second: ten seconds after the shaking it is his own again, however long he works. */
    @Test
    void workDoesNotKeepAHouseAwake() {
        Scene s = table(BOARDS);
        s.set(3, 4, 1, GLASS);
        for (int x = 0; x <= 6; x++) s.set(x, 4, 0, GLASS);
        for (int t = 5; t < 420; t += 4) s.burst(t, 0, 50, 0, 50, .1);
        s.until = 450;
        Game g = game(s);
        ticks(g, 3);
        sets(g, At.of(3, 4, 1), 0);
        g.journal.hear(new Line.Give(0, Run.took(DEED, new long[]{At.of(3, 4, 1)}, false)));
        for (int k = 0; k < 15; k++) { ticks(g, 20); long a = At.of(k % 7, 4, 0); sets(g, a, g.at(a).code() == 0 ? GLASS : 0); }
        for (long a : new long[]{At.of(0, 1, 0), At.of(0, 1, 2), At.of(6, 1, 0), At.of(6, 1, 2)}) sets(g, a, 0);
        over(g);
        assertEquals(0, took(g, 3));
    }

    /** What fire has left of the posts: most of it bears, a trace does not; the same number said of another block means nothing; and it is known after a stop. */
    @Test
    void whatHasBurntThinBearsLess() {
        long[] at = {At.of(0, 1, 0), At.of(0, 1, 2), At.of(6, 1, 0), At.of(6, 1, 2)};
        for (int code : new int[]{LOG, BRICK}) for (boolean stop : new boolean[]{false, true}) {
            Game g = game(table(STONE));
            ticks(g, 3);
            weak(g, at, code, .8f);
            ticks(g, 30);
            assertEquals(0, took(g, 3), "four fifths bear it");
            if (stop) { g.stop(); g.again(new Engine(Scene.laws())); assertEquals(.8f, Run.weak(g.engine.rule(5)).get(at[0]).getValue()); }
            weak(g, at, code, .001f);
            over(g);
            assertEquals(code == LOG ? 21 : 0, took(g, 3));
        }
    }
    private static void weak(Game g, long[] at, int code, float left) {
        int[] c = new int[at.length];
        float[] l = new float[at.length];
        Arrays.fill(c, code);
        Arrays.fill(l, left);
        g.journal.hear(new Line.Rule(5, Run.weak(DEED, at, c, l)));
        g.journal.hear(new Line.Give(0, Run.asks(DEED, at)));
    }

    /** A little put on a floor is borne; a heap of stone breaks it and comes down with it; nobody says so: it stands, as the game has it. */
    @Test
    void whatIsPutOnTopWeighs() {
        for (int high : new int[]{1, 12}) for (boolean says : new boolean[]{false, true}) {
            Game g = game(table(BOARDS));
            ticks(g, 3);
            for (long a : box(3, 4, 0, 3, 3 + high, 2)) sets(g, a, STONE);
            if (says) g.journal.hear(new Line.Give(0, Run.touched(DEED, At.of(0, 0, 0), At.of(6, 20, 2))));
            over(g);
            long floor = took(g, 3), heap = g.history.keySet().stream().filter(k -> k.endsWith("TAKE") && Integer.parseInt(k.split(" ")[2]) > 3).count();
            if (!says || high == 1) assertEquals(0, floor + heap, high + " " + says);
            else { assertTrue(floor > 0, "it bears them all"); assertEquals(36, heap, "some of the heap hangs"); }
        }
    }

    /** Rubble that was flown there and set down without a blow weighs on the floor it lies on: a little is borne, a heap is not; and the heap falls on when its floor goes. */
    @Test
    void rubbleWeighsOnWhatItLiesOn() {
        for (int high : new int[]{1, 12}) {
            Scene s = table(BOARDS);
            // the heap stands far away on one post and is carried over
            s.box(30, 1, 0, 32, high, 0, STONE);
            s.set(31, 0, 0, LOG);
            Game g = new Game(s, Game.Ways.PLAIN, Scene.outside(), new Engine(Scene.outside()), new Drive());
            ticks(g, 3);
            sets(g, At.of(31, 0, 0), 0);
            g.journal.hear(new Line.Give(0, Run.took(DEED, new long[]{At.of(31, 0, 0)}, false)));
            ticks(g, 3);
            List<Loose> up = g.engine.aloft();
            assertEquals(3 * high, up.stream().filter(l -> l.code() == STONE).count());
            for (Loose l : up) g.journal.hear(new Line.Give(0, Run.landed(l, At.of(3, At.y(l.piece().at()) + 3, At.x(l.piece().at()) - 30))));
            ticks(g, 40);
            assertEquals(0, g.engine.faults, () -> "" + g.engine.fault);
            List<Loose> down = g.engine.aloft();
            long floor = down.stream().filter(l -> At.y(l.piece().at()) == 3).count();
            if (high == 1) assertEquals(0, down.size());
            else { assertTrue(floor > 0, "it bears them all"); assertEquals(36, down.stream().filter(l -> l.code() == STONE).count(), "some of the heap hangs"); }
            for (long v : g.engine.audit()) assertEquals(0, v);
        }
    }
}
