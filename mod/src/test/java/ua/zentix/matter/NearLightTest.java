package ua.zentix.matter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** How sharply a great cloud's slopes take the light ({@link MatterPicture#hard}). */
class NearLightTest {
    private static float[] clouds(float... xs) { float[] s = new float[3 * MatterEngine.SKIN]; for (int i = 0; i < xs.length; i++) { s[MatterEngine.SKIN * i] = xs[i]; s[MatterEngine.SKIN * i + 3] = 300; } return s; }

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

    private static boolean closer(float[] to, double x, double y, double z) { double l = Math.sqrt(x * x + y * y + z * z); return (x * to[0] + y * to[1] + z * to[2]) / l > to[4]; }

    /** The march looks closer only on the way to fire: it costs a ray through dust twice the places. */
    @Test
    void onlyRaysTowardsFireLookCloser() {
        float[] two = new float[28]; two[0] = 500; two[1] = 100; two[3] = 100; two[7] = 500; two[8] = 400; two[10] = 150;
        float[] to = MatterPicture.heated(0, 0, 0, two, new float[28]);
        assertTrue(closer(to, 500, 100, 0) && closer(to, 500, 400, 0) && closer(to, 500, 100, 110) && closer(to, 500, 530, 0), "all of both bodies");
        assertTrue(!closer(to, -1, 0, 0) && !closer(to, 0, 0, 1) && !closer(to, 0, -1, 0));
        assertEquals(Math.hypot(500, 100) - 120, to[3], .01);
        assertTrue(closer(MatterPicture.heated(450, 100, 0, two), -1, 0, 0), "from inside every way");
        assertTrue(!closer(MatterPicture.heated(0, 0, 0, new float[28]), 1, 0, 0), "no fire");
    }

    /** What a picture goes over to, the veil of thin dust as a second front takes the first one's place, comes evenly and alike at any rate of frames; the first picture has it whole. */
    @Test
    void aChangeOfTheWholePictureComesEvenly() {
        assertEquals(1, MatterPicture.eased(0, 1, true, .01f)); float slow = 1, fast = 1;
        for (int i = 0; i < 40; i++) { float was = slow; slow = MatterPicture.eased(slow, 0, false, .05f); assertTrue(was - slow < .05f, "leaps at " + i); for (int k = 0; k < 4; k++) fast = MatterPicture.eased(fast, 0, false, .0125f); }
        assertEquals(slow, fast, 1e-4); assertTrue(slow < .15f, "it does come");
    }
}
