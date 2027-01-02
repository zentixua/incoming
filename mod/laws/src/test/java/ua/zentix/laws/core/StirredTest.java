package ua.zentix.laws.core;

import org.junit.jupiter.api.Test;
import ua.zentix.laws.plain.PlainFacts;
import ua.zentix.laws.said.Voice;
import ua.zentix.laws.v1.*;
import ua.zentix.laws.v1.Laws;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Wind and shakes in the running core: said in the language, and sent through the ground by a charge that lies in it. */
class StirredTest {
    private static final Cause BY = Cause.of("mod", new UUID(3, 4), null);
    /** One made-up game and who speaks there. */
    private static final class In {
        final Game g;
        final SpokenTest.Out out;
        Laws laws;
        In(Scene s) { s.until = 400; s.back = 10; g = new Game(s, Game.Ways.PLAIN, Scene.laws(), new Engine(Scene.laws()), new Drive()); out = new SpokenTest.Out(g); laws = g.voice = new Voice(out, g.engine, new PlainFacts(), List.of()); }
        void ticks(int n) { for (; n > 0; n--) SpokenTest.tick(g); }
        void balanced() { for (long v : g.engine.audit()) assertEquals(0, v); }
        /** Of these blocks, how many have left their place, whatever fell into it since: pieces drop straight down here. */
        long gone(Set<Long> of) {
            Set<Long> went = new HashSet<>();
            for (String k : g.history.keySet()) { String[] w = k.split(" "); if (w[4].equals("TAKE") || w[4].equals("CLEAR")) went.add(At.of(Integer.parseInt(w[1]), Integer.parseInt(w[2]), Integer.parseInt(w[3]))); }
            return of.stream().filter(went::contains).count();
        }
    }
    private static Scene houses() {
        Scene s = new Scene("two houses");
        s.land(-48, -48, 111, 63);
        s.house(0, 0, 9, 9, 2, PlainFacts.BOARDS, PlainFacts.BOARDS);
        s.house(40, 0, 9, 9, 2, PlainFacts.BOARDS, PlainFacts.BOARDS);
        return s;
    }
    private static Set<Long> blocks(Scene s, int x0, int y0, int x1) { Set<Long> l = new TreeSet<>(); for (long a : s.blocks.keySet()) if (At.x(a) >= x0 && At.x(a) <= x1 && At.y(a) >= y0 && s.blocks.get(a) != 0) l.add(a); return l; }
    private static Rule round(double r) { return Rule.at(Place.of("world", null, 4.5, 4, 4.5), r, BY); }

    /** An ordinary wind for as long as it likes does nothing; a storm takes a house, over a second and more, in the name of who said it, and not the one that lies out of it; then it blows on and nothing more goes. */
    @Test
    void aStormTakesTheHouseThatStandsInIt() {
        Scene s = houses();
        Set<Long> near = blocks(s, 0, 0, 8), far = blocks(s, 40, 0, 48);
        In in = new In(s);
        in.ticks(3);
        Deed wind = in.laws.hold(round(20).plus("wind", 18, 0, 0));
        in.ticks(60);
        assertTrue(in.g.history.isEmpty());
        List<News> broken = new ArrayList<>();
        in.laws.told("broken", broken::add);
        wind.change(round(20).plus("wind", 60, 0, 25));
        in.ticks(100);
        assertTrue(broken.size() > near.size() / 3, broken.size() + " of " + near.size());
        for (News n : broken) assertEquals(BY, n.cause());
        assertEquals(0, in.gone(far));
        int then = broken.size();
        in.ticks(100);
        assertEquals(then, broken.size());
        wind.end();
        in.ticks(5);
        assertTrue(in.laws.deeds("mod").isEmpty());
        in.balanced();
    }

    /** What is mortared comes down in a shake that boards bear; and it is the same whether the game was closed in the middle of it. */
    @Test
    void aShakeTakesStoneAndLeavesWood() {
        long[] gone = new long[2];
        for (int k = 0; k < 2; k++) {
            Scene s = new Scene("stone and wood");
            s.land(-48, -48, 111, 63);
            s.house(0, 0, 9, 9, 2, PlainFacts.STONE, PlainFacts.BOARDS);
            s.house(40, 0, 9, 9, 2, PlainFacts.BOARDS, PlainFacts.BOARDS);
            Set<Long> stone = blocks(s, 0, 0, 8), wood = blocks(s, 40, 0, 48);
            In in = new In(s);
            in.ticks(3);
            in.laws.hold(round(60).plus("ground", .8 * 9.81, 0, 0).over(10));
            in.ticks(12);
            if (k == 1) { in.g.stop(); in.g.again(new Engine(Scene.laws())); in.laws = in.g.voice = new Voice(in.out, in.g.engine, new PlainFacts(), in.out.kept.values()); }
            in.ticks(250);
            gone[k] = in.gone(stone);
            assertTrue(gone[k] > stone.size() / 5, gone[k] + " of " + stone.size());
            assertEquals(0, in.gone(wood));
            assertTrue(in.laws.deeds("mod").isEmpty());
            in.balanced();
        }
        assertEquals(gone[0], gone[1]);
    }

