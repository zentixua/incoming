package ua.zentix.destruction.law;

import org.junit.jupiter.api.Test;
import ua.zentix.laws.plain.PlainFacts;
import ua.zentix.laws.seam.*;

import java.util.*;
import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;

/** Wind, shakes and standing pressure through the seam: the real cases of #1699 that no burst and no hand plays, with the bands written before any law was run on them. */
class StirTest {
    private static final Solvers BY = Doors.with(new PlainFacts());
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    /**
     * Out of their bands by the law itself, each with its reason in laws-wind.md of the engine's design. 6: nothing throws weight on a neighbour; 7b: boards bend as if built in at both ends; 8b: the house falls at 0.45 g, between the two strengths that are known;
     * 17d for 0.05 s: how long that wave pressed is a guess.
     */
    private static final Set<String> OUT = Set.of("6", "7b", "8b", "17d 0.05 s");

    static List<Struck.Came> came(Real.Event e, Moved.Seen s) {
        return switch (e) {
            case Real.Wind w -> List.of(new Struck.Wind(0, .6 * w.speed() * w.speed(), w.way() == 0 ? 1 : 0, w.way() == 4 ? 1 : 0, 3));
            case Real.Shake k -> List.of(new Struck.Shake(0, k.g(), k.way(), 2, 10));
            case Real.Air a -> air(a, s);
            default -> throw new IllegalArgumentException();
        };
    }
    /** What presses on both sides of a block holds itself. */
    private static List<Struck.Came> air(Real.Air a, Moved.Seen s) {
        Building b = s.b();
        List<Struck.Came> l = new ArrayList<>();
        for (int i = 0; i < b.size(); i++) {
            double[] p = new double[6];
            for (int k = 0; k < 6; k++) for (int q = 0; q < a.boxes().length; q++) if (Real.in(a.boxes()[q], new int[]{s.back(i)[0] + D[k][0], s.back(i)[1] + D[k][1], s.back(i)[2] + D[k][2]})) p[k] = a.pa()[q];
            for (int k = 0; k < 6; k += 2) { double both = Math.min(p[k], p[k + 1]); p[k] -= both; p[k + 1] -= both; }
            for (int k = 0; k < 6; k++) if (p[k] > 0) l.add(new Struck.Hit(0, i, k, p[k], p[k] * a.seconds() / 2));
        }
        return l;
    }
    private static List<Struck.Gone> ask(Building b, List<Struck.Came> came) {
        Struck.Work w = BY.struck().begin(b, new boolean[b.size()], came);
        assertTrue(w.on(1e9), "it never rests");
        return w.gone();
    }

    private record Result(String id, boolean in, String line) {}
    private static Result judge(Real.Case c) {
        Moved.Seen s = Moved.Seen.of(c.town(), Real.blocks(c.town()));
        List<Struck.Gone> gone = ask(s.b(), came(c.event(), s));
        Set<Integer> is = gone.stream().map(Struck.Gone::block).collect(Collectors.toSet());
        boolean in = true;
        StringBuilder t = new StringBuilder(String.format(Locale.ROOT, "%-10s %s", c.id(), c.name()));
        for (Real.Band b : c.bands()) {
            int[] of = IntStream.range(0, s.b().size()).filter(i -> b.where().test(s.back(i)) && b.what().test(c.town().at(s.back(i)[0], s.back(i)[1], s.back(i)[2]))).toArray();
            double q = (double) Arrays.stream(of).filter(is::contains).count() / of.length;
            boolean ok = q >= b.low() - 1e-9 && q <= b.high() + 1e-9;
            in &= ok;
            t.append(String.format(Locale.ROOT, " | %s %.1f %% (%.1f to %.0f)%s", b.of(), 100 * q, 100 * b.low(), 100 * b.high(), ok ? "" : " <-"));
        }
        if (!gone.isEmpty()) t.append(String.format(Locale.ROOT, " | from %.2f to %.2f s", gone.getFirst().when(), gone.getLast().when()));
        return new Result(c.id(), in, t.toString());
    }

    @Test
    void theRealCasesLieInTheirBands() {
        List<Result> l = java.util.stream.Stream.concat(Real.cases().stream(), Real.again().stream()).filter(c -> !(c.event() instanceof Real.Take || c.event() instanceof Real.Gift)).toList().parallelStream().map(StirTest::judge).toList();
        l.forEach(r -> System.out.println((r.in ? "ok  " : "OUT ") + r.line));
        System.out.println(l.stream().filter(Result::in).count() + " of " + l.size());
        assertEquals(OUT, l.stream().filter(r -> !r.in).map(Result::id).collect(Collectors.toSet()));
    }

