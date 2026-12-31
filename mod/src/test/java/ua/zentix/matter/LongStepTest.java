package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** After a pause the engine takes steps of seconds: only in cells that their parts can carry the matter through, or smoke is made ({@code run.sh slow … bursts=.15}). */
class LongStepTest {
    private static final int DEEP = MatterGrid.SHALLOW;

    /** By level, cells a second crossed by gas of {@code speed} m/s that is in the cells of {@code level} alone. */
    private static double[] gas(double speed, int level) { double[] c = new double[MatterGrid.LEVELS]; c[level] = speed / Math.min(MatterGrid.ACROSS[level], MatterGrid.UP[level]); return c; }

    /** The step that made smoke in the lab: gas of 94 m/s in cells of 2 m, 3 s in six parts, 23 cells a part. */
    @Test
    void cellsThatAPartCrossesByDozensAreNotKept() {
        int l = MatterEngine.carried(gas(94, 2), 3.01, 6, DEEP);
        assertTrue(l > 2, "cells of 2 m were kept"); assertTrue(94 * 3.01 / 6 <= 3 * Math.min(MatterGrid.ACROSS[l], MatterGrid.UP[l]), "level " + l);
        assertTrue(94 * 3.01 / 6 > 3 * Math.min(MatterGrid.ACROSS[l - 1], MatterGrid.UP[l - 1]), "wider than it needs: level " + l);
    }

    @Test
    void calmAirKeepsItsCells() { assertEquals(0, MatterEngine.carried(gas(2, 0), 1, 6, DEEP)); assertEquals(0, MatterEngine.carried(new double[MatterGrid.LEVELS], 6, 1, DEEP)); }

    /** Fast gas far off, in cells wide enough for it, takes nothing from the fine ones here. */
    @Test
    void whatWideCellsCarryAsksForNoWiderOnes() { assertEquals(0, MatterEngine.carried(gas(60, 7), 2, 6, DEEP)); }

    @Test
    void theWidestAreTheLast() { assertEquals(DEEP - 1, MatterEngine.carried(gas(400, 0), 6, 1, DEEP)); }
}
