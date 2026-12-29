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
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.client.matter.MatterPass;
import ua.zentix.scene.view.FxViews;
import ua.zentix.scene.view.SceneDepth;

import java.nio.FloatBuffer;

/**
 * Condensation rings and domes of nuclear bursts ({@code fx_rings}), after the matter engine and before the layer's quads: a ring stands behind the cloud
 * and before it at once, and by the engine's volume of what lies in front of a depth each side of it is laid where it is, as the quads are.
 */
public final class RingPass {
    private RingPass() {}

    /** One frame's. Colours and lights are linear, a white wall at noon 1, unless said otherwise. */
    public static final class Frame {
        /** Rows of {@code rings.glsl}, four floats a texel. */
        public final float[] table;
        final int width, height;
        public int rows;
        /** Ball or cap of each detonation from the eye, and its radius; its light on a white wall at its surface, and how bright the picture shows its fire. */
        public final Matrix4f balls = new Matrix4f().zero(), light = new Matrix4f().zero();
        /** As in {@link NukePass.Frame}. */
        public final Vector4f air = new Vector4f(), airFog = new Vector4f(0, 0, 0, 1);
        public final Vector3f airSky = new Vector3f(), sun = new Vector3f(0, 1, 0), sunLight = new Vector3f(), skyLight = new Vector3f();
        public float exposure = 1, bodyExposure = 1;

        public Frame(int width, int height) { this.width = width; this.height = height; table = new float[width * height * 4]; }
    }

    static final Frame NONE = new Frame(4, 1);
    @Nullable static ShaderInstance shader;
    private static final Matrix4f INVERSE = new Matrix4f();
    private static final Vector3f FORWARD = new Vector3f();
    public static final int NOISE = 256;
    private static int table = -1, noise = -1;
    private static GpuTimer GPU = new GpuTimer();
    @Nullable private static FloatBuffer rows;

    /** What a secondary view keeps of its own ({@link FxViews}). */
    public static final class ViewState {
        private GpuTimer time = new GpuTimer();

        void swap() { GpuTimer g = GPU; GPU = time; time = g; }

        void close() { time.close(); }
    }

    static void second() { GPU.second(); }

    public static String describe() { return String.format(java.util.Locale.ROOT, "condensation rings %.3f ms (longest %.3f, %d frames)", GPU.lastMean, GPU.lastMax, GPU.lastFrames); }

