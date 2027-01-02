package ua.zentix.incoming.nuclear.world;

import ua.zentix.base.api.WorkClock;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.nuclear.Detonation;

/**
 * One detonation's ruins across chunks: wave fracture per chunk ({@link Blast}, from original window blocks) and
 * which ruins already applied (old blocks provide neighbors' original world). Chunk plan depends on original surrounding blocks,
 * so advance/on-site plans identical regardless of chunk order.
 * <p>
 * Lives during detonation (flight preparation then ruin queue), releases unneeded data:
 * chunk fracture once all neighbor plans exist; applied ruins' old blocks once entire surrounding
 * 5×5 square ruined (read by neighbor and neighbor-of-neighbor windows).
 */
final class RuinContext {
    /** Ruin inputs (preparation location without ID; actual detonation afterward). */
    final Detonation d;
    /** Chunk fractures: also computed by background tasks ({@link RuinWorkers}), hence shared map. */
    private final java.util.concurrent.ConcurrentHashMap<Long, Blast> blasts = new java.util.concurrent.ConcurrentHashMap<>();
    /** Fractures background plans are solving now, by the same key ({@link Grid#shared}). */
    private final java.util.concurrent.ConcurrentHashMap<Long, Solving> solving = new java.util.concurrent.ConcurrentHashMap<>();

    /** A fracture a thread is solving from the snapshots {@code stamp}; null result: not solved, ask again. */
    private record Solving(RuinWindow.Stamp stamp, java.util.concurrent.CompletableFuture<Blast> result) {}

    /**
     * Key of the shared maps ({@link #blasts}, {@link #heights}): the chunk key mixed one to one. {@code Long.hashCode}
     * of a raw chunk key is {@code x ^ z}, so a square of chunks lands in a few treeified bins; their lookups were the
     * top server-thread frame after a 250 kt detonation (Zearth 07.11.2026).
     */
    static Long key(long chunk) {
        return it.unimi.dsi.fastutil.HashCommon.mix(chunk);
    }
    /** Chunk snapshots (server thread) retained while unfinished plan windows read them. Outside-memory chunks from disk ({@link DiskShots}). */
    private final it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<ChunkShot> shots = new it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<>();
    /**
     * Pre-wave {@code MOTION_BLOCKING} heightmaps (first air) for light-pulse shadow inside plan windows
     * ({@link Grid#shadow}): in-memory from live chunk (pre-ruin for ruined chunk), others disk.
     * Server-thread writes only, immutable values.
     */
    private final java.util.concurrent.ConcurrentHashMap<Long, int[]> heights = new java.util.concurrent.ConcurrentHashMap<>();
    /**
     * Chunks in {@link #heights}, server thread only: checking the boxed concurrent map for every window chunk was
     * 0.39 ms of server thread per settled chunk of a 250 kt pass (Zearth 07.11.2026, then for a nine-chunk-wide lane
     * to the epicentre). Heights are never removed, so the set only grows with them.
     */
    private final LongOpenHashSet heightsKnown = new LongOpenHashSet();
    private long appliedBytes;
    private final Long2ObjectOpenHashMap<Applied> applied = new Long2ObjectOpenHashMap<>();
    private final LongOpenHashSet planned = new LongOpenHashSet(), stood = new LongOpenHashSet();
    /** Last context use (game time), for queue to forget long-idle contexts. */
    long used;

    /**
     * Applied chunk ruins: plan (old position blocks; null released), pre-replacement {@code MOTION_BLOCKING} heightmap
     * (first air; shadows light pulse that preceded wave).
     */
    record Applied(@Nullable RuinPlan plan, short[] motion) {}

    /**
     * Detonation ruins in {@code level}. World noise derives from world seed, not detonation: patches are terrain properties, so
     * preplan (geometry without detonation seed, {@code NuclearWarhead.geometry}) matches actual-detonation plan
     * for chunk loaded after preparation ruins forgotten, or after restart.
     */
    /** The detonation leaves the world as it is, whatever the settings say by now ({@link ua.zentix.incoming.nuclear.NuclearEvents#spared}). */
    final boolean spared;

    RuinContext(net.minecraft.server.level.ServerLevel level, Detonation d) {
        spared = ua.zentix.incoming.nuclear.NuclearEvents.get(level).spared(d.id());
        this.d = d;
        this.noise = new ua.zentix.incoming.nuclear.model.WorldNoise(level.getSeed(), d.scale());
        this.ruinRadius = d.ruinRadius();
    }

    /** Ruin reach, blocks ({@link Detonation#ruinRadius}): light trace fades at edge ({@code RuinPlanner}). */
    final double ruinRadius;

    /** Detonation world noise for damage curves ({@code RuinPlanner}): burned-grass/scorch/biome-tier patches. */
    final ua.zentix.incoming.nuclear.model.WorldNoise noise;

    @Nullable
    Applied applied(long chunk) {
        return applied.get(chunk);
    }

    /** Snapshot if chunk fully in memory (server thread): cached while valid, otherwise fresh. */
    @Nullable
    ChunkShot shot(ServerLevel level, int cx, int cz) {
        LevelChunk c = level.getChunkSource().getChunkNow(cx, cz);
        long key = ChunkPos.asLong(cx, cz);
        if (c == null) {
            // outside memory: disk snapshot if read (and property table not reset since)
            ChunkShot disk = shots.getAndMoveToLast(key);
            return disk != null && disk.fromDisk() && disk.fresh() ? disk : null;
        }
        Applied a = applied.get(key);
        ChunkShot s = shots.getAndMoveToLast(key);
        if (s != null && compared != null && compared.contains(key) && s.fresh()) return s;
        if (s == null || !s.current(c, a)) {
            RuinPlan flash = flashed.get(key);
            putShot(key, s = ChunkShot.take(c, a, flash));
        }
        if (compared != null) compared.add(key);
        return s;
    }

    /** Chunks whose snapshot was compared with the world since {@link #still}; null: each use compares. */
    @Nullable
    private LongOpenHashSet compared;

    /**
     * Until {@code false} nothing writes to the world (server thread, windows one after another in one go): a snapshot is compared with its chunk once. A window is 25
     * chunks and its neighbour's nearly the same ones: comparing them for each window was half of all the work of a flash layer.
     */
    void still(boolean on) {
        compared = on ? new LongOpenHashSet() : null;
    }

    // ---------------------------------------------------------------- flash layer

