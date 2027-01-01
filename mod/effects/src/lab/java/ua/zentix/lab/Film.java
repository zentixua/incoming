package ua.zentix.lab;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.Base;
import ua.zentix.destruction.client.DestructionClient;

/**
 * Films a scene of the lab: {@code -Dlab.film=<scene>} on the client run. Frames are thirty a second of game time however slowly they are
 * drawn: the server goes a tick only when the film has come that far. The clip is {@code film/<scene>.mp4} in the game folder.
 */
@Mod(value = Base.ID, dist = Dist.CLIENT)
public final class Film {
    private static final int FPS = 30, GROUND = 64;
    private static final String SCENE = System.getProperty("lab.film", "");

    private final LabScene scene = LabScene.ALL.get(SCENE);
    private final Semaphore go = new Semaphore(0), done = new Semaphore(0);
    private volatile boolean filming, built;
    private boolean opened;
    private int ticks, frame, told;
    private int settled;
    private long clock, drawn, worst;
    private int most;
    /** Of the game's own for building sections, all free. */
    private static int buffers;
    private Process ffmpeg;
    private OutputStream out;

    public Film() {
        if (scene == null) return;
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(this::title);
        bus.addListener(this::tick);
        bus.addListener(this::before);
        bus.addListener(this::after);
        bus.addListener((ServerTickEvent.Pre e) -> {
            if (filming) go.acquireUninterruptibly();
        });
        bus.addListener((ServerTickEvent.Post e) -> {
            if (filming) done.release();
        });
    }

    private void title(ScreenEvent.Init.Post e) {
        if (opened || !(e.getScreen() instanceof TitleScreen)) return;
        opened = true;
        var mc = Minecraft.getInstance();
        String name = "film_" + System.currentTimeMillis();
        GameRules r = new GameRules();
        r.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        r.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        r.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        mc.createWorldOpenFlows().createFreshLevel(name, new LevelSettings(name, GameType.SPECTATOR, false, Difficulty.NORMAL, true, r, WorldDataConfiguration.DEFAULT), new WorldOptions(1, false, false), reg -> {
            var b = reg.lookupOrThrow(Registries.BIOME);
            var flat = FlatLevelGeneratorSettings.getDefault(b, reg.lookupOrThrow(Registries.STRUCTURE_SET), reg.lookupOrThrow(Registries.PLACED_FEATURE)).withBiomeAndLayers(
                    List.of(new FlatLayerInfo(1, Blocks.BEDROCK), new FlatLayerInfo(123, Blocks.STONE), new FlatLayerInfo(3, Blocks.DIRT), new FlatLayerInfo(1, Blocks.GRASS_BLOCK)), Optional.empty(), b.getOrThrow(Biomes.PLAINS));
            return WorldPresets.createNormalWorldDimensions(reg).replaceOverworldGenerator(reg, new FlatLevelSource(flat));
        }, e.getScreen());
    }

