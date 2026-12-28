package ua.zentix.matter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** How sharply a great cloud's slopes take the light ({@link MatterPicture#hard}). */
class NearLightTest {
    private static float[] clouds(float... xs) { float[] s = new float[24]; for (int i = 0; i < xs.length; i++) { s[8 * i] = xs[i]; s[8 * i + 3] = 300; } return s; }

    @Test
    void theNearestCloudDecidesWhicheverIsYounger() {
        float near = MatterPicture.hard(clouds(500), 0, 0, 1);
        assertTrue(near < .5f);
        assertEquals(near, MatterPicture.hard(clouds(3000, 500), 0, 0, 1));
        assertEquals(1, MatterPicture.hard(clouds(3000), 0, 0, 1));
    }

    @Test
    void withoutACloudAndWhereTheNightsProgramBeginsNothingIsSofter() {
        assertEquals(1, MatterPicture.hard(clouds(), 0, 0, 1));
        assertEquals(1, MatterPicture.hard(clouds(500), 0, 0, MatterPicture.DUSK));
    }
}
