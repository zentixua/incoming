package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.compat.SubLevels;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;

/**
 * The ruin support law ({@link Collapse}: what lost support falls) for a conventional strike. The strike's explosions
 * removed some blocks; every chunk within {@link Collapse#C} of a removal is solved in its own window, exactly as a
 * nuclear chunk is, over the world as it stood (live snapshots with overlapping impacts' removals put back,
 * {@link RuinWindow#restoring}) and with the removals as the window chunks' fractures. Result: positions the law drops
 * (beyond the strike's own removals) in the order to drop them, their states, what lands as rubble, fluid beside them.
 * <p>
 * Server thread takes the snapshots in timed portions ({@link #snapshot}); the solve runs on the game's background
 * workers ({@code Util.backgroundExecutor}). At most {@link #MAX_SOLVES} collapses hold snapshots, a solve or an
 * unconsumed result at a time across the server ({@link #tryReserve}): a salvo's collapses wait for a slot instead of
 * piling up. Chunks not ready are missing from the window: solid mass
 * that supports, as at a nuclear window edge; no chunk is loaded. Sable plot-grid chunks are missing too (craft blocks
 * are not the world).
 */
public final class StrikeSupport {
    /** Chunks within this distance of a removal can lose support: the exact band of a chunk's solve ({@link Collapse}). */
    public static final int REACH = Collapse.C;
    /**
     * Real material a fallen wall or floor block stands for in the collapse dust, m³ per block ({@link
     * Debris#SOLID_SHARE}, est.: a real wall or slab is 0.15–0.3 m of the block's metre).
     */
    public static final double MATERIAL = Debris.SOLID_SHARE;

    /**
     * Rubble a block of the strike at {@code p} leaves when the blast breaks it ({@link #rubbleState}); null for a block
     * that {@linkplain #keepsDrops keeps its drops}, which the blast breaks as the game does instead. Server thread, before
     * the block is removed.
     */
    public static @Nullable BlockState rubbleOf(ServerLevel level, BlockPos p, BlockState st) {
        if (keepsDrops(level, p, st, st.hasBlockEntity() ? level.getBlockEntity(p) : null)) return null;
        return rubbleState(st, p.getX(), p.getY(), p.getZ());
    }

    /**
     * Rubble a block {@code st} at {@code x y z} leaves by its material alone: the share of its own element ({@link
     * #rubbleShare}) by the nuclear landing's hash and rubble kinds, as a collapsed block; null for the rest and for blocks
     * that leave none (glass, leaves, plants). Callers first ask {@link #keepsDrops} (or {@link #rubbleOf}). Server thread.
     */
    public static @Nullable BlockState rubbleState(BlockState st, int x, int y, int z) {
        Blast.Props props = Blast.props(st);
        if (!props.rubble() || RuinPlanner.hash(x, y, z, 71) >= rubbleShare(st)) return null;
        return Collapse.rubbleOf(st, props, x, y, z);
    }

    /** Sides an inventory may be reached from: the side-less view first ({@code null}), then each face. */
    private static final net.minecraft.core.Direction[] SIDES = {null, net.minecraft.core.Direction.DOWN, net.minecraft.core.Direction.UP,
            net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.EAST};

