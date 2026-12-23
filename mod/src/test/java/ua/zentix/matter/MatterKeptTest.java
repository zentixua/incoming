package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How long the detail keeps its slow coordinate ({@link MatterPicture#kept}). */
class MatterKeptTest {
    /** A cloud that only rises keeps its face; a jet in a street begins its slow coordinate again before it is hair, never less than a phase apart. */
    @Test
    void onlyAViolentFlowShortensTheSlowCoordinate() {
        assertEquals(4, MatterPicture.kept(0));
        assertEquals(4, MatterPicture.kept(16));
        assertEquals(1, MatterPicture.kept(31));
        assertTrue(MatterPicture.kept(500) >= 1);
    }
}
