package ua.zentix.incoming.client.aim;

import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL32C;
import ua.zentix.scene.view.SceneDepth;

import java.nio.ByteBuffer;

/**
 * The sight in the effects layer: the zone ({@link SpreadZone}), and the place under the crosshair as the frame's own distance picture has it, far land of
 * Voxy and Distant Horizons included. The map's heights are not enough there: they are read round the player only, and a ray over them goes through every
 * hill they do not know. One pixel, asked each frame and read when the card has it, some frames later; the frame never waits.
 */
public final class SightPass {
    /** The place seen in a frame; {@code point} null: the sky. */
    record Seen(@Nullable Vec3 point, boolean farLand) {}

    private static final int SLOTS = 3;
    private static final long[] FENCE = new long[SLOTS];
    private static final int[] BUFFER = new int[SLOTS];
    private static final Vec3[] FROM = new Vec3[SLOTS], WAY = new Vec3[SLOTS];
    private static final boolean[] FAR = new boolean[SLOTS];
    private static final Matrix4f RAY = new Matrix4f();
    private static int from, next;
    @Nullable
    private static Seen seen;

    private SightPass() {}

    /** The sight is up: the layer has work even in a quiet world. */
    public static boolean wanted() {
        return Designator.isScoping();
    }

    /** The newest answer of the card; null: none since the sight went up. */
    @Nullable
    static Seen seen() {
        return seen;
    }

    /** @param scene the frame's distance picture, {@code width} by {@code height} */
    public static void draw(RenderLevelStageEvent e, int scene, int width, int height) {
        if (scene < 0) return;
        arrived();
        ask(e, scene, width, height);
        SpreadZone.draw(e, scene);
    }

    /** The sight is down, or the world is left. */
    static void close() {
        for (int i = 0; i < SLOTS; i++) {
            if (FENCE[i] != 0) GL32C.glDeleteSync(FENCE[i]);
            FENCE[i] = 0;
        }
        seen = null;
        SpreadZone.close();
    }

    private static void ask(RenderLevelStageEvent e, int scene, int width, int height) {
        if (FENCE[next] != 0) return;
        int x = width / 2, y = height / 2;
        // the pixel's ray from the camera: a point at the near plane and one farther on, a block along the view's axis from it
        RAY.set(e.getProjectionMatrix()).invert();
        Vector3f near = RAY.transformProject(new Vector3f((x + 0.5f) / width * 2 - 1, (y + 0.5f) / height * 2 - 1, -1)),
                far = RAY.transformProject(new Vector3f((x + 0.5f) / width * 2 - 1, (y + 0.5f) / height * 2 - 1, 1));
        Vector3f way = new Vector3f(far).sub(near).div(near.z - far.z), start = new Vector3f(near).fma(near.z, way);
        RAY.set(e.getModelViewMatrix()).invert();
        RAY.transformPosition(start);
        RAY.transformDirection(way);
        FROM[next] = e.getCamera().getPosition().add(start.x, start.y, start.z);
        WAY[next] = new Vec3(way.x, way.y, way.z);
        FAR[next] = SceneDepth.lod();
        int read = GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING), draw = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
        int pack = GL11C.glGetInteger(GL21C.GL_PIXEL_PACK_BUFFER_BINDING);
        if (from == 0) from = GlStateManager.glGenFramebuffers();
        if (BUFFER[next] == 0) {
            BUFFER[next] = GL15C.glGenBuffers();
            GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, BUFFER[next]);
            GL15C.glBufferData(GL21C.GL_PIXEL_PACK_BUFFER, 4, GL15C.GL_STREAM_READ);
        }
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, from);
        GL30C.glFramebufferTexture2D(GL30C.GL_READ_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, scene, 0);
        GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, BUFFER[next]);
        int[] packing = {GL11C.GL_PACK_ROW_LENGTH, GL11C.GL_PACK_SKIP_ROWS, GL11C.GL_PACK_SKIP_PIXELS}, kept = new int[3];
        for (int i = 0; i < 3; i++) {
            kept[i] = GL11C.glGetInteger(packing[i]);
            GL11C.glPixelStorei(packing[i], 0);
        }
        GL11C.glReadPixels(x, y, 1, 1, GL11C.GL_RED, GL11C.GL_FLOAT, 0);
        for (int i = 0; i < 3; i++) GL11C.glPixelStorei(packing[i], kept[i]);
        FENCE[next] = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        // held here, the picture would outlive a change of the window's size
        GL30C.glFramebufferTexture2D(GL30C.GL_READ_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, 0, 0);
        GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, pack);
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, read);
        GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, draw);
        next = (next + 1) % SLOTS;
    }

    private static void arrived() {
        for (int o = 0; o < SLOTS; o++) {
            int i = (next + o) % SLOTS;
            if (FENCE[i] == 0) continue;
            int is = GL32C.glClientWaitSync(FENCE[i], GL32C.GL_SYNC_FLUSH_COMMANDS_BIT, 0);
            if (is != GL32C.GL_ALREADY_SIGNALED && is != GL32C.GL_CONDITION_SATISFIED) return;
            GL32C.glDeleteSync(FENCE[i]);
            FENCE[i] = 0;
            int pack = GL11C.glGetInteger(GL21C.GL_PIXEL_PACK_BUFFER_BINDING);
            GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, BUFFER[i]);
            ByteBuffer b = GL30C.glMapBufferRange(GL21C.GL_PIXEL_PACK_BUFFER, 0, 4, GL30C.GL_MAP_READ_BIT);
            if (b != null) {
                seen = place(FROM[i], WAY[i], b.getFloat(0), FAR[i]);
                GL15C.glUnmapBuffer(GL21C.GL_PIXEL_PACK_BUFFER);
            }
            GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, pack);
        }
    }

    /** Along {@code way}, a block of the view's axis long, {@code along} blocks from {@code from}; past a million it is the sky ({@code SceneDepth}). */
    static Seen place(Vec3 from, Vec3 way, float along, boolean farLand) {
        return new Seen(along > 0 && along < 1e6f ? from.add(way.scale(along)) : null, farLand);
    }
}
