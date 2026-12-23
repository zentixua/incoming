package ua.zentix.incoming.client.fx.probe;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProbeShaderTest {
    /** The probe lights its puffs by the young cloud's law: its two-stream slab is pall.glsl's, renamed, so the crossfade changes no light. */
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