    /**
     * @param scene world distance behind each pixel ({@link SceneDepth})
     * @param nuke  the frame's balls, {@link NukePass#NONE}: none drawn
     */
    static void draw(Frame f, int scene, NukePass.Frame nuke, Matrix4f view, Matrix4f projection) {
        ShaderInstance s = shader;
        if (s == null || scene < 0) return;
        int timing = GPU.begin();
        upload(f);
        new Matrix4f(projection).mul(view).invert(INVERSE); view.positiveZ(FORWARD).negate();
        boolean balls = nuke.drawn > 0;
        RenderSystem.disableDepthTest(); RenderSystem.depthMask(false); RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.SRC_ALPHA, GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        RenderSystem.setShaderTexture(0, table); RenderSystem.setShaderTexture(1, scene); RenderSystem.setShaderTexture(2, noise()); RenderSystem.setShaderTexture(3, balls ? NukePass.picture() : table);
        s.safeGetUniform("RingRows").set((float) f.rows); s.safeGetUniform("InvViewProj").set(INVERSE); s.safeGetUniform("PallForward").set(FORWARD.x, FORWARD.y, FORWARD.z);
        s.safeGetUniform("NukeOn").set(balls ? 1f : 0f); s.safeGetUniform("NukeAt").set(nuke.at); s.safeGetUniform("NukeLook").set(nuke.look); s.safeGetUniform("NukeGlow").set(nuke.glow);
        s.safeGetUniform("NukeExposure").set(f.exposure, f.bodyExposure); s.safeGetUniform("RingBall").set(f.balls); s.safeGetUniform("RingLight").set(f.light);
        s.safeGetUniform("PallAir").set(f.air.x, f.air.y, f.air.z, f.air.w); s.safeGetUniform("PallAirSky").set(f.airSky.x, f.airSky.y, f.airSky.z);
        s.safeGetUniform("PallAirFog").set(f.airFog.x, f.airFog.y, f.airFog.z, f.airFog.w); s.safeGetUniform("PallSun").set(f.sun.x, f.sun.y, f.sun.z);
        s.safeGetUniform("PallSunLight").set(f.sunLight.x, f.sunLight.y, f.sunLight.z); s.safeGetUniform("PallSkyLight").set(f.skyLight.x, f.skyLight.y, f.skyLight.z);
        s.safeGetUniform("PallFlash").set(nuke.flash.x, nuke.flash.y, nuke.flash.z, nuke.flash.w); s.safeGetUniform("PallAmber").set(nuke.amber.x, nuke.amber.y, nuke.amber.z);
        SceneDepth.bindSee(s); MatterPass.bindFront(s);
        RenderSystem.setShader(() -> s);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0); b.addVertex(1, -1, 0); b.addVertex(1, 1, 0); b.addVertex(-1, 1, 0);
        MeshData mesh = b.build();
        if (mesh != null) {
            s.setDefaultUniforms(VertexFormat.Mode.QUADS, RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), Minecraft.getInstance().getWindow()); FxViews.screenSize(s);
            s.apply(); BufferUploader.draw(mesh); s.clear();
        }
        RenderSystem.enableDepthTest(); GPU.end(timing);
    }

    private static int texture(int filter, int wrap) {
        int t = GlStateManager._genTexture(); GlStateManager._bindTexture(t);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, filter);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, wrap);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, wrap);
        return t;
    }

    /** New storage each frame, so the card's reading of the last frame's is not waited for. */
    private static void upload(Frame f) {
        if (table < 0) table = texture(GlConst.GL_LINEAR, GlConst.GL_CLAMP_TO_EDGE);
        if (rows == null || rows.capacity() < f.table.length) { if (rows != null) MemoryUtil.memFree(rows); rows = MemoryUtil.memAllocFloat(f.table.length); }
        int used = Math.max(f.rows, 1);
        rows.clear(); rows.put(f.table, 0, f.width * used * 4).flip();
        GlStateManager._bindTexture(table); unpack();
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, f.width, used, 0, GL11.GL_RGBA, GL11.GL_FLOAT, rows);
    }

    private static void unpack() {
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0); GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0); GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
    }

    /** Patches of a ring in red, its sway in green, each spread over 0..1. */
    private static int noise() {
        if (noise >= 0) return noise;
        float[] a = patches(), b = sway();
        FloatBuffer data = MemoryUtil.memAllocFloat(NOISE * NOISE * 2);
        for (int i = 0; i < a.length; i++) data.put(a[i]).put(b[i]);
        noise = texture(GL11.GL_LINEAR_MIPMAP_LINEAR, GL11.GL_REPEAT); unpack();
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RG16, NOISE, NOISE, 0, GL30.GL_RG, GL11.GL_FLOAT, data.flip());
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        MemoryUtil.memFree(data);
        return noise;
    }

    /** The two noises of {@link #noise}. */
    public static float[] patches() { return field(NOISE, 6, 3, 17); }

    public static float[] sway() { return field(NOISE, 4, 2, 91); }

    /** Noise of {@code octaves} over a square that meets itself at its edges, {@code cells} of the coarsest across it. */
    public static float[] field(int side, int cells, int octaves, long seed) {
        float[] out = new float[side * side];
        float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
        for (int y = 0; y < side; y++) for (int x = 0; x < side; x++) {
            double sum = 0, share = 1;
            for (int o = 0, n = cells; o < octaves; o++, n *= 2, share *= .5) {
                double u = (double) x * n / side, v = (double) y * n / side;
                int i = (int) u, j = (int) v;
                double a = u - i, b = v - j;
                a = a * a * a * (a * (6 * a - 15) + 10); b = b * b * b * (b * (6 * b - 15) + 10);
                sum += share * ((1 - b) * ((1 - a) * corner(i, j, n, seed + o) + a * corner(i + 1, j, n, seed + o)) + b * ((1 - a) * corner(i, j + 1, n, seed + o) + a * corner(i + 1, j + 1, n, seed + o)));
            }
            float s = out[y * side + x] = (float) sum;
            low = Math.min(low, s); high = Math.max(high, s);
        }
        for (int i = 0; i < out.length; i++) out[i] = (out[i] - low) / (high - low);
        return out;
    }

    private static double corner(int x, int y, int n, long seed) { return (net.minecraft.util.Mth.murmurHash3Mixer((x % n) * 73856093 ^ (y % n) * 19349663 ^ (int) (seed * 83492791)) >>> 8) * 0x1p-24; }
}
