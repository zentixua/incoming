package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.gametest.RealTicks;
import ua.zentix.incoming.gametest.StrikeGameTests;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Bench (log only, runs only alone: {@code -PgametestOnly=nuke_settle_scale}, {@code nuke_settle_dense}, {@code
 * nuke_settle_scale4} or {@code nuke_settle_resume_dense}): the saved ruin zone of 1000 kt ground bursts settled from
 * disk at full size near ground zero, under a dedicated server's tick loop ({@link RealTicks}). A disc of dense city
 * chunks (four houses 6×6 a chunk, 8–48 high, mixed materials) is written to region files around the burst(s); the
 * detonations go into the level's own events long after their wave, as on a restarted server, and the level's own
 * settlement runs on the real work budget and load pace. Every 10 s a {@code SETTLESCALE} line gives progress,
 * admission and every memory term that limits it; a pass without progress for a game minute logs {@code SETTLESCALE
 * stall} with the same terms and ends the bench.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RuinSettleScaleGameTests {
    private RuinSettleScaleGameTests() {}

    /** City disc radius around each burst, chunks: Artem's first pass stopped at 10 248 positions, radius ~57. */
    static final int CITY = 72;
    /** Bench wall limit, ticks: 60 minutes of game time. */
    private static final int LIMIT = 72_000, STALL = 1200, REPORT = 200;

    @GameTest(template = "range", batch = "nuke_settle_scale", timeoutTicks = LIMIT + 6000, skyAccess = true, manualOnly = true)
    public static void oneMegatonZoneSettles(GameTestHelper h) {
        if (!System.getProperty("incoming.gametest.only", "").equals("nuke_settle_scale")) {
            h.succeed();
            return;
        }
        bench(h, new int[][]{{0, 0}}, 8, CITY, 0);
    }

    /** The same with towers five times taller (40–240 blocks), as plans of a dense high city. */
    @GameTest(template = "range", batch = "nuke_settle_dense", timeoutTicks = LIMIT + 6000, skyAccess = true, manualOnly = true)
    public static void oneMegatonDenseZoneSettles(GameTestHelper h) {
        if (!System.getProperty("incoming.gametest.only", "").equals("nuke_settle_dense")) {
            h.succeed();
            return;
        }
        bench(h, new int[][]{{0, 0}}, 40, CITY, 0);
    }

    /**
     * Four 1000 kt bursts placed as in Artem's four-zone report (−1350 −2925, 2950 −2925, −1350 1550, 3800 2200), the
     * layout shrunk to a quarter: centres 67–80 chunks apart, a city disc of radius 30 chunks around each. Every burst's
     * ruin radius covers all four discs, as every zone covered the whole saved map there.
     */
    @GameTest(template = "range", batch = "nuke_settle_scale4", timeoutTicks = LIMIT + 6000, skyAccess = true, manualOnly = true)
    public static void fourMegatonZonesSettle(GameTestHelper h) {
        if (!System.getProperty("incoming.gametest.only", "").equals("nuke_settle_scale4")) {
            h.succeed();
            return;
        }
        bench(h, new int[][]{{-21, -46}, {46, -46}, {-21, 24}, {59, 34}}, 8, 30, 0);
    }

    /**
     * A dense pass resumed after a restart, as Artem's second run (cursor at 49 525 of 333 824): the chunks closer than
     * {@code RESUME} chunks were settled before (the last three rings saved with the detonation's scar, the rest absent),
     * the cursor stands behind them, and the city ring beyond is unsettled.
     */
    @GameTest(template = "range", batch = "nuke_settle_resume_dense", timeoutTicks = LIMIT + 6000, skyAccess = true, manualOnly = true)
    public static void resumedDenseZoneSettles(GameTestHelper h) {
        if (!System.getProperty("incoming.gametest.only", "").equals("nuke_settle_resume_dense")) {
            h.succeed();
            return;
        }
        bench(h, new int[][]{{0, 0}}, 40, RESUME + 21, RESUME);
    }

    /** Restart radius of the resumed bench, chunks. */
    static final int RESUME = 63;

    /**
     * @param low lowest house; the tallest is {@code low} × 6 (8: 8–48 blocks, 40: 40–240)
     * @param radius city disc around each burst, chunks
     * @param resume 0, or (one burst) the restart radius in chunks: closer chunks were settled before the restart (the
     *               last three rings saved with the scar, the rest absent) and the pass's cursor stands behind them
     */
    private static void bench(GameTestHelper h, int[][] bursts, int low, int radius, int resume) {
        ServerLevel level = h.getLevel();
        NuclearEvents events = NuclearEvents.get(level);
        NuclearWorld world = NuclearWorld.get(level);
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        // far enough that no GameTest chunk lies in the ruin radius
        Detonation probe = detonation(0, new ChunkPos(0, 0), 0);
        int away = (int) Math.ceil(probe.ruinRadius() / 16) + 400;
        ChunkPos centre = new ChunkPos(pad.x + away, pad.z);
        List<Detonation> ds = new ArrayList<>();
        it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet city = new it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet();
        for (int[] b : bursts) {
            ChunkPos gz = new ChunkPos(centre.x + b[0], centre.z + b[1]);
            for (int r = 0; r <= radius; r++) {
                for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) != r || x * x + z * z > radius * radius) continue;
                    if (resume > 0 && x * x + z * z < (resume - 3) * (resume - 3)) continue;
                    city.add(ChunkPos.asLong(gz.x + x, gz.z + z));
                }
            }
        }
        it.unimi.dsi.fastutil.longs.LongOpenHashSet regions = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (long c : city) regions.add(ChunkPos.asLong(ChunkPos.getX(c) >> 5, ChunkPos.getZ(c) >> 5));
        world.settleForTest().regions = (rx, rz) -> regions.contains(ChunkPos.asLong(rx, rz));
        long[] todo = city.toLongArray();
        // numbers first: the restart rings are saved with the scar of their detonation
        List<Detonation> made = new ArrayList<>();
        for (int[] b : bursts) made.add(detonation(events.nextId(), new ChunkPos(centre.x + b[0], centre.z + b[1]), level.getGameTime() - 1_000_000));
        int[] written = {0};
        long began = System.nanoTime();
        RealTicks ticks = RealTicks.install();
        StrikeGameTests.afterTest(h, () -> {
            ticks.remove();
            events.past().removeAll(ds);
            events.setDirty();
            world.settleForTest().regions = null;
            world.clear(level);
        });
        Incoming.LOG.info("SETTLESCALE fixture: houses from {} blocks, {} bursts, {} city chunks in {} regions, ruin radius {} blocks, heavy radius {} blocks",
                low, bursts.length, todo.length, regions.size(), Math.round(probe.ruinRadius()), Math.round(NuclearPrep.heavyRadius(probe)));
        long[] startTick = {-1};
        Stats stats = new Stats();
        h.onEachTick(() -> {
            if (startTick[0] < 0) {
                // write the city: up to 64 chunks or 40 ms a tick (the I/O worker keeps unwritten tags in memory), then wait for the chunk I/O worker to store it
                long until = System.nanoTime() + 40_000_000L;
                for (int n = 0; n < 64 && written[0] < todo.length && System.nanoTime() < until; n++) {
                    ChunkPos pos = new ChunkPos(todo[written[0]++]);
                    LevelChunk chunk = building(level, pos, low);
                    if (resume > 0 && distance(pos, made.get(0)) < resume) chunk.setData(ua.zentix.incoming.registry.ModAttachments.CHUNK_SCAR, made.get(0).id());
                    ua.zentix.incoming.util.RegionFiles.write(level, pos, ChunkSerializer.write(level, chunk));
                }
                if (written[0] < todo.length) return;
                if (level.getChunkSource().chunkMap.chunkScanner() instanceof net.minecraft.world.level.chunk.storage.IOWorker io) io.synchronize(true).join();
                Incoming.LOG.info("SETTLESCALE fixture written in {} s", (System.nanoTime() - began) / 1_000_000_000L);
                if (resume > 0) {
                    Detonation d = made.get(0);
                    long[] order = RuinSettle.layout(d, (rx, rz) -> regions.contains(ChunkPos.asLong(rx, rz)));
                    int cursor = 0;
                    while (cursor < order.length && distance(new ChunkPos(order[cursor]), d) < resume) cursor++;
                    RuinProgress.get(level).pass(d.id()).cursor = cursor;
                    RuinProgress.get(level).setDirty();
                    Incoming.LOG.info("SETTLESCALE resumed at {} of {} positions", cursor, order.length);
                }
                for (Detonation d : made) {
                    ds.add(d);
                    events.past().add(d);
                }
                events.setDirty();
                startTick[0] = level.getGameTime();
                stats.start(level, city.size());
                return;
            }
            if (stats.tick(level, world, ds)) h.succeed();
            else if (level.getGameTime() - startTick[0] > LIMIT) {
                stats.report(level, world, ds, "limit");
                h.succeed();
            }
        });
    }

    /** Distance from the burst's chunk, chunks. */
    private static double distance(ChunkPos pos, Detonation d) {
        return Math.hypot(pos.x - Math.floor(d.burst().x / 16), pos.z - Math.floor(d.burst().z / 16));
    }

    /** 1000 kt ground burst, real radii, wave 0.35 of sound speed. */
    static Detonation detonation(int id, ChunkPos gz, long time) {
        return new Detonation(id, new Vec3(gz.getMiddleBlockX(), 65, gz.getMiddleBlockZ()), 65, 1000, true, time, 0, 0, 20000, 42 + id, 1f, false, 0.35f, 0, false);
    }

    private static final BlockState[] WALLS = {Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState(), Blocks.WHITE_CONCRETE.defaultBlockState(),
            Blocks.BRICKS.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState(), Blocks.TERRACOTTA.defaultBlockState(),
            Blocks.SANDSTONE.defaultBlockState(), Blocks.GRAY_CONCRETE.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState()};
    private static final BlockState[] GLASS = {Blocks.GLASS.defaultBlockState(), Blocks.GLASS_PANE.defaultBlockState(),
            Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(), Blocks.GRAY_STAINED_GLASS.defaultBlockState()};

    /** A city chunk: ground at 64, four houses (floors every 4, glass, a core and partitions), not installed in the world. */
    static LevelChunk building(ServerLevel level, ChunkPos pos, int low) {
        return building(level, pos, pos, low);
    }

    /** @param plot the place its houses are drawn from */
    public static LevelChunk building(ServerLevel level, ChunkPos pos, ChunkPos plot, int low) {
        LevelChunk chunk = new LevelChunk(level, pos);
        BlockState stone = Blocks.STONE.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState(), road = Blocks.SMOOTH_STONE.defaultBlockState(),
                grass = Blocks.GRASS_BLOCK.defaultBlockState(), floor = Blocks.POLISHED_ANDESITE.defaultBlockState(), core = Blocks.CALCITE.defaultBlockState();
        int ground = 64;
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            for (int y = level.getMinBuildHeight(); y < ground - 3; y++) set(chunk, x, y, z, stone);
            for (int y = ground - 3; y < ground; y++) set(chunk, x, y, z, dirt);
            set(chunk, x, ground, z, x == 0 || z == 0 || x == 8 || z == 8 ? road : grass);
        }
        for (int hx = 0; hx < 2; hx++) for (int hz = 0; hz < 2; hz++) {
            long hash = it.unimi.dsi.fastutil.HashCommon.mix(plot.toLong() * 4 + hx * 2 + hz);
            int top = low + (int) Math.floorMod(hash, low * 5L + 1);
            BlockState wall = WALLS[(int) Math.floorMod(hash >> 8, (long) WALLS.length)], glass = GLASS[(int) Math.floorMod(hash >> 16, (long) GLASS.length)];
            int ox = hx * 8 + 1, oz = hz * 8 + 1;
            for (int y = 1; y <= top; y++) {
                for (int dx = 0; dx < 6; dx++) for (int dz = 0; dz < 6; dz++) {
                    boolean edge = dx == 0 || dx == 5 || dz == 0 || dz == 5;
                    BlockState st = null;
                    if (y == top || y % 4 == 0) st = floor;
                    else if (edge) st = y % 4 != 3 && (dx + dz) % 3 != 0 ? glass : wall;
                    else if (dx == 2 && dz == 2) st = core;
                    else if (dx == 3 && (dz + y) % 5 != 0) st = wall;
                    if (st != null) set(chunk, ox + dx, ground + y, oz + dz, st);
                }
            }
        }
        net.minecraft.world.level.levelgen.Heightmap.primeHeightmaps(chunk, java.util.Set.of(RuinPlan.HEIGHTMAP_TYPES));
        return chunk;
    }

    private static void set(LevelChunk chunk, int x, int y, int z, BlockState st) {
        chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x, y & 15, z, st, false);
    }

    /** Progress, admission, memory and tick time of the bench's passes. */
    static final class Stats {
        private long startTick, startNanos, lastProgressTick, lastKey = Long.MIN_VALUE, lastReportTick, lastReportNanos;
        private long lastConfirmed;
        private int cityChunks;
        private final LongArrayList mspt = new LongArrayList(), msptAll = new LongArrayList();

        void start(ServerLevel level, int city) {
            startTick = lastProgressTick = lastReportTick = level.getGameTime();
            startNanos = lastReportNanos = System.nanoTime();
            cityChunks = city;
        }

        /** True when every bench detonation's pass is complete or stalled. */
        boolean tick(ServerLevel level, NuclearWorld world, List<Detonation> ds) {
            var server = level.getServer();
            long t = server.getTickTimesNanos()[Math.floorMod(server.getTickCount() - 1, server.getTickTimesNanos().length)];
            mspt.add(t);
            msptAll.add(t);
            long now = level.getGameTime();
            RuinSettle s = world.settleForTest();
            RuinProgress progress = RuinProgress.get(level);
            long key = 0;
            boolean done = true;
            for (Detonation d : ds) {
                RuinProgress.Pass p = progress.pass(d.id());
                key = key * 31 + p.cursor * 7 + p.pending.size();
                done &= p.complete && p.pending.isEmpty();
            }
            key = key * 31 + s.settledForTest() + 13 * s.loadedForTest();
            if (key != lastKey) {
                lastKey = key;
                lastProgressTick = now;
            }
            if (now - lastReportTick >= REPORT) report(level, world, ds, null);
            if (done) {
                report(level, world, ds, "complete");
                return true;
            }
            if (now - lastProgressTick > STALL) {
                report(level, world, ds, "stall");
                return true;
            }
            return false;
        }

        void report(ServerLevel level, NuclearWorld world, List<Detonation> ds, String end) {
            long now = level.getGameTime(), nanos = System.nanoTime();
            RuinSettle s = world.settleForTest();
            RuinProgress progress = RuinProgress.get(level);
            StringBuilder passes = new StringBuilder();
            long confirmed = 0;
            for (Detonation d : ds) {
                RuinProgress.Pass p = progress.pass(d.id());
                passes.append(String.format(Locale.ROOT, " #%d %d/%s%s", d.id(), p.cursor, d.id() == s.detonationForTest() ? s.totalForTest() : "?",
                        p.complete ? " done" : ""));
                RuinContext ctx = world.ruinsIfKept(d.id());
                if (ctx != null) {
                    RuinContext.Memory m = ctx.memory();
                    passes.append(String.format(Locale.ROOT, " [shots %d MB (%d), plans %d MB (%d), heights %d MB, windows %d, tasks %d, reading %d, queued %d]",
                            m.shots() >> 20, m.shotCount(), m.plans() >> 20, m.plansKept(), m.heights() >> 20, m.windows(), m.tasks(), m.reading(), m.queued()));
                }
            }
            confirmed = s.settledForTest();
            long[] window = mspt.toLongArray(), all = msptAll.toLongArray();
            mspt.clear();
            double rate = (confirmed - lastConfirmed) / Math.max(1e-9, (nanos - lastReportNanos) / 1e9);
            Runtime rt = Runtime.getRuntime();
            HeapWatch heap = HeapWatch.get();
            Incoming.LOG.info("SETTLESCALE{} t={}s ticks={}{} | pending {} held {} admission {} confirmed {} loads {} ({} /s) | room {} MB, working {} MB, prep busy {}, heap live {}/{} MB, used {} MB | mspt mean {} p95 {} max {} (all: mean {} p95 {})",
                    end == null ? "" : " " + end, (nanos - startNanos) / 1_000_000_000L, now - startTick, passes, s.pendingForTest(), s.held(), s.loadingLimit(),
                    confirmed, s.loadedForTest(), String.format(Locale.ROOT, "%.1f", rate), world.settleMemoryRoom(level) >> 20,
                    NuclearPrep.memory(level, false) >> 20, !world.settleCanAdmit(level), heap.live() >> 20, heap.limit() >> 20,
                    (rt.totalMemory() - rt.freeMemory()) >> 20,
                    ms(mean(window)), ms(pct(window, 0.95)), ms(pct(window, 1)), ms(mean(all)), ms(pct(all, 0.95)));
            lastReportTick = now;
            lastReportNanos = nanos;
            lastConfirmed = confirmed;
        }

        private static double mean(long[] v) {
            return v.length == 0 ? 0 : Arrays.stream(v).average().orElse(0);
        }

        private static double pct(long[] v, double q) {
            if (v.length == 0) return 0;
            long[] c = v.clone();
            Arrays.sort(c);
            return c[Math.min(c.length - 1, (int) Math.floor(q * (c.length - 1)))];
        }

        private static String ms(double nanos) {
            return String.format(Locale.ROOT, "%.1f", nanos / 1e6);
        }
    }
}