    /**
     * Applied chunk flash layers ({@link RuinPlan#applyFlash}, server thread): detonation ruins use pre-flash
     * world; plan checks chunk against it ({@link RuinPlan#current}), snapshots use pre-flash world
     * ({@link ChunkShot#take}). Retained as long as chunk ruins' old blocks ({@link #applied}).
     */
    private final Long2ObjectOpenHashMap<RuinPlan> flashed = new Long2ObjectOpenHashMap<>();
    /** Bytes retained by flash-layer plans ({@link #flashed}). */
    private long flashedBytes;

    /** Applied chunk flash layer; null absent. */
    @Nullable
    RuinPlan flashed(long chunk) {
        return flashed.get(chunk);
    }

    /**
     * Before chunk flash layer (server thread): light-shadow heightmap from pre-flash world (if not already captured).
     *
     * @return cached chunk snapshot valid (remains pre-flash world, {@link #flashed(LevelChunk, RuinPlan, boolean)})
     */
    boolean beforeFlash(ServerLevel level, LevelChunk chunk) {
        ChunkPos pos = chunk.getPos();
        captureHeights(level, pos.x, pos.z);
        ChunkShot s = shots.getAndMoveToLast(pos.toLong());
        return s != null && !s.fromDisk() && s.current(chunk, applied.get(pos.toLong()));
    }

    /**
     * Flash layer applied (server thread). Previously valid cached snapshot remains pre-flash world, subsequently checked
     * against layered chunk ({@link ChunkShot#relive}): fractures/plans remain valid; otherwise retake snapshot.
     */
    void flashed(LevelChunk chunk, RuinPlan plan, boolean shotCurrent) {
        long key = chunk.getPos().toLong();
        RuinPlan was = flashed.put(key, plan);
        flashedBytes += plan.bytes() - (was == null ? 0 : was.bytes());
        ChunkShot s = shots.getAndMoveToLast(key);
        if (s == null) return;
        if (shotCurrent) s.relive(chunk, plan);
        else dropShot(key);
    }

    /**
     * Snapshots for chunk flash layer (server thread): the ruins' own window ({@link #grid}: radius-{@link RuinPlanner#REACH}
     * square, neighbors outside memory from disk via {@link #requestWindow} first), so the layer sees the same light,
     * shadow and covered faces as the ruins that later replace it. A 3×3 in-memory window let a wall in the second
     * neighbor shadow the ruins but not the layer: the layer burned turf the ruins kept (12 cal/cm² from 15 kt, review
     * of #664), and ruins do not undo layer changes outside their own positions. Window finished in this tick.
     */
    Grid flashGrid(ServerLevel level, ChunkPos centre, boolean background) {
        Grid g = grid(level, centre, background);
        // the grid holds its snapshots now; a ruin plan of the same chunk requests the window again
        pendingWindows.remove(centre.toLong());
        return g;
    }

    /**
     * Snapshots of a chunk's window ahead of {@link #flashGrid}, for {@code nanos} at a time, at least one (server thread). Those taken stay, as for every window that waits
     * ({@link #requestWindow}).
     *
     * @return all are there
     */
    boolean takeWindow(ServerLevel level, ChunkPos centre, long nanos) {
        long from = System.nanoTime();
        boolean took = false;
        for (int dz = -Grid.R; dz <= Grid.R; dz++) for (int dx = -Grid.R; dx <= Grid.R; dx++) {
            long key = ChunkPos.asLong(centre.x + dx, centre.z + dz);
            ChunkShot had = shots.get(key);
            // one from disk may be of a chunk that is in memory by now: shot() tells
            if (had != null && had.fresh() && !had.fromDisk()) continue;
            if (took && System.nanoTime() - from >= nanos) return false;
            took |= shot(level, centre.x + dx, centre.z + dz) != null;
        }
        return true;
    }

    /**
     * Disk-read chunk (server thread): snapshot if no in-memory snapshot or chunk not fully in memory now
     * (in-memory snapshot would not be used anyway), with heightmap for light shadow.
     */
    void putDisk(ServerLevel level, DiskShots.Read read) {
        long key = read.pos().toLong();
        ChunkShot now = shots.getAndMoveToLast(key);
        // shadow heights only with snapshot: retained live snapshot already captured in-memory heights
        if (now == null || now.fromDisk() || level.getChunkSource().getChunkNow(read.pos().x, read.pos().z) == null) {
            Applied a = applied.get(key);
            RuinPlan flash = flashed.get(key);
            putShot(key, ChunkShot.fromDisk(read, a, flash));
            putHeights(key, read.motion());
        }
    }

