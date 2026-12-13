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

    /**
     * The distance switch moves a puff between the outer clipmap level and the far layers smoothly: whole deep inside,
     * none at the level's edge or the splat cap, and no step larger than 5 % of its matter for a metre's move or a 1 %
     * growth.
     */
    @Test
    void distanceSwitchHasNoStep() {
        double c = 4, hi = ProbePass.CELLS * c;
        double[] o = {0, 0, 0};
        assertEquals(1, ProbePass.clipShare(o, c, hi / 2, hi / 2, hi / 2, 5, 5), 1e-3);
        assertEquals(0, ProbePass.clipShare(o, c, hi - 15, hi / 2, hi / 2, 5, 5), 1e-12, "3 sigma box at the edge");
        assertEquals(0, ProbePass.clipShare(o, c, hi / 2, hi / 2, hi / 2, ProbePass.SPLAT_CELLS * c, ProbePass.SPLAT_CELLS * c), 1e-9, "at the splat cap");
        double prev = ProbePass.clipShare(o, c, hi / 2, hi / 2, hi / 2, 5, 5);
        for (double x = hi / 2; x <= hi; x += 1) {
            double w = ProbePass.clipShare(o, c, x, hi / 2, hi / 2, 5, 5);
            assertTrue(Math.abs(w - prev) <= 0.05, "step " + (w - prev) + " at " + x);
            assertTrue(w <= prev + 1e-12, "falls toward the edge");
            prev = w;
        }
        prev = 1;
        for (double sg = 5; sg <= ProbePass.SPLAT_CELLS * c; sg *= 1.01) {
            double w = ProbePass.clipShare(o, c, hi / 2, hi / 2, hi / 2, sg, sg);
            assertTrue(Math.abs(w - prev) <= 0.05, "step " + (w - prev) + " at sigma " + sg);
            prev = w;
        }
    }
}
