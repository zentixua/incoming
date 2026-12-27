package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** What the card writes of each brick ({@code stats.csh}) is what the engine reads. */
class ReadingTest {
    private static String shader() throws Exception {
        try (var in = ReadingTest.class.getResourceAsStream("/assets/matter/shaders/stats.csh")) { return new String(in.readAllBytes(), StandardCharsets.UTF_8); }
    }

    @Test
    void theRecordHasTheEnginesPlaces() throws Exception {
        Matcher m = Pattern.compile("struct Stat \\{ uint ([^;]*);").matcher(shader()); assertTrue(m.find());
        List<String> at = new ArrayList<>();
        for (String f : m.group(1).split(",\\s*")) { int n = f.contains("[") ? Integer.parseInt(f.replaceAll("\\D", "")) : 1; for (int i = 0; i < n; i++) at.add(f.replaceAll("\\[.*", "")); }
        assertEquals(MatterEngine.STAT, at.size());
        assertEquals(List.of("tau", "stir", "sides", "fine", "div", "speed", "broken", "sum"), at.subList(0, 8));
        assertEquals("race", at.get(17)); assertEquals("hard", at.get(18));
    }

    /** A sum packed as the shader does it: thinnest smoke in one cell, the densest dust in all. */
    @Test
    void aSumComesBackWhole() throws Exception {
        assertTrue(shader().contains("WHOLE = 32.") && shader().contains("* 16777216. + .5"));
        for (float v : new float[] {6e-8f, 5e-6f, .4f, 31.99999f, 32, 512 * 65504f}) {
            float whole = (float) Math.floor(v / 32f); int hi = 0, lo = 0;
            for (int eighth = 0; eighth < 8; eighth++) { hi += (int) (long) whole; lo += (int) (long) ((v - whole * 32f) * 16777216f + .5f); }
            assertEquals(8. * v, MatterEngine.sum(IntBuffer.wrap(new int[] {hi, lo}), 0), 1e-6 * v + 5e-7, "v " + v);
        }
    }
}
