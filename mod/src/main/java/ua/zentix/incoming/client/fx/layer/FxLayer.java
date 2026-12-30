package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import ua.zentix.incoming.Incoming;
import ua.zentix.scene.Scene;
import ua.zentix.scene.view.LateWeather;
import ua.zentix.scene.view.LodDepth;
import ua.zentix.scene.view.OwnShader;
import ua.zentix.scene.view.SceneDepth;
import ua.zentix.scene.view.SeeThrough;
import ua.zentix.scene.view.ShaderPack;
import ua.zentix.incoming.client.far.FarBlasts;
import ua.zentix.incoming.client.far.FarRenderer;
import ua.zentix.scene.light.PackAir;
import ua.zentix.scene.light.Sight;
import ua.zentix.incoming.client.aim.SightPass;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.incoming.client.far.SmokeTubes;
import ua.zentix.incoming.client.fx.smoke.SmokeClock;
import ua.zentix.incoming.client.fx.particle.FxPool;
import ua.zentix.incoming.client.matter.MatterPass;
import ua.zentix.incoming.client.nuclear.NukePall;
import ua.zentix.incoming.client.nuclear.NukeRings;
import ua.zentix.incoming.client.nuclear.NukeWater;
import ua.zentix.incoming.client.render.FarDraw;
import ua.zentix.scene.light.WorldLight;
import ua.zentix.scene.view.FxViews;

import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Effects layer: smoke, dust, fire, sparks, flashes ({@link FxPool}) and all far rendering ({@link FarRenderer}, with
 * tiles of far models) — in one pass after the world ({@code AFTER_LEVEL}), as quads sorted from far to near by true
 * distance ({@link FxQuads}). The vanilla particle engine cannot do this: the layer has one queue without sorting, and
 * whichever was born later is on top (a launch smoke 10 blocks away would otherwise sit behind strike columns hundreds
 * of blocks away), and the far picture after the world would lie over the near smoke. Under Iris shaders this stage
 * runs after the shader pack passes, like the nuclear picture: its fog does not consume the far part.
 * <p>
 * Depth: a hardware test (terrain nearer closes it, writes are off — transparent), and also the distance to the world
 * behind the pixel ({@link SceneDepth}, with Distant Horizons depth): a puff melts softly entering the ground and
 * vanishes behind DH LODs. Glare and veil at the eye — by the share of its source visible in the frame ({@link
 * SourceProbes}, by the same distance to the world). Blending is one — with premultiplied alpha ({@code ONE,
 * ONE_MINUS_SRC_ALPHA}): smoke occludes and glows, sparks and halos only glow. World light — by the light map and the
 * light of fireballs ({@link FxLights}), Minecraft's fog — captured until the end of the frame (vanilla fog is turned
 * off for it). Glow of fire, fireball, flash and torch — {@link FxBloom}.
 */
public final class FxLayer {
    /** Light map at open sky and the tint correction of its sky share ({@code FxSkyFix}) — per frame. */
    private static final Vector3f SKY_MAP = new Vector3f(), SKY_FIX = new Vector3f();
    private static final FxQuads QUADS = new FxQuads();
    private static final FxLights LIGHTS = new FxLights();
    private static final SourceProbes PROBES = new SourceProbes();
    private static FxFrame.Fog FOG = new FxFrame.Fog();
    private static final Vector4f HAZE = new Vector4f();
    private static final Matrix4f VIEW_PROJECTION = new Matrix4f(), VIEW = new Matrix4f();
    private static final FrustumIntersection FRUSTUM = new FrustumIntersection();
    /** Draws every quad; {@link LayerPrograms#plain}, null: that one draws these too. */
    @Nullable
    private static ShaderInstance shader, plain;
    /**
     * Passes of the layer run once unseen with these shaders ({@link #rehearse}), one a frame from world entry: a program's first draw
     * links it and sets up driver buffers and targets — on a laptop 35 ms in the frame of the first distant blast for the quads alone.
     */
    private static int rehearsed;
    /** The passes in turn: the quads and a source's probe; smoke at half resolution; the glow; light on the world; the balls; the mist round them; the ring on water. */
    private static final int QUADS_PASS = 0, HALF_PASS = 1, GLOW_PASS = 2, HEAT_PASS = 3, NUKE_PASS = 4, RINGS_PASS = 5, WATER_PASS = 6, SIGHT_PASS = 7, PASSES = 8;
    /** The programs each pass drew with; a pass runs again when another mod has replaced one of them ({@link OwnShader}). By pass, for a driver may make a program anew for another target. */
    private static final List<Map<OwnShader, Integer>> DREW = Stream.generate(() -> (Map<OwnShader, Integer>) new HashMap<OwnShader, Integer>()).limit(PASSES).toList();
    /** The pass that ran again last: the next search begins behind it. */
    private static int repeated;