    private static final Struck.Wind STORM = new Struck.Wind(0, .6 * 54.5 * 54.5, 1, 0, Struck.STAYS);
    private static Set<Integer> blocks(List<Struck.Gone> l) { return l.stream().map(Struck.Gone::block).collect(Collectors.toSet()); }

    /** It rises: first a few boards, the rest as the wind grows. What has borne the whole of it bears it again, by itself and at the end of an hour; nobody adds gusts up. */
    @Test
    void whatIsWeakestGoesFirstAndWhatStandsGoesOnStanding() {
        Building b = Moved.Seen.of(Buildings.cottage(), Real.blocks(Buildings.cottage())).b();
        List<Struck.Gone> first = ask(b, List.of(STORM));
        assertTrue(first.size() > 20 && first.size() < b.size(), first.size() + " of " + b.size());
        assertTrue(first.getFirst().when() < first.getLast().when() && first.getFirst().when() > 0);
        boolean[] gone = new boolean[b.size()];
        for (Struck.Gone g : first) gone[g.block()] = true;
        Struck.Work again = BY.struck().begin(b, gone, List.of(new Struck.Wind(-3600, STORM.pa(), 1, 0, Struck.STAYS)));
        assertTrue(again.on(1e9));
        assertEquals(List.of(), again.gone());
    }

    /** A burst in a storm takes at least what either does alone; what the storm takes of the opened house comes after the burst. */
    @Test
    void aBurstAndAStormMeetInOneHouse() {
        Building b = Moved.Seen.of(Buildings.cottage(), Real.blocks(Buildings.cottage())).b();
        Struck.Wind wind = new Struck.Wind(-60, .6 * 36 * 36, 1, 0, Struck.STAYS);
        Struck.Burst burst = new Struck.Burst(0, 3, 0, 3, 1 * Doors.TNT, 0, 1, Doors.tnt(1), null);
        List<Struck.Gone> w = ask(b, List.of(wind)), u = ask(b, List.of(burst)), both = ask(b, List.of(burst, wind));
        System.out.println("wind " + w.size() + ", burst " + u.size() + ", both " + both.size() + " of " + b.size());
        assertTrue(both.size() >= Math.max(w.size(), u.size()));
        // one that is over when the burst comes does nothing to what it leaves
        assertEquals(blocks(u), blocks(ask(b, List.of(burst, new Struck.Wind(-60, .6 * 15 * 15, 1, 0, 3)))));
    }

    /** Nothing that stands falls in the wind of any ordinary day. */
    @Test
    void anOrdinaryWindHarmsNothing() {
        for (Real.Case c : Real.cases()) {
            Building b = Moved.Seen.of(c.town(), Real.blocks(c.town())).b();
            if (b.size() > 6000) continue;
            for (int k = 0; k < 4; k++) assertEquals(List.of(), ask(b, List.of(new Struck.Wind(0, 240, k == 0 ? 1 : k == 1 ? -1 : 0, k == 2 ? 1 : k == 3 ? -1 : 0, Struck.STAYS))), c.id() + " from " + k);
        }
    }

    /** What the ground's own speed does to a house, as blasting practice has it: nothing at 0.2 m/s, whatever the beat; masonry is down at 0.8, wood stands it. {@link ua.zentix.laws.run} asks nothing under the first. */
    @Test
    void whatAQuickJoltDoesGoesByTheSpeedOfTheGround() {
        Town[] of = {Twenty.village(Stuffs.BRICK, Stuffs.CONCRETE), Twenty.village(Stuffs.BRICK, Stuffs.BOARDS), Real.stone(6, 5), Cases.wood()};
        for (int k = 0; k < of.length; k++) {
            Building b = Moved.Seen.of(of[k], Real.blocks(of[k])).b();
            for (double f : new double[]{10, 80, 400}) for (double v : new double[]{.2, .8}) {
                int gone = ask(b, List.of(new Struck.Shake(0, v * 2 * Math.PI * f / 9.81, 0, f, 1 / f))).size();
                if (v < .5 || k == 3) assertEquals(0, gone, k + " at " + f + " Hz, " + v); else assertTrue(gone > b.size() / 2, k + " at " + f + " Hz: " + gone);
            }
        }
    }
}
