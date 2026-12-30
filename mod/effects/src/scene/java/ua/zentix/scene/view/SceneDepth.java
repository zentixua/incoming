package ua.zentix.scene.view;

import com.mojang.blaze3d.pipeline.RenderTarget;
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
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.base.Base;

import java.nio.FloatBuffer;
import java.util.Locale;

/**
 * World distance behind each frame pixel in one texture (metres along the view axis, 32-bit), from
 * Minecraft depth and LOD mod depth ({@link LodDepth}: Distant Horizons or Voxy; nearest of the two; sky — 10⁹). The effects
 * layer reads it for billows to fade softly into ground or walls, and disappear behind LOD that
 * hardware depth cannot see.
 * <p>
 * Separate pass to a custom texture, rather than reading depth directly in the particle shader: Minecraft depth is attached
 * to the layer's target framebuffer, and OpenGL forbids reading a texture being rendered into.
 */
public final class SceneDepth {
    @Nullable
    public static ShaderInstance shader;
    private static View now = new View();

    static View now() { return now; }

    /** What one view keeps. */
    static final class View {
        /** The distances and the framebuffer they are drawn into. */
        int fbo = -1, texture = -1;
        int width, height;
        /**
         * The layer's hardware depth with see-through surfaces ({@link SeeThrough}): the opaque world and what hides the layer in
         * front of it, attached to that framebuffer. The distance to the nearest surface is the distance texture's second
         * channel; the surface's own light and transmittance are {@link SeeThrough#glass}.
         */
        int hard = -1;
        /** The first channel as if no flame stood in the frame ({@link OwnLight}), made with the first of them; filled in this frame. */
        int bare = -1;
        boolean bared;
        /**
         * Framebuffer the layer draws through: the frame's colour with {@link #hard}, attached anew on every bind. A texture name
         * says nothing about the texture behind it: a GUI-scale change recreates the main target at the same size and the
         * driver hands the freed colour name back, so an attachment kept by name would draw into the deleted texture.
         */
        int layerFbo = -1;
        /** This frame looks through see-through surfaces. */
        boolean see;
        /** Last frame's layer occlusion: 0 — none, 1 — world, 2 — world and LOD. */
        int last;
        final LodDepth.View lod = new LodDepth.View();
        final Matrix4f inverse = new Matrix4f();
    }

    private static int layerDraw = -1, layerRead = -1;
    private static boolean lodDrawn;
    /** As {@link #lodDrawn}, of the player's own eyes ({@link #land}): a lens or a map drawn after them tells nothing of the far land. */
    private static boolean landDrawn;
    /** Frames in a row that said otherwise than {@link #landDrawn}, and how many settle it: a single frame the other mod skips changes nothing. */
    private static int landOther;
    private static final int LAND_SETTLES = 10;
    /** 1×1 stand-in for {@code FxGlass} with nothing to read (a sampler on the frame being drawn is a feedback loop, on 0 incomplete). */
    private static int idle = -1;
    private static final int[] VIEWPORT = new int[4];
    /** Checks: distance columns and the share of LODs, read back from the GPU into the log. */
    public static boolean tells;
    private static final float[] ROWS = {0.1f, 0.3f, 0.45f, 0.55f, 0.65f, 0.75f, 0.9f};
    private static long nextDiag, made;

    private SceneDepth() {}

    private static final Vector4f CLOUD_UP = new Vector4f(), CLOUD_AT = new Vector4f();
    /** Height of the game's clouds, blocks; the margin is the depth's error far away. */
    private static final float CLOUD = 4, CLOUD_ERROR = 2;

    /**
     * For the next {@link #update}: past the middle of the fog's band the game's clouds have the sky's colour, and nothing is hidden behind them. Said by who knows
     * the fog that the clouds were drawn in; not where a shader pack draws them.
     *
     * @param bottom height of the clouds over the eye, blocks; NaN: the dimension has none
     */
    public static void clouds(Matrix4f view, float bottom, float fogStart, float fogEnd, boolean cylinder) {
        if (Float.isNaN(bottom) || fogEnd <= fogStart || ShaderPack.on()) { CLOUD_UP.zero(); return; }
        CLOUD_UP.set(view.m10(), view.m11(), view.m12(), .5f * (fogStart + fogEnd));
        CLOUD_AT.set(bottom - CLOUD_ERROR, bottom + CLOUD + CLOUD_ERROR, cylinder ? 1 : 0, 0);
    }

