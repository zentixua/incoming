package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.nuclear.NukeLight;
import ua.zentix.scene.view.Readback;

/**
 * The light meter of a nuclear burst by day: how much of the balls' light the land on the picture gives back, for the frame's one exposure ({@link NukeLight#metered}). {@code fx_nuke} is asked
 * in {@value #W} by {@value #H} places of the frame, at most 25 times a second, and the answer is read some frames later: nothing waits for it, and the card draws {@value #W} times {@value #H} pixels.
 * <p>
 * The picture has the very numbers that are read, one a place ({@link Readback}).
 */
final class BallMeter {
    private BallMeter() {}

    static final int W = 32, H = 18;
    private static final Readback READ = new Readback(4 * W * H);
    private static final int[] OF = new int[Readback.SLOTS];
    private static final Matrix4f NONE = new Matrix4f().zero();
    private static final float[] SEEN = new float[W * H];
    private static int picture = -1, frame;
    private static boolean broken;

    /** With {@code s} set up to draw the frame in the balls' light: the same program, its answer into the small picture. The caller puts its framebuffer, viewport and blending back. */
    static boolean ask(ShaderInstance s, NukePass.Frame f, int width, int height) {
        READ.arrived((i, b) -> { b.asFloatBuffer().get(SEEN); NukeLight.metered(SEEN, OF[i]); });
        int slot = READ.slot();
        if (broken || !NukeLight.meterDue() || slot < 0) return false;
        draw(s, f, width, height);
        if (broken) return true;
        READ.ask(BallMeter::pixels); OF[slot] = NukeLight.meterOf();
        return true;
    }

    /** Before the first flash: its memory, and its program as the card has it for this picture. */
    static void prepare(ShaderInstance s, NukePass.Frame f, int width, int height) {
        if (broken || READ.slot() < 0) return;
        draw(s, f, width, height);
        if (!broken) READ.rehearse(BallMeter::pixels);
    }

    private static void pixels() { GL11C.glReadPixels(0, 0, W, H, GL11C.GL_RED, GL11C.GL_FLOAT, 0); }

    private static void draw(ShaderInstance s, NukePass.Frame f, int width, int height) {
        if (picture < 0 && !made()) return;
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, frame);
        RenderSystem.viewport(0, 0, W, H); RenderSystem.disableBlend();
        s.safeGetUniform("BallMeter").set((float) width / W, (float) height / H);
        // the dust that lies over the land gives back itself what it takes
        s.safeGetUniform("BallDust").set(NONE);
        NukePass.quad(s, false);
        s.safeGetUniform("BallDust").set(f.ballDust);
        s.safeGetUniform("BallMeter").set(0f, 0f);
    }

    private static boolean made() {
        picture = NukePass.texture(GlConst.GL_NEAREST);
        GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL30C.GL_R32F, W, H, 0, GL11C.GL_RED, GL11C.GL_FLOAT, null);
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, frame = GlStateManager.glGenFramebuffers());
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, picture, 0);
        broken = GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) != GlConst.GL_FRAMEBUFFER_COMPLETE;
        if (broken) Incoming.LOG.error("Nuclear light: the light meter's picture not created, the frame's exposure goes by the light at the eye alone");
        return !broken;
    }
}
