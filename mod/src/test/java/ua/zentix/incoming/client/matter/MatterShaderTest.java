package ua.zentix.incoming.client.matter;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What drivers differ in and no compiler says. */
class MatterShaderTest {
    private static final Pattern SAMPLER = Pattern.compile("(?:layout\\(binding = (\\d+)\\)\\s*)?uniform\\s+(u?sampler\\w+)\\s+(\\w+)");

    /**
     * Two kinds of samplers on one texture unit are an error of OpenGL (4.3 core, 7.10) that NVIDIA lets pass; Mesa gives both the same texture.
     * {@code GlKeep} puts back units 0 to 10.
     */
    @Test
    void aTextureUnitTakesOneKindOfSampler() throws Exception {
        File[] files = new File(Objects.requireNonNull(MatterGl.class.getResource("/assets/incoming/shaders/matter")).toURI()).listFiles((d, n) -> n.endsWith("sh"));
        assertTrue(files != null && files.length > 20, "the shaders are there");
        for (File f : files) {
            Map<Integer, String> units = new HashMap<>();
            Matcher m = SAMPLER.matcher(MatterGl.source(f.getName()).replaceAll("//[^\n]*", ""));
            while (m.find()) {
                // the one without a unit of its own gets 7 from MatterPicture
                if (m.group(1) == null) assertEquals("MatterFront", m.group(3), f.getName());
                int unit = m.group(1) == null ? 7 : Integer.parseInt(m.group(1));
                assertTrue(unit <= 10, f.getName() + ": " + m.group(3));
                String other = units.put(unit, m.group(2) + " " + m.group(3));
                assertTrue(other == null, f.getName() + ": unit " + unit + " has " + other + " and " + m.group(3));
            }
        }
    }
}
