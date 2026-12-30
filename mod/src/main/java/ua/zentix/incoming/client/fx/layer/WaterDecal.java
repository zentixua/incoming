package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.scene.view.ShaderPack;

import java.nio.ByteBuffer;
import java.util.Locale;
import ua.zentix.scene.view.SceneDepth;
import ua.zentix.scene.view.FxViews;

/**
 * Effects layer water decal: dark nuclear wave front ring — ripples under post-front wind, with foam near the epicentre
 * (model profile — {@code client/nuclear/NukeWater}). One full-frame pass before layer quads: position behind each
 * pixel from world distance ({@link SceneDepth}: Minecraft and Distant Horizons depth) and frame matrices;
 * water identified by a level surface (surface behind pixel horizontal, neighbours at the same height: walls, trunks,
 * grass, mobs and object edges against the sky at the same within-block height are not water) at still-water top — 8/9 block
 * (within render distance; water writes depth in vanilla and Iris; tolerance grows with distant depth error and, under a shader pack,
 * its waves and frame jitter, {@link #PACK_DROP}, {@link #PACK_RISE}, {@link #PACK_STEP}, {@link #PACK_JITTER}); beyond render distance (DH LOD) — a point
 * near the sea's height or below it, then ray/sea-surface intersection (LOD without water depth shows the bottom). Far off a height does not tell water from
 * land: the frame's jitter alone moves it by tens of centimetres, and a plain at sea level took the ring in some frames and not in others. There, and
 * wherever the jitter's error passes {@link #SURE}, the ring lies by the share of water its owner knows of ({@link Waters}). Each ring has its own ripple and foam
 * noise from its centre. Minecraft or the shader pack draws water; the decal only darkens it and adds white
 * foam, with the same air haze and Minecraft fog as particles.
 * <p>
 * Ring profile — a row in texture {@link #SAMPLES}×{@link #RINGS}: darkness and foam behind the front at {@link #sampleAt}
 * blocks (samples denser near the sharp front).
 */
public final class WaterDecal {
    /** Maximum frame rings; profile samples. */
    public static final int RINGS = 4, SAMPLES = 64;
    /** Still-water top above block bottom ({@code LiquidBlockRenderer} — 8/9). */
    public static final double SURFACE = 8.0 / 9.0;
    /**
     * Under a shader pack, waves lower the surface below 8/9, blocks: Complementary Reimagined (host's pack) by default lowers
     * water-top vertices ({@code WAVING_WATER_VERTEX}: −0.05 ± 0.025 under open sky, −0.05 under a roof), with margin.
     */
    static final float PACK_DROP = 0.08f;
    /**
     * Under a shader pack, waves raise the surface above 8/9, blocks: Photon 1.4 ({@code WATER_DISPLACEMENT}, on by default) moves
     * water-top vertices by {@code (wave · 0.05 − 0.025) · (0.9 · skylight + 0.1)}, wave 0..1 ({@code include/vertex/displacement.glsl}):
     * up to +0.025, with margin. The wave takes world x and height, so it is constant along z: crests outside the band stay
     * undarkened as straight light lines along z. The shader caps the raised band below 15/16-high tops (farmland, path) read
     * low by the band's own depth error and jitter, and never narrows it below the band without a pack ({@code fx_water.fsh}
     * {@code CREST_CEILING}, {@code WaterDecalGlslTest}).
     */
    static final float PACK_RISE = 0.03f;
    /** Shader-pack surface is not flat: neighbouring vertex height difference, blocks (Complementary — up to 0.05). */
    static final float PACK_STEP = 0.05f;
    /**
     * Shader-pack frame jitter for TAA, pixels: depth was written by a ray shifted by a pixel fraction, while the decal reads
     * it along the pixel-centre ray — position height error is shift × distance. Complementary default
     * ({@code TAA_JITTER} 1) — up to 0.055 pixel.
     */
    static final float PACK_JITTER = 0.06f;
    /** The most a pack is known to shift its frame, pixels (Photon 1.4: a pixel over the frame's width either way in NDC, 0.28 of a row at 16:9; half a pixel is TAA's whole cell). */
    static final float PACK_SHIFT = 0.5f;
    /** Error of a height under that shift, blocks, past which the height alone does not say water: half of what parts still water from a full block's top. */
    static final float SURE = 0.055f;
    /** Cells a side of {@link Waters}. */
    public static final int WATERS = 128;

    /** What is known of the water round a ring's centre: a square map of {@link #WATERS}² cells. */
    public interface Waters {
        /** Half its side, blocks. */
        double half();

        /** Changes when the map does. */
        int version();

        /** Share of water in cell {@code i}, 0..1; x fastest, from the smallest x and z. */
        float water(int i);
    }

