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
        assertArrayEquals(new float[9], MatterPicture.ease(new float[3 * MatterEngine.SKIN]), "no cloud");
    }

    /** A stem is lit by its own form as far as its cloud is pale, down to the dust that its wave left on the ground. */
    @Test
    void aPaleStemIsLitByItsOwnFormOverTheDust() {
        float[] skins = skins(1200, 1); assertEquals(0, at(MatterPicture.ease(skins), 2, 600), "still burnt"); skins[9] = .5f; float[] ease = MatterPicture.ease(skins);
        for (float y = 130; y < 1700; y += 50) assertEquals(.5, at(ease, 2, y), 1e-6, "at " + y); for (float y = 0; y <= 60; y += 10) assertEquals(0, at(ease, 2, y), 1e-4, "in the dust at " + y);
    }

    /** A second burst sorts before the first: the first cap keeps its lobes in that frame, and the second's fire its knobs for as long as it shows. */
    @Test
    void aSecondBurstTakesNothingFromTheFirstCap() {
        float[] before = MatterPicture.ease(skins(1700, 1)), after = MatterPicture.ease(skins(60, 2, 1700, 1));
        for (float y = 0; y < 2400; y += 100) assertEquals(at(before, 0, y), at(after, 1, y), 1e-6);
        for (float y = 0; y < 1100; y += 50) assertTrue(at(MatterPicture.ease(skins(800, 2, 1300, 1)), 1, y) == 0, "in the younger cap at " + y);
    }

    /** What the march takes of the drawn knobs' light the nodes give to the gas's own lobes, by one rule. It holds when the cloud's event has ended and only its place is kept (youth 0): by two rules the cap lost both lights then. */
    @Test
    void theTwoLightsOfACapNeverPart() throws java.io.IOException {
        assertEquals(1, at(MatterPicture.ease(skins(4000, 0)), 0, 4000), "a cloud whose event has ended"); assertEquals(1, at(MatterPicture.ease(skins(4000, .4f)), 0, 4000), "and before");
        String rule = "{ return EASE[k].x * clamp((y - EASE[k].y) * EASE[k].z, 0., 1.); }"; java.nio.file.Path at = java.nio.file.Path.of("matter/src/main/resources/assets/matter/shaders");
        String march = java.nio.file.Files.readString(at.resolve("march.csh")), light = java.nio.file.Files.readString(at.resolve("light.csh")), look = java.nio.file.Files.readString(at.resolve("look.csh")), grown = java.nio.file.Files.readString(at.resolve("grown.glsl"));
        assertTrue(march.contains("float lobed(int k, float y) " + rule) && grown.contains("float eased(int k, float y) " + rule), "by height");
        assertTrue(march.contains("return smoothstep(10., 30., cell * (2. - smoothstep(.9, 1.1, outOf(0, p, dust)))); }") && grown.contains("* smoothstep(10., 30., cell * (2. - smoothstep(.9, 1.1, distance(p.xz, YOUNGEST.xz) / max(YOUNGEST.w, 1e-3)))); }"), "by the cells");
        assertTrue(march.contains("slope = (1. - (1. - GRAIN) * max(max(lobed(0, EYE.y + d.y * s), lobed(1, EYE.y + d.y * s)), lobed(2, EYE.y + d.y * s)))"), "the march takes it by that rule"); assertTrue(grown.contains("max(max(eased(0, p.y), eased(1, p.y)), eased(2, p.y))"), "the stem's too");
        assertTrue(light.contains("float faced = grown(p, size); if (faced > 0.) sun = ") && look.contains("spreads = SPREADS * grown("), "the nodes give it by that rule, and the cells round");
        assertTrue(light.contains("own_ = faced * face * under(0, p.y) * under(1, p.y);") && light.contains("if (own_ > 0.) sun = min(sun, -log(max(own_ * ROUNDABOUT * max(SUN.y * SUN.y * SUN.y, 0.)"), "the light from round about only under a cap, and none by a sun on the horizon");
    }
}
