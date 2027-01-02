package ua.zentix.laws.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** A few runs of each line of the mark (docs/design/laws/laws-core.md); the whole of it: {@code ./gradlew :laws:trial --args="Trials order -9 0 20"} and the others in {@code laws/trials.sh}. Scenes: {@link Scene#of}. */
class CoreTest {
    private static void same(String what, Game g, Runs.End want) {
        Runs.End e = Runs.end(g);
        assertNull(e.against(want), what);
        assertTrue(e.whole(), () -> what + ": the sum does not close: " + e.count() + ", chests lost " + e.lost() + ", twice " + e.twice());
    }

    /** Shuffled input, order of work by chance or the worst there is, guards and disk that answer late. */
    @ParameterizedTest @ValueSource(ints = {-1, -4, -5, -6, 1})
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

    /** The rule of waiting taken out: a check that does not notice it proves nothing. */
    @Test
    void noticesWhenNobodyWaits() {
        Scene s = Scene.of(-1, 0, 0);
        Runs.End want = Runs.end(Runs.settle(s));
        int seen = 0;
        for (int k = 0; k < 4; k++) { try { if (Runs.end(Trials.mixed(s, k, Wait.Rule.NONE, 20, 20, true)).against(want) != null) seen++; } catch (RuntimeException e) { seen++; } }
        assertTrue(seen > 0);
    }
}
