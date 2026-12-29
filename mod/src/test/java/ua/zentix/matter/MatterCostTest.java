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

    /**
     * A card by its times, ms: all else of a frame, a step with its light ({@code less}: it falls with the root of the cells' size, else bricks are short and it does not), the picture's passes that go by the screen, its rays.
     * Windows of the law follow one another; {a frame, the smoke in it, cells, share of rays, 1 where steps are rare, turns of the rays, changes of the steps}.
     */
    private static double[] plays(double rest, double step, boolean less, double fixed, double rays, double budget, int windows) {
        double c = 1, r = 1, frame = rest, smoke = 0, before = 0; boolean rare = false; int turns = 0, changes = 0;
        for (int i = 0; i < windows; i++) {
            double share = (less ? step / Math.sqrt(c) : step) / (rare ? 100 : 50), picture = fixed + rays * r; frame = Math.min((rest + picture) / Math.max(1 - share, .1), 400); double steps = share * frame; smoke = steps + picture;
            double m = MatterCost.rays(r, smoke, steps, frame, budget); boolean now = MatterCost.rare(rare, !less, c, smoke, steps, frame, budget); c = MatterCost.next(c, smoke, steps, frame, budget);
            if ((m - r) * before < 0) turns++; if (m != r) before = m - r; if (now != rare) changes++; r = m; rare = now;
        }
        return new double[]{frame, smoke, c, r, rare ? 1 : 0, turns, changes};
    }

    /**
     * The game of 29.12 on an RTX 3050 Laptop, by its log: a step with its light 33 ms with 350 bricks whatever the cells, which were four times as large for long, the picture 10 ms, all else of a frame 9. Twenty steps a second
     * took two thirds of the card, and the frame was 54 ms for ten minutes on end.
     */
    @Test
    void aLongBattleDoesNotHoldAWeakCard() {
        double[] is = plays(9, 33, false, 3, 7, 7, 300);
        assertTrue(is[0] < 22, "a frame of " + is[0]); assertTrue(is[1] < 13, "the smoke in it " + is[1]); assertEquals(1, is[4]); assertTrue(is[5] <= 1 && is[6] == 1, "it swings");
        assertTrue(plays(9, 33, false, 3, 7, 7, 10)[0] < 28, "within some seconds");
    }

    /** Smoke all over the view whose picture alone is too dear: the rays answer for it, and rest. */
    @Test
    void theRaysAnswerForThePicture() {
        for (double budget : new double[]{4, 7, 12}) {
            double[] is = plays(12, 8, true, 2, 24, budget, 300); assertTrue(is[1] <= 14.5 && is[0] < 27, budget + ": the smoke " + is[1] + " ms of " + is[0]); assertTrue(is[3] < 1); assertTrue(is[5] <= 1 && is[6] <= 1, "it swings");
        }
    }

    /** Short steps come back once the cells have and there is room for twice as many steps, and then they stay. */
    @Test
    void shortStepsComeBackOnlyWhereThereIsRoom() {
        assertTrue(MatterCost.rare(true, false, 2, 3, 1, 25, 7)); assertTrue(MatterCost.rare(true, false, 1, 9, 5, 25, 7)); assertFalse(MatterCost.rare(true, false, 1, 4, 1.5, 25, 7));
        assertFalse(MatterCost.rare(true, true, 4, 5, 2, 13, 7), "short steps leave it its 50 frames"); assertTrue(MatterCost.rare(true, true, 4, 6, 3.8, 12.5, 7), "with them it would lose them again");
        assertFalse(MatterCost.rare(false, false, 1, 30, 20, 40, 7)); assertFalse(MatterCost.rare(false, false, 3.9, 30, 20, 40, 7)); assertTrue(MatterCost.rare(false, false, 4, 30, 20, 40, 7)); assertTrue(MatterCost.rare(false, true, 1, 30, 20, 40, 7));
    }

    /** The smoke is gone from the view: the picture has all its rays again within half a minute, and never leaps to them. */
    @Test
    void theRaysComeBackWhereThereIsRoom() {
        double r = MatterCost.FEWEST; int n = 0; for (; r < 1; n++) { double next = MatterCost.rays(r, 3, 2, 16, 7); assertTrue(next > r && next <= 1.05 * r); r = next; }
        assertTrue(n * .5 < 30, n + " windows of half a second");
    }

    /** A card that keeps 50 frames a second gives up no ray and no step whatever they take, nor does one whose smoke is within the budget; and the steps' cells are what they were. */
    @Test
    void aStrongCardKeepsItsPicture() {
        assertEquals(1, MatterCost.rays(1, 17, 7, 19.9, 7)); assertFalse(MatterCost.rare(false, true, 4, 17, 9, 19.9, 7)); assertEquals(1, MatterCost.rays(1, 11.9, 4, 30, 12)); assertEquals(1, MatterCost.rays(1, 12.7, 7.2, 33, 7), "a house at 30 frames a second");
        for (double frame : new double[]{5, 9, 16.6}) for (double step : new double[]{1, 4, 6, 9}) for (double picture : new double[]{1, 5, 9}) {
            double may = Math.max(7 - picture, .6 * 7), was = step > may ? 2 * Math.min(Math.sqrt(step / may), 1.4) : step < .85 * may ? 2 * .96 : 2; assertEquals(was, MatterCost.next(2, step + picture, step, frame, 7), 1e-9);
        }
    }
}
