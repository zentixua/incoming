package ua.zentix.incoming.nuclear.world;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import ua.zentix.base.api.Material;
import ua.zentix.base.api.Shock;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.BlastModel;

import java.util.concurrent.locks.LockSupport;
import java.util.function.UnaryOperator;

/** The ways a chunk's ruins come to be planned (on the server's thread, in the background, from the disk, over a flash), each on its own, for tests to compare. */
public final class RuinPlans {
    private RuinPlans() {}

    /**
     * Whether a block broken at {@code pos} lands as rubble (the share its material leaves, by position). A broken block on the ground falls nowhere, so its rubble lands back on its own cell.
     */
    public static boolean leavesRubble(BlockPos pos, BlockState state) {
        return RuinPlanner.hash(pos.getX(), pos.getY(), pos.getZ(), 71) < Blast.props(state).stuff().rubble();
    }

    /**
     * Fresh chunk plan (without detonation cache), on server or background threads (server
     * thread awaits task). Matching plans through both paths: background solver reads no world.
     */
    public static RuinPlan planFresh(ServerLevel level, Detonation d, LevelChunk chunk, boolean background) {
        RuinContext ctx = new RuinContext(level, d);
        if (!background) return RuinPlanner.plan(level, ctx, chunk);
        if (!ctx.submit(level, chunk)) throw new IllegalStateException("ruin background threads busy");
        return await(level, ctx, chunk);
    }

    /**
     * Chunk plan from disk-read snapshots ({@link DiskShots}), background solver; chunk and
     * neighbors serialized as world would ({@code ChunkSerializer.write}), parsed as outside-memory chunks;
     * window uses only these (in-memory chunk snapshot, {@link RuinContext#shot}, would replace disk snapshot).
     */
    public static RuinPlan planFromDisk(ServerLevel level, Detonation d, LevelChunk chunk) {
        return planFromDisk(level, d, chunk, UnaryOperator.identity());
    }

    /** Same with serialized data as actually stored ({@code onDisk}: e.g. upgraded 1.17-world chunk). */
    public static RuinPlan planFromDisk(ServerLevel level, Detonation d, LevelChunk chunk, UnaryOperator<CompoundTag> onDisk) {
        RuinContext ctx = new RuinContext(level, d);
        putWindow(level, ctx, chunk.getPos(), onDisk);
        return fromCachedDisk(level, ctx, chunk.getPos());
    }

    /** The window of a chunk read as if from the disk, though it is in memory. */
    private static void putWindow(ServerLevel level, RuinContext ctx, ChunkPos c, UnaryOperator<CompoundTag> onDisk) {
        for (int dx = -RuinPlanner.REACH; dx <= RuinPlanner.REACH; dx++) {
            for (int dz = -RuinPlanner.REACH; dz <= RuinPlanner.REACH; dz++) {
                LevelChunk n = level.getChunkSource().getChunkNow(c.x + dx, c.z + dz);
                if (n == null) throw new IllegalStateException("neighbour " + (c.x + dx) + ", " + (c.z + dz) + " not loaded");
                DiskShots.Read read = DiskShots.parse(level, new ChunkPos(c.x + dx, c.z + dz),
                        onDisk.apply(ChunkSerializer.write(level, n)));
                if (read.skip() != null) throw new IllegalStateException("chunk from disk not parsed: " + read.skip());
                ctx.putDisk(level, read);
            }
        }
    }

    /** Chunk plan from disk-snapshot window cached in {@code ctx} ({@link RuinContext#putDisk}), background solver. */
    private static RuinPlan fromCachedDisk(ServerLevel level, RuinContext ctx, ChunkPos c) {
        RuinContext.Grid g = ctx.cachedGridForTest(level, c);
        for (int dx = -RuinContext.Grid.R; dx <= RuinContext.Grid.R; dx++) {
            for (int dz = -RuinContext.Grid.R; dz <= RuinContext.Grid.R; dz++) {
                if (g.at(dx, dz) == null || !g.at(dx, dz).fromDisk()) throw new IllegalStateException("window of " + c + " not from disk at " + dx + ", " + dz);
            }
        }
        return RuinPlanner.finish(g, Collapse.solve(g));
    }

