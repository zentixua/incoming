package ua.zentix.scene.view;

import org.joml.Matrix4f;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;

/**
 * Drawing beyond Minecraft's far plane, among the terrain a distant rendering mod drew there. Minecraft's depth has no room for it: Voxy pins all of its far terrain one step
 * before the far plane, so what is clamped to the plane loses to every hill behind it and has no order of its own. Here the picture's colours are drawn with the depth and the
 * projection of that mod, where its stencil says Minecraft drew nothing. Before entities: they know nothing of that depth and must come over it. Render thread.
 */
public final class LodTarget {
    private static int target;
    private static int was;
    private static final LodDepth.View VIEW = new LodDepth.View();

    private LodTarget() {}

    /** The projection to draw with, or {@code null}: no such terrain in this view, or no known way to draw among it. */
    public static @Nullable Matrix4f projection() {
        // only Voxy marks the world's pixels, and only its usual depth is known here
        return !FxViews.secondary() && LodDepth.current(VIEW) && VIEW.world == 0 && VIEW.empty == 1 && VIEW.negativeOneToOne ? VIEW.projection : null;
    }

    /** After {@link #projection}: the colours of the framebuffer now bound, that depth. False: nothing is changed. */
    public static boolean bind() {
        was = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
        if (was == 0) return false;
        int most = Math.min(8, GL11C.glGetInteger(GL20C.GL_MAX_DRAW_BUFFERS));
        int[] draws = new int[most], colours = new int[8], levels = new int[8];
        for (int i = 0; i < most; i++) draws[i] = GL11C.glGetInteger(GL20C.GL_DRAW_BUFFER0 + i);
        for (int i = 0; i < 8; i++) {
            int at = GL30C.GL_COLOR_ATTACHMENT0 + i;
            if (GL30C.glGetFramebufferAttachmentParameteri(GL30C.GL_DRAW_FRAMEBUFFER, at, GL30C.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE) != GL11C.GL_TEXTURE) continue;
            colours[i] = GL30C.glGetFramebufferAttachmentParameteri(GL30C.GL_DRAW_FRAMEBUFFER, at, GL30C.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
            levels[i] = GL30C.glGetFramebufferAttachmentParameteri(GL30C.GL_DRAW_FRAMEBUFFER, at, GL30C.GL_FRAMEBUFFER_ATTACHMENT_TEXTURE_LEVEL);
        }
        if (target == 0) target = GL30C.glGenFramebuffers();
        GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, target);
        for (int i = 0; i < 8; i++) GL30C.glFramebufferTexture2D(GL30C.GL_DRAW_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0 + i, GL11C.GL_TEXTURE_2D, colours[i], levels[i]);
        GL30C.glFramebufferTexture2D(GL30C.GL_DRAW_FRAMEBUFFER, GL30C.GL_DEPTH_STENCIL_ATTACHMENT, GL11C.GL_TEXTURE_2D, VIEW.texture, 0);
        GL20C.glDrawBuffers(draws);
        if (GL30C.glCheckFramebufferStatus(GL30C.GL_DRAW_FRAMEBUFFER) != GL30C.GL_FRAMEBUFFER_COMPLETE) {
            GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, was);
            return false;
        }
        GL11C.glEnable(GL11C.GL_STENCIL_TEST);
        GL11C.glStencilFunc(GL11C.GL_EQUAL, 1, 255);
        GL11C.glStencilOp(GL11C.GL_KEEP, GL11C.GL_KEEP, GL11C.GL_KEEP);
        return true;
    }

    public static void unbind() {
        GL11C.glDisable(GL11C.GL_STENCIL_TEST);
        GL11C.glStencilFunc(GL11C.GL_ALWAYS, 0, 255);
        // a texture held here is not freed with its owner
        for (int i = 0; i < 8; i++) GL30C.glFramebufferTexture2D(GL30C.GL_DRAW_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0 + i, GL11C.GL_TEXTURE_2D, 0, 0);
        GL30C.glFramebufferTexture2D(GL30C.GL_DRAW_FRAMEBUFFER, GL30C.GL_DEPTH_STENCIL_ATTACHMENT, GL11C.GL_TEXTURE_2D, 0, 0);
        GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, was);
    }
}
