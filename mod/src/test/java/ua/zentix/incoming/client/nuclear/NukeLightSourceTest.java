package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.model.FlashLight;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Production consumer contracts: adding a private exposure/visibility guess must fail this check. */
class NukeLightSourceTest {
    private static final Path ROOT = Path.of("src/main");
    private static final String CLIENT = "java/ua/zentix/incoming/client/";
    private static final String SHADER = "resources/assets/incoming/shaders/";
    private static final Map<String, String[]> READERS = Map.ofEntries(
            Map.entry("nuclear/NukeFlash.java", new String[]{"NukeLight.sample(", "NukeLight.camera(a)", "light.fluence()", "light.strength()", "light.peak(NukeLight.bodyExposure())", "lightUpWorld(mc.level, cover("}),
            Map.entry("nuclear/NukeSky.java", new String[]{"NukeLight.camera(a).light() * NukeLight.frameExposure()"}),
            Map.entry("nuclear/NukePall.java", new String[]{"into.exposure = (float) NukeLight.frameExposure()", "f.exposure = SKY.exposure",
                    "float daylight = (float) NukeLight.daylight()", "f.flash.set((float) NukeLight.daylight()"}),
            Map.entry("nuclear/NukeBall.java", new String[]{"FlashLight.world(s,", "FlashLight.temperature(s.t()", "BALL[0] * exposure", "NukeLight.frameExposure()"}),
            Map.entry("nuclear/NukeRenderer.java", new String[]{"FlashLight.source(s,", "FlashLight.world(s,", "exposure = NukeLight.exposure()", "NukeLight.camera(a).seen()"}),
            Map.entry("fx/layer/NukePass.java", new String[]{"safeGetUniform(\"NukeExposure\").set(f.exposure, f.bodyExposure)",
                    "safeGetUniform(\"PallFlash\").set(f.flash.x"}));

    private static Map<String, String> sources() throws IOException {
        Map<String, String> out = new LinkedHashMap<>();
        for (String file : READERS.keySet()) out.put(file, Files.readString(ROOT.resolve(CLIENT + file)).replaceAll("(?s)/\\*.*?\\*/|//[^\\n]*", ""));
        return out;
    }

    private static boolean wired(Map<String, String> sources) {
        for (var entry : READERS.entrySet()) {
            String source = sources.get(entry.getKey());
            for (String read : entry.getValue()) if (!source.contains(read)) return false;
            if (source.contains("Sight.adapted(")) return false;
        }
        return true;
    }

    @Test
    void everyNuclearLightConsumerReadsTheSharedInput() throws IOException {
        Map<String, String> original = sources();
        assertTrue(wired(original));
        for (var entry : READERS.entrySet()) for (String read : entry.getValue()) {
            Map<String, String> mutant = new LinkedHashMap<>(original);
            mutant.put(entry.getKey(), mutant.get(entry.getKey()).replace(read, "privateGuess("));
            assertFalse(wired(mutant), entry.getKey() + " bypassed " + read);
        }
        assertFalse(original.get("nuclear/NukeBall.java").contains("MushroomModel.coreTemperature("), "old emitting interior bypasses the pulse source");
        String flash = original.get("nuclear/NukeFlash.java");
        assertFalse(flash.contains("SCATTERED"));
        assertFalse(flash.contains("endTick"), "initial shelter cannot expire a later admitted flash");
        assertTrue(flash.contains("for (ClientNuclear.Active a : ClientNuclear.detonations())"));
        assertTrue(flash.contains("if (!a.live) continue;"), "sync/replay seek must not replay transient flash");
        assertTrue(flash.contains("if (afterLeft > 0) afterimage("), "acquired afterimage survives shelter");
        assertFalse(flash.contains("Math.cbrt"));
        assertFalse(flash.contains("sees ? 0.45 : 0.3"));
        String fx = Files.readString(ROOT.resolve(SHADER + "core/fx_nuke_ball.fsh"));
        assertTrue(fx.contains("NukeExposure.y * nukeBallGain(key * NukeExposure.y, NukeExposure.y)"), "film body must cancel frame exposure once");
        String composite = Files.readString(ROOT.resolve(SHADER + "core/fx_nuke.fsh"));
        assertTrue(composite.contains("flashOpening(nukeOpen(air))"), "torch-lit walls must use independent skylight");
        assertTrue(Files.readString(ROOT.resolve(SHADER + "core/fx_nuke_half.fsh")).contains("flashOpening(nukeOpen(p - 0.5 * normalize(p)))"), "at half resolution too");
        assertTrue(Files.readString(ROOT.resolve(SHADER + "include/ball_face.glsl")).contains("max(cell.r, cell.a * step(cell.a, 0.998))"), "a wall behind fresh rubble keeps the light it was drawn in");
    }

    @Test
    void shaderOpeningMatchesTheEyeAtEveryLightLevel() throws IOException {
        String source = Files.readString(ROOT.resolve(SHADER + "include/pall.glsl"));
        GlslFunction f = GlslFunction.parse(source, "flashOpening");
        for (int sky = 0; sky <= 15; sky++) assertEquals(FlashLight.opening(sky), f.call(Map.of("sky", sky / 15.0)), 1e-12);
        // Even a white torch-lit wall receives exactly zero added nuclear light behind a sealed roof.
        double old = NukeBall.relit(0.8, 1, 0.3, 0);
        double sealed = NukeBall.relit(0.8, 1, 0.3, 1000 * f.call(Map.of("sky", 0.0)));
        assertEquals(old, sealed);
        assertTrue(NukeBall.relit(0.8, 1, 0.3, f.call(Map.of("sky", 1.0))) > sealed);
    }

    @Test
    void firstPersonHandAdmitsOnlySkylight() throws IOException {
        String composite = Files.readString(ROOT.resolve(SHADER + "core/fx_nuke.fsh"))
                .replaceAll("(?s)/\\*.*?\\*/|//[^\\n]*", "");
        assertTrue(composite.contains("if (hand) laid = vec4(0.0, 0.0, 0.0, 1.0);"), "nothing of the layer lies on the hand");
        assertTrue(composite.replaceAll("\\s+", " ").contains("if (hand) { seen = 1.0; air = vec3(0.0); }"), "the hand's light passes the raw skylight at the eye");
        assertTrue(composite.contains("if (dot(added, PALL_LUMA) > 1e-6)"), "zero admitted light must leave the pixel as it was");
        String hand = composite.substring(composite.lastIndexOf("if (hand) {"));
        hand = hand.substring(0, hand.indexOf("return;"));
        assertFalse(hand.contains("PallFlash"), "no flash exposure written into the hand's pixel");
        GlslFunction opening = GlslFunction.parse(Files.readString(ROOT.resolve(SHADER + "include/pall.glsl")), "flashOpening");
        double light = 1000;
        // Sealed and torch-lit rooms both have raw skylight zero; the branch above cannot substitute lamp light.
        assertEquals(0, light * opening.call(Map.of("sky", 0.0)));
        assertEquals(light, light * opening.call(Map.of("sky", 1.0)), "open sky preserves the existing hand light");
    }
}
