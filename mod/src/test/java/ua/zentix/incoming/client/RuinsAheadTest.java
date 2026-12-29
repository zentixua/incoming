package ua.zentix.incoming.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuinsAheadTest {
    /** Houses kept from the eye are shown by the server's word alone, never by time: over a slow line it is asked now and then. */
    @Test
    void theServerIsAskedNowAndThen() {
        assertFalse(RuinsAhead.asks(159, 160, false, Long.MIN_VALUE), "the ruins may still come by themselves");
        assertTrue(RuinsAhead.asks(100, 160, true, Long.MIN_VALUE), "nobody waits for them here any more");
        int asked = 0;
        long last = Long.MIN_VALUE;
        for (long now = 100; now < 100 + 20 * 60; now++) if (RuinsAhead.asks(now, 160, false, last)) {
            asked++;
            last = now;
        }
        assertEquals(19, asked, "a minute over a slow line");
    }
}
