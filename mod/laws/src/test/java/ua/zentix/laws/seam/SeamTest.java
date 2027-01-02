package ua.zentix.laws.seam;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Doors;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.plain.Plain;
import ua.zentix.laws.plain.PlainFacts;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static ua.zentix.laws.plain.PlainFacts.*;

/** What the seams promise, of the stand-ins and of the real ones alike: in {@link #solvers} goes the one that is built. */
class SeamTest {
    static List<Solvers> solvers() { return List.of(Plain.with(new PlainFacts()), Doors.with(new PlainFacts())); }

    /** A wall of boards on the ground with a roof on it, in the numbers of its lowest corner. */
    private static Building hut(Facts f) {
        List<int[]> l = new ArrayList<>();
        for (int y = 0; y < 4; y++) for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) if (y == 3 || x == 0 || x == 4 || z == 0 || z == 4) l.add(new int[]{x, y, z});
        int[][] at = new int[3][l.size()];
        Set<List<Integer>> is = new HashSet<>();
        for (int i = 0; i < l.size(); i++) { for (int k = 0; k < 3; k++) at[k][i] = l.get(i)[k]; is.add(List.of(l.get(i)[0], l.get(i)[1], l.get(i)[2])); }
        Cells land = (x, y, z) -> y < 0 ? f.stuff(SOIL) : is.contains(List.of(x, y, z)) ? f.stuff(BOARDS) : Stuff.AIR;
        return new Building(land, at[0], at[1], at[2]);
    }
    private static Front.Land land(Building b) {
        return new Front.Land() {
            @Override public Stuff at(int x, int y, int z) { return b.found().at(x, y, z); }
            @Override public int top(int x, int z) { return x >= 0 && x < 5 && z >= 0 && z < 5 ? 3 : -1; }
            @Override public int low() { return -4; }
            @Override public int high() { return 8; }
        };
    }

    @ParameterizedTest @MethodSource("solvers")
    void whatNobodyTouchesStands(Solvers s) {
        Building b = hut(s.facts());
        Solid.Answer a = s.solid().ask(b, new boolean[b.size()], new boolean[b.size()], List.of());
        assertTrue(Arrays.stream(a.goes()).allMatch(g -> g == Solid.Goes.STANDS));
    }

    /** The past never changes: what went before a moment is the same whether or not something comes after it. */
    @ParameterizedTest @MethodSource("solvers")
    void whatComesLaterChangesNothingThatWas(Solvers s) {
        Building b = hut(s.facts());
        Front.Curve c = s.facts().substance("tnt").curve(120);
        Struck.Burst one = new Struck.Burst(0, -2, 0, 2, 120 * 4.6e6, 0, 120, c, s.front().run(land(b), -2, 0, 2, c)), two = new Struck.Burst(1, 6, 0, 2, 120 * 4.6e6, 0, 120, c, s.front().run(land(b), 6, 0, 2, c));
        Struck.Work alone = s.struck().begin(b, new boolean[b.size()], List.of(one)), both = s.struck().begin(b, new boolean[b.size()], List.of(one, two));
        alone.on(1);
        both.on(1);
        assertFalse(alone.gone().isEmpty());
        assertEquals(alone.gone(), both.gone());
        // and worked in two goes it is the same as in one
        both.on(9);
        Struck.Work again = s.struck().begin(b, new boolean[b.size()], List.of(one, two));
        again.on(9);
        assertEquals(again.gone(), both.gone());
    }

    /** Asked in the middle of a step, heat comes to the same as when nobody asks. */
    @ParameterizedTest @MethodSource("solvers")
    void twoHalvesOfAStepAreTheWhole(Solvers s) {
        Heat.Place p = new Heat.Place() {
            @Override public int code(int x, int y, int z) { return y == 0 ? LOG : AIR; }
            @Override public Cells cells() { return (x, y, z) -> s.facts().stuff(code(x, y, z)); }
            @Override public double oxygen(int x, int y, int z) { return .28; }
            @Override public double warmth(int x, int y, int z) { return 288; }
            @Override public double wind(int axis) { return 0; }
        };
        List<Heat.Warm> lit = List.of(new Heat.Warm(0, 0, 0, LOG, 0, new TreeMap<>(), 0));
        Heat.Answer whole = s.heat().on(lit, p, s.facts(), 4), half = s.heat().on(s.heat().on(lit, p, s.facts(), 1.5).now(), p, s.facts(), 2.5);
        assertEquals(whole.now(), half.now());
        assertFalse(whole.now().isEmpty());
    }

    @ParameterizedTest @MethodSource("solvers")
    void whatIsLooseFallsAndLiesDown(Solvers s) {
        Motion.Land land = new Motion.Land() {
            @Override public int code(int x, int y, int z) { return y < 0 ? SOIL : AIR; }
            @Override public Stuff stuff(int code) { return s.facts().stuff(code); }
            @Override public int high() { return 320; }
        };
        Motion.Body b = new Motion.Body(7, new int[1], new int[1], new int[1], new int[]{BRICK}, new long[]{450_000_000}, new double[]{.5, 5, .5}, new double[3], new double[]{0, 0, 0, 1}, new double[3]);
        int ticks = 0;
        Motion.Went w;
        do { w = s.motion().on(List.of(b), land, new double[]{0, -9.81, 0}, .05).getFirst(); b = w.now(); ticks++; } while (b != null && ticks < 200);
        assertEquals(List.of(new Motion.Lays(0, 0, 0, 0)), w.lays());
        // five metres by hand: one second
        assertEquals(20, ticks, 2);
        assertFalse(w.hits().isEmpty());
    }

    /** A hut of bricks with a window: what the real law lets out by it. */
    @org.junit.jupiter.api.Test
    void theGasOfABurstLeavesByTheWindow() {
        Solvers s = Doors.with(new PlainFacts());
        Building b = brickHut(s);
        double kg = .2;
        Struck.Work w = s.struck().begin(b, new boolean[b.size()], List.of(burst(s, b, kg, 3)));
        assertFalse(w.on(.05), "nothing breaks, and it still blows");
        int first = w.out().size();
        assertTrue(w.on(9));
        assertTrue(first > 0 && first < w.out().size() && w.rests() >= w.out().getLast().to());
        assertTrue(w.gone().isEmpty(), "a hut that stands: " + w.gone().size());
        List<Struck.Out> out = w.out();
        assertFalse(out.isEmpty());
        for (Struck.Out o : out) assertTrue(o.x() == 4 && o.y() == 1 && o.z() == 0 && o.face() == 5, "by the window alone: " + o);
        double all = out.stream().mapToDouble(Struck.Out::kg).sum(), hot = out.stream().mapToDouble(Struck.Out::joules).sum(), soot = out.stream().mapToDouble(Struck.Out::soot).sum(), air = 7 * 5 * 4 * 1.225;
        System.out.printf("out of a shut room of %.0f kg of air with %.1f kg of TNT by its window: %.1f kg, %.2f MJ, %.2f g of soot, in %.2f s%n", air, kg, all, hot / 1e6, soot * 1e3, out.getLast().to());
        // by hand: the burst and the burning after it raise the pressure, and what is over goes out as it cools by spreading. A sharp-edged hole and walls that take nothing
        double rise = kg * (4.6e6 + 10.4e6) * .4 / 140 / 101325, leaves = air * (1 - Math.pow(1 + rise, -1 / 1.4));
        assertEquals(leaves, all, .2 * leaves);
        assertTrue(soot > 0 && soot < kg * .00556);
    }

    /** What goes off before the window brings its soot in with no gas the law knows of: none is told. A wall that is blown out is a way out as well. */
    @org.junit.jupiter.api.Test
    void aBurstOutOfDoorsPutsNoSootInside() {
        Solvers s = Doors.with(new PlainFacts());
        Building b = brickHut(s);
        Struck.Work w = s.struck().begin(b, new boolean[b.size()], List.of(burst(s, b, 1, -4)));
        w.on(9);
        assertEquals(0, w.out().stream().mapToDouble(Struck.Out::soot).sum());
        Struck.Work big = s.struck().begin(b, new boolean[b.size()], List.of(burst(s, b, 8, 3)));
        big.on(9);
        assertFalse(big.gone().isEmpty());
        assertTrue(big.out().stream().anyMatch(o -> o.face() != 5), "only by the window");
        assertTrue(big.out().stream().mapToDouble(Struck.Out::soot).sum() <= 8 * .00556);
    }

    private static Struck.Burst burst(Solvers s, Building b, double kg, int z) {
        Front.Curve c = s.facts().substance("tnt").curve(kg);
        return new Struck.Burst(0, 4, 1, z, kg * 4.6e6, 0, kg, c, s.front().run(land(b), 4, 1, z, c));
    }

    private static Building brickHut(Solvers s) {
        List<int[]> l = new ArrayList<>();
        for (int y = 0; y < 5; y++) for (int x = 0; x < 9; x++) for (int z = 0; z < 7; z++) if ((y == 4 || x == 0 || x == 8 || z == 0 || z == 6) && !(z == 0 && y == 1 && x == 4)) l.add(new int[]{x, y, z});
        Set<List<Integer>> is = new HashSet<>();
        int[][] at = new int[3][l.size()];
        for (int i = 0; i < l.size(); i++) { for (int k = 0; k < 3; k++) at[k][i] = l.get(i)[k]; is.add(List.of(l.get(i)[0], l.get(i)[1], l.get(i)[2])); }
        return new Building((x, y, z) -> y < 0 ? s.facts().stuff(SOIL) : is.contains(List.of(x, y, z)) ? s.facts().stuff(BRICK) : Stuff.AIR, at[0], at[1], at[2]);
    }

    /** Two charges of one moment press together: in two rooms of a wooden house they take most of it, one after the other a quarter. Whoever lists them first; and half and half in one place are the whole. */
    @org.junit.jupiter.api.Test
    void twoOfOneMomentPressTogether() {
        Solvers s = Doors.with(new PlainFacts());
        Map<List<Integer>, Integer> is = new HashMap<>();
        for (int y = 0; y < 4; y++) for (int x = 0; x < 13; x++) for (int z = 0; z < 8; z++) {
            boolean wall = x == 0 || x == 12 || z == 0 || z == 7 || x == 6 && !(z == 3 && y < 2), door = x == 6 && z == 0 && y < 2;
            if (y == 3 || wall && !door) is.put(List.of(x, y, z), BOARDS);
        }
        List<List<Integer>> l = new ArrayList<>(is.keySet());
        l.sort(Comparator.<List<Integer>>comparingInt(p -> p.get(1)).thenComparingInt(p -> p.get(0)).thenComparingInt(p -> p.get(2)));
        Building b = new Building((x, y, z) -> y < 0 ? s.facts().stuff(SOIL) : s.facts().stuff(is.getOrDefault(List.of(x, y, z), AIR)), l.stream().mapToInt(p -> p.get(0)).toArray(), l.stream().mapToInt(p -> p.get(1)).toArray(), l.stream().mapToInt(p -> p.get(2)).toArray());
        Set<Integer> both = gone(s, b, at(s, 0, 3, 3, .7), at(s, 0, 9, 4, .7)), after = gone(s, b, at(s, 0, 3, 3, .7), at(s, 20, 9, 4, .7));
        assertTrue(both.size() > 2 * after.size(), both.size() + " together, " + after.size() + " one after the other, of " + b.size());
        assertEquals(both, gone(s, b, at(s, 0, 9, 4, .7), at(s, 0, 3, 3, .7)));
        assertEquals(gone(s, b, at(s, 0, 3, 3, 1.4)), gone(s, b, at(s, 0, 3, 3, .7), at(s, 0, 3, 3, .7)));
    }
    private static Struck.Burst at(Solvers s, double when, int x, int z, double kg) { return new Struck.Burst(when, x, 0, z, kg * 4.6e6, 0, kg, s.facts().substance("tnt").curve(kg), null); }
    private static Set<Integer> gone(Solvers s, Building b, Struck.Burst... l) {
        Struck.Work w = s.struck().begin(b, new boolean[b.size()], List.of(l));
        assertTrue(w.on(1e9));
        Set<Integer> g = new TreeSet<>();
        for (Struck.Gone o : w.gone()) g.add(o.block());
        return g;
    }

    /** A charge in a cellar lies under all that is built: its gas lifts the floor over it as if the soil around were a part of the house. */
    @org.junit.jupiter.api.Test
    void aChargeUnderTheLowestBlockLiftsTheFloor() {
        Solvers s = Doors.with(new PlainFacts());
        int[] x = new int[49], y = new int[49], z = new int[49];
        for (int i = 0; i < 49; i++) { x[i] = i / 7; z[i] = i % 7; }
        Building b = new Building((p, q, r) -> q == 0 && p >= 0 && p < 7 && r >= 0 && r < 7 ? s.facts().stuff(BOARDS) : q >= 0 || q >= -3 && p > 0 && p < 6 && r > 0 && r < 6 ? Stuff.AIR : s.facts().stuff(SOIL), x, y, z);
        Struck.Work w = s.struck().begin(b, new boolean[49], List.of(new Struck.Burst(0, 3, -3, 3, 8 * 4.6e6, 0, 8, s.facts().substance("tnt").curve(8), null)));
        assertTrue(w.on(1e9));
        assertTrue(w.gone().size() >= 25, "of the 25 over the cellar: " + w.gone().size());
        assertTrue(w.out().stream().allMatch(o -> o.y() <= 0), "counted as it was asked: " + w.out());
    }
}