    @Nullable
    static ShaderInstance shader;
    private static double[][] RING = new double[RINGS][4];
    private static Waters[] KNOWN = new Waters[RINGS];
    private static final String[] RING_UNIFORMS = {"Ring0", "Ring1", "Ring2", "Ring3"};
    /** The rings' maps as they lie in {@link #waters}, a quarter each, and what they were taken from; the same for every view. */
    private static final Waters[] LAID = new Waters[RINGS];
    private static final int[] LAID_VERSION = new int[RINGS];
    private static final ByteBuffer SHARES = BufferUtils.createByteBuffer(WATERS * WATERS);
    private static int waters = -1;
    private static ByteBuffer PIXELS = BufferUtils.createByteBuffer(SAMPLES * RINGS * 4);
    private static final Matrix4f INV_PROJ = new Matrix4f(), INV_VIEW = new Matrix4f();
    private static final Vector4f HAZE = new Vector4f();
    private static int count, texture = -1, lastCount;
    private static boolean wanted;

    private WaterDecal() {}

    /** The world is left: the maps of its bursts go with it. */
    static void forget() {
        java.util.Arrays.fill(KNOWN, null);
        java.util.Arrays.fill(LAID, null);
        count = 0;
    }

    /** Distance behind the front for profile sample {@code i} of {@code length}, blocks: denser near front. */
    public static double sampleAt(int i, double length) {
        double f = (double) i / (SAMPLES - 1);
        return length * f * f;
    }

    /** Frame start: no rings yet; whether needed (shader exists, dimension has sky, camera outside water). */
    static void begin(@Nullable ClientLevel level, Camera camera) {
        lastCount = count;
        count = 0;
        wanted = shader != null && level != null && level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling()
                && camera.getFluidInCamera() == FogType.NONE;
    }

    /** Rings needed this frame (otherwise skip profile computation). */
    public static boolean wanted() {
        return wanted && count < RINGS;
    }

    /**
     * Add a frame ring: centre (world, blocks), water front radius, profile length behind it and profile — water darkness and foam
     * 0..1 at {@link #sampleAt} blocks behind the front; {@code known} — the water around it ({@link Waters}), null: all of it. False — no slot.
     */
    public static boolean ring(double x, double z, double radius, double length, float[] dark, float[] foam, @Nullable Waters known) {
        if (!ring(x, z, radius, length, dark, foam, false)) return false;
        KNOWN[count - 1] = known;
        return true;
    }

    /** Conventional water blast: patchy — lace-like foam with capped opacity; nuclear whitecaps unchanged. */
    public static boolean ring(double x, double z, double radius, double length, float[] dark, float[] foam, boolean patchy) {
        if (!wanted()) return false;
        int row = count++;
        KNOWN[row] = null;
        RING[row][0] = x;
        RING[row][1] = z;
        RING[row][2] = radius;
        RING[row][3] = Math.max(1, length);
        for (int i = 0; i < SAMPLES; i++) {
            int at = (row * SAMPLES + i) * 4;
            PIXELS.put(at, (byte) Math.round(Math.max(0, Math.min(1, dark[i])) * 255));
            PIXELS.put(at + 1, (byte) Math.round(Math.max(0, Math.min(1, foam[i])) * 255));
            PIXELS.put(at + 2, (byte) (patchy ? 255 : 0));
            PIXELS.put(at + 3, (byte) 255);
        }
        return true;
    }

    /** There is something to draw. */
    static boolean active() {
        return count > 0 && shader != null;
    }

