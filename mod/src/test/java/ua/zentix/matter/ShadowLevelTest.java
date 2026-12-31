package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The cells the matter's shadow is read by, while its square grows. */
class ShadowLevelTest {
    @Test
    void aGrowingSquareGoesOverToWiderCellsWithinASecondAndNotAtOnce() {
        float level = MatterPicture.level(128); int asked = MatterPicture.level(152.2f); assertEquals(asked - 1, level, 0);      // here one step of the square makes the cells twice as wide
        for (int step = 0; step < 20; step++) { float next = MatterPicture.level(level, asked, .05); assertTrue(next - level < .051f, "a step of " + (next - level)); level = next; }
        assertEquals(asked, level, 1e-4f); assertEquals(asked, MatterPicture.level(asked, asked, .05), 0);
    }

    @Test
    void itIsNeverOverALevelBehind() { assertEquals(4, MatterPicture.level(0, 5, .05), 0); assertEquals(3, MatterPicture.level(6, 2, .05), 0); }
}
