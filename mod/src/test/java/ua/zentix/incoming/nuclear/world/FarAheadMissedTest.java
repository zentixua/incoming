package ua.zentix.incoming.nuclear.world;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Far ruins with several players: a full line holds up only its own player, who gets later what went past, and nobody gets it twice. */
class FarAheadMissedTest {
    private final UUID fast = new UUID(0, 1), slow = new UUID(0, 2);
    private final FarAhead.Missed missed = new FarAhead.Missed();

    @Test
    void aSlowPlayerGetsLaterWhatWentToTheOthers() {
        assertTrue(missed.gets(fast, 7, false, true, true));
        assertFalse(missed.gets(slow, 7, false, true, false), "into a full line");
        assertTrue(missed.waits(slow, 7));
        assertFalse(missed.waits(fast, 7));
        assertFalse(missed.gets(fast, 7, true, true, true), "twice to one who has it");
        assertFalse(missed.gets(slow, 7, true, true, false), "still full");
        assertTrue(missed.gets(slow, 7, true, true, true));
        assertFalse(missed.waits(slow, 7), "would be read for ever");
    }

    @Test
    void whoNeedsItNoMoreIsNotWaitedFor() {
        missed.gets(slow, 7, false, true, false);
        assertFalse(missed.gets(slow, 7, true, false, true));
        assertFalse(missed.waits(slow, 7), "would be read for ever");
    }
}
