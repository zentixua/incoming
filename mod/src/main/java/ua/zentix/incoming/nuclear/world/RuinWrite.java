package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.Container;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.lighting.SkyLightEngine;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.compat.DhUpdates;
import ua.zentix.incoming.compat.SableTerrain;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.incoming.work.BlockLighting;
import ua.zentix.incoming.work.ChunkDelivery;

import java.util.List;

/**
 * Puts a plan's cells into its chunk ({@link RuinPlan#apply}, {@link RuinPlan#applyFlash}): blocks straight into the sections, then once for the chunk what
 * {@code LevelChunk.setBlockState} does for each block (heights, sky, light, packets, distant terrain); block entities go through the world. One object, one
 * write; fields carry what a later phase reads. Server thread.
 */
public final class RuinWrite {
    /** Fluid ticks per second per chunk (rest in later seconds). */
    private static final int FLUID_TICKS = 64;
    /** First fluid-tick delay after replacement, ticks. */
    static final int FLUID_DELAY = 5;
    /** A world-path block replacement this long (a tick share) logs where and which neighbour chunks it loaded. */
    private static final long SLOW_BLOCK_NANOS = 20_000_000L;
    /** Slow-block lines logged per game process (first ones: the pattern, not every chunk). */
    private static final int SLOW_BLOCK_LINES = 20;
    private static int slowBlockLines;
    /**
     * Log: replacement-stage times, ns, plan check, positions/fires in sections (plus section emptiness to light
     * engine), heightmaps/sky sources, light/player packets, world-path block entities.
     */
    static final long[] PHASES = new long[5];
    /** Log: longest world-path part, time (ns), chunk, world-path position count (since previous line). */
    static long slowestWorldNanos, slowestWorldChunk;
    static int slowestWorldCells;
    /** This chunk: longest world-path block replacement and Distant Horizons LOD call, ns. */
    @Nullable
    static BlockState slowestWorldBlock;
    static long slowestWorldBlockNanos, slowestWorldDhNanos;

    private final RuinPlan plan;
    private final int[] cells;
    private final BlockState[] states;
    private final ServerLevel level;
    private final LevelChunk chunk;
    private final ChunkPos pos;
    private final int x0, z0, minY;
    private final BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
    // plan positions directly in sections like setBlock (also changes section in place while light thread reads
    // chunk), without per-block overhead; block entities/POIs through world afterward (onRemove:
    // contents, chest halves, Create belts)
    private final LevelChunkSection[] now;
    // changed sections and previous emptiness (bit per section, can exceed 64 sections)
    private final long[] touched, wasEmpty;
    // Sable sees state immediately before write (over layer, not plan's pre-flash world)
    @Nullable
    private final BlockState[] was;
    @Nullable
    private final Int2IntOpenHashMap standing;
    private ChunkHolder holder;
    private List<ServerPlayer> players = List.of();
    private boolean watched, ticking, whole, sections;
    private int changed;
    /** Some blocks change light; some went through the world, which finds theirs itself. */
    private boolean anyLight, anySlow;
    private BlockState slowBlock;
    private long slowBlockNanos;

    /** The caller tells the players of it. */
    private final boolean told;

    /**
     * @param standing plan positions left as they are ({@link RuinPlan#standing})
     */
    RuinWrite(RuinPlan plan, ServerLevel level, LevelChunk chunk, @Nullable Int2IntOpenHashMap standing, boolean told) {
        this.plan = plan;
        cells = plan.cells;
        states = plan.states;
        this.told = told;
        this.standing = standing;
        this.level = level;
        this.chunk = chunk;
        pos = chunk.getPos();
        x0 = pos.getMinBlockX();
        z0 = pos.getMinBlockZ();
        minY = chunk.getMinBuildHeight();
        now = chunk.getSections();
        touched = new long[(now.length + 63) >> 6];
        wasEmpty = new long[touched.length];
        was = SableTerrain.present() && SableTerrain.watched(level, chunk) ? new BlockState[cells.length] : null;
    }

