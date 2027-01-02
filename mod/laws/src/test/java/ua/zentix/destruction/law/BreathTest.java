package ua.zentix.destruction.law;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;
import ua.zentix.laws.seam.Struck;

/** What a shut place breathes out by its openings after a burst in it. */
class BreathTest {
    /** By tick: kg out (below 0: in) a second, and kg of soot in all. */
    private record Breathed(List<double[]> ticks, double soot, double seconds) {
        double sum(double from, double to) {
            double s = 0;
            for (int k = (int) Math.round(from * 20); k < Math.min(ticks.size(), Math.round(to * 20)); k++) s += ticks.get(k)[0] * .05;
            return s;
        }
    }

    private static Breathed breathed(String what, Gas.Land land, Stream.Charge c, List<Stream.Opens> opens, int... face) {
        List<double[]> t = new ArrayList<>();
        double[] soot = new double[1];
        long began = System.nanoTime();
        assertNull(Stream.of(land, List.of(c), opens, List.of(), (tick, l) -> {
            assertEquals(t.size(), tick);
            double kg = 0, j = 0;
            for (Struck.Out o : l) {
                kg += o.kg();
                j += o.joules();
                soot[0] += o.soot();
            }
            t.add(new double[]{kg / .05, l.size(), kg > 0 ? 288 + j / kg / 1005 : 288});
        }));
        Breathed b = new Breathed(t, soot[0], (System.nanoTime() - began) / 1e9);
        StringBuilder s = new StringBuilder();
        for (int k = 0; k < t.size(); k = k < 20 ? k + 2 : k + 10) s.append(String.format(Locale.ROOT, " %.2f:%.0f/%.0fK", k * .05, t.get(k)[0], t.get(k)[2]));
        System.out.printf(Locale.ROOT, "BREATH %s: %.2f s of work, %d ticks, soot %.3f kg;%s%n", what, b.seconds, t.size(), b.soot, s);
        return b;
    }

    /** The hill of the lab's scene: a hall of 30 by 19 by 10 behind a passage of 8 by 3 by 3. */
    private static boolean hill(int x, int y, int z) {
        if (y < 0) return true;
        if (x < 0 || x > 50 || y > 17 || Math.abs(z) > 31) return false;
        return !(x < 8 && Math.abs(z) <= 1 && y < 3) && !(x >= 8 && x < 38 && Math.abs(z) * 2 <= 19 && y < 10);
    }

    @Test
    void aCaveBlowsAndBreathesBack() {
        Breathed b = breathed("cave, 500 kg", BreathTest::hill, new Stream.Charge(23, 1, 0, 500, 0), List.of());
        double most = b.ticks.stream().mapToDouble(t -> t[0]).max().orElseThrow(), least = b.ticks.stream().mapToDouble(t -> t[0]).min().orElseThrow();
        assertTrue(most > 1000, "blows: " + most);
        assertTrue(least < -50, "breathes back: " + least);
        // no more than it had, and of its soot no more than there was
        assertTrue(b.sum(0, 1e6) < 7500 && b.soot < 500 * .00556, b.sum(0, 1e6) + ", " + b.soot);
    }

    /** The hollow goes on as the worked air would: the same cave, worked three times as long. */
    @Test
    void theHollowGoesOnAsTheAir() {
        double was = Stream.EVEN, pace = Stream.PACE, large = Stream.LARGE;
        try {
            Breathed hollow = breathed("hollow", BreathTest::hill, new Stream.Charge(23, 1, 0, 100, 0), List.of());
            Stream.EVEN = 3.5;
            Stream.PACE = Stream.LARGE = 1e9;
            Breathed air = breathed("air to 2 s", BreathTest::hill, new Stream.Charge(23, 1, 0, 100, 0), List.of());
            double a = hollow.sum(0, 1.6), c = air.sum(0, 1.6);
            System.out.printf(Locale.ROOT, "BREATH out till 1.6 s: hollow %.0f kg, air %.0f%n", a, c);
            assertEquals(1, a / c, .25);
        } finally {
            Stream.EVEN = was;
            Stream.PACE = pace;
            Stream.LARGE = large;
        }
    }

