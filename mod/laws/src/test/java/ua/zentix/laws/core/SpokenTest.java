package ua.zentix.laws.core;

import org.junit.jupiter.api.Test;
import ua.zentix.laws.plain.PlainFacts;
import ua.zentix.laws.said.*;
import ua.zentix.laws.said.Outside;
import ua.zentix.laws.v1.*;
import ua.zentix.laws.v1.Laws;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** The language over the running core, in the made-up game. */
class SpokenTest {
    private static final Cause BY = Cause.of("mod", new UUID(1, 2), null);
    private static Place at(double x, double y, double z) { return Place.of("world", null, x, y, z); }

    /** The world outside, as little of it as there can be. */
    private static final class Out implements Outside {
        final Game g;
        final Map<Long, byte[]> kept = new LinkedHashMap<>();
        final Map<Long, Cause> by = new HashMap<>();
        final List<Throwable> failed = new ArrayList<>();
        double[] body = {0, 0, 0};
        Out(Game g) { this.g = g; }
        @Override public String world() { return "world"; }
        @Override public void soon(Runnable r) { r.run(); }
        @Override public void hear(Line l) { g.journal.hear(l); }
        @Override public synchronized boolean keep(long deed, Cause c, byte[] said) { return by.putIfAbsent(deed, c) == null && kept.put(deed, said) == null; }
        @Override public void change(long deed, byte[] said) { kept.put(deed, said); }
        @Override public Cause cause(long deed) { return by.getOrDefault(deed, Cause.of("world", new UUID(0, deed), null)); }
        @Override public double[] where(Place p) { return body == null ? null : new double[]{body[0] + p.x(), body[1] + p.y(), body[2] + p.z()}; }
        @Override public int at(long at) { return g.at(at).code(); }
        @Override public double get(Place p, String w) { return Double.NaN; }
        @Override public double[] way(Place p, String w) { return null; }
        @Override public void failed(String what, Throwable t) { failed.add(t); }
    }

    private static Scene house() {
        Scene s = new Scene("house");
        s.land(-48, -48, 63, 63);
        s.house(0, 0, 9, 9, 1, PlainFacts.BOARDS, PlainFacts.BOARDS);
        s.until = 200;
        s.back = 10;
        return s;
    }

    private final Out out;
    private final Game g;
    private final Laws laws;
    SpokenTest() {
        g = new Game(house(), Game.Ways.PLAIN, Scene.laws(), new Engine(Scene.laws()), new Drive());
        out = new Out(g);
        laws = g.voice = new Voice(out, g.engine, new PlainFacts(), List.of());
    }
    private static void tick(Game g) { g.tick(); do { while (g.engine.work()) { } } while (g.serve()); g.write(); }
    private static void over(Game g) { while (!g.over()) tick(g); }
    private void ticks(int n) { for (; n > 0; n--) tick(g); }

    /** What is said in the language is what is said to the engine itself: the same blocks go at the same ticks, and the same lie there. */
    @Test
    void theSameBlocksAsByTheInnerWay() {
        Scene s = house();
        s.burst(5, 20, 4, 0, 4, 5);
        Game inner = new Game(s, Game.Ways.PLAIN, Scene.laws(), new Engine(Scene.laws()), new Drive());
        over(inner);
        ticks(4);
        Deed d = laws.give(Gift.at(at(4.5, .5, 4.5), 0, BY).put("tnt", 5), 1);
        assertEquals(0, d.moved("tnt"));
        over(g);
        assertEquals(inner.history, g.history);
        assertEquals(inner.end(), g.end());
        assertTrue(g.history.size() > 20, "nothing broke");
        assertEquals(5, d.moved("tnt"));
        assertArrayEquals(new long[6], g.engine.audit());
        assertTrue(laws.deeds("mod").isEmpty());
    }

    /** Heat at once is the same front as the charge that gives it, and weighs nothing. */
    @Test
    void heatAtOnceIsABlast() {
        ticks(3);
        laws.give(Gift.at(at(4.5, .5, 4.5), 0, BY).heat(5 * 4.6e6), 0);
        over(g);
        assertTrue(g.history.size() > 20, "nothing broke");
        assertEquals(0, g.engine.books.has(Holder.GIVEN, Holder.KG));
    }

