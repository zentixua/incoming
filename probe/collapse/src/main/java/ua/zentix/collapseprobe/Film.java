package ua.zentix.collapseprobe;

import com.mojang.blaze3d.vertex.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;
import net.minecraft.Util;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.renderer.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.Registries;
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
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Films one scene in a flat world: game time follows the captured frames (30 a second), however slowly they render. */
@Mod(value = "collapseprobe", dist = Dist.CLIENT) public class Film {
    static final int BY = 64, FPS = 30; static final Mat[] M = Mat.values();
    private boolean opened, built; private int ticks, frame = -1, hit; private long clock; private Sim sim; private Scenes.Scene sc; private Process ff; private OutputStream out;
    private final Random rnd = new Random(3); private long drawNs, drawSum; private int draws; private int drawMax; private float shake;

    public Film() { if (P.MODE.equals("film")) NeoForge.EVENT_BUS.register(this); }

    @SubscribeEvent public void screen(ScreenEvent.Init.Post e) {
        if (opened || !(e.getScreen() instanceof TitleScreen)) return; opened = true;
        var mc = Minecraft.getInstance(); String w = "collapse_" + System.currentTimeMillis(); GameRules r = new GameRules();
        r.getRule(GameRules.RULE_DAYLIGHT).set(false, null); r.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null); r.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        mc.createWorldOpenFlows().createFreshLevel(w, new LevelSettings(w, GameType.SPECTATOR, false, Difficulty.PEACEFUL, true, r, WorldDataConfiguration.DEFAULT), new WorldOptions(1, false, false), reg -> {
            var b = reg.lookupOrThrow(Registries.BIOME);
            var flat = FlatLevelGeneratorSettings.getDefault(b, reg.lookupOrThrow(Registries.STRUCTURE_SET), reg.lookupOrThrow(Registries.PLACED_FEATURE))
                    .withBiomeAndLayers(List.of(new FlatLayerInfo(1, Blocks.BEDROCK), new FlatLayerInfo(123, Blocks.STONE), new FlatLayerInfo(3, Blocks.DIRT), new FlatLayerInfo(1, Blocks.GRASS_BLOCK)), Optional.empty(), b.getOrThrow(Biomes.PLAINS));
            return WorldPresets.createNormalWorldDimensions(reg).replaceOverworldGenerator(reg, new FlatLevelSource(flat));
        }, e.getScreen());
    }
    @SubscribeEvent public void tick(ClientTickEvent.Post e) throws Exception {
        var mc = Minecraft.getInstance(); if (mc.level == null || mc.player == null) return; ticks++;
        if (ticks == 1) { mc.options.hideGui = true; mc.getSingleplayerServer().execute(() -> mc.getSingleplayerServer().overworld().setDayTime(2600)); }
        if (ticks == 80) {
            Sim.load(SimTest.lib()); sc = Scenes.get(P.SCENE); sim = new Sim(sc.nx(), sc.ny(), sc.nz(), sc.vox(), 7, 3);
            for (int i = 0; i < sim.n; i++) { BlockPos p = new BlockPos(sim.px[i], BY + sim.py[i], sim.pz[i]); var s = P.state(M[sim.mat[i]]); mc.level.setBlock(p, s, 2 | 16); mc.getSingleplayerServer().execute(() -> mc.getSingleplayerServer().overworld().setBlock(p, s, 16 | 32)); }
            built = true;
        }
        if (ticks > 200 && frame < 0 && mc.levelRenderer.hasRenderedAllSections()) {
            new File("out").mkdirs(); int W = mc.getMainRenderTarget().width, H = mc.getMainRenderTarget().height;
            ff = new ProcessBuilder("ffmpeg", "-y", "-nostdin", "-loglevel", "info", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", W + "x" + H, "-r", "" + FPS, "-i", "-", "-c:v", "libx264", "-crf", "17", "-preset", "veryfast", "-pix_fmt", "yuv420p", "-movflags", "+faststart", "out/" + P.SCENE + ".mp4").redirectErrorStream(true).redirectOutput(new File("out/ffmpeg.log")).start(); System.out.println("FILM start " + W + "x" + H);
            out = ff.getOutputStream(); clock = Util.getNanos(); Util.timeSource = () -> clock; frame = 0;
        }
    }
    @SubscribeEvent public void pre(RenderFrameEvent.Pre e) {
        var mc = Minecraft.getInstance(); if (!built || mc.player == null) return;
        if (frame >= 0) { clock += 1_000_000_000L / FPS; for (int k = 0; k < 60 / FPS; k++) { if (hit < sc.hits().length && sim.time >= sc.hits()[hit].t()) boom(mc, sc.hits()[hit++]); sim.step(); drain(mc); } }
        float t = Math.max(0, frame) / (float) FPS; double a = Math.toRadians(sc.az() + t * 1.1), cx = sc.nx() / 2., cz = sc.nz() / 2.; shake *= .86f;
        double x = cx + Math.cos(a) * sc.r() + Math.sin(t * 70) * shake, y = BY + sc.h() + Math.cos(t * 83) * shake, z = cz + Math.sin(a) * sc.r(), ty = BY + sc.ty();
        var p = mc.player; float yaw = (float) Math.toDegrees(Math.atan2(cz - z, cx - x)) - 90, pitch = (float) -Math.toDegrees(Math.atan2(ty - y, Math.hypot(cx - x, cz - z)));
        p.moveTo(x, y - p.getEyeHeight(), z, yaw, pitch); p.setOldPosAndRot(); p.setDeltaMovement(Vec3.ZERO);
    }
    private void boom(Minecraft mc, Scenes.Hit h) {
        sim.blast(h); shake = .45f; double x = h.x(), y = BY + h.y(), z = h.z(); mc.level.addParticle(ParticleTypes.EXPLOSION_EMITTER, true, x, y, z, 1, 0, 0);
        for (int i = 0; i < 120; i++) puff(mc, x + g() * 1.5, y + Math.abs(g()), z + g() * 1.5, g() * .25, Math.abs(g()) * .15, g() * .25, 3, 70);
    }
    /** stand-in dust; the mod has its own */
    private void puff(Minecraft mc, double x, double y, double z, double vx, double vy, double vz, float size, int life) {
        var p = mc.particleEngine.createParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y, z, vx, vy, vz); if (p == null) return;
        float k = .62f + rnd.nextFloat() * .2f; p.setColor(k, k * .96f, k * .9f); p.scale(size * (.6f + rnd.nextFloat() * .8f)); p.setLifetime((int) (life * (.6f + rnd.nextFloat() * .8f)));
    }
    private double g() { return rnd.nextGaussian(); }
    private void drain(Minecraft mc) {
        var l = mc.level; var air = Blocks.AIR.defaultBlockState();
        for (int[] r : sim.removed) l.setBlock(new BlockPos(r[1], BY + r[2], r[3]), air, 2 | 16);
        for (int[] r : sim.placed) if (sim.at(r[1], r[2], r[3]) == r[0]) l.setBlock(new BlockPos(r[1], BY + r[2], r[3]), P.rubble(M[sim.mat[r[0]]], r[0]), 2 | 16);
        for (float[] c : sim.crumbs) {
            var s = P.state(M[sim.mat[(int) c[0]]]);
            for (int i = 0; i < 5; i++) l.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, s), true, c[1] + g() * .3, BY + c[2] + g() * .3, c[3] + g() * .3, c[4] / 20 + g() * .1, c[5] / 20 + g() * .1, c[6] / 20 + g() * .1);
            puff(mc, c[1] + g() * .5, BY + c[2] + .3, c[3] + g() * .5, c[4] / 40 + g() * .08, Math.abs(g()) * .02, c[6] / 40 + g() * .08, 3.5f, 60);
        }
        for (float[] c : sim.dust) puff(mc, c[0] + g() * .4, BY + c[1], c[2] + g() * .4, g() * .16 * c[3], Math.abs(g()) * .04, g() * .16 * c[3], 3 + 3 * c[3], 70);
        sim.removed.clear(); sim.placed.clear(); sim.crumbs.clear(); sim.dust.clear(); sim.gone.clear();
    }

    // ---- pieces: all in one buffer, shaded by the same side factors as chunk blocks ----
    private static final int STRIDE = 7; // x y z u v shade normal
    private record Quads(float[][] f) {}
    private final Map<Integer, float[][]> faces = new HashMap<>();
    private float[] face(int mat, Direction d) {
        return faces.computeIfAbsent(mat, k -> {
            var s = P.state(M[k]); var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(s); float[][] r = new float[6][];
            for (Direction q : Direction.values()) {
                int[] v = model.getQuads(s, q, net.minecraft.util.RandomSource.create(1), ModelData.EMPTY, null).get(0).getVertices(); float[] o = r[q.get3DDataValue()] = new float[20];
                for (int i = 0; i < 4; i++) { for (int c = 0; c < 3; c++) o[i * 5 + c] = Float.intBitsToFloat(v[i * 8 + c]) - .5f; o[i * 5 + 3] = Float.intBitsToFloat(v[i * 8 + 4]); o[i * 5 + 4] = Float.intBitsToFloat(v[i * 8 + 5]); }
            }
            return r;
        })[d.get3DDataValue()];
    }
    /** block index in the piece, direction, 4 corner occlusions */
    private record Mesh(int[] block, Direction[] dir, float[] ao) {}
    private static long key(int x, int y, int z) { return (x + 4096L) << 40 | (y + 4096L) << 20 | (z + 4096L); }
    private Mesh mesh(Sim.Body b) {
        if (b.mesh != null) return (Mesh) b.mesh; Map<Long, Integer> c = new HashMap<>(); int n = b.v.length; int[] L = new int[n * 3];
        for (int k = 0; k < n; k++) { for (int a = 0; a < 3; a++) L[k * 3 + a] = Math.round(b.o[k * 3 + a] - b.o[a]); c.put(key(L[k * 3], L[k * 3 + 1], L[k * 3 + 2]), sim.mat[b.v[k]]); }
        List<Integer> bl = new ArrayList<>(); List<Direction> ds = new ArrayList<>(); List<Float> ao = new ArrayList<>(); int glass = Mat.GLASS.ordinal();
        for (int k = 0; k < n; k++) for (Direction d : Direction.values()) {
            int x = L[k * 3] + d.getStepX(), y = L[k * 3 + 1] + d.getStepY(), z = L[k * 3 + 2] + d.getStepZ(), m = sim.mat[b.v[k]]; Integer o = c.get(key(x, y, z));
            if (o != null && (o != glass || m == glass)) continue;
            bl.add(k); ds.add(d); float[] f = face(m, d);
            for (int i = 0; i < 4; i++) {
                int[] s = {f[i * 5] > 0 ? 1 : -1, f[i * 5 + 1] > 0 ? 1 : -1, f[i * 5 + 2] > 0 ? 1 : -1}; s[d.getAxis().ordinal()] = 0; int u = s[0] == 0 ? 1 : 0, w = s[2] == 0 ? 1 : 2;
                int[] p = new int[3], q = new int[3]; p[u] = s[u]; q[w] = s[w];
                boolean A = c.containsKey(key(x + p[0], y + p[1], z + p[2])), B = c.containsKey(key(x + q[0], y + q[1], z + q[2])), C = c.containsKey(key(x + s[0], y + s[1], z + s[2]));
                ao.add(1 - .2f * ((A ? 1 : 0) + (B ? 1 : 0) + (C || A && B ? 1 : 0)));
            }
        }
        float[] ar = new float[ao.size()]; for (int i = 0; i < ar.length; i++) ar[i] = ao.get(i);
        Mesh m = new Mesh(bl.stream().mapToInt(i -> i).toArray(), ds.toArray(new Direction[0]), ar); b.mesh = m; return m;
    }
    private int light(double x, double y, double z) {
        BlockPos p = BlockPos.containing(x, y, z); var l = Minecraft.getInstance().level; int a = l.getBrightness(LightLayer.SKY, p), b = l.getBrightness(LightLayer.BLOCK, p);
        if (a < 15) a = Math.max(a, l.getBrightness(LightLayer.SKY, p.above()) - 1); return LightTexture.pack(b, a);
    }
    private int quad(BufferBuilder bb, float[] f, Direction d, Quaternionf q, float x, float y, float z, Vec3 cam, float[] ao, int ai) {
        Vector3f n = q.transform(new Vector3f(d.getStepX(), d.getStepY(), d.getStepZ())); float sh = n.x * n.x * .6f + n.z * n.z * .8f + n.y * n.y * (n.y > 0 ? 1 : .5f);
        int li = light(x + n.x * .8, y + n.y * .8, z + n.z * .8); Vector3f p = new Vector3f();
        for (int i = 0; i < 4; i++) {
            q.transform(p.set(f[i * 5], f[i * 5 + 1], f[i * 5 + 2])); float s = sh * (ao == null ? 1 : ao[ai + i]);
            bb.addVertex((float) (x - cam.x) + p.x, (float) (y - cam.y) + p.y, (float) (z - cam.z) + p.z).setColor(s, s, s, 1).setUv(f[i * 5 + 3], f[i * 5 + 4]).setLight(li).setNormal(n.x, n.y, n.z);
        }
        return 1;
    }
    @SubscribeEvent public void render(RenderLevelStageEvent e) {
        if (sim == null || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || sim.bodies.isEmpty() && sim.settling.isEmpty()) return;
        long t = System.nanoTime(); Vec3 cam = e.getCamera().getPosition(); int c = 0;
        var bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        for (var b : sim.bodies) {
            Mesh m = mesh(b); Vector3f p = null; int last = -1;
            for (int i = 0; i < m.block.length; i++) { int k = m.block[i]; if (k != last) { p = b.at(k); last = k; } c += quad(bb, face(sim.mat[b.v[k]], m.dir[i]), m.dir[i], b.rot, p.x, p.y + BY, p.z, cam, m.ao, i * 4); }
        }
        for (var s : sim.settling) {
            float k = Math.min(1, (sim.time - s.t) / .2f); k = k * k * (3 - 2 * k); Vector3f p = new Vector3f(s.from).lerp(new Vector3f(sim.px[s.v] + .5f, sim.py[s.v] + .5f, sim.pz[s.v] + .5f), k);
            Quaternionf q = new Quaternionf(s.q).slerp(nearest(s.q), k); for (Direction d : Direction.values()) c += quad(bb, face(sim.mat[s.v], d), d, q, p.x, p.y + BY, p.z, cam, null, 0);
        }
        var md = bb.build(); long u = System.nanoTime() - t; drawNs = Math.max(drawNs, u); drawSum += u; draws++; drawMax = Math.max(drawMax, c); if (md != null) RenderType.cutoutMipped().draw(md);
    }
    /** the closest of the 24 cube orientations */
    private static Quaternionf nearest(Quaternionf q) {
        Vector3f x = snap(q.transform(new Vector3f(1, 0, 0)), null), y = snap(q.transform(new Vector3f(0, 1, 0)), x), z = new Vector3f(x).cross(y); return new Quaternionf().setFromNormalized(new org.joml.Matrix3f(x, y, z));
    }
    private static Vector3f snap(Vector3f v, Vector3f not) {
        float a = Math.abs(v.x), b = Math.abs(v.y), c = Math.abs(v.z); if (not != null) { if (not.x != 0) a = -1; if (not.y != 0) b = -1; if (not.z != 0) c = -1; }
        return a >= b && a >= c ? new Vector3f(Math.signum(v.x), 0, 0) : b >= c ? new Vector3f(0, Math.signum(v.y), 0) : new Vector3f(0, 0, Math.signum(v.z));
    }
    @SubscribeEvent public void post(RenderFrameEvent.Post e) {
        try { shot(); } catch (Exception x) { x.printStackTrace(); Runtime.getRuntime().halt(1); }
    }
    private void shot() throws Exception {
        if (frame < 0) return; var mc = Minecraft.getInstance();
        try (var im = Screenshot.takeScreenshot(mc.getMainRenderTarget())) { int[] px = im.getPixelsRGBA(); var bf = ByteBuffer.allocate(px.length * 4).order(ByteOrder.LITTLE_ENDIAN); bf.asIntBuffer().put(px); out.write(bf.array()); }
        if (++frame % 30 == 0) System.out.printf("FILM %s %d s, pieces %d, faces max %d, build max %.1f avg %.1f ms%n", P.SCENE, frame / 30, sim.bodies.size(), drawMax, drawNs / 1e6, drawSum / 1e6 / Math.max(1, draws));
        if (frame >= sc.dur() * FPS) { out.close(); ff.waitFor(); System.out.println("FILM done"); System.out.flush(); Runtime.getRuntime().halt(0); }
    }
}
