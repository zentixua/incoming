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
}
