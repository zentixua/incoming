package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GrainsTest {
    /** Their windows hang under the eye: from high up none reaches the dust, and all their work showed nothing. */
    @Test
    void anEyeHighOverTheWaveHasNoGrains() {
        assertTrue(Grains.sees(66, 64, 25)); assertTrue(Grains.sees(164, 64, 25)); assertFalse(Grains.sees(364, 64, 25)); assertTrue(Grains.sees(364, 64, 112), "a higher crest reaches them");
        assertTrue(Grains.sees(364, 220, 25), "a mountain's top under the eye");
    }
}
