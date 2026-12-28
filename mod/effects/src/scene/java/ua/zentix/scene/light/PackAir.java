package ua.zentix.scene.light;

import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.ByteBuffer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL32C;
import ua.zentix.base.Base;
import ua.zentix.base.api.Sea;
import ua.zentix.scene.view.ShaderPack;

/**
 * Trial: under a shader pack far smoke sinks into the pack's own air ({@link FarAir}). The pack's finished frame, before anything of ours lies on it, and the distance behind it are taken small, a few
 * times a second, and arrive some frames later without the frame waiting. {@link WorldLight#sky} then gives the matter that air for our own. Without a pack nothing here runs.
 */
public final class PackAir {
    private PackAir() {}

    /** The switch. */
    public static boolean on = !"false".equals(System.getProperty("zentix.pack_air"));

    private static final int W = 96, H = 54, SLOTS = 3;
    private static final long APART = 60_000_000;
    private static final FarAir AIR = new FarAir();
    private static final Matrix4f[] RAYS = {new Matrix4f(), new Matrix4f(), new Matrix4f()};
    private static final long[] FENCE = new long[SLOTS];
    private static final int[] BUFFER = new int[SLOTS];
    private static int from, to, colour, distance, next;
    private static long looked, read, went, told;
    private static @Nullable ClientLevel world;
    /** Of each frame that is asked for: our own air at its eye, and the open sky's light. */
    private static float[][] owns;
    private static double[] lights;
    private static final boolean TELL = Boolean.getBoolean("matter.exact");

    private static boolean active() { return on && ShaderPack.on(); }

