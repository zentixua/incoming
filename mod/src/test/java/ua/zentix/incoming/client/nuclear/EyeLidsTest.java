package ua.zentix.incoming.client.nuclear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EyeLidsTest {
    @Test
    void openHalfOpenAndShut() {
        for (float x = 0; x <= 1; x += .1f) for (float y = 0; y <= 1; y += .1f) {
            assertEquals(0, EyeLids.cover(x, y, 0), .02, "open at " + x + " " + y);
            assertEquals(1, EyeLids.cover(x, y, 1), .02, "shut at " + x + " " + y);
        }
        assertTrue(EyeLids.cover(.5f, .5f, .4f) < .1, "at the first sight the middle is clear");
        assertTrue(EyeLids.cover(.5f, .57f, .74f) < .45 && EyeLids.cover(.5f, .2f, .74f) > .95 && EyeLids.cover(.5f, .9f, .74f) > .95, "a slit");
    }

    @Test
    void theyCloseEvenlyAndNeverTurnBack() {
        for (float x = 0; x <= 1; x += .25f) for (float y = 0; y <= 1; y += .1f) for (float s = 0; s < .995f; s += .01f) {
            float a = EyeLids.cover(x, y, s), b = EyeLids.cover(x, y, s + .01f);
            assertTrue(b >= a - 1e-5 && b - a < .2, x + " " + y + " at " + s + ": " + a + " " + b);
        }
    }

    /** Lit skin, red and never black, white only while the flash is. */
    @Test
    void redNeverBlack() {
        for (float near = 0; near <= 1; near += .25f) for (float glare = 0; glare <= 1; glare += .25f) {
            float[] c = EyeLids.colour(near, glare, 0);
            assertTrue(c[0] >= .12 && c[0] > 3 * c[1] && c[1] >= c[2]);
        }
        assertTrue(EyeLids.colour(1, 1, 1)[1] > .85);
    }

    /** White, amber, red without a step, however bright the flash was; white while the eye is far from used to it. */
    @Test
    void theLightThroughTheLidsCoolsEvenly() {
        assertEquals(1, EyeLids.hot(1000), .01);
        assertEquals(0, EyeLids.hot(1), 1e-6);
        for (double peak : new double[]{10, 100, 300, 1000, 5000}) for (float near : new float[]{0, .5f, 1}) {
            float[] before = EyeLids.colour(near, 1, EyeLids.hot(peak));
            for (double t = 0; t < 2; t += 1 / 48.) {
                float[] c = EyeLids.colour(near, 1, EyeLids.hot(NukeExposure.overexposure(peak, t)));
                for (int i = 0; i < 3; i++) assertTrue(before[i] - c[i] < .09 && c[i] - before[i] < 1e-4, "from " + peak + " at " + t + ", colour " + i + ": " + before[i] + " to " + c[i]);
                before = c;
            }
        }
    }
}
