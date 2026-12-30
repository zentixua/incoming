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
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.nuclear.NukeBallSurface;
import ua.zentix.incoming.client.nuclear.NukeLight;
import ua.zentix.scene.view.FxViews;
import ua.zentix.scene.view.OpenAir;
import ua.zentix.scene.view.SceneDepth;
import ua.zentix.scene.view.ShaderPack;

import java.nio.FloatBuffer;

/**
 * Nuclear light on the frame, before the matter engine and the layer's quads: fireballs ({@code fx_nuke_ball}: a picture of their own,
 * which the engine and the quads take too), then flames of a burning city on its surfaces, the balls' light on the world and in the eye and the frame's one
 * exposure under the flash ({@code fx_nuke}). The cloud, its stem and the smoke of the fires are the matter engine's.
 */
public final class NukePass {
    private NukePass() {}

    /** A storm's map of fires ({@code pall.glsl}: fire storm). */
    public static final class Fire {
        public final Matrix4f params = new Matrix4f().zero();
        /** Ground zero from the eye. */
        public final Vector3f at = new Vector3f();
        /** The map, four floats a cell, {@code side} cells wide; it is uploaded when its source or version changes. */
        @Nullable public float[] map;
        public int side, version;
        @Nullable public Object source;

        public void clear() { params.zero(); map = null; source = null; side = 0; }

        boolean on() { return params.m00() > 0 && map != null && side > 0 && map.length >= side * side * 4; }
    }

    /** One frame's. Colours and lights are linear, a white wall at noon 1, unless said otherwise. */
    public static final class Frame {
        /** Balls drawn, the farthest detonation first, a column each ({@code nuke.glsl}); light of the ball's surface and its temperature, K. */
        public final Matrix4f at = new Matrix4f().zero(), look = new Matrix4f().zero(), glow = new Matrix4f().zero();
        public int drawn;
        /** Balls and caps that light the world: place from the eye and radius; light at the surface as the frame shows it, and the air's extinction, 1/block. */
        public final Matrix4f balls = new Matrix4f().zero(), ballLight = new Matrix4f().zero();
        /** The ground under each of them, height from the eye. */
        public final Vector4f ballUnder = new Vector4f();
        /** Ceiling of each one's light on the world, 0: none. */
        public final Vector4f ballHeld = new Vector4f();
        /** The dust each one's light comes through ({@code UnderDust}), and the height of the ground at the eye from it. */
        public final Matrix4f ballDust = new Matrix4f().zero();
        public float ballGround;
        public boolean ballsLit;
        public final Fire fire0 = new Fire(), fire1 = new Fire();
        /** Exposure of the frame, and of a glowing body in it. */
        public float exposure = 1, bodyExposure = 1;
        /** Haze, clean air and weather at the eye, 1/block, and one over the haze's height ({@code pall.glsl}: pallAir); the sky and the fog as shown, with the render distance. */
        public final Vector4f air = new Vector4f(), airFog = new Vector4f(0, 0, 0, 1);
        public final Vector3f airSky = new Vector3f();
        /** Way to the sun, its light and the sky's. */
        public final Vector3f sun = new Vector3f(0, 1, 0), sunLight = new Vector3f(), skyLight = new Vector3f();
        public float day;
        /** Daylight multiplier, day's share for the eye's veil, amber dome; way to the brightest detonation. */
        public final Vector4f flash = new Vector4f(1, 0, 0, 0);
        public final Vector3f amber = new Vector3f(0, 1, 0);
        /** Light of the open sky on a white block, on screen; Minecraft's shade of faces: top, bottom, north, west. */
        public final Vector3f openSky = new Vector3f(1);
        public final Vector4f faceShade = new Vector4f(1, .5f, .8f, .6f);

        /** Nothing of detonations: what the pass is prepared with. */
        public void clear() { drawn = 0; at.zero(); look.zero(); glow.zero(); balls.zero(); ballLight.zero(); ballUnder.zero(); ballHeld.zero(); ballDust.zero(); ballsLit = false; fire0.clear(); fire1.clear(); flash.set(1, 0, 0, 0); }
    }

    static final Frame NONE = new Frame();
    private static final Matrix4f ZERO = new Matrix4f().zero();
    @Nullable static ShaderInstance ball, frame;

