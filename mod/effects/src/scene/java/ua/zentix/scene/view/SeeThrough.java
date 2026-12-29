package ua.zentix.scene.view;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import ua.zentix.base.Base;

/**
 * See-through blocks in front of the effects layer: stained and tinted glass, ice, water, slime, honey, a nether portal hide
 * nothing behind them, they tint it. The layer draws after the world ({@code AFTER_LEVEL}), when translucent terrain has
 * already written its depth: tested against that depth, the mushroom, smoke and fire behind a window would vanish. So the
 * opaque world's depth is copied before translucent terrain, and right after it one pass ({@code scene_see}) records where
 * translucent terrain partly covers a pixel, with its own light X and the share T it lets through: the frame there is
 * {@code X + T·world}. {@link SceneDepth} turns them into the distance the layer is hidden by and the nearest surface. A
 * layer fragment behind the surface is laid as {@code T·light + opacity·X} ({@code see.glsl}): exactly the surface laid
 * over the layer laid over the world. One surface per pixel, as vanilla Fabulous: a second pane behind the first tints the
 * layer as if it stood in front of it.
 * <p>
 * Where X and T come from depends on who draws translucent terrain:
 * <ul>
 *   <li>{@link Mode#BLEND} (vanilla Fast/Fancy, Sodium): at {@code AFTER_BLOCK_ENTITIES} the opaque depth and the frame's
 *       colour are copied and its alpha cleared to 0; translucent blending (SRC_ALPHA, ONE_MINUS_SRC_ALPHA; alpha ONE,
 *       ONE_MINUS_SRC_ALPHA) then leaves its coverage 1 − T in alpha, and at {@code AFTER_TRANSLUCENT_BLOCKS} X = after −
 *       T·before. What is drawn later (lines, translucent entities, particles, clouds, weather) blends alpha its own way
 *       and comes after the pass;</li>
 *   <li>{@link Mode#FABULOUS}: vanilla draws translucent terrain into its own target from zero, which holds X (rgb) and
 *       1 − T (alpha); the main depth at {@code AFTER_TRANSLUCENT_BLOCKS} is the opaque world.</li>
 * </ul>
 * The game's clouds are such a surface too ({@link #clouds}): four fifths opaque, they write their depth, and taken for a wall they
 * cut the dust off all the land seen through them.
 * <p>
 * A shader pack composites translucent geometry in its own passes, and a camera mod's view draws into its own target: there
 * the layer keeps the world's depth ({@link Mode#NONE}), hidden behind translucent blocks as before. The copies are made
 * only while the layer drew in the previous frame and a see-through surface is on screen ({@link Drawn} queries, never
 * waited for): without effects or windows the frame costs nothing.
 */
public final class SeeThrough {
    /** Who lays translucent terrain on the frame, and so where its transmittance is read. */
    public enum Mode {
        NONE, BLEND, FABULOUS;

        /** For {@code scene_depth}: the mode number. */
        float code() {
            return ordinal();
        }
    }

    /** Copy of the opaque world's depth, in the source's own internal format. */
    private static final Copy OPAQUE = new Copy();
    /** Frame colour before translucent terrain ({@link Mode#BLEND}). */
    private static final Copy BEFORE = new Copy();
    /**
     * The see-through surfaces of the frame ({@code scene_see}): own light X (rgb) and transmittance T (a) where translucent
     * terrain partly covers a pixel; (0, 0, 0, 0) elsewhere, read as fully covered: the layer is hidden there, as on main.
     */
    private static final Copy GLASS = new Copy();
    /** {@code scene_see}: the surfaces from the frame after translucent terrain. */
    @Nullable
    public static net.minecraft.client.renderer.ShaderInstance shader;
    /** Frames between captures that look for a see-through surface while none is on screen. */
    private static final int PROBE = 4;
    private static int probe;
    private static final int[] VIEWPORT = new int[4];
    /** Read framebuffer with the world's depth or colour attached for the copies. */
    private static int source = -1;
    /** The layer drew in the last primary frame: copy for this one. */
    private static boolean wanted;
    /** This frame's copies: started (the first stage of BLEND), complete. */
    private static boolean started, captured;
    private static Mode mode = Mode.NONE;
    /** Copies failed (format or driver): the layer keeps the world's depth for the session. */
    private static boolean broken;
    /** A copy was (re)made at a new size or format this stage: its first blit is checked for GL errors (the only sync). */
    private static boolean fresh;
    /** The world depth's internal format, and the texture and size it was read for. */
    private static int worldFormat, formatOf = -1, formatWidth, formatHeight;
    private static final float[] CLEAR = new float[4];
    private static final java.nio.ByteBuffer MASK = org.lwjgl.BufferUtils.createByteBuffer(16);

