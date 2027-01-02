package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How coarse the cells are kept when bricks run short ({@link MatterEngine#tight}): enough, no more, and not for longer than the shortage lasts. */
class MatterBudgetTest {
    private static final int SLOTS = 640, FEW = 205, LAG = 20;
    private int slots = SLOTS, few = FEW;

    /** A cloud that would fill {@code need} bricks with cells of the size asked for, and leaves finer bricks only {@link #LAG} steps after it was told to. */
    private final class Cloud {
        final ArrayDeque<Double> told = new ArrayDeque<>();
        float tight = 1, most = 1;
        double used = 100;

        void step(double need) {
            double wanted = Math.min(need / Math.pow(tight, 2), slots);
            told.add(wanted); double due = told.size() > LAG ? told.remove() : used;
            used = wanted > used ? wanted : Math.max(Math.min(used, due), wanted);      // finer bricks come at once
            tight = MatterEngine.tight(tight, (float) (1 - used / slots), (float) (Math.max(used - wanted, 0) / slots), (int) used, few, 1);
            most = Math.max(most, tight);
        }
    }

    /** A near strike asks for more bricks than there are: the cells must not end far coarser than that takes (they grew to 9.4 times and gave two thirds of the bricks back). */
    @Test
    void cellsGrowNoCoarserThanTheBricksNeed() {
        Cloud c = new Cloud();
        double need = 1400, enough = Math.sqrt(need / (.75 * SLOTS));
        for (int i = 0; i < 200; i++) c.step(need);
        assertTrue(c.most < 1.5 * enough, "cells " + c.most + " times coarser, enough " + enough);
        assertTrue(c.used > .5 * SLOTS && c.used < .95 * SLOTS, "bricks " + c.used);
    }

    /** A small cloud in an engine that got fewer bricks than the setting's, for the card is full: its cells come to rest, and are not made finer and coarser in turn. */
    @Test
    void anEngineOfFewerBricksComesToRest() {
        slots = MatterMemory.LEAST; few = MatterMemory.few(FEW, slots, SLOTS);
        for (int need : new int[]{40, 60, 100, 150, 220}) {
            Cloud c = new Cloud(); int turns = 0; float before = 0;
            for (int i = 0; i < 300; i++) { float was = c.tight; c.step(need); float d = c.tight - was; if (d * before < 0) turns++; if (d != 0) before = d; }
            assertTrue(turns <= 4, need + " bricks: " + turns + " turns");
        }
    }

    /** Once the shortage is over fine cells are asked for again within a few seconds (matter there already stays as it is until it moves on). */
    @Test
    void cellsReturnWhenBricksAreFree() {
        Cloud c = new Cloud();
        for (int i = 0; i < 100; i++) c.step(1400);
        int steps = 0;
        while (c.tight > 1 && steps < 1000) { c.step(300); steps++; }
        assertTrue(steps <= 60, steps + " steps");
    }

    /** A strike beside engines' trails, which would fill all the bricks: its cells are those it has alone, and there is always room for it. */
    @Test
    void whatGivesWayTakesNothingFromAStrike() {
        for (double need : new double[]{150, 300, 450, 1400}) {
            Cloud alone = new Cloud(), beside = new Cloud(); beside.used = 0;
            ArrayDeque<Double> told = new ArrayDeque<>(); float aside = 2, tight = 1; double trail = 0, most = 1, full = 0;
            for (int i = 0; i < 300; i++) {
                double wanted = Math.min(700 / Math.pow(Math.max(tight, 1) * aside, 2), SLOTS), strike = i < 60 ? 0 : need;
                told.add(wanted); double due = told.size() > LAG ? told.remove() : trail; trail = wanted > trail ? wanted : Math.max(Math.min(trail, due), wanted);
                if (i >= 60) alone.step(need);
                double own = Math.min(strike / Math.pow(tight, 2), SLOTS); beside.told.add(own); double left = beside.told.size() > LAG ? beside.told.remove() : beside.used;
                beside.used = own > beside.used ? own : Math.max(Math.min(beside.used, left), own);
                double may = MatterEngine.may((int) beside.used, SLOTS); aside = MatterEngine.giving(aside, wanted, (int) trail, may);
                tight = MatterEngine.tight(tight, (float) ((SLOTS - beside.used - trail + MatterEngine.gives(aside, (int) trail, may)) / SLOTS), (float) (Math.max(beside.used - own, 0) / SLOTS), (int) (beside.used + trail), few, 1);
                most = Math.max(most, tight); if (i > 60 + 2 * LAG) full = Math.max(full, beside.used + trail);
            }
            assertTrue(most <= 1.05 * alone.most, need + " bricks: cells " + most + " times coarser, alone " + alone.most);
            assertTrue(full < .97 * SLOTS, need + " bricks: " + full + " taken");
        }
    }

    /** A launch's cloud left alone gives up its bricks so slowly that its cells never leap, and comes to rest with half of them; with anything else in the air it keeps them all. */
    @Test
    void anOldLaunchCloudGivesUpBricksWithoutALeap() {
        assertEquals(0, MatterEngine.resting(300, false)); assertEquals(0, MatterEngine.resting(5, true));
        Cloud c = new Cloud(); for (int i = 0; i < 100; i++) c.step(4000);
        double was = c.used; float before = c.tight, fastest = 1;
        for (int i = 0; i < 800; i++) {
            double held = MatterEngine.resting(.1 * i, true) * SLOTS, left = SLOTS - held, wanted = Math.min(4000 / Math.pow(c.tight, 2), SLOTS);
            c.told.add(wanted); double due = c.told.size() > LAG ? c.told.remove() : c.used; c.used = wanted > c.used ? wanted : Math.max(Math.min(c.used, due), wanted);
            float t = MatterEngine.tight(c.tight, (float) ((SLOTS - held - c.used) / left), (float) (Math.max(c.used - wanted, 0) / left), (int) c.used, FEW, 1);
            fastest = Math.max(fastest, t / c.tight); c.tight = t;
        }
        assertTrue(fastest < 1.012, "in one step " + fastest + " times"); assertTrue(c.used < .65 * was, was + " bricks, then " + c.used); assertTrue(c.tight < 1.45 * before, before + " then " + c.tight);
    }

    /** A strike near the eye two minutes after a burst, whose smoke far off holds most of the bricks: it gets the cells it has without the burst within a second, and slots enough. */
    @Test
    void aStrikeAfterABurstHasItsOwnCells() {
        slots = 448; few = 143;
        for (double need : new double[]{240, 340}) for (float before : new float[]{1, 1.3f, 4, 15}) {
            Cloud alone = new Cloud(), beside = new Cloud(); beside.used = 0; ArrayDeque<Double> told = new ArrayDeque<>();
            double smoke = 320, all = smoke * Math.pow(before, 2), late = 1, full = 0; float far = before, tight = 1;
            for (int i = 0; i < 300; i++) {
                double wanted = Math.min(all / Math.pow(Math.max(tight, 1) * far, 2), slots); told.add(wanted); double due = told.size() > LAG ? told.remove() : smoke; smoke = wanted > smoke ? wanted : Math.max(Math.min(smoke, due), wanted);
                alone.step(need); double own = Math.min(need / Math.pow(tight, 2), slots); beside.told.add(own); double left = beside.told.size() > LAG ? beside.told.remove() : beside.used;
                beside.used = own > beside.used ? own : Math.max(Math.min(beside.used, left), own);
                double may = MatterEngine.mayFar((int) beside.used, slots); far = MatterEngine.giving(far, wanted, (int) smoke, may, MatterEngine.WIDEST);
                tight = MatterEngine.tight(tight, (float) ((slots - beside.used - smoke + MatterEngine.gone(far, (int) smoke, wanted)) / slots), (float) (Math.max(beside.used - own, 0) / slots), (int) (beside.used + smoke), few, 1);
                late = Math.max(late, tight); if (i > 2 * LAG) full = Math.max(full, beside.used + smoke);
            }
            assertTrue(late <= 1.05 * alone.most, need + " after " + before + ": cells " + late + " times coarser, alone " + alone.most); assertTrue(full < .97 * slots, need + " after " + before + ": " + full + " bricks taken");
        }
    }

    /** Beside an old cloud that can give no more: in its first seconds a strike asks for far more than there is, then for less. Its cells are no coarser than the slots left to it ask for, and come back with it: they stayed as they were at their worst. */
    @Test
    void cellsFollowWhatTheOldCloudLeaves() {
        int slots = 448, old = 237, last = 28; ArrayDeque<Double> told = new ArrayDeque<>(); float tight = 1; double used = 60;
        for (int i = 0; i < 180; i++) {
            double need = i < 60 ? 2200 : 900, own = need / Math.pow(tight, 2), room = slots - old - last; boolean refused = own > room; double wanted = Math.min(own, room);
            told.add(wanted); double due = told.size() > LAG ? told.remove() : used; used = wanted > used ? wanted : Math.max(Math.min(used, due), wanted);
            double free = (slots - old - used) / slots + MatterEngine.TAKES; if (refused) free = Math.min(free, MatterEngine.DENIED);
            tight = MatterEngine.tight(tight, (float) free, (float) ((used - wanted) / slots), (int) (used + old), 102, 1);
            if (i > 160) assertTrue(tight < 1.05 * Math.sqrt(900 / room), i + ": " + tight + ", enough " + Math.sqrt(900 / room));
        }
    }

    /** The stem of a burst two minutes old, five kilometres off (its own cells 31 m, radius asked for 1448 m): it held sixty bricks in cells of 64 m while a strike beside the eye had none for its own. With something fresh near it goes to 128 m, no wider; without, it stays. */
    @Test
    void anOldStemGivesWayToAStrikeAndKeepsItsShape() {
        float own = 31.4f, r = 1448;
        assertEquals(own * 10.7f / 3, MatterEngine.column(own, r, 1, 10.7f, false), .1, "nothing fresh is near");
        float gives = MatterEngine.column(own, r, 1, 64, true); assertTrue(gives > 128 / .74 && gives < 256, "cells of 128 m from foot to top: " + gives);
        for (float far = 1; far < 64; far *= 1.1f) assertTrue(MatterEngine.column(own, r, 1, far, true) <= MatterEngine.column(own, r, 1, far * 1.1f, true), "never finer as it gives more way: " + far);
        assertEquals(own, MatterEngine.column(own, r, 2, 1, true), 1e-3, "a young one spares its cells from the shortage as before");
    }

    /** A step prepared in a frame of a second, after which the clock is set back: it still ends in its own time. All smoke stood still for good. */
    @Test
    void aLongFrameWhileAStepIsPreparedDoesNotStopIt() {
        MatterEngine.Pace p = new MatterEngine.Pace(); p.ready(18);
        assertTrue(p.at(.1) < .1); assertTrue(p.at(1) >= 1);
        p.ready(.9); assertTrue(p.at(.95) < .2, "a step prepared late is still spread"); assertTrue(p.at(1.25) >= 1);
    }
}
