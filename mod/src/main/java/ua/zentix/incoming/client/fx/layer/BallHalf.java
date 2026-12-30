package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import ua.zentix.incoming.Incoming;

/**
 * The nuclear balls' light on the world at half resolution, for {@link NukePass}: {@code fx_nuke_half} works it out for every fourth pixel, {@code fx_nuke_sort} finds which of those answers each pixel may
 * take, and {@code fx_nuke_even} lays them over the frame. What is left, edges and corners, {@code fx_nuke} works out pixel by pixel. Without the programs or their pictures it does so for all.
 */
final class BallHalf {
    private BallHalf() {}

    @Nullable static ShaderInstance light, sort, even;
    private static Targets targets = new Targets();
    private static boolean drawn;

    private static final class Targets {
        /** Light, the game's own light on a white face, the surface; which texels a pixel takes. */
        final int[] picture = {-1, -1, -1, -1}, buffer = {-1, -1};
        int w, h;
        boolean broken;

        /** Leaves a framebuffer of its own bound where it makes them; the caller binds what it needs next. */
        boolean ready(int w, int h) {
            if (picture[0] >= 0 && w == this.w && h == this.h) return !broken;
            this.w = w; this.h = h; broken = false;
            for (int i = 0; i < 4; i++) {
                if (picture[i] < 0) picture[i] = NukePass.texture(i < 2 ? GlConst.GL_LINEAR : GlConst.GL_NEAREST);
                GlStateManager._bindTexture(picture[i]);
                GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, i < 2 ? GL30.GL_RGBA16F : i == 2 ? GL11.GL_RGBA16 : GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, i < 2 ? GL11.GL_FLOAT : GL11.GL_UNSIGNED_BYTE, null);
            }
            for (int k = 0; k < 2; k++) {
                if (buffer[k] < 0) buffer[k] = GlStateManager.glGenFramebuffers();
                GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, buffer[k]);
                for (int i = 0; i < (k == 0 ? 3 : 1); i++)
                    GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0 + i, GlConst.GL_TEXTURE_2D, picture[3 * k + i], 0);
                if (k == 0) GL20.glDrawBuffers(new int[]{GL30.GL_COLOR_ATTACHMENT0, GL30.GL_COLOR_ATTACHMENT1, GL30.GL_COLOR_ATTACHMENT2});
                broken |= GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) != GlConst.GL_FRAMEBUFFER_COMPLETE;
            }
            if (broken) Incoming.LOG.error("Nuclear light: half pictures of the ball's light {}×{} not created, every pixel is worked out for itself", w, h);
            return !broken;
        }

        void close() {
            for (int i = 0; i < 4; i++) { if (picture[i] >= 0) GlStateManager._deleteTexture(picture[i]); picture[i] = -1; }
            for (int i = 0; i < 2; i++) { if (buffer[i] >= 0) GlStateManager._glDeleteFramebuffers(buffer[i]); buffer[i] = -1; }
        }
    }

    /** What a secondary view keeps of its own. */
    static final class ViewState {
        private Targets its = new Targets();

        void swap() { Targets t = targets; targets = its; its = t; }

        void close() { its.close(); }
    }

    static void none() { drawn = false; }

    /** There are half pictures for this frame: {@link #even} and {@code fx_nuke} share its pixels. */
    static boolean drawn() { return drawn; }

    /**
     * The light and what takes it, for a frame of {@code w} by {@code h}. {@code light} has its numbers and textures already ({@link NukePass}), {@code scene} is the world's distance.
     * The caller puts its framebuffer and viewport back.
     */
    static boolean draw(int scene, int w, int h) {
        drawn = false;
        if (!ready() || !targets.ready((w + 1) / 2, (h + 1) / 2)) return false;
        RenderSystem.disableBlend();
        RenderSystem.viewport(0, 0, targets.w, targets.h);
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, targets.buffer[0]);
        CardNames.open("light at half");
        NukePass.quad(light, false);
        CardNames.close();
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, targets.buffer[1]);
        RenderSystem.setShaderTexture(1, scene); RenderSystem.setShaderTexture(2, targets.picture[2]);
        CardNames.open("sort");
        NukePass.quad(sort, false);
        CardNames.close();
        return drawn = true;
    }

    /** Whether the light is taken from the half picture at all. */
    static boolean ready() { return light != null && sort != null && even != null && BallTimes.way != BallTimes.Way.EVERY_PIXEL; }

    /** The half pictures to {@link #even}. */
    static void bind() { RenderSystem.setShaderTexture(5, targets.picture[0]); RenderSystem.setShaderTexture(2, targets.picture[1]); RenderSystem.setShaderTexture(7, targets.picture[3]); }

    /** Which pixels are left to {@code fx_nuke}. */
    static void rest(ShaderInstance s, int none) { RenderSystem.setShaderTexture(7, drawn ? targets.picture[3] : none); s.safeGetUniform("BallEven").set(drawn ? 1f : 0f); }
}
