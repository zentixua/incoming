package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The ground under a burst is read once a frame, and in every tick of a replay's export, whose frames the game does not count. */
class SurveyFrameTest {
    @Test
    void aSlowFrameReadsOnceAndAnExportEveryTick() {
        assertTrue(ClientNuclear.fresh(false, 200, 100));
        assertFalse(ClientNuclear.fresh(false, 200, 200));
        assertTrue(ClientNuclear.fresh(true, 200, 200));
    }
}
