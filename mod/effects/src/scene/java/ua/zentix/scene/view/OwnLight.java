package ua.zentix.scene.view;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * What share of each pixel of the frame is light of its own, a flame's: the smoke's shadow darkens the world, which only gives back
 * the sun's light, and never what shines itself. Who draws such light among the world ({@code Scene.painted}) draws between
 * {@link #begin} and {@link #end}, with the share as a second colour: (share, 0, 0, share), blended as the light is.
 */
public final class OwnLight {
    private static final int[] BOTH = {GL30.GL_COLOR_ATTACHMENT0, GL30.GL_COLOR_ATTACHMENT1};
    private static final float[] NONE = new float[4];
    private static int frame, share, width, height;
    private static boolean drawn;

    private OwnLight() {}

    /** The frame's colour and depth with the share beside them; the share is empty at first. */
    public static void begin(RenderTarget target) {
        int unit = GlStateManager._getActiveTexture();
        if (share == 0 || width != target.width || height != target.height) {
            if (share == 0) share = GL11.glGenTextures();
            width = target.width;
            height = target.height;
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            int was = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, share);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R8, width, height, 0, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, 0L);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, was);
            GL13.glActiveTexture(unit);
        }
        if (frame == 0) frame = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, frame);
        // attached anew each time: a target made again may get its old names back
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, target.getColorTextureId(), 0);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT1, GL11.GL_TEXTURE_2D, share, 0);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, target.getDepthTextureId(), 0);
        GL20.glDrawBuffers(BOTH);
        if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
            // some other mod's format: the light is drawn all the same, and shaded
            target.bindWrite(true);
            return;
        }
        RenderSystem.disableScissor();
        RenderSystem.colorMask(true, true, true, true);
        GL30.glClearBufferfv(GL11.GL_COLOR, 1, NONE);
        RenderSystem.viewport(0, 0, target.width, target.height);
        drawn = true;
    }

    public static void end(RenderTarget target) {
        target.bindWrite(true);
    }

    /** The share, once: it is the frame's now drawn; 0: nothing in it shines. */
    public static int take() {
        int its = drawn ? share : 0;
        drawn = false;
        return its;
    }
}
