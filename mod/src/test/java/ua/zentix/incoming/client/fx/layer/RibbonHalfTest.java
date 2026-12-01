package ua.zentix.incoming.client.fx.layer;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

/**
 * Technique "ribbon": a wide noisy smoke strip draws at half resolution like the clubs and flipbook strips it stands for (its
 * noise at full resolution ran on four times the fragments); a thin one and a plain trail ribbon stay at full resolution.
 */
class RibbonHalfTest {
    @Test
    void wideNoisyStripsDrawAtHalfResolution() throws Exception {
        FxQuads q = new FxQuads();
        q.begin(new Vector3f(-1, 0, 0), new Vector3f(0, 1, 0));
        try {
            q.part(FxQuads.Part.DEBRIS);
            // a wide noisy strip 20 m ahead, 8 m across: hundreds of pixels
            strip(q, 4, true);
            // a thin noisy strip: under HalfPass.WIDE across
            strip(q, 0.05f, true);
            // a wide plain trail ribbon
            q.part(FxQuads.Part.RIBBONS);
            strip(q, 4, false);
            var drawn = FxQuads.class.getDeclaredField("drawn");
            drawn.setAccessible(true);
            drawn.set(q, new int[]{0, 1, 2});
            boolean[] half = new boolean[3];
            Matrix4f vp = new Matrix4f().perspective((float) Math.toRadians(70), 1.6f, 0.05f, 1000);
            q.screen(vp, 1920, 1200, 64, HalfPass.WIDE, half, new int[12]);
            assertTrue(half[0], "a wide noisy strip");
            assertFalse(half[1], "a thin noisy strip");
            assertFalse(half[2], "a plain ribbon");
        } finally {
            var stage = FxQuads.class.getDeclaredField("stage");
            stage.setAccessible(true);
            long data = stage.getLong(q);
            if (data != 0) MemoryUtil.nmemFree(data);
            stage.setLong(q, 0);
            var out = FxQuads.class.getDeclaredField("out");
            out.setAccessible(true);
            ((com.mojang.blaze3d.vertex.ByteBufferBuilder) out.get(q)).close();
        }
    }

    /** A vertical strip piece 20 m ahead, half-width h, noisy or plain. */
    private static void strip(FxQuads q, float h, boolean noisy) {
        q.quad(20);
        if (noisy) q.ribbonNoise(0, 0.2f, 40, 7);
        else q.glowShape(true);
        q.vertex(-h, -5, -20, -1, 0, 0.2f, 0.2f, 0.2f, 0.5f, 1, 1, 0, 0);
        q.vertex(h, -5, -20, 1, 0, 0.2f, 0.2f, 0.2f, 0.5f, 1, 1, 0, 0);
        q.vertex(h, 5, -20, 1, 10, 0.2f, 0.2f, 0.2f, 0.5f, 1, 1, 0, 0);
        q.vertex(-h, 5, -20, -1, 10, 0.2f, 0.2f, 0.2f, 0.5f, 1, 1, 0, 0);
        q.glowShape(false);
    }
}
