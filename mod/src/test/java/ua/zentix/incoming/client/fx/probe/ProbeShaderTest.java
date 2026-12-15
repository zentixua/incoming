package ua.zentix.incoming.client.fx.probe;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProbeShaderTest {
    /** The probe lights its puffs by the young cloud's law: its two-stream slab is pall.glsl's, renamed, so the crossfade changes no light. */
    @Test
    void brickConstantsMatchTheBuild() throws IOException {
        String bricks = read("probe/bricks.glsl");
        assertTrue(bricks.contains("const int BRICK_N = " + Bricks.N + ";"), "N");
        assertTrue(bricks.contains("const int BRICK_TOP = " + Bricks.TOP + ";"), "TOP");
        assertTrue(bricks.contains("const float BRICK_FLAT = " + Bricks.FLAT + ".0;"), "FLAT");
    }

    @Test
    void probeDiffuseIsPallDiffuse() throws IOException {
        String pall = read("include/pall.glsl"), probe = read("probe/common.glsl");
        for (String name : new String[] {"BeamMu", "Diffuse"}) {
            String expected = function(pall, "pall" + name).replace("pallBeamMu", "probeBeamMu").replace("pall" + name, "probe" + name);
            assertEquals(expected, function(probe, "probe" + name), "probe" + name);
        }
    }

    /**
     * The probe's matter reaches the screen as the young cloud's: through the frame's air (its own light over the share the
     * air covers) and the pall's display law, pall.glsl's functions renamed.
     */
    @Test
    void probeDisplayAndAirArePalls() throws IOException {
        String pall = read("include/pall.glsl"), probe = read("probe/common.glsl");
        String[][] pairs = {{"pallDisplay", "probeDisplay"}, {"shoulder", "probeShoulder"}, {"pallShown", "probeShown"}, {"pallAlong", "probeAlong"},
                {"pallAirDepth", "probeAirDepth"}, {"pallAir", "probeAir"}, {"pallAirLightOf", "probeAirLightOf"}};
        for (String[] p : pairs) {
            String expected = function(pall, p[0]);
            for (String[] r : pairs) expected = expected.replaceAll("\\b" + r[0] + "\\(", r[1] + "(");
            expected = expected.replace("PALL_LUMA", "PROBE_LUMA").replace("PALL_CROSS", "PROBE_CROSS").replace("PALL_AIR_HEIGHTS", "PROBE_AIR_HEIGHTS");
            assertEquals(expected, function(probe, p[1]), p[1]);
        }
        for (String c : new String[] {"LUMA", "CROSS", "AIR_HEIGHTS"}) assertEquals(constant(pall, "PALL_" + c), constant(probe, "PROBE_" + c), c);
    }

    /** The probe's cap shape is the young cloud's (hero.glsl heroSmin, heroCapD, heroCapProfile renamed). */
    @Test
    void probeCapShapeIsTheYoungClouds() throws IOException {
        String hero = read("include/hero.glsl"), probe = read("probe/common.glsl");
        String[][] pairs = {{"heroSmin", "probeSmin"}, {"heroCapD", "probeCapD"}};
        for (String[] p : pairs) {
            String expected = function(hero, p[0]);
            for (String[] r : pairs) expected = expected.replaceAll("\\b" + r[0] + "\\(", r[1] + "(");
            expected = expected.replace("HERO_RING", "PROBE_CAP_RING").replace("HERO_DOME_", "PROBE_CAP_DOME_");
            assertEquals(expected, function(probe, p[1]), p[1]);
        }
        for (String c : new String[] {"RING", "DOME_Y", "DOME_R", "DOME_H"})
            assertEquals(constant(hero, "HERO_" + c), constant(probe, "PROBE_CAP_" + c), c);
    }

    /**
     * A read moved by the drift since the build never comes back empty for want of a brick at its level: where only coarser
     * bricks hold the moved place it reads the coarser one (empty, a gap of the drift's width ran along each such face and a
     * rising stem drew it edge-on as a bright line).
     */
    @Test
    void driftedReadsFallBackToCoarserBricks() throws IOException {
        String march = read("probe/march.fsh");
        String moved = march.substring(march.indexOf("vec3 q = P - brickMeta[2 * slot].xyz * Dt;"), march.indexOf("vec3 local = clamp((q"));
        assertTrue(moved.contains("for (int l = k; l <= BRICK_TOP && slot < 0; l++)"), moved);
    }

    /**
     * A found brick with no finer brick under it answers every place inside it without a new search (exact: bricks hold their
     * ancestors to the top), and its leaf test reads the finest level the brick set writes ({@code Bricks}, index 6).
     */
    @Test
    void leafBricksAnswerWithoutANewSearch() throws IOException {
        String march = read("probe/march.fsh");
        assertTrue(march.contains("leaf = brickMeta[2 * s].w > float(l) - 0.5;"), "leaf from the brick's finest level");
        assertTrue(march.contains("int l0 = cacheK[shape] > r && cacheK[shape] <= BRICK_TOP ? cacheK[shape] : r;"),
                "the search starts at the last found level (BricksTest.searchFromTheCachedLevelFindsWhatTheClimbFinds)");
        assertTrue(march.contains("if (!hit && cacheLeaf[shape] && r <= cacheK[shape])"), "a leaf serves read levels up to its own");
    }

    /**
     * The march's random choices per sample (noise octave and phase, the sweeps' dither) come from a hash of pixel, frame and
     * sample, never from the ray's jitter: the jitter places the sample, so a choice drawn from it is a function of the depth,
     * and its changes drew shells around the eye as rings.
     */
    @Test
    void perSampleChoicesAreIndependentOfTheJitter() throws IOException {
        String march = read("probe/march.fsh");
        String loop = march.substring(march.indexOf("float ts = t + dt * jitter;"));
        assertFalse(loop.matches("(?s).*fract\\(jitter2? \\*.*"), "a per-sample choice from the jitter");
    }

    private static String constant(String src, String name) {
        int at = src.indexOf(name + " = ");
        assertTrue(at >= 0, name);
        return src.substring(at + name.length(), src.indexOf(';', at));
    }

    private static String function(String src, String name) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\b(float|vec3) " + name + "\\(").matcher(src);
        assertTrue(m.find(), name);
        int at = m.start();
        assertTrue(at >= 0, name);
        int depth = 0;
        for (int i = src.indexOf('{', at); i < src.length(); i++) {
            char c = src.charAt(i);
            if (c == '{') depth++;
            else if (c == '}' && --depth == 0) return src.substring(at, i + 1).replaceAll("\\s+", " ");
        }
        throw new AssertionError(name);
    }

    private static String read(String path) throws IOException {
        try (InputStream in = ProbeShaderTest.class.getResourceAsStream("/assets/incoming/shaders/" + path)) {
            assertNotNull(in, path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
