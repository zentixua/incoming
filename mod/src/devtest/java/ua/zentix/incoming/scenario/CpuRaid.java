package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.incoming.Incoming;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * CPU cost of a conventional raid on a town ({@code INCOMING_SCENARIO=cpu-raid}): a land site without ocean, river,
 * beach or mountain biomes within 250 m (scenario seed: −1536, −1536, beside a mangrove swamp), a town of 13 × 13
 * three-storey houses (stone brick, brick and wooden, glass windows, plank floors and roofs, a lantern inside each
 * storey) on a 16 m grid over ±96 m, villagers and cows in the streets, four loaded SAMs at its edges; then 150
 * strikes in five waves 10 s apart once the town's sections are meshed (Grad 40, Shahed-136 40, cruise missile 25,
 * Lancet 15, Grad 30) over the town, watched from 130 m south and 45 m up, and five minutes of aftermath. Phases are
 * logged with epoch milliseconds ({@code SCENARIO cpuraid phase}) to cut profiles into baseline, raid and aftermath
 * windows. Once a second: the server's own tick time (Pre to Post of {@code ServerTickEvent} and tick-start
 * intervals), server entity counts by kind, scheduled block and fluid ticks, loaded chunks; the client's fps,
 * particles, entities by kind, vanilla section statistics and the mod's smoke describe lines. Raid size by {@code
 * INCOMING_RAID_SCALE} (default 1.0) multiplies every wave.
 */
final class CpuRaid {
    private static final int SITE = 40, TP = 300, BUILD = 600, POPULATE = 700, UNFORCE = 900, SETTLE_MIN = 1600, SETTLE_MAX = 7000,
            BASELINE_TICKS = 1200, WAVE_GAP = 200, AFTER_TICKS = 2400, END_TICKS = 7200;
    /** Client section compile queue at most this before the baseline starts (the town's first meshing done). */
    private static final int SETTLED_QUEUE = 150;
    private static final int HALF = 96, GRID = 16, SIZE = 9, STOREY = 4, STOREYS = 3;
    private static final String[][] WAVES = {{"rocket", "40"}, {"drone", "40"}, {"missile", "25"}, {"loiter", "15"}, {"rocket", "30"}};

    private int tick, baseline = -1, raid = -1;
    private volatile int explosions;
    private volatile BlockPos site, target;
    private Vec3 eye;
    // server thread
    private long tickPre, lastStart, secNanos, secMax, secGapMax;
    private int secTicks, secOver50, serverTicks;

