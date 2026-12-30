package ua.zentix.matter;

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
     * {@code GlKeep} puts back its {@code UNITS}.
     */
    @Test
    void aTextureUnitTakesOneKindOfSampler() throws Exception {
        File[] files = new File(Objects.requireNonNull(MatterGl.class.getResource("/assets/matter/shaders")).toURI()).listFiles((d, n) -> n.endsWith("sh"));
        assertTrue(files != null && files.length > 20, "the shaders are there");
        for (File f : files) {
            Map<Integer, String> units = new HashMap<>();
            Matcher m = SAMPLER.matcher(MatterGl.source(f.getName()).replaceAll("//[^\n]*", ""));
            while (m.find()) {
                // the one without a unit of its own gets 7 from MatterPicture
                if (m.group(1) == null) assertEquals("MatterFront", m.group(3), f.getName());
                int unit = m.group(1) == null ? 7 : Integer.parseInt(m.group(1));
                assertTrue(unit < GlKeep.UNITS, f.getName() + ": " + m.group(3));
                String other = units.put(unit, m.group(2) + " " + m.group(3));
                assertTrue(other == null, f.getName() + ": unit " + unit + " has " + other + " and " + m.group(3));
            }
        }
    }

    /** An image unit {@code GlKeep} does not put back is another mod's lost. */
    @Test
    void imageUnitsArePutBack() throws Exception {
        for (File f : Objects.requireNonNull(new File(Objects.requireNonNull(MatterGl.class.getResource("/assets/matter/shaders")).toURI()).listFiles((d, n) -> n.endsWith("sh")))) {
            Matcher m = Pattern.compile("binding = (\\d+)\\)\\s*uniform\\s+(?:\\w+\\s+)*u?image\\w+").matcher(MatterGl.source(f.getName()));
            while (m.find()) assertTrue(Integer.parseInt(m.group(1)) < GlKeep.IMAGES, f.getName() + ": " + m.group());
        }
    }

    /**
     * What is long stands once in the two passes that carry matter and air, and is reached by a loop: a compiler writes a function out wherever it is called. With several calls of the flux and
     * a search through the levels behind every read {@code adv_m} was 212 KB of a card's code for 33, and held 112 registers for 81 (AMD's compiler): a card reads such a program again and again
     * and works on fewer cells at once. The rows beyond the brick are read in two places on purpose: as a loop they held more registers.
     */
    @Test
    void theLongPartsOfTheTransportStandOnce() throws Exception {
        assertEquals(1, calls("adv_m.csh", "flux"), "flux"); assertEquals(1, calls("adv_m.csh", "ordered"), "ordered"); assertEquals(1, calls("adv_m.csh", "overAt"), "overAt"); assertEquals(2, calls("adv_m.csh", "outer"), "outer");
        assertEquals(1, calls("adv_u.csh", "far_"), "far_"); assertEquals(1, calls("adv_u.csh", "trace"), "trace");
    }

    /** How often a program calls a function of its own. */
    private static int calls(String program, String function) throws Exception {
        Matcher m = Pattern.compile("\\b" + function + "\\(").matcher(MatterGl.source(program).replaceAll("//[^\n]*", "")); int n = -1;       // the first is where it is written
        while (m.find()) n++; return n;
    }

    private static final Pattern BUFFER = Pattern.compile("(?<!readonly )\\bbuffer\\s+\\w+\\s*\\{([^}]*)}"), MEMBER = Pattern.compile("(\\w+)\\s*(?:\\[\\w*])?\\s*;");

    /**
     * {@code barrier()} orders the shared variables of a group and nothing else: what one call writes into a buffer before it may arrive after what the others
     * do there. The CPU renderer never shows it; a card may wipe the matter of whole bricks. What a group works out together goes through shared variables.
     */
    @Test
    void noPlainBufferWriteIsUsedAcrossABarrier() throws Exception {
        assertEquals("live", across("layout(std430) buffer Live { Lives live[]; };\nvoid main() { if (i == 0) live[bi].awake = uvec2(0); barrier(); memoryBarrierBuffer(); atomicOr(live[bi].awake.x, 1u); }"));
        for (File f : Objects.requireNonNull(new File(Objects.requireNonNull(MatterGl.class.getResource("/assets/matter/shaders")).toURI()).listFiles((d, n) -> n.endsWith(".csh"))))
            assertEquals("", across(MatterGl.source(f.getName()).replaceAll("//[^\n]*", "")), f.getName());
    }

    /** The first buffer written before a barrier and used after it; empty: none. */
    private static String across(String text) {
        text = text.replaceAll("\\{[^{}]*\\breturn;\\s*}", ";");        // who leaves there meets no barrier
        Matcher b = BUFFER.matcher(text);
        while (b.find()) {
            Matcher m = MEMBER.matcher(b.group(1));
            while (m.find()) {
                String name = m.group(1), at = "\\b" + name + "\\s*\\["; Matcher write = Pattern.compile(at + "[^;=]*?[\\w\\])]\\s*[-+|&*^]?=(?!=)").matcher(text);
                if (!write.find(b.end())) continue;
                int barrier = text.indexOf("barrier()", write.end()); if (barrier >= 0 && Pattern.compile(at).matcher(text).find(barrier)) return name;
            }
        }
        return "";
    }
}
