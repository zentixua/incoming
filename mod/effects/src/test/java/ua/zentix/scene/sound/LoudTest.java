package ua.zentix.scene.sound;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoudTest {
    /** An engine plays from its real place: as wide there, in angle, as at three blocks, and never a point, which one ear hears alone. */
    @Test
    void aSourceIsAsWideToTheEarFromAnyDistance() {
        for (float volume : new float[]{0.01f, 0.3f, 0.7f, 1}) {
            double near = Loud.width(volume, 3) / 3;
            assertTrue(near >= 1, "both ears hear it at volume " + volume);
            for (double d : new double[]{1, 40, 400, 4000}) assertEquals(near, Loud.width(volume, d) / d, 1e-4, volume + " at " + d);
        }
        assertEquals(Loud.WIDE, Loud.width(1, 3), 1e-4, "a loud one stands all round");
    }
}
