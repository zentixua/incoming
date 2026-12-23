package ua.zentix.incoming.client.matter;

import org.junit.jupiter.api.Test;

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
}
