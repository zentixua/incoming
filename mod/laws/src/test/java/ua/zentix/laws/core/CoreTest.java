package ua.zentix.laws.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static ua.zentix.laws.plain.PlainFacts.FENCE;
import static ua.zentix.laws.plain.PlainFacts.GRASS;
import static org.junit.jupiter.api.Assertions.*;

/** A few runs of each line of the mark (docs/design/laws/laws-core.md); the whole of it: {@code ./gradlew :laws:trial --args="Trials order -9 0 20"} and the others in {@code laws/trials.sh}. Scenes: {@link Scene#of}. */
class CoreTest {
    private static void same(String what, Game g, Runs.End want) {
        Runs.End e = Runs.end(g);
        assertNull(e.against(want), what);
        assertTrue(e.whole(), () -> what + ": the sum does not close: " + e.count() + ", chests lost " + e.lost() + ", twice " + e.twice());
    }

    /** Shuffled input, order of work by chance or the worst there is, guards and disk that answer late. */
    @ParameterizedTest @ValueSource(ints = {-3, -4, -5, -6, -8})
    void sameInAnyOrder(int scene) {
        Scene s = Scene.of(scene, 0, 0);
        Runs.End want = Runs.end(Runs.settle(s));
        for (int k = 0; k < 3; k++) same(s.name + " " + k, Trials.mixed(s, k, Wait.Rule.ALL, 40, 30, k % 2 == 0), want);
    }

    @Test
    void sameOnFourThreads() throws Exception {
        Scene s = Scene.of(-4, 0, 0);
        Runs.End want = Runs.end(Runs.settle(s));
        Game g = new Game(s, new Game.Ways(4, 10, 10, .05, .03, 200, false), Scene.laws(), Trials.engine(Wait.Rule.ALL, 4), new Drive());
        Runs.threads(g, 4, 500);
        same(s.name, g, want);
    }

    @Test
    void goesOnAfterAStop() {
        Scene s = Scene.of(-4, 0, 0);
        Runs.End want = Runs.end(Runs.settle(s));
        for (int at : new int[]{7, 58, 60, 130}) same(s.name + " stopped at " + at, Cuts.stopped(s, at, at), want);
    }

    @Test
    void goesOnAfterTheLightsWentOut() {
        Scene s = Scene.of(-5, 0, 0);
        Runs.End want = Runs.end(Runs.settle(s));
        int all = Cuts.run(s, 5, Integer.MAX_VALUE, 0, "each").drive.writes;
        Random r = new Random(1);
        for (int k = 0; k < 12; k++) { int cut = 1 + r.nextInt(all); same(s.name + " cut before write " + cut + " of " + all, Cuts.run(s, 5, cut, k, "each"), want); }
    }

    /** What the game flies and tells back is there once, whenever the lights go out. */
    @Test
    void whatIsFlownOutsideComesBack() {
        Scene s = Scene.of(-5, 0, 0);
        int all = Outside.run(s, 1, 1 << 29).drive.writes;
        for (int k = 0; k < 8; k++) {
            Game g = Outside.run(s, k, 1 + all * k / 8);
            Runs.End e = Runs.end(g);
            assertTrue(e.whole() && g.engine.aloft().isEmpty(), () -> e.count() + ", off " + e.off() + ", chests lost " + e.lost() + ", twice " + e.twice());
            assertTrue(g.struck > 0 || g.history.keySet().stream().anyMatch(q -> q.endsWith("BITS")));
        }
    }

    /** The rule of waiting taken out: a check that does not notice it proves nothing. */
    @Test
    void noticesWhenNobodyWaits() {
        Scene s = Scene.of(-4, 0, 0);
        Runs.End want = Runs.end(Runs.settle(s));
        int seen = 0;
        for (int k = 0; k < 4; k++) { try { if (Runs.end(Trials.mixed(s, k, Wait.Rule.NONE, 20, 20, true)).against(want) != null) seen++; } catch (RuntimeException e) { seen++; } }
        assertTrue(seen > 0);
    }

