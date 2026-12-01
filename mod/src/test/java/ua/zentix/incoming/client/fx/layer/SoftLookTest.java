package ua.zentix.incoming.client.fx.layer;

import net.minecraft.client.renderer.LightTexture;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Technique "soft" is complete: every smoke and dust quad of conventional strikes and launches takes the quiet-smoke look,
 * not only the baked puffs (the comparison clips showed half-done techniques with trails, debris tails and spray in the
 * old look). Quads that are not puffs carry the {@code Look.y} mark ({@link FxQuads#quiet}), the shader applies the
 * look to puffs and marked quads alike, and the writers of trail ribbons and the veil mark them.
 */
class SoftLookTest {
    private static final Path MAIN = Path.of("src/main");
    private static final Path SHADERS = MAIN.resolve("resources/assets/incoming/shaders/core");

    @Test
    void quietQuadsCarryTheMarkAndOthersDoNot() {
        FxQuads quads = new FxQuads();
        quads.begin(new Vector3f(1, 0, 0), new Vector3f(0, 1, 0));
        quad(quads);
        boolean was = quads.quiet(true);
        quad(quads);
        quads.quiet(was);
        quad(quads);
        assertEquals(0, lookY(quads, 0), "fire, sparks, glare: unmarked");
        assertEquals(255, lookY(quads, 1), "smoke that is not a puff: marked");
        assertEquals(0, lookY(quads, 2), "the mark ends where its writer restores it");
        quads.quiet(true);
        quads.begin(new Vector3f(1, 0, 0), new Vector3f(0, 1, 0));
        quad(quads);
        assertEquals(0, lookY(quads, 0), "a new frame starts unmarked");
    }

    @Test
    void theShaderAppliesTheLookToPuffsAndMarkedQuads() throws IOException {
        String vsh = Files.readString(SHADERS.resolve("fx.vsh")), fsh = Files.readString(SHADERS.resolve("fx.fsh"));
        assertTrue(vsh.contains("quiet = Look.y > 127.5"), "fx.vsh reads the mark");
        Matcher m = Pattern.compile("if \\(\\(six \\|\\| quiet > 0\\.5\\) && FxSoft\\.y > 0\\.0").matcher(fsh);
        int n = 0;
        while (m.find()) n++;
        assertEquals(2, n, "colour pass and glow pass both take puffs and marked quads");
    }

    @Test
    void trailRibbonsAndTheVeilAreMarked() throws IOException {
        String src = Files.readString(MAIN.resolve("java/ua/zentix/incoming/client/far/FarSprites.java"));
        for (String part : new String[]{"Part.RIBBONS", "Part.VEIL"}) {
            Matcher m = Pattern.compile("out\\.part\\(FxQuads\\." + Pattern.quote(part) + "\\);\\s*boolean quiet = out\\.quiet\\(true\\);").matcher(src);
            int n = 0;
            while (m.find()) n++;
            int all = src.split("out\\.part\\(FxQuads\\." + Pattern.quote(part) + "\\)", -1).length - 1;
            assertEquals(all, n, part + ": every writer marks its quads quiet");
            assertTrue(all > 0, part);
        }
    }

    private static void quad(FxQuads quads) {
        quads.billboard(0, 0, -10, 10, 1, 0, FxAtlas.white(), 0.5f, 0.5f, 0.5f, 0.5f, 0, 1, LightTexture.FULL_BRIGHT, 0);
    }

    private static int lookY(FxQuads quads, int quad) {
        long q = quads.address(quad);
        int y = MemoryUtil.memGetByte(q + 37) & 255;
        for (int k = 1; k < 4; k++) assertEquals(y, MemoryUtil.memGetByte(q + k * FxQuads.VERTEX + 37) & 255, "all four vertices");
        return y;
    }
}
