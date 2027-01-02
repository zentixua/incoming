package ua.zentix.scene.light;

import com.mojang.blaze3d.platform.GlStateManager;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import ua.zentix.base.Base;
import ua.zentix.scene.view.Readback;
import ua.zentix.scene.view.ShaderPack;

/**
 * Under a shader pack far smoke fades to the colour of the pack's own air ({@link FarAir}). The pack's finished frame, before anything of ours lies on it, and where the sky is in it are taken small, a few
 * times a second, and arrive some frames later without the frame waiting. {@link WorldLight#sky} then gives the matter that colour for the game's fog; how thick the air is stays ours. Without a pack nothing here runs.
 */
public final class PackAir {
    private PackAir() {}

    /** The switch. */
    public static boolean on = !"false".equals(System.getProperty("zentix.pack_air"));

    private static final int W = 96, H = 54, SLOTS = Readback.SLOTS;
    private static final long APART = 60_000_000;
    private static final FarAir AIR = new FarAir();
    private static final Matrix4f[] RAYS = {new Matrix4f(), new Matrix4f(), new Matrix4f()};
    /** The light, a byte for each part, then the distance. */
    private static final Readback READ = new Readback(8 * W * H);
    private static int from, to, colour, distance;
    private static long looked, read, went, told;
    /** Weak: a look comes only with a frame, and a world left behind would be held until the next one. */
    private static WeakReference<ClientLevel> world = new WeakReference<>(null);
    private static boolean known;
    private static WeakReference<Object> pack = new WeakReference<>(null);
    /** Of each frame that is asked for: the open sky's light. */
    private static final double[] LIGHTS = new double[SLOTS];
    private static final boolean TELL = Boolean.getBoolean("matter.exact");

    private static boolean active() { return on && ShaderPack.on(); }

    /**
     * The player's own view before smoke, light of blasts or anything else of the layer is on it (flames of the libraries are): call after {@code SceneDepth.update}, with the frame's buffer bound.
     *
     * @param scene  the distance along the view's axis (R32F or RG32F): over 1e6 m is sky
     * @param camera to the screen, from the eye
     * @param hidden thick fog (water, lava, blindness) is before the eye: that is no far air
     */
    public static void look(ClientLevel level, int scene, Matrix4f camera, int width, int height, float partial, boolean hidden) {
        if (!active()) { if (known) forget(); return; }
        Object with = ShaderPack.which(); if (level != world.get() || with != pack.get()) { forget(); world = new WeakReference<>(level); known = true; pack = new WeakReference<>(with); }
        READ.arrived((i, b) -> tell(b, RAYS[i], LIGHTS[i], level.getTimeOfDay(partial) * Mth.TWO_PI));
        long now = System.nanoTime(); int slot = READ.slot(); if (scene <= 0 || hidden || now - looked < APART || slot < 0) return;
        looked = now;
        int drawn = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING), was = GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
        boolean cut = GL11C.glIsEnabled(GL11C.GL_SCISSOR_TEST); if (cut) GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
        if (colour == 0) make();
        // the frame's buffer is what is drawn to; one place of it for each, the same for the light and the distance
        small(drawn, colour, width, height); GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, from);
        GL30C.glFramebufferTexture2D(GL30C.GL_READ_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, scene, 0); small(from, distance, width, height);
        GL30C.glFramebufferTexture2D(GL30C.GL_READ_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, 0, 0);      // held here, it would outlive a change of the window's size
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, to);
        READ.ask(() -> {
            GL11C.glReadPixels(0, 0, W, H, GL11C.GL_RED, GL11C.GL_FLOAT, 4L * W * H);
            GL30C.glFramebufferTexture2D(GL30C.GL_READ_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, colour, 0); GL11C.glReadPixels(0, 0, W, H, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, 0);
        });
        new Matrix4f(camera).invert(RAYS[slot]); LIGHTS[slot] = open(level, partial);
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
    }

    private static int sheet(int format, int as, int of) {
        int t = GL11C.glGenTextures(); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, t); GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
        GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, format, W, H, 0, as, of, (ByteBuffer) null); return t;
    }

    private static final float[] LINEAR = new float[256];
    static { for (int i = 0; i < 256; i++) LINEAR[i] = (float) Math.pow(i / 255., 2.2); }

    /** By a place on the way, not at its far end: with a far plane pushed out by an LOD mod that is no number. */
    private static void tell(ByteBuffer b, Matrix4f rays, double light, float sun) {
        long now = System.nanoTime(); double seconds = read == 0 ? 0 : (now - read) / 1e9; read = now;
        Vector3f d = new Vector3f(); AIR.begin(-Mth.sin(sun), Mth.cos(sun), 0);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int at = 4 * (y * W + x); if (!(b.getFloat(4 * W * H + at) > 1e6)) continue;
            rays.transformProject(d.set((x + .5f) / W * 2 - 1, (y + .5f) / H * 2 - 1, 0)).normalize();
            AIR.add(d.x, d.y, d.z, LINEAR[b.get(at) & 255], LINEAR[b.get(at + 1) & 255], LINEAR[b.get(at + 2) & 255]);
        }
        AIR.end(light, seconds);
        if (TELL && now - told > 2_000_000_000L) { told = now; Base.LOG.info("Far air under a shader pack: {}; {} us", AIR.describe(), (System.nanoTime() - now) / 1000); }
    }

    /**
     * The colour a view's matter fades to: under a pack the pack's. {@code haze}, linear, becomes the mean light of the far air.
     *
     * @return what that light is more or less by the way, null: even, and nothing was changed
     */
    static float @Nullable [] into(ClientLevel level, float partial, float[] haze, boolean hidden) {
        if (!active() || hidden) return null;
        double light = open(level, partial); long now = System.nanoTime(); AIR.go(haze, light, (now - went) / 1e9); went = now;
        return AIR.light(light, haze);
    }

    /** Light of the open sky, linear, by the hour and the weather alone: a flash of lightning or a potion lights the game's map and not the pack's horizon. */
    private static double open(ClientLevel level, float partial) { return Math.pow(WorldLight.ambient(level, partial), 2.2); }

    /** The world is left, or another pack is on: what was read and what is on its way from the card is no more. */
    public static void forget() {
        READ.forget(); AIR.reset(); looked = read = went = 0; world.clear(); known = false;
    }
}
