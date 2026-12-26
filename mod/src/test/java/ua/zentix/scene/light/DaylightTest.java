package ua.zentix.scene.light;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The shade is lit by the sky the air makes, not by the saturated blue the frame shows overhead: clouds over turf read violet by that. */
class DaylightTest {
    private static final float[] WHITE = {1, 1, 1};

    @Test
    void shadeAtNoonIsBluishAndNoMore() {
        float[] sun = new float[3], sky = new float[3];
        Daylight.part(1, 1, WHITE, sun, sky);
        assertTrue(sky[2] / sky[0] > 1.3 && sky[2] / sky[0] < 2, "blue over red of the shade " + sky[2] / sky[0]);
        for (int c = 0; c < 3; c++) {
            assertEquals(1, sun[c] + sky[c], 1e-6, "sun and sky together are the light on open ground");
            assertTrue(sky[c] > 0.12 && sky[c] < 0.3, "a clear sky gives a sixth to a quarter: " + sky[c]);
        }
    }

    @Test
    void lowSunIsWarmAndTheOpenGroundKeepsItsLight() {
        float[] sun = new float[3], sky = new float[3];
        double low = Math.sin(Math.toRadians(10));
        Daylight.part(low, 1, WHITE, sun, sky);
        assertTrue(sun[0] > 1.5 * sun[2], "a low sun is warm");
        for (int c = 0; c < 3; c++) assertEquals(1, sun[c] * low + sky[c], 1e-6);
    }

    /** What stands square to a low sun is lit more by it than its shade by the sky; and the sky never gives more of the light as the sun climbs. */
    @Test
    void lowSunStillMakesLightAndShade() {
        float[] sun = new float[3], sky = new float[3], before = {1, 1, 1};
        for (int degrees = 1; degrees <= 90; degrees++) {
            Daylight.part(Math.sin(Math.toRadians(degrees)), 1, WHITE, sun, sky);
            for (int c = 0; c < 3; c++) assertTrue(sky[c] <= before[c] + 1e-6, "the sky at " + degrees + " degrees: " + sky[c]);
            if (degrees >= 10) assertTrue(sun[0] > 2 * sky[0], "the sun at " + degrees + " degrees: " + sun[0] + " and the sky " + sky[0]);
            before = sky.clone();
        }
    }

    @Test
    void withoutASunAllLightIsTheSkys() {
        float[] sun = new float[3], sky = new float[3], night = {.02f, .02f, .03f};
        Daylight.part(-0.3, 0, night, sun, sky);
        assertArrayEquals(new float[3], sun);
        assertArrayEquals(night, sky);
    }

    /** A detonation's top still sees the sun: strength 1, but on the ground it is down, and the smoke there has no shadow. */
    @Test
    void aSunUnderTheHorizonLightsNothingOnTheGround() {
        float[] sun = new float[3], sky = new float[3];
        for (double degrees : new double[]{-1, -2, -5}) {
            Daylight.part(Math.sin(Math.toRadians(degrees)), 1, WHITE, sun, sky);
            assertArrayEquals(new float[3], sun, "sun at " + degrees + "°");
        }
    }
}
