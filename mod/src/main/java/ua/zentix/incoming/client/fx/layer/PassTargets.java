package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Pictures a pass of the layer draws into and reads: one way to make them, for all passes. */
final class PassTargets {
    private PassTargets() {}

    /** Texture {@code id} (below zero: a new one) as an empty w×h picture of format {@code internal}, read by {@code filter} up to its edge; its name. It stays bound. */
    static int texture(int id, int internal, int w, int h, int filter) {
        if (id < 0) id = GlStateManager._genTexture();
        GlStateManager._bindTexture(id);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, filter);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, filter);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
        GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, internal, w, h, 0, GL11.GL_RGBA, GL11.GL_FLOAT, null);
        return id;
    }

    /** Framebuffer {@code fbo} draws into these textures, one an output; it stays bound for drawing. False: the card refuses it. */
    static boolean attach(int fbo, int... textures) {
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fbo);
        int[] outputs = new int[textures.length];
        for (int i = 0; i < textures.length; i++) {
            outputs[i] = GL30.GL_COLOR_ATTACHMENT0 + i;
            GlStateManager._glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, outputs[i], GlConst.GL_TEXTURE_2D, textures[i], 0);
        }
        if (textures.length > 1) GL20.glDrawBuffers(outputs);
        return GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE;
    }
}
