package ua.zentix.incoming.client.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OurLandTest {
    /** A bomb's hole and its crater are bare: the field round them still is grass, and a bare field with a tuft in it still is bare. */
    @Test
    void theLandRoundAStrikeTellsWhatItIs() {
        assertTrue(OurLand.grown((x, z) -> Math.hypot(x, z) > 1), "a bore in grass");
        assertTrue(OurLand.grown((x, z) -> Math.hypot(x, z) > 14), "a crater in grass");
        assertFalse(OurLand.grown((x, z) -> Math.hypot(x, z) < 2), "a tuft on bare earth");
    }

    /** A bomb in an old crater laid a white ring over the grass above it. */
    @Test
    void wallsOfABowlStopWhatRunsAlongTheGround() {
        double sphere = 16.25;      // a bowl 10 m deep, 15 m in radius
        assertEquals(14, OurLand.open((x, z) -> Math.min(10, sphere - Math.sqrt(Math.max(0, sphere * sphere - x * x - z * z)))), 1.5);
        assertEquals(Double.POSITIVE_INFINITY, OurLand.open((x, z) -> 0));
        assertEquals(Double.POSITIVE_INFINITY, OurLand.open((x, z) -> 0.3 * Math.hypot(x, z)), "a gentle hollow");
        assertEquals(Double.POSITIVE_INFINITY, OurLand.open((x, z) -> x > 5 ? 10 : 0), "one wall");
        assertEquals(Double.POSITIVE_INFINITY, OurLand.open((x, z) -> 8), "under a roof");
    }
}
