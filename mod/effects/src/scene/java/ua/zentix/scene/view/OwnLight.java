package ua.zentix.scene.view;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import ua.zentix.matter.Matter;

/**
 * Flames of the frame kept apart as well: smoke is laid later over the finished frame, and only knows by this what of a pixel is a flame, how much of
 * what is behind it lets through and how far it is. Who draws such light among the world ({@code Scene.painted}) draws between {@link #begin} and
 * {@link #end}, with two more colours blended as the first is: the light again, and (cover times metres from the eye, cover, 0, cover). The frame's blending
 * writes no alpha, so the cover is told in green. Their depth stays in the frame's, so that water, glass and particles behind them do not draw over them;
 * smoke goes on to the world behind by {@link SceneDepth#bare}, which knows a flame's depth by the copies of before and after.
 */
public final class OwnLight {
    private static final int[] ALL = {GL30.GL_COLOR_ATTACHMENT0, GL30.GL_COLOR_ATTACHMENT1, GL30.GL_COLOR_ATTACHMENT2};
    private static final float[] NONE = new float[4];
    private static @Nullable TextureTarget after;
    private static int before, frame, light, place, width, height;
    private static boolean drawn;

    private OwnLight() {}

    /** The frame's colour and depth with the two beside them, empty at first. {@code was}: a copy of that depth, kept till the smoke is laid. */
    public static void begin(RenderTarget target, int was) {
        before = was;
        if (light == 0 || width != target.width || height != target.height) {
            width = target.width;
            height = target.height;
            light = texture(light, GL11.GL_RGBA8, GL11.GL_RGBA);
            place = texture(place, GL30.GL_RG16F, GL30.GL_RG);
        }
        if (frame == 0) frame = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, frame);
        // attached anew each time: a target made again may get its old names back
        attach(GL30.GL_COLOR_ATTACHMENT0, target.getColorTextureId());
        attach(GL30.GL_COLOR_ATTACHMENT1, light);
        attach(GL30.GL_COLOR_ATTACHMENT2, place);
        attach(GL30.GL_DEPTH_ATTACHMENT, target.getDepthTextureId());
        GL20.glDrawBuffers(ALL);
        if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
            // some other mod's format: the light is drawn all the same, and smoke takes it for a part of the world
            target.bindWrite(true);
            return;
        }
        RenderSystem.disableScissor();
        RenderSystem.colorMask(true, true, true, true);
        GL30.glClearBufferfv(GL11.GL_COLOR, 1, NONE);
        GL30.glClearBufferfv(GL11.GL_COLOR, 2, NONE);
        RenderSystem.viewport(0, 0, target.width, target.height);
        drawn = true;
    }

    private static void attach(int point, int texture) {
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, point, GL11.GL_TEXTURE_2D, texture, 0);
    }

    private static int texture(int name, int format, int kind) {
        int its = name == 0 ? GL11.glGenTextures() : name, unit = GlStateManager._getActiveTexture();
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        int was = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, its);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, format, width, height, 0, kind, GL11.GL_UNSIGNED_BYTE, 0L);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, was);
        GL13.glActiveTexture(unit);
        return its;
    }

    public static void end(RenderTarget target) {
        if (drawn) {
            after = depthOf(after, target);
        }
        target.bindWrite(true);
    }

    /** A copy of a target's depth into {@code to}, made anew when that does not fit. */
    public static TextureTarget depthOf(@Nullable TextureTarget to, RenderTarget target) {
        if (to == null || to.width != target.width || to.height != target.height || to.isStencilEnabled() != target.isStencilEnabled()) {
            if (to != null) to.destroyBuffers();
            to = new TextureTarget(target.width, target.height, true, Minecraft.ON_OSX);
            // depth is copied only between the same formats
            if (target.isStencilEnabled()) to.enableStencil();
        }
        to.copyDepthFrom(target);
        return to;
    }

    /** The depth right after this frame's flames, if they are kept and of this size; 0: no. */
    static int after(int w, int h) {
        return drawn && after != null && after.width == w && after.height == h ? after.getDepthTextureId() : 0;
    }

    static int before() {
        return before;
    }

    /** What was drawn, once, after {@link SceneDepth#update}: it is of the frame now drawn; null: nothing in it shines. */
    public static @Nullable Matter.Shine take() {
        Matter.Shine its = drawn ? new Matter.Shine(light, place, SceneDepth.bare()) : null;
        drawn = false;
        return its;
    }
}