    private SeeThrough() {}

    /**
     * {@code AFTER_BLOCK_ENTITIES} and {@code AFTER_TRANSLUCENT_BLOCKS} of the primary view: the opaque world is complete
     * before the first, translucent terrain after the second.
     */
    public static void capture(RenderLevelStageEvent e) {
        boolean first = e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES;
        if (first) {
            started = captured = false;
            mode = Mode.NONE;
        }
        if (!wanted || broken || ShaderPack.on()) {
            DRAWN.end();
            return;
        }
        // the copies run only while a see-through surface is on screen: anything drawn between the two stages (DRAWN:
        // translucent terrain, but also Fast/Fancy's solid particles, the mod's own block fragments among them), and a
        // partly covering pixel in the last captured frame (SURFACES, from the surface pass). Without the second, every
        // PROBE-th frame captures to look for one. The answers are a frame or two old and never waited for: a window coming
        // into view is looked through within PROBE frames
        if (first) {
            boolean drawn = DRAWN.seen(), surfaces = SURFACES.seen();
            DRAWN.begin();
            if (!drawn || !surfaces && ++probe % PROBE != 0) return;
        } else {
            DRAWN.end();
        }
        boolean fabulous = Minecraft.useShaderTransparency();
        // BLEND copies at both stages, Fabulous only after translucent terrain (it lies in its own target)
        if (!fabulous && !first && !started) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        int world = main.getDepthTextureId(), colour = main.getColorTextureId(), w = main.width, h = main.height;
        if (world <= 0 || colour <= 0 || w <= 0 || h <= 0) return;
        int draw = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), read = GlStateManager._getInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        fresh = false;
        try {
            if (fabulous) {
                if (first) return;
                if (!copyDepth(OPAQUE, world, w, h)) return;
                RenderTarget t = translucent();
                if (t == null || t.getColorTextureId() <= 0 || !surfaces(t.getColorTextureId(), -1, w, h, 2f, SURFACES, false)) return;
                mode = Mode.FABULOUS;
                captured = check("Fabulous depth copy");
            } else if (first) {
                if (!copyDepth(OPAQUE, world, w, h) || !copyColour(BEFORE, colour, w, h)) return;
                // alpha 0 under translucent terrain: its blending leaves the coverage there (vanilla and Sodium keep alpha
                // writes on; the alpha of the world frame is not read by anyone before the layer)
                if (!uncovered(main.frameBufferId, w, h)) return;
                started = check("copy before translucent terrain");
            } else {
                if (!surfaces(colour, BEFORE.texture, w, h, 1f, SURFACES, false)) return;
                mode = Mode.BLEND;
                captured = check("see-through surfaces");
            }
        } finally {
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        }
    }

    /** The clouds of this frame are being drawn over cleared alpha. */
    private static boolean clouding;

    /**
     * Before and after the game draws its clouds in the primary view: what they cover joins the frame's see-through surfaces, over a pane or water
     * behind it. Fabulous graphics draw them into a target of their own.
     */
    public static void clouds(boolean before) {
        if (before) clouding = false;
        if (!wanted || broken || ShaderPack.on() || FxViews.secondary() || Minecraft.useShaderTransparency()) { CLOUDS.end(); return; }
        if (!before) CLOUDS.end();
        if (!before && !clouding) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        int world = main.getDepthTextureId(), colour = main.getColorTextureId(), w = main.width, h = main.height;
        if (world <= 0 || colour <= 0 || w <= 0 || h <= 0) return;
        int draw = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), read = GlStateManager._getInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        fresh = false;
        try {
            if (before) {
                boolean drawn = CLOUDS.seen(); CLOUDS.begin();
                if (!drawn) return;
                // with panes on screen the opaque world is known already, and so is what they hide
                if (!captured && !copyDepth(OPAQUE, world, w, h) || !copyColour(BEFORE, colour, w, h)) return;
                if (!uncovered(main.frameBufferId, w, h)) return;
                clouding = check("copy before the clouds");
            } else {
                clouding = false;
                if (!surfaces(colour, BEFORE.texture, w, h, 1f, null, captured)) return;
                mode = Mode.BLEND;
                captured = check("clouds as see-through surfaces");
            }
        } finally {
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        }
    }

    /** Not to be merged: INCOMING_ALPHA=clear is the way it was. */
    private static final boolean CLEARS = "clear".equals(System.getenv("INCOMING_ALPHA"));

    /**
     * Alpha 0 in the frame: what is blended over it leaves its coverage there. Drawn, never cleared: NVIDIA's 595.84 keeps blocks of one colour as a number in a table of clear colours, and a clear of the alpha alone to 0
     * wrote the frame's sky colour over the entry of zero, so every block of zeros of every texture showed the sky's colour from then on.
     */
    private static boolean uncovered(int frame, int w, int h) {
        if (CLEARS) { uncoveredOld(frame); return true; }
        if (shader == null) return false;
        Zeros.look("before alpha is drawn 0");
        GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, MASK); boolean r = MASK.get(0) != 0, g = MASK.get(1) != 0, b = MASK.get(2) != 0, a = MASK.get(3) != 0;
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, frame);
        GlStateManager._colorMask(false, false, false, true);
        screen(shader, BEFORE.texture, BEFORE.texture, w, h, 3f, null, false);
        GlStateManager._colorMask(r, g, b, a);
        Zeros.look("alpha drawn 0");
        return true;
    }

    private static void uncoveredOld(int frame) {
        Zeros.look("before the clear of alpha");
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, frame);
        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, CLEAR);
        GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, MASK);
        GlStateManager._colorMask(false, false, false, true);
        GL11.glClearColor(0, 0, 0, 0);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
        Zeros.clear("the clear of alpha");
        GL11.glClearColor(CLEAR[0], CLEAR[1], CLEAR[2], CLEAR[3]);
        GlStateManager._colorMask(MASK.get(0) != 0, MASK.get(1) != 0, MASK.get(2) != 0, MASK.get(3) != 0);
    }

    /**
     * After a stage's copies: a copy made at a new size or format gave no GL error (a driver refusing the depth format);
     * otherwise the layer keeps the world's depth for the session. Steady frames do not query (no driver sync).
     */
    private static boolean check(String what) {
        if (!fresh) return true;
        int error = GL11.glGetError();
        return error == GL11.GL_NO_ERROR || fail(what + " failed, GL error 0x" + Integer.toHexString(error));
    }

    /** The world's depth into {@code to} (its own format; recreated at a new size or format). */
    private static boolean copyDepth(Copy to, int world, int w, int h) {
        int format = format(world, w, h);
        if (!to.ensure(format, w, h)) return fail("depth copy framebuffer incomplete, format 0x" + Integer.toHexString(format));
        blit(world, GL30.GL_DEPTH_ATTACHMENT, to.fbo, w, h, GL11.GL_DEPTH_BUFFER_BIT);
        return true;
    }

    /** The world depth's internal format, queried only for a new texture or size (the bound texture is restored). */
    private static int format(int world, int w, int h) {
        if (world != formatOf || w != formatWidth || h != formatHeight) {
            int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GlStateManager._bindTexture(world);
            worldFormat = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL30.GL_TEXTURE_INTERNAL_FORMAT);
            GlStateManager._bindTexture(bound);
            formatOf = world;
            formatWidth = w;
            formatHeight = h;
        }
        return worldFormat;
    }

    /**
     * The see-through surfaces at {@code AFTER_TRANSLUCENT_BLOCKS}, one full-screen pass into {@link #GLASS}: BLEND from the
     * frame now ({@code after}, coverage in its alpha) and the copy before translucent terrain, Fabulous from vanilla's
     * translucent target ({@code before} −1). Only partly covered pixels are written, under the query {@code counts}. {@code over}: in front of the surfaces
     * already there, whose light goes on through these.
     */
    private static boolean surfaces(int after, int before, int w, int h, float kind, @Nullable Drawn counts, boolean over) {
        net.minecraft.client.renderer.ShaderInstance s = shader;
        if (s == null) return false;
        if (!GLASS.ensure(GL11.GL_RGBA8, w, h)) return fail("see-through surface framebuffer incomplete");
        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, CLEAR);
        GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, MASK);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, GLASS.fbo);
        GlStateManager._colorMask(true, true, true, true);
        if (!over) {
            GL11.glClearColor(0, 0, 0, 0);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            Zeros.clear("the clear of the panes");
            GL11.glClearColor(CLEAR[0], CLEAR[1], CLEAR[2], CLEAR[3]);
        }
        boolean r = MASK.get(0) != 0, g = MASK.get(1) != 0, b = MASK.get(2) != 0, a = MASK.get(3) != 0;
        screen(s, after, before > 0 ? before : after, w, h, kind, counts, over);
        GlStateManager._colorMask(r, g, b, a);
        return true;
    }

    /** {@code scene_see} over the whole of the bound frame; {@code over}: blended, else as it is. All but the frame and the colour mask is left as it was. */
    private static void screen(net.minecraft.client.renderer.ShaderInstance s, int first, int second, int w, int h, float kind, @Nullable Drawn counts, boolean over) {
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, VIEWPORT);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND), depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        int t0 = com.mojang.blaze3d.systems.RenderSystem.getShaderTexture(0), t1 = com.mojang.blaze3d.systems.RenderSystem.getShaderTexture(1);
        com.mojang.blaze3d.systems.RenderSystem.viewport(0, 0, w, h);
        int rgbFrom = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), rgbTo = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), aFrom = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), aTo = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        if (over) {
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            com.mojang.blaze3d.systems.RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        } else com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
        com.mojang.blaze3d.systems.RenderSystem.setShader(() -> s);
        com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, first);
        com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(1, second);
        s.safeGetUniform("See").set(kind, 0f, 0f, 0f);
        com.mojang.blaze3d.vertex.BufferBuilder b = com.mojang.blaze3d.vertex.Tesselator.getInstance()
                .begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0);
        b.addVertex(1, -1, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(-1, 1, 0);
        com.mojang.blaze3d.vertex.MeshData mesh = b.build();
        if (counts != null) counts.begin();
        if (mesh != null) com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(mesh);
        if (counts != null) counts.end();
        if (over) com.mojang.blaze3d.systems.RenderSystem.blendFuncSeparate(rgbFrom, rgbTo, aFrom, aTo);
        com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, t0);
        com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(1, t1);
        if (blend) com.mojang.blaze3d.systems.RenderSystem.enableBlend(); else com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        if (depthTest) com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        com.mojang.blaze3d.systems.RenderSystem.viewport(VIEWPORT[0], VIEWPORT[1], VIEWPORT[2], VIEWPORT[3]);
    }

    /** The frame's colour into {@code to}. */
    private static boolean copyColour(Copy to, int colour, int w, int h) {
        if (!to.ensure(GL11.GL_RGBA8, w, h)) return fail("colour copy framebuffer incomplete");
        blit(colour, GL30.GL_COLOR_ATTACHMENT0, to.fbo, w, h, GL11.GL_COLOR_BUFFER_BIT);
        return true;
    }

    private static void blit(int texture, int attachment, int to, int w, int h, int bits) {
        if (source < 0) {
            source = GlStateManager.glGenFramebuffers();
            // read-only framebuffer: no draw buffer, or it is incomplete without a colour attachment (GL 3.3)
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, source);
            GL11.glDrawBuffer(GL11.GL_NONE);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source);
        GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, attachment, GL11.GL_TEXTURE_2D, texture, 0);
        GL11.glReadBuffer(attachment == GL30.GL_COLOR_ATTACHMENT0 ? GL30.GL_COLOR_ATTACHMENT0 : GL11.GL_NONE);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to);
        GL30.glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, bits, GL11.GL_NEAREST);
        GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, attachment, GL11.GL_TEXTURE_2D, 0, 0);
        GL11.glReadBuffer(GL11.GL_NONE);
    }

    /** The primary layer drew this frame ({@code true}) or had nothing to draw: whether the next frame copies. */
    public static void drew(boolean drew) {
        wanted = drew;
    }

    /** Whether the primary layer drew in the last frame. */
    static boolean wanted() { return wanted; }

    /** How this frame's translucent terrain was laid ({@link Mode#NONE}: no copies, or a secondary view). */
    static Mode mode() {
        return captured ? mode : Mode.NONE;
    }

    /** The opaque world's depth (both modes). */
    static int opaque() {
        return OPAQUE.texture;
    }

    /** The frame's see-through surfaces ({@link #GLASS}). */
    static int glass() {
        return GLASS.texture;
    }

    /** {@link Mode#FABULOUS}: vanilla's translucent target (colour X, alpha 1 − T, depth); null — none. */
    @Nullable
    static RenderTarget translucent() {
        return Minecraft.getInstance().levelRenderer.getTranslucentTarget();
    }

    /** End of the primary frame's layer: the next frame copies again only if wanted. */
    public static void endFrame() {
        started = captured = clouding = false;
    }

    private static boolean fail(String why) {
        broken = true;
        captured = started = false;
        Base.LOG.warn("Effects layer: {}; effects behind see-through blocks stay hidden by them", why);
        return false;
    }

    /** {@code describe} line part: the mode of the last frame. */
    static String describe() {
        return broken ? "broken" : mode.name().toLowerCase(java.util.Locale.ROOT) + (!DRAWN.last ? " (nothing drawn before translucent terrain)"
                : SURFACES.last ? "" : " (no see-through surface, looking every " + PROBE + " frames)");
    }

    /**
     * Samples drawn between {@code AFTER_BLOCK_ENTITIES} and {@code AFTER_TRANSLUCENT_BLOCKS} (translucent terrain, and
     * what Fast/Fancy draw there before it: solid particles, outlines), one query per frame in a small ring, read only when
     * available: never a wait for the GPU.
     */
    private static final class Drawn {
        private final int[] queries = new int[4];
        private final boolean[] pending = new boolean[4];
        private int next, active = -1;
        /** The newest available answer; true until there is one (copy rather than miss a surface). */
        private boolean last = true;

        /** Anything drawn in the newest frame whose answer is available. */
        boolean seen() {
            if (queries[0] == 0) return true;
            // newest first among the finished ones, older ones are dropped
            for (int k = 1; k <= queries.length; k++) {
                int i = Math.floorMod(next - k, queries.length);
                if (!pending[i]) continue;
                if (GL15.glGetQueryObjecti(queries[i], GL15.GL_QUERY_RESULT_AVAILABLE) == 0) continue;
                last = GL15.glGetQueryObjecti(queries[i], GL15.GL_QUERY_RESULT) != 0;
                for (int j = 0; j < queries.length; j++) {
                    int o = Math.floorMod(i - j, queries.length);
                    if (pending[o] && GL15.glGetQueryObjecti(queries[o], GL15.GL_QUERY_RESULT_AVAILABLE) != 0) pending[o] = false;
                }
                break;
            }
            return last;
        }

        void begin() {
            if (active >= 0) return;
            if (queries[0] == 0) GL15.glGenQueries(queries);
            // another query of this kind already running (another mod): no answer this frame, copies stay on
            if (GL15.glGetQueryi(GL33.GL_ANY_SAMPLES_PASSED, GL15.GL_CURRENT_QUERY) != 0) return;
            int i = next;
            // a slot still waiting for its answer is reused only after its answer (a full ring means the GPU is 4 frames behind)
            if (pending[i] && GL15.glGetQueryObjecti(queries[i], GL15.GL_QUERY_RESULT_AVAILABLE) == 0) return;
            GL15.glBeginQuery(GL33.GL_ANY_SAMPLES_PASSED, queries[i]);
            active = i;
        }

        void end() {
            if (active < 0) return;
            GL15.glEndQuery(GL33.GL_ANY_SAMPLES_PASSED);
            pending[active] = true;
            next = (active + 1) % queries.length;
            active = -1;
        }
    }

    /** Anything drawn between the stages, and partly covered pixels in the surface pass ({@link #surfaces}); clouds. */
    private static final Drawn DRAWN = new Drawn(), SURFACES = new Drawn(), CLOUDS = new Drawn();

    /** A frame-sized copy: texture and its draw framebuffer. */
    private static final class Copy {
        /** Texture name, its draw framebuffer, internal format and size; −1 — not made yet. */
        int texture = -1, fbo = -1, format, width, height;

        /** Texture of this format and size with its framebuffer; false — incomplete. */
        boolean ensure(int internal, int w, int h) {
            if (texture >= 0 && internal == format && w == width && h == height) return true;
            // earlier errors are not this stage's: drained once, before its first new copy, so the stage's check sees its own
            if (!fresh) for (int i = 0; i < 16 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) {}
            fresh = true;
            if (texture < 0) texture = GlStateManager._genTexture();
            if (fbo < 0) fbo = GlStateManager.glGenFramebuffers();
            format = internal;
            width = w;
            height = h;
            boolean depth = internal != GL11.GL_RGBA8;
            boolean stencil = internal == GL30.GL_DEPTH24_STENCIL8 || internal == GL30.GL_DEPTH32F_STENCIL8 || internal == GL30.GL_DEPTH_STENCIL;
            int type = !depth ? GL11.GL_UNSIGNED_BYTE : internal == GL30.GL_DEPTH24_STENCIL8 || internal == GL30.GL_DEPTH_STENCIL ? GL30.GL_UNSIGNED_INT_24_8
                    : internal == GL30.GL_DEPTH32F_STENCIL8 ? GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV : GL11.GL_FLOAT;
            int pixel = !depth ? GL11.GL_RGBA : stencil ? GL30.GL_DEPTH_STENCIL : GL11.GL_DEPTH_COMPONENT;
            GlStateManager._bindTexture(texture);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GlConst.GL_NEAREST);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, GlConst.GL_NEAREST);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
            GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, internal, w, h, 0, pixel, type, null);
            int read = GlStateManager._getInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, fbo);
            GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, depth ? GL30.GL_DEPTH_ATTACHMENT : GL30.GL_COLOR_ATTACHMENT0,
                    GlConst.GL_TEXTURE_2D, texture, 0);
            if (depth) {
                GL11.glDrawBuffer(GL11.GL_NONE);
                GL11.glReadBuffer(GL11.GL_NONE);
            }
            boolean ok = GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) == GlConst.GL_FRAMEBUFFER_COMPLETE;
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            return ok;
        }
    }
}
