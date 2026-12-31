package ua.zentix.incoming.nuclear.world;

import ua.zentix.base.api.WorkClock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.gametest.RealTicks;
import ua.zentix.incoming.gametest.StrikeGameTests;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.util.RegionFiles;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * A settlement ring's memory and overlapping zones, which can stop a 1000 kt pass for good (2048 positions waiting at
 * window 1, later zones queued behind it). Applied chunks keep their old blocks until the 5×5 square around them is
 * settled; that band follows the ring, grows with its circumference and is freed only as the ring moves on, so admission
 * must not wait for it.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RuinSettleRingGameTests {
    private RuinSettleRingGameTests() {}

    /**
     * Old blocks kept for neighbors never close settlement admission: with more of them than the settlement's memory
     * room the pass still loads and finishes, and above {@link NuclearWorld#KEPT_CAP} the oldest are dropped. Counted
     * as working memory they leave no room, admission stays at zero, and nothing that would free them can load.
     */
    @GameTest(template = "range", batch = "nuke_settle_kept", timeoutTicks = 600, skyAccess = true, manualOnly = true)
    public static void keptOldBlocksNeverCloseAdmission(GameTestHelper h) {
        StrikeGameTests.gameSpeed(h);
        ServerLevel level = h.getLevel();
        NuclearWorld world = NuclearWorld.get(level);
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        ChunkPos center = new ChunkPos(pad.x + 900, pad.z + 900);
        NuclearEvents events = new NuclearEvents();
        int id = NuclearEvents.get(level).nextId();
        events.add(new Detonation(id, new Vec3(center.getMiddleBlockX(), 65, center.getMiddleBlockZ()),
                65, 7, true, -10000, 0, 0, 20000, 42, 0.1f, false, 1), level);
        RuinProgress.Pass p = RuinProgress.get(level).pass(id);
        p.cursor = Long.MAX_VALUE; // restored scan: only these unconfirmed positions remain
        CompoundTag data = ChunkSerializer.write(level, RuinSettleGameTests.fixture(level, center, 64));
        for (int x = -2; x < 2; x++) for (int z = -2; z < 2; z++) {
            ChunkPos pos = new ChunkPos(center.x + x, center.z + z);
            CompoundTag tag = data.copy();
            tag.putInt("xPos", pos.x);
            tag.putInt("zPos", pos.z);
            RegionFiles.write(level, pos, tag);
            p.pending.add(pos.toLong());
        }
        // another detonation's ring, far from the fixture: applied chunks every third chunk, each keeping old blocks
        // because its neighbors are still to be planned (more than the settlement's whole room)
        int other = NuclearEvents.get(level).nextId();
        ChunkPos ring = new ChunkPos(center.x + 4000, center.z);
        Detonation big = new Detonation(other, new Vec3(ring.getMiddleBlockX(), 65, ring.getMiddleBlockZ()),
                65, 1000, true, -10000, 0, 0, 20000, 42, 1f, false, 1);
        // the runner holds every test till its server ends: these 250 MB would go with it, and a heap that stays near its limit closes admission itself (HeapWatch)
        RuinContext[] ctx = {world.ruins(level, big, level.getGameTime())};
        long room = world.settleMemoryRoom(level);
        int padded = 0;
        while (world.keptRuinBytes() < room + (32L << 20)) {
            ChunkPos at = new ChunkPos(ring.x + 3 * (padded % 64), ring.z + 3 * (padded / 64));
            ctx[0].applied(new LevelChunk(level, at), oldBlocks(100_000), new short[256]);
            padded++;
        }
        long kept = world.keptRuinBytes();
        RuinSettle settle = new RuinSettle();
        settle.regions = (rx, rz) -> true;
        WorkClock clock = WorkClock.counting(1_000);
        StrikeGameTests.afterTest(h, () -> {
            settle.clear(level);
            world.forgetRuinsForTest(other);
            ctx[0] = null;
            NuclearWorld.get(level).clear(level);
        });
        boolean[] admitted = {false};
        h.onEachTick(() -> {
            clock.start(30_000_000);
            settle.work(level, events, clock);
            if (settle.held() > 0) admitted[0] = true;
            if (!p.pending.isEmpty()) return;
            h.assertTrue(admitted[0], "never admitted");
            h.assertTrue(kept > room, "fixture kept " + (kept >> 20) + " MB, under the room of " + (room >> 20) + " MB");
            // a pass above the cap drops the oldest, of a finished detonation before a live one
            RuinContext live = world.ruins(level, events.detonations().get(0), level.getGameTime());
            for (int i = 0; i < 4; i++) live.applied(new LevelChunk(level, new ChunkPos(center.x + 3 * i, center.z + 40)), oldBlocks(100_000), new short[256]);
            int more = 0;
            while (world.keptRuinBytes() <= NuclearWorld.KEPT_CAP) {
                ctx[0].applied(new LevelChunk(level, new ChunkPos(ring.x + 3 * more, ring.z - 9)), oldBlocks(100_000), new short[256]);
                more++;
            }
            WorkClock trim = WorkClock.counting(1_000);
            trim.start(30_000_000);
            world.trimKept(events, trim);
            h.assertTrue(world.keptRuinBytes() <= NuclearWorld.KEPT_CAP && ctx[0].evictedKept() > 0,
                    "kept " + (world.keptRuinBytes() >> 20) + " MB over the cap of " + (NuclearWorld.KEPT_CAP >> 20) + " MB");
            h.assertTrue(live.evictedKept() == 0, "live detonation lost " + live.evictedKept() + " chunks' old blocks first");
            h.succeed();
        });
    }

    /** An applied plan of {@code cells} positions in one section, stone before. */
    static RuinPlan oldBlocks(int cells) {
        int[] at = new int[cells];
        BlockState[] states = new BlockState[cells], olds = new BlockState[cells];
        for (int i = 0; i < cells; i++) {
            at[i] = i % 4096;
            states[i] = Blocks.AIR.defaultBlockState();
            olds[i] = Blocks.STONE.defaultBlockState();
        }
        long[] hashes = new long[24];
        hashes[0] = 1;
        return new RuinPlan(at, hashes, states, RuinPlan.Olds.of(olds, cells), new int[0], new short[0], null, null, null, null, null, new long[0], null);
    }

    /**
     * Two overlapping detonations over a saved field: both passes finish, every chunk keeps the newer detonation's scar,
     * and once both are done neither context keeps old blocks (the field is surrounded by chunks never saved: no plan
     * will ever read them).
     */
    @GameTest(template = "range", batch = "nuke_settle_overlap", timeoutTicks = 4000, skyAccess = true, manualOnly = true)
    public static void overlappingZonesKeepNoOldBlocks(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        ChunkPos center = new ChunkPos(pad.x + 1100, pad.z + 1100);
        var field = Field.write(level, center, 3);
        NuclearEvents events = NuclearEvents.get(level);
        Detonation a = near(events.nextId(), level, center, -100), b = near(events.nextId(), level, center, 100);
        for (long c : field) h.assertTrue(ScarQueue.inRange(new ChunkPos(c), a) && ScarQueue.inRange(new ChunkPos(c), b), "field outside a ruin radius");
        run(h, field, List.of(a, b), -1);
    }

    private static final java.util.concurrent.atomic.AtomicInteger RESUMED = new java.util.concurrent.atomic.AtomicInteger();

    /**
     * A pass resumed after a restart: the chunks behind its cursor were settled before (scar on disk) and are never
     * visited again, so the chunks applied next to them keep no old blocks once the pass is done.
     */
    @GameTest(template = "range", batch = "nuke_settle_resume", timeoutTicks = 4000, skyAccess = true, manualOnly = true)
    public static void resumedPassKeepsNothingAlongItsRestartRing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        // ground of its own for each run: a repeat stands four chunks on, and the pass would load the field an earlier one saved
        ChunkPos center = new ChunkPos(pad.x + 1300, pad.z + 1300 + 400 * RESUMED.getAndIncrement());
        NuclearEvents events = NuclearEvents.get(level);
        int id = events.nextId();
        Detonation d = near(id, level, center, -100);
        var field = Field.write(level, center, 3);
        // the field's chunks first in the pass's order were settled before the restart: scar on disk, behind the cursor
        long[] order = RuinSettle.layout(d, (rx, rz) -> RegionFiles.present(RegionFiles.folder(level), rx << 5, rz << 5));
        var settled = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        int cursor = 0;
        while (settled.size() < field.size() / 3) if (field.contains(order[cursor++])) settled.add(order[cursor - 1]);
        Field.scar(level, settled, id);
        RuinProgress.Pass p = RuinProgress.get(level).pass(id);
        p.cursor = cursor;
        RuinProgress.get(level).setDirty();
        run(h, field, List.of(d), field.size() - settled.size());
    }

    /** Detonation over the field, {@code dx} blocks east of its centre, long after its wave. */
    private static Detonation near(int id, ServerLevel level, ChunkPos center, int dx) {
        return new Detonation(id, new Vec3(center.getMiddleBlockX() + dx, 65, center.getMiddleBlockZ()),
                65, 7, true, level.getGameTime() - 10000, 0, 0, 20000, 42, 0.1f, false, 1, 0, false);
    }

    /** Saved fixture chunks, {@code 2r × 2r} around {@code center}. */
    private static final class Field {
        static it.unimi.dsi.fastutil.longs.LongOpenHashSet write(ServerLevel level, ChunkPos center, int r) {
            var chunks = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
            for (int x = -r; x < r; x++) for (int z = -r; z < r; z++) chunks.add(ChunkPos.asLong(center.x + x, center.z + z));
            scar(level, chunks, 0);
            return chunks;
        }

        /** (Re)writes these fixture chunks with scar {@code scar} (0 none). */
        static void scar(ServerLevel level, it.unimi.dsi.fastutil.longs.LongSet chunks, int scar) {
            for (long c : chunks) {
                LevelChunk chunk = RuinSettleGameTests.fixture(level, new ChunkPos(c), 64);
                if (scar > 0) chunk.setData(ModAttachments.CHUNK_SCAR, scar);
                RegionFiles.write(level, chunk.getPos(), ChunkSerializer.write(level, chunk));
            }
            if (level.getChunkSource().chunkMap.chunkScanner() instanceof net.minecraft.world.level.chunk.storage.IOWorker io) io.synchronize(true).join();
        }
    }

    /**
     * The level's own settlement of {@code ds} over the field at a dedicated server's pace; checks the first pass loads at
     * most {@code firstLoads} chunks (0: all of the field; negative: no load check), every chunk's saved scar is the
     * newest detonation, and no context keeps old blocks.
     */
    private static void run(GameTestHelper h, it.unimi.dsi.fastutil.longs.LongOpenHashSet field, List<Detonation> ds, int firstLoads) {
        ServerLevel level = h.getLevel();
        NuclearEvents events = NuclearEvents.get(level);
        NuclearWorld world = NuclearWorld.get(level);
        RealTicks ticks = RealTicks.install();
        StrikeGameTests.afterTest(h, () -> {
            ticks.remove();
            events.past().removeAll(ds);
            events.setDirty();
            world.clear(level);
        });
        events.past().addAll(ds);
        events.setDirty();
        int newest = ds.stream().mapToInt(Detonation::id).max().orElseThrow();
        var loads = new it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap();
        @SuppressWarnings({"unchecked", "rawtypes"})
        CompletableFuture<Optional<CompoundTag>>[] reads = new CompletableFuture[1];
        long[] chunks = field.toLongArray();
        int[] next = {0};
        h.onEachTick(() -> {
            RuinSettle settle = world.settleForTest();
            if (settle.detonationForTest() >= 0) loads.put(settle.detonationForTest(), settle.loadedForTest());
            RuinProgress progress = RuinProgress.get(level);
            for (Detonation d : ds) if (!progress.pass(d.id()).complete || !progress.pass(d.id()).pending.isEmpty()) return;
            int first = ds.get(0).id();
            if (firstLoads >= 0) h.assertTrue(loads.get(first) <= (firstLoads > 0 ? firstLoads : chunks.length), "first pass loaded " + loads.get(first));
            // every chunk's saved scar is the newest detonation
            while (next[0] < chunks.length) {
                if (reads[0] == null) reads[0] = level.getChunkSource().chunkMap.read(new ChunkPos(chunks[next[0]]));
                if (!reads[0].isDone()) return;
                int scar = reads[0].join().orElseThrow().getCompound(AttachmentHolder.ATTACHMENTS_NBT_KEY).getInt("incoming:chunk_scar");
                reads[0] = null;
                h.assertTrue(scar == newest, "chunk " + new ChunkPos(chunks[next[0]]) + " saved scar " + scar + ", not " + newest);
                next[0]++;
            }
            for (Detonation d : ds) {
                RuinContext ctx = world.ruinsIfKept(d.id());
                h.assertTrue(ctx == null || ctx.memory().plansKept() == 0, "detonation #" + d.id() + " still keeps old blocks of "
                        + (ctx == null ? 0 : ctx.memory().plansKept()) + " chunks");
            }
            Incoming.LOG.info("SETTLERING {} detonations, {} chunks, loads by pass {}", ds.size(), chunks.length, loads);
            h.succeed();
        });
    }
}
