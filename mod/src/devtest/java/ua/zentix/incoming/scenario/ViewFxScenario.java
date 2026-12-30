package ua.zentix.incoming.scenario;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.incoming.net.ClientHooks;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import ua.zentix.sandbox.Sandbox;
import ua.zentix.scene.view.SceneDepth;

/** Real Vista TV fixtures in a disposable flat world; reflection keeps Vista optional, even in devtest. */
final class ViewFxScenario {
    private final boolean vista = ModList.get().isLoaded("vista");
    private final int count = Math.clamp(Integer.getInteger("incoming.viewfx.feeds", 1), 1, 4);
    private final int raid = Math.clamp(Integer.getInteger("incoming.viewfx.strikes", 1), 1, 100);
    /** A fire in sight of the player and of the feed in place of the nuke and the raid. */
    private final boolean fire = Boolean.getBoolean("incoming.viewfx.fire");
    private final List<Object> feeds = new ArrayList<>();
    private final Path out = Minecraft.getInstance().gameDirectory.toPath().resolve("viewfx");
    private Camera primaryCamera;
    private RenderTarget primaryTarget;
    private int tick, secondaryFrames, primaryFrames, failures, connected;
    private int draw, read;
    private final int[] viewport = new int[4];
    private long started, secondaryNanos, measuredNanos;
    private int measuredFrames;
    private List<Object> outer;
    private Vec3 feedEye;
    private float feedYaw, feedPitch;

