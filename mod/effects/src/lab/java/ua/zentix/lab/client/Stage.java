package ua.zentix.lab.client;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Locale;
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
import ua.zentix.lab.LabScene;

/**
 * Plays a {@link LabScene} in a flat world without anyone at the keyboard and leaves pictures: {@code tools/parts_shots.sh <scene> <seconds,…>}. Off without
 * {@code -Dzentix.lab.scene}.
 */
@Mod(value = Base.ID, dist = Dist.CLIENT)
public final class Stage {
    /** Ground of the flat world: first air. */
    private static final BlockPos O = new BlockPos(0, -60, 0);

    private final LabScene scene;
    private final String[] shots = System.getProperty("zentix.lab.shots", "1,4").split(",");
    /** A clip as well: seconds of it, 0: none. */
    private final double clip = Double.parseDouble(System.getProperty("zentix.lab.clip", "0"));
    /**
     * From the start on the game goes by the pictures, not by the clock: a frame is a tick, for a clip two thirds of one. So a scene on the CPU, a second a
     * frame, is the same scene.
     */
    private static final int FPS = 30;
    private final Semaphore go = new Semaphore(0), done = new Semaphore(0);
    private volatile boolean paced;
    private long clock;
    private int frame, told;
    private Process ffmpeg;
    private boolean opened;
    private int ticks, began = -1, taken;

    public Stage() {
        String name = System.getProperty("zentix.lab.scene", "");
        scene = name.isBlank() ? null : LabScene.ALL.get(name);
        if (scene == null) {
            if (!name.isBlank()) throw new IllegalArgumentException("no lab scene " + name + "; there are " + LabScene.ALL.keySet());
            return;
        }
        NeoForge.EVENT_BUS.addListener(this::open);
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> pace());
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post e) -> shown());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre e) -> {
            if (paced) go.acquireUninterruptibly();
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (paced) done.release();
        });
    }

    private void open(ScreenEvent.Init.Post e) {
        if (opened || !(e.getScreen() instanceof TitleScreen)) return;
        opened = true;
        String name = "lab_" + System.currentTimeMillis();
        var rules = new GameRules();
        for (var r : List.of(GameRules.RULE_DAYLIGHT, GameRules.RULE_WEATHER_CYCLE, GameRules.RULE_DOMOBSPAWNING)) rules.getRule(r).set(false, null);
        Minecraft.getInstance().createWorldOpenFlows().createFreshLevel(name, new LevelSettings(name, GameType.SPECTATOR, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT),
                new WorldOptions(1, false, false), access -> {
                    var biomes = access.lookupOrThrow(Registries.BIOME);
                    var flat = FlatLevelGeneratorSettings.getDefault(biomes, access.lookupOrThrow(Registries.STRUCTURE_SET), access.lookupOrThrow(Registries.PLACED_FEATURE))
                            .withBiomeAndLayers(List.of(new FlatLayerInfo(1, Blocks.BEDROCK), new FlatLayerInfo(2, Blocks.DIRT), new FlatLayerInfo(1, Blocks.GRASS_BLOCK)), Optional.empty(), biomes.getOrThrow(Biomes.PLAINS));
                    return WorldPresets.createNormalWorldDimensions(access).replaceOverworldGenerator(access, new FlatLevelSource(flat));
                }, e.getScreen());
    }

    private void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) return;
        ServerLevel world = mc.getSingleplayerServer().overworld();
        ticks++;
        if (ticks == 1) {
            mc.options.hideGui = true;
            mc.getSingleplayerServer().execute(() -> {
                world.setDayTime(Long.getLong("zentix.lab.day", 10_200));
                scene.build(world, O);
            });
        }
        look(mc);
        if (began >= 0 || ticks <= 60 || !mc.levelRenderer.hasRenderedAllSections()) return;
        began = ticks;
        if (clip > 0) film(mc);
        clock = Util.getNanos();
        Util.timeSource = () -> clock;
        paced = true;
    }

    private int rate() {
        return clip > 0 ? FPS : 20;
    }

    private void pace() {
        if (!paced) return;
        clock += 1_000_000_000L / rate();
        while (told <= frame * 20 / rate()) {
            if (told++ == 0) Minecraft.getInstance().getSingleplayerServer().execute(() -> scene.start(Minecraft.getInstance().getSingleplayerServer().overworld(), O));
            go.release();
            done.acquireUninterruptibly();
        }
    }

    private void shown() {
        if (!paced) return;
        double now = (double) frame++ / rate();
        Minecraft mc = Minecraft.getInstance();
        boolean shot = taken < shots.length && now >= Double.parseDouble(shots[taken]);
        try (var picture = shot || clip > 0 ? Screenshot.takeScreenshot(mc.getMainRenderTarget()) : null) {
            if (shot) {
                File out = new File(String.format(Locale.ROOT, "shots/%s-%05.1f.png", System.getProperty("zentix.lab.scene"), Double.parseDouble(shots[taken++])));
                out.getParentFile().mkdirs();
                picture.writeToFile(out);
                System.out.println("LAB shot " + out.getAbsolutePath());
            }
            if (clip > 0) {
                int[] px = picture.getPixelsRGBA();
                ByteBuffer b = ByteBuffer.allocate(px.length * 4).order(ByteOrder.LITTLE_ENDIAN);
                b.asIntBuffer().put(px);
                ffmpeg.getOutputStream().write(b.array());
            }
            if (taken < shots.length || now < clip) return;
            if (clip > 0) {
                ffmpeg.getOutputStream().close();
                ffmpeg.waitFor();
            }
        } catch (IOException | InterruptedException x) {
            throw new IllegalStateException(x);
        }
        System.out.println("LAB done");
        System.out.flush();
        Runtime.getRuntime().halt(0);
    }

    private void film(Minecraft mc) {
        var t = mc.getMainRenderTarget();
        File out = new File("shots/" + System.getProperty("zentix.lab.scene") + ".mp4");
        out.getParentFile().mkdirs();
        try {
            ffmpeg = new ProcessBuilder("ffmpeg", "-y", "-nostdin", "-loglevel", "warning", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", t.width + "x" + t.height, "-r", "" + FPS, "-i", "-", "-c:v", "libx264", "-crf", "18",
                    "-preset", "veryfast", "-pix_fmt", "yuv420p", "-movflags", "+faststart", out.getPath()).redirectErrorStream(true).redirectOutput(new File("shots/ffmpeg.log")).start();
        } catch (IOException x) {
            throw new UncheckedIOException(x);
        }
    }

    private void look(Minecraft mc) {
        Vec3 from = scene.eye().add(Vec3.atLowerCornerOf(O)), to = scene.target().add(Vec3.atLowerCornerOf(O)), d = to.subtract(from);
        mc.player.moveTo(from.x, from.y - mc.player.getEyeHeight(), from.z, (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90, (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
        mc.player.setOldPosAndRot();
        mc.player.setDeltaMovement(Vec3.ZERO);
    }
}
