package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL30;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatterCostTest {
    @Test
    void aSlowCardGetsLargerCellsUntilItKeepsUpAndNeverSwings() {
        double c = 1, before = 0; int turns = 0;
        for (int i = 0; i < 200; i++) {
            double n = MatterCost.next(c, 28 / (c * c), 28 / (c * c), 16, 7);          // cost falls with the square of the cell
            if ((n - c) * before < 0) turns++;
            if (n != c) before = n - c;
            c = n;
        }
        assertTrue(28 / (c * c) <= 7.01, "keeps up: " + c); assertTrue(turns <= 1, "settles");
        assertEquals(1, MatterCost.next(1, 1, 1, 16, 7)); assertEquals(MatterCost.MOST, MatterCost.next(4, 900, 900, 900, 7));
    }

    /** Trails over a raid: what gives way pays for the card's time first, the strikes' cells stay as they are without it; and are let go before it. */
    @Test
    void whatGivesWayPaysFirst() {
        double[] c = {1, 1}; for (int i = 0; i < 200; i++) { double own = 9 / (c[1] * c[1]), step = 3 + own; c = MatterCost.next(c[0], c[1], own / step, 12, step, step, 10, 7); assertEquals(1, c[0]); }
        assertTrue(3 + 9 / (c[1] * c[1]) <= 7.01 && c[1] < 2, "" + c[1]);
        c = new double[] {1, 1}; for (int i = 0; i < 200; i++) { double own = 1 / (c[1] * c[1]), step = 20 / (c[0] * c[0]) + own; c = MatterCost.next(c[0], c[1], own / step, 12, step, step, 10, 7); }
        assertTrue(20 / (c[0] * c[0]) + 1 / (c[1] * c[1]) <= 7.01, "a strike too dear by itself: " + c[0]);
        c = MatterCost.next(2, 4, .5, 12, 1, 1, 10, 7); assertTrue(c[0] < 2 && c[1] == 4); c = MatterCost.next(1, 4, .5, 12, 1, 1, 10, 7); assertTrue(c[0] == 1 && c[1] < 4);
        c = MatterCost.next(2, 3, 0, 12, 9, 9, 16, 7); assertTrue(c[0] > 2 && c[1] < 3, "nothing gives way");
        c = MatterCost.next(1, 1, .5, 1, 9, 9, 10, 7); assertTrue(c[0] > 1 && c[1] == 1, "it is as coarse as it can be for the bricks already");
    }

    /** One thin trail beside a strike too dear by itself: the strike's cells come to what they are without it, as fast. */
    @Test
    void aThinTrailDoesNotHoldAStrikeBack() {
        double alone = 1; double[] c = {1, 1};
        for (int i = 0; i < 12; i++) {
            double step = 40 / (alone * alone); alone = MatterCost.next(alone, step, step, 40, 7);
            double own = .3 / (c[1] * c[1]), both = 40 / (c[0] * c[0]) + own; c = MatterCost.next(c[0], c[1], own / both, 12, both, both, 40, 7);
            assertEquals(alone, c[0], .03 * alone, "window " + i);
        }
    }

    /** A house's smoke over the budget by its picture, which larger cells do not make cheaper: they come back from a burst's first seconds. A raid's steps still get theirs. */
    @Test
    void thePictureDoesNotCoarsenTheCells() {
        double c = MatterCost.MOST; for (int i = 0; i < 60; i++) { double step = 1.3 + .9 / c; c = MatterCost.next(c, 7.2 + step, step, 9, 7); }
        assertTrue(c < 1.5, "" + c);
        c = 1; for (int i = 0; i < 60; i++) { double step = 9 + 6 / c; c = MatterCost.next(c, 11 + step, step, 25, 7); }
        assertEquals(MatterCost.MOST, c);
    }

    /** A house's smoke whose steps take a fifth of the card keeps about the same cells at 30 frames a second as at 120, though a frame then holds four times as much of a step. */
    @Test
    void cellsDoNotGoByTheFrameRate() {
        for (double fps : new double[]{30, 60, 120}) {
            double c = 1; for (int i = 0; i < 100; i++) { double step = 216 / fps / Math.sqrt(c);      // 7.2 ms a frame at 30, measured
                c = MatterCost.next(c, 5.5 + step, step, 1000 / fps, 7); }
            assertTrue(c < 1.05, fps + " frames a second: " + c);
        }
    }

    /** A card so slow that the smoke itself makes the frames long: the steps get no more of a frame than the picture leaves of two budgets, and no more for the frames growing. */
    @Test
    void theSmokesOwnFramesDoNotLoosenTheRule() {
        double c = 1, step = 0; for (int i = 0; i < 200; i++) { step = 24 / c; c = MatterCost.next(c, 5 + step, step, 25 + step, 12); }
        assertTrue(step <= 19.01, "steps " + step + " ms of a frame, cells " + c);
    }

    /** The card's waiting for the thread is no cost of a step; a step ten times as dear as usual is seen at once. */
    @Test
    void onlyWaitingIsTakenOff() { assertEquals(5.5, MatterCost.steps(7.2, 5.5, 4)); assertEquals(26, MatterCost.steps(30, 3, 4)); assertEquals(4, MatterCost.steps(4, 5, 3)); assertEquals(9, MatterCost.steps(9, Double.NaN, 3)); }

    /** Seconds a driver takes to compile are no stall of the card; a stall is, whatever the thread did. */
    @Test
    void compilingIsNoStall() {
        assertEquals(20, MatterCost.card(3020, 3000)); assertEquals(1190, MatterCost.card(1200, 10)); assertEquals(0, MatterCost.card(5, 9));
    }

    /** A camera on a missile keeps its past; an eye put elsewhere has none that fits. */
    @Test
    void aFlyingCameraIsNoJump() {
        assertFalse(MatterDraw.jumped(12, 1 / 60.));                 // a missile's camera, a frame at 60 a second
        assertFalse(MatterDraw.jumped(240, .5));
        assertTrue(MatterDraw.jumped(17, 1 / 60.)); assertTrue(MatterDraw.jumped(1500, 1));
    }

    /** The memory written in docs/design/matter/picture.md is counted by these sizes. */
    @Test
    void theBytesOfATexelAreCounted() {
        assertEquals(8, MatterGl.texel(GL30.GL_RGBA16F)); assertEquals(16, MatterGl.texel(GL30.GL_RGBA32F));
        assertEquals(4, MatterGl.texel(GL30.GL_R32F)); assertEquals(2, MatterGl.texel(GL30.GL_R16UI));
    }

    /** A slow game gets its larger cells as soon as a fast one, not after as many frames; a few frames alone tell nothing. */
    @Test
    void aSlowGameIsRelievedAsSoonAsAFastOne() {
        for (double fps : new double[] {4, 10, 20, 30, 60, 75}) {
            int n = 1; while (!MatterCost.weighs(n, n * 1000 / fps)) n++;
            assertTrue(n >= 3 && n / fps <= Math.max(.45, 3 / fps), "at " + fps + " a second after " + n / fps + " s");
        }
        assertFalse(MatterCost.weighs(2, 700));
    }

    /** A megaton's first second: steps of 130 ms at four frames a second. Two windows bring them near the coarsest there are. */
    @Test
    void aCrawlingGameGetsLargeCellsInTwoWindows() {
        double c = 1.4; for (int i = 0; i < 2; i++) { double step = 130 * 1.4 / c; c = MatterCost.next(c, 4 + step, step, 100, 7); }
        assertTrue(c > 3.4, "cells " + c); assertTrue(MatterCost.next(1, 134, 130, 50, 7) <= 1.4);
    }

    /**
     * A card by its times, ms: all else of a frame, a step with its light ({@code scarce}: bricks are short and it stays, else it falls with the root of the cells' size), the picture's passes that go by the screen, its rays;
     * {@code sync}: a frame lasts whole refreshes of so many ms, 0: none, {@code cap}: no less than this. Windows of the law follow one another; {a frame, the smoke in it, cells, share of rays, 1 where steps are rare, how
     * often the frame got longer than 20 ms and how often the steps changed in the last half}.
     */
    private static double[] plays(double rest, double step, boolean scarce, double fixed, double rays, double budget, double sync, double cap, int windows) {
        Relief r = new Relief(); double c = 1, frame = rest, smoke = 0; int falls = 0, flips = 0;
        for (int i = 0; i < windows; i++) {
            double picture = fixed + rays * r.rays, steps = 0, each = (scarce ? step : step / Math.sqrt(c)) / (r.rare ? 100 : 50), was = frame; frame = cap;
            for (int k = 0; k < 60; k++) { steps = each * frame; double f = Math.min(rest + picture + steps, 100); if (sync > 0) f = Math.ceil(f / sync - 1e-9) * sync; f = Math.max(f, cap); if (f <= frame) break; frame = f; }
            smoke = steps + picture; if (i > windows / 2 && was <= 20 && frame > 20) falls++;
            double all = c; boolean rare = r.rare; c = MatterCost.next(c, smoke, steps, frame, budget); r.steps(scarce, all, smoke, steps, frame, budget); r.rays(smoke, steps, frame, budget); if (i > windows / 2 && rare != r.rare) flips++;
        }
        return new double[]{frame, smoke, c, r.rays, r.rare ? 1 : 0, falls, flips};
    }

    /**
     * The game of 29.12 on an RTX 3050 Laptop, by its log: a step with its light 33 ms with 350 bricks whatever the cells, which were four times as large for long, the picture 10 ms, all else of a frame 9. Twenty steps a second
     * took two thirds of the card, and the frame was 54 ms for ten minutes on end.
     */
    @Test
    void aLongBattleDoesNotHoldAWeakCard() {
        double[] is = plays(9, 33, true, 3, 7, 7, 0, 0, 400); assertTrue(is[0] < 22, "a frame of " + is[0]); assertTrue(is[1] < 13, "the smoke in it " + is[1]); assertEquals(1, is[4]);
        assertTrue(plays(9, 33, true, 3, 7, 7, 0, 0, 10)[0] < 28, "within some seconds");
    }

    /** Smoke all over the view whose picture alone is too dear: the rays answer for it. */
    @Test
    void theRaysAnswerForThePicture() {
        for (double budget : new double[]{4, 7, 12}) { double[] is = plays(12, 8, false, 2, 24, budget, 0, 0, 400); assertTrue(is[1] <= Math.max(14, 2 * budget) + .5 && is[0] < (budget > 7 ? 37 : 27), budget + ": the smoke " + is[1] + " ms of " + is[0]); assertTrue(is[3] < 1); }
    }

    /** With vertical sync a frame does not tell how near the next refresh is: what is given back too early is not tried again and again: no more than one window in half a minute, where it was one in three. Every kind of card. */
    @Test
    void nothingSwingsWithVerticalSync() {
        for (double sync : new double[]{0, 1000 / 60., 1000 / 75., 1000 / 120., 1000 / 144.}) for (double budget : new double[]{4, 7, 12}) for (boolean scarce : new boolean[]{false, true})
            for (double rest : new double[]{4, 6, 9, 12, 16}) for (double step : new double[]{8, 12, 15, 22, 25, 33, 40}) for (double rays : new double[]{0, 3, 8, 16}) {
                double[] is = plays(rest, step, scarce, 2, rays, budget, sync, 0, 2400); double falls = Math.max(is[5], is[6] / 2);
                assertTrue(falls <= 20, "sync " + sync + ", budget " + budget + (scarce ? ", scarce" : "") + ", " + rest + " + " + step + " + " + rays + ": " + falls + " times in ten minutes");
            }
    }

    /** What was taken in a battle is back within half a minute after it. */
    @Test
    void allComesBackAfterTheBattle() {
        Relief r = new Relief(); for (int i = 0; i < 40; i++) { r.steps(true, 4, 43, 33, 50, 7); r.rays(43, 33, 50, 7); } assertTrue(r.rare); assertEquals(Relief.FEWEST, r.rays);
        for (int i = 0; i < 60; i++) { double was = r.rays; r.steps(false, 1, 3, 1, 14, 7); r.rays(3, 1, 14, 7); assertTrue(r.rays <= 1.05 * was); } assertFalse(r.rare); assertEquals(1, r.rays);
    }

    /** A card that keeps 50 frames a second gives up no ray and no step whatever they take, nor does one whose smoke is within what it is allowed; and the steps' cells are what they were. */
    @Test
    void aStrongCardKeepsItsPicture() {
        for (double[] of : new double[][]{{17, 9, 19.9, 7}, {11.9, 4, 30, 12}, {12.7, 7.2, 33, 7}}) { Relief r = new Relief(); r.steps(false, 1, of[0], of[1], of[2], of[3]); r.rays(of[0], of[1], of[2], of[3]); assertEquals(1, r.rays); assertFalse(r.rare); }
        Relief raid = new Relief(); raid.steps(true, 4, 17, 9, 19.9, 7); assertFalse(raid.rare);
        for (double frame : new double[]{5, 9, 16.6}) for (double step : new double[]{1, 4, 6, 9}) for (double picture : new double[]{1, 5, 9}) {
            double may = Math.max(7 - picture, .6 * 7), was = step > may ? 2 * Math.min(Math.sqrt(step / may), 1.4) : step < .85 * may ? 2 * .96 : 2; assertEquals(was, MatterCost.next(2, step + picture, step, frame, 7), 1e-9);
        }
        double c = 1; for (int i = 0; i < 100; i++) { double step = 10 / Math.sqrt(c); c = MatterCost.next(c, 7 + step, step, 33.3, 12); } assertEquals(1, c, "the finest setting under a limit of 30 frames");
    }
}
