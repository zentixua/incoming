package ua.zentix.incoming.client.aim;

import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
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
    /**
     * The places seen in a frame, null for the sky: {@code surface} the nearest, water or glass; {@code land} behind what is seen through.
     *
     * @param farLand a mod drew land past the loaded chunks
     */
    record Seen(@Nullable Vec3 land, @Nullable Vec3 surface, boolean farLand) {}

    /** A pixel's ray: {@code way} is a block of the view's axis long. */
    record Ray(Vec3 from, Vec3 way) {
        /** The place {@code along} blocks of the view's axis away; past a million it is the sky ({@code SceneDepth}). */
        @Nullable
        Vec3 at(float along) {
            return along > 0 && along < 1e6f ? from.add(way.scale(along)) : null;
        }
    }

    private static final int SLOTS = 3;
    private static final long[] FENCE = new long[SLOTS];
    private static final int[] BUFFER = new int[SLOTS];
    private static final Ray[] RAY = new Ray[SLOTS];
    private static final boolean[] FAR = new boolean[SLOTS];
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

    /** Before the first strike and the first raised sight ({@code FxLayer}'s warm-up). */
    public static void rehearse(RenderLevelStageEvent e, int scene) {
        SpreadZone.rehearse(e, scene);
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
        RAY[next] = ray(e.getProjectionMatrix(), e.getModelViewMatrix(), e.getCamera().getPosition(), (x + 0.5f) / width * 2 - 1, (y + 0.5f) / height * 2 - 1);
        FAR[next] = SceneDepth.lod();
        int read = GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING), draw = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
        int pack = GL11C.glGetInteger(GL21C.GL_PIXEL_PACK_BUFFER_BINDING);
        if (from == 0) from = GlStateManager.glGenFramebuffers();
        if (BUFFER[next] == 0) {
            BUFFER[next] = GL15C.glGenBuffers();
            GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, BUFFER[next]);
            GL15C.glBufferData(GL21C.GL_PIXEL_PACK_BUFFER, 8, GL15C.GL_STREAM_READ);
        }
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, from);
        GL30C.glFramebufferTexture2D(GL30C.GL_READ_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, scene, 0);
        GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, BUFFER[next]);
        int[] packing = {GL11C.GL_PACK_ROW_LENGTH, GL11C.GL_PACK_SKIP_ROWS, GL11C.GL_PACK_SKIP_PIXELS}, kept = new int[3];
        for (int i = 0; i < 3; i++) {
            kept[i] = GL11C.glGetInteger(packing[i]);
            GL11C.glPixelStorei(packing[i], 0);
        }
        GL11C.glReadPixels(x, y, 1, 1, GL30C.GL_RG, GL11C.GL_FLOAT, 0);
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
            ByteBuffer b = GL30C.glMapBufferRange(GL21C.GL_PIXEL_PACK_BUFFER, 0, 8, GL30C.GL_MAP_READ_BIT);
            if (b != null) {
                seen = new Seen(RAY[i].at(b.getFloat(0)), RAY[i].at(b.getFloat(4)), FAR[i]);
                GL15C.glUnmapBuffer(GL21C.GL_PIXEL_PACK_BUFFER);
            }
            GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, pack);
        }
    }

    /** The ray of the place ({@code x}, {@code y}) of the screen, -1..1, by the frame's matrices. */
    static Ray ray(Matrix4fc projection, Matrix4fc view, Vec3 camera, float x, float y) {
        Matrix4f m = new Matrix4f(projection).invert();
        Vector3f near = m.transformProject(new Vector3f(x, y, -1)), far = m.transformProject(new Vector3f(x, y, 1));
        Vector3f way = new Vector3f(far).sub(near).div(near.z - far.z), start = new Vector3f(way).mul(near.z).add(near);
        m.set(view).invert();
        m.transformPosition(start);
        m.transformDirection(way);
        return new Ray(camera.add(start.x, start.y, start.z), new Vec3(way.x, way.y, way.z));
    }
}