    /**
     * Fill this frame's distance texture from the world projection; −1 — failed (shader not loaded, framebuffer
     * lacks depth): draw the layer without soft edges then.
     *
     * @param depth   the view's depth texture, {@code w} × {@code h}
     * @param primary the player's own view: only it has see-through surfaces and an LOD mod's depth
     */
    public static int update(Matrix4f projection, int depth, int w, int h, boolean primary) {
        ShaderInstance s = shader;
        now.last = 0;
        now.see = now.bared = false;
        if (s == null || depth <= 0) return -1;
        // see-through surfaces (SeeThrough): the opaque world's depth, the surface's depth and colour; the depth now (BLEND:
        // what was drawn after translucent terrain)
        SeeThrough.Mode mode = primary ? SeeThrough.mode() : SeeThrough.Mode.NONE;
        RenderTarget translucent = mode == SeeThrough.Mode.FABULOUS ? SeeThrough.translucent() : null;
        if (mode == SeeThrough.Mode.FABULOUS && (translucent == null || translucent.getDepthTextureId() <= 0 || translucent.getColorTextureId() <= 0)) {
            mode = SeeThrough.Mode.NONE;
        }
        boolean fabulous = translucent != null && mode == SeeThrough.Mode.FABULOUS;
        int opaque = mode == SeeThrough.Mode.NONE ? depth : SeeThrough.opaque();
        int surfaceDepth = fabulous ? translucent.getDepthTextureId() : depth;
        if (!ensure(w, h)) return -1;
        int previous = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, VIEWPORT);
        boolean lod = primary && LodDepth.current(now.lod);
        lodDrawn = lod;
        if (primary) land(lod);
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, now.fbo);
        RenderSystem.viewport(0, 0, now.width, now.height);
        int flames = OwnLight.after(w, h);
        if (flames > 0) {
            if (now.bare < 0) now.bare = image(now.bare, GL30.GL_R32F, GL11.GL_RED, GL11.GL_FLOAT, w, h);
            GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT1, GlConst.GL_TEXTURE_2D, now.bare, 0);
            GL20.glDrawBuffers(new int[]{GL30.GL_COLOR_ATTACHMENT0, GL30.GL_COLOR_ATTACHMENT1});
        }
        // every pixel writes the layer's hardware depth; the depth function is restored after
        int func = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.setShader(() -> s);
        RenderSystem.setShaderTexture(0, opaque);
        RenderSystem.setShaderTexture(1, lod ? now.lod.texture : depth);
        RenderSystem.setShaderTexture(2, surfaceDepth);
        RenderSystem.setShaderTexture(3, mode == SeeThrough.Mode.NONE ? idle() : SeeThrough.glass());
        RenderSystem.setShaderTexture(4, flames > 0 ? OwnLight.before() : depth);
        RenderSystem.setShaderTexture(5, flames > 0 ? flames : depth);
        s.safeGetUniform("InvProj").set(projection.invert(now.inverse));
        s.safeGetUniform("LodInvProj").set(lod ? now.lod.inverseProjection : now.inverse);
        s.safeGetUniform("LodDepth").set(lod ? 1f : 0f, now.lod.negativeOneToOne ? 1f : 0f, now.lod.empty, lod && now.lod.pinsWorldDepth ? 1f : 0f);
        s.safeGetUniform("LodWorld").set(lod ? now.lod.world : -1f);
        s.safeGetUniform("See").set(mode.code(), 0f, 0f, 0f);
        s.safeGetUniform("CloudUp").set(CLOUD_UP); s.safeGetUniform("CloudAt").set(CLOUD_AT); CLOUD_UP.zero();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0);
        b.addVertex(1, -1, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(-1, 1, 0);
        MeshData mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        if (flames > 0) {
            GL20.glDrawBuffers(new int[]{GL30.GL_COLOR_ATTACHMENT0});
            now.bared = true;
        }
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, previous);
        RenderSystem.viewport(VIEWPORT[0], VIEWPORT[1], VIEWPORT[2], VIEWPORT[3]);
        RenderSystem.depthFunc(func);
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        now.last = lod ? 2 : 1;
        made++;
        now.see = mode != SeeThrough.Mode.NONE;
        if (tells) diag(depth, w, h, previous, Minecraft.getInstance().getMainRenderTarget().frameBufferId);
        return now.texture;
    }

    /**
     * Log line for the frame's centre column, top to bottom: Minecraft depth and distance, LOD depth and distance,
     * resulting distance texture. Reads back three textures (waits for GPU) — only for run diagnostics.
     */
    private static void diag(int worldDepth, int w, int h, int drawn, int mainFbo) {
        long time = System.currentTimeMillis();
        if (time < nextDiag) return;
        nextDiag = time + 1000;
        // actual world render target: framebuffer bound at AFTER_LEVEL and its depth versus the Minecraft framebuffer
        int[] drawnDepth = attachment(drawn), mainDepth = attachment(mainFbo);
        Base.LOG.info(String.format(Locale.ROOT,
                "Effects layer depth source: main target depth texture %d, drawn framebuffer %d depth %s %d, main framebuffer %d depth %s %d",
                worldDepth, drawn, kind(drawnDepth[0]), drawnDepth[1], mainFbo, kind(mainDepth[0]), mainDepth[1]));
        if (drawnDepth[0] == GL11.GL_TEXTURE && drawnDepth[1] != worldDepth) {
            float[] other = read(drawnDepth[1], GL11.GL_DEPTH_COMPONENT);
            int ow = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int oh = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "Effects layer drawn depth column %dx%d", ow, oh));
            for (float row : ROWS) {
                int y = Math.round((1 - row) * (oh - 1));
                float raw = other != null && ow > 0 ? other[y * ow + ow / 2] : Float.NaN;
                b.append(String.format(Locale.ROOT, "; %.2f: %.6f→%.1f", row, raw, along(now.inverse, 1 - 2 * row, raw * 2 - 1)));
            }
            Base.LOG.info(b.toString());
        }
        float[] scene = read(now.texture, GL11.GL_RED);
        float[] world = read(worldDepth, GL11.GL_DEPTH_COMPONENT);
        float[] lod = now.last == 2 ? read(now.lod.texture, GL11.GL_DEPTH_COMPONENT) : null;
        int lodW = now.last == 2 ? GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH) : 0;
        int lodH = now.last == 2 ? GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT) : 0;
        StringBuilder b = new StringBuilder(String.format(Locale.ROOT,
                "Effects layer depth column: frame %dx%d, layer %dx%d, LOD %dx%d, inverse projection z row %.6f %.6f, w row %.6f %.6f",
                w, h, now.width, now.height, lodW, lodH, now.inverse.m22(), now.inverse.m32(), now.inverse.m23(), now.inverse.m33()));
        for (float row : ROWS) {
            float ny = 1 - 2 * row;
            int x = now.width / 2, y = Math.round((1 - row) * (now.height - 1));
            float raw = world != null ? world[y * now.width + x] : Float.NaN;
            b.append(String.format(Locale.ROOT, "; %.2f: world %.6f→%.1f", row, raw, along(now.inverse, ny, raw * 2 - 1)));
            if (lod != null && lodW > 0) {
                int lx = lodW / 2, ly = Math.round((1 - row) * (lodH - 1));
                float l = lod[ly * lodW + lx];
                b.append(String.format(Locale.ROOT, " lod %.6f→%.1f", l,
                        along(now.lod.inverseProjection, ny, now.lod.negativeOneToOne ? l * 2 - 1 : l)));
            }
            b.append(String.format(Locale.ROOT, " scene %.1f", scene != null ? scene[y * now.width + x] : Float.NaN));
        }
        Base.LOG.info(b.toString());
    }

    /** Window framebuffer type in {@link #attachment}: it has no attachments; querying them is an OpenGL error. */
    private static final int WINDOW = -1;

    /**
     * Depth of framebuffer {@code fbo}: attachment type (texture, renderbuffer, absent) and name; window framebuffer (0) — {@link #WINDOW}, with no
     * OpenGL query: it has no {@code GL_DEPTH_ATTACHMENT} (the {@code GL_INVALID_OPERATION} error would leak to the
     * next caller).
     */
    private static int[] attachment(int fbo) {
        if (fbo == 0) return new int[]{WINDOW, 0};
        int bound = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, fbo);
        int type = GL30.glGetFramebufferAttachmentParameteri(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
        int name = type == GL11.GL_NONE ? 0
                : GL30.glGetFramebufferAttachmentParameteri(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, bound);
        return new int[]{type, name};
    }

    private static String kind(int type) {
        return switch (type) {
            case GL11.GL_TEXTURE -> "texture";
            case GL30.GL_RENDERBUFFER -> "renderbuffer";
            case GL11.GL_NONE -> "none";
            case WINDOW -> "window";
            default -> "0x" + Integer.toHexString(type);
        };
    }

    /** Entire texture to memory (its own size); null — failed. */
    private static float @Nullable [] read(int id, int format) {
        if (id <= 0) return null;
        GlStateManager._bindTexture(id);
        int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        if (w <= 0 || h <= 0) return null;
        FloatBuffer f = MemoryUtil.memAllocFloat(w * h);
        try {
            texImage(format, f);
            float[] out = new float[w * h];
            f.get(out);
            return out;
        } finally {
            MemoryUtil.memFree(f);
        }
    }

    /**
     * Bound texture (level 0) into {@code out} as numbers. If other code left {@code GL_PIXEL_PACK_BUFFER} bound,
     * OpenGL would write there (treating {@code out} as an offset), rather than to memory: unbind it during readback,
     * then restore it.
     */
    private static void texImage(int format, FloatBuffer out) {
        int pack = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
        if (pack != 0) GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
        try {
            GlStateManager._pixelStore(GL11.GL_PACK_ALIGNMENT, 4);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, format, GL11.GL_FLOAT, out);
        } finally {
            if (pack != 0) GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pack);
        }
    }

    /** View-axis distance at horizontal frame centre, height ny (NDC) — like {@code along} in {@code scene_depth}. */
    private static float along(Matrix4f inverse, float ny, float z) {
        Vector4f v = inverse.transform(new Vector4f(0, ny, z, 1));
        return -v.z / v.w;
    }

    /** Last frame's layer occlusion. Ordinary timing probes must not synchronize with the GPU. */
    public static String describe() {
        String occlusion = switch (now.last) {
            case 2 -> "world and LOD (" + now.lod.describe() + (tells ? lodShare() : "") + ")";
            case 1 -> "world";
            default -> "none";
        };
        return occlusion + ", see-through " + (now.see ? SeeThrough.describe() : "off");
    }

    /**
     * Frame fraction with LOD beyond Minecraft render distance behind the pixel, and their nearest distance — from the read-back
     * distance texture (waits for GPU: only for explicit readback diagnostics).
     */
    private static String lodShare() {
        if (now.texture < 0 || now.width <= 0) return "";
        int n = now.width * now.height;
        FloatBuffer b = MemoryUtil.memAllocFloat(n);
        try {
            GlStateManager._bindTexture(now.texture);
            texImage(GL11.GL_RED, b);
            float beyond = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16;
            int lod = 0;
            float nearest = Float.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                float d = b.get(i);
                if (d > beyond && d < 1e8f) {
                    lod++;
                    nearest = Math.min(nearest, d);
                }
            }
            if (lod == 0) return ", no LOD beyond the render distance";
            return String.format(Locale.ROOT, ", LOD beyond the render distance in %.1f%% of the frame, nearest %.0f blocks",
                    100.0 * lod / n, nearest);
        } finally {
            MemoryUtil.memFree(b);
        }
    }

    /** Distance to the world behind this frame's flames; the ordinary one with none, or in a view they were not kept for. */
    public static int bare() {
        return now.bared ? now.bare : now.texture;
    }

    /** Pictures {@link #update} has made: one more than at a view's draw, and what it holds is that view's own. */
    public static long made() {
        return made;
    }

    /** Whether this frame's scene depth holds an LOD mod's far ground ({@link LodDepth}). */
    public static boolean lod() {
        return lodDrawn;
    }

    private static void land(boolean lod) {
        landOther = lod == landDrawn ? 0 : landOther + 1;
        if (landOther >= LAND_SETTLES) {
            landDrawn = lod;
            landOther = 0;
        }
    }

    /** A frame of the player's own eyes in which nothing asks for the depth ({@link #update} is not called): {@link #landBeyond} is known before the first blast. */
    public static void quiet() {
        land(LodDepth.current(now.lod));
    }

    /** Whether another mod draws the land beyond the render distance. */
    public static boolean landBeyond() {
        return landDrawn;
    }

    /** This frame's see-through surfaces ({@link #glass}, the distance texture's second channel) are filled. */
    public static boolean see() {
        return now.see;
    }

    /** The see-through surface's own light and transmittance ({@code see.glsl}: FxGlass). */
    public static int glass() {
        return SeeThrough.glass();
    }

    /** Own texture unit of {@code FxGlass} (Minecraft's 12 named samplers and units 12–15 are taken). */
    public static final int GLASS_UNIT = 16;

    /**
     * {@code see.glsl} input into program {@code s}: {@code FxGlass} on its own unit, which the program is told
     * as its other ones ({@link OwnShader}), {@code FxSee} — this frame has them. Without see-through the
     * units hold a 1×1 stand-in: never the frame being drawn (a feedback loop even if unread, GL 3.3 §4.4.3), never texture 0
     * (an incomplete texture floods driver debug output).
     */
    public static void bindSee(ShaderInstance s) {
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + GLASS_UNIT);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, now.see ? SeeThrough.glass() : idle());
        GlStateManager._activeTexture(unit);
        s.safeGetUniform("FxSee").set(now.see ? 1f : 0f);
    }

    /**
     * {@code FxGlass}'s unit holds {@code texture} (a pass at another resolution, at half the size); −1 — this frame's
     * own (or the stand-in without see-through).
     */
    public static void glassUnit(int texture) {
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + GLASS_UNIT);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, !now.see ? idle() : texture >= 0 ? texture : SeeThrough.glass());
        GlStateManager._activeTexture(unit);
    }

    /**
     * A 1×1 texture with no surface: own light 0, transmittance 1 ({@code see.glsl}). Not texture 0: an incomplete texture
     * floods driver debug output.
     */
    private static int idle() {
        if (idle < 0) {
            int unit = GlStateManager._getActiveTexture();
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + GLASS_UNIT);
            int t = GL11.glGenTextures();
            java.nio.ByteBuffer none = org.lwjgl.BufferUtils.createByteBuffer(4);
            none.put(3, (byte) 0xFF);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, t);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            // the game leaves the row length and skips of its last sprite behind: with them the driver reads far past these 4 bytes
            GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 1, 1, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, none);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
            GlStateManager._activeTexture(unit);
            idle = t;
        }
        return idle;
    }

    /**
     * The layer draws through its own framebuffer from here to {@link #unbindLayer}: the bound frame's colour texture with the
     * hardware depth of this frame ({@link #hard}: the opaque world, not the see-through surfaces in front of it). Passes that
     * save and restore the bound framebuffer return to it. False — not bound (no see-through this frame, or the frame's colour
     * is not a texture): the layer keeps the world's depth.
     */
    public static boolean bindLayer() {
        layerDraw = -1;
        if (!now.see || now.hard < 0) return false;
        int draw = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (draw == 0) return false;
        if (GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE) != GL11.GL_TEXTURE) return false;
        int colour = GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
        int read = GlStateManager._getInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        if (now.layerFbo < 0) now.layerFbo = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, now.layerFbo);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, colour, 0);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_DEPTH_ATTACHMENT, GlConst.GL_TEXTURE_2D, now.hard, 0);
        if (GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) != GlConst.GL_FRAMEBUFFER_COMPLETE) {
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            return false;
        }
        layerDraw = draw;
        layerRead = read;
        return true;
    }

    /** Back to the frame's own framebuffer after the layer ({@link #bindLayer}). */
    public static void unbindLayer() {
        if (layerDraw < 0) return;
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, layerDraw);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, layerRead);
        layerDraw = -1;
    }

    /** Sized to the game frame (recreated on window resize). */
    private static boolean ensure(int w, int h) {
        if (now.fbo >= 0 && w == now.width && h == now.height) return true;
        now.width = w;
        now.height = h;
        now.hard = image(now.hard, GL30.GL_DEPTH_COMPONENT32F, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, w, h);
        if (now.bare >= 0) image(now.bare, GL30.GL_R32F, GL11.GL_RED, GL11.GL_FLOAT, w, h);
        // r: the distance that hides the layer, g: to the nearest surface, see-through or not (see.glsl)
        now.texture = image(now.texture, GL30.GL_RG32F, GL30.GL_RG, GL11.GL_FLOAT, w, h);
        if (now.fbo < 0) now.fbo = GlStateManager.glGenFramebuffers();
        int previous = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, now.fbo);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, now.texture, 0);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_DEPTH_ATTACHMENT, GlConst.GL_TEXTURE_2D, now.hard, 0);
        GL20.glDrawBuffers(new int[]{GL30.GL_COLOR_ATTACHMENT0});
        boolean ok = GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) == GlConst.GL_FRAMEBUFFER_COMPLETE;
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, previous);
        if (ok) return true;
        Base.LOG.error("Effects layer: depth texture {}×{} not created, no soft edges", w, h);
        now.width = now.height = 0;
        return false;
    }

    /** A frame-sized texture (created once, resized after): nearest, clamped. */
    private static int image(int tex, int internal, int format, int type, int w, int h) {
        if (tex < 0) tex = GlStateManager._genTexture();
        GlStateManager._bindTexture(tex);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_NEAREST);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_NEAREST);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
        GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, internal, w, h, 0, format, type, null);
        return tex;
    }

    /** What a secondary view keeps of its own ({@link FxViews}). */
    public static final class ViewState {
        private View its = new View();

        public void swap() {
            View v = now;
            now = its;
            its = v;
        }

        public void close() {
            FxViews.textures(its.texture, its.hard, its.bare);
            FxViews.framebuffers(its.fbo, its.layerFbo);
        }
    }
}
