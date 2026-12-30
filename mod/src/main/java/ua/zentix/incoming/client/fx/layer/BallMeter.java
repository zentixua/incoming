package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.lwjgl.opengl.ARBBufferStorage;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL32C;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.nuclear.NukeLight;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * The light meter of a nuclear burst by day: how much of the balls' light the land on the picture gives back, for the frame's one exposure ({@link NukeLight#metered}). {@code fx_nuke} is asked
 * in {@value #W} by {@value #H} places of the frame, at most 25 times a second, and the answer is read some frames later: nothing waits for it, and the card draws {@value #W} times {@value #H} pixels.
 * <p>
 * The picture has the very numbers that are read, one a place, and they go to memory of the card first, then by a copy of its own to memory both sides see, mapped all the time: a reading that
 * has to turn one kind of number into another, or a buffer mapped anew for each, may have the driver bring card and processor together, and then both stand still.
 */
final class BallMeter {
    private BallMeter() {}

    static final int W = 32, H = 18;
    private static final int SLOTS = 3, BYTES = 4 * W * H;
    private static final long[] FENCE = new long[SLOTS];
    private static final int[] BUFFER = new int[SLOTS], OF = new int[SLOTS];
    /** Mapped for good; null where the driver cannot (before GL 4.4). */
    private static final ByteBuffer[] MAP = new ByteBuffer[SLOTS];
    private static final Matrix4f NONE = new Matrix4f().zero();
    private static final float[] SEEN = new float[W * H];
    private static int picture = -1, frame, onCard, next;
    private static boolean broken;

    /** With {@code s} set up to draw the frame in the balls' light: the same program, its answer into the small picture. The caller puts its framebuffer, viewport and blending back. */
    static boolean ask(ShaderInstance s, NukePass.Frame f, int width, int height) {
        arrived();
        if (broken || !NukeLight.meterDue() || FENCE[next] != 0) return false;
        draw(s, f, width, height);
        if (broken) return true;
        FENCE[next] = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0); OF[next] = NukeLight.meterOf(); next = (next + 1) % SLOTS;
        return true;
    }

    /** Before the first flash: its memory, and its program as the card has it for this picture. */
    static void prepare(ShaderInstance s, NukePass.Frame f, int width, int height) { if (!broken && FENCE[next] == 0) draw(s, f, width, height); }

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
        // whole rows without gaps; the game sets the alignment itself and needs the rest at 0
        GlStateManager._pixelStore(GL11C.GL_PACK_ALIGNMENT, 4);
        for (int gap : GAPS) GlStateManager._pixelStore(gap, 0);
        GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, onCard);
        GL11C.glReadPixels(0, 0, W, H, GL11C.GL_RED, GL11C.GL_FLOAT, 0);
        GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, 0);
        GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, onCard); GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, BUFFER[next]);
        GL31C.glCopyBufferSubData(GL31C.GL_COPY_READ_BUFFER, GL31C.GL_COPY_WRITE_BUFFER, 0, 0, BYTES);
        GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, 0); GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, 0);
    }

    private static final int[] GAPS = {GL11C.GL_PACK_ROW_LENGTH, GL11C.GL_PACK_SKIP_ROWS, GL11C.GL_PACK_SKIP_PIXELS};

    private static boolean made() {
        picture = NukePass.texture(GlConst.GL_NEAREST);
        GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL30C.GL_R32F, W, H, 0, GL11C.GL_RED, GL11C.GL_FLOAT, null);
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, frame = GlStateManager.glGenFramebuffers());
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, picture, 0);
        broken = GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) != GlConst.GL_FRAMEBUFFER_COMPLETE;
        if (broken) Incoming.LOG.error("Nuclear light: the light meter's picture not created, the frame's exposure goes by the light at the eye alone");
        GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, onCard = GL15C.glGenBuffers());
        GL15C.glBufferData(GL31C.GL_COPY_WRITE_BUFFER, BYTES, GL15C.GL_STREAM_COPY);
        boolean lasting = GL.getCapabilities().glBufferStorage != 0;
        int way = GL30C.GL_MAP_READ_BIT | ARBBufferStorage.GL_MAP_PERSISTENT_BIT | ARBBufferStorage.GL_MAP_COHERENT_BIT;
        for (int i = 0; i < SLOTS; i++) {
            GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, BUFFER[i] = GL15C.glGenBuffers());
            if (lasting) {
                ARBBufferStorage.glBufferStorage(GL31C.GL_COPY_WRITE_BUFFER, BYTES, way | ARBBufferStorage.GL_CLIENT_STORAGE_BIT);
                MAP[i] = GL30C.glMapBufferRange(GL31C.GL_COPY_WRITE_BUFFER, 0, BYTES, way);
            } else GL15C.glBufferData(GL31C.GL_COPY_WRITE_BUFFER, BYTES, GL15C.GL_STREAM_READ);
        }
        GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, 0);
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
            ByteBuffer b = MAP[i];
            if (b == null) {
                GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, BUFFER[i]);
                b = GL30C.glMapBufferRange(GL31C.GL_COPY_READ_BUFFER, 0, BYTES, GL30C.GL_MAP_READ_BIT);
            }
            if (b != null) {
                b.order(ByteOrder.nativeOrder()).asFloatBuffer().get(SEEN);
                NukeLight.metered(SEEN, OF[i]);
            }
            if (MAP[i] == null) { if (b != null) GL15C.glUnmapBuffer(GL31C.GL_COPY_READ_BUFFER); GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, 0); }
        }
    }
}
