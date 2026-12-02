package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Review of PR #852, findings 2 and 4, held in the sources (frame order and a shader branch; no GL here):
 * <ul>
 * <li>4: the volume slots are chosen before any source emits (SmokeFrame.build → FarBlasts.heroSlots, before
 * FarRenderer.collect): chosen after the emission, a fresh strike's first frame went to the matter rows whole while its volume
 * drew it too, a full-soot capsule over every fireball.</li>
 * <li>2: the pall composite splits the rays at a surface by each matter's own share (frontOpacity, frontLight: the field's
 * from its noiseless depth, the volumes' from their boxes, heroBoxesTo), never one share on the whole ray (smoke beyond a pane
 * laid over the glass; a mushroom inside the nuclear dust wave in front of the dust, Review852Round2CompositeTest).</li>
 * </ul>
 */
class Review852FrameOrderTest {
    static String read(String path) throws Exception {
        return Files.readString(Path.of(path)).replaceAll("//[^\n]*", "");
    }

    @Test
    void slotsAreChosenBeforeAnySourceEmits() throws Exception {
        String layer = read("src/main/java/ua/zentix/incoming/client/fx/layer/FxLayer.java");
        int build = layer.indexOf("SmokeFrame.build("), collect = layer.indexOf("FarRenderer.collect(");
        assertTrue(build >= 0 && collect > build, "SmokeFrame.build runs before FarRenderer.collect");
        String frame = read("src/main/java/ua/zentix/incoming/client/fx/smoke/SmokeFrame.java");
        int b = frame.indexOf("public static void build("), end = frame.indexOf("public static PallPass.Frame frame(");
        assertTrue(b >= 0 && end > b, "SmokeFrame.build and frame");
        assertTrue(frame.substring(b, end).contains("FarBlasts.heroSlots("), "build chooses the slots");
        assertFalse(frame.substring(end).contains("heroSlots("), "frame only writes the slotted volumes");
    }

    @Test
    void compositeSplitsTheVolumesAtTheSurface() throws Exception {
        String comp = read("src/main/resources/assets/incoming/shaders/core/fx_pall_composite.fsh");
        int a = comp.indexOf("vec4 mediumTo("), b = comp.indexOf("\n}\n", a);
        String body = comp.substring(a, b);
        assertFalse(body.matches("(?s).*beyond\\s*=\\s*rays\\s*;.*"), "no unconditional 'beyond = rays'");
        assertTrue(body.contains("frontOpacity(") && body.contains("frontLight("), "each matter's own share (frontOpacity, frontLight)");
        int t = comp.indexOf("void surfaceTerms("), te = comp.indexOf("\n}\n", t);
        String terms = comp.substring(t, te);
        assertTrue(terms.contains("heroBoxesTo(") && terms.contains("mediumDepthBins("), "the volumes' boxes and the field's depth, once a pixel");
        // one copy each: the field's whole-ray pass and the boxes' loop (each inlined copy costs AMD's compiler hundreds of MB)
        assertEquals(1, comp.split("mediumDepthBins\\(", -1).length - 2, "mediumDepthBins called once");
        assertEquals(1, comp.split("heroBoxesTo\\(", -1).length - 1, "heroBoxesTo called once");
        assertEquals(1, comp.split("surfaceTerms\\(", -1).length - 2, "surfaceTerms called once");
    }
}
