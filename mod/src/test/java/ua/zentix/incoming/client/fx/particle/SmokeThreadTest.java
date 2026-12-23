package ua.zentix.incoming.client.fx.particle;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SmokeThreadTest {
    /** A billow of a fast drop's thread holds the heat of its own length: with that of all the way flown it began a metre wide. */
    @Test
    void aBillowHoldsTheHeatOfItsOwnLength() {
        assertTrue(FxParticle.threadShare(6) < 0.05);
        assertEquals(2 * FxParticle.threadShare(6), FxParticle.threadShare(3), 1e-9);
        assertEquals(1, FxParticle.threadShare(0), 1e-9);       // lying still it all rises from one place
    }
}