    @Test
    void whatIsCalledOffHasNeverBeenAndWhatIsMovedComesElsewhere() {
        List<News> all = new ArrayList<>();
        for (String w : List.of("broken", "laid", "struck", "done")) laws.told(w, all::add);
        Deed off = laws.give(Gift.at(at(4.5, .5, 4.5), 0, BY).put("tnt", 5), 1), stays = laws.give(Gift.at(at(40.5, .5, 40.5), 0, BY).put("tnt", 1), 1);
        assertEquals(2, laws.deeds("mod").size());
        assertNotEquals(off.id(), stays.id());
        ticks(10);
        off.end();
        assertEquals(List.of(stays), laws.deeds("mod"));
        over(g);
        assertTrue(g.history.isEmpty(), "the house is hurt: " + g.history);
        assertEquals(List.of("done"), all.stream().map(News::what).toList());
        assertEquals(21, all.getFirst().tick());
        Deed moved = laws.give(Gift.at(at(40.5, .5, 40.5), 0, BY).put("tnt", 5), 1);
        moved.change(Gift.at(at(4.5, .5, 4.5), 0, BY).put("tnt", 5));
        ticks(60);
        assertTrue(g.history.size() > 20, "nothing broke");
    }

    /** Each block that went is told once, with what bore on it, and why() says the same after it. */
    @Test
    void whatIsDoneIsToldAndRemembered() {
        List<News> broken = new ArrayList<>(), laid = new ArrayList<>(), struck = new ArrayList<>();
        laws.told("broken", broken::add);
        laws.told("struck", struck::add);
        Handle h = laws.told("laid", laid::add);
        ticks(3);
        laws.give(Gift.at(at(4.5, .5, 4.5), 0, BY).put("tnt", 5), 0);
        over(g);
        assertEquals(g.history.entrySet().stream().filter(e -> (e.getKey().endsWith("TAKE") || e.getKey().endsWith("CLEAR")) && e.getValue().startsWith("DONE")).count(), broken.size());
        assertEquals(g.history.entrySet().stream().filter(e -> e.getKey().endsWith("LAY") && e.getValue().startsWith("DONE")).count(), laid.size());
        assertFalse(struck.isEmpty());
        for (News n : broken) {
            assertEquals(BY, n.cause());
            assertFalse(n.text("was").isEmpty());
            assertFalse(n.text("why").isEmpty(), () -> "nobody knows why " + n);
        }
        News pushed = broken.stream().filter(n -> n.text("why").equals("pushed")).findFirst().orElseThrow();
        assertTrue(pushed.get("push") > 0 && pushed.get("bears") > 0 && pushed.get("away") < 8 && pushed.get("kg") == 5, pushed::toString);
        List<News> why = laws.why(pushed.at());
        assertTrue(why.stream().anyMatch(n -> n.what().equals("broken") && n.tick() == pushed.tick() && n.get("push") == pushed.get("push")), why::toString);
        assertTrue(laws.why(at(30, 5, 30)).isEmpty());
        h.close();
        int was = laid.size();
        laws.give(Gift.at(at(4.5, .5, 2.5), 0, BY).put("tnt", 5), 0);
        ticks(80);
        assertEquals(was, laid.size());
    }

    @Test
    void oneGuardKeepsTheBlockAndTheRestGoes() {
        Place kept = at(0, 1, 4);
        int[] asked = {0};
        laws.guard(n -> { asked[0]++; assertEquals(BY, n.cause()); return n.what().equals("broken") && n.at().x() == .5; }, "broken");
        laws.guard(n -> { throw new IllegalStateException("a mod's fault"); }, "broken");
        ticks(3);
        laws.give(Gift.at(at(4.5, .5, 4.5), 0, BY).put("tnt", 5), 0);
        over(g);
        assertTrue(asked[0] > 0 && !out.failed.isEmpty());
        assertEquals(PlainFacts.BOARDS, g.at(At.of(0, 1, 4)).code());
        assertTrue(laws.read(kept).get("kg") > 0);
        assertTrue(g.history.size() > 10, "nothing broke");
        assertTrue(g.history.entrySet().stream().noneMatch(e -> e.getKey().split(" ")[1].equals("0") && e.getKey().endsWith("TAKE")), "one was taken that is kept");
    }

    @Test
    void whoSparesBlocksBreaksNone() {
        laws.give(Gift.at(at(4.5, .5, 4.5), 0, BY.spares("blocks")).put("tnt", 5), 0);
        over(g);
        assertTrue(g.history.isEmpty());
    }

    /** A push of so many N·s on a wall: little is borne, much takes it. */
    @Test
    void aPushIsBorneOrTakesTheWall() {
        ticks(3);
        laws.give(Gift.at(at(0, 1.5, 4.5), 1.5, BY).push(-20, 0, 0), 0);
        ticks(30);
        assertTrue(g.history.isEmpty(), g.history::toString);
        laws.give(Gift.at(at(0, 1.5, 4.5), 1.5, BY).push(-20_000, 0, 0), 0);
        ticks(60);
        assertFalse(g.history.isEmpty());
        for (long v : g.engine.audit()) assertEquals(0, v);
    }