    /**
     * Layer frame time on the render thread (collection, sorting, submission) per second: the sum, the longest; the
     * longest of the frames without a garbage collection pause, and the thread's CPU time in it; frames with a
     * collection; last second, ms.
     */
    private static long frameNanos, frameMax, cleanMax, cleanCpu;
    private static int frames, ticks, collected, lastQuads;
    private static double lastMean, lastMax, lastClean, lastCleanCpu;
    private static int lastCollected;
    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();
    /**
     * Collectors that stop the JVM (in ZGC and Shenandoah — “… Pauses”; “… Cycles” run alongside the program).
     */
    private static final GarbageCollectorMXBean[] PAUSES = ManagementFactory.getGarbageCollectorMXBeans().stream()
            .filter(b -> !b.getName().contains("Cycles")).toArray(GarbageCollectorMXBean[]::new);

    private FxLayer() {}

    static { SceneDepth.tells = Boolean.getBoolean("incoming.nukeDiag"); }

    /** Mod bus: layer shaders and scene depth (again on resource reload). */
    public static void registerShaders(RegisterShadersEvent e) {
        try {
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx"), FxQuads.FORMAT, LayerUnits.ALL), s -> {
                shader = s;
                rehearsed = 0;
                OwnShader.warmed = false;
                DREW.forEach(Map::clear);
            });
        } catch (IOException ex) {
            shader = null;
            Incoming.LOG.error("Effects layer shader failed to load: no smoke, fire, mushroom cloud or far rendering", ex);
        }
        try {
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_plain"), FxQuads.FORMAT, LayerUnits.ALL), s -> plain = s);
        } catch (IOException ex) {
            plain = null;
            Incoming.LOG.error("Effects layer shader without smoke tubes failed to load: the other one draws all, slower", ex);
        }
        try {
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_probe"), SourceProbes.FORMAT, LayerUnits.ALL), s -> SourceProbes.shader = s);
        } catch (IOException ex) {
            SourceProbes.shader = null;
            Incoming.LOG.error("Source probe shader failed to load: glare of hidden distant fire is not dimmed", ex);
        }
        try {
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_rings"), DefaultVertexFormat.POSITION, LayerUnits.ALL), RingPass::loaded);
        } catch (IOException ex) {
            RingPass.shader = null;
            Incoming.LOG.error("Condensation ring shader failed to load: no mist round a nuclear burst", ex);
        }
        try {
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_water"), DefaultVertexFormat.POSITION, LayerUnits.ALL), s -> WaterDecal.shader = s);
        } catch (IOException ex) {
            WaterDecal.shader = null;
            Incoming.LOG.error("Water decal shader failed to load: no dark blast ring on water", ex);
        }
        try {
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_nuke_ball"), DefaultVertexFormat.POSITION, LayerUnits.ALL), s -> NukePass.ball = s);
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_nuke"), DefaultVertexFormat.POSITION, LayerUnits.ALL), s -> NukePass.frame = s);
        } catch (IOException ex) {
            NukePass.ball = NukePass.frame = null;
            Incoming.LOG.error("Nuclear light shaders failed to load: no fireball, no light of it on the world", ex);
        }
        try {
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_nuke_shadow"), DefaultVertexFormat.POSITION, LayerUnits.ALL), s -> BallShadow.rays = s);
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_nuke_soft"), DefaultVertexFormat.POSITION, LayerUnits.ALL), s -> BallShadow.soft = s);
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_nuke_hand"), DefaultVertexFormat.POSITION, LayerUnits.ALL), s -> NukePass.hand = s);
        } catch (IOException ex) {
            BallShadow.rays = BallShadow.soft = null;
            Incoming.LOG.error("Shaders of the nuclear ball's shadows failed to load: its light has none", ex);
        }
        try {
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_heat"), DefaultVertexFormat.POSITION, LayerUnits.ALL), s -> HeatPass.shader = s);
        } catch (IOException ex) {
            HeatPass.shader = null;
            Incoming.LOG.error("Heat pass shader failed to load: no light of blasts and fire on the world, no heat shimmer", ex);
        }
        try {
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_heat_shadow"), DefaultVertexFormat.POSITION, LayerUnits.ALL), s -> HeatPass.shadowShader = s);
        } catch (IOException ex) {
            HeatPass.shadowShader = null;
            Incoming.LOG.error("Heat pass shadow shader failed to load: fire light on the world without shadows", ex);
        }
        try {
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_bloom_down"), DefaultVertexFormat.POSITION, LayerUnits.ALL), s -> FxBloom.down = s);
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_bloom_up"), DefaultVertexFormat.POSITION, LayerUnits.ALL), s -> FxBloom.up = s);
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_bloom_gather"), DefaultVertexFormat.POSITION, LayerUnits.ALL), s -> FxBloom.gather = s);
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_bloom"), DefaultVertexFormat.POSITION, LayerUnits.ALL), s -> FxBloom.out = s);
        } catch (IOException ex) {
            FxBloom.down = FxBloom.up = FxBloom.gather = FxBloom.out = null;
            Incoming.LOG.error("Effects bloom shaders failed to load: fire, flashes and rocket flames without bloom", ex);
        }
        try {
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_half_depth"), DefaultVertexFormat.POSITION, LayerUnits.ALL), s -> HalfPass.depthShader = s);
            e.registerShader(new OwnShader(e.getResourceProvider(), Incoming.id("fx_half_composite"), DefaultVertexFormat.POSITION, LayerUnits.ALL), s -> HalfPass.composite = s);
        } catch (IOException ex) {
            HalfPass.depthShader = HalfPass.composite = null;
            Incoming.LOG.error("Half-resolution smoke shaders failed to load: smoke at full resolution", ex);
        }
    }

    /** GPU time of the whole layer: water decal, pall, probes, quads. */
    private static GpuTimer GPU = new GpuTimer();
    /** Heat shimmer and fire light pass ({@link HeatPass}) on the GPU — inside {@link #GPU}. */
    private static GpuTimer HEAT = new GpuTimer();

    /** Once per client tick (not while paused): the per-second frame time summary. */
    public static void tick() {
        if (++ticks >= 20) {
            lastMean = frames > 0 ? frameNanos / 1e6 / frames : 0;
            lastMax = frameMax / 1e6;
            lastClean = cleanMax / 1e6;
            lastCleanCpu = cleanCpu / 1e6;
            lastCollected = collected;
            NukePass.second();
            RingPass.second();
            GPU.second();
            HEAT.second();
            FxBloom.second();
            LayerTimes.second();
            frameNanos = frameMax = cleanMax = cleanCpu = 0;
            frames = ticks = collected = 0;
        }
    }

    public static void render(RenderLevelStageEvent e) {
        // before and after translucent terrain: the opaque world and the see-through surfaces for the layer to look through them
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            // under a shader pack this stage draws into the pack's own buffers: there the flames wait for the finished frame
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES && !ShaderPack.on()) Scene.painted(e);
            if (!FxViews.secondary(e.getCamera()) && !FxViews.secondary()) SeeThrough.capture(e);
            return;
        }
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES && e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        if (FxViews.secondary(e.getCamera())) {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                FxViews.capture(e);
                if (!FxViews.skipped()) captureFog();
            } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                FxViews.saveTarget();
                try {
                    RenderLevelStageEvent view = FxViews.event(e);
                    if (view != null) {
                        if (!ua.zentix.incoming.client.nuclear.ClientNuclear.isEmpty())
                            ua.zentix.incoming.client.nuclear.NukeRenderer.renderView(view);
                        if (ShaderPack.on()) Scene.painted(view);
                        draw(view);
                        ua.zentix.incoming.client.nuclear.NukeRenderer.renderRainView(view);
                    }
                    if (!FxViews.skipped()) ua.zentix.incoming.client.render.PlumeRenderer.endFrame();
                } finally {
                    FxViews.restoreTarget();
                    FxViews.end();
                }
            }
            return;
        }
        FxViews.resumePrimary();
        // Minecraft itself calls this stage (not the section rendering that Sodium replaces); the fog is already the
        // world's fog
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            captureFog();
            return;
        }
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        try {
            if (ShaderPack.on()) Scene.painted(e);
            draw(e);
        } finally {
            SeeThrough.endFrame();
            LodDepth.endFrame();
            LateWeather.draw(e);
            ua.zentix.incoming.client.render.PlumeRenderer.endFrame();
        }
    }

    /** The frame's fog colour (on screen, rgba), captured at {@code AFTER_ENTITIES}: vanilla's sky fog colour, the airlight before distant matter ({@code NukePall}). */
    public static float[] fogColor() {
        return FOG.color;
    }

    /**
     * World fog as set by the frame (water, lava, Nether, blindness, nuke ash); vanilla clears it by the frame's end.
     */
    private static void captureFog() {
        FOG.start = RenderSystem.getShaderFogStart();
        FOG.end = RenderSystem.getShaderFogEnd();
        FOG.shape = RenderSystem.getShaderFogShape();
        System.arraycopy(RenderSystem.getShaderFogColor(), 0, FOG.color, 0, 4);
    }

    private static void draw(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        ShaderInstance all = shader;
        int atlas = FxAtlas.INSTANCE.id();
        if (level == null || all == null || atlas < 0) return;
        long start = System.nanoTime(), cpu = cpuNanos(), pauses = pauses();
        FarView sky = FarRenderer.view(e, mc, level);
        if (FxViews.secondary()) {
            FarBlasts.viewEye(sky.camera(), sky.partial());
            ua.zentix.incoming.client.far.FarFlightView.viewEye(sky.camera(), sky.world());
        }
        // Light of flashes and ordinary-weapon fire on the world, air shimmer over fire and a fireball, and the blast
        // wave front of the nuke (HeatPass, NukeHeat): air is the frame's haze. Fire at the eye, before the frame is
        // collected: the exposure of the whole frame adapts to it (fireballs, puddles, fires, debris — this frame's;
        // projectile torches — the previous one's: their places are counted by collection, and they cannot flare up at
        // once, as a fireball does).
        HeatPass.Frame heat = HeatPass.begin(level, sky.exposure(), sky.pixel(), SmokeClock.seconds(sky.partial()));
        double air = Sight.KOSCHMIEDER / Sight.range(level.getRainLevel(sky.partial()), level.getThunderLevel(sky.partial()));
        FarBlasts.heat(sky.camera(), sky.partial(), heat, air);
        ua.zentix.incoming.client.nuclear.NukeHeat.heat(sky.camera(), sky.partial(), heat);
        ua.zentix.incoming.client.fx.FireSmoke.heat(sky.camera(), heat, air);
        ua.zentix.incoming.client.nuclear.IcbmArrivalRenderer.heat(sky.camera(), sky.partial(), heat, air);
        ua.zentix.incoming.client.fx.Exhaust.heat(sky.camera(), SmokeClock.seconds(sky.partial()), heat, air);
        heat.eye(FarRenderer.flamesAtEye() + ua.zentix.incoming.client.nuclear.FireStorms.eye(sky.camera(), air));
        FarView view = sky.exposed(Sight.exposure(sky.ambient(), heat.atEye()));
        heat.exposure = view.exposure();
        int warmup = rehearsed < PASSES ? rehearsed : FxViews.secondary() ? PASSES : replaced();
        OwnShader.watch(warmup < PASSES ? DREW.get(warmup) : null);
        // far-model atlas with all meshes in video memory, before the frame is collected (warm-up restarts the atlas)
        if (warmup == QUADS_PASS) FarRenderer.warmup();
        FRUSTUM.set(FarDraw.viewProjection(e, view.camera(), VIEW_PROJECTION));
        QUADS.begin(view.left(), view.up());
        // glow: small glowing things — as spots in the pixels of the glow pass (FxBloom.spots); 0 — no glow
        QUADS.glowTexel(FxBloom.texel(view.pixel(), FxViews.height(mc.getMainRenderTarget().height)));
        WaterDecal.begin(level, e.getCamera());
        NukeWater.decals(view.partial());
        // no rings here (a world without sky, the eye in water): this pass waits for a place that has them
        if (warmup == WATER_PASS && !WaterDecal.active() && !WaterDecal.ring(view.camera().x, view.camera().z, 1, 1, NOTHING, NOTHING, false)) warmup = PASSES;
        LIGHTS.begin();
        PROBES.begin();
        QUADS.nearestTexels(true);
        FxPool.INSTANCE.collect(new FxFrame(view, FRUSTUM, FOG), QUADS, view.partial());
        QUADS.nearestTexels(false);
        FarRenderer.collect(view, QUADS, LIGHTS, PROBES);
        // flames of fires and burning debris light the smoke and particles around
        ua.zentix.incoming.client.fx.FireSmoke.lights(view, LIGHTS);
        ua.zentix.incoming.client.fx.Exhaust.lights(view, LIGHTS);
        // projectile torches of the frame — light on the world (to the eye — from the next frame)
        FarRenderer.heat(heat, air);
        heat.done();
        FarDraw.view(e, view.camera(), VIEW);
        // only where a source's light or shift reaches the screen (HeatArea); none in view — no pass
        boolean hot = HeatPass.needed(heat, VIEW, e.getProjectionMatrix());
        if (warmup == HEAT_PASS && !hot) hot = HeatPass.rehearse(heat);
        // occluders at the eye — for the shadow of direct light (world blocks, not frame depth): while any source
        // lights the world, on screen or not, so turning toward a fire finds its shadows ready
        boolean blocks = HeatPass.solids(heat, level, view.camera());
        HalfPass.rehearsing = warmup < PASSES;
        if (warmup < PASSES) rehearse(warmup, view);
        FrameChain.mark("layer, gathering");
        NukePass.Frame nuke = NukePall.frame(level, view.camera(), view.partial());
        FrameChain.mark("nuclear, gathering");
        BallShadow.prepare(level, view.camera(), nuke != null && nuke.ballsLit, blocks);
        FrameChain.mark("light: reading blocks");
        if (!FxViews.secondary()) NukePass.frame();
        // the pass's first draw compiles its programs: with nothing in it the frame stays as it is
        if (nuke == null && warmup == NUKE_PASS) nuke = NukePass.NONE;
        RingPass.Frame rings = NukeRings.frame(level, view.camera(), view.partial());
        // its noise may still be in the making: this pass waits for it
        if (warmup == RINGS_PASS && !RingPass.ready()) warmup = PASSES;
        if (rings == null && warmup == RINGS_PASS) rings = RingPass.NONE;
        if (warmup == PASSES) OwnShader.watch(null);
        if (!FxViews.secondary()) MatterPass.drawn();
        lastQuads = QUADS.size();
        boolean aimed = !FxViews.secondary() && SightPass.wanted();
        if (QUADS.size() == 0 && !aimed && nuke == null && rings == null && !WaterDecal.active() && !hot && !MatterPass.wants() && !ua.zentix.incoming.client.WaveFalls.drawn) {
            if (!FxViews.secondary()) {
                SeeThrough.drew(false);
                SceneDepth.quiet();
            }
            // the quiet world before the first strike: nothing of the layer is measured in this frame
            ua.zentix.incoming.client.fx.StrikeRehearsal.frame(level, view);
            return;
        }
        if (!FxViews.secondary()) SeeThrough.drew(true);
        // probe (LayerTimes): time marks at pass boundaries; a drain frame — with a drain for each and with the quad
        // parts
        boolean drained = LayerTimes.begin();
        int models = FarRenderer.renderModels();
        LayerTimes.mark(LayerTimes.Pass.MODELS);
        var frame = mc.getMainRenderTarget();
        SceneDepth.clouds(VIEW, (float) (level.effects().getCloudHeight() - view.camera().y), FOG.start, FOG.end, FOG.shape == com.mojang.blaze3d.shaders.FogShape.CYLINDER);
        int scene = SceneDepth.update(e.getProjectionMatrix(), FxViews.depth(frame.getDepthTextureId()), FxViews.width(frame.width), FxViews.height(frame.height), !FxViews.secondary());
        // the pack's picture before anything of ours lies on it: the colour of its far air is what far smoke fades to
        FrameChain.mark("models, depth");
        if (!FxViews.secondary()) PackAir.look(level, scene, VIEW_PROJECTION, frame.width, frame.height, view.partial(), FOG.thick(view.world())[1] > 0);
        FrameChain.mark("pack's air");
        LayerTimes.mark(LayerTimes.Pass.DEPTH);
        // from here the layer is hidden by the opaque world, not by see-through blocks in front of it
        SceneDepth.bindLayer();
        LightTexture light = mc.gameRenderer.lightTexture();
        FarDraw.begin(e, view.camera());
        // a drain frame costs one more pass of quads and stalls: it does not run during the layer
        int timed = drained ? -1 : GPU.begin();
        try {
            // water decal — under the pall and the quads: dust, spray and smoke over water lie on it (on the water's own top,
            // the nearest surface: fx_water reads the distance texture's g)
            if (WaterDecal.active()) WaterDecal.draw(e, view, scene, FOG);
            LayerTimes.mark(LayerTimes.Pass.WATER);
            // the sight's zone lies on the land too
            if (warmup == SIGHT_PASS && scene >= 0) SightPass.rehearse(e, scene);
            if (aimed) SightPass.draw(e, scene, FxViews.width(frame.width), FxViews.height(frame.height));
            LayerTimes.mark(LayerTimes.Pass.SIGHT);
            // fireballs and their light — before the quads: they lie on it, dimmed by what is in front of them (fx.vsh)
            boolean nuclear = nuke != null && NukePass.draw(nuke, scene, VIEW, e.getProjectionMatrix(), view.camera(), view.partial(), FOG.haze(view.range(), HAZE)) && nuke != NukePass.NONE;
            NukePass.Frame front = nuclear ? nuke : NukePass.NONE;
            boolean among = front.drawn > 0;
            if (!FxViews.secondary()) NukePass.seen(among);
            LayerTimes.mark(LayerTimes.Pass.NUKE);
            // light on the world and shimmer — before the quads: the layer's smoke and fire lie over
            // it
            if (hot && scene >= 0) {
                int timedHeat = HEAT.begin();
                HeatPass.draw(heat, scene, VIEW, e.getProjectionMatrix(), FOG.haze(view.range(), HAZE), view.pixel());
                HEAT.end(timedHeat);
            }
            LayerTimes.mark(LayerTimes.Pass.HEAT);
            // matter engine: over the frame, under the quads
            if (MatterPass.wants()) MatterPass.draw(level, scene, SceneDepth.see() ? SceneDepth.glass() : 0, among ? NukePass.picture() : 0, VIEW_PROJECTION, view.camera(), view.partial(), view.exposure(), FOG.color, FOG.thick(view.world()));
            FrameChain.mark("smoke");
            // mist round a burst stands behind its cloud and before it: over the engine's picture, by its depth
            if (rings != null) RingPass.draw(rings, scene, front, VIEW, e.getProjectionMatrix());
            int seen = PROBES.update(scene, front, VIEW, e.getProjectionMatrix(), view.pixel());
            LayerTimes.mark(LayerTimes.Pass.PROBES);
            RenderSystem.setShaderTexture(0, atlas);
            RenderSystem.setShaderTexture(1, scene >= 0 ? scene : atlas);
            RenderSystem.setShaderTexture(3, models > 0 ? models : atlas);
            RenderSystem.setShaderTexture(4, seen >= 0 ? seen : atlas);
            RenderSystem.setShaderTexture(6, among ? NukePass.picture() : atlas);
            // firestorm maps: fire light from below on the layer's quads
            int fire0 = nuclear ? NukePass.fire(0) : -1, fire1 = nuclear ? NukePass.fire(1) : -1;
            RenderSystem.setShaderTexture(7, fire0 >= 0 ? fire0 : atlas);
            RenderSystem.setShaderTexture(8, fire1 >= 0 ? fire1 : atlas);
            light.turnOnLightLayer();
            FxAtlas.Sprite glow = FxAtlas.glow();
            // particles take world light from the light map: at its sky share — the substance's tint in air
            // (WorldLight.open)
            Vector3f fix = FarView.fix(view.sky(), WorldLight.lightmap(light, SKY_MAP), SKY_FIX);
            LayerPrograms programs = new LayerPrograms(all, plain != null ? plain : all);
            programs.each(s -> {
                // balls in front of the quad (nuke.glsl)
                NukePass.places(s, front);
                s.safeGetUniform("NukeOn").set(among ? 1f : 0f);
                SceneDepth.bindSee(s);
                MatterPass.bindFront(s);
                s.safeGetUniform("FxFogColor").set(FOG.color[0], FOG.color[1], FOG.color[2], FOG.color[3]);
                s.safeGetUniform("FxScene").set(scene >= 0 ? 1f : 0f);
                s.safeGetUniform("FxProbes").set(seen >= 0 ? 1f : 0f);
                s.safeGetUniform("FxGlow").set(glow.u0(), glow.v0(), glow.u1(), glow.v1());
                s.safeGetUniform("FxBalls").set(LIGHTS.balls);
                s.safeGetUniform("FxSkyFix").set(fix.x(), fix.y(), fix.z());
                s.safeGetUniform("FxFireball").set(FxAtlas.FIREBALL_U, FxAtlas.FIREBALL_V, FxAtlas.FIREBALL_TOP, (float) FxAtlas.FIREBALL_FRAMES);
                s.safeGetUniform("FxFireFlow").set(FxAtlas.FIREBALL_FLOW_U, FxAtlas.FIREBALL_FLOW_V, FxAtlas.FIREBALL_FLOW_TOP,
                        FxAtlas.FIREBALL_FLOW / FxAtlas.FIREBALL_SIZE);
                s.safeGetUniform("FxFlame").set(FxAtlas.FLAME_U, FxAtlas.FLAME_V, FxAtlas.FLAME_TOP, (float) FxAtlas.FLAME_FRAMES);
                s.safeGetUniform("FxFlameFlow").set(FxAtlas.FLAME_FLOW_U, FxAtlas.FLAME_FLOW_V, FxAtlas.FLAME_FLOW_TOP,
                        FxAtlas.FLAME_FLOW / FxAtlas.FLAME_SIZE);
                s.safeGetUniform("FxBallLight").set(LIGHTS.light);
                s.safeGetUniform("PallFire0").set((fire0 >= 0 ? front : NukePass.NONE).fire0.params);
                s.safeGetUniform("PallFire1").set((fire1 >= 0 ? front : NukePass.NONE).fire1.params);
                s.safeGetUniform("PallFireAt0").set(front.fire0.at.x, front.fire0.at.y, front.fire0.at.z);
                s.safeGetUniform("PallFireAt1").set(front.fire1.at.x, front.fire1.at.y, front.fire1.at.z);
            });
            if (QUADS.tubes() > 0) TubePass.light(all, level, view, FOG);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            RenderSystem.depthMask(false);
            RenderSystem.enableDepthTest();
            RenderSystem.disableCull();
            // soft smoke with no detail finer than two pixels at half resolution, the rest in order at full (HalfPass)
            boolean quads = QUADS.prepare();
            if (quads) TubePass.bind();
            if (quads) HalfPass.draw(QUADS, programs, scene, VIEW_PROJECTION, GlStateManager.Viewport.width(), GlStateManager.Viewport.height());
            LayerTimes.mark(LayerTimes.Pass.QUADS);
            if (drained) LayerTimes.parts(QUADS, programs);
            LayerTimes.mark(LayerTimes.Pass.PROBE);
            // glow of fire, fireball, flash and torch: emission — another pass of the quad parts, halo — per frame
            // (FxBloom)
            FxBloom.draw(QUADS, programs, VIEW_PROJECTION);
            LayerTimes.mark(LayerTimes.Pass.BLOOM);
            GPU.end(timed);
            LayerTimes.end();
        } finally {
            light.turnOffLightLayer();
            SceneDepth.unbindLayer();
            FarDraw.end();
        }
        long spent = System.nanoTime() - start;
        OwnShader.watch(null);
        if (warmup < PASSES) {
            if (rehearsed == PASSES) {
                Incoming.LOG.info("Effects layer: warm-up {} of {} again, a program was replaced, {} ms", warmup + 1, PASSES, String.format(Locale.ROOT, "%.1f", spent / 1e6));
                // one that did not draw this time either will not the next time
                DREW.get(warmup).replaceAll((its, drawn) -> its.getId());
                return;
            }
            rehearsed = warmup + 1;
            Incoming.LOG.info("Effects layer: warm-up {} of {}, {} ms", rehearsed, PASSES, String.format(Locale.ROOT, "%.1f", spent / 1e6));
            return;
        }
        ua.zentix.incoming.client.fx.StrikeRehearsal.frame(level, view);
        frameNanos += spent;
        frameMax = Math.max(frameMax, spent);
        frames++;
        if (pauses() != pauses) {
            collected++;
        } else if (spent > cleanMax) {
            cleanMax = spent;
            cleanCpu = cpuNanos() - cpu;
        }
    }

    /** The passes once more: a setting has brought one that was not there ({@code Effects} OFF has no glow). */
    public static void rehearseAnew() { rehearsed = 0; OwnShader.warmed = false; }

    /** The next pass with a program that has not drawn since it was replaced, once they stay as they are; {@link #PASSES}: none. */
    private static int replaced() {
        if (!OwnShader.settled()) return PASSES;
        for (int i = 1; i <= PASSES; i++) {
            int pass = (repeated + i) % PASSES;
            if (DREW.get(pass).entrySet().stream().anyMatch(d -> d.getKey().getId() != d.getValue())) return repeated = pass;
        }
        OwnShader.warmed = true;
        return PASSES;
    }

    /** A profile without darkness or foam. */
    private static final float[] NOTHING = new float[WaterDecal.SAMPLES];

    /** Orders and plans quads nobody draws, as this frame's were ({@code StrikeRehearsal}). */
    public static void rehearseOrder(FxQuads q) {
        HalfPass.rehearse(q, VIEW_PROJECTION, Math.max(1, GlStateManager.Viewport.width()), Math.max(1, GlStateManager.Viewport.height()));
    }

    /**
     * An invisible quad before the eye (no light, no occluder) that sends the frame through {@code pass}: the quads' own with a source's
     * probe, which the quad takes; the half-resolution target (a glare wide on screen); the glow (a glowing quad of no light, too large
     * for spots). Each pass writes back exactly what was there, so the frame stays the same.
     */
    private static void rehearse(int pass, FarView view) {
        Vector3f f = view.forward(), l = view.left(), u = view.up();
        if (pass == QUADS_PASS) QUADS.seenBy(PROBES.add(f.x() * 16, f.y() * 16, f.z() * 16, 1));
        FxQuads.Part was = QUADS.part(pass == HALF_PASS ? FxQuads.Part.GLARE : FxQuads.Part.OTHER);
        if (pass == GLOW_PASS) QUADS.emission(1);
        QUADS.quad(16);
        for (int i = 0; i < 4; i++) {
            float a = i == 0 || i == 3 ? 4 : -4, b = i < 2 ? 4 : -4;
            QUADS.vertex(f.x() * 16 + l.x() * a + u.x() * b, f.y() * 16 + l.y() * a + u.y() * b, f.z() * 16 + l.z() * a + u.z() * b, 0, 0, 0, 0, 0, 0, 1, 1,
                    LightTexture.FULL_BRIGHT, 0);
        }
        QUADS.emission(0);
        QUADS.part(was);
        QUADS.seenBy(0);
        if (pass > GLOW_PASS) return;
        // the program with the tubes too: one without smoke, nearer than the quad
        SmokeTubes.Node a = new SmokeTubes.Node(), b = new SmokeTubes.Node();
        a.sigma = b.sigma = 1;
        a.x = f.x() * 8 + l.x(); a.y = f.y() * 8 + l.y(); a.z = f.z() * 8 + l.z();
        b.x = f.x() * 8 - l.x(); b.y = f.y() * 8 - l.y(); b.z = f.z() * 8 - l.z();
        float wide = pass == HALF_PASS ? 2 : .05f;
        double[] q = new double[12];
        for (int i = 0; i < 4; i++) {
            float s = i == 0 || i == 3 ? wide : -wide, t = i < 2 ? wide : -wide;
            q[3 * i] = f.x() * 8 + l.x() * s + u.x() * t; q[3 * i + 1] = f.y() * 8 + l.y() * s + u.y() * t; q[3 * i + 2] = f.z() * 8 + l.z() * s + u.z() * t;
        }
        QUADS.tube(8, 0, a, b, q);
    }

    /**
     * Layer frame time over the last second — for the scenario and bench line; GPU time by pass and part — {@link
     * LayerTimes} (reading the line keeps the probe on).
     */
    public static String describeTiming() {
        return String.format(Locale.ROOT, "quads %d, %.3f ms (longest in the second %.3f; without GC %.3f, CPU %.3f; frames with GC %d), "
                + "GPU %.3f ms (longest %.3f, %d frames; heat pass %.3f, longest %.3f, %d frames — %s; %s), depth: %s; %s", lastQuads, lastMean, lastMax,
                lastClean, Math.max(0, lastCleanCpu), lastCollected, GPU.lastMean, GPU.lastMax, GPU.lastFrames, HEAT.lastMean, HEAT.lastMax,
                HEAT.lastFrames, HeatPass.describe(), FxBloom.describe(), SceneDepth.describe(), LayerTimes.describe() + "; " + HalfPass.describe() + "; " + RingPass.describe());
    }

    /** F3 version line, read once when F3 first opens (class init runs without a mod list in unit tests). */
    private static String versionLine;

    /** F3: the mod's version, layer GPU time by pass and part (while F3 is open, the probe runs). */
    public static void debugText(net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.DebugText e) {
        if (versionLine == null) versionLine = "Incoming " + ua.zentix.incoming.net.IncomingNetwork.version();
        e.getRight().add(versionLine);
        LayerTimes.debugLines(e.getRight());
    }

    /** Leaving the world or changing dimension. */
    public static void reset() {
        frameNanos = frameMax = cleanMax = cleanCpu = 0;
        frames = ticks = collected = lastCollected = lastQuads = 0;
        lastMean = lastMax = lastClean = lastCleanCpu = 0;
        LayerTimes.reset();
        WaterDecal.forget();
        NukePass.forget();
    }

    /** CPU time of the render thread, ns (−1 — the JVM does not support it: then 0 in the line). */
    private static long cpuNanos() {
        return THREADS.isCurrentThreadCpuTimeSupported() ? THREADS.getCurrentThreadCpuTime() : -1;
    }

    /** How many times garbage collection has stopped the JVM since start. */
    private static long pauses() {
        long n = 0;
        for (GarbageCollectorMXBean b : PAUSES) n += Math.max(0, b.getCollectionCount());
        return n;
    }

    /** Saved only for secondary views; swapping leaves the primary draw path and operation order unchanged. */
    public static final class ViewState {
        private FxFrame.Fog FOG = new FxFrame.Fog();
        private int rehearsed;
        private long frameNanos;
        private long frameMax;
        private long cleanMax;
        private long cleanCpu;
        private int frames;
        private int ticks;
        private int collected;
        private int lastQuads;
        private double lastMean;
        private double lastMax;
        private double lastClean;
        private double lastCleanCpu;
        private int lastCollected;
        private GpuTimer GPU = new GpuTimer();
        private GpuTimer HEAT = new GpuTimer();

        void close() {
            GPU.close(); HEAT.close();
        }

        public void swap() {
            FxFrame.Fog oldFOG = FxLayer.FOG;
            FxLayer.FOG = FOG;
            FOG = oldFOG;
            int oldrehearsed = FxLayer.rehearsed;
            FxLayer.rehearsed = rehearsed;
            rehearsed = oldrehearsed;
            long oldframeNanos = FxLayer.frameNanos;
            FxLayer.frameNanos = frameNanos;
            frameNanos = oldframeNanos;
            long oldframeMax = FxLayer.frameMax;
            FxLayer.frameMax = frameMax;
            frameMax = oldframeMax;
            long oldcleanMax = FxLayer.cleanMax;
            FxLayer.cleanMax = cleanMax;
            cleanMax = oldcleanMax;
            long oldcleanCpu = FxLayer.cleanCpu;
            FxLayer.cleanCpu = cleanCpu;
            cleanCpu = oldcleanCpu;
            int oldframes = FxLayer.frames;
            FxLayer.frames = frames;
            frames = oldframes;
            int oldticks = FxLayer.ticks;
            FxLayer.ticks = ticks;
            ticks = oldticks;
            int oldcollected = FxLayer.collected;
            FxLayer.collected = collected;
            collected = oldcollected;
            int oldlastQuads = FxLayer.lastQuads;
            FxLayer.lastQuads = lastQuads;
            lastQuads = oldlastQuads;
            double oldlastMean = FxLayer.lastMean;
            FxLayer.lastMean = lastMean;
            lastMean = oldlastMean;
            double oldlastMax = FxLayer.lastMax;
            FxLayer.lastMax = lastMax;
            lastMax = oldlastMax;
            double oldlastClean = FxLayer.lastClean;
            FxLayer.lastClean = lastClean;
            lastClean = oldlastClean;
            double oldlastCleanCpu = FxLayer.lastCleanCpu;
            FxLayer.lastCleanCpu = lastCleanCpu;
            lastCleanCpu = oldlastCleanCpu;
            int oldlastCollected = FxLayer.lastCollected;
            FxLayer.lastCollected = lastCollected;
            lastCollected = oldlastCollected;
            GpuTimer oldGPU = FxLayer.GPU;
            FxLayer.GPU = GPU;
            GPU = oldGPU;
            GpuTimer oldHEAT = FxLayer.HEAT;
            FxLayer.HEAT = HEAT;
            HEAT = oldHEAT;
        }
    }
}