    private void onServer(java.util.function.Consumer<ServerLevel> what) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> what.accept(server.overworld()));
    }

    private void tick(ClientTickEvent.Post e) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || filming) return;
        ticks++;
        BlockPos o = new BlockPos(0, GROUND, 0);
        if (ticks == 1) {
            mc.options.hideGui = true;
            onServer(l -> l.setDayTime(Long.getLong("zentix.lab.day", 2600)));
        }
        if (ticks == 60) onServer(l -> {
            scene.build(l, o);
            built = true;
        });
        if (ticks < 160 || !built || !round(mc)) return;
        // the game looks for what is seen when the eye moves, and here it stands still: land that came after its last look would stay a hole
        if (settled++ % 20 == 0) mc.levelRenderer.needsUpdate();
        if (settled < 60 || !mc.levelRenderer.hasRenderedAllSections()) return;
        try {
            new File("film").mkdirs();
            var t = mc.getMainRenderTarget();
            ffmpeg = new ProcessBuilder("ffmpeg", "-y", "-nostdin", "-loglevel", "warning", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", t.width + "x" + t.height, "-r", "" + FPS, "-i", "-", "-c:v", "libx264", "-crf", System.getenv().getOrDefault("LAB_CRF", "18"), "-preset",
                    "veryfast", "-pix_fmt", "yuv420p", "-movflags", "+faststart", "film/" + SCENE + ".mp4").redirectErrorStream(true).redirectOutput(new File("film/ffmpeg.log")).start();
        } catch (IOException x) {
            throw new IllegalStateException(x);
        }
        out = ffmpeg.getOutputStream();
        buffers = mc.levelRenderer.getSectionRenderDispatcher().getFreeBufferCount();
        clock = Util.getNanos();
        Util.timeSource = () -> clock;
        filming = DestructionClient.shown().exact = true;
    }

    /** Whether the land round the eye has come. */
    private static boolean round(Minecraft mc) {
        var at = mc.player.chunkPosition();
        int far = mc.options.getEffectiveRenderDistance() - 1;
        for (int x = -far; x <= far; x++) for (int z = -far; z <= far; z++) if (x * x + z * z <= far * far && !mc.level.getChunkSource().hasChunk(at.x + x, at.z + z)) return false;
        return true;
    }

    private void before(RenderFrameEvent.Pre e) {
        var mc = Minecraft.getInstance();
        if (!built || mc.player == null) return;
        if (filming) {
            clock += 1_000_000_000L / FPS;
            // a tick of the server for a twentieth of a second of film
            while (told < frame * 20 / FPS) {
                int now = told++;
                if (now == 20) onServer(l -> scene.start(l, new BlockPos(0, GROUND, 0)));
                go.release();
                done.acquireUninterruptibly();
                Thread.yield();
            }
        }
        Vec3 eye = scene.eye().add(0, GROUND, 0), to = scene.target().add(0, GROUND, 0).subtract(eye);
        var p = mc.player;
        p.moveTo(eye.x, eye.y - p.getEyeHeight(), eye.z, (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90, (float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
        p.setOldPosAndRot();
        p.setDeltaMovement(Vec3.ZERO);
    }

    /**
     * What this frame sent to be built is there for the next one, as in a game that keeps up. The game takes in a few sections a frame, the nearest
     * first: with a machine's few buffers and thirty frames a second a big fall would leave walls standing in the picture that are long gone.
     */
    private static void catchUp(Minecraft mc) {
        var d = mc.levelRenderer.getSectionRenderDispatcher();
        // a task just handed over is in neither count for a moment
        for (int quiet = 0; quiet < 3; ) {
            d.uploadAllPendingUploads();
            quiet = d.getToBatchCount() == 0 && d.getToUpload() == 0 && d.getFreeBufferCount() >= buffers ? quiet + 1 : 0;
            LockSupport.parkNanos(200_000);
        }
    }

    private void after(RenderFrameEvent.Post e) {
        if (!filming) return;
        var mc = Minecraft.getInstance();
        catchUp(mc);
        try (var im = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int[] px = im.getPixelsRGBA();
            var b = ByteBuffer.allocate(px.length * 4).order(ByteOrder.LITTLE_ENDIAN);
            b.asIntBuffer().put(px);
            out.write(b.array());
        } catch (IOException x) {
            throw new IllegalStateException(x);
        }
        var s = DestructionClient.shown();
        drawn += s.busy() ? s.drawNs : 0;
        worst = Math.max(worst, s.drawNs);
        most = Math.max(most, s.faces);
        if (++frame % FPS == 0) System.out.printf("FILM %s %d s: %d pieces, %d faces, drawing %.1f ms (worst %.1f, most faces %d)%n", SCENE, frame / FPS, s.pieces, s.faces, s.drawNs / 1e6, worst / 1e6, most);
        if (frame < Math.min(scene.lasts() * FPS, Integer.parseInt(System.getenv().getOrDefault("LAB_STOP", "100000")))) return;
        try {
            out.close();
            ffmpeg.waitFor();
        } catch (IOException | InterruptedException x) {
            throw new IllegalStateException(x);
        }
        System.out.println("FILM done, drawing " + drawn / 1e6 / frame + " ms a frame");
        System.out.flush();
        Runtime.getRuntime().halt(0);
    }
}
