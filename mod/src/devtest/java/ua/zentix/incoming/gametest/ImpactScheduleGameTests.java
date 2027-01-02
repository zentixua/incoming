package ua.zentix.incoming.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.base.api.WorkClock;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.base.inside.TickTiming;
import ua.zentix.base.inside.TickReserve;
import ua.zentix.base.api.UnitQueue;
import ua.zentix.incoming.work.WorkScheduler;

import java.util.function.Consumer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ImpactScheduleGameTests {
    private static final long MS = 1_000_000L;
    private ImpactScheduleGameTests() {}

    /** A controlled-clock scenario with an actual profiler observer and hasTime, not counting clocks. */
    @GameTest(template = "pad", batch = "work_impact_schedule", manualOnly = true)
    public static void backgroundCannotTakeReadyImpactWindow(GameTestHelper h) {
        for (int mandatory : new int[]{40, 43, 47}) {
            long[] now = {0};
            WorkClock clock = WorkClock.decaying(() -> now[0], 0.5);
            TickTiming timing = new TickTiming(() -> now[0]);
            TickReserve reserve = new TickReserve();
            reserve.observe(mandatory * MS);
            int busy = 0;
            long used = 0, maximum = 0;
            for (int tick = 0; tick < 600; tick++) {
                long start = now[0], deadline = start + 50 * MS;
                timing.begin();
                long early = reserve.earlyNanos(20 * MS, now[0], deadline);
                clock.start(early, () -> now[0] < deadline, 0);
                work(clock, now);
                long earlyUsed = clock.usedThisTickNanos();
                now[0] += mandatory * MS;
                timing.push("chunk_unload");
                now[0] = Math.max(now[0], deadline);
                timing.pop();
                if (now[0] >= deadline) busy++;
                clock.resume(0, () -> now[0] < deadline, 0);
                if (earlyUsed <= early) clock.allowLateStart(); // a newly queued hit in Post
                work(clock, now);
                reserve.observe(timing.mandatoryNanos(clock.usedThisTickNanos()));
                h.assertTrue(now[0] - start <= 50 * MS + MS / 4, "tick deadline plus final unit");
                h.assertTrue(clock.usedThisTickNanos() <= 30 * MS + MS / 4, "one common work cap");
                used += clock.usedThisTickNanos();
                maximum = Math.max(maximum, now[0] - start);
            }
            h.assertTrue(busy == 600 && used > 600 * 2 * MS, "IMPACT pinned to BUSY");
            Incoming.LOG.info("PL10 CLOCK mandatory={} post_busy={}/600 impact_ms={} max_tick_ms={}",
                    mandatory, busy, used / 600.0 / MS, maximum / (double) MS);
        }
        h.succeed();
    }

    private static void work(WorkClock clock, long[] now) {
        while (clock.canStart(0)) {
            long began = clock.begin(); now[0] += MS / 4; clock.end(began, 0);
        }
    }

    /** Real server events and ChunkMap profiler sections: no manually pushed section names or fake clock. */
    @GameTest(template = "pad", timeoutTicks = 40, batch = "work_impact_profiler", manualOnly = true)
    public static void observerSeesVanillaChunkUnloadOnConsecutiveTicks(GameTestHelper h) {
        var server = h.getLevel().getServer();
        WorkClock previous = WorkScheduler.impactClock(server);
        WorkScheduler.useImpactClock(server, WorkScheduler.newImpactClock());
        int[] posts = {0}, seen = {0}, sections = {0};
        List<String> errors = new ArrayList<>();
        Consumer<ServerTickEvent.Post> observe = e -> {
            // The test starts after the worlds of its first tick; the new clock takes effect next Pre.
            if (++posts[0] == 1 || seen[0] >= 4) return;
            TickTiming timing = ua.zentix.base.inside.Lanes.timing(server);
            int count = timing.chunkUnloadSections();
            if (count == 0) errors.add("no vanilla chunk_unload in server tick " + server.getTickCount());
            sections[0] += count;
            seen[0]++;
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, observe);
        StrikeGameTests.afterTest(h, () -> {
            NeoForge.EVENT_BUS.unregister(observe);
            WorkScheduler.useImpactClock(server, previous);
        });
        h.succeedWhen(() -> {
            h.assertTrue(seen[0] == 4, "waiting for four real server ticks");
            h.assertTrue(errors.isEmpty(), errors.toString());
            Incoming.LOG.info("PL10 PROFILER real_ticks={} chunk_unload_sections={}", seen[0], sections[0]);
        });
    }

    /** Server events continue while the GameTest/world is frozen; they thaw it without wall-clock sleeps. */
    @GameTest(template = "pad", timeoutTicks = 3000, batch = "work_impact_modes", manualOnly = true)
    public static void freezeSprintAndMultipleWorldsShareBudget(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var rates = server.tickRateManager();
        WorkClock previous = WorkScheduler.impactClock(server);
        long[] now = {0};
        WorkClock clock = WorkClock.decaying(() -> now[0], 0.5);
        WorkScheduler.useImpactClock(server, clock);
        int[] done = {0, 0};
        ServerLevel[] levels = {server.overworld(), server.getLevel(Level.NETHER)};
        UnitQueue.Job[] jobs = new UnitQueue.Job[2];
        for (int i = 0; i < 2; i++) {
            int world = i;
            jobs[i] = new UnitQueue.Job() {
                @Override public boolean step(ServerLevel level) { now[0] += MS / 4; done[world]++; return true; }
                @Override public String describe() { return "PL10 mode probe"; }
            };
            StrikeWorld.get(levels[i]).impacts().add(levels[i], jobs[i]);
        }
        int[] posts = {0}, frozenUnits = {0};
        boolean[] complete = {false};
        List<String> errors = new ArrayList<>();
        boolean wasFrozen = rates.isFrozen();
        rates.setFrozen(true);
        Consumer<ServerTickEvent.Post> observe = e -> {
            if (complete[0]) return;
            int tick = ++posts[0];
            if (tick == 1) frozenUnits[0] = clock.units(); // freeze was requested during this tick
            if (tick >= 2 && tick <= 4 && clock.units() != frozenUnits[0]) errors.add("frozen impacts advanced");
            if (tick == 4) rates.requestGameToSprint(3);
            if (tick >= 5) {
                if (clock.usedThisTickNanos() > WorkScheduler.totalNanos() + MS / 4) errors.add("two worlds/windows exceeded cap");
                if (tick == 7) {
                    if (done[0] == 0 || done[1] == 0) errors.add("one world starved");
                    if (clock.usedThisTickNanos() <= 2 * MS) errors.add("sprint limited to BUSY");
                    Incoming.LOG.info("PL10 MODES frozen_posts=3 sprint_posts=3 overworld_units={} nether_units={} max_tick_work_ms={}",
                            done[0], done[1], clock.maxTickNanos() / (double) MS);
                    // Sprint restores its pre-sprint frozen state. Thaw, then complete inside GameTestTicker:
                    // succeed() from a Post listener bypasses GameTestInfo's testPassed notification entirely.
                    rates.stopSprinting();
                    rates.setFrozen(wasFrozen);
                    complete[0] = true;
                }
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, observe);
        StrikeGameTests.afterTest(h, () -> {
            NeoForge.EVENT_BUS.unregister(observe);
            for (ServerLevel level : levels) StrikeWorld.get(level).impacts().clear(level);
            rates.stopSprinting();
            rates.setFrozen(wasFrozen);
            WorkScheduler.useImpactClock(server, previous);
        });
        h.succeedWhen(() -> {
            h.assertTrue(complete[0], "mode probe pending");
            h.assertTrue(errors.isEmpty(), errors.toString());
        });
    }

    /** Vanilla's saving of changed chunks: once the strikes' part of the tick has begun, one a tick, with no strike at work too; all of them in the end, and at once where everything is saved. */
    @GameTest(template = "pad", timeoutTicks = 200, batch = "work_impact_autosave", manualOnly = true)
    public static void savingLeavesTheRestOfTheTick(GameTestHelper h) throws ReflectiveOperationException {
        ServerLevel level = h.getLevel();
        StrikeWorld.get(level);
        var map = level.getChunkSource().chunkMap;
        var tick = net.minecraft.server.level.ChunkMap.class.getDeclaredMethod("tick", java.util.function.BooleanSupplier.class);
        var pass = net.minecraft.server.level.ChunkMap.class.getDeclaredMethod("processUnloads", java.util.function.BooleanSupplier.class);
        var cooldowns = net.minecraft.server.level.ChunkMap.class.getDeclaredField("chunkSaveCooldowns");
        var queue = net.minecraft.server.level.ChunkMap.class.getDeclaredField("unloadQueue");
        queue.setAccessible(true);
        tick.setAccessible(true);
        pass.setAccessible(true);
        cooldowns.setAccessible(true);
        List<net.minecraft.world.level.chunk.LevelChunk> chunks = new ArrayList<>();
        for (var holder : map.getChunks()) if (chunks.size() < 8 && holder.getTickingChunk() != null) chunks.add(holder.getTickingChunk());
        h.assertTrue(chunks.size() == 8, "chunks in memory: " + chunks.size());
        java.util.function.IntSupplier changed = () -> (int) chunks.stream().filter(net.minecraft.world.level.chunk.ChunkAccess::isUnsaved).count();
        RealTicks ticks = RealTicks.install();
        StrikeGameTests.afterTest(h, ticks::remove);
        java.util.function.BooleanSupplier time = () -> true;
        int[] saved = {-1, -1}, asked = {0};
        boolean[] left = {false}, went = {false};
        @SuppressWarnings("unchecked")
        var unloads = (java.util.Queue<Runnable>) queue.get(map);
        h.runAfterDelay(5, () -> {
            long end = WorkScheduler.savingEnds(level.getServer());
            h.assertTrue(end < level.getServer().getNextTickTime(), "the strikes have no part of the tick");
            try {
                ((it.unimi.dsi.fastutil.longs.Long2LongMap) cooldowns.get(map)).clear();
                for (var holder : map.getChunks()) if (holder.getLatestChunk() != null) holder.getLatestChunk().setUnsaved(false);
                // nothing to save: every chunk is looked at, and the clock is not asked for each
                tick.invoke(map, (java.util.function.BooleanSupplier) () -> ++asked[0] > 0);
                chunks.forEach(c -> c.setUnsaved(true));
                while (net.minecraft.Util.getNanos() < end) java.util.concurrent.locks.LockSupport.parkNanos(MS);
                for (int i = 0; i < 5; i++) tick.invoke(map, time);
                saved[0] = 8 - changed.getAsInt();
                // those that leave go on leaving, whatever came before this world in the tick
                unloads.add(() -> left[0] = true);
                tick.invoke(map, time);
                went[0] = left[0];
                pass.invoke(map, time);
                saved[1] = 8 - changed.getAsInt();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        h.succeedWhen(() -> {
            // none where the world's own pass has had this tick's one
            h.assertTrue(saved[0] == 0 || saved[0] == 1, "saved in one tick whose time for it is out: " + saved[0]);
            h.assertTrue(asked[0] < map.size() / 2, "the time asked " + asked[0] + " times for " + map.size() + " chunks");
            h.assertTrue(went[0], "a chunk that leaves had no time at all");
            h.assertTrue(saved[1] == 8, "saved where everything is: " + saved[1]);
        });
    }

    /** A server that is late has no time for vanilla's saving of changed chunks: one a tick is saved all the same, or a raid's would wait for the five-minute save, all in one tick. */
    @GameTest(template = "pad", timeoutTicks = 100, batch = "work_impact_autosave_late", manualOnly = true)
    public static void aLateServerSavesOneChunkATick(GameTestHelper h) throws ReflectiveOperationException {
        ServerLevel level = h.getLevel();
        StrikeWorld.get(level);
        var map = level.getChunkSource().chunkMap;
        var pass = net.minecraft.server.level.ChunkMap.class.getDeclaredMethod("processUnloads", java.util.function.BooleanSupplier.class);
        var cooldowns = net.minecraft.server.level.ChunkMap.class.getDeclaredField("chunkSaveCooldowns");
        pass.setAccessible(true);
        cooldowns.setAccessible(true);
        List<net.minecraft.world.level.chunk.LevelChunk> chunks = new ArrayList<>();
        for (var holder : map.getChunks()) if (chunks.size() < 8 && holder.getTickingChunk() != null) chunks.add(holder.getTickingChunk());
        h.assertTrue(chunks.size() == 8, "chunks in memory: " + chunks.size());
        Runnable quiet = () -> {
            for (var holder : map.getChunks()) if (holder.getLatestChunk() != null) holder.getLatestChunk().setUnsaved(false);
        };
        // the tick's own pass has time here and would be the one that saves: it finds nothing
        h.runAfterDelay(5, quiet);
        h.runAfterDelay(6, () -> {
            quiet.run();
            try {
                ((it.unimi.dsi.fastutil.longs.Long2LongMap) cooldowns.get(map)).clear();
                chunks.forEach(c -> c.setUnsaved(true));
                java.util.function.BooleanSupplier none = () -> false;
                for (int i = 0; i < 3; i++) pass.invoke(map, none);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            long saved = chunks.stream().filter(c -> !c.isUnsaved()).count();
            h.assertTrue(saved == 1, "saved in one tick without time: " + saved);
        });
        // those saved already change again at once and may be saved again: still each of the others has its turn
        Set<net.minecraft.world.level.chunk.LevelChunk> had = new HashSet<>();
        for (int t = 7; t < 19; t++) h.runAfterDelay(t, () -> {
            try {
                ((it.unimi.dsi.fastutil.longs.Long2LongMap) cooldowns.get(map)).clear();
                quiet.run();
                chunks.forEach(c -> c.setUnsaved(true));
                pass.invoke(map, (java.util.function.BooleanSupplier) () -> false);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            for (var c : chunks) if (!c.isUnsaved()) had.add(c);
            quiet.run();
        });
        h.runAfterDelay(19, () -> {
            h.assertTrue(had.size() == 8, "had their turn in twelve ticks: " + had.size());
            h.succeed();
        });
    }
}