    /** A charge that a body carries goes off where the body is by then; one whose body is gone never does. */
    @Test
    void whatABodyCarriesGoesWithIt() {
        UUID body = new UUID(3, 4);
        out.body = new double[]{40, 0, 40};
        laws.give(Gift.at(Place.of("world", body, .5, .5, .5), 0, BY).put("tnt", 5), 1);
        ticks(8);
        out.body = new double[]{4, 0, 4};
        ticks(60);
        int n = g.history.size();
        assertTrue(n > 20, "nothing broke");
        Deed lost = laws.give(Gift.at(Place.of("world", body, .5, .5, .5), 0, BY).put("tnt", 5), 1);
        ticks(3);
        out.body = null;
        ticks(60);
        assertEquals(0, lost.moved("tnt"));
        assertTrue(laws.deeds("mod").isEmpty());
    }

    /** What it goes through on its way is gone before it, whenever that is said, and is called off with it. */
    @Test
    void whatIsPiercedGoesATickBefore() {
        long wall = At.of(0, 1, 4);
        ticks(3);
        Deed d = laws.give(Gift.at(at(40.5, .5, 40.5), 0, BY).put("tnt", 1), 0), off = laws.give(Gift.at(at(40.5, .5, 40.5), 0, BY).put("tnt", 1), 1);
        g.voice.bored(d, new long[]{wall});
        g.voice.bored(off, new long[]{At.of(8, 1, 4)});
        ticks(5);
        off.end();
        over(g);
        assertEquals(0, g.at(wall).code());
        assertEquals(1, g.history.keySet().stream().filter(k -> k.endsWith("TAKE")).count(), g.history::toString);
        assertTrue(laws.why(at(0, 1, 4)).stream().anyMatch(n -> n.text("why").equals("crushed")));
    }

    /** After a stop it is there again under its name, and can be called off. */
    @Test
    void aDeedIsFoundAgainAfterAStart() {
        Deed d = laws.give(Gift.at(at(4.5, .5, 4.5), 0, BY.spares("fire")).put("tnt", 5), 2);
        ticks(5);
        g.stop();
        g.again(new Engine(Scene.laws()));
        Laws again = g.voice = new Voice(out, g.engine, new PlainFacts(), out.kept.values());
        List<Deed> l = again.deeds("mod");
        assertEquals(1, l.size());
        assertEquals(d.id(), l.getFirst().id());
        assertEquals(d.cause(), l.getFirst().cause());
        l.getFirst().end();
        over(g);
        assertTrue(g.history.isEmpty());
    }

    /** What cannot be is refused by the call that says it, never later in a tick. */
    @Test
    void nonsenseIsRefusedAtOnce() {
        Gift g = Gift.at(at(0, 0, 0), 0, BY);
        assertThrows(IllegalArgumentException.class, () -> laws.give(g.put("phlogiston", 1), 0));
        assertThrows(IllegalArgumentException.class, () -> laws.give(g.put("heat", 1), 0));
        assertThrows(IllegalArgumentException.class, () -> laws.give(g.put("tnt", 1), Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> laws.give(Gift.at(Place.of("nether", null, 0, 0, 0), 0, BY).put("tnt", 1), 0));
        assertThrows(IllegalArgumentException.class, () -> laws.give(Gift.at(at(0, 0, 0), 0, BY.spares("nobody")).put("tnt", 1), 0));
        assertThrows(IllegalArgumentException.class, () -> laws.told("heard", n -> {}));
        assertThrows(UnsupportedOperationException.class, () -> laws.give(g.put("wood", 1), 0));
        assertThrows(UnsupportedOperationException.class, () -> laws.give(g.heat(1).over(3), 0));
        assertTrue(laws.deeds("mod").isEmpty());
    }

    /** The order of calls means nothing, and two that say the same are two. */
    @Test
    void alikeAreTwoAndTheirOrderMeansNothing() {
        Gift a = Gift.at(at(4.5, .5, 4.5), 0, BY).put("tnt", 1), b = Gift.at(at(2.5, .5, 4.5), 0, BY).put("tnt", 1);
        Deed a1 = laws.give(a, 1), b1 = laws.give(b, 1), a2 = laws.give(a, 1);
        assertEquals(3, Set.of(a1.id(), a2.id(), b1.id()).size());
        SpokenTest o = new SpokenTest();
        Deed b3 = o.laws.give(b, 1), a3 = o.laws.give(a, 1);
        assertEquals(a1.id(), a3.id());
        assertEquals(b1.id(), b3.id());
    }
}
