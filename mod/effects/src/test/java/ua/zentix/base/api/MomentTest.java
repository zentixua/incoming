package ua.zentix.base.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MomentTest {
    /** A client's game time may lag behind the server's word a little; a replay taken back before the command shows the smoke that was there. */
    @Test
    void theWordHoldsFromItsMomentOn() {
        assertEquals(Double.POSITIVE_INFINITY, Moment.ago(5000, Long.MIN_VALUE), "never");
        assertEquals(30, Moment.ago(5600, 5000));
        assertEquals(0, Moment.ago(4990, 5000), "the client is behind");
        assertEquals(Double.POSITIVE_INFINITY, Moment.ago(4000, 5000), "not yet, in a replay");
    }
}
