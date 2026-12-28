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

    /** A card so slow that the smoke itself makes the frames long: the steps get no more of a frame than one and a half budgets, and no more for the frames growing. */
    @Test
    void theSmokesOwnFramesDoNotLoosenTheRule() {
        double c = 1, step = 0; for (int i = 0; i < 200; i++) { step = 24 / c; c = MatterCost.next(c, 5 + step, step, 25 + step, 12); }
        assertTrue(step <= 18.01, "steps " + step + " ms of a frame, cells " + c);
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
}
