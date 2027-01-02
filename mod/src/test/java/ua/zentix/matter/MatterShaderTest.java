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

    /** Over what a half float holds a card writes infinity, the next step no number, and that spreads from cell to cell: smoke of 100 t in a nook in the rock was gone and the air ran for minutes. */
    @Test
    void noNumberIsMoreThanACellHolds() throws Exception {
        String s = MatterGl.source("common.glsl"); assertTrue(s.contains("const float MOST_HALF = 65504.;"), "the most of a half float");
        assertTrue(s.contains("vec4 most(vec4 r) { return mix(r, clamp(r, -MOST_HALF, MOST_HALF), greaterThan(abs(r), vec4(MOST_HALF))); }"), "bounded, and what is no number stays one");
        assertTrue(Pattern.compile("vec4 grain\\(vec4 x, uvec3 at\\) \\{.*return most\\(").matcher(s).find(), "what is rounded to half floats"); assertTrue(MatterGl.source("adv_m.csh").contains("uvec4 pack(vec4 a, vec4 b) { a = most(a); b = most(b);"), "what goes over a face");
    }

    /** What the lab shows in minutes ({@code check.sh}: {@code blown}) and no compiler says: a charge in rock that opens made a quarter of its soot out of nothing, in air of 50 km/s. */
    @Test
    void aPocketThatOpensPushesNoFasterThanItsForces() throws Exception {
        String p = MatterGl.source("p_init.csh"); assertTrue(p.contains("o = clamp(o - v, -most, most);"), "what a level keeps of its pressure is bounded");
        assertTrue(MatterGl.source("above.glsl").contains("if (!unheard(b)) v = level_(b, p, none);"), "a level that has not heard of changed blocks gives no first guess");
        assertTrue(MatterGl.source("src_m.csh").contains("s.w -= max(shut - max(HOT - was.w - s.w + shut, 0.), 0.);"), "no source under a roof makes air hotter than itself");
        assertTrue(MatterGl.source("push.csh").contains("u.w = min(u.w, MAKES / DT);"), "gas in the few cells that are open");
        String m = MatterGl.source("adv_m.csh"); assertTrue(m.contains("if (beside) bounded(i, d, f0, f1);") && m.contains("f0.xyz = s * min(s * f0.xyz, h0.xyz); f1 = s * min(s * f1, h1);"), "finer cells give what they gave");
        // heat under a roof is over the air it came with, and times the air the next axis divides by: of another air either made heat (run.sh walls ... slabs=2)
        assertTrue(m.contains("flux(i, d, f0, f1); air = moved;") && m.contains("air = airGiven(kid, side, q, r);") && m.contains("G[id] = air;") && m.contains("float next = 1. + u0.w * DT;") && m.contains("q1.w *= max(next, .05);"), "warmth belongs to the air");
    }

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

    /** A parcel's place in the noise is kept round a number of cells ({@code parcel.glsl}): every tiling its cells show fits in it whole, or the lumps would leap where it goes over. */
    @Test
    void theNoiseIsWholeWhereAParcelsPlaceGoesRound() throws Exception {
        Matcher m = Pattern.compile("FAR_P = (\\d+)").matcher(MatterGl.source("parcel.glsl")); assertTrue(m.find()); double round = 65536 / Double.parseDouble(m.group(1));
        for (float cell : MatterGrid.ACROSS) for (double tile : new double[]{.25, 4, 64, 1024, 16384}) {
            boolean shown = tile / 32 <= 6.5 * 2 * cell && (tile > .25 || cell < 4.5) && (tile < 1025 || cell > 80);      // detail.glsl: weights, small, broads
            if (shown) assertEquals(0, round * cell % tile, 1e-9, "a tiling of " + tile + " m in cells of " + cell);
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
