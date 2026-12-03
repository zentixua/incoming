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
import org.lwjgl.opengl.GL20;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.far.FarBlasts;
import ua.zentix.incoming.client.far.FarRenderer;
import ua.zentix.incoming.client.far.Sight;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.incoming.client.fx.particle.FxPool;
import ua.zentix.incoming.client.fx.smoke.SmokeFrame;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.client.nuclear.NukePall;
import ua.zentix.incoming.client.nuclear.NukeWater;
import ua.zentix.incoming.client.render.LodDepth;
import ua.zentix.incoming.client.render.FarDraw;

import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.Locale;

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
    @Nullable
    private static ShaderInstance shader;
    /**
     * The frame path has run at least once with this shader: the first draw links the program and sets up driver
     * buffers — on a laptop this is 35 ms in the frame of the first distant blast.
     */
    private static boolean warmed;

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

    /** Mod bus: layer shaders and scene depth (again on resource reload). */
    public static void registerShaders(RegisterShadersEvent e) {
        FxViews.clear();
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx"), FxQuads.FORMAT), s -> {
                shader = s;
                warmed = false;
            });
        } catch (IOException ex) {
            shader = null;
            Incoming.LOG.error("Effects layer shader failed to load: no smoke, fire, mushroom cloud or far rendering", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_depth"), DefaultVertexFormat.POSITION), s -> SceneDepth.shader = s);
        } catch (IOException ex) {
            SceneDepth.shader = null;
            Incoming.LOG.error("Scene depth shader failed to load: smoke has no soft edges and is not hidden by Distant Horizons LODs", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_see"), DefaultVertexFormat.POSITION), s -> SeeThrough.shader = s);
        } catch (IOException ex) {
            SeeThrough.shader = null;
            Incoming.LOG.error("See-through shader failed to load: effects behind stained glass, ice and water stay hidden by them", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_probe"), SourceProbes.FORMAT), s -> SourceProbes.shader = s);
        } catch (IOException ex) {
            SourceProbes.shader = null;
            Incoming.LOG.error("Source probe shader failed to load: glare of hidden distant fire is not dimmed", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_water"), DefaultVertexFormat.POSITION), s -> WaterDecal.shader = s);
        } catch (IOException ex) {
            WaterDecal.shader = null;
            Incoming.LOG.error("Water decal shader failed to load: no dark blast ring on water", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_pall"), DefaultVertexFormat.POSITION), s -> PallPass.march = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_pall_resolve"), DefaultVertexFormat.POSITION), s -> PallPass.resolve = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_pall_composite"), DefaultVertexFormat.POSITION), s -> PallPass.composite = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_pall_froxel"), DefaultVertexFormat.POSITION), s -> PallPass.froxel = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_pall_froxel_sum"), DefaultVertexFormat.POSITION), s -> PallPass.froxelSum = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_pall_mix"), DefaultVertexFormat.POSITION), s -> PallPass.mix = s);
        } catch (IOException ex) {
            PallPass.march = PallPass.resolve = PallPass.composite = PallPass.froxel = PallPass.froxelSum = PallPass.mix = null;
            Incoming.LOG.error("Nuclear dust pall shaders failed to load: no dust pall", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_pall_hero"), DefaultVertexFormat.POSITION), s -> {
                // ShaderInstance logs a link failure and still returns a program.
                PallPass.heroMarch = GlStateManager.glGetProgrami(s.getId(), GL20.GL_LINK_STATUS) != 0 ? s : null;
            });
        } catch (IOException ex) {
            PallPass.heroMarch = null;
            Incoming.LOG.error("Blast cloud volume ray shader failed to load: the general pall ray draws the volumes", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_hero_froxel"), DefaultVertexFormat.POSITION), s -> {
                // a link failure still returns a program (ShaderInstance logs it): without the grid every volume goes to the ray
                PallPass.heroFroxel = GlStateManager.glGetProgrami(s.getId(), GL20.GL_LINK_STATUS) != 0 ? s : null;
            });
        } catch (IOException ex) {
            PallPass.heroFroxel = null;
            Incoming.LOG.error("Volume screen grid shader failed to load: every volume is marched per pixel", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_pall_single"), DefaultVertexFormat.POSITION), s -> {
                // ShaderInstance logs a link failure and still returns a program.
                PallPass.singleMarch = GlStateManager.glGetProgrami(s.getId(), GL20.GL_LINK_STATUS) != 0 ? s : null;
            });
        } catch (IOException ex) {
            PallPass.singleMarch = null;
            Incoming.LOG.warn("Single-burst pall shader unavailable; using the full ray shader", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_dustwall"), DefaultVertexFormat.POSITION), s -> DustWallPass.march = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_dustwall_resolve"), DefaultVertexFormat.POSITION), s -> DustWallPass.resolve = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_dustwall_pack"), DefaultVertexFormat.POSITION), s -> DustWallPass.pack = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_dustwall_limit"), DefaultVertexFormat.POSITION), s -> DustWallPass.limit = s);
            DustWallPass.reset();
        } catch (IOException ex) {
            DustWallPass.march = DustWallPass.resolve = DustWallPass.pack = null;
            Incoming.LOG.error("Nuclear dust wall shaders failed to load: the pall draws the young wall", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_pall_foot"), DefaultVertexFormat.POSITION), s -> PallPass.footLighting = s);
        } catch (IOException ex) {
            PallPass.footLighting = null;
            Incoming.LOG.error("Stem foot lighting shader failed to load: using stem lighting at the foot", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_mush_taus"), DefaultVertexFormat.POSITION), s -> PallPass.mushTaus = s);
        } catch (IOException ex) {
            PallPass.mushTaus = null;
            Incoming.LOG.error("Mushroom depth grid shader failed to load: mushroom ray steps compute their depths themselves", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_hero_light"), DefaultVertexFormat.POSITION), s -> {
                // ShaderInstance logs a link failure and still returns a program: a cache never baked would light every volume as
                // if nothing shaded it
                PallPass.heroLight = GlStateManager.glGetProgrami(s.getId(), GL20.GL_LINK_STATUS) != 0 ? s : null;
            });
        } catch (IOException ex) {
            PallPass.heroLight = null;
            Incoming.LOG.error("Volume light cache shader failed to load: the volumes draw without their envelope's shade", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_mush_shadow"), DefaultVertexFormat.POSITION), s -> PallPass.shadow = s);
        } catch (IOException ex) {
            PallPass.shadow = null;
            Incoming.LOG.error("Mushroom shadow shader failed to load: no mushroom shadow on the ground", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_heat"), DefaultVertexFormat.POSITION), s -> HeatPass.shader = s);
        } catch (IOException ex) {
            HeatPass.shader = null;
            Incoming.LOG.error("Heat pass shader failed to load: no light of blasts and fire on the world, no heat shimmer", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_heat_shadow"), DefaultVertexFormat.POSITION), s -> HeatPass.shadowShader = s);
        } catch (IOException ex) {
            HeatPass.shadowShader = null;
            Incoming.LOG.error("Heat pass shadow shader failed to load: fire light on the world without shadows", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_bloom_down"), DefaultVertexFormat.POSITION), s -> FxBloom.down = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_bloom_up"), DefaultVertexFormat.POSITION), s -> FxBloom.up = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_bloom_gather"), DefaultVertexFormat.POSITION), s -> FxBloom.gather = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_bloom"), DefaultVertexFormat.POSITION), s -> FxBloom.out = s);
        } catch (IOException ex) {
            FxBloom.down = FxBloom.up = FxBloom.gather = FxBloom.out = null;
            Incoming.LOG.error("Effects bloom shaders failed to load: fire, flashes and rocket flames without bloom", ex);
        }
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_half_depth"), DefaultVertexFormat.POSITION), s -> HalfPass.depthShader = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Incoming.id("fx_half_composite"), DefaultVertexFormat.POSITION), s -> HalfPass.composite = s);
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
            PallPass.second();
            GPU.second();
            HEAT.second();
            DustWallPass.GPU.second();
            DustWallPass.GPU_MARCH.second();
            DustWallPass.GPU_PACK.second();
            DustWallPass.GPU_RESOLVE.second();
            FxBloom.second();
            LayerTimes.second();
            frameNanos = frameMax = cleanMax = cleanCpu = 0;
            frames = ticks = collected = 0;
        }
    }

    public static void render(RenderLevelStageEvent e) {
        // before and after translucent terrain: the opaque world and the see-through surfaces for the layer to look through them
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            SeeThrough.capture(e);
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
            draw(e);
        } finally {
            SeeThrough.endFrame();
            LodDepth.endFrame();
            ua.zentix.incoming.client.render.PlumeRenderer.endFrame();
        }
    }

    /** The frame's fog colour (on screen, rgba), captured at {@code AFTER_ENTITIES}: vanilla's sky fog colour, the pall's airlight ({@code NukePall}). */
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
        ShaderInstance s = shader;
        int atlas = FxAtlas.INSTANCE.id();
        if (level == null || s == null || atlas < 0) return;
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
        HeatPass.Frame heat = HeatPass.begin(level, sky.exposure(), sky.pixel(), SmokeGrid.seconds(sky.partial()));
        double air = Sight.KOSCHMIEDER / Sight.range(level.getRainLevel(sky.partial()), level.getThunderLevel(sky.partial()));
        FarBlasts.heat(sky.camera(), sky.partial(), heat, air);
        ua.zentix.incoming.client.nuclear.NukeHeat.heat(sky.camera(), sky.partial(), heat);
        ua.zentix.incoming.client.fx.FireSmoke.heat(sky.camera(), heat, air);
        ua.zentix.incoming.client.nuclear.IcbmArrivalRenderer.heat(sky.camera(), sky.partial(), heat, air);
        ua.zentix.incoming.client.fx.Exhaust.heat(sky.camera(), SmokeGrid.seconds(sky.partial()), heat, air);
        heat.eye(FarRenderer.flamesAtEye());
        FarView view = sky.exposed(Sight.exposure(sky.ambient(), heat.atEye()));
        heat.exposure = view.exposure();
        PallPass.beginFrame(NukePall.quality());
        boolean warmup = !warmed;
        // far-model atlas with all meshes in video memory, before the frame is collected (warm-up restarts the atlas)
        if (warmup) FarRenderer.warmup();
        FRUSTUM.set(FarDraw.viewProjection(e, view.camera(), VIEW_PROJECTION));
        ua.zentix.incoming.client.far.SmokeVisibility.begin(VIEW_PROJECTION);
        QUADS.begin(view.left(), view.up());
        // glow: small glowing things — as spots in the pixels of the glow pass (FxBloom.spots); 0 — no glow
        QUADS.glowTexel(FxBloom.texel(view.pixel(), FxViews.height(mc.getMainRenderTarget().height)));
        WaterDecal.begin(level, e.getCamera());
        NukeWater.decals(view.partial());
        LIGHTS.begin();
        PROBES.begin();
        QUADS.nearestTexels(true);
        FxPool.INSTANCE.collect(new FxFrame(view, FRUSTUM, FOG), QUADS, view.partial());
        QUADS.nearestTexels(false);
        SmokeFrame.build(view.camera(), view.partial());
        FarRenderer.collect(view, QUADS, LIGHTS, PROBES, sunLight(level, view.partial(), SUN)[3]);
        // flames of fires and burning debris light the smoke and particles around
        ua.zentix.incoming.client.fx.FireSmoke.lights(view, LIGHTS);
        ua.zentix.incoming.client.fx.Exhaust.lights(view, LIGHTS);
        // projectile torches of the frame — light on the world (to the eye — from the next frame)
        FarRenderer.heat(heat, air);
        heat.done();
        FarDraw.view(e, view.camera(), VIEW);
        // only where a source's light or shift reaches the screen (HeatArea); none in view — no pass
        boolean hot = HeatPass.needed(heat, VIEW, e.getProjectionMatrix());
        // occluders at the eye — for the shadow of direct light (world blocks, not frame depth): while any source
        // lights the world, on screen or not, so turning toward a fire finds its shadows ready
        HeatPass.solids(heat, level, view.camera());
        if (warmup) {
            // invisible quad: no light, no occluder — the frame goes the whole path up to the first real one, with the
            // source's probe in front of the eye (the probe is computed, the quad takes it)
            QUADS.seenBy(PROBES.add(view.forward().x() * 16, view.forward().y() * 16, view.forward().z() * 16, 1));
            QUADS.quad(16);
            for (int i = 0; i < 4; i++) QUADS.vertex(i % 2, i / 2, -16, 0, 0, 0, 0, 0, 0, 1, 1, LightTexture.FULL_BRIGHT, 0);
            QUADS.seenBy(0);
        }
        PallPass.Frame pall = NukePall.frame(level, view.camera(), view.partial(), FRUSTUM);
        // conventional blast cloud volumes in the same pass: with the nuke or without it
        pall = SmokeFrame.frame(level, view.camera(), view.partial(), pall);
        // In-place recompilation can happen outside a resource reload. Stage it on primary frames as well.
        if (!VolumeReload.active() && PallPass.cold()) pall = PallPass.warmupFrame();
        lastQuads = QUADS.size();
        if (QUADS.size() == 0 && pall == null && !WaterDecal.active() && !hot) {
            PallPass.reset();
            DustWallPass.idle();
            SeeThrough.drew(false);
            return;
        }
        SeeThrough.drew(true);
        // probe (LayerTimes): time marks at pass boundaries; a drain frame — with a drain for each and with the quad
        // parts
        boolean drained = LayerTimes.begin();
        int models = FarRenderer.renderModels();
        LayerTimes.mark(LayerTimes.Pass.MODELS);
        int scene = SceneDepth.update(e.getProjectionMatrix());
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
            // pall — before the quads: they lie on it with their own share of pall in front of them (fx.vsh)
            boolean pallDrawn = pall != null && scene >= 0 && PallPass.draw(pall, scene, VIEW, e.getProjectionMatrix(), view.camera(),
                    FOG.haze(view.range(), HAZE)) && pall != PallPass.warmupFrame();
            if (!pallDrawn) {
                PallPass.reset();
                DustWallPass.idle();
            }
            PallPass.Frame front = pallDrawn ? pall : PallPass.empty();
            LayerTimes.mark(LayerTimes.Pass.PALL);
            // light on the world and shimmer — on the pall frame, before the quads: the layer's smoke and fire lie over
            // it
            if (hot && scene >= 0) {
                int timedHeat = HEAT.begin();
                HeatPass.draw(heat, scene, VIEW, e.getProjectionMatrix(), FOG.haze(view.range(), HAZE), view.pixel());
                HEAT.end(timedHeat);
            }
            LayerTimes.mark(LayerTimes.Pass.HEAT);
            // probes — after the pall: its pass lays down the frame's maps and mushroom table, and the probe takes pall
            // and mushroom transmittance
            int seen = PROBES.update(scene, front, pallDrawn, VIEW, e.getProjectionMatrix(), view.pixel());
            LayerTimes.mark(LayerTimes.Pass.PROBES);
            RenderSystem.setShader(() -> s);
            RenderSystem.setShaderTexture(0, atlas);
            RenderSystem.setShaderTexture(1, scene >= 0 ? scene : atlas);
            RenderSystem.setShaderTexture(3, models > 0 ? models : atlas);
            RenderSystem.setShaderTexture(4, seen >= 0 ? seen : atlas);
            RenderSystem.setShaderTexture(6, pallDrawn ? PallPass.frame() : atlas);
            // firestorm maps: fire light from below on the layer's quads
            int fire0 = pallDrawn ? PallPass.fireMap(0) : -1, fire1 = pallDrawn ? PallPass.fireMap(1) : -1;
            RenderSystem.setShaderTexture(7, fire0 >= 0 ? fire0 : atlas);
            RenderSystem.setShaderTexture(8, fire1 >= 0 ? fire1 : atlas);
            // pall, dust wall and mushrooms in front of the quad (pall_front.glsl): table, terrain and water maps,
            // frame mushrooms
            PallPass.bindFront(s, front, pallDrawn, atlas);
            SceneDepth.bindSee(s);
            light.turnOnLightLayer();
            s.safeGetUniform("FxFogColor").set(FOG.color[0], FOG.color[1], FOG.color[2], FOG.color[3]);
            s.safeGetUniform("FxScene").set(scene >= 0 ? 1f : 0f);
            s.safeGetUniform("FxProbes").set(seen >= 0 ? 1f : 0f);
            FxAtlas.Sprite glow = FxAtlas.glow();
            s.safeGetUniform("FxGlow").set(glow.u0(), glow.v0(), glow.u1(), glow.v1());
            s.safeGetUniform("FxBalls").set(LIGHTS.balls);
            sun(s, level, view.partial());
            s.safeGetUniform("FxAmbient").set(view.skyLight());
            // tint of sky light at the puffs: channel against brightness, in linear
            float skyLuma = Math.max(view.skyLight(), 1e-3f);
            s.safeGetUniform("FxSkyTint").set((float) Math.pow(view.sky().x() / skyLuma, 2.2), (float) Math.pow(view.sky().y() / skyLuma, 2.2),
                    (float) Math.pow(view.sky().z() / skyLuma, 2.2));
            // particles and ribbons take world light from the light map: at its sky share — the substance's tint in air
            // (FarView.sky)
            Vector3f fix = FarView.fix(view.sky(), FarView.lightmap(light, SKY_MAP), SKY_FIX);
            s.safeGetUniform("FxSkyFix").set(fix.x(), fix.y(), fix.z());
            float[] six = FxAtlas.puff6Light();
            s.safeGetUniform("FxSix").set(FxAtlas.PUFF6_STEP, FxAtlas.PUFF6_TOP, FxAtlas.PUFF6_U, FxAtlas.PUFF6_V);
            s.safeGetUniform("FxSixLight").set(six[0], six[1], six[2]);
            s.safeGetUniform("FxFireball").set(FxAtlas.FIREBALL_U, FxAtlas.FIREBALL_V, FxAtlas.FIREBALL_TOP, (float) FxAtlas.FIREBALL_FRAMES);
            s.safeGetUniform("FxFireFlow").set(FxAtlas.FIREBALL_FLOW_U, FxAtlas.FIREBALL_FLOW_V, FxAtlas.FIREBALL_FLOW_TOP,
                    FxAtlas.FIREBALL_FLOW / FxAtlas.FIREBALL_SIZE);
            s.safeGetUniform("FxFlame").set(FxAtlas.FLAME_U, FxAtlas.FLAME_V, FxAtlas.FLAME_TOP, (float) FxAtlas.FLAME_FRAMES);
            s.safeGetUniform("FxFlameFlow").set(FxAtlas.FLAME_FLOW_U, FxAtlas.FLAME_FLOW_V, FxAtlas.FLAME_FLOW_TOP,
                    FxAtlas.FLAME_FLOW / FxAtlas.FLAME_SIZE);
            s.safeGetUniform("FxBallLight").set(LIGHTS.light);
            s.safeGetUniform("PallFire0").set(fire0 >= 0 ? front.fire0.params : PallPass.empty().fire0.params);
            s.safeGetUniform("PallFire1").set(fire1 >= 0 ? front.fire1.params : PallPass.empty().fire1.params);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            RenderSystem.depthMask(false);
            RenderSystem.enableDepthTest();
            RenderSystem.disableCull();
            s.safeGetUniform("FxGlowPass").set(0f, 1f);
            // soft smoke with no detail finer than two pixels at half resolution, the rest in order at full (HalfPass)
            if (QUADS.prepare()) HalfPass.draw(QUADS, s, scene, VIEW_PROJECTION, GlStateManager.Viewport.width(), GlStateManager.Viewport.height());
            s.safeGetUniform("FxGlowPass").set(0f, 1f);
            LayerTimes.mark(LayerTimes.Pass.QUADS);
            if (drained) LayerTimes.parts(QUADS, s);
            LayerTimes.mark(LayerTimes.Pass.PROBE);
            // glow of fire, fireball, flash and torch: emission — another pass of the quad parts, halo — per frame
            // (FxBloom)
            FxBloom.draw(QUADS, s, VIEW_PROJECTION);
            LayerTimes.mark(LayerTimes.Pass.BLOOM);
            GPU.end(timed);
            LayerTimes.end();
        } finally {
            light.turnOffLightLayer();
            SceneDepth.unbindLayer();
            FarDraw.end();
        }
        long spent = System.nanoTime() - start;
        if (warmup) {
            warmed = true;
            Incoming.LOG.info("Effects layer: warm-up {} ms", String.format(Locale.ROOT, "%.1f", spent / 1e6));
            return;
        }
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

    /** Share of direct sunlight in a clear day's light ({@link #sun}). */
    static final float DAY_DIRECT = 0.8f;

    /**
     * Direct light on the baked puffs ({@code FxSun}): the direction to the sun by day or the moon by night in the
     * world, and the share of direct light in sky light — 0.8 on a clear day (direct against diffuse sky on a
     * horizontal patch: hourly diffuse fraction 0.17–0.2 at clearness index 0.75–0.8, Erbs, Klein & Duffie 1982; less
     * toward the horizon), at night from the moon — 0.5 (⚠ estimate), in rain — a fifth (clouds scatter).
     */
    private static void sun(ShaderInstance s, ClientLevel level, float partial) {
        float[] sun = sunLight(level, partial, SUN);
        s.safeGetUniform("FxSun").set(sun[0], sun[1], sun[2], sun[3]);
    }

    /** {@link #sun}'s scratch (render thread). */
    private static final float[] SUN = new float[4];

    /**
     * {@link #sun} into {@code into}: x, y, z toward the sun (moon at night), w — share of direct light; returns
     * {@code into}.
     */
    public static float[] sunLight(ClientLevel level, float partial, float[] into) {
        float a = level.getTimeOfDay(partial) * net.minecraft.util.Mth.TWO_PI;
        float x = -net.minecraft.util.Mth.sin(a), y = net.minecraft.util.Mth.cos(a);
        float key = y >= 0 ? DAY_DIRECT : 0.5f;
        if (y < 0) {
            x = -x;
            y = -y;
        }
        key *= net.minecraft.util.Mth.clamp(y / 0.1f, 0, 1) * (1 - 0.8f * level.getRainLevel(partial));
        into[0] = x;
        into[1] = y;
        into[2] = 0;
        into[3] = key;
        return into;
    }

    /**
     * {@link #sunLight} by day; at night none (w = 0). The puffs' shadow in their own cloud ({@code
     * SmokePuffs.sunThrough}) is the sun's: the moon's direct share (0.5) stays a lone puff's.
     */
    public static ua.zentix.incoming.client.far.FarView.Sun daySun(ClientLevel level, float partial) {
        float[] s = sunLight(level, partial, new float[4]);
        boolean day = net.minecraft.util.Mth.cos(level.getTimeOfDay(partial) * net.minecraft.util.Mth.TWO_PI) >= 0;
        return new ua.zentix.incoming.client.far.FarView.Sun(s[0], s[1], s[2], day ? s[3] : 0);
    }

    /**
     * Layer frame time over the last second — for the scenario and bench line; GPU time by pass and part — {@link
     * LayerTimes} (reading the line keeps the probe on).
     */
    public static String describeTiming() {
        return String.format(Locale.ROOT, "quads %d, %.3f ms (longest in the second %.3f; without GC %.3f, CPU %.3f; frames with GC %d), "
                + "GPU %.3f ms (longest %.3f, %d frames; dust wall %.3f, longest %.3f, %d frames; heat pass %.3f, longest %.3f, %d frames — %s; %s), depth: %s; %s", lastQuads, lastMean, lastMax,
                lastClean, Math.max(0, lastCleanCpu), lastCollected, GPU.lastMean, GPU.lastMax, GPU.lastFrames, DustWallPass.GPU.lastMean, DustWallPass.GPU.lastMax, DustWallPass.GPU.lastFrames, HEAT.lastMean, HEAT.lastMax,
                HEAT.lastFrames, HeatPass.describe(), FxBloom.describe(), SceneDepth.describe(), LayerTimes.describe() + "; " + HalfPass.describe());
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
        PallPass.leaveWorld();
        frameNanos = frameMax = cleanMax = cleanCpu = 0;
        frames = ticks = collected = lastCollected = lastQuads = 0;
        lastMean = lastMax = lastClean = lastCleanCpu = 0;
        LayerTimes.reset();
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
        private boolean warmed;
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
            boolean oldwarmed = FxLayer.warmed;
            FxLayer.warmed = warmed;
            warmed = oldwarmed;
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
