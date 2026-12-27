package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;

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
            tight = MatterEngine.tight(tight, (float) (1 - used / slots), (float) (Math.max(used - wanted, 0) / slots), (int) used, few);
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

    /** A step prepared in a frame of a second, after which the clock is set back: it still ends in its own time. All smoke stood still for good. */
    @Test
    void aLongFrameWhileAStepIsPreparedDoesNotStopIt() {
        MatterEngine.Pace p = new MatterEngine.Pace(); p.ready(18);
        assertTrue(p.at(.1) < .1); assertTrue(p.at(1) >= 1);
        p.ready(.9); assertTrue(p.at(.95) < .2, "a step prepared late is still spread"); assertTrue(p.at(1.25) >= 1);
    }
}