    /**
     * All of it, once.
     *
     * @param t         when the work on this chunk began, ns
     * @param untouched chunk blocks same as plan snapshot ({@link RuinPlan#sameBlocks}) and all of the plan is written
     * @param far       tick from which the distant terrain gets the chunk
     */
    void run(long t, boolean untouched, long far) {
        PHASES[0] += System.nanoTime() - t;
        t = System.nanoTime();
        // One write in phases, each loop its own small method, so a deoptimisation on a branch first taken at the
        // front (a city chunk after field chunks) costs C2 a small recompile: a single write method compiles to 100-135 kB
        // and recompiles on each such branch (1 Mt over a city at 3 km: six recompiles, 3.85 CPU-s in the 4 s of the
        // front, on cores the client's render thread waits for). RuinWriteShapeTest holds the phase sizes.
        cells();
        Fires.wrote(level, chunk);
        if (was != null) sable();
        sectionStatus();
        PHASES[1] += System.nanoTime() - t;
        t = System.nanoTime();
        // heightmaps/sky sources from plan; chunk edited since plan outside plan positions (block inside house), or
        // column “before” value differs, so rescan all plan columns from chunk
        if (!untouched || !setHeights()) rescanColumns();
        PHASES[2] += System.nanoTime() - t;
        t = System.nanoTime();
        deltas();
        light();
        if (plan.fluidTicks.length > 0) fluids();
        PHASES[3] += System.nanoTime() - t;
        t = System.nanoTime();
        chunk.setUnsaved(true);
        slowCells();
        // viewed but non-ticking chunk (view edge): send full chunk via vanilla
        if (watched && !ticking && !whole) {
            for (ServerPlayer p : players) p.connection.chunkSender.markChunkPendingToSend(chunk);
        }
        // after the block entities: the whole chunk carries them too
        if (whole) ChunkDelivery.wholeAfterLight(level, chunk, changed, anyLight || anySlow);
        // Distant Horizons LOD: ruins with wave, not next chunk save
        long dh = System.nanoTime();
        if (far > level.getGameTime()) DhUpdates.markUnlessMore(level, pos, far);
        else DhUpdates.markFallen(level, pos, far, plan.lowered());
        long took = System.nanoTime() - t;
        dh = System.nanoTime() - dh;
        PHASES[4] += took;
        if (took > slowestWorldNanos) slowest(took, dh);
    }

    /** Plan positions into sections. */
    private void cells() {
        for (int k = 0; k < cells.length; k++) {
            int c = cells[k];
            if ((c & RuinPlan.SLOW) != 0 || standing != null && standing.containsKey(k)) continue;
            int i = RuinPlan.section(c);
            LevelChunkSection s = now[i];
            BlockState state = states[(c >>> RuinPlan.STATE_SHIFT) & RuinPlan.STATE_MASK];
            BlockState live = s.getBlockState(c & 15, (c >> 8) & 15, (c >> 4) & 15);
            if (!RuinPlan.bit(touched, i)) {
                RuinPlan.set(touched, i);
                if (s.hasOnlyAir()) RuinPlan.set(wasEmpty, i);
            }
            s.setBlockState(c & 15, (c >> 8) & 15, (c >> 4) & 15, state, false);
            if (was != null) was[k] = live;
        }
    }

    /** Sable keeps world-block copies near craft, observes only LevelChunk.setBlockState: notify near craft. */
    private void sable() {
        for (int k = 0; k < cells.length; k++) {
            if (was[k] == null) continue;
            int c = cells[k];
            RuinPlan.at(m, c, x0, z0, minY);
            SableTerrain.changed(level, chunk, m.getX(), m.getY(), m.getZ(), was[k], states[(c >>> RuinPlan.STATE_SHIFT) & RuinPlan.STATE_MASK]);
        }
    }

    /** Sections that became empty or stopped being empty tell the light engine. */
    private void sectionStatus() {
        LevelLightEngine light = level.getChunkSource().getLightEngine();
        for (int i = 0; i < now.length; i++) {
            if (!RuinPlan.bit(touched, i)) continue;
            boolean empty = now[i].hasOnlyAir();
            if (RuinPlan.bit(wasEmpty, i) != empty) light.updateSectionStatus(SectionPos.of(pos, chunk.getSectionYFromSectionIndex(i)), empty);
        }
    }

    /** Small changes go as section packets unless a pending whole delivery will carry this write too. */
    private void deltas() {
        holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(pos.toLong());
        players = holder == null ? List.of() : ChunkDelivery.viewers(holder);
        watched = !players.isEmpty();
        ticking = watched && holder.getTickingChunk() != null;
        if (ticking) {
            for (int c : cells) if ((c & RuinPlan.SLOW) == 0) changed++;
        }
        if (told) return;
        whole = (ticking && ChunkDelivery.whole(changed)) || ChunkDelivery.waiting(level, chunk);
        sections = ticking && !whole;
        if (!sections) return;
        ChunkDelivery.deltas(changed);
        for (int c : cells) if ((c & RuinPlan.SLOW) == 0) holder.blockChanged(RuinPlan.at(m, c, x0, z0, minY));
    }

