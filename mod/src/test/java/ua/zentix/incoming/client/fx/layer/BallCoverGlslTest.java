package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.nuclear.GlslFunction;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The fireball melting into the engine's smoke ({@code fx.fsh}, {@code ballSoot}): its own soot is lit as the sky begins to show through it. */
class BallCoverGlslTest {
    private static double soot(double a, double light, double share) throws IOException {
        String text = Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/fx_pixel.glsl")).replaceAll("//[^\n]*", "");
        return GlslFunction.parse(text, "ballSoot").call(Map.of("a", a, "light", light, "share", share));
    }

    @Test
    void onlySootOfAMeltingBallIsLit() throws IOException {
        assertEquals(0, soot(1, 0.1, 1), 1e-9);             // the burning ball stays as its frame is
        assertEquals(0, soot(1, 1, 0.3), 1e-9);             // so does what glows itself
        assertEquals(0, soot(0, 0, 0.3), 1e-9);             // nothing is lit where nothing is
        assertTrue(soot(1, 0.05, 0.3) > soot(1, 0.05, 0.6) && soot(1, 0.05, 0.6) > 0.3);
    }

    /** The share melted reaches the shader in the ball's vertices (Look.x) and no other quad's. */
    @Test
    void theMeltedShareIsWrittenToTheVertex() {
        FxQuads quads = new FxQuads();
        quads.begin(new org.joml.Vector3f(-1, 0, 0), new org.joml.Vector3f(0, 1, 0));
        for (int k = 0; k < 2; k++) {
            if (k == 0) quads.fireballMix(0.5f, 0.25); else quads.fireballMix(-1);
            quads.billboard(0, 0, -20, 20, 2, 0, FxAtlas.disc(), 1, 1, 1, 1, 0, 1, 0, 0);
        }
        assertEquals(191, org.lwjgl.system.MemoryUtil.memGetByte(quads.address(0) + 36) & 255);
        assertEquals(0, org.lwjgl.system.MemoryUtil.memGetByte(quads.address(1) + 36));
    }
}
