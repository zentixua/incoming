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
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.client.matter.MatterPass;
import ua.zentix.incoming.client.nuclear.CondensationRings;
import ua.zentix.incoming.client.nuclear.NukeBall;
import ua.zentix.incoming.client.nuclear.NukeExposure;
import ua.zentix.scene.view.FxViews;
import ua.zentix.scene.view.SceneDepth;

import java.nio.FloatBuffer;

/**
 * Condensation rings and domes of nuclear bursts ({@code fx_rings}), after the matter engine and before the layer's quads: a ring stands behind the cloud
 * and before it at once, and by the engine's volume of what lies in front of a depth each side of it is laid where it is, as the quads are.
 */
public final class RingPass {
    private RingPass() {}

    /** Texels of the table's first row, the frame's own numbers ({@code rings.glsl}): the frame's exposure, a glowing body's, whether balls are drawn and how many rows follow; as in {@link NukePass.Frame}
     * the air, sky, fog, sun and lights; the flash; the place, radius, light and shown brightness of each detonation's ball or cap; the frame's balls; the inverse of the view, its forward; the share of the engine's matter shown and
     * whether panes are. The program has no uniforms of its own: a driver may make it anew for one that comes to 0 or 1, in the middle of a burst. */
    public static final int EXPOSURE = 0, AIR = 1, AIR_SKY = 2, AIR_FOG = 3, SUN = 4, SUN_LIGHT = 5, SKY_LIGHT = 6, FLASH = 7, AMBER = 8, BALL = 9, LIGHT = 13, NUKE_AT = 17, NUKE_LOOK = 21, VIEW = 25, FORWARD = 29, MATTER = 30, OWN = 31;
    static final int WIDTH = CondensationRings.TEXELS, MOST = CondensationRings.ROWS * NukeBall.BALLS, HEIGHT = MOST + 1;

    /** One frame's. Colours and lights are linear, a white wall at noon 1, unless said otherwise. */
    public static final class Frame {
        /** Its own numbers, then the rows of mist, four floats a texel. */
        public final float[] table = new float[WIDTH * HEIGHT * 4];
        /** Rows of mist. */
        public int rows;
        /** What making it took. */
        public long nanos;

        public void clear() { java.util.Arrays.fill(table, 0, OWN * 4, 0); rows = 0; nanos = 0; }

        public void put(int texel, double x, double y, double z, double w) {
            int i = texel * 4;
            table[i] = (float) x; table[i + 1] = (float) y; table[i + 2] = (float) z; table[i + 3] = (float) w;
        }
    }

    /** For the warm-up: a dome and a sheet round the eye with no mist in them, in a corner of the screen, so that the picture stays and the program goes all its ways. */
    static final Frame NONE = new Frame();

    static {
        for (int row = 1; row <= 2; row++) {
            int at = row * WIDTH;
            NONE.put(at, 0, 0, 0, row == 1 ? 2 : 1); NONE.put(at + 1, 100, 0, 1000, 0); NONE.put(at + 2, 0, 0, .001, -1000); NONE.put(at + 3, 1, 1000, 0, 1000);
        }
        NONE.rows = 2;
    }

    @Nullable static ShaderInstance shader;
    private static final Matrix4f INVERSE = new Matrix4f(), FORTH = new Matrix4f();
    private static final Vector3f AHEAD = new Vector3f();
    private static final Vector4f CORNER = new Vector4f();
    public static final int NOISE = 256;
    /** Tables in turn: the card may still read the last frame's. All of one size for good: a table that grew as a ring was born and shrank as one ended made a long frame at each. */
    private static final int[] TABLES = {-1, -1, -1};
    private static int turn, noise = -1;
    private static GpuTimer GPU = new GpuTimer();
    @Nullable private static FloatBuffer rows;
    /** The noise, made by a worker as the program is loaded: half a second in cold code. */
    @Nullable private static java.util.concurrent.CompletableFuture<FloatBuffer> made;
    private static long cpu, cpuMost;
    private static int cpuFrames;
    private static double cpuMean, cpuLongest;
    /** Of the longest: the law, what goes before the draw, the table, the draw; ns, and as last told. */
    private static final long[] LONGEST = new long[4], TOLD = new long[4];

    /** What a secondary view keeps of its own ({@link FxViews}). */
    public static final class ViewState {
        private GpuTimer time = new GpuTimer();

        void swap() { GpuTimer g = GPU; GPU = time; time = g; }

        void close() { time.close(); }
    }

    static void second() {
        GPU.second();
        cpuMean = cpuFrames > 0 ? cpu / 1e6 / cpuFrames : 0; cpuLongest = cpuMost / 1e6; cpu = cpuMost = 0; cpuFrames = 0;
        System.arraycopy(LONGEST, 0, TOLD, 0, 4); java.util.Arrays.fill(LONGEST, 0);
    }

