package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NukeDustTest {
    /** Torn litter flies past a player on the ground and in the layer the wave lofts, not past one flying hundreds of blocks up. */
    @Test
    void litterStaysInTheLayerTheWaveLofts() {
        assertTrue(NukeDust.reaches(15, 0));
        assertTrue(NukeDust.reaches(30, 60));
        assertFalse(NukeDust.reaches(33, 41));
        assertFalse(NukeDust.reaches(200, 60));
        assertFalse(NukeDust.reaches(200, 0));
    }
}