    /**
     * Decal pass: before layer quads, after {@code FarDraw.begin} (eye-relative view; custom full-frame matrices here).
     * {@code scene} — world-distance texture ({@link SceneDepth#update}).
     */
    static void draw(RenderLevelStageEvent e, FarView view, int scene, FxFrame.Fog fog) {
        ShaderInstance s = shader;
        if (s == null || count == 0 || scene < 0) return;
        upload();
        for (int i = 0; i < count; i++) lay(i);
        for (int i = 0; i < RINGS; i++) if (i >= count) KNOWN[i] = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) NearWater.read(mc.level, mc.player.getX(), mc.player.getZ());
        Camera camera = e.getCamera();
        var cam = camera.getPosition();
        RenderSystem.setShader(() -> s);
        RenderSystem.setShaderTexture(0, scene);
        RenderSystem.setShaderTexture(1, texture);
        RenderSystem.setShaderTexture(2, Math.max(waters, 0));
        RenderSystem.setShaderTexture(3, NearWater.texture());
        s.safeGetUniform("Near").set(NearWater.place(cam.x), NearWater.place(cam.z), (float) (NearWater.middleX() - cam.x), (float) (NearWater.middleZ() - cam.z));
        s.safeGetUniform("Known").set(half(0), half(1), half(2), half(3));
        s.safeGetUniform("InvProj").set(INV_PROJ.set(e.getProjectionMatrix()).invert());
        s.safeGetUniform("InvView").set(INV_VIEW.set(e.getModelViewMatrix()).invert());
        s.safeGetUniform("CamY").set((float) cam.y);
        // the world's sea level (Sea.of): first air above still sea water
        double sea = ua.zentix.incoming.client.fx.ClientAir.now().sea() - 1 + SURFACE;
        s.safeGetUniform("WaterParams").set((float) (0.8 * view.world()), (float) (sea - cam.y), (float) count, view.ambient());
        Vector4f haze = fog.haze(view.range(), HAZE);
        s.safeGetUniform("Haze").set(haze.x, haze.y, haze.z, haze.w);
        s.safeGetUniform("Pixel").set((float) view.pixel());
        boolean pack = ShaderPack.on();
        s.safeGetUniform("Pack").set(pack ? PACK_DROP : 0f, pack ? PACK_STEP : 0f, pack ? PACK_JITTER : 0f, pack ? PACK_RISE : 0f);
        s.safeGetUniform("Shift").set(pack ? PACK_SHIFT : 0f, SURE);
        for (int i = 0; i < RINGS; i++) {
            double[] r = RING[i];
            s.safeGetUniform(RING_UNIFORMS[i]).set((float) (r[0] - cam.x), (float) (r[1] - cam.z), (float) r[2], (float) r[3]);
        }
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0);
        b.addVertex(1, -1, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(-1, 1, 0);
        MeshData mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.enableDepthTest();
    }

    /** Half a side of ring {@code i}'s map; 0 — none, or no ring. */
    private static float half(int i) {
        return i < count && KNOWN[i] != null ? (float) KNOWN[i].half() : 0f;
    }

    /** Ring {@code i}'s map into its quarter of the texture, if it is not the one lying there. */
    private static void lay(int i) {
        Waters w = KNOWN[i];
        if (w == null || w == LAID[i] && w.version() == LAID_VERSION[i]) return;
        LAID[i] = w;
        LAID_VERSION[i] = w.version();
        SHARES.clear();
        for (int k = 0; k < WATERS * WATERS; k++) SHARES.put(k, (byte) Math.round(Math.max(0, Math.min(1, w.water(k))) * 255));
        boolean fresh = waters < 0;
        if (fresh) waters = GlStateManager._genTexture();
        GlStateManager._bindTexture(waters);
        unpacked();
        if (fresh) {
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R8, 2 * WATERS, 2 * WATERS, 0, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        }
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, WATERS * (i & 1), WATERS * (i >> 1), WATERS, WATERS, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, SHARES);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
    }

    /** Pixels are read from the start of a buffer, row after row. */
    static void unpacked() {
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
    }

    /** Frame profiles to texture (custom 64×4 RGBA8: darkness, foam; allocate once, then update pixels only). */
    private static void upload() {
        boolean fresh = texture < 0;
        if (fresh) {
            texture = GlStateManager._genTexture();
            GlStateManager._bindTexture(texture);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
        }
        GlStateManager._bindTexture(texture);
        unpacked();
        PIXELS.position(0);
        if (fresh) {
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, SAMPLES, RINGS, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, PIXELS);
        } else {
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, SAMPLES, RINGS, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, PIXELS);
        }
    }

    /** For the scenario line: water rings in the previous frame. */
    public static String describe() {
        return String.format(Locale.ROOT, "%d ring(s)%s", lastCount, shader == null ? " (no shader)" : "");
    }

    /** Saved only for secondary views; swapping leaves the primary draw path and operation order unchanged. */
    public static final class ViewState {
        private double[][] RING = new double[RINGS][4];
        private Waters[] KNOWN = new Waters[RINGS];
        private ByteBuffer PIXELS = BufferUtils.createByteBuffer(SAMPLES * RINGS * 4);
        private int count;
        private int texture = -1;
        private int lastCount;
        private boolean wanted;

        void close() {
            FxViews.textures(texture);
        }

        public void swap() {
            double[][] oldRING = WaterDecal.RING;
            WaterDecal.RING = RING;
            RING = oldRING;
            Waters[] oldKNOWN = WaterDecal.KNOWN;
            WaterDecal.KNOWN = KNOWN;
            KNOWN = oldKNOWN;
            ByteBuffer oldPIXELS = WaterDecal.PIXELS;
            WaterDecal.PIXELS = PIXELS;
            PIXELS = oldPIXELS;
            int oldcount = WaterDecal.count;
            WaterDecal.count = count;
            count = oldcount;
            int oldtexture = WaterDecal.texture;
            WaterDecal.texture = texture;
            texture = oldtexture;
            int oldlastCount = WaterDecal.lastCount;
            WaterDecal.lastCount = lastCount;
            lastCount = oldlastCount;
            boolean oldwanted = WaterDecal.wanted;
            WaterDecal.wanted = wanted;
            wanted = oldwanted;
        }
    }
}
