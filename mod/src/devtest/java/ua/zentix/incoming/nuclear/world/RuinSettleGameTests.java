package ua.zentix.incoming.nuclear.world;

import ua.zentix.base.api.WorkClock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.gametest.StrikeGameTests;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.registry.ModAttachments;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RuinSettleGameTests {
    private RuinSettleGameTests() {}

    /** Isolate older ticket-order tests whose fixture deliberately keeps an existing neighbor unloaded. */
    public static void manualLoadingOnly(ServerLevel level, int detonation) {
        RuinProgress progress = RuinProgress.get(level);
        RuinProgress.Pass pass = progress.pass(detonation);
        pass.cursor = Long.MAX_VALUE;
        pass.complete = true;
        pass.pending.clear();
        progress.setDirty();
    }

    /** Model a restarted scan with only this already-queued chunk still unconfirmed on disk. */
    public static void resumeOnly(ServerLevel level, int detonation, ChunkPos chunk) {
        RuinProgress progress = RuinProgress.get(level);
        RuinProgress.Pass pass = progress.pass(detonation);
        pass.cursor = Long.MAX_VALUE;
        pass.complete = true;
        pass.pending.add(chunk.toLong());
        progress.setDirty();
    }

    /** Real disk-only chunk outside 5 psi: neither a player nor a LOD client ever brings it into memory. */
    @GameTest(template = "range", batch = "nuke_settle_disk", timeoutTicks = 2400, skyAccess = true, manualOnly = true)
    public static void oldDiskChunkGetsPlannedRuinsWithoutPlayers(GameTestHelper h) {
        coldPatchFixtureMovesOn(h);
        diskPass(h, false);
    }

    /** Restart while the scan cursor has advanced but the chunk's new scar has not reached disk. */
    @GameTest(template = "range", batch = "nuke_settle_restart", timeoutTicks = 2400, skyAccess = true, manualOnly = true)
    public static void restartRetainsUnconfirmedChunks(GameTestHelper h) {
        diskPass(h, true);
    }

    /**
     * The disk fixture's chunk with its detonation 48 blocks west and the plan expected on disk. Over the chunk the
     * unoccluded fluence is 2.2–4.4 cal/cm² and the incident overpressure 1.7–2.6 psi: only the short grass can burn
     * (median {@link RuinPlanner#PLANT_Q} cal/cm²); turf burns from {@link RuinPlanner#BURN_Q}, strips from
     * {@link RuinPlanner#STRIP_PSI} psi. Whether a tuft burns follows the seeded world noise under it plus coordinate
     * grain, so with the GameTest world's seed 0 about 0.15 % of chunk positions leave no ground trace (sampled over
     * random GameTest positions; chunk 546202, 801466: {@link RuinSettleGameTests#coldPatchFixtureMovesOn}).
     */
    record DiskFixture(ChunkPos target, LevelChunk source, CompoundTag before, Detonation d, RuinPlan plan,
                       LevelChunkSection[] expected, int trace) {
        static final int GROUND = 64;

        static DiskFixture at(ServerLevel level, ChunkPos target, int id) {
            return at(level, target, new Detonation(id, new Vec3(target.getMiddleBlockX() - 48, GROUND + 1, target.getMiddleBlockZ()),
                    GROUND + 1, 7, true, level.getGameTime() - 10000, 0, 0, 20000, 42, 0.03f, false, 1, 0, false));
        }

        /** The fixture chunk at {@code target} under detonation {@code d}. */
        static DiskFixture at(ServerLevel level, ChunkPos target, Detonation d) {
            LevelChunk source = fixture(level, target, GROUND);
            CompoundTag before = ChunkSerializer.write(level, source);
            RuinContext ctx = new RuinContext(level, d);
            ctx.putDisk(level, DiskShots.parse(level, target, before));
            RuinContext.Grid grid = ctx.cachedGridForTest(level, target);
            RuinPlan plan = RuinPlanner.finish(grid, Collapse.solve(grid));
            LevelChunkSection[] expected = plan.testAppliedCopy(level, source);
            return new DiskFixture(target, source, before, d, plan, expected, trace(source, expected));
        }

        /**
         * The first chunk eastward from {@code from} whose plan leaves a ground trace: the check is the pass, not the
         * noise under one position (as {@code BlastGameTests.layPosts} takes measurable posts).
         */
        static DiskFixture traced(ServerLevel level, ChunkPos from, int id) {
            for (int i = 0; i < 16; i++) {
                DiskFixture f = at(level, new ChunkPos(from.x + i, from.z), id);
                if (f.trace > 0) return f;
            }
            throw new IllegalStateException("no chunk with a ground trace in 16 east of " + from);
        }

        /** Grass and short grass the plan changes. */
        static int trace(LevelChunk source, LevelChunkSection[] sections) {
            int trace = 0;
            for (int s = 0; s < sections.length; s++) {
                for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    var was = source.getSections()[s].getBlockState(x, y, z);
                    if (sections[s].getBlockState(x, y, z) != was && (was.is(Blocks.GRASS_BLOCK) || was.is(Blocks.SHORT_GRASS))) trace++;
                }
            }
            return trace;
        }
    }

    /**
     * The cold-patch chunk has no trace, and the disk fixture takes its east neighbour, which has one: a planner change
     * that loses the trace there is caught here, not skipped by the selection.
     */
    private static void coldPatchFixtureMovesOn(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos cold = new ChunkPos(546202, 801466), next = new ChunkPos(cold.x + 1, cold.z);
        DiskFixture bare = DiskFixture.at(level, cold, Integer.MAX_VALUE);
        h.assertTrue(bare.plan.changedBlocks() > 0 && bare.trace == 0,
                "the cold-patch chunk is no longer bare: " + bare.plan.changedBlocks() + " changes, trace " + bare.trace);
        DiskFixture picked = DiskFixture.traced(level, cold, Integer.MAX_VALUE);
        h.assertTrue(picked.target.equals(next) && picked.trace > 0,
                "the fixture took " + picked.target + " with trace " + picked.trace + ", not the traced neighbour " + next);
    }

    private static void diskPass(GameTestHelper h, boolean restart) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = h.getLevel();
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        NuclearEvents events = NuclearEvents.get(level);
        DiskFixture fixture = DiskFixture.traced(level, new ChunkPos(pad.x + 200, pad.z + 200), events.nextId());
        ChunkPos target = fixture.target;
        LevelChunk source = fixture.source;
        Detonation d = fixture.d;
        LevelChunkSection[] expected = fixture.expected;
        ua.zentix.incoming.util.RegionFiles.write(level, target, fixture.before);
        h.assertTrue(NuclearTickets.inMemory(level, target.toLong()) == null, "fixture loaded into world");
        h.assertTrue(NuclearPrep.horizontal(target, d) > NuclearPrep.heavyRadius(d), "fixture is inside heavy zone");
        h.assertTrue(ScarQueue.inRange(target, d), "fixture is outside ruin radius");
        h.assertTrue(fixture.plan.changedBlocks() > 0, "fixture has no planned changes");
        // As in a 3.10.3 save: retained event, with no settlement data and no live onDetonation call.
        events.past().add(d);
        events.setDirty();
        RuinProgress progress = RuinProgress.get(level);
        RuinProgress.Pass p = progress.pass(d.id());
        h.assertTrue(p.cursor == 0 && p.pending.isEmpty(), "old event already has settlement progress");
        StrikeGameTests.afterTest(h, () -> {
            events.past().remove(d);
            events.setDirty();
            NuclearWorld.get(level).clear(level);
        });
        long started = System.nanoTime();
        long[] nanos = {0, 0};
        boolean[] restarted = {!restart};
        @SuppressWarnings({"unchecked", "rawtypes"})
        CompletableFuture<Optional<CompoundTag>>[] reading = new CompletableFuture[1];
        int[] spareTicks = {0};
        var map = level.getChunkSource().chunkMap;
        long key = target.toLong();
        h.onEachTick(() -> {
            // The pass confirms a chunk by its saved scar, so the released chunk must unload and save. Vanilla unloads
            // only in spare tick time, which game-speed pacing can take whole: once the target is queued to drop, give
            // it a bounded pass, as a live server's idle time would (an unconditional true could spin on generation
            // holders). Only then: the extra cache tick also ages timed tickets.
            if (map.toDrop.contains(key) || map.pendingUnloads.containsKey(key)) {
                int[] opportunities = {256};
                level.getChunkSource().tick(() -> opportunities[0]-- > 0, false);
                spareTicks[0]++;
            }
            long[] costs = NuclearWorld.get(level).lastNanos();
            long tick = java.util.Arrays.stream(costs).sum();
            nanos[0] += tick;
            nanos[1] = Math.max(nanos[1], tick);
            if (!restarted[0] && p.pending.contains(target.toLong())) {
                // Reconstruct exactly the saved progress; discard all unsaved work and tickets as shutdown does.
                CompoundTag saved = progress.save(new CompoundTag(), level.registryAccess());
                RuinProgress restored = RuinProgress.load(saved, level.registryAccess());
                h.assertTrue(restored.pass(d.id()).cursor == p.cursor && restored.pass(d.id()).pending.contains(target.toLong()),
                        "restart lost cursor or unconfirmed chunk");
                NuclearWorld.get(level).clear(level);
                level.getDataStorage().set("incoming_ruin_settle", restored);
                level.setData(ModAttachments.NUCLEAR_WORLD, new NuclearWorld());
                restarted[0] = true;
            }
            if (reading[0] == null) reading[0] = level.getChunkSource().chunkMap.read(target);
            if (!reading[0].isDone()) return;
            CompoundTag saved = reading[0].join().orElseThrow();
            reading[0] = null;
            if (saved.getCompound(AttachmentHolder.ATTACHMENTS_NBT_KEY).getInt("incoming:chunk_scar") < d.id()) return;
            h.assertTrue(restarted[0], "restart case was not exercised");
            DiskShots.Sections result = DiskShots.parseSections(DiskShots.Format.of(level), target, saved);
            h.assertTrue(result.skip() == null, "saved chunk cannot be parsed: " + result.skip());
            int changes = 0;
            for (int s = 0; s < expected.length; s++) {
                for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    var want = expected[s].getBlockState(x, y, z);
                    var got = result.sections()[s].getBlockState(x, y, z);
                    h.assertTrue(got == want, "saved plan mismatch at section " + s + ", " + x + "," + y + "," + z + ": " + got + " != " + want);
                    if (got != source.getSections()[s].getBlockState(x, y, z)) changes++;
                }
            }
            h.assertTrue(changes > 0, "saved chunk is unchanged");
            h.assertTrue(DiskFixture.trace(source, result.sections()) > 0, "saved chunk has no ground trace");
            // the settlement itself confirms the saved scar: the chunk unloaded and left its pending set
            if (map.getVisibleChunkIfPresent(key) != null || map.pendingUnloads.containsKey(key)
                    || RuinProgress.get(level).pass(d.id()).pending.contains(key)) return;
            Incoming.LOG.info("SETTLEBENCH restart={} chunks=1 changed={} wallMs={} nuclearTotalMs={} nuclearMaxMs={} spareTicks={}",
                    restart, changes, (System.nanoTime() - started) / 1_000_000, nanos[0] / 1_000_000.0, nanos[1] / 1_000_000.0, spareTicks[0]);
            h.succeed();
        });
    }

    /**
     * An operator's clear while the wave is still inside the ruin zone (the settlement pass has not started: it waits for
     * the wave to cross the whole zone): the saved chunk the wave had reached still gets its ruins on disk, the one it had
     * not reached stays as it was, also when loaded later. With {@code restart}, the server restarts mid-pass and the cut
     * comes back from the save.
     */
    @GameTest(template = "range", batch = "nuke_clear_settle", timeoutTicks = 2400, skyAccess = true, manualOnly = true)
    public static void clearKeepsReachedRuinsSettling(GameTestHelper h) {
        clearedPass(h, false);
    }

    @GameTest(template = "range", batch = "nuke_clear_settle_restart", timeoutTicks = 2400, skyAccess = true, manualOnly = true)
    public static void clearedRuinsSettleAfterRestart(GameTestHelper h) {
        clearedPass(h, true);
    }

    /**
     * {@code fires_per_detonation} counts one detonation's fires to the end of its ruins: over an operator's clear, after which they go on
     * being placed and lit, over a restart (the save), and over the counters' minute; a detonation forgotten in its time keeps no counter.
     */
    @GameTest(template = "range", batch = "nuke_clear_fires", timeoutTicks = 100, skyAccess = true, manualOnly = true)
    public static void clearedDetonationKeepsItsFireCount(GameTestHelper h) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = h.getLevel();
        StrikeGameTests.afterTest(h, () -> NuclearStrikes.resetForTest(level));
        NuclearEvents events = NuclearEvents.get(level);
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        Detonation d = DiskFixture.traced(level, new ChunkPos(pad.x + 340, pad.z + 260), events.nextId()).d;
        events.add(d, level);
        ScarQueue scars = NuclearWorld.get(level).scars();
        ColumnScar.Budget count = scars.budget(level, d);
        h.assertTrue(count.ignites, "the detonation lights no fires: nothing is proven");
        for (int i = 0; i < 7; i++) count.lit();
        scars.retainBudgets(events);
        h.assertValueEqual(scars.budget(level, d).fires, 7, "fires counted for a live detonation");
        h.assertValueEqual(NuclearEvents.readBackForTest(level).fires(d.id()), 7, "fires counted for a live detonation after a restart");
        scars.clear(level);
        h.assertValueEqual(scars.budget(level, d).fires, 7, "fires a new queue goes on from");
        ua.zentix.incoming.strike.StandDown.clearAll(level.getServer(), true, "check: fire count over a clear");
        h.assertTrue(events.cleared(d.id()) != null, "the clear forgot the detonation");
        h.assertValueEqual(scars.budget(level, d).fires, 7, "fires counted after the clear");
        scars.retainBudgets(events);
        h.assertTrue(scars.budget(level, d).ignites, "a cleared detonation's ruins light no fires");
        h.assertValueEqual(scars.budget(level, d).fires, 7, "fires counted a minute after the clear");
        h.assertValueEqual(NuclearEvents.readBackForTest(level).fires(d.id()), 7, "fires counted after the clear and a restart");
        events.resetForTest();
        scars.retainBudgets(events);
        h.assertValueEqual(scars.budget(level, d).fires, 0, "the counter of a forgotten detonation");
        h.assertValueEqual(events.fires(d.id()), 0, "the saved count of a forgotten detonation");
        h.succeed();
    }

    /** Runs of {@link #clearedPass} so far: each its own place. */
    private static final java.util.concurrent.atomic.AtomicInteger CLEARED_RUNS = new java.util.concurrent.atomic.AtomicInteger();

    private static void clearedPass(GameTestHelper h, boolean restart) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = h.getLevel();
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        NuclearEvents events = NuclearEvents.get(level);
        int id = events.nextId();
        // each run its own place, 64 chunks apart (zone about 8 chunks around, the far chunk up to 16 east): repeated copies
        // (-PgametestRepeat) sit on platforms 4 chunks apart, and a copy's settlement loaded an earlier copy's fixture chunk
        // on disk inside its zone and waited for it past the timeout (1 of 40)
        DiskFixture probe = DiskFixture.traced(level, new ChunkPos(pad.x + (restart ? 300 : 260), pad.z + 260 + 64 * CLEARED_RUNS.getAndIncrement()), id);
        Detonation geometry = probe.d;
        // the far chunk: east, inside the ruin zone, at least four chunks beyond the near one, with planned changes
        DiskFixture far = null;
        for (int k = 16; k >= 4 && far == null; k--) {
            ChunkPos pos = new ChunkPos(probe.target.x + k, probe.target.z);
            if (!ScarQueue.inRange(pos, geometry)) continue;
            DiskFixture f = DiskFixture.at(level, pos, geometry);
            if (f.plan.changedBlocks() > 0) far = f;
        }
        if (far == null) throw new IllegalStateException("no ruined chunk 4–16 east of " + probe.target + " in the ruin zone");
        long now = level.getGameTime();
        // wave arrival after the burst
        long nearTicks = ScarQueue.due(geometry, probe.target) - geometry.gameTime(), farTicks = ScarQueue.due(geometry, far.target) - geometry.gameTime();
        // the clear runs in this tick, so a few ticks between the arrivals place it exactly between them
        h.assertTrue(farTicks - nearTicks >= 4, "the wave reaches the far chunk only " + (farTicks - nearTicks) + " ticks after the near one");
        // the wave between the two chunks at the clear (a detonation's ruin plans do not depend on its time)
        Detonation d = new Detonation(id, geometry.burst(), geometry.groundY(), geometry.yieldKt(), true,
                now - (nearTicks + farTicks) / 2,
                0, 0, 20000, 42, geometry.scale(), false, geometry.wave(), 0, false);
        DiskFixture near = DiskFixture.at(level, probe.target, d);
        DiskFixture beyond = DiskFixture.at(level, far.target, d);
        h.assertTrue(ScarQueue.due(d, near.target) - ScarQueue.EARLY <= now && ScarQueue.due(d, beyond.target) - ScarQueue.EARLY > now,
                "the wave is not between the chunks at the clear");
        ua.zentix.incoming.util.RegionFiles.write(level, near.target, near.before);
        ua.zentix.incoming.util.RegionFiles.write(level, beyond.target, beyond.before);
        h.assertTrue(NuclearTickets.inMemory(level, near.target.toLong()) == null && NuclearTickets.inMemory(level, beyond.target.toLong()) == null,
                "fixture loaded into world");
        java.util.List<ua.zentix.incoming.api.NuclearRuinsSettledEvent> done = new java.util.concurrent.CopyOnWriteArrayList<>();
        java.util.function.Consumer<ua.zentix.incoming.api.NuclearRuinsSettledEvent> listener = e -> {
            if (e.getDetonationId() == d.id() && e.getDimension() == level.dimension()) done.add(e);
        };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(listener);
        StrikeGameTests.afterTest(h, () -> {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(listener);
            NuclearStrikes.resetForTest(level);
        });
        events.add(d, level);
        ua.zentix.incoming.strike.StandDown.clearAll(level.getServer(), true, "check: operator clear mid-wave");
        h.assertTrue(events.detonations().isEmpty() && events.past().isEmpty(), "the clear did not end the detonation's aftermath");
        h.assertTrue(events.cleared(d.id()) != null && events.cleared(d.id()).until() == now, "the clear forgot the ruins its wave had reached");
        h.assertTrue(listed(level, d.id()) != null && listed(level, d.id()).cleared(), "status does not list the cleared ruins: " + listed(level, d.id()));
        h.assertTrue(ua.zentix.incoming.strike.StandDown.clearedMessage(level.getServer(), 1, true).getSiblings().stream()
                        .anyMatch(c -> c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals("incoming.cleared.ruins")),
                "the clear's message does not say ruins keep settling");

        var map = level.getChunkSource().chunkMap;
        long key = near.target.toLong();
        boolean[] restarted = {!restart}, loadedFar = {false};
        long[] farLoadedAt = {0};
        @SuppressWarnings({"unchecked", "rawtypes"})
        CompletableFuture<Optional<CompoundTag>>[] reading = new CompletableFuture[1], farReading = new CompletableFuture[1];
        h.onEachTick(() -> {
            // the released chunk must unload and save (see diskPass)
            if (map.toDrop.contains(key) || map.pendingUnloads.containsKey(key)) {
                int[] opportunities = {256};
                level.getChunkSource().tick(() -> opportunities[0]-- > 0, false);
            }
            h.assertTrue(loadedFar[0] || NuclearTickets.inMemory(level, beyond.target.toLong()) == null,
                    "the settlement loaded the chunk the wave had not reached");
            RuinProgress progress = RuinProgress.get(level);
            RuinProgress.Pass p = progress.pass(d.id());
            if (!restarted[0] && p.pending.contains(key)) {
                // restart: saved progress and nuclear events read back, unsaved work and tickets dropped as at shutdown
                RuinProgress back = RuinProgress.load(progress.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
                NuclearEvents events2 = NuclearEvents.readBackForTest(level);
                h.assertTrue(events2.cleared(d.id()) != null && events2.cleared(d.id()).until() == now, "the cut did not survive the save");
                NuclearWorld.get(level).clear(level);
                level.getDataStorage().set("incoming_ruin_settle", back);
                level.getDataStorage().set(Incoming.MOD_ID + "_nuclear", events2);
                level.setData(ModAttachments.NUCLEAR_WORLD, new NuclearWorld());
                restarted[0] = true;
                return;
            }
            if (loadedFar[0]) {
                // a later load of the unreached chunk queues no ruins
                LevelChunk chunk = level.getChunk(beyond.target.x, beyond.target.z);
                h.assertTrue(chunk.getExistingData(ModAttachments.CHUNK_SCAR).orElse(0) < d.id(), "the unreached chunk got ruins on load");
                h.assertFalse(NuclearWorld.get(level).scars().pending(d.id()), "the unreached chunk is queued for ruins on load");
                if (level.getGameTime() - farLoadedAt[0] < 40) return;
                h.assertTrue(identical(chunk.getSections(), beyond.source.getSections()), "the unreached chunk changed after loading");
                h.assertValueEqual(done.size(), 1, "NuclearRuinsSettledEvent posts");
                h.succeed();
                return;
            }
            if (reading[0] == null) reading[0] = map.read(near.target);
            if (!reading[0].isDone()) return;
            CompoundTag saved = reading[0].join().orElseThrow();
            reading[0] = null;
            if (saved.getCompound(AttachmentHolder.ATTACHMENTS_NBT_KEY).getInt("incoming:chunk_scar") < d.id()) return;
            h.assertTrue(restarted[0], "restart case was not exercised");
            DiskShots.Sections result = DiskShots.parseSections(DiskShots.Format.of(level), near.target, saved);
            h.assertTrue(result.skip() == null, "saved chunk cannot be parsed: " + result.skip());
            // cleared while live, the detonation lights its ruins' fires as without the clear
            h.assertTrue(identical(result.sections(), near.plan.testAppliedCopy(level, near.source)),
                    "the reached chunk's saved ruins differ from its plan");
            if (map.getVisibleChunkIfPresent(key) != null || map.pendingUnloads.containsKey(key) || p.pending.contains(key) || !p.complete) return;
            if (farReading[0] == null) farReading[0] = map.read(beyond.target);
            if (!farReading[0].isDone()) return;
            CompoundTag far2 = farReading[0].join().orElseThrow();
            h.assertTrue(far2.getCompound(AttachmentHolder.ATTACHMENTS_NBT_KEY).getInt("incoming:chunk_scar") < d.id(), "the unreached chunk has ruins on disk");
            DiskShots.Sections untouched = DiskShots.parseSections(DiskShots.Format.of(level), beyond.target, far2);
            h.assertTrue(untouched.skip() == null && identical(untouched.sections(), beyond.source.getSections()), "the unreached chunk changed on disk");
            Incoming.LOG.info("CLEARSETTLE restart={} cut at tick {} of wave arrivals {} (reached) and {} (not reached): settled {} of {} positions, unreached chunk intact",
                    restart, now - d.gameTime(), ScarQueue.due(d, near.target) - d.gameTime(), ScarQueue.due(d, beyond.target) - d.gameTime(),
                    p.total - p.pending.size(), p.total);
            h.assertTrue(listed(level, d.id()) == null, "status still lists settled ruins: " + listed(level, d.id()));
            loadedFar[0] = true;
            farLoadedAt[0] = level.getGameTime();
        });
    }

    /** Detonation {@code id}'s ruins in the status list ({@link NuclearWorld#settling}), or null. */
    private static NuclearWorld.Settling listed(ServerLevel level, int id) {
        return NuclearWorld.get(level).settling(level).stream().filter(r -> r.detonation() == id).findFirst().orElse(null);
    }

    /** Same block states in every section. */
    private static boolean identical(LevelChunkSection[] a, LevelChunkSection[] b) {
        if (a.length != b.length) return false;
        for (int s = 0; s < a.length; s++) {
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                if (a[s].getBlockState(x, y, z) != b[s].getBlockState(x, y, z)) return false;
            }
        }
        return true;
    }

    /** Unchanged neighbors are finished too: they must not pin old city plans for the whole zone. */
    @GameTest(template = "range", batch = "nuke_settle_empty", timeoutTicks = 100, skyAccess = true, manualOnly = true)
    public static void emptyPlansReleaseSurroundingOldBlocks(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos center = new ChunkPos(10000, 10000);
        Detonation d = new Detonation(NuclearEvents.get(level).nextId(),
                new Vec3(center.getMiddleBlockX() - 48, 65, center.getMiddleBlockZ()),
                65, 7, true, -10000, 0, 0, 20000, 42, 0.03f, false, 1);
        RuinContext ctx = NuclearWorld.get(level).ruins(level, d, level.getGameTime());
        LevelChunk source = fixture(level, center, 64);
        ctx.putDisk(level, DiskShots.parse(level, center, ChunkSerializer.write(level, source)));
        RuinContext.Grid grid = ctx.cachedGridForTest(level, center);
        RuinPlan plan = RuinPlanner.finish(grid, Collapse.solve(grid));
        h.assertTrue(plan.changedBlocks() > 0, "fixture needs a nonempty retained plan");
        ctx.applied(source, plan, new short[256]);
        h.assertTrue(ctx.applied(center.toLong()).plan() != null, "plan was not retained");
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            if (x == 0 && z == 0) continue;
            RuinPlan.EMPTY.apply(level, new LevelChunk(level, new ChunkPos(center.x + x, center.z + z)), d, null);
        }
        h.assertTrue(ctx.applied(center.toLong()).plan() == null,
                "empty neighbors pin old plan despite the entire window being settled");
        NuclearWorld.get(level).clear(level);
        h.succeed();
    }

    /** Evicting a re-readable snapshot preserves the old-world data needed to reconstruct neighboring ruins. */
    @GameTest(template = "range", batch = "nuke_settle_cache", timeoutTicks = 100, skyAccess = true, manualOnly = true)
    public static void snapshotTrimKeepsOriginalBlocksAndUsesWorkClock(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos center = new ChunkPos(12000, 12000);
        Detonation d = new Detonation(NuclearEvents.get(level).nextId(),
                new Vec3(center.getMiddleBlockX() - 48, 65, center.getMiddleBlockZ()),
                65, 7, true, -10000, 0, 0, 20000, 42, 0.03f, false, 1);
        RuinContext ctx = NuclearWorld.get(level).ruins(level, d, level.getGameTime());
        LevelChunk source = fixture(level, center, 64);
        var before = ChunkSerializer.write(level, source);
        ctx.putDisk(level, DiskShots.parse(level, center, before));
        var grid = ctx.cachedGridForTest(level, center);
        var plan = RuinPlanner.finish(grid, Collapse.solve(grid));
        h.assertTrue(plan.changedBlocks() > 0, "fixture has no changes");
        LevelChunkSection[] ruined = plan.testAppliedCopy(level, source);
        for (int i = 0; i < ruined.length; i++) source.getSections()[i] = ruined[i];
        ctx.applied(source, plan, new short[256]);
        WorkClock clock = WorkClock.counting(1_000_000);
        clock.start(1_000_000);
        ctx.trimShots(Long.MAX_VALUE, clock);
        h.assertTrue(clock.usedThisTickNanos() <= 1_000_000 && !ctx.hasShot(center.toLong()), "trim bypassed budget or kept cold snapshot");
        // kept as old blocks only (RuinPlan.oldBlocks): positions and their original states
        RuinPlan kept = ctx.applied(center.toLong()).plan();
        h.assertTrue(kept != null && kept.changedBlocks() == plan.changedBlocks(), "trim discarded original block deltas");
        ctx.putDisk(level, DiskShots.parse(level, center, ChunkSerializer.write(level, source)));
        var rebuilt = ctx.cachedGridForTest(level, center);
        // Re-read ruined blocks must reconstruct exactly the original snapshot through the retained delta.
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 64; y < 70; y++)
            h.assertTrue(rebuilt.at(0, 0).get(x, y, z) == grid.at(0, 0).get(x, y, z), "trim changed original world at " + x + "," + y + "," + z);
        NuclearWorld.get(level).clear(level);
        h.succeed();
    }

    /** Disk windows arrive in batches; eviction must preserve them before a worker can be submitted. */
    @GameTest(template = "range", batch = "nuke_settle_window", timeoutTicks = 400, skyAccess = true, manualOnly = true)
    public static void snapshotTrimProtectsIncompleteDiskWindows(GameTestHelper h) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = h.getLevel();
        ChunkPos center = new ChunkPos(14000, 14000);
        Detonation d = new Detonation(NuclearEvents.get(level).nextId(),
                new Vec3(center.getMiddleBlockX(), 65, center.getMiddleBlockZ()),
                65, 7, true, -10000, 0, 0, 20000, 42, 0.03f, false, 1);
        RuinContext ctx = new RuinContext(level, d);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            ChunkPos pos = new ChunkPos(center.x + x, center.z + z);
            CompoundTag tag = ChunkSerializer.write(level, fixture(level, pos, 64));
            tag.remove("Heightmaps"); // a map from an editor: they are primed where the chunk is read
            // two rows are here before the rest is asked for: a window in part
            if (z < 0) ctx.putDisk(level, DiskShots.parse(level, pos, tag));
            ua.zentix.incoming.util.RegionFiles.write(level, pos, tag);
        }
        boolean[] partial = {false};
        h.onEachTick(() -> {
            int missing = ctx.requestWindow(level, center);
            int captured = ctx.shotCount();
            if (captured > 0 && missing > 0) partial[0] = true;
            WorkClock clock = WorkClock.counting(1_000_000);
            clock.start(30_000_000);
            ctx.trimShots(Long.MAX_VALUE, clock);
            h.assertTrue(ctx.shotCount() == captured, "trim discarded a window awaiting disk reads or worker admission");
            if (missing > 0) return;
            h.assertTrue(partial[0] && captured == 25, "partial disk window was not exercised");
            ctx.cancelTasks();
            clock.start(30_000_000);
            ctx.trimShots(Long.MAX_VALUE, clock);
            h.assertTrue(ctx.shotCount() == 0, "cancel retained the protected window");
            h.succeed();
        });
    }

    /** A grass field with an exposed glass wall; allocated as chunk data, never installed in the live world. */
    static LevelChunk fixture(ServerLevel level, ChunkPos pos, int ground) {
        LevelChunk chunk = new LevelChunk(level, pos);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            for (int y = level.getMinBuildHeight(); y < ground; y++) chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x, y & 15, z, Blocks.STONE.defaultBlockState(), false);
            chunk.getSection(chunk.getSectionIndex(ground)).setBlockState(x, ground & 15, z, Blocks.GRASS_BLOCK.defaultBlockState(), false);
        }
        for (int x = 1; x < 7; x++) for (int z = 1; z < 15; z++)
            chunk.getSection(chunk.getSectionIndex(ground + 1)).setBlockState(x, (ground + 1) & 15, z, Blocks.SHORT_GRASS.defaultBlockState(), false);
        for (int z = 4; z < 12; z++) for (int y = ground + 1; y < ground + 5; y++)
            chunk.getSection(chunk.getSectionIndex(y)).setBlockState(8, y & 15, z, Blocks.GLASS.defaultBlockState(), false);
        net.minecraft.world.level.levelgen.Heightmap.primeHeightmaps(chunk, java.util.Set.of(RuinPlan.HEIGHTMAP_TYPES));
        return chunk;
    }

    /** Sustained, saved-world pass across a 10 by 10 field with glass structures, with bounded I/O and tickets. */
    @GameTest(template = "range", batch = "nuke_settle_many", timeoutTicks = 3000, skyAccess = true, manualOnly = true)
    public static void wholeSavedAreaSettles(GameTestHelper h) {
        wholeSavedAreaSettles(h, false);
    }

    static void wholeSavedAreaSettles(GameTestHelper h, boolean checkLss) {
        long[] pacedAt = {System.nanoTime()}, parked = {0, 0};
        h.onEachTick(() -> {
            long began = System.nanoTime(), left;
            while ((left = pacedAt[0] + 50_000_000L - System.nanoTime()) > 0) java.util.concurrent.locks.LockSupport.parkNanos(left);
            pacedAt[0] = System.nanoTime();
            parked[1] = parked[0]; parked[0] = pacedAt[0] - began;
        });
        ServerLevel level = h.getLevel();
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        ChunkPos center = new ChunkPos(pad.x + 400, pad.z + 400);
        NuclearEvents events = NuclearEvents.get(level);
        Detonation d = new Detonation(events.nextId(), new Vec3(center.getMiddleBlockX() - 130, 65, center.getMiddleBlockZ()),
                65, 7, true, level.getGameTime() - 10000, 0, 0, 20000, 42, 0.1f, false, 1, 0, false);
        java.util.List<ChunkPos> targets = new java.util.ArrayList<>();
        LssSettleCheck lss = checkLss ? new LssSettleCheck(h) : null;
        for (int x = -5; x < 5; x++) for (int z = -5; z < 5; z++) {
            ChunkPos pos = new ChunkPos(center.x + x, center.z + z);
            targets.add(pos);
            LevelChunk source = fixture(level, pos, 64);
            ua.zentix.incoming.util.RegionFiles.write(level, pos, ChunkSerializer.write(level, source));
            if (lss != null) lss.add(source);
        }
        boolean[] started = {false};
        StrikeGameTests.afterTest(h, () -> { events.past().remove(d); events.setDirty(); NuclearWorld.get(level).clear(level); });
        long[] began = {System.nanoTime()};
        long[] cost = {0, 0, 0, 0};
        int[] ticks = {0}, confirmed = {0};
        java.util.ArrayDeque<ChunkPos> remaining = new java.util.ArrayDeque<>(targets);
        java.util.Map<ChunkPos, CompletableFuture<Optional<CompoundTag>>> reads = new java.util.LinkedHashMap<>();
        h.onEachTick(() -> {
            if (!started[0]) {
                if (lss != null && !lss.ready()) return;
                events.past().add(d);
                events.setDirty();
                began[0] = System.nanoTime();
                started[0] = true;
            }
            if (lss != null) lss.sample();
            long took = java.util.Arrays.stream(NuclearWorld.get(level).lastNanos()).sum();
            cost[0] += took;
            cost[1] = Math.max(cost[1], took);
            long mspt = level.getServer().getTickTimesNanos()[Math.floorMod(level.getServer().getTickCount() - 1, 100)];
            mspt = Math.max(0, mspt - parked[1]); // GameTest paces inside the tick; exclude that known test-only sleep.
            cost[2] += mspt; cost[3] = Math.max(cost[3], mspt);
            ticks[0]++;
            var iterator = reads.entrySet().iterator();
            while (iterator.hasNext()) {
                var e = iterator.next();
                if (!e.getValue().isDone()) continue;
                CompoundTag tag = e.getValue().join().orElseThrow();
                if (tag.getCompound(AttachmentHolder.ATTACHMENTS_NBT_KEY).getInt("incoming:chunk_scar") >= d.id()) {
                    confirmed[0]++;
                    if (lss != null) lss.saved(e.getKey());
                } else remaining.addLast(e.getKey());
                iterator.remove();
            }
            while (reads.size() < 4 && !remaining.isEmpty()) {
                ChunkPos pos = remaining.removeFirst();
                reads.put(pos, level.getChunkSource().chunkMap.read(pos));
            }
            if (confirmed[0] < targets.size()) return;
            Incoming.LOG.info("SETTLEBENCH chunks={} wallMs={} ticks={} nuclearTotalMs={} nuclearMeanMs={} nuclearMaxMs={} serverMeanWithoutPacingMs={} serverMaxWithoutPacingMs={}",
                    confirmed[0], (System.nanoTime() - began[0]) / 1_000_000, ticks[0], cost[0] / 1_000_000.0,
                    cost[0] / 1_000_000.0 / ticks[0], cost[1] / 1_000_000.0, cost[2] / 1_000_000.0 / ticks[0], cost[3] / 1_000_000.0);
            if (lss != null) lss.report();
            h.succeed();
        });
    }

    /** A final disk chunk is requested only with a non-ticking ticket; partial disk chunks are never requested. */
    @GameTest(template = "range", batch = "nuke_settle_load", timeoutTicks = 400, skyAccess = true, manualOnly = true)
    public static void diskAdmissionNeverLoadsSynchronouslyOrGeneratesPartialChunks(GameTestHelper h) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = h.getLevel();
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        ChunkPos full = new ChunkPos(pad.x + 600, pad.z + 600);
        ChunkPos partial = new ChunkPos(full.x + 10, full.z);
        CompoundTag data = ChunkSerializer.write(level, fixture(level, full, 64));
        ua.zentix.incoming.util.RegionFiles.write(level, full, data);
        CompoundTag unfinished = data.copy();
        unfinished.putInt("xPos", partial.x);
        unfinished.putString("Status", "minecraft:noise");
        ua.zentix.incoming.util.RegionFiles.write(level, partial, unfinished);
        NuclearEvents events = new NuclearEvents();
        int id = NuclearEvents.get(level).nextId();
        events.add(new Detonation(id, new Vec3(full.getMiddleBlockX(), 65, full.getMiddleBlockZ()),
                65, 7, true, -10000, 0, 0, 20000, 5, 0.1f, false, 1), level);
        RuinProgress.Pass p = RuinProgress.get(level).pass(id);
        p.cursor = Long.MAX_VALUE; // restored scan: only these two unconfirmed positions remain
        p.pending.add(full.toLong());
        p.pending.add(partial.toLong());
        RuinSettle settle = new RuinSettle();
        settle.regions = (rx, rz) -> true;
        WorkClock clock = WorkClock.counting(1_000_000);
        boolean[] inside = {false}, admitted = {false};
        int[] syncLoads = {0};
        java.util.function.Consumer<net.neoforged.neoforge.event.level.ChunkEvent.Load> listener = e -> {
            if (inside[0] && e.getLevel() == level) syncLoads[0]++;
        };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(listener);
        StrikeGameTests.afterTest(h, () -> {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(listener);
            settle.clear(level);
            NuclearWorld.get(level).clear(level);
        });
        h.onEachTick(() -> {
            clock.start(3_000_000);
            inside[0] = true;
            try { settle.work(level, events, clock); } finally { inside[0] = false; }
            h.assertTrue(syncLoads[0] == 0, "settlement synchronously loaded a chunk");
            h.assertTrue(clock.usedThisTickNanos() <= 3_000_000, "ticket admission bypassed budget");
            if (settle.held() > 0) admitted[0] = true;
            if (!admitted[0] || p.pending.contains(partial.toLong())) return;
            h.assertTrue(NuclearTickets.inMemory(level, partial.toLong()) == null, "partial chunk loaded by settlement");
            settle.clear(level);
            h.assertTrue(settle.held() == 0, "shutdown retained loading ticket");
            h.succeed();
        });
    }

    /**
     * Chunks waiting for a load slot cost no visits: a 250 kt pass keeps 2048 of them, and visiting all every tick spent
     * the lane, so the load window was cut for budget while the server thread idled (Zearth 07.11.2026).
     */
    @GameTest(template = "range", batch = "nuke_settle_visits", timeoutTicks = 600, skyAccess = true, manualOnly = true)
    public static void waitingChunksAreNotVisited(GameTestHelper h) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = h.getLevel();
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        ChunkPos center = new ChunkPos(pad.x + 700, pad.z + 700);
        NuclearEvents events = new NuclearEvents();
        int id = NuclearEvents.get(level).nextId();
        events.add(new Detonation(id, new Vec3(center.getMiddleBlockX(), 65, center.getMiddleBlockZ()),
                65, 7, true, -10000, 0, 0, 20000, 42, 0.1f, false, 1), level);
        RuinProgress.Pass p = RuinProgress.get(level).pass(id);
        p.cursor = Long.MAX_VALUE; // restored scan: only these unconfirmed positions remain
        CompoundTag data = ChunkSerializer.write(level, fixture(level, center, 64));
        for (int x = -15; x < 15; x++) for (int z = -15; z < 15; z++) {
            ChunkPos pos = new ChunkPos(center.x + x, center.z + z);
            CompoundTag tag = data.copy();
            tag.putInt("xPos", pos.x);
            tag.putInt("zPos", pos.z);
            ua.zentix.incoming.util.RegionFiles.write(level, pos, tag);
            p.pending.add(pos.toLong());
        }
        RuinSettle settle = new RuinSettle();
        settle.regions = (rx, rz) -> true;
        WorkClock clock = WorkClock.counting(1_000);
        StrikeGameTests.afterTest(h, () -> {
            settle.clear(level);
            NuclearWorld.get(level).clear(level);
        });
        int[] checked = {0};
        h.onEachTick(() -> {
            clock.start(30_000_000);
            settle.work(level, events, clock);
            // from the first tick with 600 waiting, while any wait: a fast drain must not time the test out
            if (checked[0] == 0 && settle.waiting() < 600 || settle.waiting() == 0) {
                if (checked[0] > 0) h.succeed();
                return;
            }
            // reads in flight and those started after them, holds kept or released, new holds: visits that can move a chunk
            int bound = 2 * RuinSettle.READS + settle.held() + 2 * settle.loadingLimit();
            h.assertTrue(settle.visited() <= bound, "visited " + settle.visited() + " entries with " + settle.waiting()
                    + " waiting for a slot; at most " + bound + " can move");
            if (++checked[0] < 40) return;
            h.succeed();
        });
    }

    /** Admission and polling share the counting deadline; even an exhausted lane performs no unbounded scan. */
    @GameTest(template = "range", batch = "nuke_settle_budget", timeoutTicks = 100, skyAccess = true, manualOnly = true)
    public static void admissionUsesSharedBudgetAndStopsCleanly(GameTestHelper h) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = h.getLevel();
        RuinSettle settle = new RuinSettle();
        settle.regions = (rx, rz) -> true;
        NuclearEvents events = new NuclearEvents();
        int id = NuclearEvents.get(level).nextId();
        events.add(new Detonation(id, new Vec3(80000, 64, 80000), 64, 7, true, -10000, 0, 0, 20000, 3, 0.03f, false, 1), level);
        WorkClock clock = WorkClock.counting(1_000_000);
        RuinProgress.Pass p = RuinProgress.get(level).pass(id);
        // the pass starts here; its layout waits for the disk's queue and a free background thread, however long the machine takes
        clock.start(3_000_000);
        settle.work(level, events, clock);
        h.assertTrue(settle.detonationForTest() == id, "the pass did not start");
        h.assertTrue(settle.awaitLayoutForTest(60_000), "the layout hangs");
        int[] ticks = {0};
        h.onEachTick(() -> {
            long before = p.cursor;
            clock.start(3_000_000);
            settle.work(level, events, clock);
            h.assertTrue(clock.usedThisTickNanos() <= 3_000_000, "settlement exceeded common budget");
            h.assertTrue(p.cursor - before <= 3, "scan bypassed work clock");
            h.assertTrue(settle.held() <= RuinSettle.PENDING && settle.reads() <= RuinSettle.READS, "unbounded loading or reads");
            h.assertTrue(p.pending.size() <= RuinSettle.PENDING, "unbounded saved backlog");
            if (++ticks[0] < 40) return;
            h.assertTrue(p.cursor > 0, "budget check never reached scan admission");
            settle.clear(level);
            h.assertTrue(settle.held() == 0 && settle.reads() == 0, "stop retained tickets or work");
            h.succeed();
        });
    }

    /** A chunk the disk refused, or a layout that failed, costs neither the server nor the pass and its saved cursor. */
    @GameTest(template = "range", batch = "nuke_settle_unwritable", timeoutTicks = 4000, skyAccess = true, manualOnly = true)
    public static void failedWriteAndLayoutKeepThePass(GameTestHelper h) throws java.io.IOException {
        ServerLevel level = h.getLevel();
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        ChunkPos good = new ChunkPos(pad.x + 800, pad.z + 800), bad = new ChunkPos(good.x + 64, good.z);
        // a folder in place of the region file: the write of its chunk fails
        java.nio.file.Path blocked = regionFile(level, bad);
        java.nio.file.Files.createDirectories(blocked);
        NuclearEvents events = new NuclearEvents();
        int id = NuclearEvents.get(level).nextId();
        events.add(new Detonation(id, new Vec3(good.getMiddleBlockX(), 65, good.getMiddleBlockZ()),
                65, 7, true, -10000, 0, 0, 20000, 5, 0.1f, false, 1), level);
        RuinProgress.Pass p = RuinProgress.get(level).pass(id);
        p.cursor = 7;
        RuinSettle settle = new RuinSettle();
        int[] layouts = {0};
        settle.regions = (rx, rz) -> {
            if (layouts[0]++ == 0) throw new IllegalStateException("test: the first layout fails");
            return true;
        };
        CountDownLatch gate = new CountDownLatch(1);
        StrikeGameTests.afterTest(h, () -> {
            gate.countDown();
            settle.clear(level);
            blocked.toFile().delete();
        });
        var io = (IOWorker) level.getChunkSource().chunkMap.chunkScanner();
        // The disk's thread waits while the write and the pass's wait for it are queued behind: the wait takes the write in
        CompoundTag any = new CompoundTag();
        any.putInt("any", 1);
        ua.zentix.incoming.util.RegionFiles.write(level, good, any);
        io.scanChunk(good, new CollectFields() {
            @Override
            public ValueResult visitRootEntry(net.minecraft.nbt.TagType<?> type) {
                try {
                    gate.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return ValueResult.HALT;
            }
        });
        CompletableFuture<Void> write = level.getChunkSource().chunkMap.write(bad, any);
        WorkClock clock = WorkClock.counting(1_000_000);
        clock.start(3_000_000);
        settle.work(level, events, clock);
        gate.countDown();
        h.assertTrue(settle.awaitLayoutForTest(60_000), "the layout hangs");
        // the pass hears of the write before the write's own future does: a moment may lie between
        h.assertTrue(write.handle((done, e) -> e != null).completeOnTimeout(false, 10, java.util.concurrent.TimeUnit.SECONDS).join(), "the write did not fail");
        h.assertTrue(layouts[0] == 1, "the failed write stopped the layout");
        clock.start(3_000_000);
        settle.work(level, events, clock);
        h.assertTrue(settle.detonationForTest() == -1 && p.cursor == 7 && !p.complete, "a failed layout must leave the saved pass and wait");
        long failedAt = level.getGameTime();
        h.onEachTick(() -> {
            clock.start(3_000_000);
            settle.work(level, events, clock);
            long waited = level.getGameTime() - failedAt;
            if (settle.detonationForTest() == -1) {
                h.assertTrue(waited <= RuinSettle.LAYOUT_RETRY, "the pass did not start again");
                return;
            }
            h.assertTrue(waited >= RuinSettle.LAYOUT_RETRY, "started again without a pause");
            h.assertTrue(settle.awaitLayoutForTest(60_000), "the second layout hangs");
            if (settle.totalForTest() == 0) return;
            h.assertTrue(p.cursor >= 7, "the saved cursor was lost: " + p.cursor);
            h.succeed();
        });
    }

    /** A chunk whose saved data is broken is given up after a few tries: the pass ends, also for a restart. */
    @GameTest(template = "range", batch = "nuke_settle_unreadable", timeoutTicks = 4000, skyAccess = true, manualOnly = true)
    public static void unreadableChunkDoesNotHoldThePass(GameTestHelper h) throws java.io.IOException {
        ServerLevel level = h.getLevel();
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        ChunkPos bad = new ChunkPos(pad.x + 900, pad.z + 900);
        var io = (IOWorker) level.getChunkSource().chunkMap.chunkScanner();
        CompoundTag any = new CompoundTag();
        any.putInt("any", 1);
        ua.zentix.incoming.util.RegionFiles.write(level, bad, any);
        io.synchronize(true).join();
        try (var file = new java.io.RandomAccessFile(regionFile(level, bad).toFile(), "rw")) {
            file.seek(4L * (bad.getRegionLocalX() + bad.getRegionLocalZ() * 32));
            // past the length and the kind of compression: the packed data itself
            file.seek((file.readInt() >>> 8) * 4096L + 5);
            file.write(new byte[]{1, 2, 3, 4, 5, 6, 7, 8});
        }
        h.assertTrue(level.getChunkSource().chunkMap.read(bad).handle((tag, ex) -> ex != null).join(), "the fixture chunk is readable");
        NuclearEvents events = new NuclearEvents();
        int id = NuclearEvents.get(level).nextId();
        events.add(new Detonation(id, new Vec3(bad.getMiddleBlockX(), 65, bad.getMiddleBlockZ()),
                65, 7, true, -10000, 0, 0, 20000, 5, 0.1f, false, 1), level);
        RuinProgress progress = RuinProgress.get(level);
        RuinProgress.Pass p = progress.pass(id);
        p.cursor = Long.MAX_VALUE; // restored scan: only this unconfirmed position remains
        p.pending.add(bad.toLong());
        RuinSettle settle = new RuinSettle();
        settle.regions = (rx, rz) -> true;
        StrikeGameTests.afterTest(h, () -> settle.clear(level));
        WorkClock clock = WorkClock.counting(1_000_000);
        int[] tries = {0};
        h.onEachTick(() -> {
            clock.start(3_000_000);
            int before = settle.reads();
            settle.work(level, events, clock);
            if (settle.reads() > before) tries[0]++;
            h.assertTrue(settle.awaitLayoutForTest(60_000), "the layout hangs");
            io.synchronize(false).join(); // the read is answered
            h.assertTrue(tries[0] <= RuinSettle.TRIES, "read again and again");
            if (!p.complete) return;
            h.assertTrue(tries[0] == RuinSettle.TRIES && settle.givenUpForTest() == 1, tries[0] + " tries, given up " + settle.givenUpForTest());
            h.assertTrue(settle.reads() == 0 && settle.held() == 0 && settle.pendingForTest() == 0, "a place is still held");
            RuinProgress.Pass restored = RuinProgress.load(progress.save(new CompoundTag(), level.registryAccess()), level.registryAccess()).pass(id);
            h.assertTrue(restored.complete && restored.pending.isEmpty(), "a restart would take the chunk up again");
            h.succeed();
        });
    }

    /** Ruins the disk did not take twice are made and saved again. */
    @GameTest(template = "range", batch = "nuke_settle_lost_write", timeoutTicks = 2400, skyAccess = true, manualOnly = true)
    public static void lostWriteIsRepeated(GameTestHelper h) {
        lostWrites(h, 2);
    }

    /** Ruins the disk never takes do not hold the pass. */
    @GameTest(template = "range", batch = "nuke_settle_lost_writes", timeoutTicks = 3000, skyAccess = true, manualOnly = true)
    public static void chunkNeverWrittenDoesNotHoldThePass(GameTestHelper h) {
        lostWrites(h, Integer.MAX_VALUE);
    }

    /** @param lost loads of the chunk after which no save of it succeeds (it may be saved several times in one) */
    private static void lostWrites(GameTestHelper h, int lost) {
        ServerLevel level = h.getLevel();
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        NuclearEvents events = NuclearEvents.get(level);
        DiskFixture fixture = DiskFixture.traced(level, new ChunkPos(pad.x + 1000, pad.z + 1000), events.nextId());
        ChunkPos target = fixture.target;
        long key = target.toLong();
        Detonation d = fixture.d;
        ua.zentix.incoming.util.RegionFiles.write(level, target, fixture.before);
        events.past().add(d);
        events.setDirty();
        RuinProgress.Pass p = RuinProgress.get(level).pass(d.id());
        p.cursor = Long.MAX_VALUE; // restored scan: only this unconfirmed position remains
        p.pending.add(key);
        RuinSettle settle = NuclearWorld.get(level).settleForTest();
        // the game reports a save that throws and forgets it, as it does a write that fails
        java.util.function.Consumer<net.neoforged.neoforge.event.level.ChunkDataEvent.Save> refuse = e -> {
            if (e.getLevel() == level && e.getChunk().getPos().equals(target) && settle.loadedForTest() <= lost) throw new IllegalStateException("test: the chunk is not saved");
        };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(refuse);
        StrikeGameTests.afterTest(h, () -> {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(refuse);
            events.past().remove(d);
            events.setDirty();
            NuclearWorld.get(level).clear(level);
        });
        StrikeGameTests.gameSpeed(h);
        var map = level.getChunkSource().chunkMap;
        h.onEachTick(() -> {
            if (map.toDrop.contains(key) || map.pendingUnloads.containsKey(key)) { // as in diskPass
                int[] opportunities = {256};
                level.getChunkSource().tick(() -> opportunities[0]-- > 0, false);
            }
            if (!p.complete || !p.pending.isEmpty()) return;
            boolean ruined = map.read(target).join().orElseThrow().getCompound(AttachmentHolder.ATTACHMENTS_NBT_KEY).getInt("incoming:chunk_scar") >= d.id();
            boolean kept = lost < RuinSettle.TRIES;
            h.assertTrue(ruined == kept, "after " + settle.loadedForTest() + " loads the chunk on disk is " + (ruined ? "ruined" : "whole"));
            h.assertTrue(settle.givenUpForTest() == (kept ? 0 : 1), "given up: " + settle.givenUpForTest());
            h.assertTrue(settle.loadedForTest() == (kept ? lost + 1 : RuinSettle.TRIES), "loaded " + settle.loadedForTest() + " times");
            h.succeed();
        });
    }

    /** A chunk whose ruins throw fails a few times, not every tick of its ticket, and is given up. */
    @GameTest(template = "range", batch = "nuke_settle_throws", timeoutTicks = 3000, skyAccess = true, manualOnly = true)
    public static void chunkWhoseRuinsThrowDoesNotHoldThePass(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        NuclearEvents events = NuclearEvents.get(level);
        DiskFixture fixture = DiskFixture.traced(level, new ChunkPos(pad.x + 1100, pad.z + 1100), events.nextId());
        ChunkPos target = fixture.target;
        Detonation d = fixture.d;
        ua.zentix.incoming.util.RegionFiles.write(level, target, fixture.before);
        events.past().add(d);
        events.setDirty();
        RuinProgress.Pass p = RuinProgress.get(level).pass(d.id());
        p.cursor = Long.MAX_VALUE; // restored scan: only this unconfirmed position remains
        p.pending.add(target.toLong());
        int[] thrown = {0};
        java.util.function.Consumer<net.neoforged.neoforge.event.level.ExplosionEvent.Detonate> broken = e -> {
            if (e.getLevel() != level || !(e.getExplosion() instanceof ua.zentix.incoming.api.ClaimQuery)) return;
            // no other's question, as of a house an earlier test left falling: it would stop the server
            if (e.getAffectedBlocks().stream().noneMatch(b -> new ChunkPos(b).equals(target))) return;
            thrown[0]++;
            throw new IllegalStateException("test: the ruins cannot be made");
        };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(broken);
        StrikeGameTests.afterTest(h, () -> {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(broken);
            events.past().remove(d);
            events.setDirty();
            NuclearWorld.get(level).clear(level);
        });
        StrikeGameTests.gameSpeed(h);
        RuinSettle settle = NuclearWorld.get(level).settleForTest();
        h.onEachTick(() -> {
            // a chunk is queued as it loads and once more by the pass: two tries a load at most
            h.assertTrue(thrown[0] <= 2 * RuinSettle.TRIES, "the ruins were tried again and again");
            if (!p.complete || !p.pending.isEmpty()) return;
            h.assertTrue(thrown[0] >= RuinSettle.TRIES && settle.givenUpForTest() == 1, thrown[0] + " tries, given up " + settle.givenUpForTest());
            h.assertTrue(settle.held() == 0, "a place is still held");
            h.succeed();
        });
    }

    private static java.nio.file.Path regionFile(ServerLevel level, ChunkPos pos) {
        return ua.zentix.incoming.util.RegionFiles.folder(level).resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca");
    }

    /**
     * Durable per-chunk marks of a long pass (shadow heightmaps, applied marks) do not use up settlement admission room:
     * 250 kt over Zearth stalled for good at 30 % when they filled the settlement's half of the plan cap (07.11.2026).
     * The heap guard bounds them instead.
     */
    @GameTest(template = "range", batch = "nuke_settle_marks", timeoutTicks = 20, skyAccess = true, manualOnly = true)
    public static void durableMarksLeaveSettlementRoom(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        NuclearWorld world = NuclearWorld.get(level);
        int id = NuclearEvents.get(level).nextId();
        Detonation d = new Detonation(id, new Vec3(80000, 64, 80000), 64, 7, true, -10000, 0, 0, 20000, 3, 0.03f, false, 1);
        StrikeGameTests.afterTest(h, () -> world.forgetRuinsForTest(id));
        RuinContext ctx = world.ruins(level, d, level.getGameTime());
        long room = world.settleMemoryRoom(level), retained = world.retainedRuinBytes();
        // ~260 k chunks of shadow heightmaps (Zearth): more than the settlement's half of the cap on their own
        ctx.padHeightsForTest(260_000);
        h.assertTrue(world.retainedRuinBytes() - retained > room, "marks not counted as retained (or no room to take)");
        // not equality: an idle worker thread that expires between the two reads gives its buffers back (6 MB each)
        h.assertTrue(world.settleMemoryRoom(level) >= room, "durable marks took settlement room: " + world.settleMemoryRoom(level) + " of " + room);
        h.succeed();
    }
}
