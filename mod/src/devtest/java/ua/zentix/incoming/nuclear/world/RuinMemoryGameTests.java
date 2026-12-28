package ua.zentix.incoming.nuclear.world;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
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
import ua.zentix.incoming.gametest.StrikeGameTests;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.nuclear.NuclearWarhead;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.util.RegionFiles;

import javax.management.JMException;
import javax.management.ObjectName;
import java.lang.management.ManagementFactory;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.locks.LockSupport;

/** What a nuclear burst holds in the server's memory goes: with the end of its settling, an operator's clear or the world. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RuinMemoryGameTests {
    private static final TicketType<ChunkPos> HELD = TicketType.create("incoming_test_memory", Comparator.comparingLong(ChunkPos::toLong));
    private static final float SCALE = 0.05f;
    private static final double KT = 3;
    /** Longer than a detonation's idle ruins are kept ({@code NuclearWorld.RUINS_IDLE} and its sweep), ticks. */
    private static final int IDLE = 800;

    private RuinMemoryGameTests() {}

    /**
     * Ten bursts one after another over the same saved ground, each settled to the end: none leaves its ruins' data, and what the
     * mod holds after the tenth is what it held after the third but for the records of the bursts themselves.
     */
    @GameTest(template = "range", batch = "nuke_memory_series", timeoutTicks = 200_000, skyAccess = true, manualOnly = true)
    public static void tenBurstsLeaveNoMore(GameTestHelper h) {
        Field f = new Field(h, 1300);
        int bursts = 10, from = 3;
        int[] fired = {0};
        long[] idleFrom = {-1};
        Detonation[] d = {null};
        List<WeakReference<?>> held = new ArrayList<>();
        List<Map<String, long[]>> after = new ArrayList<>();
        h.onEachTick(() -> {
            f.pace();
            if (d[0] == null) {
                d[0] = f.burst();
                fired[0]++;
                idleFrom[0] = -1;
                return;
            }
            f.watch(d[0], held);
            if (!f.settled(d[0])) return;
            long now = f.level.getGameTime();
            if (idleFrom[0] < 0) idleFrom[0] = now;
            if (now - idleFrom[0] < IDLE) return;
            h.assertTrue(f.world.ruinsIfKept(d[0].id()) == null, "burst " + fired[0] + ": its ruins' data are kept after the settling: " + f.world.workingReport());
            h.assertTrue(held.size() == 2, "the settling was not seen at work: " + held.size());
            after.add(live());
            for (WeakReference<?> r : held) h.assertTrue(r.refersTo(null), "burst " + fired[0] + ": still held after the settling: " + r.get());
            held.clear();
            Map<String, long[]> last = after.getLast();
            Incoming.LOG.info("NUKEMEMORY burst {}: mod objects {} ({} KB), heap {} MB", fired[0], sum(last, 0), sum(last, 1) >> 10, last.get("Total")[1] >> 20);
            d[0] = null;
            if (fired[0] < bursts) return;
            Map<String, Long> grew = new TreeMap<>();
            for (var e : last.entrySet()) {
                if (e.getKey().equals("Total")) continue;
                long[] was = after.get(from - 1).get(e.getKey());
                long more = e.getValue()[0] - (was == null ? 0 : was[0]);
                if (more > 0) grew.put(e.getKey(), more);
            }
            Incoming.LOG.info("NUKEMEMORY more after burst {} than after burst {}: {}", bursts, from, grew);
            // a burst is remembered: the detonation, its blackout, clock, history and settling, their models; never a chunk's worth
            for (var e : grew.entrySet()) h.assertTrue(e.getValue() <= 4L * (bursts - from), e.getKey() + ": " + e.getValue() + " more after " + (bursts - from) + " bursts");
            long heap = last.get("Total")[1] - after.get(from - 1).get("Total")[1];
            h.assertTrue(heap < 8 << 20, "the heap grew by " + (heap >> 10) + " KB in " + (bursts - from) + " bursts");
            h.succeed();
        });
    }

    /** An operator's clear in the middle of the settling: what the pass held then goes, and so does what its second part held. */
    @GameTest(template = "range", batch = "nuke_memory_clear", timeoutTicks = 60_000, skyAccess = true, manualOnly = true)
    public static void clearInTheMiddleLetsGo(GameTestHelper h) {
        Field f = new Field(h, 1500);
        Detonation[] d = {null};
        boolean[] cleared = {false};
        long[] idleFrom = {-1};
        List<WeakReference<?>> before = new ArrayList<>(), later = new ArrayList<>();
        h.onEachTick(() -> {
            f.pace();
            if (d[0] == null) {
                d[0] = f.burst();
                return;
            }
            if (!cleared[0]) {
                f.watch(d[0], before);
                if (before.size() < 2 || f.world.settleForTest().settledForTest() < 20) return;
                h.assertFalse(f.settled(d[0]), "the settling was over before the clear");
                NuclearStrikes.clear(f.level);
                cleared[0] = true;
                gone(h, before, "after the clear");
                return;
            }
            f.watch(d[0], later);
            if (!f.settled(d[0])) return;
            if (idleFrom[0] < 0) idleFrom[0] = f.level.getGameTime();
            if (f.level.getGameTime() - idleFrom[0] < IDLE) return;
            h.assertTrue(later.size() == 2, "the settling did not go on after the clear");
            gone(h, later, "after the rest of the settling");
            h.succeed();
        });
    }

    /** The server stops in the middle of the settling: nothing of it is held any more, by a thread either. */
    @GameTest(template = "range", batch = "nuke_memory_leave", timeoutTicks = 60_000, skyAccess = true, manualOnly = true)
    public static void leavingTheWorldLetsGo(GameTestHelper h) {
        Field f = new Field(h, 1700);
        Detonation[] d = {null};
        List<WeakReference<?>> held = new ArrayList<>();
        h.onEachTick(() -> {
            f.pace();
            if (d[0] == null) {
                d[0] = f.burst();
                return;
            }
            f.watch(d[0], held);
            if (held.size() < 2 || f.world.settleForTest().settledForTest() < 20) return;
            h.assertFalse(f.settled(d[0]), "the settling was over before the stop");
            h.assertTrue(NuclearWorld.onServerStopping(f.level.getServer()), "the ruin threads did not stop");
            h.assertTrue(RuinWorkers.stopped(), "the ruin pool is still there");
            gone(h, held, "after the stop");
            h.succeed();
        });
    }

    /**
     * A chunk at the edge of the loaded world may wait for a player for hours: that wait keeps nothing of the detonation, and the
     * chunk still gets its ruins when it is loaded whole.
     */
    @GameTest(template = "range", batch = "nuke_memory_edge", timeoutTicks = 4000, skyAccess = true, manualOnly = true)
    public static void waitingChunkKeepsNoRuinData(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        NuclearWorld world = NuclearWorld.get(level);
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        ChunkPos edge = new ChunkPos(pad.x + 1900, pad.z), beside = new ChunkPos(edge.x + 1, edge.z);
        var chunks = level.getChunkSource();
        chunks.addRegionTicket(HELD, edge, 0, edge);
        chunks.addRegionTicket(HELD, beside, 0, beside);
        LevelChunk chunk = level.getChunk(edge.x, edge.z);
        Detonation d = new Detonation(NuclearEvents.get(level).nextId(), new Vec3(edge.getMiddleBlockX() - 30, 65, edge.getMiddleBlockZ()),
                65, KT, true, level.getGameTime() - 10_000, 0, 0, 20_000, 42, SCALE, false, 1, 0, false);
        StrikeGameTests.afterTest(h, () -> {
            chunks.removeRegionTicket(HELD, edge, 0, edge);
            chunks.removeRegionTicket(HELD, beside, 0, beside);
            world.clear(level);
        });
        h.assertTrue(ScarQueue.inRange(edge, d), "the chunk is outside the ruins");
        // below full loading, still in memory
        chunks.removeRegionTicket(HELD, edge, 0, edge);
        int[] stage = {0};
        long[] at = {0};
        List<WeakReference<?>> held = new ArrayList<>();
        h.onEachTick(() -> {
            LockSupport.parkNanos(1_000_000L);
            if (stage[0] == 0) {
                if (chunks.getChunkNow(edge.x, edge.z) != null) return;
                h.assertTrue(NuclearTickets.inMemory(level, edge.toLong()) == chunk, "the chunk left memory");
                world.scars().offer(chunk, d);
                // its plan is ready, and holds the data it was made from
                RuinContext ctx = world.ruins(level, d, level.getGameTime());
                ctx.putDisk(level, DiskShots.parse(level, edge, ChunkSerializer.write(level, RuinSettleScaleGameTests.building(level, edge, 4))));
                RuinContext.Grid grid = ctx.cachedGridForTest(level, edge);
                world.scars().parkForTest(d.id(), edge.toLong(), RuinPlanner.finish(grid, Collapse.solve(grid)));
                held.add(new WeakReference<>(ctx));
                at[0] = level.getGameTime();
                stage[0] = 1;
            } else if (stage[0] == 1) {
                h.assertTrue(world.scars().queued(edge.toLong()), "the chunk no longer waits");
                if (world.ruinsIfKept(d.id()) != null || level.getGameTime() - at[0] < 100) {
                    h.assertTrue(level.getGameTime() - at[0] < 2 * IDLE, "a waiting chunk keeps the detonation's ruin data");
                    return;
                }
                gone(h, held, "while the chunk waits");
                chunks.addRegionTicket(HELD, edge, 0, edge);
                stage[0] = 2;
            } else if (chunk.getExistingData(ModAttachments.CHUNK_SCAR).orElse(0) >= d.id()) {
                h.succeed();
            }
        });
    }

    /**
     * A chunk drops below full loading while its plan is made: the finished plan takes none of the detonation's places, of which there
     * are few, else a view's edge of such chunks stops the settling until the player moves. The chunk gets its ruins when it is whole again.
     */
    @GameTest(template = "range", batch = "nuke_memory_view_edge", timeoutTicks = 4000, skyAccess = true, manualOnly = true)
    public static void planOfAnEdgeChunkTakesNoPlace(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        NuclearWorld world = NuclearWorld.get(level);
        ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        ChunkPos edge = new ChunkPos(pad.x + 2100, pad.z), beside = new ChunkPos(edge.x + 1, edge.z);
        var chunks = level.getChunkSource();
        chunks.addRegionTicket(HELD, edge, 2, edge);
        chunks.addRegionTicket(HELD, beside, 0, beside);
        ChunkPos.rangeClosed(edge, RuinPlanner.REACH).forEach(c -> level.getChunk(c.x, c.z));
        LevelChunk chunk = level.getChunk(edge.x, edge.z);
        Detonation d = new Detonation(NuclearEvents.get(level).nextId(), new Vec3(edge.getMiddleBlockX() - 30, 65, edge.getMiddleBlockZ()),
                65, KT, true, level.getGameTime() - 10_000, 0, 0, 20_000, 42, SCALE, false, 1, 0, false);
        StrikeGameTests.afterTest(h, () -> {
            chunks.removeRegionTicket(HELD, edge, 2, edge);
            chunks.removeRegionTicket(HELD, edge, 0, edge);
            chunks.removeRegionTicket(HELD, beside, 0, beside);
            world.clear(level);
        });
        RuinContext ctx = world.ruins(level, d, level.getGameTime());
        h.assertTrue(ctx.submit(level, chunk), "the chunk got no plan");
        chunks.removeRegionTicket(HELD, edge, 2, edge);
        int[] stage = {0};
        long[] at = {0};
        h.onEachTick(() -> {
            LockSupport.parkNanos(1_000_000L);
            if (stage[0] == 0) {
                if (chunks.getChunkNow(edge.x, edge.z) != null || !ctx.done(edge.toLong())) return;
                h.assertTrue(NuclearTickets.inMemory(level, edge.toLong()) == chunk, "the chunk left memory");
                world.scars().offer(chunk, d);
                at[0] = level.getGameTime();
                stage[0] = 1;
            } else if (stage[0] == 1) {
                h.assertTrue(world.scars().queued(edge.toLong()), "the chunk no longer waits");
                if (ctx.tasks() > 0) {
                    h.assertTrue(level.getGameTime() - at[0] < 100, "the finished plan still takes one of the detonation's places");
                    return;
                }
                chunks.addRegionTicket(HELD, edge, 0, edge);
                stage[0] = 2;
            } else if (chunk.getExistingData(ModAttachments.CHUNK_SCAR).orElse(0) >= d.id()) {
                h.succeed();
            }
        });
    }

    /** A chunk whose ruins cannot be built even on the server thread leaves the queue, and its window waits for nothing. */
    @GameTest(template = "range", batch = "nuke_memory_throws", timeoutTicks = 200, skyAccess = true, manualOnly = true)
    public static void chunkThatThrowsKeepsNoWindow(GameTestHelper h) throws ReflectiveOperationException {
        ServerLevel level = h.getLevel();
        NuclearWorld world = NuclearWorld.get(level);
        ChunkPos pos = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
        // the server thread's plan reads the loaded square
        ChunkPos.rangeClosed(pos, RuinPlanner.REACH).forEach(c -> {
            level.getChunkSource().addRegionTicket(HELD, c, 0, c);
            level.getChunk(c.x, c.z);
        });
        Detonation d = new Detonation(NuclearEvents.get(level).nextId(), new Vec3(pos.getMiddleBlockX() - 30, 65, pos.getMiddleBlockZ()),
                65, KT, true, level.getGameTime() - 10_000, 0, 0, 20_000, 42, SCALE, false, 1, 0, false);
        StrikeGameTests.afterTest(h, () -> {
            ChunkPos.rangeClosed(pos, RuinPlanner.REACH).forEach(c -> level.getChunkSource().removeRegionTicket(HELD, c, 0, c));
            world.clear(level);
        });
        RuinContext ctx = world.ruins(level, d, level.getGameTime());
        ctx.stale(pos.toLong());
        ctx.stale(pos.toLong());
        h.assertTrue(ctx.failed(pos.toLong()), "the background still plans the chunk");
        // broken data of a neighbour: the window cannot be made
        @SuppressWarnings("unchecked")
        Map<Long, RuinContext.Applied> applied = (Map<Long, RuinContext.Applied>) field(ctx, "applied");
        applied.put(new ChunkPos(pos.x + 1, pos.z).toLong(), new RuinContext.Applied(null, null));
        world.scars().offer(level.getChunk(pos.x, pos.z), d);
        h.succeedWhen(() -> {
            h.assertFalse(world.scars().queued(pos.toLong()), "the chunk is still queued");
            h.assertTrue(ctx.memory().windows() == 0, "the window of a chunk that will not be planned is kept");
        });
    }

    /** Saved ground far from everything, wide enough for the ruins of one small burst in its middle. */
    private static final class Field {
        final GameTestHelper h;
        final ServerLevel level;
        final NuclearWorld world;
        final ChunkPos centre;

        Field(GameTestHelper h, int away) {
            this.h = h;
            level = h.getLevel();
            world = NuclearWorld.get(level);
            ChunkPos pad = new ChunkPos(h.absolutePos(new BlockPos(32, 1, 32)));
            centre = new ChunkPos(pad.x + away, pad.z);
            int r = (int) Math.ceil(NuclearWarhead.geometry(level, Vec3.ZERO, KT, false, SCALE).ruinRadius() / 16) + 3, n = 0;
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++, n++) {
                ChunkPos pos = new ChunkPos(centre.x + x, centre.z + z);
                RegionFiles.write(level, pos, ChunkSerializer.write(level, RuinSettleScaleGameTests.building(level, pos, 4)));
            }
            Incoming.LOG.info("NUKEMEMORY field of {} chunks", n);
            StrikeGameTests.afterTest(h, () -> {
                NuclearStrikes.resetForTest(level);
                ua.zentix.incoming.grid.Blackouts.restore(level, null, 0, 0);
            });
        }

        Detonation burst() {
            return NuclearWarhead.detonate(level, new Vec3(centre.getMiddleBlockX(), 65, centre.getMiddleBlockZ()), KT, false, null, SCALE);
        }

        /** Disk and threads work in wall time; chunks leave memory in a tick's spare time, which a GameTest server does not have. */
        void pace() {
            LockSupport.parkNanos(2_000_000L);
            var map = level.getChunkSource().chunkMap;
            if (map.toDrop.isEmpty() && map.pendingUnloads.isEmpty()) return;
            int[] opportunities = {256};
            level.getChunkSource().tick(() -> opportunities[0]-- > 0, false);
        }

        boolean settled(Detonation d) {
            RuinProgress.Pass p = RuinProgress.get(level).passIfPresent(d.id());
            return p != null && p.complete && p.pending.isEmpty();
        }

        /** Remembers, once each and without holding them, the pass's layout and the detonation's ruin data. */
        void watch(Detonation d, List<WeakReference<?>> held) {
            Object order = field(world.settleForTest(), "order");
            RuinContext ctx = world.ruinsIfKept(d.id());
            if (held.isEmpty() && order != null && ctx != null && ctx.shotCount() > 0) {
                held.add(new WeakReference<>(order));
                held.add(new WeakReference<>(ctx));
            }
        }
    }

    private static void gone(GameTestHelper h, List<WeakReference<?>> held, String when) {
        // a worker finishing the last plan lets go a little later
        for (int i = 0; i < 20 && held.stream().anyMatch(r -> !r.refersTo(null)); i++) {
            live();
            LockSupport.parkNanos(50_000_000L);
        }
        for (WeakReference<?> r : held) h.assertTrue(r.refersTo(null), "still held " + when + ": " + r.get());
    }

    /** The mod's live objects after a full collection by class: {instances, bytes}; "Total" of all classes ({@code jcmd GC.class_histogram}). */
    private static Map<String, long[]> live() {
        String text;
        try {
            text = (String) ManagementFactory.getPlatformMBeanServer().invoke(new ObjectName("com.sun.management:type=DiagnosticCommand"), "gcClassHistogram",
                    new Object[]{new String[0]}, new String[]{String[].class.getName()});
        } catch (JMException e) {
            throw new GameTestAssertException("no class histogram: " + e);
        }
        Map<String, long[]> out = new HashMap<>();
        for (String line : text.split("\n")) {
            String[] w = line.trim().split("\\s+");
            // the mod's own and the sum: a map of every class is 4 MB, and the test keeps one a burst
            if (w.length >= 4 && w[3].startsWith("ua.zentix.")) out.merge(w[3], new long[]{Long.parseLong(w[1]), Long.parseLong(w[2])}, (a, b) -> new long[]{a[0] + b[0], a[1] + b[1]});
            else if (w.length == 3 && w[0].equals("Total")) out.put("Total", new long[]{Long.parseLong(w[1]), Long.parseLong(w[2])});
        }
        return out;
    }

    private static long sum(Map<String, long[]> live, int what) {
        return live.entrySet().stream().filter(e -> !e.getKey().equals("Total")).mapToLong(e -> e.getValue()[what]).sum();
    }

    private static Object field(Object value, String name) {
        try {
            var field = value.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