    /** Pieces fell on land nobody had made; when the game makes it there is a hill where they lie, and nobody says so. */
    @Test
    void landMadeLateMayBeFull() {
        Scene s = Attack.scene("edge", 0, 0, 0);
        Game g = new Game(s, new Game.Ways(1, 5, 5, .05, .03, 1 << 30, false), Scene.laws(), Trials.engine(Wait.Rule.ALL, 1), new Drive());
        g.hills = 4;
        Runs.mixed(g, new Random(1), 20);
        Runs.End e = Runs.end(g);
        assertTrue(e.whole(), () -> "" + e.count());
        assertTrue(g.history.values().stream().anyMatch(v -> v.startsWith("GONE")), "nothing came to land on the hill");
    }

    /** The disk still has the save before the last when the lights go out, though the land was handed over anew meanwhile. */
    @Test
    void anOlderCopyOnTheDiskIsBroughtForward() {
        Unsaved u = new Unsaved();
        long at = At.of(3, 5, 7), chunk = At.chunk(at);
        Ground land = new Sections(0, new int[][]{new int[4096]});
        u.hear(new Line.Land(chunk, 5, null, land));
        u.hear(new Line.Set(at, 0, new Held(4, null), 5));
        u.hear(new Line.Saving(chunk, 6, false));
        u.hear(new Line.Land(chunk, 6, null, land));
        assertEquals(java.util.List.of(new Unsaved.Op(at, new Held(4, null))), u.forward(chunk, 5).ops());
        assertTrue(u.forward(chunk, 6).ops().isEmpty());
        u.hear(new Line.Land(chunk, 6, () -> new byte[]{1}, land));
        assertArrayEquals(new byte[]{1}, u.forward(chunk, 5).whole().bytes());
        u.saved(chunk, 6, false);
        assertNull(u.forward(chunk, 5));
    }

    /** Land the game had without us counts as it is found: nothing is brought forward to it, and what had broken out of it is not dropped again. */
    @Test
    void landPlayedWithoutUsIsKnownAndLeftAsItIs() {
        Unsaved u = new Unsaved();
        long at = At.of(3, 5, 7), chunk = At.chunk(at), beside = At.of(20, 5, 7), other = At.chunk(beside);
        u.hear(new Line.Present(chunk, true, 5));
        assertFalse(u.strange(chunk, 5));
        assertTrue(u.strange(chunk, 6), "a save nobody told of");
        assertFalse(u.strange(other, 6), "land nobody ever spoke of");
        Write.Piece p = new Write.Piece(at, 2);
        u.hear(new Line.Saving(other, 1, true));
        u.hear(new Line.Wrote(new Write.Key(9, beside, Write.What.DROP, p), Write.How.DONE, new Held(4, null)));
        assertEquals(1, u.dropped(other, 1).size());
        u.hear(new Line.Found(chunk, 6, 3));
        assertTrue(u.dropped(other, 1).isEmpty());
        assertFalse(u.strange(chunk, 6));
        u.hear(new Line.Present(other, true, 2));
        u.hear(new Line.Rests());
        assertFalse(u.strange(other, 3), "at rest the game saves without a word");
    }

    /** A mod may fill a chunk in one tick. It took minutes when each block made the page anew. */
    @Test
    void aChunkFilledInOneTickIsOneChange() {
        Laws l = Scene.laws();
        Engine e = new Engine(l);
        long c = At.chunk(0, 0);
        e.hear(new Line.Land(c, 0, null, new Sections(0, new int[][]{null})));
        while (e.work()) { }
        for (int i = 0; i < 4096; i++) e.hear(new Line.Set(At.out(c, 2048 << 8 | i), 0, new Held(4, null), 0));
        e.hear(new Line.Tick());
        for (int i = 0; i < 4096; i++) e.hear(new Line.Set(At.out(c, 2048 << 8 | i), 4, Held.NOTHING, 0));
        e.hear(new Line.Tick());
        assertEquals(2, e.world());
    }

