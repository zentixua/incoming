package ua.zentix.blastprobe;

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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.flat.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Films one scene in a flat world, "now" (the game's own explosion) or "new" (this probe takes it over in {@link ExplosionEvent.Start}).
 * Picture: game time follows the captured frames (30 a second), however slowly they render. Sound: a take of its own in real time.
 */
@Mod(value = "blastprobe", dist = Dist.CLIENT) public class Film {
    static final int BY = 64, FPS = 30; static final Mat[] M = Mat.values(); static final double LEAD = 1.5;
    static final String SCENE = System.getProperty("probe.scene", "field"); static final boolean NEW = System.getProperty("probe.kind", "new").equals("new"), SOUND = System.getProperty("probe.take", "film").equals("sound");
    static final double SECONDS = Double.parseDouble(System.getProperty("probe.seconds", "8")), AFTER = 2.5; private boolean cleared;
    /** An explosion of the game: server thread to render thread. */
    private record Boom(double x, double y, double z, float power) {}
    private final java.util.concurrent.ConcurrentLinkedQueue<Boom> booms = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private record Later(double at, Runnable what) {}
    private final PriorityQueue<Later> later = new PriorityQueue<>(Comparator.comparingDouble(Later::at));
    private boolean opened, built; private int ticks, frame = -1, steps, sounds; private long clock, began; private Sim sim; private Scenes.Scene sc; private Process ff; private OutputStream out;
    private final Random rnd = new Random(3); private long drawNs, drawSum; private int draws; private int drawMax; private float shake;
    private Load load; private final List<float[]> fell = new ArrayList<>(); private final List<Mob> herd = new ArrayList<>();

    public Film() { NeoForge.EVENT_BUS.register(this); }
    private static ServerLevel world() { return Minecraft.getInstance().getSingleplayerServer().overworld(); }
    private static void server(Runnable r) { Minecraft.getInstance().getSingleplayerServer().execute(r); }

    @SubscribeEvent public void start(ExplosionEvent.Start e) {
        if (e.getLevel().isClientSide || frame < 0) return; var x = e.getExplosion(); System.out.printf("FILM explosion power %.1f%n", x.radius());
        if (!NEW) return; e.setCanceled(true); quiet(x); booms.add(new Boom(x.center().x, x.center().y, x.center().z, x.radius()));
    }

    /** The server tells clients of a cancelled explosion all the same: its particles and sound must go too. */
    private static void quiet(Explosion x) {
        try {
            for (String n : new String[]{"smallExplosionParticles", "largeExplosionParticles", "explosionSound"}) {
                var f = Explosion.class.getDeclaredField(n); f.setAccessible(true);
                f.set(x, n.equals("explosionSound") ? ua.zentix.incoming.registry.ModSounds.SILENT : ua.zentix.incoming.registry.ModParticles.NONE.get());
            }
        } catch (ReflectiveOperationException y) { throw new RuntimeException(y); }
    }

    @SubscribeEvent public void screen(ScreenEvent.Init.Post e) {
        if (opened || !(e.getScreen() instanceof TitleScreen)) return; opened = true;
        var mc = Minecraft.getInstance(); String w = "blast_" + System.currentTimeMillis(); GameRules r = new GameRules();
        r.getRule(GameRules.RULE_DAYLIGHT).set(false, null); r.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null); r.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        mc.createWorldOpenFlows().createFreshLevel(w, new LevelSettings(w, GameType.SPECTATOR, false, Difficulty.NORMAL, true, r, WorldDataConfiguration.DEFAULT), new WorldOptions(1, false, false), reg -> {
            var b = reg.lookupOrThrow(Registries.BIOME);
            var flat = FlatLevelGeneratorSettings.getDefault(b, reg.lookupOrThrow(Registries.STRUCTURE_SET), reg.lookupOrThrow(Registries.PLACED_FEATURE))
                    .withBiomeAndLayers(List.of(new FlatLayerInfo(1, Blocks.BEDROCK), new FlatLayerInfo(123, Blocks.STONE), new FlatLayerInfo(3, Blocks.DIRT), new FlatLayerInfo(1, Blocks.GRASS_BLOCK)), Optional.empty(), b.getOrThrow(Biomes.PLAINS));
            return WorldPresets.createNormalWorldDimensions(reg).replaceOverworldGenerator(reg, new FlatLevelSource(flat));
        }, e.getScreen());
    }
    @SubscribeEvent public void tick(ClientTickEvent.Post e) throws Exception {
        var mc = Minecraft.getInstance(); if (mc.level == null || mc.player == null) return; ticks++;
        if (ticks == 1) { mc.options.hideGui = true; server(() -> { world().setDayTime(2600); ((net.minecraft.world.level.storage.ServerLevelData) world().getLevelData()).setGameTime(468_000); }); }
        if (ticks == 80) {
            Sim.load(java.nio.file.Path.of(System.getProperty("probe.jolt"))); sc = Scenes.get(SCENE); sim = new Sim(sc.nx(), sc.ny(), sc.nz(), sc.vox(), 7, 2);
            for (int i = 0; i < sim.n; i++) both(new BlockPos(sim.px[i], BY + sim.py[i], sim.pz[i]), state(M[sim.mat[i]]));
            server(this::life); built = true;
        }
        if (ticks > 200 && frame < 0 && mc.levelRenderer.hasRenderedAllSections()) {
            new File("out").mkdirs(); int W = mc.getMainRenderTarget().width, H = mc.getMainRenderTarget().height;
            if (!SOUND) {
                ff = new ProcessBuilder("ffmpeg", "-y", "-nostdin", "-loglevel", "info", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", W + "x" + H, "-r", "" + FPS, "-i", "-", "-c:v", "libx264", "-crf", "14", "-preset", "veryfast", "-pix_fmt", "yuv420p", "out/film.mkv").redirectErrorStream(true).redirectOutput(new File("out/ffmpeg.log")).start();
                out = ff.getOutputStream(); clock = Util.getNanos(); Util.timeSource = () -> clock;
            } else System.out.println("FILM audio from byte " + new File("audio.wav").length());
            System.out.println("FILM start " + W + "x" + H); began = System.nanoTime(); frame = 0; server(this::light);
        }
        sounds = 0; if (!cleared) Look.fallen(fell, BY); fell.clear();
    }
    /** A block on both sides at once. */
    private static void both(BlockPos p, BlockState s) { Minecraft.getInstance().level.setBlock(p, s, 2 | 16); server(() -> world().setBlock(p, s, 2 | 16)); }

    private void life() {
        var w = world(); float cx = sc.x(), cz = sc.z();
        if (SCENE.equals("field")) {
            for (double[] a : new double[][]{{3.5, 200}, {6, 20}, {8, 250}, {12, 160}, {13, 330}}) mob(EntityType.SHEEP, cx + a[0] * Math.cos(Math.toRadians(a[1])), cz + a[0] * Math.sin(Math.toRadians(a[1])));
            BlockPos t = BlockPos.containing(cx - 5, BY, cz + 11); var leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
            for (int y = 3; y < 7; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) { int r = y < 5 ? 2 : 1; if (Math.abs(x) <= r && Math.abs(z) <= r && !(Math.abs(x) == r && Math.abs(z) == r && (y & 1) == 0)) w.setBlock(t.offset(x, y, z), leaf, 3); }
            for (int y = 0; y < 6; y++) w.setBlock(t.above(y), Blocks.OAK_LOG.defaultBlockState(), 3);
        }
        if (sc.creeper()) { Mob c = mob(EntityType.CREEPER, cx, cz); c.setNoAi(true); c.setYRot(0); c.setYHeadRot(0); c.setYBodyRot(0); mob(EntityType.SHEEP, 31.5, 17); mob(EntityType.SHEEP, 24.5, 23.5); }
    }
    private Mob mob(EntityType<? extends Mob> t, double x, double z) {
        Mob m = t.create(world()); m.moveTo(x, BY, z, (float) (x * 77 % 360), 0); m.setYHeadRot(m.getYRot()); m.setYBodyRot(m.getYRot()); m.setPersistenceRequired(); m.goalSelector.removeAllGoals(g -> true); world().addFreshEntity(m); herd.add(m); return m;
    }
    /** The game's own TNT or creeper goes off LEAD seconds from here. */
    private void light() {
        if (sc.creeper()) { for (Mob m : herd) if (m instanceof net.minecraft.world.entity.monster.Creeper c) c.ignite(); return; }
        var t = new PrimedTnt(world(), sc.x(), BY, sc.z(), null); t.setDeltaMovement(Vec3.ZERO); t.setFuse((int) (LEAD * 20)); world().addFreshEntity(t);
        world().playSound(null, t.getX(), t.getY(), t.getZ(), net.minecraft.sounds.SoundEvents.TNT_PRIMED, SoundSource.BLOCKS, 1, 1);
    }

    private double now() { return SOUND ? (System.nanoTime() - began) / 1e9 : frame / (double) FPS; }

    @SubscribeEvent public void pre(RenderFrameEvent.Pre e) {
        var mc = Minecraft.getInstance(); if (!built || mc.player == null) return;
        if (frame >= 0) {
            if (!SOUND) clock += 1_000_000_000L / FPS;
            // the last seconds show what is left: the smoke is taken away
            if (NEW && !SOUND && !cleared && now() >= LEAD + SECONDS) { cleared = true; ua.zentix.incoming.client.matter.MatterGame.reset(); }
            for (Boom b; (b = booms.poll()) != null; ) boom(mc, b);
            for (int k = 0; steps < now() * 60 && k < 60; k++) { steps++; while (!later.isEmpty() && later.peek().at <= steps / 60.) later.poll().what.run(); sim.step(); drain(mc); }
        }
        double t = Math.max(0, frame) / (double) FPS, a = Math.toRadians(sc.az() + (SOUND ? 0 : t * .8)), cx = sc.nx() / 2., cz = sc.nz() / 2.; shake *= SOUND ? 0 : .87f;
        double x = cx + Math.cos(a) * sc.r() + Math.sin(t * 70) * shake, y = BY + sc.h() + Math.cos(t * 83) * shake, z = cz + Math.sin(a) * sc.r(), ty = BY + sc.ty();
        var p = mc.player; float yaw = (float) Math.toDegrees(Math.atan2(cz - z, cx - x)) - 90, pitch = (float) -Math.toDegrees(Math.atan2(ty - y, Math.hypot(cx - x, cz - z)));
        p.moveTo(x, y - p.getEyeHeight(), z, yaw, pitch); p.setOldPosAndRot(); p.setDeltaMovement(Vec3.ZERO);
    }

    /** The probe's own explosion: load on blocks and bodies, then each part at the moment the wave gets there. */
    private void boom(Minecraft mc, Boom b) {
        double kg = Load.kg(b.power), t0 = steps / 60.; Vec3 at = new Vec3(b.x, b.y, b.z); long n = System.nanoTime();
        load = new Load(sim, kg, new Vector3f((float) b.x, (float) b.y - BY, (float) b.z)); System.out.printf("FILM blast %.1f kg, %d blocks broken, room %d m3 at %.0f kPa, law %.2f ms%n", kg, load.broken.size(), load.room, load.gasKpa, (System.nanoTime() - n) / 1e6);
        Look.blast(mc.level, kg, at, BY, 11); shake = (float) Math.min(.4, 2.2 * Math.cbrt(kg) / sc.r());
        Map<Integer, List<Load.Broken>> by = new TreeMap<>(); for (var x : load.broken) by.computeIfAbsent((int) (x.at() * 60), k -> new ArrayList<>()).add(x);
        by.forEach((k, l) -> later.add(new Later(t0 + k / 60., () -> { Look.broken(sim, l, BY); sim.remove(l); })));
        for (Mob m : herd) if (m.isAlive()) {
            Vector3f q = new Vector3f((float) m.getX(), (float) m.getY() - BY + m.getBbHeight() / 2, (float) m.getZ()); var h = load.harm(q, m.getBbWidth(), .5); if (h == null) { System.out.println("FILM " + m.getType() + " sheltered"); continue; }
            System.out.printf("FILM %s at %.1f m: loses %.0f %%, thrown at %.1f m/s%n", m.getType().toShortString(), q.distance(load.c), h.share() * 100, h.speed().length());
            later.add(new Later(t0 + h.at(), () -> server(() -> { if (h.share() > .02) m.hurt(world().damageSources().explosion(null, null), (float) (h.share() * m.getMaxHealth())); m.setDeltaMovement(h.speed().x / 20, h.speed().y / 20, h.speed().z / 20); m.hasImpulse = m.hurtMarked = true; })));
        }
        crater(kg, at);
    }
    /** The hole of the mod's crater law in whole blocks, bare earth round it. */
    private void crater(double kg, Vec3 at) {
        double r = ua.zentix.incoming.nuclear.model.CraterModel.chargeRadius(kg, ua.zentix.incoming.nuclear.model.CraterModel.Soil.DRY); System.out.printf("FILM crater %.2f m%n", r); BlockPos c = BlockPos.containing(at.x, BY - 1, at.z);
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
            BlockPos p = c.offset(x, 0, z); double d = Math.hypot(p.getX() + .5 - at.x, p.getZ() + .5 - at.z);
            if (d < Math.max(.71, r)) both(p, Blocks.AIR.defaultBlockState()); else if (d < 2.6 * r + rnd.nextFloat() * 1.2) both(p, (rnd.nextInt(3) == 0 ? Blocks.DIRT : Blocks.COARSE_DIRT).defaultBlockState());
        }
    }
    private double g() { return rnd.nextGaussian(); }
    private void sound(BlockState s, double x, double y, double z, boolean hit, float loud) {
        if (sounds++ > 5) return; var t = s.getSoundType(); Minecraft.getInstance().level.playLocalSound(x, y, z, hit ? t.getFallSound() : t.getBreakSound(), SoundSource.BLOCKS, loud, t.getPitch() * (.6f + rnd.nextFloat() * .3f), false);
    }
    private void drain(Minecraft mc) {
        var l = mc.level;
        for (int[] r : sim.removed) both(new BlockPos(r[1], BY + r[2], r[3]), Blocks.AIR.defaultBlockState());
        for (int[] r : sim.placed) if (sim.at(r[1], r[2], r[3]) == r[0]) { var s = rubble(M[sim.mat[r[0]]], r[0]); both(new BlockPos(r[1], BY + r[2], r[3]), s); sound(s, r[1], BY + r[2], r[3], false, .5f); }
        for (float[] c : sim.crumbs) {
            var s = state(M[sim.mat[(int) c[0]]]); sound(s, c[1], BY + c[2], c[3], false, 1);
            for (int i = 0; i < 7; i++) { var p = mc.particleEngine.createParticle(new BlockParticleOption(ParticleTypes.BLOCK, s), c[1] + g() * .3, BY + c[2] + g() * .3, c[3] + g() * .3, 0, 0, 0); if (p != null) { p.setParticleSpeed(c[4] / 20 + g() * .08, c[5] / 20 + Math.abs(g()) * .1, c[6] / 20 + g() * .08); p.setLifetime(30 + rnd.nextInt(40)); } }
        }
        for (float[] c : sim.dust) { sound(state(Mat.BRICK), c[0], BY + c[1], c[2], true, .4f + c[3]); fell.add(c.clone()); }
        sim.removed.clear(); sim.placed.clear(); sim.crumbs.clear(); sim.dust.clear(); sim.gone.clear();
    }
    static BlockState state(Mat m) {
        return (switch (m) {
            case BRICK -> Blocks.BRICKS; case CONCRETE -> Blocks.SMOOTH_STONE; case PLANKS -> Blocks.OAK_PLANKS; case LOG -> Blocks.OAK_LOG;
            case GLASS -> Blocks.GLASS; case STONE -> Blocks.STONE_BRICKS; case ROOF -> Blocks.DEEPSLATE_TILES;
        }).defaultBlockState();
    }
    /** what a rested piece becomes: mostly itself, some halves, so a pile is not a staircase of cubes */
    static BlockState rubble(Mat m, int v) {
        if ((v * 0x9E3779B9) >>> 24 < 80) switch (m) {
            case BRICK: return Blocks.BRICK_SLAB.defaultBlockState(); case PLANKS: return Blocks.OAK_SLAB.defaultBlockState(); case ROOF: return Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState(); default:
        }
        return state(m);
    }

    // ---- pieces: all in one buffer, shaded by the same side factors as chunk blocks ----
    private static final int STRIDE = 7; // x y z u v shade normal
    private record Quads(float[][] f) {}
    private final Map<Integer, float[][]> faces = new HashMap<>();
    private float[] face(int mat, Direction d) {
        return faces.computeIfAbsent(mat, k -> {
            var s = state(M[k]); var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(s); float[][] r = new float[6][];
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
        if (sim == null || SOUND || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || sim.bodies.isEmpty() && sim.settling.isEmpty()) return;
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
        if (frame < 0) return; var mc = Minecraft.getInstance(); boolean end;
        if (SOUND) { frame = Math.max(1, (int) (now() * FPS)); end = now() > LEAD + SECONDS + AFTER; }
        else {
            try (var im = Screenshot.takeScreenshot(mc.getMainRenderTarget())) { int[] px = im.getPixelsRGBA(); var bf = ByteBuffer.allocate(px.length * 4).order(ByteOrder.LITTLE_ENDIAN); bf.asIntBuffer().put(px); out.write(bf.array()); }
            if (++frame % 15 == 0) System.out.printf("FILM %s %.1f s, pieces %d, faces max %d, build max %.1f avg %.1f ms, real %.0f s%n", SCENE, frame / 30., sim.bodies.size(), drawMax, drawNs / 1e6, drawSum / 1e6 / Math.max(1, draws), (System.nanoTime() - began) / 1e9);
            end = frame >= (LEAD + SECONDS + AFTER) * FPS;
        }
        if (!end) return; if (out != null) { out.close(); ff.waitFor(); } System.out.println("FILM done"); System.out.flush(); Runtime.getRuntime().halt(0);
    }
}
