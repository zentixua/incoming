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
import ua.zentix.base.api.Sea;
import ua.zentix.matter.Checks;
import ua.zentix.matter.Surroundings;
import ua.zentix.scene.view.Readback;
import ua.zentix.scene.view.ShaderPack;

/**
 * Under a shader pack far smoke stands in the pack's own air: its colour, its height and a part of its thickness ({@link FarAir}). The pack's finished frame, before anything of ours lies on it, and where the sky is in it are taken small, a few
 * times a second, and arrive some frames later without the frame waiting. {@link WorldLight#sky} then gives the matter that air. Without a pack nothing here runs.
 */
public final class PackAir {
    private PackAir() {}

    /** Off: the game's fog colour, to compare (the sandbox's {@code diag packair=0}). */
    public static boolean on = true;
    /** Whether white matter is shown by the pack's white; false: by ours, to compare. */
    public static boolean whites = true;

    /**
     * presentation: how much of the thickness the land tells far smoke takes. By all of it smoke at 3 km under Photon is almost gone, as the land there is; by this about half of its contrast is left, and at 6 km about a third. Colour and
     * height of that air are as read.
     */
    private static final double PART = .35;

    private static final int W = 96, H = 54, SLOTS = Readback.SLOTS;
    private static final long APART = 60_000_000;
    private static final FarAir AIR = new FarAir();
    private static final PackWhite WHITE = new PackWhite();
    private static final Matrix4f[] RAYS = {new Matrix4f(), new Matrix4f(), new Matrix4f()};
    /** The light, a byte for each part, then the distance. */
    private static final Readback READ = new Readback(8 * W * H);
    private static int from, to, colour, distance;
    private static long looked, read, went, told;
    /** Weak: a look comes only with a frame, and a world left behind would be held until the next one. */
    private static WeakReference<ClientLevel> world = new WeakReference<>(null);
    private static boolean known;
    /** The player's eye is in water, in lava or blind: nothing far is seen by the pack's air. */
    private static boolean under;
    private static WeakReference<Object> pack = new WeakReference<>(null);
    /** Of each frame that is asked for: the open sky's light. */
    private static final double[] LIGHTS = new double[SLOTS];
    /** And how high the eye is, and the sea, and the frame's size. */
    private static final double[] UPS = new double[SLOTS], SEAS = new double[SLOTS];
    private static final int[] WIDE = new int[SLOTS], TALL = new int[SLOTS];
    private static final boolean TELL = Checks.exact;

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
        under = hidden; Object with = ShaderPack.which(); if (level != world.get() || with != pack.get()) { forget(); world = new WeakReference<>(level); known = true; pack = new WeakReference<>(with); }
        READ.arrived((i, b) -> tell(b, RAYS[i], LIGHTS[i], level.getTimeOfDay(partial) * Mth.TWO_PI, UPS[i], SEAS[i], WIDE[i], TALL[i]));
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
        new Matrix4f(camera).invert(RAYS[slot]); LIGHTS[slot] = open(level, partial); UPS[slot] = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y; SEAS[slot] = Sea.of(level); WIDE[slot] = width; TALL[slot] = height;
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

    /** Where on the screen, -1 to 1, the one pixel lies that stands for place {@code i} of {@code n}: half a pixel is a metre of height 3 km away, and water is told from land by less. */
    private static float taken(int i, int n, int pixels) { return ((int) ((i + .5f) * pixels / n) + .5f) / pixels * 2 - 1; }

