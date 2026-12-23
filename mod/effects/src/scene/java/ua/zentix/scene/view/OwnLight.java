package ua.zentix.scene.view;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL44;
import ua.zentix.matter.Matter;

/**
 * Flames of the frame kept apart as well: smoke is laid later over the finished frame, and only knows by this what of a pixel is a flame, how much of
 * what is behind it lets through and how far it is. Two layers a pixel: a flame before the smoke of another one behind it. Who draws such light among the
 * world ({@code Scene.painted}) draws between {@link #begin} and {@link #end}, and its shader puts what it drew into the images 0 to 2 (draw.fsh), with
 * {@link #next} before what may lie over it. Its depth stays in the frame's, so that water, glass and particles behind do not draw over it; smoke goes on
 * to the world behind by {@link SceneDepth#bare}, which knows a flame's depth by the copies of before and after.
 */
public final class OwnLight {
    private static @Nullable TextureTarget after;
    private static int before, nearer, further, place, width, height;
    private static boolean drawn;

    private OwnLight() {}

    /** Empty layers for the frame. {@code was}: a copy of its depth, kept till the smoke is laid. OpenGL 4.4. */
    public static void begin(RenderTarget target, int was) {
        before = was;
        if (nearer == 0 || width != target.width || height != target.height) {
            width = target.width;
            height = target.height;
            nearer = texture(nearer, GL11.GL_RGBA8);
            further = texture(further, GL11.GL_RGBA8);
            place = texture(place, GL30.GL_RGBA16F);
        }
        int[] all = {nearer, further, place};
        for (int i = 0; i < 3; i++) {
            GL44.glClearTexImage(all[i], 0, GL11.GL_RGBA, GL11.GL_FLOAT, (float[]) null);
            GL42.glBindImageTexture(i, all[i], 0, false, 0, GL15.GL_READ_WRITE, i < 2 ? GL11.GL_RGBA8 : GL30.GL_RGBA16F);
        }
        target.bindWrite(true);
        drawn = true;
    }

    /** What is drawn from here on sees what was drawn. */
    public static void next() {
        GL42.glMemoryBarrier(GL42.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT);
    }

    private static int texture(int name, int format) {
        if (name != 0) GlStateManager._deleteTexture(name);
        int its = GlStateManager._genTexture();
        GlStateManager._bindTexture(its);
        GL42.glTexStorage2D(GL11.GL_TEXTURE_2D, 1, format, width, height);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GlStateManager._bindTexture(0);
        return its;
    }

    public static void end(RenderTarget target) {
        GL42.glMemoryBarrier(GL42.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT | GL42.GL_TEXTURE_FETCH_BARRIER_BIT);
        for (int i = 0; i < 3; i++) GL42.glBindImageTexture(i, 0, 0, false, 0, GL15.GL_READ_ONLY, GL11.GL_RGBA8);
        after = depthOf(after, target);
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
        Matter.Shine its = drawn ? new Matter.Shine(nearer, further, place, SceneDepth.bare()) : null;
        drawn = false;
        return its;
    }
}
