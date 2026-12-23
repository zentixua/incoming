package ua.zentix.together;

import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.flat.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.together.destruction.Wreck;
import ua.zentix.together.scene.*;

/** Films a house that burns from a careless hearth, in a flat world: game time follows the captured frames, 30 a second, however slowly they render. */
@Mod(value = "together", dist = Dist.CLIENT) public final class Film {
    private static final int FPS = 30; private static final BlockPos O = new BlockPos(0, 64, 0); private static final double LIT = .4, END = Double.parseDouble(System.getProperty("probe.end", "30"));
    private final double[] shots = Arrays.stream(System.getProperty("probe.shots", "").split(",")).filter(s -> !s.isBlank()).mapToDouble(Double::parseDouble).toArray();
    private boolean opened; private int ticks, frame = -1; private long clock; private volatile Site site; private Picture picture; private Pieces pieces; private Process ff; private OutputStream out; private PrintWriter log;
    private double serverMs, passMax; private int served; private boolean lit; private final ua.zentix.together.fire.Flames flames = new ua.zentix.together.fire.Flames(); private final Set<BlockPos> lamps = new HashSet<>();

    public Film() { NeoForge.EVENT_BUS.register(this); NeoForge.EVENT_BUS.register(Scene.ONE); }

    @SubscribeEvent public void screen(ScreenEvent.Init.Post e) {
        if (opened || !(e.getScreen() instanceof TitleScreen)) return; opened = true;
        var mc = Minecraft.getInstance(); String w = "together_" + System.currentTimeMillis(); GameRules r = new GameRules();
        for (var rule : List.of(GameRules.RULE_DAYLIGHT, GameRules.RULE_WEATHER_CYCLE, GameRules.RULE_DOMOBSPAWNING, GameRules.RULE_DOFIRETICK)) r.getRule(rule).set(false, null);
        mc.createWorldOpenFlows().createFreshLevel(w, new LevelSettings(w, GameType.SPECTATOR, false, Difficulty.PEACEFUL, true, r, WorldDataConfiguration.DEFAULT), new WorldOptions(1, false, false), reg -> {
            var b = reg.lookupOrThrow(Registries.BIOME);
            var flat = FlatLevelGeneratorSettings.getDefault(b, reg.lookupOrThrow(Registries.STRUCTURE_SET), reg.lookupOrThrow(Registries.PLACED_FEATURE))
                    .withBiomeAndLayers(List.of(new FlatLayerInfo(1, Blocks.BEDROCK), new FlatLayerInfo(123, Blocks.STONE), new FlatLayerInfo(3, Blocks.DIRT), new FlatLayerInfo(1, Blocks.GRASS_BLOCK)), Optional.empty(), b.getOrThrow(Biomes.PLAINS));
            return WorldPresets.createNormalWorldDimensions(reg).replaceOverworldGenerator(reg, new FlatLevelSource(flat));
        }, e.getScreen());
    }
    private static ServerLevel world() { return Minecraft.getInstance().getSingleplayerServer().overworld(); }
    /** the server's part of a frame, waited for: the film shows every step of it */
    private static <T> T serve(java.util.function.Supplier<T> what) { return CompletableFuture.supplyAsync(what, Minecraft.getInstance().getSingleplayerServer()).join(); }