    public static String describe() {
        return String.format(java.util.Locale.ROOT, "condensation rings %.3f ms (longest %.3f, %d frames), on the render thread %.3f ms (longest %.3f: law %.3f, balls and view %.3f, table %.3f, draw %.3f)", GPU.lastMean, GPU.lastMax, GPU.lastFrames, cpuMean, cpuLongest, TOLD[0] / 1e6, TOLD[1] / 1e6, TOLD[2] / 1e6, TOLD[3] / 1e6);
    }

    /** The program is loaded: what it reads is made meanwhile. */
    static void loaded(ShaderInstance s) {
        shader = s;
        unseen = UNSEEN;
        if (noise < 0 && made == null) made = java.util.concurrent.CompletableFuture.supplyAsync(RingPass::noises, net.minecraft.Util.backgroundExecutor());
    }

    /** Frames after the warm-up in which it is drawn unseen again (a guess, not seen in a profile: a driver makes a better program of a long one beside the game and takes it at a later draw,
     * and that one was the first ring's, at the flash). */
    private static final int UNSEEN = 100;
    private static int unseen;

    /** One more of these frames. */
    static boolean unseen() { return unseen > 0 && ua.zentix.incoming.client.nuclear.ClientNuclear.isEmpty() && unseen-- > 0; }

    /** All a first ring asks for is there or can be put on the card now. */
    static boolean ready() { return noise >= 0 || made != null && made.isDone(); }

    /**
     * @param scene world distance behind each pixel ({@link SceneDepth})
     * @param nuke  the frame's balls, {@link NukePass#NONE}: none drawn
     */
    static void draw(Frame f, int scene, NukePass.Frame nuke, Matrix4f view, Matrix4f projection) {
        ShaderInstance s = shader;
        if (s == null || scene < 0 || !ready()) return;
        long began = System.nanoTime();
        int timing = GPU.begin();
        boolean balls = nuke.drawn > 0;
        if (balls) {
            f.table[2] = 1;
            for (int i = 0; i < nuke.drawn; i++) {
                nuke.at.getColumn(i, CORNER); f.put(NUKE_AT + i, CORNER.x, CORNER.y, CORNER.z, CORNER.w);
                nuke.glow.getColumn(i, CORNER);
                double hides = 1 - 1 / NukeExposure.blinds(.2126 * CORNER.x + .7152 * CORNER.y + .0722 * CORNER.z);
                nuke.look.getColumn(i, CORNER); f.put(NUKE_LOOK + i, CORNER.x, hides, 0, 0);
            }
        }
        f.put(FLASH, nuke.flash.x, nuke.flash.y, nuke.flash.z, nuke.flash.w); f.put(AMBER, nuke.amber.x, nuke.amber.y, nuke.amber.z, 0);
        projection.mul(view, FORTH).invert(INVERSE); view.positiveZ(AHEAD).negate();
        for (int i = 0; i < 4; i++) { INVERSE.getColumn(i, CORNER); f.put(VIEW + i, CORNER.x, CORNER.y, CORNER.z, CORNER.w); }
        f.put(FORWARD, AHEAD.x, AHEAD.y, AHEAD.z, 0);
        long state = System.nanoTime(), table = 0;
        if (f == NONE) { AREA[0] = AREA[1] = -1; AREA[2] = AREA[3] = -.95f; }
        else bounds(f, FORTH);
        if (AREA[0] < AREA[2] && AREA[1] < AREA[3]) {
            RenderSystem.disableDepthTest(); RenderSystem.depthMask(false); RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.SRC_ALPHA, GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
            RenderSystem.setShaderTexture(1, scene); RenderSystem.setShaderTexture(2, noise()); RenderSystem.setShaderTexture(3, balls ? NukePass.picture() : blank());
            SceneDepth.bindSee(s);
            f.put(MATTER, MatterPass.bindFront(s, blankVolume(), blank()), SceneDepth.see() ? 1 : 0, 0, 0);
            RenderSystem.setShader(() -> s);
            // its first frame goes through every table: a driver gives a texture its place at its first use. Later ones take one each: all three at once would wait for the card
            for (int i = f == NONE && unseen == UNSEEN ? TABLES.length : 1; i > 0; i--) { long from = System.nanoTime(); RenderSystem.setShaderTexture(0, upload(f)); table += System.nanoTime() - from; quad(s); }
            RenderSystem.enableDepthTest();
        }
        GPU.end(timing);
        long took = System.nanoTime() - began + f.nanos;
        cpu += took; cpuFrames++;
        if (took > cpuMost) { cpuMost = took; LONGEST[0] = f.nanos; LONGEST[1] = state - began; LONGEST[2] = table; LONGEST[3] = took - f.nanos - (state - began) - table; }
    }