    ViewFxScenario() {
        Sandbox.open();
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, this::fog);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, this::before);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::after);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderLevelStageEvent e) -> bound(e, false));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (RenderLevelStageEvent e) -> bound(e, true));
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::frame);
        try { Files.createDirectories(out); } catch (Exception ex) { throw new IllegalStateException(ex); }
        Incoming.LOG.info("VIEWFX scenario vista={} feeds={} strikes={}", vista, count, raid);
    }

    private void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        primaryCamera = mc.gameRenderer.getMainCamera();
        primaryTarget = mc.getMainRenderTarget();
        tick++;
        if (tick == 60) abortedScope();
        if (tick == 80) {
            commands("forceload add -64 -16 32 16", "tp @a 0.5 65 1.5 180 0");
            if (vista) for (int i = 0; i < count; i++) {
                int x = i * 3;
                commands("setblock " + x + " 65 -3 minecraft:redstone_block",
                        "setblock " + x + " 66 -3 vista:television[facing=south,powered=direct]",
                        "setblock " + (10 + x) + " 65 -3 minecraft:stone",
                        "setblock " + (10 + x) + " 66 -3 vista:viewfinder{UUID:[I;1,2,3," + (4 + i) + "],yaw:-90f,pitch:-22f}");
            }
            if (count == 4) commands("tp @a 4.5 65 6.5 180 0");
        }
        if (vista && tick > 100 && tick < 520 && feeds.size() < count) connect();
        if (tick == 120) unsupportedTargets();
        if (fire && tick == 80) commands("fill 5 65 -5 6 67 -1 minecraft:oak_log");
        if (fire && tick == 110) {
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                for (int y = 65; y < 68; y++) for (int z = -5; z < 0; z++)
                    Fires.light(server.overworld(), new BlockPos(6, y, z), Cause.of(Incoming.id("viewfx"), null, null, WorldRules.ALL));
            });
        }
        if (!fire && tick == 180) nuke(false);
        if (!fire && tick == 360) {
            ClientNuclear.reset();
            nuke(true);
            for (int i = 0; i < raid; i++) {
                Vec3 at = raid == 1 ? new Vec3(-90, 65, -45) : new Vec3(-50 + (i % 10) * 2, 65, -18 + (i / 10) * 2);
                ClientHooks.get().blast(new S2C.Blast(S2C.Blast.MISSILE, at,
                        GroundMaterial.DIRT.ordinal(), 65, 1234 + i, Optional.empty(), WeaponType.MISSILE.id(),
                        S2C.Blast.DOWN, false, Optional.empty()));
            }
        }
        if (tick == 520) {
            feeds.clear();
            if (vista) for (int i = 0; i < count; i++)
                commands("setblock " + (i * 3) + " 66 -3 minecraft:air",
                        "setblock " + (i * 3) + " 65 -3 minecraft:air",
                        "setblock " + (10 + i * 3) + " 66 -3 minecraft:air");
        }
        if (tick == 481) {
            // Match the feed one tick after its capture; leave the same blocks in both pictures.
            if (feedEye == null) { feedEye = new Vec3(10.5, 66.5, -2.5); feedYaw = 90; feedPitch = -22; }
            double y = feedEye.y - mc.player.getEyeHeight();
            mc.player.moveTo(feedEye.x, y, feedEye.z, feedYaw, feedPitch);
            commands(String.format(Locale.ROOT, "tp @a %.8f %.8f %.8f %.8f %.8f", feedEye.x,
                    y, feedEye.z, feedYaw, feedPitch));
        }
        if (tick == 400) resetMetrics();
        if (tick == 500) metrics();
        if (tick == 640) {
            if (vista && (connected != count || secondaryFrames == 0)) failures++;
            String result = String.format(Locale.ROOT,
                    "vista=%s connected=%d requested=%d secondaryFrames=%d primaryFrames=%d failures=%d secondaryCpuMs=%.4f%n",
                    vista, connected, count, secondaryFrames, primaryFrames, failures,
                    secondaryFrames == 0 ? 0 : secondaryNanos / 1e6 / secondaryFrames);
            try { Files.writeString(out.resolve("result.txt"), result); }
            catch (Exception ex) { throw new IllegalStateException(ex); }
            Incoming.LOG.info("VIEWFX RESULT {}", result.strip());
            feeds.clear();
            mc.stop();
        }
    }

    private void abortedScope() {
        try { Class.forName("ua.zentix.scene.view.FxViews"); }
        catch (ClassNotFoundException baseline) { return; }
        int oldDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int oldRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int[] oldViewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, oldViewport);
        List<Object> before = snapshot();
        RenderTarget first = new com.mojang.blaze3d.pipeline.TextureTarget(32, 32, true, Minecraft.ON_OSX);
        RenderTarget next = new com.mojang.blaze3d.pipeline.TextureTarget(32, 32, true, Minecraft.ON_OSX);
        try {
            Camera camera = new Camera();
            first.bindWrite(true);
            viewCall("begin", camera);
            Object scope = field("ua.zentix.scene.view.FxViews", null, "scope");
            next.bindWrite(true);
            viewCall("begin", camera);
            boolean same = scope == field("ua.zentix.scene.view.FxViews", null, "scope");
            viewCall("resumePrimary");
            boolean restored = before.equals(snapshot());
            if (!same || !restored) failures++;
            Incoming.LOG.info("VIEWFX aborted scope oneInvocation={} primaryRestored={}", same, restored);
        } finally {
            viewCall("clear");
            first.destroyBuffers(); next.destroyBuffers();
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, oldDraw);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, oldRead);
            com.mojang.blaze3d.platform.GlStateManager._viewport(oldViewport[0], oldViewport[1], oldViewport[2], oldViewport[3]);
        }
    }

    private void unsupportedTargets() {
        try { Class.forName("ua.zentix.scene.view.FxViews"); }
        catch (ClassNotFoundException baseline) { return; }
        int oldDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int oldRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int oldRenderbuffer = GL11.glGetInteger(GL30.GL_RENDERBUFFER_BINDING);
        int fbo = GL30.glGenFramebuffers(), depth = GL30.glGenRenderbuffers();
        Camera camera = new Camera();
        try {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            expectSkipped(camera, "default framebuffer");
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, depth);
            GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, GL30.GL_DEPTH_COMPONENT24, 16, 16);
            GL30.glFramebufferRenderbuffer(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_RENDERBUFFER, depth);
            expectSkipped(camera, "depth renderbuffer");
            GL30.glRenderbufferStorageMultisample(GL30.GL_RENDERBUFFER, 4, GL30.GL_DEPTH_COMPONENT24, 16, 16);
            expectSkipped(camera, "multisample depth");
        } finally {
            viewCall("outerFrame");
            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, oldRenderbuffer);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, oldDraw);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, oldRead);
            GL30.glDeleteFramebuffers(fbo);
            GL30.glDeleteRenderbuffers(depth);
        }
    }

    /** Also run the ordinary-view fixture against a pre-fix jar for the screenshot comparison. */
    private static Object viewCall(String name, Object... args) {
        try {
            Class<?> type = Class.forName("ua.zentix.scene.view.FxViews");
            return type.getMethod(name, args.length == 0 ? new Class<?>[0] : new Class<?>[]{Camera.class}).invoke(null, args);
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }

    private void expectSkipped(Camera camera, String description) {
        List<Object> before = snapshot();
        viewCall("begin", camera);
        boolean skipped = (boolean) viewCall("skipped");
        viewCall("outerFrame");
        if (!skipped || !before.equals(snapshot())) failures++;
        Incoming.LOG.info("VIEWFX unsupported {} skipped={} primaryUnchanged={}", description, skipped, before.equals(snapshot()));
    }

    private void nuke(boolean mature) {
        Minecraft mc = Minecraft.getInstance();
        Detonation d = new Detonation(9000, new Vec3(mature ? -9990 : -1490, 65, -3), 65, 15, true,
                mc.level.getGameTime() - (mature ? 2400 : 0), 0, 5, 20_000, 1234, 1, false,
                0.25f, mc.level.getDayTime(), false);
        ClientNuclear.detonation(new S2C.NukeDetonation(d, 0, 9000), !mature);
    }

    private void connect() {
        Minecraft mc = Minecraft.getInstance();
        int i = feeds.size(), x = i * 3;
        Object feed = VistaFeeds.connect(mc.level, new BlockPos(10 + x, 66, -3), new BlockPos(x, 66, -3));
        if (feed == null) return;
        feeds.add(feed);
        connected = feeds.size();
    }

    private void frame(RenderFrameEvent.Post event) {
        if (tick >= 640 || Minecraft.getInstance().level == null) return;
        feeds.forEach(VistaFeeds::draw);
        if (primaryTarget == null) return;
        if (tick == 260) shot(primaryTarget, "tv-fireball");
        if (tick == 480) shot(primaryTarget, "tv-mushroom-smoke");
        if (tick == 483) shot(primaryTarget, "direct-mushroom-smoke");
    }

    private boolean secondary(RenderLevelStageEvent event) { return primaryCamera != null && event.getCamera() != primaryCamera; }

    private void fog(ViewportEvent.ComputeFogColor event) {
        if (primaryCamera == null || event.getCamera() == primaryCamera) return;
        // NukeLight's HIGHEST listener is registered first: its scope already holds the suspended outer state.
        String layer = "ua.zentix.incoming.client.fx.layer.";
        Object scope = field("ua.zentix.scene.view.FxViews", null, "scope");
        if (scope == null) return;
        Object entry = field("ua.zentix.scene.view.FxViews$Scope", scope, "entry");
        if (entry == null) return;
        Object saved = field("ua.zentix.scene.view.SecondaryViews$Entry", entry, "value");
        Object light = field(layer + "LayerView", saved, "light");
        Object depth = field(layer + "LayerView", saved, "depth");
        Object fx = field(layer + "LayerView", saved, "layer");
        String nuke = "ua.zentix.incoming.client.nuclear.NukeLight$View";
        light = field("ua.zentix.incoming.client.nuclear.NukeLight$ViewState", light, "its");
        outer = List.of(field(nuke, light, "prepared"), field(nuke, light, "exposure"),
                field(nuke, light, "bodyExposure"), field("ua.zentix.scene.view.SceneDepth$ViewState", depth, "its"),
                field(layer + "FxLayer$State", field(layer + "FxLayer$ViewState", fx, "own"), "FOG"),
                new org.joml.Matrix4f((org.joml.Matrix4f) field("ua.zentix.incoming.client.render.ScreenProjection", null, "VIEW_PROJ")));
    }

    private static Object field(String type, Object object, String name) {
        try {
            Field f = Class.forName(type).getDeclaredField(name);
            f.setAccessible(true);
            return f.get(object);
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }

    private static List<Object> snapshot() {
        String nuclear = "ua.zentix.incoming.client.nuclear.NukeLight$View";
        Object light = field("ua.zentix.incoming.client.nuclear.NukeLight", null, "view");
        String layer = "ua.zentix.incoming.client.fx.layer.";
        return List.of(field(nuclear, light, "prepared"), field(nuclear, light, "exposure"),
                field(nuclear, light, "bodyExposure"), field("ua.zentix.scene.view.SceneDepth", null, "now"),
                field(layer + "FxLayer$State", field(layer + "FxLayer", null, "S"), "FOG"),
                new org.joml.Matrix4f((org.joml.Matrix4f) field("ua.zentix.incoming.client.render.ScreenProjection", null, "VIEW_PROJ")));
    }

    /** Measure the established smoke/LOW history at 2–7 s after the raid, excluding cold allocations. */
    private void resetMetrics() {
        try { Class.forName("ua.zentix.scene.view.FxViews"); }
        catch (ClassNotFoundException baseline) { return; }
        String layer = "ua.zentix.incoming.client.fx.layer.";
        Object cache = field("ua.zentix.scene.view.FxViews", null, "views");
        if (cache == null) return;
        List<?> entries = (List<?>) field("ua.zentix.scene.view.SecondaryViews", cache, "entries");
        for (Object entry : entries) {
            Object saved = field("ua.zentix.scene.view.SecondaryViews$Entry", entry, "value");
            Object timing = field(layer + "LayerTimes$ViewState", field(layer + "LayerView", saved, "timing"), "own");
            Arrays.fill((double[]) field(layer + "LayerTimes$State", timing, "SUM"), 0);
            try {
                Field frames = timing.getClass().getDeclaredField("frames");
                frames.setAccessible(true);
                frames.setInt(timing, 0);
            } catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
        }
    }

    private void metrics() {
        try { Class.forName("ua.zentix.scene.view.FxViews"); }
        catch (ClassNotFoundException baseline) { return; }
        String layer = "ua.zentix.incoming.client.fx.layer.";
        Object cache = field("ua.zentix.scene.view.FxViews", null, "views");
        if (cache == null) return;
        Incoming.LOG.info("VIEWFX metrics tick={} primaryFrames={} secondaryFrames={} windowFrames={} windowCpuMs={}",
                tick, primaryFrames, secondaryFrames, measuredFrames, measuredFrames == 0 ? 0 : measuredNanos / 1e6 / measuredFrames);
        List<?> entries = (List<?>) field("ua.zentix.scene.view.SecondaryViews", cache, "entries");
        for (Object entry : entries) {
            Object saved = field("ua.zentix.scene.view.SecondaryViews$Entry", entry, "value");
            Object timing = field(layer + "LayerTimes$ViewState", field(layer + "LayerView", saved, "timing"), "own");
            double[] mean = ((double[]) field(layer + "LayerTimes$State", timing, "SUM")).clone();
            int samples = (int) field(layer + "LayerTimes$State", timing, "frames");
            if (samples > 0) for (int i = 0; i < mean.length; i++) mean[i] /= samples;
            Incoming.LOG.info("VIEWFX GPU target={} meanMs={} samples={}",
                    field("ua.zentix.scene.view.SecondaryViews$Entry", entry, "key"), Arrays.toString(mean),
                    samples);
        }
    }

    private int blocksDraw, blocksRead;

    /** Flames are painted in the middle of the world: what is drawn after them must land where the rest did. */
    private void bound(RenderLevelStageEvent event, boolean after) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && after && fire && tick > 250 && !ownDone && !secondary(event)) {
            ownDone = true;
            own(event);
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || !secondary(event)) return;
        int d = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), r = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        if (after && (d != blocksDraw || r != blocksRead)) {
            failures++;
            if (failures < 6) Incoming.LOG.error("VIEWFX framebuffer after blocks: {}/{} was {}/{}, main {}", d, r, blocksDraw, blocksRead, Minecraft.getInstance().getMainRenderTarget().frameBufferId);
        }
        blocksDraw = d;
        blocksRead = r;
    }

    /** The player's view of the fire once more, as a camera mod draws it that leaves the main target alone: into a framebuffer of its own. */
    private void own(RenderLevelStageEvent seen) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget(), its = new com.mojang.blaze3d.pipeline.TextureTarget(200, 120, true, Minecraft.ON_OSX);
        try {
            its.setClearColor(0, 0, 0, 0);
            its.clear(Minecraft.ON_OSX);
            int[] before = pixels(main);
            Camera camera = new Camera();
            camera.setup(mc.level, mc.player, false, false, 1);
            its.bindWrite(true);
            viewCall("begin", camera);
            ua.zentix.scene.Scene.painted(new RenderLevelStageEvent(RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES, seen.getLevelRenderer(), null,
                    seen.getModelViewMatrix(), seen.getProjectionMatrix(), seen.getRenderTick(), seen.getPartialTick(), camera, seen.getFrustum()));
            boolean bound = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) == its.frameBufferId;
            viewCall("outerFrame");
            long lit = Arrays.stream(pixels(its)).filter(p -> (p & 0xffffff) != 0).count();
            boolean same = Arrays.equals(before, pixels(main));
            if (lit < 50 || !same || !bound) failures++;
            Incoming.LOG.info("VIEWFX own framebuffer: flame pixels {}, main untouched {}, still bound {}", lit, same, bound);
        } finally {
            its.destroyBuffers();
            main.bindWrite(true);
        }
    }

    private static int[] pixels(RenderTarget t) {
        int[] all = new int[t.width * t.height];
        t.bindRead();
        GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, all);
        t.unbindRead();
        return all;
    }

    private boolean ownDone;

    private void before(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        if (!secondary(event)) { primaryFrames++; return; }
        secondaryFrames++;
        started = System.nanoTime();
        draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
    }

    private void after(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !secondary(event)) return;
        long elapsed = System.nanoTime() - started;
        secondaryNanos += elapsed;
        if (tick >= 400 && tick < 500) { measuredNanos += elapsed; measuredFrames++; }
        if (outer != null && !outer.equals(snapshot())) {
            failures++;
            if (failures < 6) Incoming.LOG.error("VIEWFX primary history/light/fog changed: before={} after={}", outer, snapshot());
        }
        outer = null;
        int error = GL11.glGetError();
        if (error != GL11.GL_NO_ERROR) {
            failures++;
            Incoming.LOG.error("VIEWFX OpenGL error {}", error);
        }
        int[] after = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, after);
        if (draw != GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)
                || read != GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING) || !Arrays.equals(viewport, after)) {
            failures++;
            Incoming.LOG.error("VIEWFX target restoration failed");
        }
        if (tick >= 260 && tick < 280) shot(Minecraft.getInstance().getMainRenderTarget(), "feed-fireball");
        if (tick >= 480 && tick < 500 && !Files.exists(out.resolve("feed-mushroom-smoke.png"))) {
            feedEye = event.getCamera().getPosition();
            var look = event.getCamera().getLookVector();
            feedYaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
            feedPitch = (float) Math.toDegrees(Math.asin(-look.y));
            Incoming.LOG.info("VIEWFX eye={} yaw={} pitch={} look={}", feedEye, feedYaw, feedPitch, look);
            shot(Minecraft.getInstance().getMainRenderTarget(), "feed-mushroom-smoke");
        }
    }

    private static void commands(String... commands) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> {
            var source = server.createCommandSourceStack().withPermission(4).withSuppressedOutput();
            for (String command : commands) server.getCommands().performPrefixedCommand(source, command);
        });
    }

    private void shot(RenderTarget target, String name) {
        Path file = out.resolve(name + ".png");
        if (Files.exists(file)) return;
        try (NativeImage image = Screenshot.takeScreenshot(target)) {
            image.writeToFile(file);
            Incoming.LOG.info("VIEWFX screenshot {}", file);
        } catch (Exception ex) { throw new IllegalStateException(ex); }
    }
}
