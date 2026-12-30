package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.Test;
import ua.zentix.scene.light.Sight;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * One law of brightness by day for a field and a town (DESIGN fireball-light §4.1): the frame is held by what the land on it gives back of the ball's light, and its bright end is drawn
 * together under white. Held by the wall that faces the ball alone, a street 490 blocks from 15 kt was nearly black under a ball that fills half the sky, and a field 1000 blocks away under
 * the shader pack Photon one flat orange without blocks.
 */
class BallExposureTest {
    private static final Path SHADERS = Path.of("src/main/resources/assets/incoming/shaders");
    /** Light of the ball on a wall that faces it, noon whites, and the eye's exposure to it, 15 kt on the ground: the town at .6 and .75 s, the field at .5, 1 and 2 s. */
    private static final double[][] TOWN = {{3383, .00022}, {1851, .00031}}, FIELD = {{1218, .00079}, {196, .00287}, {60, .0135}};

    /** Whites on a wall that faces the ball, on the picture. */
    private static double whites(double[] at, double shown) {
        double r = NukeLight.ratio(at[1], Sight.exposure(1, 0));
        return at[0] * at[1] * NukeLight.ballGain(r, 1, 0, shown);
    }

    @Test
    void aStreetIsLitAndAFieldStaysAsItWas() {
        // walls along the light and in shade give back a fifth of what a field does
        for (double[] at : TOWN) assertTrue(whites(at, .2) > 3 * whites(at, 1), "a street's walls: " + whites(at, .2) + " whites against " + whites(at, 1));
        for (double[] at : FIELD) {
            double r = at[1], sqrt = Math.sqrt(r);
            assertEquals(at[0] * sqrt / (1 + (1 / sqrt - 1) / NukeLight.BLINDING), whites(at, 1), 1e-9, "the field by which the hold was set");
            assertTrue(whites(at, 1.5) < whites(at, 1), "land that is drawn brighter is held more");
        }
    }

    @Test
    void theMeterSaysNothingWithoutAFlashOrByNight() {
        for (double shown : new double[]{NukeLight.DARKEST, .5, 1, NukeLight.BRIGHTEST}) {
            assertEquals(1, NukeLight.daylightGain(1, 1, 0, shown), 1e-12, "an ordinary day");
            assertEquals(1, NukeLight.daylightGain(.001, 0, 0, shown), 1e-12, "the night");
            assertEquals(1, NukeLight.ballGain(.001, 0, 0, shown), 1e-12, "the ball's light by night");
        }
    }

    @Test
    void theMeterIsTheLogarithmicMeanOfTheLand() {
        float[] places = new float[576];
        Arrays.fill(places, -1);
        assertEquals(1, NukeLight.back(places), "no land: the field's");
        Arrays.fill(places, 0, 288, (float) NukeLight.FIELD);
        assertEquals(1, NukeLight.back(places), .01, "a field under a sky");
        Arrays.fill(places, 0, 144, (float) NukeLight.FIELD / 25);
        assertEquals(.2, NukeLight.back(places), .02, "half of it 25 times as dark: a fifth");
        Arrays.fill(places, 0, 576, 0);
        assertEquals(NukeLight.DARKEST, NukeLight.back(places), 1e-12);
        Arrays.fill(places, 0, 576, 1);
        assertEquals(NukeLight.BRIGHTEST, NukeLight.back(places), 1e-12);
        Arrays.fill(places, 9, 576, -1);
        assertEquals(1, NukeLight.back(places), .1, "a strip of land under the sky says little");
    }

    /** An answer moves the frame no faster than the eye's own exposure goes, and one asked in the world before is none. */
    @Test
    void theFrameFollowsTheMeterSmoothly() {
        NukeLight.reset();
        try {
            float[] dark = new float[576];
            Arrays.fill(dark, (float) NukeLight.FIELD / 5);
            NukeLight.update(0, 1, 0);
            for (int i = 1; i <= 60; i++) NukeLight.update(i / 60., 1, 1000);
            double before = NukeLight.frameExposure();
            NukeLight.metered(dark, NukeLight.meterOf() - 1);
            NukeLight.update(61 / 60., 1, 1000);
            assertEquals(1, NukeLight.frameExposure() / before, .02, "another world's answer");
            NukeLight.metered(dark, NukeLight.meterOf());
            for (int i = 62; i <= 122; i++) {
                double was = NukeLight.frameExposure();
                NukeLight.update(i / 60., 1, 1000);
                assertTrue(NukeLight.frameExposure() >= was * .99 && NukeLight.frameExposure() < was * 1.15, "no step");
            }
            assertTrue(NukeLight.frameExposure() > 1.4 * before, "a dark street is let be brighter, while the eye goes on getting used to the light");
        } finally {
            NukeLight.reset();
        }
    }