    /** Said ahead it is worked ahead: at its moment the building's law has nothing left to do, and the end is the one of a run in which nothing was foreseen. */
    @Test
    void whatIsSaidAheadIsWorkedAhead() {
        Runs.End[] end = new Runs.End[2];
        for (int k = 0; k < 2; k++) {
            Scene s = new Scene("ahead");
            s.land(-48, -48, 63, 63);
            s.house(0, 0, 7, 6, 1, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS);
            s.burst(5, 40, 3, 0, -2, 2);
            // somebody mends the wall after it was worked
            s.change(20, 0, 1, 0, ua.zentix.laws.plain.PlainFacts.BRICK);
            s.until = 120;
            ua.zentix.laws.run.Answers known = new ua.zentix.laws.run.Answers();
            Laws l = new ua.zentix.laws.run.Run(ua.zentix.destruction.law.Doors.with(new ua.zentix.laws.plain.PlainFacts()), 0, Scene.HIGH, known);
            Engine e = new Engine(l);
            e.late = k == 0;
            Game g = new Game(s, new Game.Ways(1, 0, 0, 0, 0, 1 << 30, true), l, e, new Drive());
            long worked = 0;
            while (!g.over()) {
                g.tick();
                // there is no hurry, so what may be looked at again is
                for (int q = 0; q < 200 && e.world() < 45; q++) { while (e.work()) { } if (e.world() == 44 && !e.late) java.util.concurrent.locks.LockSupport.parkNanos(10_000_000); }
                while (e.work()) { }
                if (e.world() == 44) worked = known.worked;
                if (e.world() == 47) { assertEquals(k == 0 ? 0 : 2, worked, "before the moment"); assertEquals(k == 0 ? 1 : 2, known.worked, "at it"); }
            }
            end[k] = Runs.end(g);
            assertTrue(end[k].whole());
        }
        assertNull(end[1].against(end[0]));
    }

    /** What lies on a house is none of it: a second charge finds the house it was and not one with its own rubble built in; and what lies on a block that goes comes down. */
    @Test
    void rubbleIsNoPartOfTheHouse() {
        Scene s = new Scene("rubble");
        s.land(-48, -48, 63, 63);
        s.house(0, 0, 9, 8, 1, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS);
        s.burst(3, 0, 4, 0, -2, 2);
        s.burst(100, 0, 4, 0, -2, 2);
        s.until = 220;
        List<Integer> awake = new ArrayList<>();
        Laws l = Scene.laws();
        Engine e = new Engine(l);
        Game g = new Game(s, Game.Ways.PLAIN, l, e, new Drive());
        long laid = 0;
        while (!g.over()) {
            g.tick();
            do { while (e.work()) { } } while (g.serve());
            g.write();
            if (e.world() == 99 || e.world() == 105) e.kept(At.chunk(0, 0)).forEach(k -> awake.add(Bytes.of(k::write).length));
            if (e.world() == 99) laid = g.history.keySet().stream().filter(k -> k.endsWith("LAY")).count();
        }
        assertTrue(laid > 3, "nothing lay there");
        assertEquals(2, awake.size(), "one building, awake all the time");
        for (String b : g.end().split("\n")) {
            String[] p = b.split(" ");
            if (p[0].equals("items") || p[1].equals("0")) continue;
            // no piece of wood is left in the air with nothing at any side
            int x = Integer.parseInt(p[0]), y = Integer.parseInt(p[1]), z = Integer.parseInt(p[2]);
            boolean holds = false;
            for (String q : g.end().split("\n")) { String[] o = q.split(" "); if (!o[0].equals("items") && Math.abs(Integer.parseInt(o[0]) - x) + Math.abs(Integer.parseInt(o[1]) - y) + Math.abs(Integer.parseInt(o[2]) - z) == 1) { holds = true; break; } }
            assertTrue(holds, b);
        }
    }

