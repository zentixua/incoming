package ua.zentix.incoming.client.fx.layer;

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
import com.mojang.blaze3d.shaders.ProgramManager;
import com.mojang.blaze3d.shaders.Uniform;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.render.LodDepth;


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
    static ShaderInstance shader;
    /**
     * Two distance textures, this frame's and the previous one ({@link #previous}): the pall accumulation checks that history it
     * reprojects came from the same place ({@code fx_pall_resolve}).
     */
    private static int[] FBOS = {-1, -1}, TEXTURES = {-1, -1};
    private static int fbo = -1, texture = -1, width, height, current;
    /**
     * The layer's hardware depth with see-through surfaces ({@link SeeThrough}): the opaque world and what hides the layer in
     * front of it, attached to both framebuffers. The distance to the nearest surface is the distance texture's second
     * channel; the surface's own light and transmittance are {@link SeeThrough#glass}.
     */
    private static int hard = -1;
    /**
     * Framebuffer the layer draws through: the frame's colour with {@link #hard}, attached anew on every bind. A texture name
     * says nothing about the texture behind it: a GUI-scale change recreates the main target at the same size and the
     * driver hands the freed colour name back, so an attachment kept by name would draw into the deleted texture.
     */
    private static int layerFbo = -1, layerDraw = -1, layerRead = -1;
    /** This frame looks through see-through surfaces. */
    private static boolean see, lodDrawn;
    /** 1×1 stand-in for {@code FxGlass} with nothing to read (a sampler on the frame being drawn is a feedback loop, on 0 incomplete). */
    private static int idle = -1;
    /** The other texture holds the frame before this one: the last two updates both succeeded at this size. */
    private static boolean previousValid, lastOk;
    private static LodDepth.View LOD = new LodDepth.View();
    private static Matrix4f INVERSE = new Matrix4f();
    private static int[] VIEWPORT = new int[4];
    /** Last frame's layer occlusion: 0 — none, 1 — world, 2 — world and LOD. */
    private static int last;

    private SceneDepth() {}

    /**
     * Fill this frame's distance texture from the world projection; −1 — failed (shader not loaded, framebuffer
     * lacks depth): draw the layer without soft edges then.
     */
    static int update(Matrix4f projection) {
        ShaderInstance s = shader;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        int depth = FxViews.depth(main.getDepthTextureId());
        int w = FxViews.width(main.width), h = FxViews.height(main.height);
        last = 0;
        see = false;
        boolean was = lastOk;
        lastOk = false;
        previousValid = false;
        if (s == null || depth <= 0) return -1;
        // see-through surfaces (SeeThrough): the opaque world's depth, the surface's depth and colour; the depth now (BLEND:
        // what was drawn after translucent terrain)
        SeeThrough.Mode mode = SeeThrough.mode();
        RenderTarget translucent = mode == SeeThrough.Mode.FABULOUS ? SeeThrough.translucent() : null;
        if (mode == SeeThrough.Mode.FABULOUS && (translucent == null || translucent.getDepthTextureId() <= 0 || translucent.getColorTextureId() <= 0)) {
            mode = SeeThrough.Mode.NONE;
        }
        boolean fabulous = translucent != null && mode == SeeThrough.Mode.FABULOUS;
        int opaque = mode == SeeThrough.Mode.NONE ? depth : SeeThrough.opaque();
        int surfaceDepth = fabulous ? translucent.getDepthTextureId() : depth;
        boolean sized = FBOS[0] >= 0 && w == width && h == height;
        if (!ensure(w, h)) return -1;
        current = 1 - current;
        fbo = FBOS[current];
        texture = TEXTURES[current];
        previousValid = was && sized;
        int previous = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, VIEWPORT);
        boolean lod = !FxViews.secondary() && LodDepth.current(LOD);
        lodDrawn = lod;
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, fbo);
        RenderSystem.viewport(0, 0, width, height);
        // every pixel writes the layer's hardware depth; the depth function is restored after
        int func = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.setShader(() -> s);
        RenderSystem.setShaderTexture(0, opaque);
        RenderSystem.setShaderTexture(1, lod ? LOD.texture : depth);
        RenderSystem.setShaderTexture(2, surfaceDepth);
        RenderSystem.setShaderTexture(3, mode == SeeThrough.Mode.NONE ? idle() : SeeThrough.glass());
        s.safeGetUniform("InvProj").set(projection.invert(INVERSE));
        s.safeGetUniform("LodInvProj").set(lod ? LOD.inverseProjection : INVERSE);
        s.safeGetUniform("LodDepth").set(lod ? 1f : 0f, LOD.negativeOneToOne ? 1f : 0f, LOD.empty, lod && LOD.pinsWorldDepth ? 1f : 0f);
        s.safeGetUniform("LodWorld").set(lod ? LOD.world : -1f);
        s.safeGetUniform("See").set(mode.code(), 0f, 0f, 0f);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0);
        b.addVertex(1, -1, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(-1, 1, 0);
        MeshData mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, previous);
        RenderSystem.viewport(VIEWPORT[0], VIEWPORT[1], VIEWPORT[2], VIEWPORT[3]);
        RenderSystem.depthFunc(func);
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        last = lod ? 2 : 1;
        lastOk = true;
        see = mode != SeeThrough.Mode.NONE;
        return texture;
    }

    /** Last frame's layer occlusion. Ordinary timing probes must not synchronize with the GPU. */
    static String describe() {
        String occlusion = switch (last) {
            case 2 -> "world and LOD (" + LOD.describe() + ")";
            case 1 -> "world";
            default -> "none";
        };
        return occlusion + ", see-through " + (see ? SeeThrough.describe() : "off");
    }

    /** Whether this frame's scene depth holds an LOD mod's far ground ({@link LodDepth}). */
    static boolean lod() {
        return lodDrawn;
    }

    /** This frame's see-through surfaces ({@link #glass}, the distance texture's second channel) are filled. */
    static boolean see() {
        return see;
    }

    /** The see-through surface's own light and transmittance ({@code see.glsl}: FxGlass). */
    static int glass() {
        return SeeThrough.glass();
    }

    /** Own texture unit of {@code FxGlass} (Minecraft's 12 named samplers and units 12–15 are taken). */
    static final int GLASS_UNIT = 16;

    /**
     * {@code see.glsl} input into program {@code s}: {@code FxGlass} on its own unit, the unit into the program on every
     * bind (Veil recompiles programs, {@link OpenAir#bind}), {@code FxSee} — this frame has them. Without see-through the
     * units hold a 1×1 stand-in: never the frame being drawn (a feedback loop even if unread, GL 3.3 §4.4.3), never texture 0
     * (an incomplete texture floods driver debug output).
     */
    static void bindSee(ShaderInstance s) {
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + GLASS_UNIT);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, see ? SeeThrough.glass() : idle());
        GlStateManager._activeTexture(unit);
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        ProgramManager.glUseProgram(s.getId());
        Uniform.uploadInteger(Uniform.glGetUniformLocation(s.getId(), "FxGlass"), GLASS_UNIT);
        ProgramManager.glUseProgram(program);
        s.safeGetUniform("FxSee").set(see ? 1f : 0f);
    }

    /**
     * {@code FxGlass}'s unit holds {@code texture} (a pass at another resolution, {@link HalfPass#glass}); −1 — this frame's
     * own (or the stand-in without see-through).
     */
    static void glassUnit(int texture) {
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + GLASS_UNIT);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, !see ? idle() : texture >= 0 ? texture : SeeThrough.glass());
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
    static boolean bindLayer() {
        layerDraw = -1;
        if (!see || hard < 0) return false;
        int draw = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (draw == 0) return false;
        if (GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE) != GL11.GL_TEXTURE) return false;
        int colour = GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
        int read = GlStateManager._getInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        if (layerFbo < 0) layerFbo = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, layerFbo);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, colour, 0);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_DEPTH_ATTACHMENT, GlConst.GL_TEXTURE_2D, hard, 0);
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
    static void unbindLayer() {
        if (layerDraw < 0) return;
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, layerDraw);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, layerRead);
        layerDraw = -1;
    }

    /**
     * The previous frame's distance texture (as {@link #update} returned it then); −1 — none: the previous update failed, or the
     * frame size changed since.
     */
    static int previous() {
        return previousValid ? TEXTURES[1 - current] : -1;
    }

    /** Both textures and framebuffers sized to the game frame (recreated on window resize). */
    /** The real world-distance target during a resource reload, before a world supplies depth. */
    static int loadingScene(int w, int h) {
        if (w <= 0 || h <= 0 || !ensure(w, h)) return -1;
        int draw = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, FBOS[current]);
        GL30.glClearBufferfv(GL11.GL_COLOR, 0, SKY_DISTANCE);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        lastOk = previousValid = see = false;
        return TEXTURES[current];
    }

    private static final float[] SKY_DISTANCE = {1e9f, 1e9f, 0f, 0f};

    private static boolean ensure(int w, int h) {
        if (FBOS[0] >= 0 && w == width && h == height) return true;
        width = w;
        height = h;
        hard = image(hard, GL30.GL_DEPTH_COMPONENT32F, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, w, h);
        for (int i = 0; i < 2; i++) {
            if (!ensureOne(i, w, h)) {
                Incoming.LOG.error("Effects layer: depth texture {}×{} not created, no soft edges", w, h);
                width = height = 0;
                return false;
            }
        }
        return true;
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

    private static boolean ensureOne(int i, int w, int h) {
        if (FBOS[i] < 0) FBOS[i] = GlStateManager.glGenFramebuffers();
        // r: the distance that hides the layer, g: to the nearest surface, see-through or not (see.glsl)
        TEXTURES[i] = image(TEXTURES[i], GL30.GL_RG32F, GL30.GL_RG, GL11.GL_FLOAT, w, h);
        int tex = TEXTURES[i], fb = FBOS[i];
        int previous = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, fb);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, tex, 0);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_DEPTH_ATTACHMENT, GlConst.GL_TEXTURE_2D, hard, 0);
        GL20.glDrawBuffers(new int[]{GL30.GL_COLOR_ATTACHMENT0});
        boolean ok = GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) == GlConst.GL_FRAMEBUFFER_COMPLETE;
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, previous);
        return ok;
    }

    /** Saved only for secondary views; swapping leaves the primary draw path and operation order unchanged. */
    public static final class ViewState {
        private int[] FBOS = {-1, -1};
        private int[] TEXTURES = {-1, -1};
        private int hard = -1, layerFbo = -1;
        private boolean see;
        private int fbo = -1;
        private int texture = -1;
        private int width;
        private int height;
        private int current;
        private boolean previousValid;
        private boolean lastOk;
        private LodDepth.View LOD = new LodDepth.View();
        private Matrix4f INVERSE = new Matrix4f();
        private int[] VIEWPORT = new int[4];
        private int last;

        void close() {
            FxViews.textures(TEXTURES); FxViews.framebuffers(FBOS);
            FxViews.textures(hard); FxViews.framebuffers(layerFbo);
        }

        public void swap() {
            int t;
            t = SceneDepth.hard; SceneDepth.hard = hard; hard = t;
            t = SceneDepth.layerFbo; SceneDepth.layerFbo = layerFbo; layerFbo = t;
            boolean b = SceneDepth.see; SceneDepth.see = see; see = b;
            int[] oldFBOS = SceneDepth.FBOS;
            SceneDepth.FBOS = FBOS;
            FBOS = oldFBOS;
            int[] oldTEXTURES = SceneDepth.TEXTURES;
            SceneDepth.TEXTURES = TEXTURES;
            TEXTURES = oldTEXTURES;
            int oldfbo = SceneDepth.fbo;
            SceneDepth.fbo = fbo;
            fbo = oldfbo;
            int oldtexture = SceneDepth.texture;
            SceneDepth.texture = texture;
            texture = oldtexture;
            int oldwidth = SceneDepth.width;
            SceneDepth.width = width;
            width = oldwidth;
            int oldheight = SceneDepth.height;
            SceneDepth.height = height;
            height = oldheight;
            int oldcurrent = SceneDepth.current;
            SceneDepth.current = current;
            current = oldcurrent;
            boolean oldpreviousValid = SceneDepth.previousValid;
            SceneDepth.previousValid = previousValid;
            previousValid = oldpreviousValid;
            boolean oldlastOk = SceneDepth.lastOk;
            SceneDepth.lastOk = lastOk;
            lastOk = oldlastOk;
            LodDepth.View oldLOD = SceneDepth.LOD;
            SceneDepth.LOD = LOD;
            LOD = oldLOD;
            Matrix4f oldINVERSE = SceneDepth.INVERSE;
            SceneDepth.INVERSE = INVERSE;
            INVERSE = oldINVERSE;
            int[] oldVIEWPORT = SceneDepth.VIEWPORT;
            SceneDepth.VIEWPORT = VIEWPORT;
            VIEWPORT = oldVIEWPORT;
            int oldlast = SceneDepth.last;
            SceneDepth.last = last;
            last = oldlast;
        }
    }
}
