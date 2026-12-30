package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL32C;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.nuclear.NukeLight;

import java.nio.ByteBuffer;

/**
 * The light meter of a nuclear burst by day: how much of the balls' light the land on the picture gives back, for the frame's one exposure ({@link NukeLight#metered}). {@code fx_nuke} is asked
 * in {@value #W} by {@value #H} places of the frame, a few times a second, and the answer is read some frames later: nothing waits for it, and the card draws {@value #W} times {@value #H} pixels.
 */
final class BallMeter {
    private BallMeter() {}

    static final int W = 32, H = 18;
    private static final int SLOTS = 3;
    /** Between two questions, ns: the exposure itself goes at {@code NukeExposure.ADAPT_S}. */
    private static final long APART = 40_000_000;
    private static final long[] FENCE = new long[SLOTS];
    private static final int[] BUFFER = new int[SLOTS], OF = new int[SLOTS];
    private static final Matrix4f NONE = new Matrix4f().zero();
    private static final float[] SEEN = new float[W * H];
    private static int picture = -1, frame, next;
    private static long asked;
    private static boolean broken;

    /** With {@code s} set up to draw the frame in the balls' light: the same program, its answer into the small picture. The caller's framebuffer, viewport and blending are put back. */
    static void ask(ShaderInstance s, NukePass.Frame f, int width, int height) {
        arrived();
        long now = System.nanoTime();
        if (broken || now - asked < APART || FENCE[next] != 0) return;
        asked = now;
        int drawn = GlStateManager._getInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING), read = GlStateManager._getInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING), bound = GL11C.glGetInteger(GL21C.GL_PIXEL_PACK_BUFFER_BINDING);
        int[] at = new int[4];
        GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, at);
        if (picture < 0 && !made()) { GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, drawn); GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, read); return; }
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, frame);
        RenderSystem.viewport(0, 0, W, H); RenderSystem.disableBlend();
        s.safeGetUniform("BallMeter").set((float) width / W, (float) height / H);
        // the dust that lies over the land gives back itself what it takes
        s.safeGetUniform("BallDust").set(NONE);
        NukePass.quad(s, false);
        s.safeGetUniform("BallDust").set(f.ballDust);
        s.safeGetUniform("BallMeter").set(0f, 0f);
        int[] packing = {GL11C.GL_PACK_ALIGNMENT, GL11C.GL_PACK_ROW_LENGTH, GL11C.GL_PACK_SKIP_ROWS, GL11C.GL_PACK_SKIP_PIXELS}, kept = new int[4];
        for (int i = 0; i < 4; i++) { kept[i] = GL11C.glGetInteger(packing[i]); GL11C.glPixelStorei(packing[i], i == 0 ? 4 : 0); }
        GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, BUFFER[next]);
        GL11C.glReadPixels(0, 0, W, H, GL11C.GL_RED, GL11C.GL_FLOAT, 0);
        FENCE[next] = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0); OF[next] = NukeLight.meterOf(); next = (next + 1) % SLOTS;
        GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, bound);
        for (int i = 0; i < 4; i++) GL11C.glPixelStorei(packing[i], kept[i]);
        GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, drawn); GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, read);
        RenderSystem.viewport(at[0], at[1], at[2], at[3]); RenderSystem.enableBlend();
    }

    /** Leaves its framebuffer bound; the caller binds what it needs next. */
    private static boolean made() {
        picture = NukePass.texture(GlConst.GL_NEAREST);
        GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL30C.GL_RGBA16F, W, H, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, null);
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, frame = GlStateManager.glGenFramebuffers());
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, picture, 0);
        broken = GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) != GlConst.GL_FRAMEBUFFER_COMPLETE;
        if (broken) Incoming.LOG.error("Nuclear light: the light meter's picture not created, the frame's exposure goes by the light at the eye alone");
        int bound = GL11C.glGetInteger(GL21C.GL_PIXEL_PACK_BUFFER_BINDING);
        for (int i = 0; i < SLOTS; i++) {
            GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, BUFFER[i] = GL15C.glGenBuffers());
            GL15C.glBufferData(GL21C.GL_PIXEL_PACK_BUFFER, 4L * W * H, GL15C.GL_STREAM_READ);
        }
        GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, bound);
        return !broken;
    }

    /** What the card has finished; it is never waited for. */
    private static void arrived() {
        for (int o = 0; o < SLOTS; o++) {
            int i = (next + o) % SLOTS;
            if (FENCE[i] == 0) continue;
            int is = GL32C.glClientWaitSync(FENCE[i], 0, 0);
            if (is != GL32C.GL_ALREADY_SIGNALED && is != GL32C.GL_CONDITION_SATISFIED) return;
            GL32C.glDeleteSync(FENCE[i]); FENCE[i] = 0;
            int bound = GL11C.glGetInteger(GL21C.GL_PIXEL_PACK_BUFFER_BINDING);
            GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, BUFFER[i]);
            ByteBuffer b = GL30C.glMapBufferRange(GL21C.GL_PIXEL_PACK_BUFFER, 0, 4L * W * H, GL30C.GL_MAP_READ_BIT);
            if (b != null) {
                b.asFloatBuffer().get(SEEN);
                GL15C.glUnmapBuffer(GL21C.GL_PIXEL_PACK_BUFFER);
                NukeLight.metered(SEEN, OF[i]);
            }
            GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, bound);
        }
    }
}