    private static void tell(ByteBuffer b, Matrix4f rays, double light, float sun, double up, double sea, int width, int height) {
        long now = System.nanoTime(); double seconds = read == 0 ? 0 : (now - read) / 1e9; read = now;
        Vector3f d = new Vector3f(), ahead = FarAir.way(rays, 0, 0, new Vector3f()); AIR.begin(-Mth.sin(sun), Mth.cos(sun), 0, up, sea); WHITE.begin(-Mth.sin(sun), Mth.cos(sun), 0);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int at = 4 * (y * W + x); float off = b.getFloat(4 * W * H + at); FarAir.way(rays, taken(x, W, width), taken(y, H, height), d);
            if (!(off > 1e6)) { if (off > 0) AIR.land(d.x, d.y, d.z, off / Math.max(d.dot(ahead), .05), LINEAR[b.get(at) & 255], LINEAR[b.get(at + 1) & 255], LINEAR[b.get(at + 2) & 255], light); continue; }
            float red = LINEAR[b.get(at) & 255], green = LINEAR[b.get(at + 1) & 255], blue = LINEAR[b.get(at + 2) & 255]; AIR.add(d.x, d.y, d.z, red, green, blue); WHITE.add(d.x, d.y, d.z, red, green, blue);
        }
        AIR.end(light, seconds); WHITE.end(light, seconds); AIR.landed(seconds);
        if (TELL && now - told > 2_000_000_000L) { told = now; int none = 0; for (int y = 0; y < H; y += 9) for (int x = 0; x < W; x += 8) if (!rays.transformProject(d.set((x + .5f) / W * 2 - 1, (y + .5f) / H * 2 - 1, 1)).isFinite()) none++;
            Base.LOG.info("Far air under a shader pack: {}; white shows {}; {} of 72 ways are no number at the far plane; {} us", AIR.describe(), java.util.Arrays.toString(shown) + " of its light, " + WHITE.describe(), none, (System.nanoTime() - now) / 1000); }
    }

    /**
     * The colour a view's matter fades to: under a pack the pack's. {@code haze}, linear, becomes the mean light of the far air.
     *
     * @param up  the height of this view's eye in the world, m: a camera far off looks from another than the player's
     * @param air of ours: haze, clean, weather, 1/m, and 1/height of haze; takes what the pack's air is thicker by, and how much of it that is
     * @return what that light is more or less by the way, null: even, and nothing was changed
     */
    static float @Nullable [] into(ClientLevel level, float partial, float[] haze, boolean hidden, double up, float[] air) {
        if (!active() || hidden) return null;
        double light = open(level, partial); long now = System.nanoTime(); AIR.go(haze, light, (now - went) / 1e9, air[0] + air[1] + air[2]); went = now; air[4] = thick(up, air);
        return AIR.light(light, haze, true);
    }

    /** {@link Surroundings.Sky#white} under this pack, {@code ours}: what white matter shows by our light; null: nothing is known. */
    static float @Nullable [] white(ClientLevel level, float partial, double[] ours) { return shown = whites ? WHITE.of(open(level, partial), ours) : null; }
    private static float @Nullable [] shown;

    /**
     * The far air for what is no matter of the engine and far off: the pack's for the game's fog colour {@code own}, as shown. Of the last frame with matter.
     *
     * @param x     which way it is seen, east and south; both 0: the mean of all ways
     * @param lifts for a shader that holds bright light back as the smoke's picture does ({@code shown.glsl})
     */
    public static float[] far(ClientLevel level, float partial, float[] own, double x, double z, boolean lifts) {
        if (!active() || under || !AIR.begun()) return own;
        float[] out = new float[3], by = AIR.light(open(level, partial), out, lifts); int w = Math.round(ua.zentix.matter.MatterPicture.way((float) x, (float) z)) % FarAir.WAYS;
        for (int k = 0; k < 3; k++) out[k] = (float) Math.pow(Math.max(out[k] + (x == 0 && z == 0 ? 0 : by[3 * w + k]), 0), 1 / 2.2);
        return out;
    }

    /**
     * The same air for what is no matter of the engine ({@link FarAir#thicken}).
     *
     * @param up  the height of the eye in the world, in blocks
     * @param air haze, clean, weather, 1/m, and 1/height of haze; in blocks, as the pack's is
     * @return how much of the air over the land is the pack's, whose light is that of its far air from the eye on ({@code MatterPicture.near})
     */
    public static float thicken(double up, float[] air) { return !active() || under ? 0 : thick(up, air); }

    private static float thick(double up, float[] air) {
        if (AIR.share() < 1e-3) return 0;
        AIR.thicken(air, up, PART); return (float) AIR.share();
    }

    /** Light of the open sky, linear, by the hour and the weather alone: a flash of lightning or a potion lights the game's map and not the pack's horizon. */
    private static double open(ClientLevel level, float partial) { return Math.pow(WorldLight.ambient(level, partial), 2.2); }

    /** The world is left, or another pack is on: what was read and what is on its way from the card is no more. */
    public static void forget() {
        READ.forget(); AIR.reset(); WHITE.reset(); looked = read = went = 0; world.clear(); known = under = false;
    }
}