    /** The lit world's bright end: as it is up to the knee, no step, always brighter where the light is, never at white. */
    @Test
    void theBrightEndIsDrawnTogetherNotCutOff() throws IOException {
        String pall = Files.readString(SHADERS.resolve("include/pall.glsl"));
        GlslFunction under = GlslFunction.parse(pall, "pallUnder");
        double before = 0;
        for (double top = .001; top < 50; top *= 1.01) {
            double shown = under.call(Map.of("top", top));
            assertTrue(shown > before && shown < 1, "at " + top);
            if (top <= .6) assertEquals(top, shown, 1e-12);
            else assertTrue(shown < top, "at " + top);
            before = shown;
        }
        assertTrue(Files.readString(SHADERS.resolve("include/ball_light.glsl")).contains("return mix(lit / max(max(max(lit.r, lit.g), lit.b), 1.0), pallPeak(lit), drawn);"), "by night as it was");
        for (String file : new String[]{"core/fx_nuke.fsh", "core/fx_nuke_hand.fsh"})
            assertTrue(Files.readString(SHADERS.resolve(file)).contains("vec3 lit = ballShown("), file);
    }

    /** Only what the ball adds is drawn together: snow and far haze stay as they are at the first and the last light of a ball, and nothing is with the flash off. */
    @Test
    void theDaysOwnLightStaysAsItIs() throws IOException {
        String light = Files.readString(SHADERS.resolve("include/ball_light.glsl"));
        assertTrue(light.contains("float drawn = BallFilm.y * smoothstep(0.0, 0.3, 1.0 - dot(own, PALL_LUMA) / max(dot(lit, PALL_LUMA), 1e-6));"));
        for (double own : new double[]{.001, .2, .6, .9}) assertEquals(own, packLit(own, own, 1e-6), 1e-4, "under a pack: as the sky beside it");
        assertEquals(1, packLit(1, 1, 0), .005);
        assertTrue(Files.readString(Path.of("src/main/java/ua/zentix/incoming/client/fx/layer/NukePass.java")).contains("float day = (float) NukeLight.day(); s.safeGetUniform(\"BallFilm\")"), "with the player's Flash setting");
    }

    /** The meter's answer is read as the card holds it, into the card's own memory first: a reading that changes the numbers' kind, or a buffer mapped for each, may make the driver wait for the whole card. */
    @Test
    void theMeterIsReadWithoutAChangeOfKind() throws IOException {
        String meter = Files.readString(Path.of("src/main/java/ua/zentix/incoming/client/fx/layer/BallMeter.java"));
        assertTrue(meter.contains("GL30C.GL_R32F, W, H, 0, GL11C.GL_RED, GL11C.GL_FLOAT, null)"), "the picture");
        assertTrue(meter.contains("glReadPixels(0, 0, W, H, GL11C.GL_RED, GL11C.GL_FLOAT, 0)"), "its reading");
        String air = Files.readString(Path.of("effects/src/scene/java/ua/zentix/scene/light/PackAir.java"));
        assertTrue(air.contains("sheet(GL11C.GL_RGBA8, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE)") && air.contains("glReadPixels(0, 0, W, H, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, 0)"), "a pack's air, its light");
        assertTrue(air.contains("sheet(GL30C.GL_R32F, GL11C.GL_RED, GL11C.GL_FLOAT)") && air.contains("glReadPixels(0, 0, W, H, GL11C.GL_RED, GL11C.GL_FLOAT, 4L * W * H)"), "and its distance");
        String read = Files.readString(Path.of("effects/src/scene/java/ua/zentix/scene/view/Readback.java"));
        assertTrue(read.indexOf("GL_PIXEL_PACK_BUFFER, onCard") < read.indexOf("pixels.run()") && read.indexOf("pixels.run()") < read.indexOf("glCopyBufferSubData("), "to the card first");
        for (String user : new String[]{meter, air}) assertTrue(!user.contains("glMapBufferRange(") && user.contains("Readback("), "one reader for both");
        String after = read.substring(read.indexOf("void arrived("));
        assertTrue(after.indexOf("if (b == null)") >= 0 && after.indexOf("if (b == null)") < after.indexOf("glMapBufferRange("), "mapped anew only where it is not mapped for good");
    }

    /** A trunk between the eye and the ball: no light at the eye for some frames, but the land is lit as before, and the frame does not jump as the ball comes out. */
    @Test
    void aTrunkBeforeTheBallIsNotTheEndOfIt() {
        NukeLight.reset();
        try {
            float[] dark = new float[576];
            Arrays.fill(dark, (float) NukeLight.FIELD / 5);
            NukeLight.update(0, 1, 0);
            double before = 1;
            for (int i = 1; i < 180; i++) {
                int of = NukeLight.meterOf();
                NukeLight.update(i / 60., 1, i >= 120 && i < 126 ? 0 : 1000, 0, 1000);
                // the card answers a frame later
                NukeLight.metered(dark, of);
                double now = NukeLight.shown();
                assertTrue(now <= before && now > before * .85, "frame " + i + ": " + before + ", then " + now);
                if (i >= 120) assertEquals(.2, now, .01, "frame " + i);
                before = now;
            }
        } finally {
            NukeLight.reset();
        }
    }

