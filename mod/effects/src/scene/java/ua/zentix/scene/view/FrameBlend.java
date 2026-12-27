package ua.zentix.scene.view;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/**
 * Blending at the end of a shader pack's frame, one for OpenGL and for the game's cache of it. A pack may blend one buffer of a program in its own way
 * ({@code blend.<program>.<buffer>}); Iris sets that past the cache and puts the old way back through it, and the cache, which has seen no change, skips the call.
 * All that is drawn later with the game's usual blending then goes by the pack's: with Photon each particle leaves "one, one minus alpha", and a veil of almost no
 * alpha adds its whole colour to the frame.
 */
public final class FrameBlend {
    private static final int SRC = GL11.GL_SRC_ALPHA, DST = GL11.GL_ONE_MINUS_SRC_ALPHA, SRC_ALPHA = GL11.GL_ONE, DST_ALPHA = GL11.GL_ZERO;

    private FrameBlend() {}

    /** Whoever keeps a blend state: no blending, but the game's usual way once it is on. */
    interface Keeper {
        void off();

        void way(int src, int dst, int srcAlpha, int dstAlpha);
    }

    private static final Keeper DRIVER = new Keeper() {
        @Override
        public void off() {
            GL11.glDisable(GL11.GL_BLEND);
        }

        @Override
        public void way(int src, int dst, int srcAlpha, int dstAlpha) {
            GL14.glBlendFuncSeparate(src, dst, srcAlpha, dstAlpha);
        }
    };
    private static final Keeper GAME = new Keeper() {
        @Override
        public void off() {
            RenderSystem.disableBlend();
        }

        @Override
        public void way(int src, int dst, int srcAlpha, int dstAlpha) {
            GlStateManager._blendFuncSeparate(src, dst, srcAlpha, dstAlpha);
        }
    };

    /** The state the game itself ends a level with, in both. Nothing is read back: the driver need not wait. */
    public static void agree() {
        agree(DRIVER, GAME);
    }

    static void agree(Keeper driver, Keeper game) {
        for (Keeper k : new Keeper[] {game, driver}) {
            k.off();
            k.way(SRC, DST, SRC_ALPHA, DST_ALPHA);
        }
    }
}