    /** A player clears a piece away and builds with the same block there: that is a wall again and no rubble. */
    @Test
    void whatAPlayerBuildsIsNoRubble() {
        Scene s = new Scene("mended");
        s.land(-48, -48, 63, 63);
        s.house(0, 0, 9, 8, 1, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS);
        s.burst(3, 0, 4, 0, -2, 2);
        s.until = 150;
        Laws l = Scene.laws();
        Engine e = new Engine(l);
        Game g = new Game(s, Game.Ways.PLAIN, l, e, new Drive());
        while (!g.over()) { g.tick(); do { while (e.work()) { } } while (g.serve()); g.write(); }
        String[] p = g.history.keySet().stream().filter(k -> k.endsWith("LAY")).findFirst().orElseThrow().split(" ");
        long at = At.of(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
        int code = g.at(at).code();
        assertTrue(e.loose(at, code, e.world() + 1));
        e.hear(new Line.Set(at, code, Held.NOTHING, 0));
        e.hear(new Line.Tick());
        e.hear(new Line.Set(at, 0, new Held(code, null), 0));
        assertFalse(e.loose(at, code, e.world() + 1));
        assertTrue(e.loose(at, code, e.world() - 2), "as it was before");
    }

    private static Game hut(Laws l, Engine e) {
        Scene s = new Scene("hut");
        s.land(-48, -48, 63, 63);
        s.house(0, 0, 7, 6, 1, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS);
        s.burst(3, 30, 3, 0, -2, 2);
        s.until = 150;
        return new Game(s, new Game.Ways(1, 0, 0, 0, 0, 1 << 30, true), l, e, new Drive());
    }

    /** What was said ahead and is called off has not happened, worked ahead or not; said again elsewhere it has moved, and the log says so after a cut too. */
    @Test
    void whatIsCalledOffDoesNotCome() {
        for (boolean moves : new boolean[]{false, true}) {
            Laws l = Scene.laws();
            Engine e = new Engine(l);
            Game g = hut(l, e);
            while (e.world() < 20) { g.tick(); while (e.work()) { } }
            g.journal.hear(new Line.Off(1000));
            if (moves) g.journal.hear(new Line.Give(5, ua.zentix.laws.run.Run.burst(1000, At.of(40, 0, 40), "tnt", 2)));
            g.journal.sure();
            Engine again = new Engine(Scene.laws());
            new Journal(g.drive, Scene.laws(), again).close();
            assertEquals(e.idle(), again.idle());
            assertEquals(!moves, e.idle());
            while (!g.over()) { g.tick(); while (e.work()) { } }
            assertTrue(g.history.isEmpty(), () -> "" + g.history);
            assertEquals(moves ? -2_000_000 : 0, e.books.has(Holder.GIVEN, Holder.KG));
        }
    }

    /** A charge that touches a wall and the ground crushes what it touches: in bits, both of them, and what is over the hole is asked. */
    @Test
    void whatAChargeTouchesIsCrushed() {
        Laws l = Scene.laws();
        Engine e = new Engine(l);
        Game g = hut(l, e);
        g.scene.gives.clear();
        g.scene.gives.add(new Scene.Give(3, 0, ua.zentix.laws.run.Run.bored(1000, new long[]{At.of(2, 0, 0), At.of(2, 1, 0), At.of(3, 0, 0), At.of(3, -1, -1)}), 0));
        while (!g.over()) { g.tick(); while (e.work()) { } }
        assertEquals(List.of("3 2 0 0 BITS", "3 2 1 0 BITS", "3 3 -1 -1 BITS"), g.history.keySet().stream().filter(k -> k.endsWith("BITS")).sorted().toList(), "and the door has nothing to crush: " + g.history);
        assertTrue(Runs.end(g).whole(), () -> "" + Runs.end(g).count());
    }

    /** Two huts shaken each by a charge of its own, then one between them: they are asked as one, and what each has lost by then is not forgotten, or what is left would count as built so and nothing that hangs or stands on too little would ever fall. */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void housesAskedTogetherStayAsTheyWereFound(boolean one) {
        Scene s = new Scene("two");
        s.land(-64, -64, 79, 79);
        for (int x : new int[]{0, 11}) s.house(x, 0, 7, 7, 1, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS);
        s.burst(3, 0, 3, 0, -2, 1);
        // or the other has not been touched yet
        if (!one) s.burst(3, 0, 14, 0, -2, 1);
        s.burst(20, 0, 9, 0, 3, 2);
        s.until = 40;
        Engine e = new Engine(Scene.laws());
        Game g = new Game(s, Game.Ways.PLAIN, Scene.laws(), e, new Drive());
        java.util.function.Supplier<Set<Long>> lost = () -> {
            Set<Long> l = new java.util.TreeSet<>();
            for (long c : s.chunks) for (Laws.Kept k : e.kept(c)) k.goes((deed, at, tick) -> { if (tick < 20) l.add(at); });
            return l;
        };
        Set<Long> first = Set.of();
        while (e.world() < 40) {
            g.tick();
            do { while (e.work()) { } } while (g.serve());
            if (e.world() == 19) first = lost.get();
        }
        assertTrue(first.stream().anyMatch(a -> At.x(a) < 9) && (one || first.stream().anyMatch(a -> At.x(a) > 9)), "they have lost something");
        assertEquals(first, lost.get());
    }

    /** What is due comes in portions in the order of the event, all of it to land that is there; a debt elsewhere is not even looked at, for it may wait for days beside everything that happens meanwhile. */
    @Test
    void debtsElsewhereAreNobodysConcern() {
        Due d = new Due();
        Random r = new Random(1);
        List<Write> here = new ArrayList<>();
        for (int i = 0; i < 9000; i++) {
            long at = At.of(r.nextInt(160), r.nextInt(60), r.nextInt(160));
            Write w = new Write(r.nextInt(50), at, Write.What.TAKE, new Write.Piece(at, i), 1, 5, 1000);
            d.add(w);
            if (At.cx(At.chunk(at)) < 3) here.add(w);
        }
        Collections.sort(here);
        Set<Long> there = new HashSet<>();
        for (long c : d.chunks()) if (At.cx(c) < 3) there.add(c);
        List<Write> got = new ArrayList<>();
        for (Due.Portion l = null; !(l = d.next(there, l, 100)).of().isEmpty(); ) { assertTrue(l.of().size() <= 100); got.addAll(l.of()); }
        assertEquals(here, got);
        assertTrue(d.next(Set.of(At.chunk(99, 99)), null, 100).of().isEmpty());
        // a worker hands in something older between two portions: it does not wait behind what is later at the same place
        Due.Portion first = d.next(there, null, 5000);
        Write old = new Write(-1, here.getFirst().at(), Write.What.TAKE, new Write.Piece(here.getFirst().at(), -1), 1, 5, 1000);
        d.add(old);
        assertEquals(old, d.next(there, first, 100).of().getFirst());
    }

    /** A whole world is saved while something goes on at one place in it: of all that land nothing is kept once it is over, though nobody has said yet which copy is on the disk; of what was touched all is. */
    @Test
    void landThatWasOnlySavedIsForgotten() {
        Unsaved u = new Unsaved();
        for (int c = 0; c < 50; c++) for (int t = 1; t < 4; t++) u.hear(new Line.Saving(At.chunk(c, 0), t * 100 + c, false));
        long at = At.of(40, 9, 3);
        u.hear(new Line.Set(at, 0, new Held(5, null), 302));
        u.hear(new Line.Saving(At.chunk(at), 402, false));
        // something is still owed to one of them, for as long as it takes
        u.tidy(Set.of(At.chunk(7, 0)));
        assertEquals(Set.of(At.chunk(at), At.chunk(7, 0)), u.chunks());
        u.tidy(Set.of());
        assertEquals(Set.of(At.chunk(at)), u.chunks());
        assertEquals(1, u.forward(At.chunk(at), 102).ops().size());
        u.saved(At.chunk(at), 402, false);
        u.tidy(Set.of());
        assertTrue(u.chunks().isEmpty());
    }

    /** A world saved by an older version of the engine goes on with a new beginning and keeps the old files beside; one saved by a later version is left alone. */
    @Test
    void anOlderRecordGoesAside() {
        Drive d = new Drive();
        Laws laws = Scene.outside();
        try (Journal j = new Journal(d, laws, new Engine(laws))) { j.record(); j.hear(new Line.Present(At.chunk(1, 1), true)); }
        byte[] now = Bytes.unpacked(d.read("record"));
        for (int by : new int[]{-1, 1}) {
            byte[] other = now.clone();
            java.nio.ByteBuffer.wrap(other).putInt(Journal.VERSION + by);
            d.replace("record", Bytes.packed(other));
            byte[] had = d.read("record"), log = d.read("log");
            if (by > 0) { assertThrows(java.io.UncheckedIOException.class, () -> new Journal(d, laws, new Engine(laws))); assertSame(had, d.read("record")); continue; }
            try (Journal j = new Journal(d, laws, new Engine(laws))) {
                assertEquals(Journal.VERSION - 1, j.older);
                assertNull(d.read("record"));
                assertSame(had, d.read("record.of-" + j.older));
                assertSame(log, d.read("log.of-" + j.older));
                j.record();
            }
            try (Journal j = new Journal(d, laws, new Engine(laws))) { assertEquals(0, j.older); }
        }
    }

    /** A fence and grass are in no building: the front itself tears them off, the grass to bits; those far away stay. */
    @Test
    void whatStandsByItselfGoesByTheFront() {
        Laws l = Scene.laws();
        Scene s = new Scene("fences");
        s.land(-48, -48, 63, 63);
        s.set(3, 0, 0, FENCE);
        s.set(0, 0, 3, GRASS);
        s.set(40, 0, 0, FENCE);
        s.set(0, 0, 40, GRASS);
        s.burst(3, 0, 0, 0, 0, 19);
        s.until = 60;
        Engine e = new Engine(l);
        Game g = new Game(s, new Game.Ways(1, -1, -1, 0, 0, 1 << 30, true), l, e, new Drive());
        while (!g.over()) { g.tick(); while (e.work()) { } }
        assertTrue(g.history.keySet().stream().anyMatch(k -> k.endsWith("0 0 3 BITS")) && g.history.keySet().stream().anyMatch(k -> k.contains(" 3 0 0 TAKE")), () -> "" + g.history);
        assertTrue(g.history.keySet().stream().noneMatch(k -> k.contains(" 40 ") && !k.contains("LAY")), () -> "" + g.history);
        assertTrue(Runs.end(g).whole(), () -> "" + Runs.end(g).count());
    }

    /** Two huts 320 blocks apart with a charge in each, the second a tick later: the second's answer does not wait for the first's, though nobody has read the land between them. When a player builds beside the first, what it reaches is not known any more and all wait as they have to; either way the same comes out. */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void whatIsFarAwayDoesNotWait(boolean builds) throws Exception {
        Scene s = new Scene("far");
        for (int x : new int[]{0, 320}) { s.land(x - 128, -128, x + 128, 128); s.house(x, 0, 7, 7, 1, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS); }
        s.burst(3, 0, 3, 0, 3, 8);
        s.burst(4, 0, 323, 0, 3, 7);
        if (builds) for (int x = 7; x < 20; x++) s.change(8, x, 3, 3, ua.zentix.laws.plain.PlainFacts.BOARDS);
        s.until = 40;
        List<String> ends = new ArrayList<>();
        for (boolean holds : new boolean[]{false, true}) {
            var second = new java.util.concurrent.CountDownLatch(holds ? 1 : 0);
            boolean[] came = {false};
            ua.zentix.laws.seam.Solvers by = ua.zentix.destruction.law.Doors.with(new ua.zentix.laws.plain.PlainFacts());
            ua.zentix.laws.seam.Front front = by.front();
            double first = by.facts().substance("tnt").curve(8).peak(10);
            // the first's front is in work for as long as the second needs for all
            Laws l = new Watched(new ua.zentix.laws.run.Run(by.front(new ua.zentix.laws.seam.Front() {
                @Override public int reach(Curve c) { return front.reach(c); }
                @Override public double arrives(Curve c, double r) { return front.arrives(c, r); }
                @Override public Field run(Land land, int x, int y, int z, Curve c) {
                    if (c.peak(10) == first) try { came[0] = second.await(20, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    return front.run(land, x, y, z, c);
                }
            }), 0, Scene.HIGH, new ua.zentix.laws.run.Answers(), true), q -> { }, q -> { if (!q.writes.isEmpty() && At.x(q.writes.getFirst().at()) > 300) second.countDown(); });
            Engine e = new Engine(l);
            e.late = true;
            Game g = new Game(s, new Game.Ways(1, -1, -1, 0, 0, 1 << 30, false), l, e, new Drive());
            boolean[] over = {false};
            List<Thread> t = new ArrayList<>();
            for (int k = 0; k < 2; k++) t.add(Thread.ofPlatform().start(() -> { try { while (!over[0]) if (!e.work()) e.rest(1); } catch (InterruptedException x) { Thread.currentThread().interrupt(); } }));
            while (e.world() < 30 || !e.written()) { g.tick(); g.serve(); Thread.sleep(1); }
            over[0] = true;
            for (Thread x : t) x.join();
            assertTrue(builds || came[0], "the second has waited for the first");
            ends.add(g.end());
        }
        assertEquals(ends.get(0), ends.get(1));
    }

    /** Two halves of a wall that was broken are one building still; a player joins the far one to another wall, and takes that away again while a charge at the near end waits for its guard. What happens at the other wall waits for it: in any order the same. */
    @Test
    void whatIsAskedWithABuildingWaitsForIt() {
        Scene s = new Scene("unjoin");
        int boards = ua.zentix.laws.plain.PlainFacts.BOARDS, brick = ua.zentix.laws.plain.PlainFacts.BRICK, glass = ua.zentix.laws.plain.PlainFacts.GLASS;
        s.land(-96, -96, 223, 127);
        s.box(0, 0, 8, 75, 3, 8, boards);
        s.box(36, 0, 8, 44, 3, 8, glass);
        s.box(96, 0, 8, 130, 3, 8, boards);
        s.box(1, 0, 8, 5, 3, 8, glass);
        for (int x : new int[]{0, 20, 60, 75, 96, 104, 115, 130}) s.box(x, 0, 6, x, 3, 10, brick);
        s.burst(3, 0, 40, 1, 10, 6);
        for (int y = 0; y < 4; y++) for (int x = 76; x <= 95; x++) { s.change(60, x, y, 8, brick); s.change(82, x, y, 8, ua.zentix.laws.plain.PlainFacts.AIR); }
        s.burst(80, 0, 2, 1, 11, 4);
        s.burst(83, 0, 125, 1, 10, 4);
        s.until = 120;
        s.back = 1;
        Laws l = new ua.zentix.laws.run.Run(ua.zentix.laws.plain.Plain.with(new ua.zentix.laws.plain.PlainFacts()), 0, Scene.HIGH, new ua.zentix.laws.run.Answers(), true);
        String want = null;
        for (int k = -1; k < 12; k++) {
            Engine e = new Engine(l, k < 0 ? Wait.Rule.NONE : Wait.Rule.ALL);
            e.late = true;
            if (k >= 0) { e.chance = new Random(k); e.latest = k % 2 == 1; }
            Game g = new Game(s, k < 0 ? Game.Ways.PLAIN : new Game.Ways(k, 3, 3, 0, 0, 1 << 30, true), l, e, new Drive());
            Random r = new Random(k);
            if (k >= 0 && k % 4 > 1) for (int q = 0; q < 100; q++) g.tick();
            while (e.world() < 140 || !e.written()) {
                g.tick();
                if (k < 0) { do { while (e.work()) { } } while (g.serve()); g.write(); } else for (int q = r.nextInt(12); q > 0 && e.work(); q--) { }
            }
            String got = g.history + " " + g.end();
            if (k < 0) want = got; else assertEquals(want, got, "order " + k);
        }
    }

    /** Somebody bores a block of a house while another's charge shakes it: he is asked for his block, though he has pushed nothing. */
    @Test
    void whoTakesABlockIsAskedForIt() {
        Laws l = Scene.laws();
        Engine e = new Engine(l);
        Game g = hut(l, e);
        g.scene.gives.clear();
        g.scene.burst(3, 0, 3, 0, -2, 2);
        g.scene.gives.add(new Scene.Give(4, 0, ua.zentix.laws.run.Run.bored(7777, new long[]{At.of(6, 1, 5)}), 0));
        boolean asked = false;
        while (!g.over()) {
            g.tick();
            do { while (e.work()) { } asked |= e.asked().stream().anyMatch(a -> a.deed() == 7777 && a.at() == At.of(6, 1, 5)); } while (g.serve());
        }
        assertTrue(asked, () -> "" + g.history);
    }

    /** A house, charges at it in one tick, and some of them a claim lets do nothing: how many of its blocks are gone. */
    private static long goes(double[] kg, int... barred) {
        Scene s = new Scene("barred");
        s.land(-64, -64, 79, 79);
        s.house(0, 0, 9, 8, 2, ua.zentix.laws.plain.PlainFacts.BRICK, ua.zentix.laws.plain.PlainFacts.BOARDS);
        for (int k = 0; k < kg.length; k++) if (kg[k] > 0) s.burst(3, 0, new int[]{3, -2, 11}[k], 0, 4, kg[k]); else s.gives.add(new Scene.Give(300, 0, ua.zentix.laws.run.Run.light(1000 + k, At.of(-40, 0, -40)), 0));
        for (int k : barred) s.barred.add(1000L + k);
        s.until = 60;
        s.back = 1;
        Game g = Runs.plain(s);
        assertTrue(Runs.end(g).whole());
        return g.history.entrySet().stream().filter(e -> e.getKey().endsWith("TAKE") && e.getValue().startsWith("DONE")).count();
    }

    /**
     * More never does less: a charge that may not, beside one that may, saves no wall from it. What the two take is what they take where nobody forbids it. Against the one alone a block or two less is right: what pushes from outside
     * holds a wall against the push from within.
     */
    @Test
    void aChargeThatMayNotSavesNoWallFromOneThatMay() {
        long alone = goes(new double[]{4, 0, 0});
        for (double other : new double[]{1, 4, 8}) {
            long two = goes(new double[]{4, other, 0}, 1), three = goes(new double[]{4, other, other}, 1, 2);
            assertEquals(goes(new double[]{4, other, 0}), two, "with one of " + other + " kg that may not");
            assertEquals(goes(new double[]{4, other, other}), three, "with two of " + other + " kg that may not");
            assertTrue(Math.min(two, three) >= .97 * alone && alone > 20, "one takes " + alone + ", with others of " + other + " kg " + two + " and " + three);
        }
        assertEquals(0, goes(new double[]{4, 4, 0}, 0, 1), "neither may");
    }

    /** A store in the house that both have struck goes off in the name of the one that may: in the other's it would stand there afterwards, and have gone off all the same. */
    @Test
    void aStoreGoesOffInTheNameOfWhoMay() {
        Scene s = new Scene("store");
        s.land(-64, -64, 79, 79);
        s.house(0, 0, 9, 8, 2, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS);
        s.set(2, 0, 0, ua.zentix.laws.plain.PlainFacts.STORE);
        s.burst(3, 0, 3, 0, -4, 4);
        s.burst(3, 0, 5, 0, -4, 3);
        s.barred.add(1000L);
        s.until = 60;
        s.back = 1;
        Game g = Runs.plain(s);
        assertTrue(Runs.end(g).whole(), () -> "" + Runs.end(g).count());
        assertTrue(g.history.entrySet().stream().anyMatch(e -> e.getKey().endsWith(" 2 0 0 CLEAR") && e.getValue().startsWith("DONE")), () -> "" + g.history);
    }

    /** The world is saved between the last step of an event and what it writes: nothing is on its way, and the engine still has the land. Which save of it there was stays known until it has let go of it, for what is in the air may come down there. */
    @Test
    void landTheEngineHoldsIsNotForgotten() {
        Laws laws = Scene.outside();
        Engine e = new Engine(laws);
        long c = At.chunk(3, 3);
        try (Journal j = new Journal(new Drive(), laws, e)) {
            j.hear(new Line.Land(c, 77, null, Ground.NONE));
            while (e.work()) { }
            assertTrue(e.still() && e.holds());
            j.record();
            assertNotNull(j.unsaved.forward(c, 77), "a kill now, and what lands there is lost");
            j.tick();
            j.record();
            assertFalse(j.unsaved.concerns(c));
        }
    }
}