    /**
     * The player's own view before smoke, light of blasts or anything else of the layer is on it (flames of the libraries are): call after {@code SceneDepth.update}, with the frame's buffer bound.
     *
     * @param scene  the distance along the view's axis (R32F or RG32F)
     * @param camera to the screen, from the eye
     * @param hidden thick fog (water, lava, blindness) is before the eye: that is no far air
     */
    public static void look(ClientLevel level, int scene, Vec3 eye, Matrix4f camera, int width, int height, float partial, boolean hidden) {
        if (level != world) { forget(); world = level; }
        if (!active()) { if (looked != 0) forget(); return; }
        if (owns == null) { owns = new float[SLOTS][]; lights = new double[SLOTS]; forget(); }
        arrived(level, partial);
        long now = System.nanoTime(); if (scene <= 0 || hidden || now - looked < APART || FENCE[next] != 0) return;
        looked = now;
        int drawn = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING), was = GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING), bound = GL11C.glGetInteger(GL21C.GL_PIXEL_PACK_BUFFER_BINDING);
        int[] pack = {GL11C.GL_PACK_ALIGNMENT, GL11C.GL_PACK_ROW_LENGTH, GL11C.GL_PACK_SKIP_ROWS, GL11C.GL_PACK_SKIP_PIXELS}, kept = new int[4];
        for (int i = 0; i < 4; i++) { kept[i] = GL11C.glGetInteger(pack[i]); GL11C.glPixelStorei(pack[i], i == 0 ? 4 : 0); }
        boolean cut = GL11C.glIsEnabled(GL11C.GL_SCISSOR_TEST); if (cut) GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
        if (colour == 0) make();
        // the frame's buffer is what is drawn to; one place of it for each, the same for the light and the distance
        small(drawn, colour, width, height); GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, from);
        GL30C.glFramebufferTexture2D(GL30C.GL_READ_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, scene, 0); small(from, distance, width, height);
        GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, BUFFER[next]); GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, to);
        GL11C.glReadPixels(0, 0, W, H, GL11C.GL_RED, GL11C.GL_FLOAT, 4L * W * H);
        GL30C.glFramebufferTexture2D(GL30C.GL_READ_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, colour, 0); GL11C.glReadPixels(0, 0, W, H, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, 0);
        FENCE[next] = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0); new Matrix4f(camera).invert(RAYS[next]); owns[next] = WorldLight.air(level, eye, partial); lights[next] = open(level, partial); next = (next + 1) % SLOTS;
        GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, bound); for (int i = 0; i < 4; i++) GL11C.glPixelStorei(pack[i], kept[i]);
        if (cut) GL11C.glEnable(GL11C.GL_SCISSOR_TEST);
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, was); GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, drawn);
    }

    private static void small(int source, int into, int width, int height) {
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, source); GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, to);
        GL30C.glFramebufferTexture2D(GL30C.GL_DRAW_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, into, 0);
        GL30C.glBlitFramebuffer(0, 0, width, height, 0, 0, W, H, GL11C.GL_COLOR_BUFFER_BIT, GL11C.GL_NEAREST);
    }

    private static void make() {
        from = GlStateManager.glGenFramebuffers(); to = GlStateManager.glGenFramebuffers(); int unit = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
        colour = sheet(GL11C.GL_RGBA8, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE); distance = sheet(GL30C.GL_R32F, GL11C.GL_RED, GL11C.GL_FLOAT); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, unit);
        for (int i = 0; i < SLOTS; i++) {
            BUFFER[i] = GL15C.glGenBuffers(); GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, BUFFER[i]); GL15C.glBufferData(GL21C.GL_PIXEL_PACK_BUFFER, 8L * W * H, GL15C.GL_STREAM_READ);
        }
    }

    private static int sheet(int format, int as, int of) {
        int t = GL11C.glGenTextures(); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, t); GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
        GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, format, W, H, 0, as, of, (ByteBuffer) null); return t;
    }

    private static final float[] LINEAR = new float[256];
    static { for (int i = 0; i < 256; i++) LINEAR[i] = (float) Math.pow(i / 255., 2.2); }

    /** Reads the frames the card has finished; it is never waited for. */
    private static void arrived(ClientLevel level, float partial) {
        for (int o = 0; o < SLOTS; o++) {
            int i = (next + o) % SLOTS; if (FENCE[i] == 0) continue;
            int is = GL32C.glClientWaitSync(FENCE[i], 0, 0); if (is != GL32C.GL_ALREADY_SIGNALED && is != GL32C.GL_CONDITION_SATISFIED) return;
            GL32C.glDeleteSync(FENCE[i]); FENCE[i] = 0; int bound = GL11C.glGetInteger(GL21C.GL_PIXEL_PACK_BUFFER_BINDING);
            GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, BUFFER[i]); ByteBuffer b = GL30C.glMapBufferRange(GL21C.GL_PIXEL_PACK_BUFFER, 0, 8L * W * H, GL30C.GL_MAP_READ_BIT);
            if (b != null) { tell(b, RAYS[i], owns[i], lights[i], level.getTimeOfDay(partial) * Mth.TWO_PI); GL15C.glUnmapBuffer(GL21C.GL_PIXEL_PACK_BUFFER); }
            GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, bound);
        }
    }

    private static void tell(ByteBuffer b, Matrix4f rays, float[] own, double light, float sun) {
        long now = System.nanoTime(); double seconds = read == 0 ? 0 : (now - read) / 1e9; read = now;
        Vector3f d = new Vector3f(), axis = rays.transformProject(new Vector3f(0, 0, 1)).normalize(); AIR.begin(-Mth.sin(sun), Mth.cos(sun), 0);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int at = 4 * (y * W + x); float along = b.getFloat(4 * W * H + at);
            rays.transformProject(d.set((x + .5f) / W * 2 - 1, (y + .5f) / H * 2 - 1, 1)).normalize(); double far = along / Math.max(d.dot(axis), .05);
            AIR.add(d.x, d.y, d.z, far, LINEAR[b.get(at) & 255], LINEAR[b.get(at + 1) & 255], LINEAR[b.get(at + 2) & 255], far > 1e6 ? 0 : far * (own[0] * Sight.along(d.y * far * own[3]) + own[1] + own[2]));
        }
        AIR.end(light, seconds);
        if (TELL && now - told > 2_000_000_000L) { told = now; Base.LOG.info("Far air under a shader pack: {}; {} us", AIR.describe(), (System.nanoTime() - now) / 1000); }
    }

    /**
     * The air a view's matter stands in: under a pack the pack's. {@code haze}, linear, becomes the mean light of the far air, {@code air} ({@code Surroundings.Sky.air}) as thick as it is.
     *
     * @return what that light is more or less by the way, null: even, and nothing was changed
     */
    static float @Nullable [] into(ClientLevel level, Vec3 eye, float partial, float[] haze, float[] air, boolean hidden) {
        if (!active() || hidden) return null;
        double light = open(level, partial); long now = System.nanoTime(); AIR.go(haze, light, (now - went) / 1e9); went = now;
        float[] by = AIR.light(light, haze); thicken(air, AIR.thick(), eye.y - Sea.of(level));
        return by;
    }

    /** Height over which the air a pack has more than ours thins out, m (est.): the picture tells of the air over the land alone. Spread as high as ours, it left of a cap 2 km up one flat patch of sky. */
    static final double LOW = 200;

    /**
     * Makes our air {@code times} as thick on the way from the eye, {@code up} m over the land, down to it: so it was read. What is added lies low, so the haze, which has one height, gets that of
     * the two together; and as {@code air} tells of the air at the eye, which may be over most of it, its strength there follows from that way.
     */
    static void thicken(float[] air, double times, double up) {
        double h = Math.max(up, 0), haze = air[0] * Sight.along(-h * air[3]), more = (times - 1) * (haze + air[1] + air[2]);
        if (more <= 0) { for (int i = 0; i < 3; i++) air[i] *= (float) times; return; }
        double height = (haze / air[3] + more * LOW) / (haze + more); air[0] = (float) ((haze + more) / Sight.along(-h / height)); air[3] = (float) (1 / height);
    }

    /** Light of the open sky, linear, by the hour and the weather alone: a flash of lightning or a potion lights the game's map and not the pack's horizon. */
    private static double open(ClientLevel level, float partial) { return Math.pow(WorldLight.ambient(level, partial), 2.2); }

    /** What is on its way from the card is of another world or pack. */
    private static void forget() {
        for (int i = 0; i < SLOTS; i++) if (FENCE[i] != 0) { GL32C.glDeleteSync(FENCE[i]); FENCE[i] = 0; }
        AIR.reset(); looked = read = went = 0;
    }
}
