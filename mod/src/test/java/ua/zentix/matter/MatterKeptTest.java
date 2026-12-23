package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How long the detail keeps its slow coordinate ({@link MatterPicture#kept}). */
class MatterKeptTest {
    /** A cloud that only rises keeps its face; what deforms fast begins its slow coordinate again before it is hair, never less than a phase apart. */
    @Test
    void onlyAFlowThatDeformsShortensTheSlowCoordinate() {
        assertEquals(4, MatterPicture.kept(0, 0));
        assertEquals(4, MatterPicture.kept(15, 40)); assertEquals(4, MatterPicture.kept(12, 0));      // mist alone
        assertEquals(1, MatterPicture.kept(16, 9));         // a near burst after 1 s: combed lobes
        assertEquals(2, MatterPicture.kept(17, 13));        // after 2 s: rows of scales
        assertEquals(1, MatterPicture.kept(31, 12));        // a jet in a street
        assertTrue(MatterPicture.kept(500, 1) >= 1);
    }
}
