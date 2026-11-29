package ua.zentix.incoming.client.fx.layer;

import java.io.IOException;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A baked puff's settled share reaches the shader in the {@code Look} byte ({@link FxQuads#LOOK}), every other quad (and a
 * puff written without it) carries 0 there, and the bytes before it are as without it.
 */
class SettledPuffVertexTest {
    @Test
    void settledShareRidesTheLookByteOfPuffsOnly() throws IOException {
        FxQuadsGlowTest.sheet();
        FxQuads quads = new FxQuads();
        quads.begin(new Vector3f(1, 0, 0), new Vector3f(0, 1, 0));
        quads.part(FxQuads.Part.CLUBS);
        quads.sixWay(0.5f, 1, 2, 1);
        quads.facePosition(0, 0, -53, 53, 2, 2, FxAtlas.puff6(0, false), 1, 1, 1, 1, 0, 1, LightTexture.FULL_BRIGHT, 0);
        quads.sixWay(0.5f, 1, 2, 0.5f);
        quads.facePosition(0, 0, -50, 50, 2, 2, FxAtlas.puff6(0, false), 1, 1, 1, 1, 0, 1, LightTexture.FULL_BRIGHT, 0);
        quads.sixWay(0.5f, 1, 2);
        quads.facePosition(0, 0, -47, 47, 2, 2, FxAtlas.puff6(0, false), 1, 1, 1, 1, 0, 1, LightTexture.FULL_BRIGHT, 0);
        quads.sixWay(-1);
        quads.billboard(0, 0, -40, 40, 1, 0, FxAtlas.disc(), 1, 1, 1, 1, 0, 1, LightTexture.FULL_BRIGHT, 0);
        assertEquals(40, FxQuads.FORMAT.getVertexSize(), "the layer's vertex is the format's");
        int[] expected = {255, 128, 0, 0};
        for (int q = 0; q < 4; q++)
            for (int corner = 0; corner < 4; corner++) {
                long p = quads.address(q) + corner * (long) FxQuads.VERTEX;
                assertEquals(expected[q], MemoryUtil.memGetByte(p + 36) & 255, "quad " + q);
                for (int k = 37; k < 40; k++) assertEquals(0, MemoryUtil.memGetByte(p + k));
                if (q < 3) assertEquals(200, MemoryUtil.memGetByte(p + 35) & 255, "the sun share stays in Emit");
            }
    }
}
