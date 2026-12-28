package ua.zentix.matter;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Where and when the cap of a great cloud has great lobes in place of its knobs ({@link MatterPicture#ease}). */
class GreatLobesTest {
    /** Clouds, the youngest first, each by the height of its cap's middle and how young it is. */
    private static float[] skins(float... of) {
        float[] s = new float[3 * MatterEngine.SKIN];
        for (int i = 0; 2 * i < of.length; i++) { int k = MatterEngine.SKIN * i; s[k + 1] = MatterEngine.FOOT * of[2 * i]; s[k + 3] = 600; s[k + 7] = of[2 * i + 1]; s[k + 8] = .68f * of[2 * i]; }
        return s;
    }

    private static float at(float[] ease, int k, float y) { return ease[3 * k] * Math.clamp((y - ease[3 * k + 1]) * ease[3 * k + 2], 0, 1); }

    @Test
    void theCapHasThemOnceItsFireIsOutAndTheStemNever() {
        assertEquals(0, at(MatterPicture.ease(skins(800, 2)), 0, 800), "while the fire shows"); assertEquals(.5, at(MatterPicture.ease(skins(1000, 1.5f)), 0, 1000), 1e-6);
        float[] ease = MatterPicture.ease(skins(1200, 1));
        for (float y = 0; y < 700; y += 50) assertEquals(0, at(ease, 0, y), "in the stem at " + y);
        for (float y = 901; y < 1700; y += 50) assertEquals(1, at(ease, 0, y), "in the cap at " + y);
        assertArrayEquals(new float[6], MatterPicture.ease(new float[3 * MatterEngine.SKIN]), "no cloud");
    }

    /** A second burst sorts before the first: the first cap keeps its lobes in that frame, and the second's fire its knobs for as long as it shows. */
    @Test
    void aSecondBurstTakesNothingFromTheFirstCap() {
        float[] before = MatterPicture.ease(skins(1700, 1)), after = MatterPicture.ease(skins(60, 2, 1700, 1));
        for (float y = 0; y < 2400; y += 100) assertEquals(at(before, 0, y), at(after, 1, y), 1e-6);
        for (float y = 0; y < 1100; y += 50) assertTrue(at(MatterPicture.ease(skins(800, 2, 1300, 1)), 1, y) == 0, "in the younger cap at " + y);
    }
}
