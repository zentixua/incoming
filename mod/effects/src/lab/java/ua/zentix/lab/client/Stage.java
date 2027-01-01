package ua.zentix.lab.client;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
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
import ua.zentix.destruction.client.Drawn;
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
    /** From the start on the game goes by the pictures, not by the clock: a frame is a tick. So a scene on the CPU, a second a frame, is the same scene. */
    private final Semaphore go = new Semaphore(0), done = new Semaphore(0);
    private volatile boolean paced;
    /** Only heard, by the clock of life: nothing is drawn. */
    private static final boolean HEARD = Boolean.getBoolean("zentix.lab.sound");
    /**
     * {@code -Dzentix.lab.live}: by the clock of life and drawn, the last picture's second is the end; tells how long the sections a fall changes take to be drawn anew
     * ({@link Drawn}), which a paced scene hides.
     */
    private static final boolean LIVE = System.getProperty("zentix.lab.live") != null;
    /** {@code LAB_LIVE=last}: goes on until nothing falls any more, and compares the worlds ({@link #world}). */
    private static final boolean LAST = "last".equals(System.getProperty("zentix.lab.live"));
    private final List<float[]> waits = new ArrayList<>();
    /** The longest frames of a live scene: ms, when, ms the falls' news took in it, blocks gone with them, ms of drawing the pieces, and of the longest tick of news: a slow frame has several. */
    private final List<double[]> frames = new ArrayList<>();
    private long clock, start, last;
    private int frame, told;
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
        flat(e.getScreen());
    }

    /** Opens a new flat world where nothing happens by itself. */
    static void flat(Screen from) {
        String name = "lab_" + System.currentTimeMillis();
        var rules = new GameRules();
        for (var r : List.of(GameRules.RULE_DAYLIGHT, GameRules.RULE_WEATHER_CYCLE, GameRules.RULE_DOMOBSPAWNING)) rules.getRule(r).set(false, null);
        Minecraft.getInstance().createWorldOpenFlows().createFreshLevel(name, new LevelSettings(name, GameType.SPECTATOR, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT),
                new WorldOptions(1, false, false), access -> {
                    var biomes = access.lookupOrThrow(Registries.BIOME);
                    var flat = FlatLevelGeneratorSettings.getDefault(biomes, access.lookupOrThrow(Registries.STRUCTURE_SET), access.lookupOrThrow(Registries.PLACED_FEATURE))
                            .withBiomeAndLayers(List.of(new FlatLayerInfo(1, Blocks.BEDROCK), new FlatLayerInfo(2, Blocks.DIRT), new FlatLayerInfo(1, Blocks.GRASS_BLOCK)), Optional.empty(), biomes.getOrThrow(Biomes.PLAINS));
                    return WorldPresets.createNormalWorldDimensions(access).replaceOverworldGenerator(access, new FlatLevelSource(flat));
                }, from);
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
        if (HEARD && began >= 0 && ticks - began > 20 * Double.parseDouble(shots[shots.length - 1])) end();
        if (began >= 0 || ticks <= 60 || !mc.levelRenderer.hasRenderedAllSections()) return;
        began = ticks;
        if (HEARD) {
            mc.noRender = true;
            mc.getSingleplayerServer().execute(() -> scene.start(world, O));
            return;
        }
        if (LIVE) {
            Drawn.lab = (section, frames, waited) -> waits.add(new float[]{frames, waited * 1000});
            start = System.nanoTime();
            mc.getSingleplayerServer().execute(() -> scene.start(world, O));
            return;
        }
        clock = Util.getNanos();
        Util.timeSource = () -> clock;
        paced = DestructionClient.shown().exact = true;
    }

    private void pace() {
        if (!paced) return;
        clock += 50_000_000;
        while (told <= frame) {
            if (told++ == 0) Minecraft.getInstance().getSingleplayerServer().execute(() -> scene.start(Minecraft.getInstance().getSingleplayerServer().overworld(), O));
            go.release();
            done.acquireUninterruptibly();
        }
    }

    private void shown() {
        if (!paced && start == 0) return;
        double now = start != 0 ? (System.nanoTime() - start) / 1e9 : frame / 20.;
        frame++;
        if (LIVE) {
            var falls = DestructionClient.shown();
            long t = System.nanoTime();
            if (last != 0) frames.add(new double[]{(t - last) / 1e6, now, falls.toldNs / 1e6, falls.gone, falls.drawNs / 1e6, falls.toldMost / 1e6});
            last = t;
            falls.toldNs = falls.toldMost = falls.drawNs = falls.gone = 0;
        }
        Minecraft mc = Minecraft.getInstance();
        if (taken < shots.length && now >= Double.parseDouble(shots[taken])) {
            File out = new File(String.format(Locale.ROOT, "shots/%s-%05.1f.png", System.getProperty("zentix.lab.scene"), Double.parseDouble(shots[taken++])));
            out.getParentFile().mkdirs();
            try (var picture = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                picture.writeToFile(out);
            } catch (IOException x) {
                throw new UncheckedIOException(x);
            }
            System.out.println("LAB shot " + out.getAbsolutePath());
        }
        if (taken < shots.length || LAST && DestructionClient.shown().busy()) return;
        if (LIVE) {
            world(mc);
            for (int kind : new int[]{0, Drawn.WAITS, Drawn.NOTHING}) {
                List<float[]> of = waits.stream().filter(w -> kind == 0 ? w[0] >= 0 : w[0] == kind).toList();
                double[] ms = of.stream().mapToDouble(w -> w[1]).sorted().toArray(), frames = of.stream().mapToDouble(w -> w[0]).sorted().toArray();
                System.out.printf(Locale.ROOT, "LAB waits %s: %d, median %.0f ms %.0f frames, 95%% %.0f ms %.0f frames, most %.0f ms %.0f frames%n", kind == 0 ? "drawn anew" : kind == Drawn.WAITS ? "given up" : "out of sight", ms.length,
                        at(ms, .5), at(frames, .5), at(ms, .95), at(frames, .95), at(ms, 1), at(frames, 1));
            }
            System.out.printf(Locale.ROOT, "LAB %.1f frames a second%n", frame / now);
            frames.stream().sorted((a, b) -> Double.compare(b[0], a[0])).limit(8).forEach(f -> System.out.printf(Locale.ROOT, "LAB frame %.0f ms at %.2f s: the falls' news %.1f ms, a tick of it %.1f at most, with %.0f blocks gone, pieces drawn in %.1f ms%n", f[0], f[1], f[2], f[5], f[3], f[4]));
        }
        end();
    }

    /** Whether the player's world is the server's, round the scene: blocks, heights, the sky's reach and light. */
    private static void world(Minecraft mc) {
        if (DestructionClient.shown().busy()) {
            System.out.println("LAB world: not compared, a fall goes on");
            return;
        }
        int[] n = new int[5];
        mc.getSingleplayerServer().submit(() -> {
            ServerLevel theirs = mc.getSingleplayerServer().overworld();
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int cx = -2; cx <= 5; cx++) for (int cz = -2; cz <= 5; cz++) {
                LevelChunk ours = mc.level.getChunkSource().getChunk(cx, cz, false), its = theirs.getChunk(cx, cz);
                if (ours == null) continue;
                for (int i = 0; i < 256; i++) {
                    int x = cx << 4 | i & 15, z = cz << 4 | i >> 4;
                    for (var h : new Heightmap.Types[]{Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.WORLD_SURFACE}) if (ours.getHeight(h, x, z) != its.getHeight(h, x, z)) n[1]++;
                    if (ours.getSkyLightSources().getLowestSourceY(x & 15, z & 15) != its.getSkyLightSources().getLowestSourceY(x & 15, z & 15)) n[2]++;
                    for (int y = theirs.getMinBuildHeight(); y < 140; y++) {
                        p.set(x, y, z);
                        if (ours.getBlockState(p) != its.getBlockState(p)) n[0]++;
                        if (mc.level.getBrightness(LightLayer.SKY, p) != theirs.getBrightness(LightLayer.SKY, p)) n[3]++;
                        if (mc.level.getBrightness(LightLayer.BLOCK, p) != theirs.getBrightness(LightLayer.BLOCK, p)) n[4]++;
                    }
                }
            }
        }).join();
        System.out.printf("LAB world: %d blocks, %d heights, %d columns of sky, %d places in the sky's light and %d in the lamps' are not the server's: %s%n", n[0], n[1], n[2], n[3], n[4], n[0] + n[1] + n[2] == 0 ? "PASS" : "FAIL");
    }

    private static double at(double[] sorted, double share) {
        return sorted.length == 0 ? 0 : sorted[(int) Math.round((sorted.length - 1) * share)];
    }

    private static void end() {
        System.out.println("LAB done");
        System.out.flush();
        // halt leaves no time to write a recording asked for by LAB_JVM
        if (jdk.jfr.FlightRecorder.isInitialized()) jdk.jfr.FlightRecorder.getFlightRecorder().getRecordings().forEach(jdk.jfr.Recording::stop);
        Runtime.getRuntime().halt(0);
    }

    private void look(Minecraft mc) {
        look(mc, scene, O);
    }

    /** Puts the player where the scene is looked at from. */
    static void look(Minecraft mc, LabScene scene, BlockPos at) {
        Vec3 from = scene.eye().add(Vec3.atLowerCornerOf(at)), to = scene.target().add(Vec3.atLowerCornerOf(at)), d = to.subtract(from);
        mc.player.moveTo(from.x, from.y - mc.player.getEyeHeight(), from.z, (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90, (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
        mc.player.setOldPosAndRot();
        mc.player.setDeltaMovement(Vec3.ZERO);
    }
}