    /** Plan snapshot exists: fully in-memory chunk or disk read (property table not reset since). */
    boolean shotAvailable(ServerLevel level, long chunk) {
        if (level.getChunkSource().getChunkNow(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)) != null) return true;
        ChunkShot s = shots.getAndMoveToLast(chunk);
        return s != null && s.fromDisk() && s.fresh();
    }

    /**
     * Maximum disk snapshots taken by server thread per {@link #requestWindow}: 5×5 window.
     */
    private static final int PUTS_PER_WINDOW = (2 * RuinPlanner.REACH + 1) * (2 * RuinPlanner.REACH + 1);
    /** Window neighbors being read from disk ({@link #requestWindow}), plus read results not yet taken by server thread. */
    private final LongOpenHashSet reading = new LongOpenHashSet();
    /** Windows assembling snapshots, awaiting worker admission, or rebuilding on the server thread. */
    private final LongOpenHashSet pendingWindows = new LongOpenHashSet();
    private final java.util.concurrent.ConcurrentLinkedQueue<DiskShots.Read> reads = new java.util.concurrent.ConcurrentLinkedQueue<>();
    /** Window neighbors not whole on disk (unfinished generation): solid window mass like world edge. */
    private final LongOpenHashSet absent = new LongOpenHashSet();
    /** Detonation log: disk window neighbors read, those not whole on disk. */
    int windowReads, windowAbsent;

    /**
     * Background-plan window for in-memory chunk (server thread): radius-{@link RuinPlanner#REACH} square neighbors not fully
     * in memory read from disk ({@link DiskShots}) without world loading, so player view edge need not await neighbor
     * tickets (otherwise edge chunks wait 200 ticks, reach player intact). Neighbor not whole
     * on disk (absent, generating, unparseable) means absent from window ({@code null} in
     * {@link #grid}), solid mass like world edge; final for context, never await generation.
     * Reason logged in detonation “disk windows” line. In-memory neighbor below full loading also read
     * from disk: plan misses player edits since last save.
     *
     * @return neighbors still reading (0 means full window, plan may be submitted)
     */
    int requestWindow(ServerLevel level, ChunkPos pos) {
        return requestWindow(level, pos, RuinWorkers.Priority.NEAR);
    }

    /** Same, parse read neighbors at ruin-pool {@code priority}. */
    int requestWindow(ServerLevel level, ChunkPos pos, RuinWorkers.Priority priority) {
        pendingWindows.add(pos.toLong());
        // preparation may have given the chunk up (it left memory in flight), or its plan back: a neighbor's plan would drop this window's snapshots
        planLost(pos.toLong());
        // read results limited to window per call: server thread builds disk snapshot; while paused, background
        // reads continue, accumulating unlimited results, rest taken by subsequent windows
        for (int put = 0; put < PUTS_PER_WINDOW; put++) if (!takeRead(level)) break;
        int missing = 0;
        DiskShots.Format format = null;
        for (int dz = -RuinPlanner.REACH; dz <= RuinPlanner.REACH; dz++) {
            for (int dx = -RuinPlanner.REACH; dx <= RuinPlanner.REACH; dx++) {
                long key = ChunkPos.asLong(pos.x + dx, pos.z + dz);
                if (absent.contains(key) || shotAvailable(level, key)) continue;
                missing++;
                if (reading.add(key)) {
                    if (format == null) format = DiskShots.Format.of(level);
                    DiskShots.read(format, new ChunkPos(key), priority).thenAccept(reads::add);
                }
            }
        }
        return missing;
    }

    /** The next chunk read for a window becomes a snapshot; false: none has come. */
    private boolean takeRead(ServerLevel level) {
        DiskShots.Read r = reads.poll();
        if (r == null) return false;
        long key = r.pos().toLong();
        reading.remove(key);
        windowReads++;
        if (r.skip() != null) {
            if (absent.add(key)) windowAbsent++;
        } else {
            putDisk(level, r);
        }
        return true;
    }

    /** What {@link #requestWindow} would take of the reads that have come, for {@code nanos} at a time, at least one. false — more have come. */
    boolean takeReads(ServerLevel level, long nanos) {
        long from = System.nanoTime();
        while (takeRead(level)) if (System.nanoTime() - from >= nanos) return reads.isEmpty();
        return true;
    }

    /**
     * Chunk will have no plan (preparation: beyond heavy-zone edge or not from disk); neighbors release snapshots without awaiting its plan.
     * If later planned (post-wave ruin queue), snapshots retaken.
     *
     * @return whether a plan was still expected
     */
    boolean noPlan(long chunk) {
        boolean expected = planned.add(chunk);
        ChunkPos pos = new ChunkPos(chunk);
        // also when it was given up before: a second try has taken the window's snapshots anew
        forget(pos, 1, this::plannedOrNever, k -> blasts.remove(key(k)));
        forget(pos, RuinPlanner.REACH, this::plannedOrNever, this::dropShot);
        return expected;
    }

    /** Takes {@link #noPlan} back: the chunk may have a plan after all, and its window's snapshots wait for it. False if nothing to take back. */
    boolean planAgain(long chunk) {
        return !doneAt.containsKey(chunk) && !stood.contains(chunk) && planned.remove(chunk);
    }

    /** The chunk has left memory and its plan went with it: it may have another. */
    void planLost(long chunk) {
        if (stood.contains(chunk)) return;
        doneAt.remove(chunk);
        planned.remove(chunk);
    }

    /** Some plan still to come reads this chunk's snapshot; no one would ever drop the snapshot of any other. */
    boolean wanted(long chunk) {
        int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
        for (int dx = -RuinPlanner.REACH; dx <= RuinPlanner.REACH; dx++) {
            for (int dz = -RuinPlanner.REACH; dz <= RuinPlanner.REACH; dz++) {
                long k = ChunkPos.asLong(x + dx, z + dz);
                if (pendingWindows.contains(k) || !plannedOrNever(k)) return true;
            }
        }
        return false;
    }

    /** The chunk's plan waits for its window: {@link #trimShots} leaves the window's snapshots, until {@link #abandonWindow} or the plan. */
    void awaitWindow(long chunk) {
        pendingWindows.add(chunk);
    }

    /** Like {@link #noPlan} before surrounding snapshots exist (nothing to release). */
    void markNoPlan(long chunk) {
        planned.add(chunk);
    }

    /** Chunk plan ready time (game time), −1 if not yet: for “far rings” line. */
    long doneAt(long chunk) {
        return doneAt.getOrDefault(chunk, -1L);
    }

    private final it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap doneAt = new it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap();
    /** Game time from last {@link #expire}. */
    private long now;

    private long shotBytes;

    private void putShot(long key, ChunkShot shot) {
        ChunkShot was = shots.putAndMoveToLast(key, shot);
        shotBytes += shot.bytes - (was == null ? 0 : was.bytes);
    }

    void dropShot(long key) {
        ChunkShot was = shots.remove(key);
        if (was != null) shotBytes -= was.bytes;
    }

    /** Re-readable cache only: keep old changed blocks and shadow heights, and snapshots held by worker grids. */
    void trimShots(long bytesToFree, WorkClock clock) {
        trimShots(bytesToFree, clock, Integer.MAX_VALUE);
    }

    /** Same, visiting at most {@code maxVisits} snapshots; returns those visited. */
    int trimShots(long bytesToFree, WorkClock clock, int maxVisits) {
        long limit = Math.max(0, shotBytes - bytesToFree);
        int visits = Math.min(shots.size(), maxVisits), used = 0;
        while (shotBytes > limit && visits-- > 0 && !shots.isEmpty() && clock.canStart()) {
            used++;
            long unit = clock.begin();
            try {
                long key = shots.firstLongKey();
                boolean inUse = false;
                int x = ChunkPos.getX(key), z = ChunkPos.getZ(key);
                for (int dx = -RuinPlanner.REACH; !inUse && dx <= RuinPlanner.REACH; dx++)
                    for (int dz = -RuinPlanner.REACH; !inUse && dz <= RuinPlanner.REACH; dz++)
                        inUse = tasks.containsKey(ChunkPos.asLong(x + dx, z + dz))
                                || pendingWindows.contains(ChunkPos.asLong(x + dx, z + dz));
                if (inUse) shots.getAndMoveToLast(key);
                else {
                    dropShot(key);
                    blasts.remove(key(key));
                }
            } finally { clock.end(unit); }
        }
        return used;
    }

    /** For tests: discard snapshots/fractures, as detonation ruins starting chunks anew. */
    void dropShotsForTest() {
        shots.clear();
        shotBytes = 0;
        blasts.clear();
    }

    /** Whether chunk snapshot exists (memory/disk). */
    boolean hasShot(long chunk) {
        return shots.containsKey(chunk);
    }

    /** Retained snapshot count (detonation memory). */
    int shotCount() {
        return shots.size();
    }

    // ---------------------------------------------------------------- light-pulse shadow

    /** Disk chunk heightmap (server thread): first {@code MOTION_BLOCKING} air, if absent. */
    void putHeights(long chunk, int[] firstAir) {
        if (heightsKnown.add(chunk)) heights.putIfAbsent(key(chunk), firstAir);
    }

    /** In-memory heightmap (server thread), if absent: ruined chunk uses higher of pre-ruin/live values. */
    private void captureHeights(ServerLevel level, int cx, int cz) {
        long key = ChunkPos.asLong(cx, cz);
        if (heightsKnown.contains(key)) return;
        LevelChunk c = level.getChunkSource().getChunkNow(cx, cz);
        if (c == null) return;
        Applied a = applied.get(key);
        int[] h = new int[256];
        for (int col = 0; col < 256; col++) {
            int now = c.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, col & 15, col >> 4) + 1;
            h[col] = a == null ? now : Math.max(now, a.motion[col]);
        }
        heights.put(key(key), h);
        heightsKnown.add(key);
    }

    /**
     * Light-shadow occluders of a plan (server thread): pre-wave first air of the window chunks the plan's blocks come
     * from ({@code shots}, the same in every path: in memory, disk, preparation, settlement), {@link Integer#MIN_VALUE}
     * for an empty slot (chunk absent on disk, like the world edge). Terrain outside the window is never an occluder:
     * before, a chunk absent from the shared map counted as the world bottom, so a chunk ruined beside a player with the
     * lane to the epicentre unloaded was lit, and the same chunk settled later, with every nearer chunk read, was
     * shadowed (1 Mt over the Silo map 16.11.2026: burned turf in 63 % of chunks near the player at 4.5–5 km, 14 %
     * elsewhere). {@link Grid#shadowLine} has the cost of that approximation.
     */
    private int[] shadow(ServerLevel level, ChunkPos centre, ChunkShot[] shots) {
        int[] out = new int[shots.length * 256];
        java.util.Arrays.fill(out, Integer.MIN_VALUE);
        int motion = ChunkShot.type(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING);
        for (int i = 0; i < shots.length; i++) {
            ChunkShot s = shots[i];
            if (s == null) continue;
            int cx = centre.x + i % Grid.SIDE - Grid.R, cz = centre.z + i / Grid.SIDE - Grid.R;
            captureHeights(level, cx, cz);
            int[] h = heights.get(key(ChunkPos.asLong(cx, cz)));
            if (h != null) System.arraycopy(h, 0, out, i * 256, 256);
            else System.arraycopy(s.heights, motion * 256, out, i * 256, 256);
        }
        return out;
    }

    /** Conservative retained-plan accounting for long disk settlement passes, including old blocks and marks. */
    long retainedBytes() {
        long bytes = shotBytes() + applied.size() * 640L + (planned.size() + stood.size()) * 32L;
        return bytes + appliedBytes;
    }

    /**
     * Part of {@link #retainedBytes} that admission caps bound ({@link NuclearWorld#workingRuinBytes}): snapshots and
     * applied plans not yet reduced to kept old blocks, without durable marks and kept old blocks.
     */
    long workingBytes() {
        return retainedBytes() - durableBytes() - keptBytes();
    }

    /**
     * Part of {@link #retainedBytes} kept for every chunk the pass has touched until the context is forgotten:
     * pre-wave shadow heightmaps, applied-chunk marks with their pre-replacement heightmaps, planned/stood sets (about
     * 1.8 KB a chunk). It grows with the ruined area, not with work in flight, so it is bounded by the heap guard,
     * not by the plan cap: 250 kt over Zearth (313 344 positions) stalled at 93 062 when these marks alone filled the
     * settlement's half of the cap (07.11.2026).
     */
    long durableBytes() {
        return heights.size() * 1100L + applied.size() * 640L + (planned.size() + stood.size()) * 32L;
    }

    /**
     * What this context holds, by term (settlement report, probes): snapshots and their count, shadow heightmaps,
     * applied plans still kept for neighbors and their count, windows waiting (assembling or for a
     * worker), background tasks, neighbor reads in flight and read results not yet taken.
     */
    record Memory(long shots, int shotCount, long heights, long plans, int plansKept, int windows, int tasks,
                  int reading, int queued) {}

    Memory memory() {
        return new Memory(shotBytes, shots.size(), heights.size() * 1100L, appliedBytes, kept.size(),
                pendingWindows.size(), tasks.size(), reading.size(), reads.size());
    }

    /** For tests: shadow heightmaps of {@code n} far chunks, as a long settlement pass leaves them. */
    void padHeightsForTest(int n) {
        int[] flat = new int[256];
        for (int i = 0; i < n; i++) heights.putIfAbsent(ChunkPos.asLong(1_000_000 + i, 1_000_000), flat);
    }

    /** Snapshots, heightmaps and flash-layer plans, toward {@link NuclearPrep#PLANS_CAP}. */
    long shotBytes() {
        return shotBytes + heights.size() * 1100L + flashedBytes;
    }

    /**
     * Everything for world-free chunk planning: surrounding 5×5 snapshots ({@link RuinPlanner#REACH}: chunk and
     * neighbor windows), property table/settings captured on server thread. Uncached fractures computed by plan
     * itself on its execution thread.
     */
    record Grid(RuinContext ctx, ChunkPos centre, int minY, int maxY, ChunkShot[] shots, int[] shadow, Blast.PropsView view, boolean blockDamage,
                boolean treeFall, boolean fires) {
        static final int R = RuinPlanner.REACH, SIDE = 2 * R + 1;

        @Nullable
        ChunkShot at(int dx, int dz) {
            return shots[(dz + R) * SIDE + dx + R];
        }

        /** Chunk-window snapshots offset {@code dx, dz} from center (at most 1). */
        ChunkShot[] window(int dx, int dz) {
            ChunkShot[] out = new ChunkShot[9];
            for (int k = 0; k < 9; k++) out[k] = at(dx + k % 3 - 1, dz + k / 3 - 1);
            return out;
        }

        RuinWindow windowOf(int dx, int dz) {
            return new RuinWindow(new ChunkPos(centre.x + dx, centre.z + dz), minY, maxY, window(dx, dz), view);
        }

        /** Offset chunk fracture: detonation cache if built from same snapshots, otherwise rebuild/cache. */
        Blast blast(int dx, int dz) {
            ChunkPos pos = new ChunkPos(centre.x + dx, centre.z + dz);
            ChunkShot[] w = window(dx, dz);
            Blast b = ctx.blasts.get(key(pos.toLong()));
            RuinWindow.Stamp stamp = RuinWindow.Stamp.of(w);
            if (b != null && b.stamp().same(stamp)) return b;
            // the server thread never waits for a background one
            return view == Blast.SERVER ? solve(pos, w) : shared(pos, w, stamp);
        }

        /**
         * The window's fractures for a background plan: first those no other plan is solving, then the rest. Plans of
         * neighbouring chunks run at once, and going the same way round each solved its neighbours' fractures again.
         */
        void solveBlasts() {
            for (int pass = 0; pass < 2; pass++) {
                for (int k = 0; k < 9; k++) {
                    int dx = k % 3 - 1, dz = k / 3 - 1;
                    if (at(dx, dz) == null || pass == 0 && ctx.solving.containsKey(key(ChunkPos.asLong(centre.x + dx, centre.z + dz)))) continue;
                    RuinWorkers.checkStop();
                    blast(dx, dz);
                }
            }
        }

        /**
         * Solved here, or awaited when another plan solves it from the same snapshots. A fracture waits for nothing, so
         * neither can this.
         */
        private Blast shared(ChunkPos pos, ChunkShot[] w, RuinWindow.Stamp stamp) {
            Long key = key(pos.toLong());
            Solving mine = new Solving(stamp, new java.util.concurrent.CompletableFuture<>());
            Solving other = ctx.solving.putIfAbsent(key, mine);
            if (other != null) {
                if (!other.stamp.same(stamp)) return solve(pos, w);
                try {
                    Blast b = other.result.get();
                    return b != null ? b : solve(pos, w);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new java.util.concurrent.CancellationException("ruins: stopping");
                } catch (java.util.concurrent.ExecutionException e) {
                    throw new IllegalStateException(e);
                }
            }
            Blast b = null;
            try {
                // solved between the look into the cache and the claim
                b = ctx.blasts.get(key);
                if (b == null || !b.stamp().same(stamp)) {
                    b = null;
                    b = solve(pos, w);
                }
                return b;
            } finally {
                ctx.solving.remove(key, mine);
                mine.result.complete(b);
            }
        }

        private Blast solve(ChunkPos pos, ChunkShot[] w) {
            long t0 = System.nanoTime();
            Blast b = Blast.solve(new RuinWindow(pos, minY, maxY, w, view), ctx.d, blockDamage, treeFall);
            RuinCost.fracture(System.nanoTime() - t0);
            ctx.blasts.put(key(pos.toLong()), b);
            return b;
        }

        /** Light pulse at position as pre-wave world saw it: free fluence times the visible fireball share. */
        double lit(net.minecraft.core.BlockPos pos) {
            Vec3 p = Vec3.atCenterOf(pos).add(0, 0.5, 0);
            double share = share(p);
            return share > 0 ? share * ctx.d.fluence(p) : 0;
        }

        /** Visible share of the fireball from {@code p} as pre-wave world saw it ({@link ThermalShadow}). */
        double share(Vec3 p) {
            return ThermalShadow.share(ctx.d, shadowLine(p));
        }

        /**
         * Terrain line toward the fireball from this window's terrain only ({@link #shadow}): every block along the
         * ray until it leaves the window. Approximation (DESIGN-nuke §3.4, “not physical”: far-terrain shadow
         * dropped): a ridge or forest farther than the window (16–40 blocks toward the epicentre) casts no shadow.
         * With the ball as the source that is what all terrain did at 1 Mt over the Silo map, measured on the
         * untouched map's heightmaps (16.11.2026): ground columns seeing the ball with all terrain 98–99 % at
         * 0.5–3 km, 88–93 % at 3–4 km, 76–79 % at 4–5 km, 30 % at 5.5–6 km (behind mountains); without far terrain
         * 99–100 % to 5 km, 93 % at 5.5–6 km. The trace beyond hills is therefore stronger than real there. Reading
         * every chunk on the line from disk would keep it, at tens of extra chunk reads per plan.
         */
        double shadowLine(Vec3 p) {
            return ThermalShadow.windowLine(ctx.d, p, this::shadowHeight);
        }

        /** Pre-wave first air in this window, {@link Integer#MIN_VALUE} outside it or in an empty slot. */
        int shadowHeight(int x, int z) {
            int dx = (x >> 4) - centre.x + R, dz = (z >> 4) - centre.z + R;
            if (dx < 0 || dx >= SIDE || dz < 0 || dz >= SIDE) return Integer.MIN_VALUE;
            return shadow[(dz * SIDE + dx) * 256 + ((z & 15) << 4 | (x & 15))];
        }

        /** Offset chunk fracture already cached from same snapshots. */
        boolean hasBlast(int dx, int dz) {
            Blast b = ctx.blasts.get(key(ChunkPos.asLong(centre.x + dx, centre.z + dz)));
            return b != null && b.stamp().same(RuinWindow.Stamp.of(window(dx, dz)));
        }
    }

    /**
     * Plan snapshots (server thread): radius-{@link RuinPlanner#REACH} square fully loaded. Property table
     * published after snapshots, only table read by background plan ({@code view} for server thread).
     */
    Grid grid(ServerLevel level, ChunkPos centre, boolean background) {
        // ruined once already: its next plan needs the chunk's present blocks, which the snapshot kept for the neighbors lacks
        ChunkShot own = shots.get(centre.toLong());
        if (own != null && own.outlived()) dropShot(centre.toLong());
        ChunkShot[] g = new ChunkShot[Grid.SIDE * Grid.SIDE];
        for (int dz = -Grid.R; dz <= Grid.R; dz++) {
            for (int dx = -Grid.R; dx <= Grid.R; dx++) g[(dz + Grid.R) * Grid.SIDE + dx + Grid.R] = shot(level, centre.x + dx, centre.z + dz);
        }
        int[] shadow = shadow(level, centre, g);
        RuinPlanner.ensureOwnStates();
        Blast.PropsView view = background ? Blast.publish() : Blast.SERVER;
        return new Grid(this, centre, level.getMinBuildHeight(), level.getMaxBuildHeight(), g, shadow, view,
                IncomingConfig.SERVER.nukeBlockDamage.get(), IncomingConfig.SERVER.nukeTreeFall.get(), IncomingConfig.SERVER.nukeFires.get());
    }

    /**
     * For tests: chunk window from cached snapshots only (disk-read, {@link #putDisk}), for background solver:
     * {@link #shot} would replace in-memory chunk's disk snapshot with memory snapshot.
     */
    Grid cachedGridForTest(ServerLevel level, ChunkPos centre) {
        ChunkShot[] g = new ChunkShot[Grid.SIDE * Grid.SIDE];
        for (int dz = -Grid.R; dz <= Grid.R; dz++) {
            for (int dx = -Grid.R; dx <= Grid.R; dx++) g[(dz + Grid.R) * Grid.SIDE + dx + Grid.R] = shots.getAndMoveToLast(ChunkPos.asLong(centre.x + dx, centre.z + dz));
        }
        int[] shadow = shadow(level, centre, g);
        RuinPlanner.ensureOwnStates();
        return new Grid(this, centre, level.getMinBuildHeight(), level.getMaxBuildHeight(), g, shadow, Blast.publish(),
                IncomingConfig.SERVER.nukeBlockDamage.get(), IncomingConfig.SERVER.nukeTreeFall.get(), IncomingConfig.SERVER.nukeFires.get());
    }

    /**
     * Single snapshot for ground trace without ruins ({@link RuinPlanner#scorch}, server thread): trace needs no
     * neighbors, window contains only chunk.
     */
    Grid scorchGrid(ServerLevel level, ChunkShot shot, Blast.PropsView view) {
        ChunkShot[] g = new ChunkShot[Grid.SIDE * Grid.SIDE];
        g[Grid.R * Grid.SIDE + Grid.R] = shot;
        return new Grid(this, shot.pos(), level.getMinBuildHeight(), level.getMaxBuildHeight(), g, shadow(level, shot.pos(), g), view,
                IncomingConfig.SERVER.nukeBlockDamage.get(), IncomingConfig.SERVER.nukeTreeFall.get(), IncomingConfig.SERVER.nukeFires.get());
    }

    /**
     * Chunk-window fractures (chunk/loaded neighbors), at most one per call (server thread): cold neighbor
     * fracture is separate work unit, not nine in one. true all cached/valid (one-unit chunk plan),
     * false one fracture computed.
     */
    boolean blastsReady(ServerLevel level, ChunkPos pos) {
        pendingWindows.add(pos.toLong());
        Grid g = grid(level, pos, false);
        for (int k = 0; k < 9; k++) {
            int dx = k % 3 - 1, dz = k / 3 - 1;
            if (g.at(dx, dz) == null || g.hasBlast(dx, dz)) continue;
            g.blast(dx, dz);
            return false;
        }
        return true;
    }

    // ---------------------------------------------------------------- background plans

    /**
     * Background chunk plan: task (fractures, collapse, completion all background), snapshot chunk
     * ({@code identityHashCode}; 0 disk snapshot), submission time or latest queued tick while waiting
     * (game time for {@link #TASK_AGE_LIMIT}) and pool priority.
     */
    private record Task(java.util.concurrent.Future<RuinPlan> future, int chunkId, long since, RuinWorkers.Priority priority) {}

    /** Background-plan timeout, ticks: abandon task beyond, build on server thread. */
    static final int TASK_AGE_LIMIT = 600;

    private final Long2ObjectOpenHashMap<Task> tasks = new Long2ObjectOpenHashMap<>();
    /** Chunks whose background plan failed, stalled or stale at replacement twice ({@link #stale}): plan on server thread. */
    private final LongOpenHashSet failed = new LongOpenHashSet();
    /** Chunks whose background plan was stale at replacement once ({@link #stale}). */
    private final LongOpenHashSet staleOnce = new LongOpenHashSet();
    private int failures;

    /**
     * Submit plan to background threads (server thread; chunk plus radius-{@link RuinPlanner#REACH} square fully
     * loaded): snapshot now, fractures/collapse/completion background. false too many tasks
     * ({@link RuinWorkers#admit}), retry later. For the preparation in flight: from the same window it makes the flash layer too ({@link RuinPlan#layer}).
     */
    boolean submit(ServerLevel level, LevelChunk chunk) {
        return submit(level, chunk.getPos(), System.identityHashCode(chunk), RuinWorkers.Priority.NEAR, true);
    }

    /** Same at ruin-pool {@code priority}. */
    boolean submit(ServerLevel level, LevelChunk chunk, RuinWorkers.Priority priority) {
        return submit(level, chunk.getPos(), System.identityHashCode(chunk), priority, false);
    }

    /**
     * Submit outside-memory chunk plan to background (server thread): radius-{@link RuinPlanner#REACH} square
     * snapshots read from disk ({@link #putDisk}) or captured from in-memory chunks. Distant prebuilt ruins,
     * lowest pool priority.
     */
    boolean submitDisk(ServerLevel level, ChunkPos pos) {
        return submit(level, pos, 0, RuinWorkers.Priority.FAR, false);
    }

    private boolean submit(ServerLevel level, ChunkPos pos, int chunkId, RuinWorkers.Priority priority, boolean layer) {
        long key = pos.toLong();
        if (tasks.containsKey(key)) return true;
        // running and ready-uncollected tasks bounded: ready plan retains memory. Player-visible tasks use only
        // their priority capacity: tasks preparation handed to detonation do not block them
        if (!RuinWorkers.admit(priority) || priority != RuinWorkers.Priority.SEEN && !takesTask()) return false;
        int band = RuinCost.band(d, pos);
        long t0 = System.nanoTime();
        Grid g = grid(level, pos, true);
        RuinCost.shot(band, System.nanoTime() - t0);
        if (g.at(0, 0) == null) throw new IllegalStateException("no snapshot of chunk " + pos);
        tasks.put(key, new Task(RuinWorkers.submit(() -> {
            RuinWorkers.checkStop();
            long t1 = System.nanoTime();
            g.solveBlasts();
            Collapse c = Collapse.solve(g);
            long t2 = System.nanoTime();
            RuinWorkers.checkStop();
            RuinPlan plan = RuinPlanner.finish(g, c);
            RuinCost.plan(band, System.nanoTime() - t1, t2 - t1, plan);
            if (layer && plan != RuinPlan.EMPTY) plan.layer = RuinPlanner.flash(g);
            return plan;
        }, priority), chunkId, level.getGameTime(), priority));
        pendingWindows.remove(key);
        return true;
    }

    /**
     * The chunk's plan no longer waits for its window (its chunk waits for something else, or the pool refused it): the
     * window's snapshots become an ordinary cache ({@link #trimShots}); asking again reads what is missing.
     */
    void abandonWindow(long chunk) {
        pendingWindows.remove(chunk);
    }

    /**
     * Whether another plan below {@link RuinWorkers.Priority#SEEN} fits beside this detonation's running and
     * uncollected ones (twice the pool: a ready plan retains memory until its chunk collects it).
     */
    boolean takesTask() {
        return tasks.size() < 2 * RuinWorkers.capacity();
    }

    /** For tests: {@code n} finished plans nobody collects, for chunks far outside the zone (a jammed detonation). */
    void jamForTest(int n) {
        for (int i = 0; i < n; i++)
            tasks.put(ChunkPos.asLong(1_000_000 + i, 1_000_000), new Task(java.util.concurrent.CompletableFuture.completedFuture(null), 0, now, RuinWorkers.Priority.NEAR));
    }

    /** For tests: the chunk's background plan ends with an exception. */
    void failForTest(long chunk) {
        Task t = tasks.get(chunk);
        t.future.cancel(false);
        tasks.put(chunk, new Task(java.util.concurrent.CompletableFuture.failedFuture(new IllegalStateException("test: the plan fails")), t.chunkId, t.since, t.priority));
    }

    /** Chunk has running or ready background plan. */
    boolean running(long chunk) {
        return tasks.containsKey(chunk);
    }

    /**
     * Promote chunk plan still waiting at lower pool priority to {@code priority}
     * (server thread; {@link RuinWorkers#promote}).
     */
    void promote(long chunk, RuinWorkers.Priority priority) {
        Task t = tasks.get(chunk);
        if (t == null || t.priority.compareTo(priority) <= 0) return;
        java.util.concurrent.Future<RuinPlan> moved = RuinWorkers.promote(t.future, priority);
        if (moved != null) tasks.put(chunk, new Task(moved, t.chunkId, t.since, priority));
    }

    /** Background plans running or ready/uncollected. */
    int tasks() {
        return tasks.size();
    }

    /** Background chunk plan ready (collect in one work unit). */
    boolean done(long chunk) {
        Task t = tasks.get(chunk);
        return t != null && t.future.isDone();
    }

    /** A finished background plan, left for its chunk to collect; null: none, or it failed. */
    @Nullable
    RuinPlan finished(long chunk) {
        Task t = tasks.get(chunk);
        return t != null && t.future.state() == java.util.concurrent.Future.State.SUCCESS ? t.future.resultNow() : null;
    }

    /** Background plan failed/stalled: build on server thread. */
    boolean failed(long chunk) {
        return failed.contains(chunk);
    }

    /**
     * Background plan stale at replacement, plan-position blocks changed during build (server thread): once more in the
     * background (a dense city chunk takes tens of milliseconds, a whole tick on the server thread). Stale again
     * (redstone clock, Create mechanism), it could go on so indefinitely: plan from current chunk on server thread.
     */
    void stale(long chunk) {
        if (!staleOnce.add(chunk)) failed.add(chunk);
    }

    /**
     * Background plans running over {@link #TASK_AGE_LIMIT} ticks (server thread, every tick): abandon task
     * ({@code cancel(true)} interrupts solver thread if stuck), add chunk to {@link #failed}, plan on
     * server thread. Deadline from work start: distant task awaiting higher-priority tasks in pool queue is
     * not stuck.
     */
    void expire(long now) {
        this.now = now;
        if (tasks.isEmpty()) return;
        var it = tasks.long2ObjectEntrySet().fastIterator();
        while (it.hasNext()) {
            var e = it.next();
            Task t = e.getValue();
            if (t.future.isDone()) continue;
            if (!RuinWorkers.started(t.future)) {
                // still queued
                if (t.since != now) e.setValue(new Task(t.future, t.chunkId, now, t.priority));
                continue;
            }
            if (now - t.since < TASK_AGE_LIMIT) continue;
            t.future.cancel(true);
            it.remove();
            failed.add(e.getLongKey());
            RuinWorkers.expired();
            Incoming.LOG.warn("Ruins for detonation #{}: background plan for chunk {} not ready in {} ticks — abandoned, building on the server thread",
                    d.id(), new ChunkPos(e.getLongKey()), TASK_AGE_LIMIT);
        }
    }

    /**
     * Ready background plan (server thread). null if building, chunk reloaded since (resubmitted),
     * or plan failed ({@link #failed}). Disk-snapshot plan also valid for chunk loaded since:
     * replacement checks old plan-position states and rescans columns ({@link RuinPlan#apply}).
     */
    @Nullable
    RuinPlan collect(ServerLevel level, LevelChunk chunk) {
        Task t = tasks.get(chunk.getPos().toLong());
        if (t != null && t.chunkId != 0 && t.future.isDone() && System.identityHashCode(chunk) != t.chunkId) {
            // chunk unloaded/reloaded: snapshots from different chunk
            tasks.remove(chunk.getPos().toLong());
            submit(level, chunk, t.priority);
            return null;
        }
        return collect(chunk.getPos());
    }

    /** Ready background plan wherever chunk is (server thread): see {@link #collect(ServerLevel, LevelChunk)}. */
    @Nullable
    RuinPlan collect(ChunkPos pos) {
        long key = pos.toLong();
        Task t = tasks.get(key);
        if (t == null || !t.future.isDone()) return null;
        tasks.remove(key);
        RuinPlan plan;
        try {
            plan = t.future.get();
        } catch (java.util.concurrent.ExecutionException e) {
            failed.add(key);
            // solver error repeats across many chunks: log first occurrences
            if (failures++ < 3) Incoming.LOG.error("Ruins for detonation #{}: background plan for chunk {} failed; building on the server thread", d.id(), pos, e.getCause());
            return null;
        } catch (InterruptedException | java.util.concurrent.CancellationException e) {
            return null;
        }
        planned(pos);
        doneAt.put(key, now);
        return plan;
    }

    /** Chunk unloaded: live-chunk background plan/snapshot invalid (disk-snapshot plan remains valid). */
    void forget(long chunk) {
        pendingWindows.remove(chunk);
        Task t = tasks.get(chunk);
        if (t != null && t.chunkId != 0) {
            tasks.remove(chunk);
            t.future.cancel(false);
        }
        dropShot(chunk);
    }

    /** Background plans no longer needed (cancel, world unload): abandon tasks. */
    void cancelTasks() {
        for (Task t : tasks.values()) t.future.cancel(false);
        tasks.clear();
        pendingWindows.clear();
    }

    /** Chunk plan built: release fractures needed only by surrounding plans. */
    void planned(ChunkPos pos) {
        pendingWindows.remove(pos.toLong());
        planned.add(pos.toLong());
        forget(pos, 1, this::plannedOrNever, k -> blasts.remove(key(k)));
        forget(pos, RuinPlanner.REACH, this::plannedOrNever, this::dropShot);
    }

    /** Before a chunk's ruins (server thread): its cached snapshot if valid, to stay so ({@link ChunkShot#ruinedBy}). */
    @Nullable
    ChunkShot validShot(LevelChunk chunk) {
        long key = chunk.getPos().toLong();
        ChunkShot s = shots.get(key);
        return s != null && s.current(chunk, applied.get(key)) ? s : null;
    }

    /**
     * Chunk ruins applied from plan. Neighbors planned later read this chunk's original world from the plan's old blocks
     * ({@link ChunkShot}), so only those are kept ({@link RuinPlan#oldBlocks}), until the whole 5×5 square around it
     * stands ({@link #finished}).
     */
    void applied(LevelChunk chunk, RuinPlan plan, short[] motion) {
        ChunkPos pos = chunk.getPos();
        long key = pos.toLong();
        RuinPlan old = plan.oldBlocks();
        Applied was = applied.put(key, new Applied(old, motion));
        appliedBytes += (old == null ? 0 : old.bytes()) - (was == null || was.plan == null ? 0 : was.plan.bytes());
        if (old != null) kept.addAndMoveToLast(key);
        else kept.remove(key);
        finished(pos);
    }

    /** Chunk ruins stand (an empty plan too): neighbors stop keeping their old world and snapshots for its windows. */
    void finished(ChunkPos pos) {
        pendingWindows.remove(pos.toLong());
        planned.add(pos.toLong());
        stood.add(pos.toLong());
        releaseAround(pos);
    }

    /**
     * Settlement will not visit the chunk again (read as absent, unfinished or ruined already; {@link #settledBefore}
     * now holds for it): neighbors whose squares it completed stop keeping their old world. Not recorded in
     * {@link #stood} (one entry per confirmed position of a whole-map pass); a window or plan of the chunk in progress
     * keeps it open (the zone behind the wave may be planning an unfinished chunk now).
     */
    void neverPlanned(ChunkPos pos) {
        long k = pos.toLong();
        if (pendingWindows.contains(k) || tasks.containsKey(k)) return;
        releaseAround(pos);
    }

    private void releaseAround(ChunkPos pos) {
        forget(pos, 1, this::stoodOrNever, k -> blasts.remove(key(k)));
        forget(pos, RuinPlanner.REACH, this::stoodOrNever, this::dropShot);
        forget(pos, 2, this::stoodOrNever, k -> {
            release(k);
            dropFlashed(k);
        });
    }

    /** Pre-flash world of a chunk no longer needed: surrounding windows built, or its old blocks dropped. */
    private void dropFlashed(long k) {
        RuinPlan f = flashed.remove(k);
        if (f != null) flashedBytes -= f.bytes();
    }

    /** Applied chunk's kept old blocks dropped: its ruins now stand for the original world in every later window. */
    private void release(long k) {
        Applied a = applied.get(k);
        if (a != null && a.plan != null) {
            appliedBytes -= a.plan.bytes();
            applied.put(k, new Applied(null, a.motion));
        }
        kept.remove(k);
    }

    /**
     * Chunks this context will never plan although they are not in {@link #stood}: those a settlement pass confirmed
     * before a restart (behind its durable cursor, {@link RuinSettle}), set by the pass while it runs. Chunks beyond
     * the ruin radius are never planned either. Without them a resumed pass keeps every plan along its restart ring for
     * good, and the zone's outer edge keeps its last two rings.
     */
    java.util.function.LongPredicate settledBefore = k -> false;

    private boolean stoodOrNever(long k) {
        return stood.contains(k) || never(k);
    }

    /** A plan of it is still to come, as far as is known. */
    boolean awaited(long chunk) {
        return !plannedOrNever(chunk);
    }

    private boolean plannedOrNever(long k) {
        return planned.contains(k) || never(k);
    }

    private boolean never(long k) {
        // a chunk being planned here now is not "never" whatever the pass says (one generated after the layout)
        if (pendingWindows.contains(k) || tasks.containsKey(k)) return false;
        return !ScarQueue.inRange(new ChunkPos(k), d) || settledBefore.test(k);
    }

    /** Applied chunks still keeping old blocks, oldest first (apply order). */
    private final it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet kept = new it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet();
    /** Kept old blocks dropped early for the memory cap ({@link #evictKept}), since the context was made. */
    private long evicted;

    /** Bytes of old blocks kept for neighbors' windows ({@link #applied}). */
    long keptBytes() {
        return appliedBytes;
    }

    long evictedKept() {
        return evicted;
    }

    /**
     * Drop the oldest kept old blocks (and the chunk's pre-flash world) until {@code bytesToFree} are freed, within the
     * clock. A neighbor planned later then reads the ruined chunk as its original world (as after a restart, which forgets
     * them all).
     *
     * @return bytes freed
     */
    long evictKept(long bytesToFree, WorkClock clock) {
        long before = appliedBytes, limit = Math.max(0, appliedBytes - bytesToFree);
        while (appliedBytes > limit && !kept.isEmpty() && clock.canStart()) {
            long unit = clock.begin();
            try {
                for (int i = 0; i < 64 && appliedBytes > limit && !kept.isEmpty(); i++) {
                    long k = kept.firstLong();
                    release(k);
                    dropFlashed(k);
                    evicted++;
                }
            } finally { clock.end(unit); }
        }
        return before - appliedBytes;
    }

    /** Chunks within radius r of pos whose entire radius-r square is {@code done} go into {@code drop}. */
    private static void forget(ChunkPos pos, int r, java.util.function.LongPredicate done, java.util.function.LongConsumer drop) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int x = pos.x + dx, z = pos.z + dz;
                boolean all = true;
                for (int ex = -r; all && ex <= r; ex++) {
                    for (int ez = -r; all && ez <= r; ez++) all = done.test(ChunkPos.asLong(x + ex, z + ez));
                }
                if (all) drop.accept(ChunkPos.asLong(x, z));
            }
        }
    }

}