    /**
     * Background plan for in-memory chunk as ruin queue builds it ({@link ScarQueue}): window uses in-memory
     * neighbor snapshots, disk for remainder ({@link RuinContext#requestWindow}); neighbor absent as whole disk chunk means solid
     * mass in window. {@code window}: [0] disk neighbors read, [1] those absent as whole disk chunks.
     */
    public static RuinPlan planWithWindow(ServerLevel level, Detonation d, LevelChunk chunk, int[] window) {
        RuinContext ctx = new RuinContext(level, d);
        long until = System.nanoTime() + 60_000_000_000L;
        while (ctx.requestWindow(level, chunk.getPos()) > 0) {
            if (System.nanoTime() > until) throw new IllegalStateException("window neighbours not read from disk within a minute");
            LockSupport.parkNanos(1_000_000L);
        }
        window[0] = ctx.windowReads;
        window[1] = ctx.windowAbsent;
        if (!ctx.submit(level, chunk)) throw new IllegalStateException("ruin background threads busy");
        return await(level, ctx, chunk);
    }

    /**
     * Flash-layer chunk plan as built by detonation ruins whose snapshots are gone (evicted,
     * retaken): discard all detonation snapshots/fractures; retake window from pre-flash world
     * ({@link RuinPlan#unflash}). {@code way}: 0 server thread, 1 background, 2 disk: chunk/neighbors
     * serialized as world would, parsed ({@link DiskShots}), window only from them (same solver as
     * background threads).
     */
    public static RuinPlan planOverFlash(ServerLevel level, Detonation d, LevelChunk chunk, int way) {
        RuinContext ctx = NuclearWorld.get(level).ruins(level, d, level.getGameTime());
        ctx.dropShotsForTest();
        if (way == 0) return RuinPlanner.plan(level, ctx, chunk);
        if (way == 1) {
            if (!ctx.submit(level, chunk)) throw new IllegalStateException("ruin background threads busy");
            return await(level, ctx, chunk);
        }
        putWindow(level, ctx, chunk.getPos(), UnaryOperator.identity());
        RuinPlan plan = fromCachedDisk(level, ctx, chunk.getPos());
        ctx.dropShotsForTest();
        return plan;
    }

    private static RuinPlan await(ServerLevel level, RuinContext ctx, LevelChunk chunk) {
        long until = System.nanoTime() + 60_000_000_000L;
        while (!ctx.done(chunk.getPos().toLong())) {
            if (System.nanoTime() > until) throw new IllegalStateException("background plan not ready within a minute");
            LockSupport.parkNanos(1_000_000L);
        }
        RuinPlan plan = ctx.collect(level, chunk);
        if (plan == null) throw new IllegalStateException("background plan failed");
        return plan;
    }

    /**
     * Plan-cost measurement (tests): {collapse time, completion time}, ns, for chunk whose fractures already in detonation cache
     * ({@link RuinPlanner#blastsReady}).
     */
    public static long[] timedParts(ServerLevel level, Detonation d, LevelChunk chunk) {
        RuinContext ctx = NuclearWorld.get(level).ruins(level, d, level.getGameTime());
        RuinContext.Grid g = ctx.grid(level, chunk.getPos(), false);
        long t0 = System.nanoTime();
        Collapse c = Collapse.solve(g);
        long t1 = System.nanoTime();
        RuinPlanner.finish(g, c);
        return new long[]{t1 - t0, System.nanoTime() - t1};
    }

    /**
     * Ground trace without ruins ({@link RuinPlanner#scorch}) for in-memory chunk, with same detonation shadow heightmaps as
     * {@link #RuinPlanner.plan(ServerLevel, Detonation, LevelChunk)}.
     */
    public static RuinPlan scorch(ServerLevel level, Detonation d, LevelChunk chunk) {
        RuinContext ctx = NuclearWorld.get(level).ruins(level, d, level.getGameTime());
        RuinContext.Grid g = ctx.grid(level, chunk.getPos(), false);
        return RuinPlanner.scorch(ctx.scorchGrid(level, g.at(0, 0), Blast.SERVER));
    }

    /**
     * Incident ground pressure, psi, where the wave can tear off a plant: the blow on its exposed face reaches
     * the weakest plant's strength.
     */
    public static double plantBreakPsi() {
        double lo = 0, hi = 50, tears = Material.PLANT.bend() * 0.85;
        for (int i = 0; i < 40; i++) {
            double mid = (lo + hi) / 2;
            if (Shock.reflected(BlastModel.kpa(mid) * 1000) >= tears) hi = mid;
            else lo = mid;
        }
        return lo;
    }
}
