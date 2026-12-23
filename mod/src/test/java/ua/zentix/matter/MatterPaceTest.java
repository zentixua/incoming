package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lives of the detail below the cell ({@link MatterPicture#pace}). */
class MatterPaceTest {
    /** A cloud that only rises keeps its face; a jet in a street is renewed before it is hair; nothing flickers however fast the gas is. */
    @Test
    void livesPassFasterOnlyInAViolentFlow() {
        assertEquals(1, MatterPicture.pace(0));
        assertEquals(1, MatterPicture.pace(16));
        assertTrue(MatterPicture.pace(31) > 2.3);
        assertTrue(MatterPicture.pace(500) < 3);
    }
}