    private static void quad(ShaderInstance s) {
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(AREA[0], AREA[1], 0); b.addVertex(AREA[2], AREA[1], 0); b.addVertex(AREA[2], AREA[3], 0); b.addVertex(AREA[0], AREA[3], 0);
        MeshData mesh = b.build();
        if (mesh == null) return;
        s.setDefaultUniforms(VertexFormat.Mode.QUADS, RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), Minecraft.getInstance().getWindow()); FxViews.screenSize(s);
        s.apply(); BufferUploader.draw(mesh); s.clear();
    }

    /** Side of the empty pictures: no power of two, as the frame's are not. */
    private static final int BLANK = 3;
    private static int blank = -1, blankVolume = -1;

    /**
     * An empty picture of the kind the frame's balls and the engine's pictures are, for a frame that has none. With pictures of one kind bound from the warm-up on a driver has no reason to
     * make the program anew at a burst's first frame: Mesa took .45 s for it.
     */
    private static int blank() {
        if (blank >= 0) return blank;
        blank = texture(GL11.GL_LINEAR, GlConst.GL_CLAMP_TO_EDGE); unpack();
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, BLANK, BLANK, 0, GL11.GL_RGBA, GL11.GL_FLOAT, new float[4 * BLANK * BLANK]);
        return blank;
    }

    /** And of the kind the matter before a depth is. */
    private static int blankVolume() {
        if (blankVolume >= 0) return blankVolume;
        int was = GL11.glGetInteger(GL12.GL_TEXTURE_BINDING_3D);
        blankVolume = GL11.glGenTextures(); GL11.glBindTexture(GL12.GL_TEXTURE_3D, blankVolume); unpack();
        for (int side : new int[]{GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T, GL12.GL_TEXTURE_WRAP_R}) GL11.glTexParameteri(GL12.GL_TEXTURE_3D, side, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR); GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL30.GL_RGBA16F, BLANK, BLANK, BLANK, 0, GL11.GL_RGBA, GL11.GL_FLOAT, new float[4 * BLANK * BLANK * BLANK]);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, was);
        return blankVolume;
    }

    /** Where on the screen there can be mist: left, bottom, right, top, −1 to 1. */
    private static final float[] AREA = new float[4];

    /** The box round each body of mist, on the screen: all of it for a box that comes near the eye. */
    public static float[] bounds(Frame f, Matrix4f forth) {
        AREA[0] = AREA[1] = 1; AREA[2] = AREA[3] = -1;
        for (int row = 1; row <= f.rows; row++) {
            int at = row * WIDTH * 4;
            float wide = f.table[at + 13], high = f.table[at + 3] > 1.5f ? wide : 2.4f * f.table[at + 4] + f.table[at + 5];
            for (int i = 0; i < 8; i++) {
                forth.transform(CORNER.set(f.table[at] + ((i & 1) == 0 ? -wide : wide), f.table[at + 1] + ((i & 2) == 0 ? -high : high), f.table[at + 2] + ((i & 4) == 0 ? -wide : wide), 1));
                if (CORNER.w < 1) return whole();
                float x = CORNER.x / CORNER.w, y = CORNER.y / CORNER.w;
                AREA[0] = Math.min(AREA[0], x); AREA[1] = Math.min(AREA[1], y); AREA[2] = Math.max(AREA[2], x); AREA[3] = Math.max(AREA[3], y);
            }
        }
        for (int i = 0; i < 4; i++) AREA[i] = Math.clamp(AREA[i], -1, 1);
        return AREA;
    }

    private static float[] whole() { AREA[0] = AREA[1] = -1; AREA[2] = AREA[3] = 1; return AREA; }

    private static int texture(int filter, int wrap) {
        int t = GlStateManager._genTexture(); GlStateManager._bindTexture(t);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, filter);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_LINEAR);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, wrap);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, wrap);
        return t;
    }

    /** The next table with this frame's rows in it. */
    private static int upload(Frame f) {
        if (rows == null) rows = MemoryUtil.memAllocFloat(WIDTH * HEIGHT * 4);
        if (TABLES[0] < 0) for (int i = 0; i < TABLES.length; i++) {
            TABLES[i] = texture(GlConst.GL_LINEAR, GlConst.GL_CLAMP_TO_EDGE); unpack();
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, WIDTH, HEIGHT, 0, GL11.GL_RGBA, GL11.GL_FLOAT, (FloatBuffer) null);
        }
        f.table[3] = f.rows;
        rows.clear(); rows.put(f.table, 0, WIDTH * (f.rows + 1) * 4).flip();
        int table = TABLES[turn = (turn + 1) % TABLES.length];
        GlStateManager._bindTexture(table); unpack();
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, WIDTH, f.rows + 1, GL11.GL_RGBA, GL11.GL_FLOAT, rows);
        return table;
    }

    private static void unpack() {
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0); GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0); GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
    }

    /** Patches of a ring in red, its sway in green, each spread over 0..1. */
    private static int noise() {
        if (noise >= 0) return noise;
        FloatBuffer data = made.join();
        noise = texture(GL11.GL_LINEAR_MIPMAP_LINEAR, GL11.GL_REPEAT); unpack();
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RG16, NOISE, NOISE, 0, GL30.GL_RG, GL11.GL_FLOAT, data);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        MemoryUtil.memFree(data); made = null;
        return noise;
    }

    private static FloatBuffer noises() {
        float[] a = patches(), b = sway();
        FloatBuffer data = MemoryUtil.memAllocFloat(NOISE * NOISE * 2);
        for (int i = 0; i < a.length; i++) data.put(a[i]).put(b[i]);
        return data.flip();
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