    /**
     * Whether a strike removes this block as the game breaks one, its item and what it holds dropped, and never turns it
     * into rubble or dust: its item or contents matter. Any block with a block entity (a sign, a banner, a head, a bed, a
     * chest, a beacon) and any block an inventory is reachable in from some side through the loader's item-handler
     * capability (modded storage, a composter). The one rule for the collapse's fall ({@code StrikeCollapse}) and the
     * blast's thrown rubble ({@link #rubbleOf}). Server thread, at the block's position before removal.
     */
    public static boolean keepsDrops(ServerLevel level, BlockPos p, BlockState st, net.minecraft.world.level.block.entity.@Nullable BlockEntity be) {
        if (st.hasBlockEntity()) return true;
        for (net.minecraft.core.Direction side : SIDES) {
            if (level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, p, st, be, side) != null) return true;
        }
        return false;
    }

    /** Density of the material of {@code st}, kg/m³: wood or masonry ({@link Debris}). Server thread. */
    public static double density(BlockState st) {
        return Blast.props(st).wood() ? Debris.WOOD : Debris.MASONRY;
    }

    /** Share of a fallen or broken {@code state} that lands as rubble ({@link Debris#solidShare}); reads the data map: server thread. */
    public static double rubbleShare(BlockState state) {
        return Debris.solidShare(ua.zentix.incoming.registry.ModDataMaps.Penetrability.of(state).thickness());
    }
    /**
     * Collapses snapshotted or solving at once, server-wide: a strike's snapshots are tens of chunk copies (megabytes for
     * a tall city); a solve takes milliseconds, so a few slots keep a salvo's collapses moving without holding its
     * snapshots in memory (est.).
     */
    static final int MAX_SOLVES = 4;
    private static final AtomicInteger SOLVES = new AtomicInteger();
    /** Solves submitted to the background workers and not yet finished ({@link #awaitSolvesForTest}). */
    private static final AtomicInteger RUNNING = new AtomicInteger();

    private final ServerLevel level;
    private final int generation = Blast.generation;
    private final @Nullable StrikeRemovals.Source source;
    /** The strike's removals (positions, states before), indexed into {@link #removed} by {@link #index}. */
    private final LongArrayList removedAt;
    private final List<BlockState> removedWas;
    /** Removals visible in each copied chunk, position → first state before removal. */
    private final Long2ObjectOpenHashMap<BlockState> removed = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<StrikeRemovals.Source> owners = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<LinkedHashSet<StrikeRemovals.Source>> repeatOwners = new Long2ObjectOpenHashMap<>();
    /** Removal states already queued for the property table. */
    private final it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet<BlockState> removedKinds = new it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet<>();
    private final LongOpenHashSet solveSet = new LongOpenHashSet();
    private int indexed;
    /** Chunks to solve ({@link ChunkPos#asLong}); null until every removal is indexed. */
    @Nullable
    private long[] solve;
    /** Chunks to snapshot (solve chunks and their neighbors) and their snapshots, filled by {@link #snapshot}. */
    @Nullable
    private long[] needed;
    private final Long2ObjectOpenHashMap<ChunkShot> shots = new Long2ObjectOpenHashMap<>();
    private int taken;
    /** Snapshot whose sections are being published ({@link ChunkShot#sectionStates}), the next section. */
    @Nullable
    private ChunkShot publishing;
    private @Nullable StrikeRemovals.Cursor removals;
    private int section;
    /** States found in published sections, to put into the property table ({@link ChunkShot#ensure}). */
    private final java.util.ArrayList<BlockState> pending = new java.util.ArrayList<>();
    /**
     * Rubble share ({@link #rubbleShare}) of every state in the snapshots and removals, read on the server thread with the
     * property table: the share reads the data map, which the background solve must not.
     */
    private final it.unimi.dsi.fastutil.objects.Reference2DoubleOpenHashMap<BlockState> shares = new it.unimi.dsi.fastutil.objects.Reference2DoubleOpenHashMap<>();
    private int ensured;
    /** Removals the snapshot still shows empty ({@link #check}): the solve's losses of support. */
    private final Long2ObjectOpenHashMap<BlockState> losses = new Long2ObjectOpenHashMap<>();
    @Nullable
    private LongIterator checking;
    /** Measurement: work units done ({@link #snapshot}). */
    private int units;
    /**
     * Holds one of {@link #MAX_SOLVES} from construction until the result is consumed ({@link #release}) or the collapse
     * is abandoned ({@link #cancel}): snapshots, a queued or running solve and its result all count. Released once.
     */
    private final java.util.concurrent.atomic.AtomicBoolean released = new java.util.concurrent.atomic.AtomicBoolean();
    /** Captured input stays available until claim handlers agree on which impacts may contribute to the plan. */
    private @Nullable Long2ObjectMap<ChunkShot> captured;
    private @Nullable Blast.PropsView capturedProps;
    private final Set<StrikeRemovals.Source> excluded = new HashSet<>();
    @Nullable
    private CompletableFuture<Result> solving;

    /**
     * Server-thread work unit of {@link #snapshot}, each bounded by a fixed count, not by the world's size: removals
     * indexed (a removal adds up to four chunks) or chunks skipped as not ready, states put into the property table (a new state's properties read its
     * shape, tags and fuel), removals checked against the snapshot. A chunk's copy is one unit (its sections' palette
     * copies and fingerprints, linear in the world's height), a section's distinct states another (4096 positions).
     */
    static final int INDEX_UNIT = 512, ENSURE_UNIT = 16, CHECK_UNIT = 512;

    /**
     * Take one of the server's {@link #MAX_SOLVES} slots for a new collapse: false — wait. The collapse constructed
     * after a true return owns it.
     */
    public static boolean tryReserve() {
        while (true) {
            int n = SOLVES.get();
            if (n >= MAX_SOLVES) return false;
            if (SOLVES.compareAndSet(n, n + 1)) return true;
        }
    }

    /** Free this collapse's slot: its result was consumed, or it is abandoned. Only the first call frees. */
    public void release() {
        if (released.compareAndSet(false, true)) SOLVES.decrementAndGet();
    }

    /**
     * Owns a slot taken by {@link #tryReserve}. Does no work: {@link #snapshot} indexes the removals in portions.
     *
     * @param removedAt  positions the strike removed ({@link BlockPos#asLong}); a position removed twice keeps its first
     *                   state; not changed afterwards
     * @param removedWas states before removal, parallel
     */
    public StrikeSupport(ServerLevel level, LongArrayList removedAt, List<BlockState> removedWas) {
        this(level, removedAt, removedWas, null);
    }

    public StrikeSupport(ServerLevel level, LongArrayList removedAt, List<BlockState> removedWas,
                         @Nullable StrikeRemovals.Source source) {
        this.level = level;
        this.removedAt = removedAt;
        this.removedWas = removedWas;
        this.source = source;
    }

    /**
     * For tests: wait (blocking the server thread, at most {@code millis}) until no solve runs on the background workers.
     * A solve takes wall time, while a GameTest server runs thousands of ticks a second: a test counting ticks finishes
     * the solves every tick ({@code WorkGameTests.settleSolves}).
     *
     * @return wait succeeded
     */
    public static boolean awaitSolvesForTest(long millis) {
        long until = System.nanoTime() + millis * 1_000_000L;
        while (RUNNING.get() > 0) {
            if (System.nanoTime() > until) return false;
            java.util.concurrent.locks.LockSupport.parkNanos(100_000L);
        }
        return true;
    }

    /** Whether a slot is free now (a cheap test before a waiting collapse checks its area; {@link #tryReserve} takes it). */
    public static boolean slotFree() {
        return SOLVES.get() < MAX_SOLVES;
    }

    /** Distinct removals recorded in the snapshots, including peers' removals. */
    public int recordedRemovals() {
        return removed.size();
    }

    /** Chunks solved. */
    public int chunks() {
        return solve == null ? 0 : solve.length;
    }

    /** Snapshot work units done so far (measurement, tests). */
    public int units() {
        return units;
    }

    /** Whether only a peer recorded the hole, for stale-plan diagnostics. */
    public boolean peerLoss(long at) {
        var repeat = repeatOwners.get(at);
        return source != null && owners.get(at) != source && (repeat == null || !repeat.contains(source));
    }

    /** A peer whose load-bearing candidates are protected cannot contribute fractures to this plan. */
    public boolean excludePeer(StrikeRemovals.Source peer) {
        return excluded.add(peer);
    }

    public boolean excludedPeer(StrikeRemovals.Source peer) {
        return excluded.contains(peer);
    }

    /** Recompute support on the same snapshots before any write, with rejected peers' fractures omitted. */
    public void retryClaims() {
        submit();
    }

    /** Claim preparation has finished and no further solve needs this capture. */
    public void releaseCapture() {
        captured = null;
        capturedProps = null;
    }

    /**
     * Server thread: work units ({@link #INDEX_UNIT}…) until {@code budgetNanos} on {@code clock} passes (at least one):
     * index the removals, then for each chunk to solve and its neighbors a snapshot copy, its sections' states published,
     * then the removals checked against the snapshots; the last unit starts the solve. A dense chunk is many units, never
     * one: its whole copy with every state published takes 34–138 ms (1024–4096 states a section, 21 sections).
     *
     * @return snapshots taken in this call
     */
    public int snapshot(LongSupplier clock, long budgetNanos) {
        long start = clock.getAsLong();
        int n = 0;
        while (solving == null) {
            n += unit();
            units++;
            if (clock.getAsLong() - start >= budgetNanos) break;
        }
        return n;
    }

    /** One bounded unit of {@link #snapshot}; returns snapshots taken (0 or 1). */
    private int unit() {
        if (generation != Blast.generation) {
            solving = CompletableFuture.completedFuture(Result.EMPTY);
            return 0;
        }
        if (solve == null) {
            index();
            return 0;
        }
        if (ensured < pending.size()) {
            int end = Math.min(pending.size(), ensured + ENSURE_UNIT);
            while (ensured < end) {
                BlockState st = pending.get(ensured++);
                ChunkShot.ensure(st);
                if (!shares.containsKey(st)) shares.put(st, rubbleShare(st));
            }
            if (ensured == pending.size()) {
                pending.clear();
                ensured = 0;
            }
            return 0;
        }
        if (publishing != null && section < publishing.sections) {
            publishing.sectionStates(section++, pending::add);
            return 0;
        }
        if (removals != null && removals.hasNext()) {
            readRemovals(removals);
            return 0;
        }
        publishing = null;
        removals = null;
        for (int skipped = 0; taken < needed.length && skipped < INDEX_UNIT; skipped++) {
            long c = needed[taken++];
            ChunkPos pos = new ChunkPos(c);
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null || SubLevels.inPlotGrid(level, pos)) continue;
            ChunkShot shot = ChunkShot.take(chunk, null, null, false, false);
            shots.put(c, shot);
            publishing = shot;
            if (source != null) removals = source.snapshot(c);
            section = 0;
            return 1;
        }
        if (taken == needed.length) check();
        return 0;
    }

    /** Index up to {@link #INDEX_UNIT} removals: the chunks within {@link #REACH}; after the last, the chunks to snapshot. */
    private void index() {
        int end = Math.min(removedAt.size(), indexed + INDEX_UNIT);
        for (; indexed < end; indexed++) {
            long at = removedAt.getLong(indexed);
            if (source == null) {
                BlockState was = removedWas.get(indexed);
                if (removed.putIfAbsent(at, was) == null) publishRemoval(was);
            }
            int x = BlockPos.getX(at), z = BlockPos.getZ(at);
            for (int cx = (x - REACH) >> 4; cx <= (x + REACH) >> 4; cx++) {
                for (int cz = (z - REACH) >> 4; cz <= (z + REACH) >> 4; cz++) solveSet.add(ChunkPos.asLong(cx, cz));
            }
        }
        if (indexed < removedAt.size()) return;
        long[] solve = solveSet.toLongArray();
        java.util.Arrays.sort(solve);
        LongOpenHashSet near = new LongOpenHashSet();
        for (long c : solve) {
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) near.add(ChunkPos.asLong(ChunkPos.getX(c) + dx, ChunkPos.getZ(c) + dz));
        }
        long[] needed = near.toLongArray();
        java.util.Arrays.sort(needed);
        this.needed = needed;
        this.solve = solve;
    }

    /** Read only the records visible at the chunk's snapshot, oldest state first. */
    private void readRemovals(StrikeRemovals.Cursor cursor) {
        for (int i = 0; i < INDEX_UNIT && cursor.hasNext(); i++) {
            StrikeRemovals.Entry entry = cursor.step();
            if (entry == null) continue;
            if (removed.putIfAbsent(entry.at, entry.was) == null) {
                owners.put(entry.at, entry.source);
                publishRemoval(entry.was);
            } else if (entry.source != owners.get(entry.at)) {
                repeatOwners.computeIfAbsent(entry.at, key -> new LinkedHashSet<>()).add(entry.source);
            }
        }
    }

    private void publishRemoval(BlockState was) {
        if (removedKinds.add(was)) pending.add(was);
    }

    /**
     * Up to {@link #CHECK_UNIT} removals against the snapshots: one the snapshot no longer shows empty (a block put back,
     * a support built in the hole since the blast) is no loss of support; strike rubble resting there is
     * ({@link StrikeRemovals#looseRubble}). After the last, start the solve.
     */
    private void check() {
        if (checking == null) checking = removed.keySet().iterator();
        int minY = level.getMinBuildHeight(), maxY = level.getMaxBuildHeight();
        for (int i = 0; i < CHECK_UNIT && checking.hasNext(); i++) {
            long at = checking.nextLong();
            int x = BlockPos.getX(at), y = BlockPos.getY(at), z = BlockPos.getZ(at);
            ChunkShot s = shots.get(ChunkPos.asLong(x >> 4, z >> 4));
            if (s != null && y >= minY && y < maxY) {
                BlockState now = s.raw(x & 15, y, z & 15);
                // strike rubble that came to rest in the hole holds nothing up: still a loss
                if (Blast.props(now).bearing() && (source == null || !source.looseRubble(at, now))) continue;
            }
            losses.put(at, removed.get(at));
        }
        if (!checking.hasNext()) start();
    }

    /** All snapshots taken and the solve submitted. */
    public boolean started() {
        return solving != null;
    }

    /** Solve finished (or failed). */
    public boolean done() {
        return solving != null && solving.isDone();
    }

    /** Solve result (after {@link #done}); failure propagates. */
    public Result result() throws java.util.concurrent.ExecutionException, InterruptedException {
        if (solving == null) throw new IllegalStateException("collapse not started");
        return solving.get();
    }

    /**
     * Abandon (strike cancelled, server stopping): drop the snapshots and the slot; a solve already running ends into the
     * void (milliseconds over the limit at most).
     */
    public void cancel() {
        if (solving != null) solving.cancel(false);
        shots.clear();
        releaseCapture();
        release();
    }

    private void start() {
        checking = null;
        if (losses.isEmpty()) {
            solving = CompletableFuture.completedFuture(Result.EMPTY);
            return;
        }
        captured = new Long2ObjectOpenHashMap<>(shots);
        capturedProps = Blast.publish();
        shots.clear();
        submit();
    }

    private void submit() {
        int minY = level.getMinBuildHeight(), maxY = level.getMaxBuildHeight();
        Long2ObjectMap<ChunkShot> snapshots = captured;
        Blast.PropsView view = capturedProps;
        java.util.function.Supplier<Result> task = () -> {
            try {
                return solve(solve, snapshots, view, minY, maxY);
            } finally {
                // this worker's traversal buffers (a tall window: megabytes) are not kept between strikes
                Collapse.releaseBuffers();
                RUNNING.decrementAndGet();
            }
        };
        RUNNING.incrementAndGet();
        try {
            solving = CompletableFuture.supplyAsync(task, net.minecraft.Util.backgroundExecutor());
        } catch (java.util.concurrent.RejectedExecutionException e) {
            // workers shut down (server stopping)
            RUNNING.decrementAndGet();
            solving = CompletableFuture.failedFuture(e);
        }
    }

    /**
     * Any thread: the law in each chunk's window; changes beyond the strike's own removals, ordered for the fall:
     * non-load-bearing first (attachments, leaves, water), load-bearing bottom-up.
     */
    private Result solve(long[] solve, Long2ObjectMap<ChunkShot> shots, Blast.PropsView view, int minY, int maxY) {
        // removals as fractures of their chunks (Blast keys: section, y, z, x; sorted)
        Long2ObjectOpenHashMap<IntArrayList> byChunk = new Long2ObjectOpenHashMap<>();
        Long2ObjectOpenHashMap<LinkedHashSet<StrikeRemovals.Source>> peers = new Long2ObjectOpenHashMap<>();
        LongSet fractured = excluded.isEmpty() ? losses.keySet() : new LongOpenHashSet();
        for (long at : losses.keySet()) {
            int x = BlockPos.getX(at), y = BlockPos.getY(at), z = BlockPos.getZ(at);
            if (y < minY || y >= maxY) continue;
            StrikeRemovals.Source owner = owners.get(at);
            var repeats = repeatOwners.get(at);
            boolean ownerAllowed = !excluded.contains(owner);
            boolean anotherAllowed = false;
            long chunk = ChunkPos.asLong(x >> 4, z >> 4);
            if (ownerAllowed && owner != null && owner != source) peers.computeIfAbsent(chunk, k -> new LinkedHashSet<>()).add(owner);
            if (repeats != null) {
                for (StrikeRemovals.Source repeat : repeats) {
                    if (excluded.contains(repeat)) continue;
                    anotherAllowed = true;
                    if (repeat != source) peers.computeIfAbsent(chunk, k -> new LinkedHashSet<>()).add(repeat);
                }
            }
            if (!ownerAllowed && !anotherAllowed) continue;
            if (!excluded.isEmpty()) fractured.add(at);
            byChunk.computeIfAbsent(chunk, k -> new IntArrayList())
                    .add((y - minY) >> 4 << RuinPlan.SECTION_SHIFT | (y & 15) << 8 | (z & 15) << 4 | x & 15);
        }
        LongArrayList at = new LongArrayList();
        List<BlockState> was = new ArrayList<>(), to = new ArrayList<>();
        LongArrayList fluid = new LongArrayList();
        LongOpenHashSet watch = new LongOpenHashSet();
        it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap falls = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
        Long2ObjectOpenHashMap<PeerWindow> peerWindows = new Long2ObjectOpenHashMap<>();
        int solved = 0;
        for (long c : solve) {
            ChunkPos centre = new ChunkPos(c);
            if (shots.get(c) == null) continue;
            ChunkShot[] window = new ChunkShot[9];
            for (int k = 0; k < 9; k++) window[k] = shots.get(ChunkPos.asLong(centre.x + k % 3 - 1, centre.z + k / 3 - 1));
            // Rejected peers' old blocks remain in the support graph. Their holes add no fractures to this plan.
            RuinWindow w = RuinWindow.restoring(centre, minY, maxY, window, view, losses);
            Blast[] blasts = new Blast[9];
            boolean any = false;
            LinkedHashSet<StrikeRemovals.Source> sources = new LinkedHashSet<>();
            for (int k = 0; k < 9; k++) {
                if (window[k] == null) continue;
                long chunk = ChunkPos.asLong(centre.x + k % 3 - 1, centre.z + k / 3 - 1);
                IntArrayList keys = byChunk.get(chunk);
                if (keys == null) continue;
                var origins = peers.get(chunk);
                if (origins != null) sources.addAll(origins);
                int[] sorted = keys.toIntArray();
                java.util.Arrays.sort(sorted);
                blasts[k] = new Blast(w.stamp(), minY, sorted, List.of(), List.of());
                any = true;
            }
            if (!any) continue;
            Collapse col = Collapse.solve(w, blasts);
            if (!sources.isEmpty()) peerWindows.put(c, new PeerWindow(List.copyOf(sources), new IntArrayList()));
            solved++;
            for (var e : col.changes.long2ObjectEntrySet()) {
                long p = e.getLongKey();
                if (losses.containsKey(p)) continue;
                at.add(p);
                was.add(w.get(BlockPos.getX(p) - w.x0, BlockPos.getY(p), BlockPos.getZ(p) - w.z0));
                // how far it falls: down through what the strike removed, what this plan drops and free cells
                falls.put(p, fall(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p), minY, q -> losses.containsKey(q)
                        || col.changes.containsKey(q) || view.get(w.get(BlockPos.getX(q) - w.x0, BlockPos.getY(q), BlockPos.getZ(q) - w.z0))
                        .is(Blast.Props.FREE)));
                to.add(e.getValue());
                // the cells beside it that bore nothing: a support built there before it falls makes the plan stale
                for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                    long q = BlockPos.offset(p, d);
                    int qy = BlockPos.getY(q);
                    if (qy < minY || qy >= maxY || losses.containsKey(q) || col.changes.containsKey(q)) continue;
                    if (!view.get(w.get(BlockPos.getX(q) - w.x0, qy, BlockPos.getZ(q) - w.z0)).bearing()) watch.add(q);
                }
            }
            fluid.addAll(col.fluidTicks);
        }
        int n = at.size();
        Integer[] order = new Integer[n];
        boolean[] bearing = new boolean[n];
        for (int i = 0; i < n; i++) {
            order[i] = i;
            bearing[i] = view.get(was.get(i)).bearing();
        }
        java.util.Arrays.sort(order, (a, b) -> bearing[a] != bearing[b] ? (bearing[a] ? 1 : -1)
                : Integer.compare(BlockPos.getY(at.getLong(a)), BlockPos.getY(at.getLong(b))));
        long[] pos = new long[n];
        BlockState[] states = new BlockState[n], into = new BlockState[n], rubble = new BlockState[n];
        double sx = 0, sz = 0, fell = 0;
        int base = Integer.MAX_VALUE, mass = 0;
        Reference2IntOpenHashMap<BlockState> kinds = new Reference2IntOpenHashMap<>();
        for (int k = 0; k < n; k++) {
            int i = order[k];
            long p = at.getLong(i);
            BlockState st = was.get(i);
            pos[k] = p;
            states[k] = st;
            into[k] = to.get(i);
            PeerWindow peer = peerWindows.get(ChunkPos.asLong(BlockPos.getX(p) >> 4, BlockPos.getZ(p) >> 4));
            if (peer != null) peer.indices.add(k);
            if (!bearing[i]) continue;
            int x = BlockPos.getX(p), y = BlockPos.getY(p), z = BlockPos.getZ(p);
            Blast.Props props = view.get(st);
            // the rubble share of the block's own element and the nuclear landing's hash; not where water takes the place
            if (into[k].isAir() && props.rubble() && RuinPlanner.hash(x, y, z, 71) < shares.getDouble(st)) rubble[k] = Collapse.rubbleOf(st, props, x, y, z);
            mass++;
            sx += x + 0.5;
            fell += falls.get(p);
            sz += z + 0.5;
            base = Math.min(base, y);
            kinds.addTo(st, 1);
        }
        BlockState common = null;
        int most = 0;
        for (var e : kinds.reference2IntEntrySet()) {
            if (e.getIntValue() > most) {
                most = e.getIntValue();
                common = e.getKey();
            }
        }
        List<PeerClaims> claims = new ArrayList<>();
        for (PeerWindow peer : peerWindows.values()) {
            if (!peer.indices.isEmpty()) claims.add(new PeerClaims(peer.sources, peer.indices.toIntArray()));
        }
        return new Result(pos, states, into, rubble, fluid.toLongArray(), watch, solved, mass,
                mass > 0 ? new net.minecraft.world.phys.Vec3(sx / mass, base, sz / mass) : null, mass > 0 ? fell / mass : 0, common,
                List.copyOf(claims), fractured);
    }

    private record PeerWindow(List<StrikeRemovals.Source> sources, IntArrayList indices) {}

    /** Additional claim contexts for candidates in a window with overlapping losses. */
    public record PeerClaims(List<StrikeRemovals.Source> sources, int[] indices) {}

    /**
     * Positions the law drops in fall order ({@link BlockPos#asLong}), their states as the world stood, what replaces them
     * (air, water beside water), what lands as rubble (null: turns to dust), fluid positions to tick, the cells beside
     * them that bore nothing in the solve ({@code watch}: a load-bearing block there now means the plan is stale), chunks solved,
     * load-bearing blocks fallen, the base of their mass (mean x/z, lowest y), their mean fall to what stays below them
     * ({@code fall}, m: {@link #fall}) and their most common state.
     */
    public record Result(long[] at, BlockState[] was, BlockState[] to, @Nullable BlockState[] rubble, long[] fluidTicks,
                         it.unimi.dsi.fastutil.longs.LongSet watch, int solved,
                         int mass, net.minecraft.world.phys.@Nullable Vec3 base, double fall, @Nullable BlockState common,
                         List<PeerClaims> peerClaims, LongSet lostPositions) {
        public static final Result EMPTY = new Result(new long[0], new BlockState[0], new BlockState[0], new BlockState[0], new long[0],
                LongSets.EMPTY_SET, 0, 0, null, 0, null, List.of(), LongSets.EMPTY_SET);
    }

    /**
     * Blocks a block at ({@code x}, {@code y}, {@code z}) falls: down through every cell {@code open} says is gone or free, to
     * the top of the first that stays (0: it rests on a standing block; below {@code minY}: to {@code minY}).
     */
    public static int fall(int x, int y, int z, int minY, java.util.function.LongPredicate open) {
        int k = y - 1;
        while (k >= minY && open.test(BlockPos.asLong(x, k, z))) k--;
        return y - (k + 1);
    }

    /**
     * Horizontal landing offset of a block falling {@code fall} blocks, blocks: the collapse spread around its column
     * ({@link Debris#spread}), the same position grains as the nuclear landing; index 0 x, 1 z.
     */
    public static double[] spread(int x, int y, int z, double fall) {
        double s = Debris.spread(fall);
        return new double[]{RuinPlanner.grain(x, y, z, 61) * s, RuinPlanner.grain(x, y, z, 67) * s};
    }

    /**
     * Chunk readiness radius around a write that removes a non-vanilla block entity: its removal may follow chains (a
     * Create belt reads up to 20 blocks), as for nuclear ruins ({@code RuinPlan#neighbourRadius}).
     */
    public static final int MODDED_REACH = RuinPlanner.REACH;

    /** Load-bearing state (server thread): anything with collision but leaves and liquids ({@link Blast.Props#bearing}). */
    public static boolean bearing(BlockState st) {
        return Blast.props(st).bearing();
    }
}