    private static final Matrix4f INVERSE = new Matrix4f();
    private static final Vector3f FORWARD = new Vector3f();
    private static final int[] VIEWPORT = new int[4];
    private static Targets targets = new Targets();
    private static GpuTimer GPU = new GpuTimer(), SHADE = new GpuTimer();
    @Nullable static ShaderInstance hand;
    /** This frame's lights for the hand, which the game draws after the layer; null: nothing lights it. */
    @Nullable private static Frame forHand;
    private static final int[] FIRE = {-1, -1}, FIRE_VERSION = new int[2], FIRE_SIDE = new int[2], FIRE_NOW = {-1, -1};
    private static final Object[] FIRE_SOURCE = new Object[2];
    private static int blank = -1;
    @Nullable private static FloatBuffer fires;

    /** Pictures of one view. */
    private static final class Targets {
        int picture = -1, buffer = -1, copy = -1, bare = -1, w, h, copyW, copyH; boolean broken;

        boolean ready(int w, int h) {
            if (picture >= 0 && w == this.w && h == this.h) return !broken;
            int before = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            if (picture < 0) { picture = texture(GlConst.GL_LINEAR); buffer = GlStateManager.glGenFramebuffers(); }
            this.w = w; this.h = h;
            GlStateManager._bindTexture(picture);
            GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, w, h, 0, GL11.GL_RGBA, GL11.GL_FLOAT, null);
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, buffer);
            GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, picture, 0);
            broken = GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) != GlConst.GL_FRAMEBUFFER_COMPLETE;
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, before);
            if (broken) Incoming.LOG.error("Nuclear light: picture {}×{} not created, no fireball", w, h);
            return !broken;
        }

        /** The frame as it is, to write its lit pixels from. */
        boolean copied() {
            int w = VIEWPORT[0] + VIEWPORT[2], h = VIEWPORT[1] + VIEWPORT[3]; if (w <= 0 || h <= 0) return false;
            if (copy < 0) copy = texture(GlConst.GL_NEAREST);
            GlStateManager._bindTexture(copy);
            if (w != copyW || h != copyH) GlStateManager._texImage2D(GlConst.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, copyW = w, copyH = h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, null);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);
            return true;
        }

        void close() {
            if (picture >= 0) GlStateManager._deleteTexture(picture);
            if (buffer >= 0) GlStateManager._glDeleteFramebuffers(buffer);
            if (copy >= 0) GlStateManager._deleteTexture(copy);
            if (bare >= 0) GlStateManager._glDeleteFramebuffers(bare);
            picture = buffer = copy = bare = -1;
        }
    }

    /** What a secondary view keeps of its own ({@link FxViews}). */
    public static final class ViewState {
        private Targets its = new Targets();
        private GpuTimer time = new GpuTimer(), shade = new GpuTimer();
        private final BallShadow.ViewState shadows = new BallShadow.ViewState();
        private final BallHalf.ViewState half = new BallHalf.ViewState();

        void swap() { Targets t = targets; targets = its; its = t; GpuTimer g = GPU; GPU = time; time = g; g = SHADE; SHADE = shade; shade = g; shadows.swap(); half.swap(); }

        void close() { its.close(); time.close(); shade.close(); shadows.close(); half.close(); }
    }

    static int texture(int filter) {
        int t = GlStateManager._genTexture(); GlStateManager._bindTexture(t);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, filter);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MAG_FILTER, filter);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GlConst.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GlConst.GL_CLAMP_TO_EDGE);
        return t;
    }

    /** Balls of the frame drawn last: light in display values and what they pass, before the world behind each pixel. */
    static int picture() { return targets.picture; }

    /** That picture in the view of the player, if this frame drew one, 0: none. */
    public static int seen() { return seen && targets.picture > 0 ? targets.picture : 0; }

    private static boolean seen;

    static void seen(boolean drawn) { seen = drawn; }

    /** A new frame of the player: nothing lights the hand yet. */
    static void frame() { seen = false; forHand = null; }

    /** The fire map of storm {@code k} in this frame, −1: none. */
    static int fire(int k) { return FIRE_NOW[k]; }

    static void second() { GPU.second(); SHADE.second(); }

    /** For the log: what the shadows of a ball have of the land. */
    public static String land() { return BallGround.ready(); }

    public static String describe() { return String.format(java.util.Locale.ROOT, "nuclear light %.3f ms (longest %.3f, %d frames), of it shadows %.3f ms (longest %.3f), %s", GPU.lastMean, GPU.lastMax, GPU.lastFrames,
            SHADE.lastMean, SHADE.lastMax, BallShadow.describe()); }

    /**
     * @param scene world distance behind each pixel ({@link SceneDepth})
     * @param haze  the air's extinction and the frame's fog
     */
    static boolean draw(Frame f, int scene, Matrix4f view, Matrix4f projection, Vec3 eye, float partial, Vector4f haze) {
        forHand = null;
        ShaderInstance b = ball, c = frame; if (b == null || c == null || scene < 0) return false;
        Minecraft mc = Minecraft.getInstance();
        if (!targets.ready(FxViews.width(mc.getMainRenderTarget().width), FxViews.height(mc.getMainRenderTarget().height))) return false;
        new Matrix4f(projection).mul(view).invert(INVERSE); view.positiveZ(FORWARD).negate();
        int none = blank(), fire0 = fire(0, f.fire0), fire1 = fire(1, f.fire1), timing = GPU.begin();
        int before = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING); GL11.glGetIntegerv(GL11.GL_VIEWPORT, VIEWPORT);
        RenderSystem.disableDepthTest(); RenderSystem.depthMask(false); RenderSystem.disableBlend(); RenderSystem.colorMask(true, true, true, true);

        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, targets.buffer); RenderSystem.viewport(0, 0, targets.w, targets.h);
        RenderSystem.setShaderTexture(0, scene); rays(b); places(b, f);
        b.safeGetUniform("NukeGlow").set(f.glow); b.safeGetUniform("NukeExposure").set(f.exposure, f.bodyExposure);
        b.safeGetUniform("PallAir").set(f.air.x, f.air.y, f.air.z, f.air.w); b.safeGetUniform("PallAirSky").set(f.airSky.x, f.airSky.y, f.airSky.z);
        b.safeGetUniform("PallAirFog").set(f.airFog.x, f.airFog.y, f.airFog.z, f.airFog.w); b.safeGetUniform("PallSun").set(f.sun.x, f.sun.y, f.sun.z);
        b.safeGetUniform("PallSunLight").set(f.sunLight.x, f.sunLight.y, f.sunLight.z); b.safeGetUniform("PallSkyLight").set(f.skyLight.x, f.skyLight.y, f.skyLight.z);
        int part = begun(BallTimes.BALL);
        CardNames.open("itself");
        quad(b, true);
        CardNames.close();
        BallTimes.BALL.end(part);
        FrameChain.mark("ball");

        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, before); RenderSystem.viewport(VIEWPORT[0], VIEWPORT[1], VIEWPORT[2], VIEWPORT[3]);
        BallShadow.none();
        if ((f.ballsLit || f == NONE) && mc.level != null) {
            int shade = SHADE.begin();
            BallShadow.draw(f, scene, INVERSE, FORWARD, mc.level, eye, partial, targets.w, targets.h);
            SHADE.end(shade);
            // the warm-up: the hand's program is made here too, not at the flash
            if (f == NONE && hand != null && BallShadow.spare() > 0) {
                GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, BallShadow.spare()); RenderSystem.viewport(0, 0, 4, 4);
                RenderSystem.setShaderTexture(1, scene); RenderSystem.setShaderTexture(9, none); BallShadow.bind(hand, none); PallAir.bind(hand, false);
                quad(hand, false);
            }
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, before); RenderSystem.viewport(VIEWPORT[0], VIEWPORT[1], VIEWPORT[2], VIEWPORT[3]);
        }
        // the air's light is read before the card's work is timed: the card waits for the processor there
        long from = BallTimes.now();
        CardNames.open("air read");
        boolean open = f.ballsLit && mc.level != null && OpenAir.update(mc.level, eye) && BallTimes.way != BallTimes.Way.OPEN;
        CardNames.close();
        BallTimes.took(BallTimes.AIR, from);
        // Minecraft's light map, unit 2
        mc.gameRenderer.lightTexture().turnOnLightLayer();
        BallHalf.none();
        if ((f.ballsLit || f == NONE) && BallHalf.ready()) {
            part = begun(BallTimes.HALF);
            ShaderInstance l = BallHalf.light, o = BallHalf.sort;
            RenderSystem.setShaderTexture(1, scene);
            rays(l); rays(o); light(l, f, f.balls); world(l, f, haze); BallShadow.bind(l, none); PallAir.bind(l, open); SceneDepth.bindSee(l); SceneDepth.bindSee(o);
            l.safeGetUniform("PallFlash").set(f.flash.x, f.flash.y, f.flash.z, f.flash.w);
            BallHalf.draw(scene, targets.w, targets.h);
            // the warm-up has made its programs; nothing lights that frame
            if (!f.ballsLit) BallHalf.none();
            BallTimes.HALF.end(part);
            GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, before); RenderSystem.viewport(VIEWPORT[0], VIEWPORT[1], VIEWPORT[2], VIEWPORT[3]);
        }
        FrameChain.mark("light: half");
        // blending only attenuates: where a ball brightens the world the pass writes the whole pixel
        part = begun(BallTimes.COPY);
        CardNames.open("copy of the frame");
        boolean lit = f.ballsLit && targets.copied();
        CardNames.close();
        BallTimes.COPY.end(part);
        if (!lit) BallHalf.none();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.SRC_ALPHA, GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        RenderSystem.setShaderTexture(0, targets.picture); RenderSystem.setShaderTexture(1, scene);
        RenderSystem.setShaderTexture(3, fire0 >= 0 ? fire0 : none); RenderSystem.setShaderTexture(4, fire1 >= 0 ? fire1 : none); RenderSystem.setShaderTexture(9, lit ? targets.copy : none);
        mc.gameRenderer.lightTexture().turnOnLightLayer();
        frame(c, f, fire0 >= 0, fire1 >= 0, lit, none, open);
        light(c, f, lit ? f.balls : ZERO); world(c, f, haze); BallHalf.rest(c, none);
        if (lit && !FxViews.secondary() && NukeLight.day() > 0) {
            part = begun(BallTimes.METER);
            CardNames.open("light meter");
            boolean away = BallTimes.way != BallTimes.Way.NO_METER && BallMeter.ask(c, f, targets.w, targets.h);
            CardNames.close();
            BallTimes.METER.end(part);
            if (away) back(before);
        } else if (f == NONE && !FxViews.secondary()) { BallMeter.prepare(c, f, targets.w, targets.h); back(before); }
        part = begun(BallTimes.FRAME);
        CardNames.open("composite");
        quad(c, false);
        if (BallHalf.drawn() || f == NONE && BallHalf.ready()) {
            ShaderInstance s = BallHalf.even;
            frame(s, f, fire0 >= 0, fire1 >= 0, lit, none, open);
            s.safeGetUniform("PallBalls").set(lit ? f.balls : ZERO); s.safeGetUniform("PallBallLight").set(f.ballLight);
            // the warm-up lays a clear picture: its programs are made, the frame stays
            if (f == NONE) for (int i : EVEN) RenderSystem.setShaderTexture(i, none); else BallHalf.bind();
            quad(s, false);
        }
        CardNames.close();
        BallTimes.FRAME.end(part);
        mc.gameRenderer.lightTexture().turnOffLightLayer();
        forHand = lit && !FxViews.secondary() && !ShaderPack.on() ? f : null;
        RenderSystem.enableDepthTest(); GPU.end(timing);
        return true;
    }

    /**
     * The balls' light on the first-person hand ({@code ItemInHandMixin}): vanilla draws it after the layer, alone in a cleared depth buffer; under a shader pack it is in the world and
     * lit with it. {@code modelView} and {@code projection} are the hand's own.
     */
    public static void hand(Matrix4f modelView, Matrix4f projection) {
        Frame f = forHand; ShaderInstance s = hand; forHand = null;
        if (f == null || s == null || Minecraft.getInstance().level == null) return;
        FrameChain.mark("game's hand");
        int unit = GlStateManager._getActiveTexture();
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, VIEWPORT);
        int timed = BallTimes.HAND.begin();
        CardNames.open("hand, copy of the frame");
        boolean copied = targets.copied();
        CardNames.close();
        if (!copied) return;
        new Matrix4f(projection).mul(modelView).invert(INVERSE);
        RenderSystem.disableDepthTest(); RenderSystem.depthMask(false); RenderSystem.disableBlend();
        RenderSystem.setShaderTexture(1, Minecraft.getInstance().getMainRenderTarget().getDepthTextureId()); RenderSystem.setShaderTexture(9, targets.copy);
        film(s); BallShadow.bind(s, blank());
        s.safeGetUniform("InvViewProj").set(INVERSE); s.safeGetUniform("PallBalls").set(f.balls); s.safeGetUniform("PallBallLight").set(f.ballLight); s.safeGetUniform("BallDust").set(f.ballDust); s.safeGetUniform("BallGround").set(f.ballGround); s.safeGetUniform("BallHeld").set(f.ballHeld.x, f.ballHeld.y, f.ballHeld.z, f.ballHeld.w);
        // the light Minecraft drew the hand in: the eye's own cell
        Minecraft mc = Minecraft.getInstance();
        BlockPos eye = BlockPos.containing(mc.gameRenderer.getMainCamera().getPosition());
        int lit = mc.gameRenderer.lightTexture().lightPixels.getPixelRGBA(mc.level.getBrightness(LightLayer.BLOCK, eye), mc.level.getBrightness(LightLayer.SKY, eye));
        s.safeGetUniform("PallOpenSky").set(Math.max(.1f, (lit & 0xFF) / 255f), Math.max(.1f, (lit >> 8 & 0xFF) / 255f), Math.max(.1f, (lit >> 16 & 0xFF) / 255f));
        s.safeGetUniform("PallFaceShade").set(f.faceShade.x, f.faceShade.y, f.faceShade.z, f.faceShade.w);
        s.safeGetUniform("PallFlash").set(f.flash.x, f.flash.y, f.flash.z, f.flash.w);
        PallAir.bind(s, true);
        // the frame without its depth, which this pass reads
        int before = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (targets.bare < 0) targets.bare = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, targets.bare);
        GlStateManager._glFramebufferTexture2D(GlConst.GL_FRAMEBUFFER, GlConst.GL_COLOR_ATTACHMENT0, GlConst.GL_TEXTURE_2D, Minecraft.getInstance().getMainRenderTarget().getColorTextureId(), 0);
        if (GlStateManager.glCheckFramebufferStatus(GlConst.GL_FRAMEBUFFER) == GlConst.GL_FRAMEBUFFER_COMPLETE) { CardNames.open("hand"); quad(s, false); CardNames.close(); }
        GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, before);
        PallAir.unbind(); GlStateManager._activeTexture(unit);
        RenderSystem.depthMask(true); RenderSystem.enableDepthTest(); RenderSystem.defaultBlendFunc();
        BallTimes.HAND.end(timed);
        FrameChain.mark("light: hand");
    }

    /** How the lit world is brought to the screen: a pack's frame has its film curve on it. By night and with the flash off both as they were. */
    private static void film(ShaderInstance s) { float day = (float) NukeLight.day(); s.safeGetUniform("BallFilm").set(ShaderPack.on() ? day : 0, day); }

    /** From a picture of its own to the frame, to be laid over it. */
    private static void back(int frame) { GlStateManager._glBindFramebuffer(GlConst.GL_FRAMEBUFFER, frame); RenderSystem.viewport(VIEWPORT[0], VIEWPORT[1], VIEWPORT[2], VIEWPORT[3]); RenderSystem.enableBlend(); }

    /** A part's time on the card, of the player's own view. */
    private static int begun(GpuTimer part) { return FxViews.secondary() ? -1 : part.begin(); }

    /** Half pictures and their sort, by unit. */
    private static final int[] EVEN = {2, 5, 7};

    /** The balls and their light. */
    private static void light(ShaderInstance s, Frame f, Matrix4f balls) {
        s.safeGetUniform("PallBalls").set(balls); s.safeGetUniform("PallBallLight").set(f.ballLight); s.safeGetUniform("BallDust").set(f.ballDust); s.safeGetUniform("BallGround").set(f.ballGround);
        s.safeGetUniform("BallHeld").set(f.ballHeld.x, f.ballHeld.y, f.ballHeld.z, f.ballHeld.w);
    }

    /** What the game lights the world with, and the air before it ({@code ball_face.glsl}). */
    private static void world(ShaderInstance s, Frame f, Vector4f haze) {
        s.safeGetUniform("Haze").set(haze.x, haze.y, haze.z, haze.w);
        s.safeGetUniform("PallOpenSky").set(f.openSky.x, f.openSky.y, f.openSky.z); s.safeGetUniform("PallFaceShade").set(f.faceShade.x, f.faceShade.y, f.faceShade.z, f.faceShade.w);
    }

    /** What both programs that write the frame need ({@code nuke_frame.glsl}). */
    private static void frame(ShaderInstance s, Frame f, boolean fire0, boolean fire1, boolean lit, int none, boolean open) {
        rays(s); places(s, f);
        s.safeGetUniform("PallFire0").set(fire0 ? f.fire0.params : ZERO); s.safeGetUniform("PallFire1").set(fire1 ? f.fire1.params : ZERO);
        s.safeGetUniform("PallFireAt0").set(f.fire0.at.x, f.fire0.at.y, f.fire0.at.z); s.safeGetUniform("PallFireAt1").set(f.fire1.at.x, f.fire1.at.y, f.fire1.at.z);
        s.safeGetUniform("PallFlash").set(f.flash.x, f.flash.y, f.flash.z, f.flash.w); s.safeGetUniform("PallAmber").set(f.amber.x, f.amber.y, f.amber.z);
        film(s); BallShadow.bind(s, none); PallAir.bind(s, lit && open); SceneDepth.bindSee(s);
    }

    private static void rays(ShaderInstance s) { s.safeGetUniform("InvViewProj").set(INVERSE); s.safeGetUniform("PallForward").set(FORWARD.x, FORWARD.y, FORWARD.z); }

    /** Balls before the layer's quads and probes ({@code nuke.glsl}: nukeThrough). */
    static void places(ShaderInstance s, Frame f) { s.safeGetUniform("NukeAt").set(f.at); s.safeGetUniform("NukeLook").set(f.look); }

    static void quad(ShaderInstance s, boolean surface) {
        RenderSystem.setShader(() -> s);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0); b.addVertex(1, -1, 0); b.addVertex(1, 1, 0); b.addVertex(-1, 1, 0);
        MeshData mesh = b.build(); if (mesh == null) return;
        s.setDefaultUniforms(VertexFormat.Mode.QUADS, RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), Minecraft.getInstance().getWindow()); FxViews.screenSize(s);
        s.apply(); if (surface) NukeBallSurface.bind(s);
        BufferUploader.draw(mesh); s.clear(); if (surface) NukeBallSurface.unbind();
    }

    private static int blank() {
        if (blank < 0) { blank = texture(GlConst.GL_NEAREST); GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, 1, 1, 0, GL11.GL_RGBA, GL11.GL_FLOAT, new float[4]); }
        return blank;
    }

    /** Map {@code f} on the card, −1: none. */
    private static int fire(int k, Fire f) {
        FIRE_NOW[k] = -1; if (!f.on()) return -1;
        if (FIRE[k] < 0) {
            FIRE[k] = texture(GlConst.GL_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_BORDER);
            GlStateManager._texParameter(GlConst.GL_TEXTURE_2D, GlConst.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_BORDER);
        }
        if (f.source != FIRE_SOURCE[k] || f.version != FIRE_VERSION[k] || f.side != FIRE_SIDE[k]) {
            int n = f.side * f.side * 4;
            if (fires == null || fires.capacity() < n) { if (fires != null) MemoryUtil.memFree(fires); fires = MemoryUtil.memAllocFloat(n); }
            fires.clear(); fires.put(f.map, 0, n).flip();
            GlStateManager._bindTexture(FIRE[k]);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0); GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0); GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, f.side, f.side, 0, GL11.GL_RGBA, GL11.GL_FLOAT, fires); GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            FIRE_SOURCE[k] = f.source; FIRE_VERSION[k] = f.version; FIRE_SIDE[k] = f.side;
        }
        return FIRE_NOW[k] = FIRE[k];
    }
}