    /** Light checks in one engine task. */
    private void light() {
        BlockLighting.changed(level, chunk);
        // the light of what goes through the world is checked there
        LongArrayList at = new LongArrayList();
        for (int c : cells) if ((c & (RuinPlan.LIGHT | RuinPlan.SLOW)) == RuinPlan.LIGHT) at.add(RuinPlan.at(m, c, x0, z0, minY).asLong());
        anyLight = !at.isEmpty();
        checkLight(level.getChunkSource().getLightEngine(), pos, at.toLongArray());
    }

    /**
     * Fluid beside breach (neighbors too) gets tick like neighbor setBlock, staggered by position hash, at most
     * FLUID_TICKS per second: replacement wakes no neighbors, unticked water would stand as wall.
     */
    private void fluids() {
        for (int k = 0; k < plan.fluidTicks.length; k++) {
            m.set(plan.fluidTicks[k]);
            // neighbor unloaded (ready plan needs no neighbors): no tick; chunk load does not schedule one, so water
            // stands until nearby block update
            if (!Terrain.ready(level, m)) continue;
            BlockState st = level.getBlockState(m);
            if (st.getFluidState().isEmpty()) continue;
            level.scheduleTick(m.immutable(), st.getFluidState().getType(), fluidDelay(k, m.getX(), m.getY(), m.getZ()));
        }
    }

    /**
     * World-path positions (block entities, POIs) and landed containers' contents. Logs the chunk's longest block:
     * onRemove may be costly (entire Create shaft network traversed, belt removes whole chain).
     */
    private void slowCells() {
        for (int c : cells) if ((c & RuinPlan.SLOW) != 0) {
            anySlow = true;
            break;
        }
        if (!anySlow && plan.moves.length == 0) return;
        int readyBefore = anySlow ? readyMask(level, pos) : 0;
        int radiusBefore = anySlow && slowBlockLines < SLOW_BLOCK_LINES ? plan.neighbourRadius(level, chunk) : 0;
        // landed containers: contents (or unopened loot table) read before the source is cleared, written into the
        // landed block entity after it is placed
        CompoundTag[] carried = plan.moves.length == 0 ? null : new CompoundTag[plan.moves.length / 2];
        for (int k = 0; carried != null && k < carried.length; k++) {
            BlockEntity be = level.getBlockEntity(m.set(plan.moves[2 * k]));
            if (be instanceof Container) carried[k] = be.saveWithoutMetadata(level.registryAccess());
        }
        BlockPos slowAt = null;
        for (int c : cells) {
            if ((c & RuinPlan.SLOW) == 0) continue;
            RuinPlan.at(m, c, x0, z0, minY);
            BlockState old = chunk.getBlockState(m);
            long b = System.nanoTime();
            ColumnScar.replace(level, m, old, states[(c >>> RuinPlan.STATE_SHIFT) & RuinPlan.STATE_MASK]);
            b = System.nanoTime() - b;
            if (b > slowBlockNanos) {
                slowBlockNanos = b;
                slowBlock = old;
                slowAt = m.immutable();
            }
        }
        if (slowBlockNanos > SLOW_BLOCK_NANOS) logSlowBlock(slowAt, slowBlock, slowBlockNanos, readyBefore, radiusBefore);
        for (int k = 0; carried != null && k < carried.length; k++) {
            if (carried[k] == null) continue;
            BlockEntity be = level.getBlockEntity(m.set(plan.moves[2 * k + 1]));
            if (be instanceof Container) {
                be.loadWithComponents(carried[k], level.registryAccess());
                changed(level, be);
            }
        }
    }

    /** The slowest world write so far: this one. */
    private void slowest(long took, long dh) {
        slowestWorldNanos = took;
        slowestWorldChunk = pos.toLong();
        int slow = 0;
        for (int c : cells) if ((c & RuinPlan.SLOW) != 0) slow++;
        slowestWorldCells = slow;
        slowestWorldBlock = slowBlock;
        slowestWorldBlockNanos = slowBlockNanos;
        slowestWorldDhNanos = dh;
    }