    /** A charge shut in by the ground, 11 under a small house: in rock a block of TNT is only felt, 100 kg bring down bricks and not boards; soil swallows that. Half a tonne takes rock off the roof of a tunnel beside it. */
    @Test
    void aChargeInTheGroundShakesWhatStandsOnIt() {
        assertEquals(0, ground(19, PlainFacts.ROCK, PlainFacts.BRICK)[0]);
        assertTrue(ground(100, PlainFacts.ROCK, PlainFacts.BRICK)[0] > 88);
        assertEquals(0, ground(100, PlainFacts.ROCK, PlainFacts.BOARDS)[0]);
        assertEquals(0, ground(100, PlainFacts.SOIL, PlainFacts.BRICK)[0]);
        long[] great = ground(2000, PlainFacts.ROCK, PlainFacts.BRICK);
        assertTrue(great[0] > 88 && great[1] > 30, Arrays.toString(great));
    }
    /** One whose burst goes another way sends the same shake and takes nothing else: two tonnes 11 under a brick house in rock. */
    @Test
    void aChargeThatBurstsElsewhereShakesAllTheSame() {
        Scene s = new Scene("heave");
        s.land(-64, -64, 79, 79);
        s.box(-12, 0, -12, 20, 12, 20, PlainFacts.ROCK);
        s.house(0, 13, 0, 9, 9, 1, PlainFacts.BRICK, PlainFacts.BOARDS);
        Set<Long> house = blocks(s, 0, 13, 8);
        In in = new In(s);
        in.ticks(3);
        ((Voice) in.laws).heave(Place.of("world", null, 4.5, 2.5, 4.5), BY, 2000, 10, ua.zentix.destruction.law.GroundShock.Medium.ROCK);
        in.ticks(60);
        assertTrue(in.gone(house) > house.size() / 2);
        Set<Long> land = blocks(s, -12, 0, 20);
        land.removeAll(house);
        assertEquals(0, in.gone(land));
        in.balanced();
    }
    /** Houses that share the gas of a charge are one question, and still each is shaken by its own ground: 200 kg on rock beside a hut are nothing to the ground under a house of bricks 20 off. */
    @Test
    void aNeighboursShakeIsHisAlone() {
        long[] far = new long[2];
        for (int k = 0; k < 2; k++) {
            Scene s = new Scene("neighbours " + k);
            s.land(-64, -64, 127, 79);
            s.box(-20, 0, -10, 60, 3, 20, PlainFacts.ROCK);
            if (k == 0) s.house(-9, 4, 0, 7, 7, 1, PlainFacts.BOARDS, PlainFacts.BOARDS);
            s.house(20, 4, 0, 9, 9, 1, PlainFacts.BRICK, PlainFacts.BOARDS);
            s.burst(3, 0, 0, 4, 4, 200);
            Set<Long> house = blocks(s, 20, 4, 28);
            In in = new In(s);
            in.ticks(150);
            far[k] = in.gone(house);
        }
        // the hut may shelter it; it may not shake it
        assertTrue(far[0] <= far[1] + 10, far[0] + " with a hut beside the charge, " + far[1] + " without");
    }

    /** A storm that a guard has refused takes nothing when somebody else touches the house in it, and what it takes of a house nobody guards is its own doing, whoever touches that. */
    @Test
    void whatAStormTakesIsAskedAndToldInItsName() {
        Cause other = Cause.of("other", new UUID(5, 6), null);
        for (boolean guarded : new boolean[]{true, false}) {
            In in = new In(houses());
            if (guarded) in.laws.guard(n -> n.cause().id().equals(BY.id()), "broken");
            List<News> broken = new ArrayList<>();
            in.ticks(3);
            in.laws.hold(round(20).plus("wind", 60, 0, 25));
            if (guarded) in.ticks(100);
            assertTrue(in.g.history.isEmpty());
            in.laws.told("broken", broken::add);
            in.laws.give(Gift.at(Place.of("world", null, .5, 7.5, .5), 0, other).push(3000, 0, 0), 0);
            in.ticks(100);
            if (guarded) assertEquals(List.of(), broken); else assertTrue(broken.size() > 100 && broken.stream().filter(n -> n.cause().equals(BY)).count() > broken.size() - 5, broken.size() + " broken");
            in.balanced();
        }
    }
    /** A town on shaken ground does the same wherever in the world it stands. */
    @Test
    void whereATownStandsSaysNothing() {
        Map<String, String> first = null;
        for (int[] d : new int[][]{{0, 0}, {5, 11}, {-7, -40}}) {
            Game g = new Game(Attack.shaken(1, d[0], d[1]), Game.Ways.PLAIN, Scene.laws(), new Engine(Scene.laws()), new Drive());
            while (!g.over()) SpokenTest.tick(g);
            assertTrue(g.history.size() > 100);
            if (first == null) first = new TreeMap<>(g.history); else assertEquals(first, g.history);
        }
    }
    /** Lost of the house, and of the land. */
    private static long[] ground(double kg, int what, int wall) {
        int y = 2;
        Scene s = new Scene("rock");
        s.land(-64, -64, 79, 79);
        s.box(-12, 0, -12, 20, 12, 20, what);
        s.box(-12, 4, 14, 20, 6, 16, PlainFacts.AIR);
        s.house(0, 13, 0, 9, 9, 1, wall, PlainFacts.BOARDS);
        s.set(4, y, 4, PlainFacts.AIR);
        s.burst(3, 2, 4, y, 4, kg);
        Set<Long> house = blocks(s, 0, 13, 8), land = blocks(s, -12, 0, 20);
        land.removeIf(a -> At.y(a) > 12);
        In in = new In(s);
        in.ticks(120);
        in.balanced();
        return new long[]{in.gone(house), in.gone(land)};
    }
}
