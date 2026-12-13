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

    private static String function(String src, String name) {
        int at = src.indexOf("float " + name + "(");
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