    /** Bit {@code (dx + 1) * 3 + (dz + 1)} set for each ready chunk of the 3×3 square around {@code pos}. */
    private static int readyMask(ServerLevel level, ChunkPos pos) {
        int mask = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) if (Terrain.ready(level, pos.x + dx, pos.z + dz)) mask |= 1 << ((dx + 1) * 3 + dz + 1);
        }
        return mask;
    }

    /**
     * Slow world-path replacement: position in the chunk, plan neighbour radius, and chunks of the 3×3 square that became
     * ready during it. Neighbours the queue awaited ({@link RuinPlan#neighbourRadius}) are ready before; a chunk turning ready
     * here was loaded synchronously inside the call (rerun 07.11.2026: Sable reading a shulker box in a neighbour chunk
     * cost up to 170 ms per block).
     */
    private void logSlowBlock(@Nullable BlockPos at, @Nullable BlockState state, long nanos, int before, int radius) {
        if (slowBlockLines >= SLOW_BLOCK_LINES || at == null) return;
        slowBlockLines++;
        int loaded = readyMask(level, pos) & ~before;
        StringBuilder chunks = new StringBuilder();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((loaded & 1 << ((dx + 1) * 3 + dz + 1)) == 0) continue;
                chunks.append(chunks.isEmpty() ? "" : ", ").append('[').append(pos.x + dx).append(", ").append(pos.z + dz).append(']');
            }
        }
        Incoming.LOG.warn("Slow ruin block {} at {} {} {} (in chunk {} {}) in chunk {}: {} ms; plan neighbour radius {}, own chunk ready {}; "
                        + "chunks loaded during the swap: {}", state, at.getX(), at.getY(), at.getZ(), at.getX() & 15, at.getZ() & 15, pos,
                String.format(java.util.Locale.ROOT, "%.1f", nanos / 1e6), radius,
                level.getChunkSource().getChunkNow(pos.x, pos.z) == chunk, chunks.isEmpty() ? "none" : chunks);
    }

    /**
     * Chunk light checks in one light-engine task (like {@code LevelLightEngine.checkBlock} on its thread), not
     * one mailbox task per position: hundreds per chunk, thousands of chunks within seconds. Non-vanilla light engine
     * (another mod) uses individual {@code checkBlock} calls.
     */
    private static void checkLight(LevelLightEngine light, ChunkPos pos, long[] at) {
        if (at.length == 0) return;
        // block engine always present; absent means another mod computes light (Starlight, ScalableLux): task would be empty
        if (light instanceof ThreadedLevelLightEngine threaded && light.blockEngine != null && vanilla(light.blockEngine, BlockLightEngine.class)
                && vanilla(light.skyEngine, SkyLightEngine.class)) {
            var block = light.blockEngine;
            var sky = light.skyEngine;
            threaded.addTask(pos.x, pos.z, ThreadedLevelLightEngine.TaskType.PRE_UPDATE, () -> {
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
                for (long a : at) {
                    p.set(a);
                    block.checkBlock(p);
                    if (sky != null) sky.checkBlock(p);
                }
            });
            return;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (long a : at) light.checkBlock(p.set(a));
    }

    /**
     * Column heightmaps/sky sources from plan. Live pre-ruin value differs (column edited since plan):
     * false, nothing changed; caller rescans plan columns from chunk.
     */
    private boolean setHeights() {
        ChunkSkyLightSources sky = chunk.getSkyLightSources();
        for (int k = 0; k < plan.heights.length; k += 3) {
            int key = plan.heights[k], column = key >> 3, type = key & 7;
            int was = type == RuinPlan.SKY ? sky.get(column) : chunk.getOrCreateHeightmapUnprimed(RuinPlan.HEIGHTMAP_TYPES[type]).getFirstAvailable(column & 15, column >> 4);
            if (was != plan.heights[k + 1]) return false;
        }
        for (int k = 0; k < plan.heights.length; k += 3) {
            int key = plan.heights[k], column = key >> 3, type = key & 7;
            if (type == RuinPlan.SKY) sky.set(column, plan.heights[k + 2]);
            else chunk.getOrCreateHeightmapUnprimed(RuinPlan.HEIGHTMAP_TYPES[type]).setHeight(column & 15, column >> 4, plan.heights[k + 2]);
        }
        return true;
    }

    /**
     * Heightmaps/lower sky sources of all plan-position columns from chunk after writes, like
     * {@code Heightmap.primeHeightmaps} and {@code ChunkSkyLightSources.fillFrom}, one pass per column for all
     * maps/sky, only downward from highest plan position: replacement changed nothing above, live world value
     * there valid. Chunk edited since plan (roof above gutted house broken, lowering height to a floor
     * removed by plan), so plan values may be stale. Columns without plan positions untouched, world
     * maintained them; world-path block entities/POIs changed afterward.
     */
    private void rescanColumns() {
        int[] top = new int[256];
        java.util.Arrays.fill(top, Integer.MIN_VALUE);
        for (int c : cells) {
            if ((c & RuinPlan.SLOW) != 0) continue;
            int y = minY + (RuinPlan.section(c) << 4) + ((c >> 8) & 15);
            if (y > top[c & 0xFF]) top[c & 0xFF] = y;
        }
        ChunkSkyLightSources sky = chunk.getSkyLightSources();
        Heightmap[] maps = new Heightmap[RuinPlan.HEIGHTMAP_TYPES.length];
        for (int i = 0; i < maps.length; i++) maps[i] = chunk.getOrCreateHeightmapUnprimed(RuinPlan.HEIGHTMAP_TYPES[i]);
        BlockPos.MutableBlockPos upper = new BlockPos.MutableBlockPos(), lower = new BlockPos.MutableBlockPos();
        for (int column = 0; column < 256; column++) {
            int t = top[column];
            if (t == Integer.MIN_VALUE) continue;
            int lx = column & 15, lz = column >> 4, x = x0 + lx, z = z0 + lz;
            // search values at/below highest plan position (above belongs to unchanged block over plan)
            int open = 0;
            for (int i = 0; i < maps.length; i++) if (maps[i].getFirstAvailable(lx, lz) <= t + 1) open |= 1 << i;
            boolean skyOpen = sky.get(column) <= t + 1;
            BlockState above = chunk.getBlockState(upper.set(x, t + 1, z));
            for (int y = t; y >= minY - 1 && (open != 0 || skyOpen); y--) {
                BlockState below = chunk.getBlockState(lower.set(x, y, z));
                for (int i = 0; open != 0 && i < maps.length; i++) {
                    if ((open & 1 << i) != 0 && y >= minY && RuinPlan.HEIGHTMAP_TYPES[i].isOpaque().test(below)) {
                        maps[i].setHeight(lx, lz, y + 1);
                        open &= ~(1 << i);
                    }
                }
                if (skyOpen) {
                    upper.set(x, y + 1, z);
                    if (below.getLightBlock(chunk, lower) != 0 || Shapes.faceShapeOccludes(LightEngine.getOcclusionShape(chunk, upper, above, Direction.DOWN),
                            LightEngine.getOcclusionShape(chunk, lower, below, Direction.UP))) {
                        sky.set(column, y + 1);
                        skyOpen = false;
                    }
                }
                above = below;
            }
            for (int i = 0; i < maps.length; i++) if ((open & 1 << i) != 0) maps[i].setHeight(lx, lz, minY);
            if (skyOpen) sky.set(column, minY - 1);
        }
    }

    private static boolean vanilla(@Nullable Object engine, Class<?> type) {
        return engine == null || engine.getClass() == type;
    }

    /**
     * Delay to plan fluid tick {@code k}: {@link #FLUID_TICKS} per second in order, within second
     * staggered by position hash.
     */
    static int fluidDelay(int k, int x, int y, int z) {
        return FLUID_DELAY + 20 * (k / FLUID_TICKS) + (int) (RuinPlanner.hash(x, y, z, 37) * 20);
    }

    /** Toppled-trunk log on neighboring chunk surface (after its ruins), unless structure there. */
    public static void placeLog(ServerLevel level, long at, BlockState log) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos().set(at);
        if (!Terrain.ready(level, m) || !NuclearTickets.aroundLoaded(level, m)) return;
        m.setY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, m.getX(), m.getZ()));
        BlockState was = level.getBlockState(m);
        if (was.canBeReplaced()) ColumnScar.replace(level, m, was, log);
    }

    /**
     * {@link BlockEntity#setChanged} without loading a neighbour chunk: its
     * comparator update ({@code Level.updateNeighbourForOutputSignal}) reads blocks up to two away (and a comparator it
     * notifies up to two beyond that), the second step
     * (through a redstone conductor) without vanilla's hasChunk guard, and that guard admits a requested chunk still
     * loading; a ready plan's neighbours need not be loaded. A dispenser on a chunk edge loaded one synchronously, the
     * tick stalled 3.7 s (300 kt over Zearth, 08.11). With a neighbour not loaded the comparators there, if any, update
     * on their own next block update; the chunk is marked unsaved either way.
     */
    public static void changed(ServerLevel level, BlockEntity be) {
        BlockPos p = be.getBlockPos();
        level.blockEntityChanged(p);
        BlockState state = be.getBlockState();
        if (state.isAir()) return;
        // vanilla reads two blocks away, the comparator it notifies two more (its input and side through a block)
        for (int dx = -4; dx <= 4; dx += 8) {
            for (int dz = -4; dz <= 4; dz += 8) {
                if (level.getChunkSource().getChunkNow((p.getX() + dx) >> 4, (p.getZ() + dz) >> 4) == null) return;
            }
        }
        level.updateNeighbourForOutputSignal(p, state.getBlock());
    }
}
