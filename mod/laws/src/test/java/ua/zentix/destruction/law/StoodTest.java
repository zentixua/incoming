package ua.zentix.destruction.law;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;
import ua.zentix.laws.plain.PlainFacts;
import ua.zentix.laws.seam.*;

/** A building whose proof is kept is answered as one that is looked at for the first time. */
class StoodTest {
    private final Random dice = new Random(11);
    private final Map<List<Integer>, Stuff> is = new HashMap<>();
    private final PlainFacts facts = new PlainFacts();

    /** One to three storeys with walls, posts, holes, a step of land beside and something that hangs. */
    private Building house() {
        is.clear();
        Stuff[] of = {facts.stuff(PlainFacts.BOARDS), facts.stuff(PlainFacts.BRICK), facts.stuff(PlainFacts.CONCRETE), facts.stuff(PlainFacts.STONE)};
        int w = 5 + dice.nextInt(7), d = 5 + dice.nextInt(6);
        Stuff wall = of[dice.nextInt(4)], floor = of[dice.nextInt(4)];
        for (int n = 1 + dice.nextInt(3), s = 0; s < n; s++) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) for (int y = 0; y < 4; y++) {
            boolean side = x == 0 || z == 0 || x == w - 1 || z == d - 1;
            if (y == 3 ? dice.nextInt(40) > 0 : side && dice.nextInt(9) > 0) is.put(List.of(x, 4 * s + y, z), y == 3 ? floor : wall);
        }
        List<List<Integer>> at = new ArrayList<>(is.keySet());
        at.sort(Comparator.<List<Integer>>comparingInt(a -> a.get(1)).thenComparingInt(a -> a.get(0)).thenComparingInt(a -> a.get(2)));
        for (int z = 0; z < d; z++) for (int y = 0; y < dice.nextInt(4); y++) is.put(List.of(-1, y, z), facts.stuff(PlainFacts.SOIL));
        Map<List<Integer>, Stuff> now = new HashMap<>(is);
        return new Building(cells(now), at.stream().mapToInt(a -> a.get(0)).toArray(), at.stream().mapToInt(a -> a.get(1)).toArray(), at.stream().mapToInt(a -> a.get(2)).toArray());
    }
    private Cells cells(Map<List<Integer>, Stuff> now) { Stuff soil = facts.stuff(PlainFacts.SOIL); return (x, y, z) -> y < 0 ? soil : now.getOrDefault(List.of(x, y, z), Stuff.AIR); }

    private static String says(Solid.Answer a) { return Arrays.toString(a.goes()) + Arrays.toString(a.vx()) + Arrays.toString(a.vy()) + Arrays.toString(a.vz()); }

    @Test
    void hitAgainAndAgainItAnswersAsTheFirstTime() {
        Solid kept = new Doors.TheSolid();
        int fell = 0;
        for (int h = 0; h < 40; h++) {
            Building b = house();
            boolean[] gone = new boolean[b.size()];
            Building plain = b;
            for (int k = 0; k < 12; k++) {
                // rubble lies on some of it, or a fire has made it weak
                b = plain;
                if (dice.nextInt(2) == 0) {
                    Map<List<Integer>, Stuff> now = new HashMap<>();
                    for (int p = dice.nextInt(30); p > 0; p--) {
                        int i = dice.nextInt(plain.size());
                        Stuff s = plain.found().at(plain.x()[i], plain.y()[i], plain.z()[i]);
                        boolean heavy = dice.nextBoolean();
                        now.put(List.of(plain.x()[i], plain.y()[i], plain.z()[i]), new Stuff(s.name(), s.form(), heavy ? 6 * s.density() : s.density(), s.thickness(), heavy ? s.bend() : .1 * s.bend(), s.turn(), s.opens(), s.cover(), s.cut(), s.natural(), s.rubble(), s.hold(), false));
                    }
                    b = new Building(plain.found(), plain.x(), plain.y(), plain.z(), (x, y, z) -> { Stuff s = now.get(List.of(x, y, z)); return s != null ? s : plain.found().at(x, y, z); });
                }
                boolean[] taken = new boolean[b.size()];
                if (dice.nextInt(3) == 0) taken[dice.nextInt(b.size())] = true;
                List<Solid.Press> press = new ArrayList<>();
                for (int p = dice.nextInt(6); p > 0; p--) { double push = Math.pow(10, 1 + 3 * dice.nextDouble()); press.add(new Solid.Press(dice.nextInt(b.size()), dice.nextInt(6), 300 * push, push)); }
                Solid.Answer a = kept.ask(b, gone.clone(), taken, press);
                assertEquals(says(new Doors.TheSolid().ask(b, gone.clone(), taken, press)), says(a), "house " + h + ", question " + k);
                for (int i = 0; i < gone.length; i++) if (!gone[i] && (taken[i] || a.goes()[i] != Solid.Goes.STANDS)) { gone[i] = true; fell++; }
            }
        }
        assertTrue(fell > 300, "the questions move something: " + fell);
    }

    @Test
    void landThatHasChangedBesideItIsSeen() {
        Solid kept = new Doors.TheSolid();
        int other = 0;
        for (int h = 0; h < 30; h++) {
            Building b = house();
            boolean[] none = new boolean[b.size()], taken = new boolean[b.size()];
            for (int i = 0; i < taken.length; i++) taken[i] = b.y()[i] == 0 && b.x()[i] > 1;
            String was = says(kept.ask(b, none, taken, List.of()));
            for (int z = 0; z < 12; z++) for (int y = 0; y < 4; y++) is.remove(List.of(-1, y, z));
            is.put(List.of(2, 0, -1), facts.stuff(PlainFacts.SOIL));
            Building c = new Building(cells(new HashMap<>(is)), b.x(), b.y(), b.z());
            String now = says(kept.ask(c, none, taken, List.of()));
            assertEquals(says(new Doors.TheSolid().ask(c, none, taken, List.of())), now);
            if (!now.equals(was)) other++;
        }
        assertTrue(other > 0);
    }

    @Test
    void aBurstAfterPiecesHaveHitItIsTheSame() {
        Struck kept = Doors.with(facts).struck();
        Front.Curve curve = facts.substance("tnt").curve(8);
        for (int h = 0; h < 6; h++) {
            Building b = house();
            Front.Land land = new Front.Land() {
                @Override public Stuff at(int x, int y, int z) { return b.found().at(x, y, z); }
                @Override public int top(int x, int z) { for (int y = 12; y >= 0; y--) if (at(x, y, z) != Stuff.AIR) return y; return -1; }
                @Override public int low() { return -4; }
                @Override public int high() { return 16; }
            };
            List<Struck.Came> burst = List.of(new Struck.Burst(0, 2, 1, 2, 8 * 4.6e6, 0, 8, curve, Doors.with(facts).front().run(land, 2, 1, 2, curve))), hit = List.of(new Struck.Hit(0, dice.nextInt(b.size()), 2, 1e5, 400));
            for (List<Struck.Came> came : List.of(hit, burst, hit, burst)) {
                Struck.Work a = kept.begin(b, new boolean[b.size()], came), f = Doors.with(facts).struck().begin(b, new boolean[b.size()], came);
                a.on(9);
                f.on(9);
                assertEquals(f.gone(), a.gone());
                assertEquals(f.bent(), a.bent());
            }
        }
    }
}
