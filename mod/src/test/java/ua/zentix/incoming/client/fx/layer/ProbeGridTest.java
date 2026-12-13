package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The clipmap's splat-size cap is the fill's cost: thin low dust near the eye stays in the grid, a wide ball does not. */
class ProbeGridTest {
    static boolean fits(double sh, double sv, double c) {
        return ProbePass.fillCells(sh, sv, c) <= ProbePass.fillCells(ProbePass.SPLAT_CELLS * c, ProbePass.SPLAT_CELLS * c, c);
    }

    @Test
    void flatGroundDustStaysInTheGrid() {
        // a B-2 crater's ground-dust ring at 20 s (ProbeSeeds, 5 m deep): 41.5 m across, 1.4 m tall, in the 4 m level
        assertTrue(fits(41.5, 1.4, 4));
        assertTrue(ProbePass.fillCells(41.5, 1.4, 4) < 0.2 * ProbePass.fillCells(32, 32, 4));
        // a ball of the same width costs more than the cap
        assertFalse(fits(41.5, 41.5, 4));
        // the cap itself: an 8-cell sigma ball
        assertTrue(fits(32, 32, 4));
        assertFalse(fits(33, 33, 4));
    }
}
