package ua.zentix.incoming.nuclear.world;

import ua.zentix.base.api.WorkClock;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.gametest.StrikeGameTests;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;

/** Controlled worker ownership, without timing-dependent throughput assertions. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RuinLifecycleGameTests {
    private RuinLifecycleGameTests() {}

    @GameTest(template = "range", timeoutTicks = 300, batch = "nuke_lifecycle_pool", skyAccess = true, manualOnly = true)
    public static void resizeKeepsOnePoolAndShutdownTerminatesQueuedFutures(GameTestHelper h) {
        StrikeGameTests.gameSpeed(h);
        RuinWorkers.shutdown();
        int configured = IncomingConfig.SERVER.nukeRuinThreads.get();
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch started = new CountDownLatch(1);
        StrikeGameTests.afterTest(h, () -> {
            release.countDown();
            RuinWorkers.shutdown();
            IncomingConfig.SERVER.nukeRuinThreads.set(configured);
        });
        IncomingConfig.SERVER.nukeRuinThreads.set(1);
        Executor captured = RuinWorkers.executor(RuinWorkers.Priority.FAR);
        Future<?> running = RuinWorkers.submitForTest(() -> {
            started.countDown();
            release.await();
            return null;
        }, RuinWorkers.Priority.FAR);
        Future<?> queued = RuinWorkers.submitForTest(() -> { throw new AssertionError("old queued work ran"); }, RuinWorkers.Priority.FAR);
        int[] stage = {0};
        CountDownLatch secondStarted = new CountDownLatch(1);
        Future<?>[] waiting = {null};
        h.onEachTick(() -> {
            if (stage[0] == 0) {
                if (started.getCount() != 0) return;
                queued.cancel(false);
                h.assertTrue(RuinWorkers.inFlight() == 1, "cancelled queue retained its reservation");
                IncomingConfig.SERVER.nukeRuinThreads.set(2);
                RuinWorkers.executor(RuinWorkers.Priority.SEEN); // apply resize
                // The executor captured BEFORE resize must still accept work in the same lifetime.
                captured.execute(() -> {
                    secondStarted.countDown();
                    try { release.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                });
                stage[0] = 1;
            } else if (stage[0] == 1) {
                if (secondStarted.getCount() != 0) return;
                waiting[0] = RuinWorkers.submitForTest(() -> { throw new AssertionError("shutdown queue ran"); }, RuinWorkers.Priority.FAR);
                RuinWorkers.shutdown();
                h.assertTrue(running.isDone() && queued.isDone() && waiting[0].isCancelled(), "shutdown left unresolved futures");
                try {
                    captured.execute(() -> { throw new AssertionError("old executor resurrected"); });
                    h.fail("closed executor accepted work");
                } catch (RejectedExecutionException expected) {
                    h.assertTrue(RuinWorkers.inFlight() == 0, "late callback changed next-lifetime accounting");
                }
                stage[0] = 2;
                h.succeed();
            }
        });
    }

    @GameTest(template = "range", timeoutTicks = 100, batch = "nuke_lifecycle_layout", skyAccess = true, manualOnly = true)
    public static void detonationNeverJoinsUnfinishedLayout(GameTestHelper h) throws ReflectiveOperationException {
        var level = h.getLevel();
        var prep = new NuclearPrep();
        var d = new ua.zentix.incoming.nuclear.Detonation(123, new net.minecraft.world.phys.Vec3(0, 80, 0),
                65, 1, true, 100, 0, 0, 20000, 42, 0.25f, false, 1);
        Object pending = preparation(prep, 123);
        field(pending, "geometry").set(pending, d);
        var future = new java.util.concurrent.CompletableFuture<Object>() {
            @Override public Object join() { throw new AssertionError("detonation blocked on layout"); }
        };
        field(pending, "layout").set(pending, future);
        h.assertTrue(prep.handOff(level, d, 100) == null, "unfinished layout was handed off");
        h.assertTrue(future.isCancelled(), "unused layout retained its result ownership");
        var clock = WorkClock.counting(1_000_000);
        clock.start(10_000_000);
        prep.tick(level, new ua.zentix.incoming.nuclear.NuclearEvents(), new ScarQueue(), clock);
        h.assertTrue(prep.idle(), "unprepared detonation left a live preparation");
        h.succeed();
    }

    @GameTest(template = "range", timeoutTicks = 100, batch = "nuke_lifecycle_memory", skyAccess = true, manualOnly = true)
    public static void preparationAdmissionCountsOtherStrikesAndDimensions(GameTestHelper h) throws ReflectiveOperationException {
        var level = h.getLevel();
        var other = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        h.assertTrue(other != null, "missing second dimension");
        var first = NuclearWorld.get(level).prep();
        var second = NuclearWorld.get(other).prep();
        long before = NuclearPrep.memory(level);
        Object a = preparation(first, -1001), b = preparation(second, -1002);
        try {
            field(field(a, "plans").get(a), "bytes").setLong(field(a, "plans").get(a), 300L << 20);
            field(field(b, "plans").get(b), "bytes").setLong(field(b, "plans").get(b), 250L << 20);
            h.assertTrue(NuclearPrep.memory(level) == before + (550L << 20), "per-strike/dimension estimates were omitted or buffers duplicated");
            h.assertTrue(NuclearPrep.memory(level) > NuclearPrep.PLANS_CAP, "other dimension bypassed admission cap");
            h.assertTrue(!NuclearWorld.get(level).settleCanAdmit(level), "settlement ignored cross-dimension preparation");
            h.assertTrue(NuclearWorld.get(level).settleMemoryRoom(level) == 0, "settlement ignored shared retained memory");
        } finally {
            preparations(first).remove(a);
            preparations(second).remove(b);
        }
        h.assertTrue(NuclearPrep.memory(level) == before, "released preparations still charged");
        h.succeed();
    }

    /**
     * Settlement yields to a strike still in flight (another dimension's too), not to a detonation's own zone behind
     * the wave: waiting for that stopped settlement for the zone's whole 10-minute hold (500 kt, Silo map, 12.11.2026).
     */
    @GameTest(template = "range", timeoutTicks = 100, batch = "nuke_lifecycle_settle_gate", skyAccess = true, manualOnly = true)
    public static void settlementRunsBesideZoneBehindTheWave(GameTestHelper h) throws ReflectiveOperationException {
        var level = h.getLevel();
        var other = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        h.assertTrue(other != null, "missing second dimension");
        var world = NuclearWorld.get(level);
        h.assertTrue(world.settleCanAdmit(level), "settlement blocked before any preparation");
        Object zone = preparation(world.prep(), -1011);
        Object flying = null;
        try {
            field(zone, "detonation").setInt(zone, 1011);
            h.assertTrue(world.settleCanAdmit(level), "settlement waited for a handed-off zone behind the wave");
            flying = preparation(NuclearWorld.get(other).prep(), -1012);
            h.assertTrue(!world.settleCanAdmit(level), "settlement ignored a strike in flight in another dimension");
            field(flying, "announced").setBoolean(flying, true);
            h.assertTrue(world.settleCanAdmit(level), "settlement waited for a strike whose ruins are ready");
        } finally {
            preparations(world.prep()).remove(zone);
            if (flying != null) preparations(NuclearWorld.get(other).prep()).remove(flying);
        }
        h.succeed();
    }

    @GameTest(template = "range", timeoutTicks = 100, batch = "nuke_lifecycle_detached", skyAccess = true, manualOnly = true)
    @SuppressWarnings("unchecked")
    public static void removedPreparationKeepsUnfinishedReadsCharged(GameTestHelper h) throws ReflectiveOperationException {
        var level = h.getLevel();
        var prep = NuclearWorld.get(level).prep();
        long before = NuclearPrep.memory(level);
        Object old = preparation(prep, -1003);
        var reads = (RuinInbox<Object>) field(old, "reads").get(old);
        var copies = (RuinInbox<Object>) field(field(old, "lods").get(old), "built").get(field(old, "lods").get(old));
        var delayed = reads.expect();
        var delayedCopy = copies.expect();
        long reserved = NuclearPrep.memory(level) - before;
        h.assertTrue(reserved > FrontLods.READ_BYTES, "both reads must be reserved");
        prep.clear(level, new ScarQueue());
        h.assertTrue(prep.idle(), "cancelled preparation still attached");
        h.assertTrue(NuclearPrep.memory(level) == before + reserved, "detached reads disappeared from admission");
        Object next = preparation(prep, -1004);
        try {
            delayed.accept(new Object());
            h.assertTrue(NuclearPrep.memory(level) == before + FrontLods.READ_BYTES, "disk completion did not release exactly its reservation");
            delayedCopy.accept(new Object());
            h.assertTrue(NuclearPrep.memory(level) == before, "front-copy completion retained detached bytes");
            h.assertTrue(reads.poll() == null && copies.poll() == null, "cancelled results became publishable");
        } finally {
            delayed.accept(new Object());
            delayedCopy.accept(new Object());
            preparations(prep).remove(next);
        }
        h.succeed();
    }

    /**
     * A chunk whose mark is not below a detonation's number was ruined by it or by a newer one (the newer detonation's
     * wave reached it first, then it unloaded and came back): the ruin queue does not take it for the older detonation and
     * drops that detonation's prepared plan for it. A plan left behind would keep its zone square behind the wave loaded,
     * waiting for a ruin that never comes, until the zone's 12 000-tick hold ends.
     */
    @GameTest(template = "range", timeoutTicks = 100, batch = "nuke_lifecycle_far", skyAccess = true, manualOnly = true)
    public static void refusedChunkDropsItsPreparedPlan(GameTestHelper h) {
        var level = h.getLevel();
        var chunk = level.getChunkAt(h.absolutePos(new net.minecraft.core.BlockPos(32, 12, 32)));
        long key = chunk.getPos().toLong();
        var events = ua.zentix.incoming.nuclear.NuclearEvents.get(level);
        var g = h.absolutePos(new net.minecraft.core.BlockPos(32, 12, 32));
        var older = new ua.zentix.incoming.nuclear.Detonation(events.nextId(), net.minecraft.world.phys.Vec3.atBottomCenterOf(g), g.getY(), 15, true,
                level.getGameTime(), 0, 0, 20_000, 7, 0.05f, false, ua.zentix.incoming.nuclear.Detonation.OLD_WAVE);
        int newer = events.nextId();
        var plans = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<RuinPlan>();
        plans.put(key, RuinPlan.EMPTY);
        ScarQueue q = new ScarQueue();
        int mark = chunk.getExistingData(ua.zentix.incoming.registry.ModAttachments.CHUNK_SCAR).orElse(0);
        try {
            q.scanLoaded(older, plans);
            chunk.setData(ua.zentix.incoming.registry.ModAttachments.CHUNK_SCAR, newer);
            q.offer(chunk, older);
            h.assertFalse(q.queued(key), "a chunk the newer detonation ruined was queued for the older one");
            h.assertFalse(q.pendingPlan(older.id(), key), "the older detonation's prepared plan stayed for a chunk the queue refused: it holds its zone square");
        } finally {
            q.clear(level);
            chunk.setData(ua.zentix.incoming.registry.ModAttachments.CHUNK_SCAR, mark);
        }
        h.succeed();
    }

    @GameTest(template = "range", timeoutTicks = 100, batch = "nuke_lifecycle_far", skyAccess = true, manualOnly = true)
    @SuppressWarnings("unchecked")
    public static void cancelledFarCopyCannotPublishAfterRefire(GameTestHelper h) throws ReflectiveOperationException {
        var level = h.getLevel();
        var far = FarLods.get(level);
        var pos = new net.minecraft.world.level.ChunkPos(100000, 100000);
        var copy = new net.minecraft.world.level.chunk.ProtoChunk(pos, net.minecraft.world.level.chunk.UpgradeData.EMPTY,
                level, level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME), null);
        var reading = (it.unimi.dsi.fastutil.longs.LongOpenHashSet) field(far, "reading").get(far);
        var queue = (java.util.Queue<Object>) field(far, "built").get(far);
        Class<?> type = Class.forName(FarLods.class.getName() + "$Completion");
        var ctor = type.getDeclaredConstructor(FarLods.Built.class, long.class);
        ctor.setAccessible(true);
        long epoch = field(far, "generation").getLong(far), sent = far.stats()[0];
        reading.add(pos.toLong());
        far.clear(level);
        h.assertTrue(reading.contains(pos.toLong()), "cancel released an unfinished read");
        // A new request at the same coordinate waits behind the cancelled read.
        var again = (it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap) field(far, "again").get(far);
        again.put(pos.toLong(), (byte) 1);
        queue.add(ctor.newInstance(new FarLods.Built(pos.toLong(), copy, true, false, null), epoch));
        var tick = FarLods.class.getDeclaredMethod("tick", net.minecraft.server.level.ServerLevel.class);
        tick.setAccessible(true);
        ua.zentix.incoming.compat.DhUpdates.testSink(level, (l, c) -> h.fail("cancelled copy reached LOD sink"));
        try {
            tick.invoke(far, level);
            h.assertTrue(!reading.contains(pos.toLong()), "old completion did not release its read slot");
            h.assertTrue(far.stats()[0] == sent, "cancelled copy was offered for publication");
        } finally {
            far.clear(level);
            ua.zentix.incoming.compat.DhUpdates.testSink(level, null);
        }
        h.succeed();
    }

    /** A chunk whose ruins the players far away were already given keeps out of their far picture while it still stands, and goes into it with its ruins. */
    @GameTest(template = "range", timeoutTicks = 100, batch = "nuke_lifecycle_shown", skyAccess = true, manualOnly = true)
    public static void standingChunkWaitsForItsRuins(GameTestHelper h) throws ReflectiveOperationException {
        var level = h.getLevel();
        var prep = NuclearWorld.get(level).prep();
        var pos = new net.minecraft.world.level.ChunkPos(h.absolutePos(net.minecraft.core.BlockPos.ZERO));
        var other = new net.minecraft.world.level.ChunkPos(pos.x + 1, pos.z);
        Object flying = preparation(prep, 987_654);
        ((it.unimi.dsi.fastutil.longs.LongOpenHashSet) field(field(flying, "far").get(flying), "asked").get(field(flying, "far").get(flying))).add(pos.toLong());
        var sent = new java.util.ArrayList<net.minecraft.world.level.ChunkPos>();
        ua.zentix.incoming.compat.DhUpdates.testSink(level, (l, c) -> sent.add(c.getPos()));
        boolean held = NuclearWorld.get(level).shownRuined(pos.toLong()), free = NuclearWorld.get(level).shownRuined(other.toLong());
        // over: its burst has nothing left to write here
        field(flying, "detonation").setInt(flying, 987_654);
        boolean after = NuclearWorld.get(level).shownRuined(pos.toLong());
        field(flying, "detonation").setInt(flying, -1);
        ua.zentix.incoming.compat.DhUpdates.mark(level, pos, level.getGameTime());
        ua.zentix.incoming.compat.DhUpdates.mark(level, other, level.getGameTime());
        Runnable end = () -> {
            preparations(prep).remove(flying);
            ua.zentix.incoming.compat.DhUpdates.testSink(level, null);
        };
        h.assertTrue(held && !free && !after, "shown ruined: " + held + ", the one beside it " + free + ", after its burst " + after);
        // within this tick: the next one drops a preparation whose strike nobody ordered
        var tick = ua.zentix.incoming.compat.DhUpdates.class.getDeclaredMethod("tick", net.minecraft.server.level.ServerLevel.class);
        tick.setAccessible(true);
        tick.invoke(level.getData(ua.zentix.incoming.registry.ModAttachments.DH_UPDATES), level);
        boolean waits = sent.contains(other) && !sent.contains(pos);
        if (!waits) end.run();
        h.assertTrue(waits, "sent while its ruins were on the way: " + sent);
        h.runAfterDelay(30, () -> {
            boolean good = sent.contains(pos);
            end.run();
            h.assertTrue(good, "not sent once no ruins were on the way");
            h.succeed();
        });
    }

    /** The flash changes a whole view, the wave changes it again within seconds: a chunk is written down once, with its ruins, and nothing else waits for that. */
    @GameTest(template = "range", timeoutTicks = 400, batch = "nuke_lifecycle_save", skyAccess = true, manualOnly = true)
    public static void aChunkIsNotSavedBeforeItsRuins(GameTestHelper h) throws ReflectiveOperationException {
        var level = h.getLevel();
        var scars = NuclearWorld.get(level).scars();
        var pos = new net.minecraft.world.level.ChunkPos(h.absolutePos(net.minecraft.core.BlockPos.ZERO));
        var chunk = level.getChunk(pos.x, pos.z);
        var beside = level.getChunk(pos.x + 1, pos.z);
        var job = Class.forName(ScarQueue.class.getName() + "$Job").getDeclaredConstructor(long.class, boolean.class);
        job.setAccessible(true);
        @SuppressWarnings("unchecked")
        var jobs = (it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<Object>) field(scars, "jobs").get(scars);
        Object ruins = job.newInstance(pos.toLong(), false);
        var wave = field(ruins, "wave");
        jobs.put(pos.toLong(), ruins);
        // short of time a pass saves one chunk a tick, and others wait too: each question stands until its chunk had its turn
        chunk.setUnsaved(true);
        beside.setUnsaved(true);
        h.startSequence()
                // a wave some seconds off
                .thenExecute(() -> wave(wave, ruins, level.getGameTime() + ScarQueue.UNSAVED_BEFORE - 20))
                .thenWaitUntil(() -> h.assertTrue(saved(level, beside), "the chunk beside it is not saved"))
                .thenExecuteAfter(5, () -> {
                    h.assertTrue(!saved(level, chunk), "burnt chunk not kept for its ruins");
                    // what a kill would leave on the disk is no more marked than this: its ruins come as it loads
                    h.assertTrue(!chunk.hasData(ua.zentix.incoming.registry.ModAttachments.CHUNK_SCAR), "marked as ruined before its ruins");
                    // what is built there with the wave a minute off must reach the disk
                    wave(wave, ruins, level.getGameTime() + 1200);
                })
                .thenWaitUntil(() -> h.assertTrue(saved(level, chunk), "not saved with its wave a minute off"))
                .thenExecute(() -> {
                    chunk.setUnsaved(true);
                    wave(wave, ruins, level.getGameTime() - ScarQueue.UNSAVED_AFTER - 1);
                })
                .thenWaitUntil(() -> h.assertTrue(saved(level, chunk), "not saved with its ruins behind time"))
                .thenExecute(() -> jobs.remove(pos.toLong()))
                .thenSucceed();
    }

    private static void wave(java.lang.reflect.Field wave, Object job, long at) {
        try {
            wave.setLong(job, at);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Vanilla's own pass over changed chunks, asked again without its ten seconds between two savings of one chunk. */
    private static boolean saved(net.minecraft.server.level.ServerLevel level, net.minecraft.world.level.chunk.LevelChunk chunk) {
        if (!chunk.isUnsaved()) return true;
        try {
            var map = level.getChunkSource().chunkMap;
            ((it.unimi.dsi.fastutil.longs.Long2LongMap) field(map, "chunkSaveCooldowns").get(map)).clear();
            map.getVisibleChunkIfPresent(chunk.getPos().toLong()).refreshAccessibility();
            var pass = net.minecraft.server.level.ChunkMap.class.getDeclaredMethod("processUnloads", java.util.function.BooleanSupplier.class);
            pass.setAccessible(true);
            pass.invoke(map, (java.util.function.BooleanSupplier) () -> true);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return !chunk.isUnsaved();
    }

    // Test-only fixture injection: delayed completion and estimated byte counts without a large world/allocation.
    private static Object preparation(NuclearPrep prep, int id) throws ReflectiveOperationException {
        Class<?> type = Class.forName(NuclearPrep.class.getName() + "$Prep");
        var ctor = type.getDeclaredConstructor(int.class, long.class, java.util.function.LongConsumer.class);
        ctor.setAccessible(true);
        var reads = (java.util.concurrent.atomic.AtomicLong) field(prep, "readBytes").get(prep);
        Object value = ctor.newInstance(id, 100L, (java.util.function.LongConsumer) reads::addAndGet);
        preparations(prep).add(value);
        return value;
    }

    @SuppressWarnings("unchecked")
    private static java.util.List<Object> preparations(NuclearPrep prep) {
        try {
            return (java.util.List<Object>) field(prep, "preps").get(prep);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static java.lang.reflect.Field field(Object value, String name) throws ReflectiveOperationException {
        var field = value.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
