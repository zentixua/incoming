package ua.zentix.lab;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Semaphore;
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
import ua.zentix.destruction.Destruction;
import ua.zentix.destruction.client.DestructionClient;
import ua.zentix.destruction.game.Falls;

/**
 * Films a scene of the lab: {@code -Dlab.film=<scene>} on the client run. Frames are thirty a second of game time however slowly they are
 * drawn: the server goes a tick only when the film has come that far. The clip is {@code film/<scene>.mp4} in the game folder.
 */
@Mod(value = Base.ID, dist = Dist.CLIENT)
public final class Film {
    private static final int FPS = 30, GROUND = 64;
    private static final String SCENE = System.getProperty("lab.film", "");

    /** Where the camera looks and from where, blocks; how long, s. */
    private record Scene(double w, double d, double high, double far, double from, double up, float lasts) {}

    private static Scene scene() {
        return switch (SCENE) {
            case "cottage" -> new Scene(9, 7, 3, 20, 55, 9, 8);
            case "cut" -> new Scene(33, 13, 12, 62, 60, 22, 14);
            default -> new Scene(33, 13, 13, 62, 60, 20, 14);
        };
    }

    private final Scene scene = scene();
    private final Semaphore go = new Semaphore(0), done = new Semaphore(0);
    private volatile boolean filming, built;
    private boolean opened;
    private int ticks, frame, told;
    private long clock, drawn, worst;
    private int most;
    private Process ffmpeg;
    private OutputStream out;

    public Film() {
        if (SCENE.isEmpty()) return;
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
            onServer(l -> l.setDayTime(2600));
        }
        if (ticks == 60) onServer(l -> {
            if (SCENE.equals("cottage")) House.cottage(l, o);
            else House.flats(l, o, 33, 13, 9);
            built = true;
        });
        if (ticks < 160 || !built || !mc.levelRenderer.hasRenderedAllSections()) return;
        try {
            new File("film").mkdirs();
            var t = mc.getMainRenderTarget();
            ffmpeg = new ProcessBuilder("ffmpeg", "-y", "-nostdin", "-loglevel", "warning", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", t.width + "x" + t.height, "-r", "" + FPS, "-i", "-", "-c:v", "libx264", "-crf", "18", "-preset",
                    "veryfast", "-pix_fmt", "yuv420p", "-movflags", "+faststart", "film/" + SCENE + ".mp4").redirectErrorStream(true).redirectOutput(new File("film/ffmpeg.log")).start();
        } catch (IOException x) {
            throw new IllegalStateException(x);
        }
        out = ffmpeg.getOutputStream();
        clock = Util.getNanos();
        Util.timeSource = () -> clock;
        filming = true;
    }

    /** What happens at which second of the film; server thread. */
    private static void act(ServerLevel l, int tick) {
        BlockPos o = new BlockPos(0, GROUND, 0);
        if (tick != 20) return;
        Falls.Event e = Destruction.falls(l).open(l, o.offset(4, 0, 6), null);
        BlockPos a, b;
        Vec3 from;
        switch (SCENE) {
            case "cottage" -> {
                a = o;
                b = o.offset(8, 2, 1);
                from = new Vec3(4, 1, -2);
            }
            case "cut" -> {
                a = o;
                b = o.offset(32, 3, 12);
                from = new Vec3(16, 0, 6);
            }
            default -> {
                a = o.offset(0, 0, 4);
                b = o.offset(11, 6, 12);
                from = new Vec3(5, 2, 14);
            }
        }
        for (BlockPos p : BlockPos.betweenClosed(a, b)) {
            Vec3 way = new Vec3(p.getX() + .5, p.getY() + .5 - GROUND, p.getZ() + .5).subtract(from);
            e.remove(p.immutable(), way.normalize().scale(18 / (1 + way.length() * .3)), (p.getX() + p.getZ() + p.getY()) % 3 == 0);
        }
        e.close();
    }

    private void before(RenderFrameEvent.Pre e) {
        var mc = Minecraft.getInstance();
        if (!built || mc.player == null) return;
        if (filming) {
            clock += 1_000_000_000L / FPS;
            // a tick of the server for a twentieth of a second of film
            while (told < frame * 20 / FPS) {
                int now = told++;
                onServer(l -> act(l, now));
                go.release();
                done.acquireUninterruptibly();
                Thread.yield();
            }
        }
        double t = frame / (double) FPS, a = Math.toRadians(scene.from + t * 1.2), cx = scene.w / 2, cz = scene.d / 2, x = cx + Math.cos(a) * scene.far, y = GROUND + scene.up, z = cz + Math.sin(a) * scene.far;
        var p = mc.player;
        p.moveTo(x, y - p.getEyeHeight(), z, (float) Math.toDegrees(Math.atan2(cz - z, cx - x)) - 90, (float) -Math.toDegrees(Math.atan2(GROUND + scene.high - y, Math.hypot(cx - x, cz - z))));
        p.setOldPosAndRot();
        p.setDeltaMovement(Vec3.ZERO);
    }

    private void after(RenderFrameEvent.Post e) {
        if (!filming) return;
        var mc = Minecraft.getInstance();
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
        if (frame < scene.lasts * FPS) return;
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