    /** The meter goes by the show's time, not the clock on the wall: a video export and play ask at the same moments; the first answer after a replay's jump is taken whole, held or not. */
    @Test
    void anExportIsAsBrightAsPlay() {
        NukeLight.reset();
        try {
            float[] dark = new float[576];
            Arrays.fill(dark, (float) NukeLight.FIELD / 5);
            NukeLight.update(5, 1, 1000);
            double before = NukeLight.frameExposure();
            assertTrue(NukeLight.meterDue());
            NukeLight.metered(dark, NukeLight.meterOf());
            assertTrue(NukeLight.frameExposure() > 2 * before, "a held moment too");
            assertTrue(!NukeLight.meterDue(), "the same moment again");
            NukeLight.update(5.02, 1, 1000);
            assertTrue(!NukeLight.meterDue());
            NukeLight.update(5.05, 1, 1000);
            assertTrue(NukeLight.meterDue());
        } finally {
            NukeLight.reset();
        }
    }

    /** A camera's picture beside the player's own (a screen in the world) keeps its measure to itself. */
    @Test
    void anotherViewDoesNotTouchThePlayersMeter() {
        NukeLight.reset();
        try {
            float[] dark = new float[576];
            Arrays.fill(dark, (float) NukeLight.FIELD / 5);
            NukeLight.update(0, 1, 1000);
            NukeLight.metered(dark, NukeLight.meterOf());
            for (int i = 1; i <= 60; i++) NukeLight.update(i / 60., 1, 1000);
            double own = NukeLight.frameExposure();
            int asked = NukeLight.meterOf();
            NukeLight.ViewState other = new NukeLight.ViewState();
            other.swap();
            NukeLight.update(1, 1, 1000);
            NukeLight.update(1.1, 1, 0);
            other.swap();
            assertEquals(own, NukeLight.frameExposure(), 0);
            NukeLight.update(61 / 60., 1, 1000);
            assertEquals(1, NukeLight.frameExposure() / own, .02);
            float[] bright = new float[576];
            Arrays.fill(bright, 1);
            NukeLight.metered(bright, asked);
            NukeLight.update(1.5, 1, 1000);
            assertTrue(NukeLight.frameExposure() < own, "the player's own answer still counts");
        } finally {
            NukeLight.reset();
        }
    }

    /** Photon's film curve on a grey light x (T. Lottes, Advanced Techniques and Optimization of HDR Color Pipelines, GDC 2016, with that pack's five numbers). */
    private static double photon(double x) {
        double a = 1.5, d = .91, most = 8, in = .26, out = .32, k = (Math.pow(most, a * d) - Math.pow(in, a * d)) * out;
        double b = (-Math.pow(in, a) + Math.pow(most, a) * out) / k, c = (Math.pow(most, a * d) * Math.pow(in, a) - Math.pow(most, a) * Math.pow(in, a * d) * out) / k;
        return Math.min(1, Math.pow(x, a) / (Math.pow(x, a * d) * b + c));
    }

    private static double packLit(double own, double block, double added) throws IOException {
        return GlslFunction.parse(Files.readString(SHADERS.resolve("include/ball_light.glsl")).replaceAll("//[^\n]*", ""), "packLit").call(Map.of("own", own, "block", block, "added", added));
    }

    /** The land the pack draws, in more light, is what the pack itself would draw in that light; as a plain colour times the light it was at white from three times the sun on. */
    @Test
    void aPacksLandIsLitThroughThePacksCurve() throws IOException {
        for (double sun = .1; sun < 1.2; sun *= 1.2) for (double times : new double[]{1.2, 2, 3, 5, 10}) {
            double seen = photon(sun), own = photon(sun * times), ours = packLit(seen, seen, times - 1);
            assertEquals(own, ours, seen > .3 ? .06 : .1, "drawn " + seen + ", " + times + " times the light");
        }
        for (double seen = 0; seen < .97; seen += .05) assertEquals(seen, packLit(seen, seen, 0), 1e-9, "no ball: the frame as it is");
    }

    /**
     * The field's land under Photon, its colours as read off the lead's frames (dirt .36 .17 .06 linear, half as bright again as Minecraft's own): lit by the ball at .5, 1 and 2 s it is
     * bright, nowhere at the limit of red, and blocks a fifth apart in brightness stand apart.
     */
    @Test
    void photonsLandKeepsItsBlocks() throws IOException {
        double[] red = {1.25, 1.56, 1.77}, ground = {.335, .36, .36};
        for (int i = 0; i < 3; i++) {
            double r = NukeLight.ratio(FIELD[i][1], 1), light = whites(FIELD[i], 1.5) * ground[i] * red[i], day = NukeLight.daylightGain(r, 1, 0, 1.5);
            double block = 255 * PallLight.display(packLit(.36 * day, .36, light)), brighter = 255 * PallLight.display(packLit(.36 * 1.2 * day, .36 * 1.2, light));
            assertTrue(block > 140 && brighter < 250 && brighter - block > 10, "red " + block + " and " + brighter);
        }
    }
}
