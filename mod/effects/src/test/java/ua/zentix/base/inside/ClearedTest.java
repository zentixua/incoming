package ua.zentix.base.inside;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ClearedTest {
    /** A client's game time may lag behind the server's word a little; a replay taken back before the command shows the smoke that was there. */
    @Test
    void theWordHoldsFromItsMomentOn() {
        assertEquals(Double.POSITIVE_INFINITY, Cleared.Told.ago(5000, Long.MIN_VALUE), "never");
        assertEquals(30, Cleared.Told.ago(5600, 5000));
        assertEquals(0, Cleared.Told.ago(4990, 5000), "the client is behind");
        assertEquals(Double.POSITIVE_INFINITY, Cleared.Told.ago(4000, 5000), "not yet, in a replay");
    }
}
