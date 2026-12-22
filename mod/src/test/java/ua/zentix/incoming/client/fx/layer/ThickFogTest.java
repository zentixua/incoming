package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.shaders.FogShape;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

/** The fog matter is drawn in: water and the Nether hide it, the fog at the edge of the drawn world does not. */
class ThickFogTest {
    @Test
    void onlyAFogNearerThanTheWorldsEdgeHides() {
        FxFrame.Fog fog = new FxFrame.Fog();
        fog.start = -8; fog.end = 96;
        assertArrayEquals(new float[]{-8, 96, 0}, fog.thick(192));
        fog.shape = FogShape.CYLINDER; fog.start = 10; fog.end = 60;
        assertArrayEquals(new float[]{10, 60, 1}, fog.thick(192));
        fog.shape = FogShape.SPHERE; fog.start = -8; fog.end = 80;                                // water at five chunks: clipped to the far plane, thick all the same
        assertArrayEquals(new float[]{-8, 80, 0}, fog.thick(80));
        fog.start = 72;
        assertArrayEquals(new float[3], fog.thick(80));
        fog.start = 173; fog.end = 192;
        assertArrayEquals(new float[3], fog.thick(192));
        fog.start = fog.end = 0;
        assertArrayEquals(new float[3], fog.thick(192));
    }
}