    @SubscribeEvent public void tick(ClientTickEvent.Post e) throws Exception {
        var mc = Minecraft.getInstance(); if (mc.level == null || mc.player == null) return; ticks++;
        if (ticks == 1) { mc.options.hideGui = true; serve(() -> { world().setDayTime(Long.getLong("probe.day", 10200)); return 0; }); }
        if (ticks == 60) serve(() -> { House.build(world(), O); Garden.plant(world(), O); Hearthside.build(world(), O); return 0; });
        if (ticks == 160) { Together.model(); site = serve(() -> new Site(world(), House.box(O), 7, 2)); site.blaze.pace = Double.parseDouble(System.getProperty("probe.pace", "7")); site.blaze.burn.windX = Scene.ONE.wind.x(); site.blaze.burn.windZ = Scene.ONE.wind.z(); site.running.start(site.blaze); picture = new Picture(site); NeoForge.EVENT_BUS.register(pieces = new Pieces(site)); flames.windX = Scene.ONE.wind.x(); flames.windZ = Scene.ONE.wind.z(); NeoForge.EVENT_BUS.register(flames); }
        if (ticks > 220 && frame < 0 && mc.levelRenderer.hasRenderedAllSections()) start(mc);
    }
    private void start(Minecraft mc) throws Exception {
        new File("out").mkdirs(); int w = mc.getMainRenderTarget().width, h = mc.getMainRenderTarget().height; log = new PrintWriter("out/" + Site.class.getSimpleName().toLowerCase(Locale.ROOT) + ".csv"); System.out.println("FILM start " + w + "x" + h);
        if (shots.length == 0) {
            ff = new ProcessBuilder("ffmpeg", "-y", "-nostdin", "-loglevel", "warning", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", w + "x" + h, "-r", "" + FPS, "-i", "-", "-c:v", "libx264", "-crf", "6", "-preset", "veryfast", "-pix_fmt", "yuv420p", "out/house.mp4").redirectErrorStream(true).redirectOutput(new File("out/ffmpeg.log")).start(); out = ff.getOutputStream();
        }
        clock = Util.getNanos(); Util.timeSource = () -> clock; frame = 0;
    }
    @SubscribeEvent public void pre(RenderFrameEvent.Pre e) {
        var mc = Minecraft.getInstance(); if (site == null || mc.player == null) return; double t = Math.max(0, frame) / (double) FPS;
        if (frame >= 0) { clock += 1_000_000_000L / FPS; step(mc, t); }
        camera(mc, t);
    }
    private void step(Minecraft mc, double t) {
        boolean start = !lit && t >= LIT; lit |= start;
        List<Wreck.Change> done = serve(() -> {
            if (start) for (BlockPos p : Hearthside.LIT) site.blaze.light(O.offset(p));
            site.model(); site.model(); long a = System.nanoTime(); var c = site.apply(); if (frame % 3 != 2) site.running.tick(); if (frame > LIT * FPS) { serverMs += (System.nanoTime() - a) / 1e6; served++; } return c;
        });
        looks(mc);
        // the same change at the same frame, before the server's packet brings it: a piece must not fly out of a block that still stands
        for (var c : done) if (mc.level.getBlockState(c.at()) != c.state()) { mc.level.setBlock(c.at(), c.state(), 2 | 16); if (!c.state().isAir()) say(t, "land", Vec3.atCenterOf(c.at()), 1); }
        var low = Vec3.atLowerCornerOf(site.wreck.low); for (float[] c : site.wreck.sim.crumbs) say(t, "break", low.add(c[1], c[2], c[3]), 1); for (float[] c : site.wreck.sim.dust) say(t, "blow", low.add(c[0], c[1], c[2]), c[3]);
        if (frame % 15 == 0) for (var h : site.blaze.state()) say(t, "fire", h.at(), h.watts());
        flames.step(1. / FPS); picture.frame(1. / FPS);
    }
    /** What the library will do on the client: build anew the sections whose blocks changed their look, and light the place by its flames (client side only: the world has no such blocks). */
    private void looks(Minecraft mc) {
        for (long s : ua.zentix.together.fire.Marks.changed()) mc.levelRenderer.setSectionDirty(net.minecraft.core.SectionPos.x(s), net.minecraft.core.SectionPos.y(s), net.minecraft.core.SectionPos.z(s));
        if (frame % 10 != 0) return; Set<BlockPos> now = new HashSet<>();
        for (var h : site.blaze.state()) for (BlockPos p : BlockPos.withinManhattan(BlockPos.containing(h.at()), 2, 2, 2)) if (mc.level.getBlockState(p).isAir() || mc.level.getBlockState(p).is(Blocks.LIGHT)) { now.add(p.immutable()); break; }
        for (BlockPos p : lamps) if (!now.contains(p) && mc.level.getBlockState(p).is(Blocks.LIGHT)) mc.level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
        for (BlockPos p : now) if (!mc.level.getBlockState(p).is(Blocks.LIGHT)) mc.level.setBlock(p, Blocks.LIGHT.defaultBlockState(), 2 | 16); lamps.clear(); lamps.addAll(now);
    }
    private void say(double t, String what, Vec3 at, double much) { Vec3 c = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(); log.printf(Locale.ROOT, "%.3f,%s,%.2f,%.3f,%.3f%n", t, what, at.distanceTo(c), much, at.subtract(c).normalize().dot(side)); }
    private Vec3 side = new Vec3(1, 0, 0);

    private void camera(Minecraft mc, double t) {
        double k = t / END, a = Math.toRadians(-118 + 26 * k), r = 25 + 3 * Math.min(1, t / 4), cx = O.getX() + 6.8, cz = O.getZ() + 4.5, cy = O.getY() + 5.2 + 1.6 * Math.min(1, Math.max(0, t - 2) / 6), s = Scene.ONE.shaken();
        double x = cx + Math.cos(a) * r + Math.sin(t * 70) * s, y = O.getY() + 3.4 + 2.2 * k + Math.cos(t * 83) * s, z = cz + Math.sin(a) * r; side = new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(-1);
        var p = mc.player; float yaw = (float) Math.toDegrees(Math.atan2(cz - z, cx - x)) - 90, pitch = (float) -Math.toDegrees(Math.atan2(cy - y, Math.hypot(cx - x, cz - z)));
        p.moveTo(x, y - p.getEyeHeight(), z, yaw, pitch); p.setOldPosAndRot(); p.setDeltaMovement(Vec3.ZERO);
    }
    @SubscribeEvent public void post(RenderFrameEvent.Post e) { try { shot(); } catch (Exception x) { x.printStackTrace(); Runtime.getRuntime().halt(1); } }
    private void shot() throws Exception {
        if (frame < 0) return; var mc = Minecraft.getInstance(); double t = frame / (double) FPS; passMax = Math.max(passMax, Scene.ONE.passMs);
        if (out != null) try (var im = Screenshot.takeScreenshot(mc.getMainRenderTarget())) { int[] px = im.getPixelsRGBA(); var bf = ByteBuffer.allocate(px.length * 4).order(ByteOrder.LITTLE_ENDIAN); bf.asIntBuffer().put(px); out.write(bf.array()); }
        else for (double s : shots) if (Math.abs(s - t) < .5 / FPS) try (var im = Screenshot.takeScreenshot(mc.getMainRenderTarget())) { im.writeToFile(new File(String.format(Locale.ROOT, "out/%05.2f.png", s))); }
        if (++frame % 30 == 0) System.out.printf(Locale.ROOT, "FILM %d s, pieces %d (most faces %d, worst build %.1f ms), burning %d, burnt out %d, fire worst %.2f mean %.2f ms a tick, smoke pass worst %.1f ms, standing %d of %d, server part %.2f ms a frame%n", frame / 30, site.wreck.sim.bodies.size(), pieces.most, pieces.worstMs, site.blaze.burning(), site.blaze.burntOut, site.blaze.worstMs, site.blaze.meanMs(), passMax, site.wreck.sim.count(0), site.wreck.sim.n, serverMs / Math.max(1, served));
        if (t < (shots.length > 0 ? Arrays.stream(shots).max().getAsDouble() : END)) return;
        log.close(); if (out != null) { out.close(); ff.waitFor(); } System.out.println("FILM done"); System.out.flush(); Runtime.getRuntime().halt(0);
    }
}
