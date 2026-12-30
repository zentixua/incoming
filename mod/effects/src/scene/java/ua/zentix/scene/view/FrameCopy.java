package ua.zentix.scene.view;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/** A frame-sized copy of a frame's colour (RGBA8) or depth (any other format: depth is copied only between the same ones): a texture and the framebuffer to copy into. */
final class FrameCopy {
    /** −1: not made yet. */
    int texture = -1, fbo = -1, width, height;
    private int format;

    boolean fits(int internal, int w, int h) {
        return texture >= 0 && internal == format && w == width && h == height;
    }

    /** Makes it of this format and size, the names kept; false: the driver finds the framebuffer incomplete. The texture unit's texture and the framebuffer drawn into are changed. */
    boolean make(int internal, int w, int h) {
        if (texture < 0) texture = GlStateManager._genTexture();
        if (fbo < 0) fbo = GlStateManager.glGenFramebuffers();
        format = internal;
        width = w;
        height = h;
        boolean depth = internal != GL11.GL_RGBA8;
        boolean stencil = internal == GL30.GL_DEPTH24_STENCIL8 || internal == GL30.GL_DEPTH32F_STENCIL8 || internal == GL30.GL_DEPTH_STENCIL;
        int type = !depth ? GL11.GL_UNSIGNED_BYTE : internal == GL30.GL_DEPTH32F_STENCIL8 ? GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV
                : stencil ? GL30.GL_UNSIGNED_INT_24_8 : GL11.GL_FLOAT;
        int pixel = !depth ? GL11.GL_RGBA : stencil ? GL30.GL_DEPTH_STENCIL : GL11.GL_DEPTH_COMPONENT;
        GlStateManager._bindTexture(texture);
        nearest();
        if (depth) GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, 0);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internal, w, h, 0, pixel, type, (ByteBuffer) null);
        int read = GlStateManager._getInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, fbo);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, depth ? GL30.GL_DEPTH_ATTACHMENT : GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
        if (depth) {
            GL11.glDrawBuffer(GL11.GL_NONE);
            GL11.glReadBuffer(GL11.GL_NONE);
        }
        boolean ok = GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) == GlConst.GL_FRAMEBUFFER_COMPLETE;
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        return ok;
    }

    /** The bound texture is read as it is, clamped at its edges. */
    static void nearest() {
        for (int filter : new int[]{GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_TEXTURE_MAG_FILTER}) GlStateManager._texParameter(GL11.GL_TEXTURE_2D, filter, GL11.GL_NEAREST);
        for (int way : new int[]{GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T}) GlStateManager._texParameter(GL11.GL_TEXTURE_2D, way, GlConst.GL_CLAMP_TO_EDGE);
    }

    void close() {
        FxViews.textures(texture);
        FxViews.framebuffers(fbo);
        texture = fbo = -1;
    }
}
