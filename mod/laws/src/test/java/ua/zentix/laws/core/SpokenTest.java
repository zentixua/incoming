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
    static final class Out implements Outside {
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
        double[] pushed = new double[3];
        List<Long> away = List.of();
        @Override public Iterable<Long> land() { return g.scene.chunks.stream().filter(c -> !away.contains(c)).toList(); }
        List<Place> stand = List.of();
        @Override public List<Place> bodies(Place p, double r) { return stand; }
        @Override public void push(Place p, Cause c, double x, double y, double z) { pushed[0] += x; pushed[1] += y; pushed[2] += z; }
        @Override public int at(long at) { return g.at(at).code(); }
        @Override public double get(Place p, String w) { return Double.NaN; }
        @Override public double[] way(Place p, String w) { return null; }
        final List<Long> burst = new ArrayList<>();
        @Override public void burst(long deed, Cause by, long at, String substance, double kg, boolean given) { burst.add(at); }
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

    private Out out;
    private Game g;
    private Laws laws;
    SpokenTest() { in(house()); }
    private SpokenTest in(Scene s) {
        g = new Game(s, Game.Ways.PLAIN, Scene.laws(), new Engine(Scene.laws()), new Drive());
        out = new Out(g);
        laws = g.voice = new Voice(out, g.engine, new PlainFacts(), List.of());
        return this;
    }
    static void tick(Game g) { g.tick(); do { while (g.engine.work()) { } } while (g.serve()); g.write(); }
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

    /** Who spares falls takes what his charge itself takes, and what hung on that hangs on, over a stop too. */
    @Test
    void whoSparesFallsLetsNothingComeDown() {
        List<News> broken = new ArrayList<>();
        laws.told("broken", broken::add);
        ticks(3);
        laws.give(Gift.at(at(4.5, .5, 4.5), 0, BY.spares("falls")).put("tnt", 5), 1);
        ticks(5);
        g.stop();
        g.again(new Engine(Scene.laws()));
        laws = g.voice = new Voice(out, g.engine, new PlainFacts(), out.kept.values());
        laws.told("broken", broken::add);
        over(g);
        assertTrue(broken.size() > 20, "nothing broke");
        assertTrue(broken.stream().allMatch(n -> n.text("why").equals("pushed")), () -> broken.stream().map(n -> n.text("why")).distinct().toList().toString());
        for (long v : g.engine.audit()) assertEquals(0, v);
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

    /** A force that lasts: a wall bears a weak one for ever, a strong one takes it; a body gets it tick by tick; after a start an endless one sleeps until it is said again. */
    @Test
    void aForceLasts() {
        ticks(3);
        List<News> done = new ArrayList<>();
        laws.told("done", done::add);
        Gift on = Gift.at(at(0, 1.5, 4.5), 1.5, BY);
        Deed weak = laws.give(on.push(-500, 0, 0).steady(), 0);
        laws.give(on.push(-1500, 0, 0).over(3), 0);
        ticks(70);
        assertTrue(g.history.isEmpty(), g.history::toString);
        assertEquals(1, done.size());
        assertEquals(64, done.getFirst().tick());
        UUID body = new UUID(3, 4);
        Deed wind = laws.give(Gift.at(Place.of("world", body, 0, 0, 0), 0, BY).push(30, 0, 0).steady(), 0);
        ticks(40);
        assertEquals(60, out.pushed[0], 1e-6);
        g.stop();
        g.again(new Engine(Scene.laws()));
        laws = g.voice = new Voice(out, g.engine, new PlainFacts(), out.kept.values());
        assertEquals(2, laws.deeds("mod").size());
        ticks(20);
        assertEquals(60, out.pushed[0], 1e-6, "it sleeps after a start");
        Deed strong = laws.deeds("mod").stream().filter(d -> d.id().equals(weak.id())).findFirst().orElseThrow();
        strong.change(on.push(-3_000_000, 0, 0).steady());
        ticks(60);
        assertFalse(g.history.isEmpty(), "nothing takes the wall");
        strong.end();
        laws.deeds("mod").forEach(Deed::end);
        assertTrue(laws.deeds("mod").isEmpty());
        assertNotNull(wind.id());
        laws.give(Gift.at(Place.of("world", body, 0, 0, 0), 0, BY).push(0, 7, 0), 0);
        ticks(2);
        assertEquals(7, out.pushed[1], 1e-6);
        // two stand where nothing else does: each has half
        out.stand = List.of(Place.of("world", body, 0, 0, 0), Place.of("world", new UUID(5, 6), 0, 0, 0));
        out.pushed = new double[3];
        laws.give(Gift.at(at(20.5, .5, 20.5), 0, BY).push(0, 0, 8), 1);
        ticks(19);
        assertEquals(0, out.pushed[2]);
        ticks(3);
        assertEquals(8, out.pushed[2], 1e-6);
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
        // away it waits, and its time with it
        out.body = null;
        ticks(160);
        n = g.history.size();
        assertEquals(0, lost.moved("tnt"));
        assertEquals(List.of(lost), laws.deeds("mod"));
        g.stop();
        g.again(new Engine(Scene.laws()));
        laws = g.voice = new Voice(out, g.engine, new PlainFacts(), out.kept.values());
        ticks(5);
        assertEquals(1, laws.deeds("mod").size());
        out.body = new double[]{4, 0, 4};
        ticks(10);
        assertEquals(n, g.history.size());
        List<News> done = new ArrayList<>();
        laws.told("done", done::add);
        ticks(20);
        assertEquals(1, done.size());
        laws.give(Gift.at(Place.of("world", body, .5, .5, .5), 0, BY).put("tnt", 5), 1);
        g.voice.gone(body);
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

    /** A charge that has come through to a cave bursts there and is told of there; between its hole and its burst it can still be called off, and changed it is given once. */
    @Test
    void aBuriedChargeIsCalledOffWithWhatItDoesInACave() {
        for (String what : List.of("stays", "ends", "changes")) {
            Scene s = new Scene("cave");
            s.land(-48, -48, 63, 63);
            s.box(-12, 0, -12, 12, 9, 12, PlainFacts.SOIL);
            for (int x = -5; x <= 5; x++) for (int y = 1; y <= 4; y++) for (int z = -5; z <= 5; z++) s.blocks.remove(At.of(x, y, z));
            s.set(4, 1, 4, PlainFacts.BOARDS);
            s.until = 60;
            s.back = 1;
            in(s);
            ticks(3);
            Deed d = laws.give(Gift.at(at(.5, 10.5, .5), 0, BY).put("tnt", 20), .5);
            g.voice.lies(d, 3, 4.2);
            ticks(10);
            assertTrue(g.history.keySet().stream().anyMatch(k -> k.endsWith("TAKE")), "its hole is there");
            if (what.equals("ends")) d.end();
            if (what.equals("changes")) d.change(Gift.at(at(.5, 10.5, .5), 0, BY).put("tnt", 20.5));
            over(g);
            assertNull(g.engine.fault);
            assertEquals(what.equals("ends"), g.at(At.of(4, 1, 4)).code() == PlainFacts.BOARDS, what);
            assertEquals(what.equals("ends") ? 0 : 1, out.burst.size(), what);
            assertEquals(what.equals("ends") ? 0 : what.equals("stays") ? -20 : -20.5, g.engine.books.has(Holder.GIVEN, Holder.KG) / 1e6, 1e-3, what);
        }
    }

    /** A player's hands: told of by the game, and by nobody else. */
    private void takes(int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) {
            long at = At.of(x, y, z);
            int was = g.at(at).code();
            if (was == 0) continue;
            g.journal.hear(new Line.Set(at, was, Held.NOTHING, 0));
            g.set(at, Held.NOTHING);
        }
    }

    /** Who takes the walls away and says so has the roof come down in his name; who takes one board has not; who does not say so, or wants nothing to fall, has nothing. */
    @Test
    void whatHungOnWhatOneTookIsJudged() {
        ticks(3);
        takes(0, 1, 4, 0, 1, 4);
        laws.touched(at(0, 1, 4), at(0, 1, 4), BY);
        ticks(30);
        assertTrue(g.history.isEmpty(), g.history::toString);
        takes(0, 0, 0, 8, 2, 8);
        ticks(30);
        assertTrue(g.history.isEmpty(), "nobody asked");
        SpokenTest spares = new SpokenTest();
        spares.ticks(3);
        spares.takes(0, 0, 0, 8, 2, 8);
        spares.laws.touched(at(0, 0, 0), at(8, 2, 8), BY.spares("falls"));
        spares.ticks(30);
        assertTrue(spares.g.history.isEmpty());
        SpokenTest says = new SpokenTest();
        List<News> broken = new ArrayList<>();
        says.laws.told("broken", broken::add);
        says.ticks(3);
        says.takes(0, 0, 0, 8, 2, 8);
        says.laws.touched(at(8.5, 2, 8), at(0, 0, 0), BY);
        over(says.g);
        assertEquals(81, broken.size(), "the roof hangs in the air");
        for (News n : broken) { assertEquals(BY, n.cause()); assertEquals("fell", n.text("why")); assertEquals(3, Math.floor(n.at().y())); }
        for (long v : says.g.engine.audit()) assertEquals(0, v);
    }

    /** However small the house is and wherever in the chunks it stands: nothing is left of what stood on the walls. */
    @Test
    void aRoofWithoutWallsIsGoneWhole() {
        for (int at : new int[]{2, 10}) for (boolean chest : new boolean[]{false, true}) for (int floor : new int[]{PlainFacts.AIR, PlainFacts.SOIL, PlainFacts.STONE}) {
            Scene s = new Scene("box");
            s.land(-48, -48, 63, 63);
            if (floor != PlainFacts.AIR) s.box(at - 2, 0, at - 2, at + 9, 0, at + 9, floor);
            s.box(at, 1, at, at + 6, 4, at + 6, PlainFacts.BOARDS);
            s.box(at + 1, 1, at + 1, at + 5, 3, at + 5, PlainFacts.AIR);
            if (floor == PlainFacts.AIR) s.box(at, 0, at, at + 6, 0, at + 6, PlainFacts.BOARDS);
            if (chest) s.set(at + 1, 1, at + 1, PlainFacts.CHEST);
            s.until = 100;
            s.back = 10;
            SpokenTest t = new SpokenTest().in(s);
            t.ticks(3);
            List<News> broken = new ArrayList<>();
            t.laws.told("broken", broken::add);
            for (int x = at; x <= at + 6; x++) for (int y = 1; y <= 3; y++) for (int z = at; z <= at + 6; z++) if (t.g.at(At.of(x, y, z)).code() == PlainFacts.BOARDS) t.takes(x, y, z, x, y, z);
            t.laws.touched(at(at, 1, at), at(at + 6, 3, at + 6), BY);
            over(t.g);
            assertEquals(49, broken.stream().filter(n -> n.at().y() == 4.5).count(), at + " " + chest + " floor " + floor);
        }
    }

    /** What bears less than it has to comes down in the name of who said so; a little less is borne; a burst finds the weak wall weak; a rule holds on over a start, ends by its time, and its words are checked. */
    @Test
    void whatIsSaidToBearLessBearsLess() {
        Rule on = Rule.at(at(4.5, 2, 4.5), 12, BY);
        ticks(3);
        Deed d = laws.hold(on.times("bears", .9));
        ticks(40);
        assertTrue(g.history.isEmpty(), g.history::toString);
        assertEquals(List.of(d), laws.deeds("mod"));
        g.stop();
        g.again(new Engine(Scene.laws()));
        laws = g.voice = new Voice(out, g.engine, new PlainFacts(), out.kept.values());
        assertEquals(d.id(), laws.deeds("mod").getFirst().id());
        List<News> broken = new ArrayList<>();
        laws.told("broken", broken::add);
        laws.deeds("mod").getFirst().change(on.times("bears/wood", .005));
        ticks(80);
        assertTrue(broken.size() > 20, "it stands on nothing: " + broken.size());
        for (News n : broken.subList(0, 20)) { assertEquals(BY, n.cause()); assertEquals("weakened", n.text("why")); }
        laws.deeds("mod").getFirst().end();
        assertTrue(laws.deeds("mod").isEmpty());
        for (long v : g.engine.audit()) assertEquals(0, v);
        int[] gone = new int[2];
        for (int k = 0; k < 2; k++) {
            SpokenTest t = new SpokenTest();
            List<News> done = new ArrayList<>();
            t.laws.told("done", done::add);
            t.ticks(3);
            if (k == 1) t.laws.hold(on.times("bears", .5).over(3));
            t.laws.give(Gift.at(at(4.5, .5, 4.5), 0, BY).put("tnt", .15), 1);
            t.ticks(90);
            assertEquals(k + 1, done.size());
            assertTrue(t.laws.deeds("mod").isEmpty());
            gone[k] = t.g.history.size();
        }
        assertTrue(gone[1] > gone[0] + 5, gone[0] + " and " + gone[1]);
        assertThrows(IllegalArgumentException.class, () -> laws.hold(on.times("luck", 2)));
        assertThrows(IllegalArgumentException.class, () -> laws.hold(on.times("bears/phlogiston", 2)));
        assertThrows(UnsupportedOperationException.class, () -> laws.hold(on.plus("weight", 1, 0, 0)));
        assertThrows(UnsupportedOperationException.class, () -> laws.hold(on.plus("wind", 0, 1, 0)));
    }

    /** A rule said over land that is away is judged when that comes; of two that outweigh each other the one that is left is judged when the other ends; one that spares blocks or falls does. */
    @Test
    void aRuleIsJudgedWheneverWhatHoldsIsAnother() {
        Rule on = Rule.at(at(4.5, 2, 4.5), 12, BY);
        out.away = List.copyOf(g.scene.chunks);
        ticks(3);
        laws.hold(on.times("bears", .005));
        ticks(30);
        assertTrue(g.history.isEmpty());
        g.scene.chunks.forEach(g.voice::came);
        ticks(60);
        assertTrue(g.history.size() > 20, "it stands on nothing");
        SpokenTest t = new SpokenTest();
        t.ticks(3);
        Deed strong = t.laws.hold(on.times("bears", 500));
        t.laws.hold(on.times("bears", .005));
        t.ticks(30);
        assertTrue(t.g.history.isEmpty(), t.g.history::toString);
        strong.end();
        t.ticks(60);
        assertTrue(t.g.history.size() > 20, "it stands on nothing");
        for (String spared : List.of("blocks", "falls")) {
            SpokenTest u = new SpokenTest();
            u.ticks(3);
            u.laws.hold(Rule.at(at(4.5, 2, 4.5), 12, BY.spares(spared)).times("bears", .005));
            u.ticks(30);
            assertTrue(u.g.history.isEmpty(), spared);
        }
    }

    /** What lies loose is taken away, and nothing that stands. */
    @Test
    void whatIsPutBelowNoughtTakesWhatLiesLoose() {
        ticks(3);
        laws.give(Gift.at(at(4.5, .5, 4.5), 0, BY).put("tnt", 1), 0);
        over(g);
        long laid = g.history.entrySet().stream().filter(e -> e.getKey().endsWith("LAY") && e.getValue().equals("DONE 1")).count();
        assertTrue(laid > 10);
        int n = g.history.size();
        long from = g.engine.world();
        List<News> told = new ArrayList<>();
        laws.told("broken", told::add);
        laws.guard(w -> true, "broken");
        laws.give(Gift.at(at(4.5, .5, 4.5), 60, BY).put("wood", -1e7), 0);
        ticks(30);
        List<String> after = g.history.keySet().stream().filter(k -> k.endsWith("TAKE")).filter(k -> Long.parseLong(k.split(" ")[0]) > from).toList();
        assertTrue(after.size() > 10 && after.size() <= laid && g.history.size() > n, after.size() + " of " + laid);
        assertTrue(told.isEmpty());
        for (long v : g.engine.audit()) assertEquals(0, v);
    }

    /** The land under a house is taken: it comes down; a hole beside it takes nothing. */
    @Test
    void theLandUnderAHouseBearsIt() {
        Scene s = new Scene("mound");
        s.land(-48, -48, 63, 63);
        s.box(0, 0, 0, 12, 1, 6, PlainFacts.SOIL);
        s.box(2, 2, 2, 4, 5, 4, PlainFacts.BRICK);
        s.until = 100;
        s.back = 10;
        for (boolean under : new boolean[]{false, true}) {
            SpokenTest t = new SpokenTest().in(s);
            t.ticks(3);
            if (under) t.takes(1, 0, 1, 5, 1, 5); else t.takes(8, 0, 1, 11, 1, 5);
            t.laws.touched(under ? at(1, 0, 1) : at(8, 0, 1), under ? at(5, 1, 5) : at(11, 1, 5), BY);
            over(t.g);
            assertEquals(under ? 36 : 0, t.g.history.keySet().stream().filter(k -> k.endsWith("TAKE") && Integer.parseInt(k.split(" ")[2]) >= 2).count(), () -> under + " " + t.g.history.keySet());
        }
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

    /** What waits over a start goes off where it was given, and is told of so; what went off before is not told of again. */
    @Test
    void aStartTellsNothingTwice() {
        Scene s = house();
        s.set(4, 0, 4, PlainFacts.STORE);
        in(s);
        ticks(3);
        laws.give(Gift.at(at(5.5, .5, 4.5), 0, BY).put("tnt", 5), 0);
        laws.give(Gift.at(at(40.5, .5, 40.5), 0, BY).put("tnt", 1), 5);
        ticks(20);
        assertEquals(List.of(At.of(5, 0, 4), At.of(4, 0, 4)), out.burst);
        g.drive.flush();
        g.journal.drop();
        g.again(new Engine(Scene.laws()));
        out.burst.clear();
        laws = g.voice = new Voice(out, g.engine, new PlainFacts(), out.kept.values());
        over(g);
        assertEquals(List.of(At.of(40, 0, 40)), out.burst);
    }

    /** Who keeps rubble off a place is asked about that, whatever was broken there before. */
    @Test
    void breakingAndLayingAreTwoQuestions() {
        List<News> laid = new ArrayList<>();
        laws.told("laid", laid::add);
        int[] asked = {0};
        laws.guard(n -> { asked[0]++; assertEquals("laid", n.what()); return true; }, "laid");
        ticks(3);
        laws.give(Gift.at(at(4.5, .5, 4.5), 0, BY).put("tnt", 5), 0);
        over(g);
        assertTrue(asked[0] > 0 && g.history.size() > 20);
        assertTrue(laid.isEmpty(), () -> laid.size() + " laid where nothing may lie");
    }

    /** Two halves of what was one house a moment ago are one question, whoever takes what of them. */
    @Test
    void handsOnTwoHalvesOfOneHouse() {
        ticks(3);
        takes(4, 0, 0, 4, 3, 8);
        laws.touched(at(4, 0, 0), at(4, 3, 8), BY);
        ticks(12);
        takes(0, 0, 4, 0, 2, 4);
        takes(8, 0, 4, 8, 2, 4);
        laws.touched(at(0, 0, 4), at(8, 2, 4), BY);
        over(g);
        assertEquals(0, g.engine.faults, () -> "" + g.engine.fault);
        for (long v : g.engine.audit()) assertEquals(0, v);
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
        assertThrows(UnsupportedOperationException.class, () -> laws.give(g.put("tnt", 1).push(1, 0, 0), 0));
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
