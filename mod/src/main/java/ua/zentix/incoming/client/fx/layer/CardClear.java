package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL32;
import ua.zentix.incoming.Incoming;

/** Fills a texture of one channel with one number on the card itself: nothing is made here and sent. All of OpenGL 3.2. Leaves no scissor and all colours written. */
final class CardClear {
    private CardClear() {}

    private static final float[] VALUE = new float[4];
    private static int buffer = -1;

    /** All of this level, of a 3D texture every layer. */
    static void whole(int texture, int level, float value) { rectangles(texture, level, value, null, 0); }

    /** Of this level the rectangles x, z, width and height, four numbers each, counted in {@code unit} texels; null: all of it. */
    static void rectangles(int texture, int level, float value, int[] pieces, int unit) {
        int before = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (buffer < 0) buffer = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, buffer);
        GL32.glFramebufferTexture(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, texture, level);
        if (GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) != GlConst.GL_FRAMEBUFFER_COMPLETE) Incoming.LOG.error("Nuclear light: level {} of texture {} not emptied, a ball's shadows may show land of another place", level, texture);
        GlStateManager._colorMask(true, true, true, true);
        VALUE[0] = value;
        if (pieces == null) {
            GlStateManager._disableScissorTest();
            GL30.glClearBufferfv(GL11.GL_COLOR, 0, VALUE);
        } else {
            GlStateManager._enableScissorTest();
            for (int k = 0; k < pieces.length; k += 4) {
                GlStateManager._scissorBox(pieces[k] * unit, pieces[k + 1] * unit, pieces[k + 2] * unit, pieces[k + 3] * unit);
                GL30.glClearBufferfv(GL11.GL_COLOR, 0, VALUE);
            }
            GlStateManager._disableScissorTest();
        }
        GL32.glFramebufferTexture(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, 0, 0);
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, before);
    }
}