    /** A brick hut of 7 by 5 by 4 with a window of one block; then its wall goes. */
    @Test
    void aHouseGivesByItsWindowAndByTheWallThatGoes() {
        Gas.Land hut = (x, y, z) -> y < 0 || x >= -1 && x <= 7 && z >= -1 && z <= 5 && y <= 4 && (x == -1 || x == 7 || z == -1 || z == 5 || y == 4) && !(x == -1 && y == 1 && z == 2);
        Breathed shut = breathed("hut, .2 kg", hut, new Stream.Charge(3, 0, 2, .2, 0), List.of());
        assertTrue(shut.ticks.stream().allMatch(t -> t[1] <= 1), "by the window alone");
        List<Stream.Opens> wall = new ArrayList<>();
        for (int y = 0; y < 4; y++) for (int z = 0; z < 5; z++) wall.add(new Stream.Opens(7, y, z, .03));
        Breathed open = breathed("hut whose wall goes, 2 kg", hut, new Stream.Charge(3, 0, 2, 2, 0), wall);
        assertTrue(open.ticks.stream().anyMatch(t -> t[1] > 15));
        assertTrue(open.sum(0, 1) > 2 * shut.sum(0, 1));
    }

    /** A wall that goes when the room is a hollow already lets it out all the same; and whoever stands there feels the same whether somebody listens or not. */
    @Test
    void aLateWallIsAWayOut() {
        Gas.Land house = (x, y, z) -> y < 0 || x >= -1 && x <= 12 && z >= -1 && z <= 12 && y <= 6 && (x == -1 || x == 12 || z == -1 || z == 12 || y == 6) && !(x == -1 && y == 1 && z == 2);
        List<Stream.Opens> wall = new ArrayList<>();
        for (int y = 0; y < 5; y++) for (int z = 0; z < 12; z++) wall.add(new Stream.Opens(12, y, z, .7));
        Stream.Charge c = new Stream.Charge(6, 0, 6, 5, 0);
        Breathed b = breathed("house whose wall goes at .7 s", house, c, wall);
        assertTrue(b.ticks.subList(0, 13).stream().allMatch(t -> t[1] <= 1) && b.ticks.subList(14, 20).stream().anyMatch(t -> t[1] > 50), "the wall is no way out");
        List<Stream.Who> who = List.of(new Stream.Who(2, 1, 9, .01));
        Stream.Felt alone = Stream.of(house, List.of(c), wall, who)[0], heard = Stream.of(house, List.of(c), wall, who, (tick, l) -> {})[0];
        assertArrayEquals(alone.over(), heard.over());
        assertArrayEquals(alone.v(), heard.v());
        assertEquals(alone.heat(), heard.heat());
    }

    /** By hand: burst and burning raise the pressure of 140 m³ of air, and what is over goes out as it cools by spreading. The window is sharp-edged, and in so short a time the walls take little. */
    @Test
    void asMuchGoesAsByHand() {
        Gas.Land hut = (x, y, z) -> y < 0 || x >= 0 && x <= 8 && z >= 0 && z <= 6 && y <= 4 && (x == 0 || x == 8 || z == 0 || z == 6 || y == 4) && !(x == 4 && y == 1 && z == 0);
        Breathed b = breathed("hut of 140 m3, .2 kg", hut, new Stream.Charge(4, 1, 3, .2, 0), List.of());
        double rise = .2 * (4.6e6 + 10.4e6) * .4 / 140 / 101325, leaves = 140 * 1.225 * (1 - Math.pow(1 + rise, -1 / 1.4)), most = 0, sum = 0;
        for (double[] t : b.ticks) most = Math.max(most, sum += t[0] * .05);
        System.out.printf(Locale.ROOT, "BREATH by hand %.1f kg, by the law %.1f%n", leaves, most);
        assertEquals(leaves, most, .2 * leaves);
        assertTrue(b.soot > 0 && b.soot < .2 * .00556);
    }

    @Test
    void whatIsShutOrOpenGivesNothing() {
        assertTrue(breathed("shut", (x, y, z) -> y < 0 || y > 3 || Math.abs(x) > 5 || Math.abs(z) > 5, new Stream.Charge(0, 0, 0, 5, 0), List.of()).ticks.isEmpty());
        assertTrue(breathed("field", (x, y, z) -> y < 0, new Stream.Charge(0, 0, 0, 5, 0), List.of()).ticks.isEmpty());
    }
}
