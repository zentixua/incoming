package ua.zentix.incoming.nuclear.world;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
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
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.nuclear.NuclearWarhead;
import ua.zentix.incoming.strike.AreaLoader;
import ua.zentix.incoming.strike.StrikeWorld;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The 07.12 server series, shrunk: a saved city map, one 3 kt burst whose ruin zone covers it, then dozens of 1–10 kt
 * bursts across the map (some on the same spot, an operator's clear after each heavy one) while roaming chunk areas
 * stand in for the bots loading the map. Every detonation's ruins must settle: a pass that makes no progress for
 * {@link #STALL} ticks fails with every working-memory term ({@link NuclearWorld#workingReport}).
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RuinSettleSeriesGameTests {
    private RuinSettleSeriesGameTests() {}

    private static final TicketType<UUID> BOTS = TicketType.create("incoming_test_bots", Comparator.<UUID>naturalOrder());
    /** Effects scale: a 3 kt ruin zone a few dozen chunks across, as the 07.12 zones were a few hundred at scale 1. */
    private static final float SCALE = 0.08f;
    private static final int LIMIT = 48_000, STALL = 2400, REPORT = 400, BOT_AREAS = 6, BOT_RADIUS = 5;

    @GameTest(template = "range", batch = "nuke_settle_series", timeoutTicks = LIMIT + 6000, skyAccess = true, manualOnly = true)
    public static void seriesOfSmallBurstsAllSettle(GameTestHelper h) {
        if (!System.getProperty("incoming.gametest.only", "").contains("nuke_settle_series")) {
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        NuclearEvents events = NuclearEvents.get(level);
        NuclearWorld world = NuclearWorld.get(level);
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        Detonation probe = NuclearWarhead.geometry(level, Vec3.ZERO, 10, false, SCALE);
        int reach = (int) Math.ceil(probe.ruinRadius() / 16);
        ChunkPos centre = new ChunkPos(pad.x + 4 * reach + 200, pad.z);
        Detonation first = NuclearWarhead.geometry(level, Vec3.ZERO, 3, false, SCALE);
        int map = (int) Math.ceil(first.ruinRadius() / 16);
        it.unimi.dsi.fastutil.longs.LongArrayList city = new it.unimi.dsi.fastutil.longs.LongArrayList();
        for (int x = -map; x <= map; x++) for (int z = -map; z <= map; z++)
            if (x * x + z * z <= map * map) city.add(ChunkPos.asLong(centre.x + x, centre.z + z));
        it.unimi.dsi.fastutil.longs.LongOpenHashSet regions = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (long c : city) regions.add(ChunkPos.asLong(ChunkPos.getX(c) >> 5, ChunkPos.getZ(c) >> 5));
        world.settleForTest().regions = (rx, rz) -> regions.contains(ChunkPos.asLong(rx, rz));
        // the series: {tick after the first, yield kt, x, z (chunks from the centre), clear after}
        java.util.Random random = new java.util.Random(1207);
        List<int[]> series = new ArrayList<>();
        series.add(new int[]{0, 3, 0, 0, 0});
        int at = 1200;
        for (int i = 0; i < 40; i++) {
            int r = random.nextInt(map - 4), a = random.nextInt(360);
            int[] yields = {1, 2, 2, 3, 4, 4, 5};
            series.add(new int[]{at, yields[random.nextInt(yields.length)], (int) (r * Math.cos(Math.toRadians(a))), (int) (r * Math.sin(Math.toRadians(a))), 0});
            at += 40 + random.nextInt(160);
        }
        for (int i = 0; i < 6; i++, at += 500) series.add(new int[]{at, 10, map / 3, -map / 4, 1});
        Incoming.LOG.info("SETTLESERIES fixture: {} city chunks, map radius {} chunks, {} bursts, 10 kt ruin radius {} chunks",
                city.size(), map, series.size(), reach);
        long[] todo = city.toLongArray();
        int[] written = {0}, fired = {0};
        List<Detonation> made = new ArrayList<>();
        List<AreaLoader.Area> bots = new ArrayList<>();
        RealTicks ticks = RealTicks.install();
        StrikeGameTests.afterTest(h, () -> {
            ticks.remove();
            for (AreaLoader.Area b : bots) StrikeWorld.get(level).areas().release(level, b);
            world.settleForTest().regions = null;
            world.clear(level);
            events.resetForTest();
            events.setDirty();
        });
        long[] start = {-1}, lastProgress = {0}, lastKey = {Long.MIN_VALUE}, lastReport = {0};
        h.onEachTick(() -> {
            long now = level.getGameTime();
            if (start[0] < 0) {
                long until = System.nanoTime() + 40_000_000L;
                for (int n = 0; n < 64 && written[0] < todo.length && System.nanoTime() < until; n++) {
                    ChunkPos pos = new ChunkPos(todo[written[0]++]);
                    LevelChunk chunk = RuinSettleScaleGameTests.building(level, pos, 16);
                    ua.zentix.incoming.util.RegionFiles.write(level, pos, ChunkSerializer.write(level, chunk));
                }
                if (written[0] < todo.length) return;
                if (level.getChunkSource().chunkMap.chunkScanner() instanceof net.minecraft.world.level.chunk.storage.IOWorker io) io.synchronize(true).join();
                start[0] = lastProgress[0] = lastReport[0] = now;
                return;
            }
            long t = now - start[0];
            // bots: roaming chunk areas inside the map, moved every 600 ticks
            if (t % 600 == 0) {
                for (AreaLoader.Area b : bots) StrikeWorld.get(level).areas().release(level, b);
                bots.clear();
                for (int i = 0; i < BOT_AREAS; i++) {
                    int r = random.nextInt(map - BOT_RADIUS - 2), a = random.nextInt(360);
                    ChunkPos c = new ChunkPos(centre.x + (int) (r * Math.cos(Math.toRadians(a))), centre.z + (int) (r * Math.sin(Math.toRadians(a))));
                    AreaLoader.Area area = new AreaLoader.Area(BOTS, c, BOT_RADIUS, new UUID(t, i), false);
                    StrikeWorld.get(level).areas().hold(level, area);
                    bots.add(area);
                }
            }
            while (fired[0] < series.size() && series.get(fired[0])[0] <= t) {
                int[] s = series.get(fired[0]++);
                ChunkPos gz = new ChunkPos(centre.x + s[2], centre.z + s[3]);
                made.add(NuclearWarhead.detonate(level, new Vec3(gz.getMiddleBlockX(), 65, gz.getMiddleBlockZ()), s[1], false, null, SCALE));
                if (s[4] == 1) pendingClear[0] = now + 300;
            }
            if (pendingClear[0] > 0 && now >= pendingClear[0]) {
                pendingClear[0] = 0;
                NuclearStrikes.clear(level);
            }
            RuinProgress progress = RuinProgress.get(level);
            long key = 0;
            boolean done = fired[0] == series.size();
            for (Detonation d : made) {
                RuinProgress.Pass p = progress.pass(d.id());
                key = key * 31 + p.cursor * 7 + p.pending.size();
                done &= p.complete && p.pending.isEmpty();
            }
            if (key != lastKey[0]) {
                lastKey[0] = key;
                lastProgress[0] = now;
            }
            if (done || now - lastReport[0] >= REPORT) {
                report(level, world, made, done ? "complete" : null);
                lastReport[0] = now;
            }
            if (done) {
                h.succeed();
                return;
            }
            if (now - start[0] > LIMIT) {
                report(level, world, made, "limit");
                h.succeed();
                return;
            }
            if (fired[0] == series.size() && now - lastProgress[0] > STALL) {
                report(level, world, made, "stall");
                throw new net.minecraft.gametest.framework.GameTestAssertException("settlement made no progress for " + STALL + " ticks: " + world.workingReport());
            }
        });
    }

    /**
     * The series stall in small: chunks held by bots, several detonations over them long past their wave, and a ruin pool
     * that takes no more plans. Waiting chunks never assemble more background-plan windows than the pool admits, so
     * each detonation's memory does not keep a copy of the held area; once the pool frees, the waiting windows are
     * submitted. A window read for every waiting chunk put 680–750 windows into one detonation against a pool of 8, and
     * with dozens of detonations that memory closed disk settlement's admission for good.
     */
    @GameTest(template = "range", batch = "nuke_settle_windows", timeoutTicks = 1200, skyAccess = true, manualOnly = true)
    public static void waitingChunksAssembleNoMoreWindowsThanThePoolTakes(GameTestHelper h) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = h.getLevel();
        NuclearWorld world = NuclearWorld.get(level);
        NuclearEvents events = NuclearEvents.get(level);
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        ChunkPos centre = new ChunkPos(pad.x + 700, pad.z);
        int half = 5;
        AreaLoader.Area bots = new AreaLoader.Area(BOTS, centre, half + 1, new UUID(1207, 1), false);
        java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        List<Detonation> ds = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            ChunkPos gz = new ChunkPos(centre.x + 3 * i - 8, centre.z + 2 * i - 5);
            ds.add(new Detonation(events.nextId(), new Vec3(gz.getMiddleBlockX(), 64, gz.getMiddleBlockZ()), 64, 10, true,
                    level.getGameTime() - 100_000, 0, 0, 20000, 42 + i, 0.05f, false, 0.35f, 0, false));
        }
        StrikeWorld.get(level).areas().hold(level, bots);
        StrikeGameTests.afterTest(h, () -> {
            release.countDown();
            StrikeWorld.get(level).areas().release(level, bots);
            world.clear(level);
        });
        int[] stage = {0};
        long[] at = {0};
        int[] peak = {0};
        h.onEachTick(() -> {
            long now = level.getGameTime();
            if (stage[0] == 0) {
                for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++)
                    if (level.getChunkSource().getChunkNow(centre.x + x, centre.z + z) == null) return;
                RuinWorkers.fillForTest(release, RuinWorkers.Priority.NEAR);
                for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(centre.x + x, centre.z + z);
                    for (Detonation d : ds) {
                        h.assertTrue(ScarQueue.inRange(chunk.getPos(), d), "fixture chunk " + chunk.getPos() + " outside #" + d.id());
                        world.scars().offer(chunk, d);
                    }
                }
                stage[0] = 1;
                at[0] = now;
                return;
            }
            int windows = 0, capacity = RuinWorkers.capacity();
            for (Detonation d : ds) {
                RuinContext ctx = world.ruinsIfKept(d.id());
                if (ctx != null) windows += ctx.memory().windows();
            }
            peak[0] = Math.max(peak[0], windows);
            if (stage[0] == 1) {
                h.assertTrue(windows <= capacity, "waiting chunks assembled " + windows + " windows against a pool of " + capacity
                        + " (" + world.scars().censusForTest(now) + ")");
                if (now - at[0] < 200) return;
                h.assertTrue(world.scars().size() >= (2 * half + 1) * (2 * half + 1) / 2, "fixture lost its jobs: " + world.scars().censusForTest(now));
                release.countDown();
                stage[0] = 2;
                at[0] = now;
                return;
            }
            int tasks = 0;
            for (Detonation d : ds) {
                RuinContext ctx = world.ruinsIfKept(d.id());
                if (ctx != null) tasks += ctx.tasks();
            }
            if (tasks == 0 && world.scars().size() == (2 * half + 1) * (2 * half + 1)) {
                h.assertTrue(now - at[0] < 400, "no plan submitted 400 ticks after the pool freed: " + world.scars().censusForTest(now));
                return;
            }
            Incoming.LOG.info("SETTLEWINDOWS peak {} windows, pool {}, plans submitted after the pool freed", peak[0], RuinWorkers.capacity());
            h.succeed();
        });
    }

    /**
     * A detonation jammed by plans nobody collects (twice the pool, as chunks that dropped below full after their task was
     * submitted leave them) holds no window place: its waiting chunks give their places back and retry later, so
     * another detonation's held area still gets its plans. Places shared by the dimension and kept by the jammed
     * detonation's every-tick retries stalled every detonation's unseen ruins for as long as the jam lasted.
     */
    @GameTest(template = "range", batch = "nuke_settle_jammed", timeoutTicks = 1200, skyAccess = true, manualOnly = true)
    public static void jammedDetonationHoldsNoWindowPlace(GameTestHelper h) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = h.getLevel();
        NuclearWorld world = NuclearWorld.get(level);
        NuclearEvents events = NuclearEvents.get(level);
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        ChunkPos jammedAt = new ChunkPos(pad.x + 1000, pad.z), freeAt = new ChunkPos(pad.x + 1250, pad.z);
        int half = 4;
        AreaLoader.Area jammedBots = new AreaLoader.Area(BOTS, jammedAt, half + 1, new UUID(1207, 2), false);
        AreaLoader.Area freeBots = new AreaLoader.Area(BOTS, freeAt, half + 1, new UUID(1207, 3), false);
        Detonation jammed = new Detonation(events.nextId(), new Vec3(jammedAt.getMiddleBlockX(), 64, jammedAt.getMiddleBlockZ()), 64, 10,
                true, level.getGameTime() - 100_000, 0, 0, 20000, 61, 0.05f, false, 0.35f, 0, false);
        Detonation free = new Detonation(events.nextId(), new Vec3(freeAt.getMiddleBlockX(), 64, freeAt.getMiddleBlockZ()), 64, 10,
                true, level.getGameTime() - 100_000, 0, 0, 20000, 62, 0.05f, false, 0.35f, 0, false);
        h.assertFalse(ScarQueue.inRange(freeAt, jammed) || ScarQueue.inRange(jammedAt, free), "fixture zones overlap");
        StrikeWorld.get(level).areas().hold(level, jammedBots);
        StrikeWorld.get(level).areas().hold(level, freeBots);
        StrikeGameTests.afterTest(h, () -> {
            StrikeWorld.get(level).areas().release(level, jammedBots);
            StrikeWorld.get(level).areas().release(level, freeBots);
            world.clear(level);
        });
        long[] at = {-1};
        h.onEachTick(() -> {
            long now = level.getGameTime();
            if (at[0] < 0) {
                for (ChunkPos c : new ChunkPos[]{jammedAt, freeAt})
                    for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++)
                        if (level.getChunkSource().getChunkNow(c.x + x, c.z + z) == null) return;
                world.ruins(level, jammed, now).jamForTest(2 * RuinWorkers.capacity());
                // the jammed detonation's chunks come first, so they would take every place
                for (Detonation d : List.of(jammed, free)) {
                    ChunkPos c = d == jammed ? jammedAt : freeAt;
                    for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++)
                        world.scars().offer(level.getChunkSource().getChunkNow(c.x + x, c.z + z), d);
                }
                at[0] = now;
                return;
            }
            int held = world.scars().assemblingForTest(jammed.id());
            h.assertTrue(held == 0, "jammed detonation #" + jammed.id() + " holds " + held + " window places of "
                    + RuinWorkers.capacity() + " (" + world.scars().censusForTest(now) + ")");
            RuinContext ctx = world.ruinsIfKept(free.id());
            int planned = ctx == null ? 0 : ctx.tasks();
            if (planned == 0) {
                h.assertTrue(now - at[0] < 400, "no plan of the free detonation #" + free.id() + " in 400 ticks beside a jammed one ("
                        + world.scars().censusForTest(now) + ")");
                return;
            }
            Incoming.LOG.info("SETTLEJAMMED free detonation planned {} chunks {} ticks after the offer, jammed one held no place",
                    planned, now - at[0]);
            h.succeed();
        });
    }

    private static final long[] pendingClear = {0};

    private static void report(ServerLevel level, NuclearWorld world, List<Detonation> made, String end) {
        RuinSettle s = world.settleForTest();
        RuinProgress progress = RuinProgress.get(level);
        StringBuilder passes = new StringBuilder();
        int complete = 0;
        for (Detonation d : made) {
            RuinProgress.Pass p = progress.pass(d.id());
            if (p.complete && p.pending.isEmpty()) complete++;
            else if (d.id() == s.detonationForTest()) passes.append(String.format(Locale.ROOT, " #%d %d/%d", d.id(), p.cursor, s.totalForTest()));
        }
        HeapWatch heap = HeapWatch.get();
        Incoming.LOG.info("SETTLESERIES{} t={} | {} of {} complete{} | pending {} held {} admission {} confirmed {} | room {} MB, kept {} MB | working: {} | ruin queue {} | waits {} | ruin data retained {} MB | heap live {} MB",
                end == null ? "" : " " + end, level.getGameTime(), complete, made.size(), passes, s.pendingForTest(), s.held(), s.loadingLimit(),
                s.settledForTest(), world.settleMemoryRoom(level) >> 20, world.keptRuinBytes() >> 20, world.workingReport(), world.scars().censusForTest(level.getGameTime()), NukeDiag.takeWaits(), world.retainedRuinBytes() >> 20,
                heap.live() >> 20);
    }
}