    CpuRaid() {
        Incoming.LOG.info("SCENARIO cpuraid start epoch={}", System.currentTimeMillis());
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
        NeoForge.EVENT_BUS.addListener(this::onServerPre);
        NeoForge.EVENT_BUS.addListener(this::onServerPost);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ExplosionEvent.Detonate e) -> {
            if (!e.getLevel().isClientSide() && e.getExplosion().radius() > 0) explosions++;
        });
    }

    private static int compileQueue(Minecraft mc) {
        var d = mc.levelRenderer.getSectionRenderDispatcher();
        if (d == null) return Integer.MAX_VALUE;
        var m = java.util.regex.Pattern.compile("pC: (\\d+)").matcher(d.getStats());
        return m.find() ? Integer.parseInt(m.group(1)) : Integer.MAX_VALUE;
    }

    private static void phase(String name) {
        Incoming.LOG.info("SCENARIO cpuraid phase {} epoch={}", name, System.currentTimeMillis());
    }

    private void onClientTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.player == null || mc.level == null || server == null) return;
        tick++;
        if (eye != null) mc.player.getAbilities().flying = true;
        if (tick == SITE) {
            phase("site");
            mc.options.renderDistance().set(16);
            mc.options.hideGui = true;
            cmd("gamemode creative");
            cmd("time set 6000");
            cmd("weather clear");
            cmd("gamerule doDaylightCycle false");
            cmd("gamerule doFireTick true");
            server.execute(() -> findSite(server));
        }
        if (tick == TP && site != null) {
            target = site;
            cmd(String.format(Locale.ROOT, "tp @s %d 170 %d", target.getX(), target.getZ() - 130));
            cmd(String.format(Locale.ROOT, "forceload add %d %d %d %d", target.getX() - HALF - 8, target.getZ() - HALF - 8,
                    target.getX() + HALF + 8, target.getZ() + HALF + 8));
        }
        if (tick == BUILD && target != null) server.execute(() -> build(server.overworld()));
        if (tick == POPULATE && target != null) server.execute(() -> populate(server.overworld()));
        if (tick == UNFORCE + 100 && target != null) {
            ServerLevel level = server.overworld();
            BlockPos t = target;
            Thread bench = new Thread(() -> generatorBench(level, t), "cpuraid-generator-bench");
            bench.setDaemon(true);
            bench.start();
        }
        if (tick == UNFORCE && target != null) {
            cmd(String.format(Locale.ROOT, "forceload remove %d %d %d %d", target.getX() - HALF - 8, target.getZ() - HALF - 8,
                    target.getX() + HALF + 8, target.getZ() + HALF + 8));
            BlockPos t = target;
            eye = new Vec3(t.getX() + 0.5, t.getY() + 45, t.getZ() - 130 + 0.5);
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f facing %.1f %.1f %.1f", eye.x, eye.y, eye.z, t.getX() + 0.5, t.getY() + 15.0,
                    t.getZ() + 0.5));
        }
        if (baseline < 0 && tick >= SETTLE_MIN && (tick >= SETTLE_MAX || compileQueue(mc) <= SETTLED_QUEUE)) {
            baseline = tick;
            raid = tick + BASELINE_TICKS;
            phase("baseline");
            Incoming.LOG.info("SCENARIO cpuraid settled at tick {} with compile queue {}", tick, compileQueue(mc));
        }
        double scale = Double.parseDouble(System.getenv().getOrDefault("INCOMING_RAID_SCALE", "1.0"));
        for (int w = 0; w < WAVES.length; w++) {
            if (raid < 0 || tick != raid + w * WAVE_GAP || target == null) continue;
            if (w == 0) phase("raid");
            int n = Math.max(1, (int) Math.round(Integer.parseInt(WAVES[w][1]) * scale));
            cmd(String.format(Locale.ROOT, "incoming salvo %s %d %d at %d %d %d", WAVES[w][0], n, HALF - 10, target.getX(), target.getY(),
                    target.getZ()));
        }
        if (raid > 0 && tick == raid + AFTER_TICKS) phase("after");
        if (tick % 20 == 0 && tick >= SITE) clientLine(mc);
        if (raid > 0 && tick == raid + END_TICKS) {
            phase("end");
            Incoming.LOG.info("SCENARIO done");
            mc.stop();
        }
    }

    private static void cmd(String c) {
        Minecraft.getInstance().player.connection.sendCommand(c);
        Incoming.LOG.info("SCENARIO /{}", c);
    }

    /** A plains or forest point whose 500 m square holds no ocean, river, beach or mountain (biome lookups only). */
    private void findSite(MinecraftServer server) {
        ServerLevel level = server.overworld();
        for (int i = 0; i < 400; i++) {
            int cx = (i % 20 - 10) * 512, cz = (i / 20 - 10) * 512;
            boolean dry = true;
            for (int dx = -250; dx <= 250 && dry; dx += 50) {
                for (int dz = -250; dz <= 250 && dry; dz += 50) {
                    var b = level.getBiome(new BlockPos(cx + dx, 64, cz + dz));
                    if (b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_BEACH) || b.is(BiomeTags.IS_MOUNTAIN)) dry = false;
                }
            }
            if (!dry) continue;
            int y = level.getChunkSource().getGenerator().getBaseHeight(cx, cz, Heightmap.Types.WORLD_SURFACE_WG, level, server.overworld().getChunkSource().randomState());
            site = new BlockPos(cx, y, cz);
            Incoming.LOG.info("SCENARIO cpuraid site {}", site);
            return;
        }
        site = new BlockPos(0, 64, 0);
    }

    /** The town: houses on the ground under each footprint's centre, interior cleared, trees inside the footprints gone. */
    private void build(ServerLevel level) {
        long t0 = System.nanoTime();
        int houses = 0, blocks = 0;
        BlockState[] walls = {Blocks.STONE_BRICKS.defaultBlockState(), Blocks.BRICKS.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState()};
        BlockState glass = Blocks.GLASS_PANE.defaultBlockState(), floor = Blocks.OAK_PLANKS.defaultBlockState(),
                roof = Blocks.SPRUCE_PLANKS.defaultBlockState(), air = Blocks.AIR.defaultBlockState(), lantern = Blocks.LANTERN.defaultBlockState();
        int ground = 0;
        for (int gx = -HALF; gx + SIZE <= HALF + SIZE; gx += GRID) {
            for (int gz = -HALF; gz + SIZE <= HALF + SIZE; gz += GRID) {
                int x0 = target.getX() + gx, z0 = target.getZ() + gz;
                if (!level.hasChunk(x0 >> 4, z0 >> 4) || !level.hasChunk((x0 + SIZE) >> 4, (z0 + SIZE) >> 4)) continue;
                int y0 = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x0 + SIZE / 2, z0 + SIZE / 2);
                ground += y0;
                BlockState wall = walls[Math.floorMod(gx / GRID * 7 + gz / GRID * 3, walls.length)];
                int top = STOREYS * STOREY;
                for (int x = 0; x < SIZE; x++) {
                    for (int z = 0; z < SIZE; z++) {
                        boolean edge = x == 0 || z == 0 || x == SIZE - 1 || z == SIZE - 1;
                        for (int y = -1; y <= top + 6; y++) {
                            BlockState s;
                            if (y == -1) s = floor;
                            else if (y == top) s = roof;
                            else if (y > top) s = air;
                            else if (y % STOREY == 0 && y > 0) s = floor;
                            else if (edge) {
                                int along = x == 0 || x == SIZE - 1 ? z : x;
                                s = y % STOREY == 2 && along % 3 == 1 ? glass : wall;
                            } else s = y % STOREY == 3 && x == SIZE / 2 && z == SIZE / 2 ? lantern : air;
                            // clients updated, no shape updates: no plants or lanterns pop off as items while the town is built
                            level.setBlock(new BlockPos(x0 + x, y0 + y, z0 + z), s, net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
                            blocks++;
                        }
                    }
                }
                houses++;
            }
        }
        if (houses > 0) target = new BlockPos(target.getX(), ground / houses, target.getZ());
        Incoming.LOG.info("SCENARIO cpuraid town {} houses, {} blocks set in {} ms, target {}", houses, blocks,
                (System.nanoTime() - t0) / 1_000_000, target);
    }

    private void populate(ServerLevel level) {
        java.util.Random r = new java.util.Random(31);
        int n = 0;
        for (int i = 0; i < 80; i++) {
            // streets: the 7 m between footprints
            int x = target.getX() - HALF + r.nextInt(2 * HALF / GRID) * GRID + SIZE + 3;
            int z = target.getZ() - HALF + r.nextInt(2 * HALF) ;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            EntityType<?> type = i % 2 == 0 ? EntityType.VILLAGER : EntityType.COW;
            if (type.spawn(level, new BlockPos(x, y, z), MobSpawnType.COMMAND) != null) n++;
        }
        int[][] sams = {{-HALF - 6, 0}, {HALF + 6, 0}, {0, -HALF - 6}, {0, HALF + 6}};
        for (int[] s : sams) {
            int x = target.getX() + s[0], z = target.getZ() + s[1];
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack(),
                    String.format(Locale.ROOT, "setblock %d %d %d incoming:sam{ready:4}", x, y, z));
        }
        int items = 0;
        for (ItemEntity it : level.getEntities(EntityType.ITEM, e -> true)) {
            it.discard();
            items++;
        }
        Incoming.LOG.info("SCENARIO cpuraid populated {} mobs, {} SAMs; removed {} items left by the build", n, sams.length, items);
    }

    /**
     * The terrain survey's generator height ({@code getBaseHeight}, as {@code TerrainSurvey.point}) against vanilla's
     * preliminary surface level (the initial density without jaggedness, top down by noise cells, as
     * {@code NoiseChunk.computePreliminarySurfaceLevel}) at 400 points 1-6 km from the town, after 100 warm-up points:
     * microseconds per point and the height difference.
     */
    private static void generatorBench(ServerLevel level, BlockPos center) {
        if (!(level.getChunkSource().getGenerator() instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator g)) return;
        var rs = level.getChunkSource().randomState();
        var ns = g.generatorSettings().value().noiseSettings();
        var density = rs.router().initialDensityWithoutJaggedness();
        java.util.Random r = new java.util.Random(7);
        int n = 500, warm = 100;
        long[] base = new long[n], pre = new long[n];
        int[] diff = new int[n];
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 1000 + r.nextDouble() * 5000;
            int x = center.getX() + (int) (Math.cos(a) * d), z = center.getZ() + (int) (Math.sin(a) * d);
            long t0 = System.nanoTime();
            int yb = Math.max(g.getSeaLevel(), g.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, rs));
            long t1 = System.nanoTime();
            int yp = Integer.MIN_VALUE;
            for (int y = ns.minY() + ns.height(); y >= ns.minY(); y -= ns.getCellHeight()) {
                if (density.compute(new net.minecraft.world.level.levelgen.DensityFunction.SinglePointContext(x, y, z)) > 0.390625) {
                    yp = y;
                    break;
                }
            }
            yp = Math.max(g.getSeaLevel(), yp);
            long t2 = System.nanoTime();
            base[i] = t1 - t0;
            pre[i] = t2 - t1;
            diff[i] = yp - yb;
        }
        long[] b = java.util.Arrays.copyOfRange(base, warm, n), q = java.util.Arrays.copyOfRange(pre, warm, n);
        int[] dd = java.util.Arrays.copyOfRange(diff, warm, n);
        java.util.Arrays.sort(b);
        java.util.Arrays.sort(q);
        java.util.Arrays.sort(dd);
        int m = b.length;
        Incoming.LOG.info(String.format(Locale.ROOT,
                "SCENARIO cpuraid generator bench %d points: getBaseHeight mean %.0f us p50 %.0f p95 %.0f; preliminary surface mean %.0f us p50 %.0f p95 %.0f;"
                        + " preliminary - base height p5 %d p50 %d p95 %d min %d max %d",
                m, java.util.Arrays.stream(b).average().orElse(0) / 1e3, b[m / 2] / 1e3, b[m * 95 / 100] / 1e3,
                java.util.Arrays.stream(q).average().orElse(0) / 1e3, q[m / 2] / 1e3, q[m * 95 / 100] / 1e3,
                dd[m * 5 / 100], dd[m / 2], dd[m * 95 / 100], dd[0], dd[m - 1]));
    }

    /** Terrain survey queues (private state, read by reflection): requests waiting for the generator and for disk. */
    private static String surveyState(ServerLevel level) {
        try {
            Object s = ua.zentix.incoming.util.TerrainSurvey.get(level);
            StringBuilder b = new StringBuilder();
            for (String name : new String[]{"toGenerate", "toRead"}) {
                var f = s.getClass().getDeclaredField(name);
                f.setAccessible(true);
                Object o = f.get(s);
                var size = o.getClass().getDeclaredMethod("size");
                size.setAccessible(true);
                b.append(name).append('=').append(size.invoke(o)).append(' ');
            }
            var pf = s.getClass().getDeclaredField("points");
            pf.setAccessible(true);
            b.append("points=").append(((Map<?, ?>) pf.get(s)).size()).append(' ');
            var pend = s.getClass().getDeclaredField("pending");
            pend.setAccessible(true);
            int pending = 0;
            for (Object m : ((Map<?, ?>) pend.get(s)).values()) pending += ((Map<?, ?>) m).size();
            b.append("pending=").append(pending);
            return b.toString();
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return "survey ?";
        }
    }

    private void onServerPre(ServerTickEvent.Pre e) {
        long now = System.nanoTime();
        if (lastStart != 0) secGapMax = Math.max(secGapMax, now - lastStart);
        lastStart = now;
        tickPre = now;
    }

    private void onServerPost(ServerTickEvent.Post e) {
        long d = System.nanoTime() - tickPre;
        secNanos += d;
        secMax = Math.max(secMax, d);
        if (d > 50_000_000L) secOver50++;
        secTicks++;
        if (++serverTicks % 20 != 0) return;
        serverLine(e.getServer());
        secNanos = secMax = secGapMax = 0;
        secTicks = secOver50 = 0;
    }

    private void serverLine(MinecraftServer server) {
        ServerLevel level = server.overworld();
        Map<String, Integer> kinds = new HashMap<>(), itemKinds = new HashMap<>();
        int all = 0, items = 0, falling = 0;
        for (Entity en : level.getAllEntities()) {
            all++;
            if (en instanceof ItemEntity ie) {
                items++;
                itemKinds.merge(BuiltInRegistries.ITEM.getKey(ie.getItem().getItem()).getPath(), 1, Integer::sum);
            }
            else if (en instanceof FallingBlockEntity) falling++;
            kinds.merge(BuiltInRegistries.ENTITY_TYPE.getKey(en.getType()).getPath(), 1, Integer::sum);
        }
        StringBuilder top = new StringBuilder();
        kinds.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(8)
                .forEach(k -> top.append(k.getKey()).append('=').append(k.getValue()).append(' '));
        StringBuilder itemTop = new StringBuilder();
        itemKinds.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(8)
                .forEach(k -> itemTop.append(k.getKey()).append('=').append(k.getValue()).append(' '));
        int blasts = explosions;
        explosions = 0;
        Incoming.LOG.info(String.format(Locale.ROOT,
                "SCENARIO cpuraid srv epoch=%d tick=%d own_ms avg=%.2f max=%.2f over50=%d gapmax=%.1f vanilla_avg=%.2f entities=%d items=%d falling=%d blockticks=%d fluidticks=%d chunks=%d blockentities=%d explosions=%d survey[%s] | %s| items %s",
                System.currentTimeMillis(), server.getTickCount(), secNanos / 1e6 / Math.max(1, secTicks), secMax / 1e6, secOver50, secGapMax / 1e6,
                server.getAverageTickTimeNanos() / 1e6, all, items, falling, level.getBlockTicks().count(), level.getFluidTicks().count(),
                level.getChunkSource().getLoadedChunksCount(), blockEntities(level), blasts, surveyState(level), top, itemTop));
    }

    private static int blockEntities(ServerLevel level) {
        try {
            var f = net.minecraft.world.level.Level.class.getDeclaredField("blockEntityTickers");
            f.setAccessible(true);
            return ((java.util.List<?>) f.get(level)).size();
        } catch (ReflectiveOperationException ex) {
            return -1;
        }
    }

    private void clientLine(Minecraft mc) {
        Map<String, Integer> kinds = new HashMap<>();
        int all = 0;
        for (Entity en : mc.level.entitiesForRendering()) {
            all++;
            kinds.merge(BuiltInRegistries.ENTITY_TYPE.getKey(en.getType()).getPath(), 1, Integer::sum);
        }
        StringBuilder top = new StringBuilder();
        kinds.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(8)
                .forEach(k -> top.append(k.getKey()).append('=').append(k.getValue()).append(' '));
        Incoming.LOG.info("SCENARIO cpuraid cli epoch={} tick={} fps={} particles={} entities={} sections=[{}] dispatch=[{}] | {}| smoke {} layer {} hero {} {}",
                System.currentTimeMillis(), tick, mc.getFps(), mc.particleEngine.countParticles(), all, mc.levelRenderer.getSectionStatistics(),
                mc.levelRenderer.getSectionRenderDispatcher() == null ? "-" : mc.levelRenderer.getSectionRenderDispatcher().getStats(), top,
                ua.zentix.incoming.client.fx.smoke.SmokeGrid.sources(), ua.zentix.incoming.client.fx.layer.FxLayer.describeTiming(),
                ua.zentix.incoming.client.far.FarBlasts.heroDescribe(), ua.zentix.incoming.client.fx.FireSmoke.describe());
    }
}
