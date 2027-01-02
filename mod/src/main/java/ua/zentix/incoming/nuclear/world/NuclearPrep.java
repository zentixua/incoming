package ua.zentix.incoming.nuclear.world;

import ua.zentix.base.api.WorkClock;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongRBTreeSet;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.claim.NuclearClaims;
import ua.zentix.incoming.compat.DhUpdates;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.work.WorkScheduler;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.NuclearWarhead;
import ua.zentix.incoming.util.Terrain;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Prebuilt ruins during ICBM flight (minute and a half): in-memory chunks within ruin radius ({@link Detonation#ruinRadius})
 * get ruin plans ({@link RuinPlanner}): snapshots on server tick, fractures/collapse on background threads
 * ({@link RuinWorkers}), completion from live chunk back on tick under budget. When wave reaches chunk, only
 * write plan into sections ({@link RuinPlan#apply}): destruction follows front instead of chasing it. Chunks
 * loaded during flight picked up every {@link #REFRESH} ticks; preparation loads nothing.
 * <p>
 * After the burst nothing is loaded into the world for these plans: they go to the far pictures ({@link FarLods}), a chunk that loads takes its own ({@link ScarQueue}), and {@link RuinSettle} writes
 * the saved zone at the pace the server has room for. The zone loaded here once more, 29 km across after 1 Mt, filled a server of 4 GB. Unsaved: restart rebuilds preparation from scheduled strike.
 * <p>
 * Burst location/ground match detonation ({@link NuclearWarhead#geometry}); plan depends neither on time
 * nor detonation seed, only location, yield, scale, and matches detonation there; such detonation
 * takes preparation location, ground and visibility ({@link #planned}).
 */
public final class NuclearPrep {
    /** Ground pressure threshold for prebuilt ruins. */
    static final double PSI = 5;
    /** Minimum ticks before detonation to start preparation. */
    private static final int MIN_LEAD = 100;
    /**
     * Longest time ahead of a detonation its preparation runs: 10 min. A missile may wait an hour on its pad, and through that
     * hour it would hold the plans' memory, its area against an earlier strike and the weather its geometry was taken in.
     */
    static final int MAX_LEAD = 12_000;
    /** Ticks between picking up flight-loaded chunks and logging behind-wave zone progress. */
    private static final int REFRESH = 40, ZONE_REPORT = 600;
    /** How long after the burst its plans are kept at most, ticks. */
    private static final int ZONE_HOLD = 12_000;
    /**
     * Prebuilt-ruin memory cap, bytes: ready plans, chunk snapshots (memory/disk), in-flight reads, background
     * thread buffers. Beyond cap new reads await plans releasing snapshots; no further plans built above cap.
     */
    static final long PLANS_CAP = 512L << 20;
    /**
     * Of it once the burst is there, {@link #giveBack} beyond: the plans of a large saved zone fill the cap, and {@link RuinSettle}, which works in the half of it that is free, would stand still.
     */
    private static final long LANDED_CAP = PLANS_CAP / 4;
    private long landedCap = LANDED_CAP;
    /** Concurrent disk reads and estimated memory per read (parsed city chunk tens of KB). */
    static final int READS = 64;
    static final long READ_BYTES = 96L << 10;
    /**
     * Chunks past the heavy zone marked as never planned from disk: windows of its edge read {@link RuinPlanner#REACH} beyond it,
     * and those snapshots go once all within the same reach of them is settled.
     */
    private static final int EDGE = 2 * RuinPlanner.REACH;
    /** Windows the read-ahead looks through per tick: a zone mostly not generated has few to read, thousands to pass. */
    private static final int LOOKS = 256;
    /** Windows of given-up chunks ({@link Prep#left}) being read at once. */
    private static final int LEFT_WINDOWS = 4;
    /** Allowed detonation-location difference from plan, blocks. */
    private static final double SAME_PLACE = 8;

    /** For {@link #heapTight}: previous heap sample number and consecutive above-limit samples. */
    private long lastMeasured;
    private int heapStrikes;
    /** Chunks without a snapshot in the window last looked through ({@link #window}). */
    private final LongArrayList missing = new LongArrayList();

    private static final class Prep {
        final int strike;
        final long detonateTime;
        @Nullable
        Detonation geometry;
        /** Zone layout ({@link #layout}) while built in background; null if ready or not started. */
        @Nullable
        CompletableFuture<Layout> layout;
        /** Heavy-zone chunks nearest first (zone behind wave). */
        long[] order = new long[0];
        /** The same chunks as they are planned from disk: in that order, or for a burst nobody saw coming as they are seen ({@link #turns}). */
        long[] turns = order;
        /** In-memory chunks within ruin radius nearest first: prebuild plans. */
        final LongArrayList todo = new LongArrayList();
        int nextTodo;
        final LongOpenHashSet considered = new LongOpenHashSet();
        /** All chunks ever in memory within ruin radius during flight (denominator in “ready”/“pre-built ruins” lines). */
        final LongOpenHashSet everInMemory = new LongOpenHashSet();
        /** Plans for in-memory chunks (near preparation). */
        int nearPlans;
        /** Chunks with background plans running. */
        final LongArrayList submitted = new LongArrayList();
        long nextRefresh;
        boolean capped;
        long nextZoneReport;
        /** Zone report being counted, last finished one. */
        @Nullable
        Tally tally, lastTally;
        /** Chunks beyond heavy-zone edge within {@link #EDGE}: no prebuilt plans from disk. */
        long[] edge = new long[0];
        /** Memory tight: stop prebuilding. */
        boolean heapStop;
        final RetainedPlans plans = new RetainedPlans();
        /** All-chunk ruins (neighbor fractures): transferred to detonation with plans. */
        @Nullable
        RuinContext ruins;
        /** The burst itself: {@link #geometry} of a strike in flight has no time yet. */
        @Nullable
        Detonation landed;
        /** Handed to this detonation ID; -1 still flying. */
        int detonation = -1;
        /** Ruins no longer needed: ends with the next tick. */
        boolean draining;
        long handedOff;
        boolean announced;

        // ---- phase 2: heavy zone outside memory, disk in wave-arrival order
        @Nullable
        DiskShots.Format format;
        /** In-flight disk reads (submitted, result not yet parsed) and background results. */
        final LongOpenHashSet reading = new LongOpenHashSet();
        final RuinInbox<DiskShots.Read> reads;
        /**
         * Chunks absent as fully generated disk chunks, with the reason ({@link DiskShots.Read#skip} before colon): no preplans for
         * them/neighbors, until one is loaded or saved ({@link #arrived}).
         */
        final Long2ObjectOpenHashMap<String> unreadable = new Long2ObjectOpenHashMap<>();
        /** Chunks loaded or saved while being read: a read that found nothing is out of date. */
        final LongOpenHashSet outdated = new LongOpenHashSet();
        /** {@link #unreadable} by reason, for “ready” line. */
        final Object2IntOpenHashMap<String> unreadWhy = new Object2IntOpenHashMap<>();
        /** {@link #turns} cursors: submitted window reads and plans. */
        int nextRead, nextFar;
        /**
         * Zone chunks the near preparation gave up ({@link #toDisk}) or whose window has become whole ({@link #arrived}), nearest
         * first: {@link #nextFar} may have passed them. Planned from disk in their place of the wave's order.
         */
        final LongRBTreeSet left = new LongRBTreeSet((a, b) -> {
            int byDistance = Double.compare(distance(a), distance(b));
            return byDistance != 0 ? byDistance : Long.compare(a, b);
        });
        /** Chunks whose turn has come and whose windows are kept for it ({@link RuinContext#awaitWindow}). */
        final LongOpenHashSet awaited = new LongOpenHashSet();
        /** Radius of {@link #order}, blocks; negative until the layout is there. */
        double zoneRadius = -1;
        /** Chunks whose disk-snapshot plans background threads build. */
        final LongArrayList farRunning = new LongArrayList();
        int farPlans, diskShots, farSkipped;
        /** {@link #order} cursor: wave-reached chunks submitted to distant LODs ({@link FarLods}). */
        int nextLod;
        /** Planned a second time ({@link #stale}): no chunk is a third. */
        final LongOpenHashSet renewed = new LongOpenHashSet();
        /** After the burst {@link #giveBack} goes round in {@link #turns}, and what it has given back, by how far each brought its chunk down. */
        int nextBack;
        final it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap gaveBack = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
        /**
         * Heavy-zone chunks in memory at detonation; the rest of {@link #order} is the “far rings” line. Collected from the
         * loaded chunk holders (a few thousand), not by asking for each of the zone's chunks (1 Mt: 524k, 32 ms).
         */
        @Nullable
        LongOpenHashSet loadedAtDetonation;
        /** Heavy-zone chunks outside memory at detonation. */
        int farAtDetonation;
        /** Zone LOD copies from ready disk plans, into DH with front. */
        final FrontLods lods;
        /** Ruined chunks sent to players ahead of the wave. */
        final AheadChunks ahead;
        final FarAhead far;

        Prep(int strike, long detonateTime, java.util.function.LongConsumer accounting) {
            this.strike = strike;
            this.detonateTime = detonateTime;
            this.lods = new FrontLods(strike, accounting);
            AheadRest rest = new AheadRest();
            this.ahead = new AheadChunks(strike, rest);
            this.far = new FarAhead(strike, rest);
            this.reads = new RuinInbox<>(accounting, READ_BYTES);
        }

        double distance(long chunk) {
            return horizontal(new ChunkPos(chunk), geometry);
        }

        /** The near preparation gives this chunk up: it, or a neighbour, has left memory. */
        void toDisk(long chunk, ScarQueue scars) {
            if (ruins == null || zoneRadius < 0 || plans.containsKey(chunk)) return;
            if (detonation >= 0) {
                // it left before its ruins were written, as where a player has just gone: planned from disk, or it would stand whole from afar until the settlement comes to it
                if (distance(chunk) > zoneRadius || scars.ruined(detonation, chunk)) return;
                ruins.planLost(chunk);
                left.add(chunk);
                return;
            }
            if (distance(chunk) > zoneRadius) {
                // no plans from disk out there: snapshots round it wait for it no more. Past the ruins' reach none ever did, and
                // every chunk the world unloads during a flight comes here
                if (ScarQueue.inRange(new ChunkPos(chunk), geometry)) ruins.noPlan(chunk);
                return;
            }
            if (ruins.planAgain(chunk)) farSkipped--;
            left.add(chunk);
        }

        /** A landed burst's chunk is planned from the disk once more, as it is there now. */
        boolean again(ServerLevel level, long chunk) {
            if (draining || heapStop || zoneRadius < 0 || FarLods.inWorld(level, chunk) || distance(chunk) > zoneRadius) return false;
            ruins.planLost(chunk);
            ruins.forget(chunk);
            left.add(chunk);
            return true;
        }

        /** The chunk has a plan, or one in work, or will be planned on the spot. */
        boolean settled(long chunk) {
            return plans.containsKey(chunk) || ruins.running(chunk) || ruins.failed(chunk) || ruins.doneAt(chunk) >= 0;
        }

        /** The chunk's ruins will be built on the spot after the wave: the snapshots around it wait for it no more. */
        void unplanned(long chunk) {
            if (ruins.noPlan(chunk) && distance(chunk) <= zoneRadius) farSkipped++;
        }

        void unread(long chunk, String why) {
            if (unreadable.put(chunk, why) == null) unreadWhy.addTo(why, 1);
        }

        /**
         * The chunk is in memory now, or goes to disk with its blocks final. If it could not be read before, the windows skipped for it get
         * another turn: one for each load or save, so a broken chunk is not read endlessly.
         */
        void arrived(long chunk) {
            if (detonation >= 0 || ruins == null) return;
            if (reading.contains(chunk)) outdated.add(chunk);
            String why = unreadable.remove(chunk);
            if (why == null) return;
            if (unreadWhy.addTo(why, -1) == 1) unreadWhy.removeInt(why);
            for (int dx = -RuinPlanner.REACH; dx <= RuinPlanner.REACH; dx++) {
                for (int dz = -RuinPlanner.REACH; dz <= RuinPlanner.REACH; dz++) {
                    long c = ChunkPos.asLong(ChunkPos.getX(chunk) + dx, ChunkPos.getZ(chunk) + dz);
                    if (distance(c) > zoneRadius || !ruins.planAgain(c)) continue;
                    farSkipped--;
                    left.add(c);
                }
            }
        }

        /** The chunk's turn has come and it waits: its window's snapshots stay. */
        void await(long chunk) {
            awaited.add(chunk);
            ruins.awaitWindow(chunk);
        }

        /** The chunk's turn is over. */
        void passed(long chunk) {
            if (awaited.remove(chunk)) ruins.abandonWindow(chunk);
        }

        /** No more plans from disk: no window is kept for them. */
        void awaitNothing() {
            for (long c : awaited) ruins.abandonWindow(c);
            awaited.clear();
        }

        /** The wave has been there and the plan brings something down: the far picture has got it, or is about to. */
        boolean reached(long chunk, long now) {
            if (gaveBack.get(chunk) > 0) return true;
            RuinPlan plan = landed == null ? null : plans.get(chunk);
            return plan != null && plan.lowered() > 0 && ScarQueue.due(landed, new ChunkPos(chunk)) <= now;
        }

        Handoff handoff() {
            return new Handoff(plans, ruins, ahead, far, () -> turns, () -> nextFar);
        }

        /** Its turn to be planned from disk is still to come, or its plan is being made. */
        boolean expects(long chunk) {
            if (draining || heapStop || capped || ruins == null || plans.containsKey(chunk)) return false;
            if (layout != null) return true;
            return !(farSubmitted() && farRunning.isEmpty()) && distance(chunk) <= zoneRadius && ruins.awaited(chunk);
        }

        /** No zone chunk still waits to be submitted from disk. */
        boolean farSubmitted() {
            return nextFar >= turns.length && left.isEmpty();
        }
    }

    // The completion retains this counter, never the abandoned preparation/world.
    private final java.util.concurrent.atomic.AtomicLong readBytes = new java.util.concurrent.atomic.AtomicLong();
    private final List<Prep> preps = new ArrayList<>();
    /** Strikes whose preparation failed: do not restart (otherwise error logged every tick). */
    private final java.util.Set<Integer> failed = new java.util.HashSet<>();
    private WorkClock clock = WorkClock.decaying(0.5);
    /**
     * Once the burst is there the plans from disk have this much of a tick even where the lane's other work has left nothing, as ruins in view have theirs: a busy server would make none at all in the seconds
     * that count, and the far picture waits for them.
     */
    private static final long LEAST_NANOS = 1_000_000;
    /** The last tick's. */
    private long now;
    private final WorkClock least = WorkClock.decaying(0.5);

    private boolean may(Prep p, WorkClock shared) {
        return clock.canStart() && (shared.canStart() || p.detonation >= 0 && !shared.isCounting() && least.canStart());
    }

    private void spent(long nanos) {
        clock.record(nanos);
        least.record(nanos);
    }

    /** Total prebuilt ruins across strikes (tests, status). */
    public int plannedChunks() {
        return preps.stream().mapToInt(p -> p.plans.size()).sum();
    }

    /** No preparations: release ruin-solver buffers. */
    public boolean idle() {
        return preps.isEmpty();
    }

    /**
     * A strike not yet burst has ruins still being worked out. Ruin settlement yields to these only: one whose ruins are
     * ready ({@code announced}) just waits for its burst, and a handed-off zone does the same kind of work as settlement, inside its own
     * memory estimate, and waiting for it stopped settlement for the whole {@link #ZONE_HOLD} (500 kt over the Silo map,
     * 12.11.2026: 0 of 325 632 positions in 10 minutes while the zone finished 7238 of 169 372 chunks).
     */
    boolean preparing() {
        for (Prep p : preps) if (p.detonation < 0 && !p.announced) return true;
        return false;
    }

    /** Chunk unloaded: background plan unnecessary. */
    void forget(long chunk, ScarQueue scars) {
        for (Prep p : preps) {
            p.submitted.rem(chunk);
            // the disk cursor passes a chunk in memory as the near preparation's, which looks for new ones every REFRESH ticks only
            p.toDisk(chunk, scars);
            // before detonation preparation ruins outside NuclearWorld: preparation removes task itself
            if (p.ruins != null && p.detonation < 0) p.ruins.forget(chunk);
            p.considered.remove(chunk);
        }
    }

    /** Retained preparation estimates; handed-off contexts are counted by NuclearWorld, not twice here. */
    long retainedBytes() {
        long bytes = readBytes.get();
        for (Prep p : preps) {
            bytes += p.plans.bytes() + p.lods.retainedBytes();
            if (p.ruins != null && p.detonation < 0) bytes += p.ruins.retainedBytes();
            bytes += (long) (p.order.length + (p.turns == p.order ? 0 : p.turns.length) + p.edge.length) * Long.BYTES;
        }
        return bytes;
    }

    /** One server-wide preparation admission estimate; multiple strikes/dimensions share the cap. */
    static long memory(ServerLevel level) {
        return memory(level, true);
    }

    static long memory(ServerLevel level, boolean reserveWorkers) {
        long bytes = 0;
        int height = level.getHeight();
        for (ServerLevel other : level.getServer().getAllLevels()) {
            if (!other.hasData(ModAttachments.NUCLEAR_WORLD)) continue;
            height = Math.max(height, other.getHeight());
            bytes += NuclearWorld.get(other).workingRuinBytes();
        }
        return bytes + (reserveWorkers ? RuinWorkers.bufferBytes(height) : RuinWorkers.residentBufferBytes(height));
    }

    // ---------------------------------------------------------------- tick

    /**
     * Budgeted preparation: own deadline (shared-budget fraction {@link WorkScheduler#PREP_SHARE}) and nuclear-lane deadline.
     *
     * @param shared shared tick clock (already started)
     */
    public void tick(ServerLevel level, NuclearEvents events, ScarQueue scars, WorkClock shared) {
        long now = this.now = level.getGameTime();
        long cap = WorkScheduler.prepCapNanos();
        // new strikes: preparation from the order, no earlier than MAX_LEAD
        for (NuclearEvents.ScheduledStrike s : events.scheduled()) {
            if (!IncomingConfig.SERVER.nukeBlockDamage.get()) break;
            if (s.detonateTime() - now < MIN_LEAD || s.detonateTime() - now > MAX_LEAD || failed.contains(s.id()) || preps.stream().anyMatch(p -> p.strike == s.id())) continue;
            // one area, one preparation: second strike at same places prebuilds no ruins (single-zone memory)
            if (preps.stream().anyMatch(p -> p.geometry != null && p.detonation < 0
                    && Math.hypot(p.geometry.burst().x - s.target().x, p.geometry.burst().z - s.target().z) < 2 * heavyRadius(p.geometry) + 64)) continue;
            preps.add(new Prep(s.id(), s.detonateTime(), readBytes::addAndGet));
        }
        clock.start(Math.max(1_000_000L, cap));
        // one for all of them, the oldest first as in the rest
        least.start(LEAST_NANOS);
        for (Iterator<Prep> it = preps.iterator(); it.hasNext(); ) {
            Prep p = it.next();
            try {
                if (p.draining) {
                    if (p.detonation < 0) {
                        p.far.undo(level);
                        p.ahead.undo(level);
                    }
                    discardPreparation(p);
                    p.lods.clear(level);
                    // before detonation preparation tasks not handed off: abandon
                    if (p.ruins != null && p.detonation < 0) p.ruins.cancelTasks();
                    it.remove();
                    continue;
                }
                if (p.detonation >= 0) {
                    if (!p.heapStop && heapTight()) stopForHeap(p);
                    Detonation d = events.detonations().stream().filter(x -> x.id() == p.detonation).findFirst().orElse(null);
                    if (p.layout != null) {
                        // a burst nobody saw coming: its zone is being laid out
                        Layout l = p.layout.getNow(null);
                        if (l == null) continue;
                        install(p, l);
                        p.farAtDetonation = p.order.length - p.loadedAtDetonation.size();
                    }
                    long q0 = System.nanoTime();
                    if (landedBytes() > room(p)) giveBack(level, p, shared);
                    if (d != null && p.ruins != null) far(level, p, shared);
                    long q1 = System.nanoTime();
                    if (d != null) farLods(level, p, d, now);
                    long q2 = System.nanoTime();
                    frontLods(level, p, now);
                    long q3 = System.nanoTime();
                    if (NukeDiag.ON && q3 - q0 > 20_000_000L) Incoming.LOG.info("DIAG prep #{} tick {}: far {} ms, far LODs {} ms, front LODs {} ms",
                            p.detonation, now - p.handedOff, (q1 - q0) / 100_000 / 10.0, (q2 - q1) / 100_000 / 10.0, (q3 - q2) / 100_000 / 10.0);
                    if (now >= p.nextZoneReport && p.tally == null) {
                        p.nextZoneReport = now + ZONE_REPORT;
                        p.tally = new Tally();
                        if (NukeDiag.ON) Incoming.LOG.info("DIAG ruin queue: {}; I/O: {}", NukeDiag.takeWaits(), NukeDiag.io(level));
                    }
                    tally(p, scars, d, now);
                    boolean zoneDone = d == null || p.heapStop || p.capped || p.farSubmitted() && p.farRunning.isEmpty()
                            // whoever had a far picture may come back: till the saved world has the ruins
                            || !DhUpdates.enabled(level) && now % 100 == 0 && NuclearWorld.get(level).settling(level).stream().noneMatch(x -> x.detonation() == p.detonation);
                    if (zoneDone && p.gaveBack.isEmpty() && !scars.hasPrepared(p.detonation) || now - p.handedOff > ZONE_HOLD) {
                        // last finished count (a fresh full pass would cost one long tick)
                        if (p.lastTally != null) report(p, p.lastTally, d != null && p.loadedAtDetonation != null && p.ruins != null);
                        scars.dropPrepared(p.detonation, zone(p));
                        if (zoneDone && p.farSubmitted() && !p.capped && !p.heapStop && p.gaveBack.isEmpty()) planned.add(p.detonation);
                        p.draining = true;
                    }
                    continue;
                }
                NuclearEvents.ScheduledStrike s = events.scheduled().stream().filter(x -> x.id() == p.strike).findFirst().orElse(null);
                if (s == null) {
                    // cancelled or detonation differs from planned location
                    p.draining = true;
                    continue;
                }
                work(level, s, p, shared);
            } catch (RuntimeException e) {
                Incoming.LOG.error("Ruin preparation for strike #{} failed with an exception; dropped", p.strike, e);
                failed.add(p.strike);
                if (p.draining) {
                    // failed while ending: not again (otherwise error every tick)
                    it.remove();
                    continue;
                }
                if (p.detonation >= 0) scars.dropPrepared(p.detonation, zone(p));
                p.draining = true;
            }
        }
    }

    private void work(ServerLevel level, NuclearEvents.ScheduledStrike s, Prep p, WorkClock shared) {
        if (p.geometry == null) {
            // detonation location as for actual burst: ground beneath target from ready chunk (target area held since launch)
            if (!Terrain.ready(level, BlockPos.containing(s.target()))) return;
            p.geometry = NuclearWarhead.geometry(level, s.surface() ? NuclearWarhead.surfaceAt(level, s.target()) : s.target(), s.yieldKt(), s.airBurst(),
                    (float) IncomingConfig.SERVER.effectsScale());
            Detonation g = p.geometry;
            // background layout: a 15 kt zone has some 33 thousand chunks
            p.layout = CompletableFuture.supplyAsync(() -> layout(g, List.of()), Util.backgroundExecutor());
            p.ruins = new RuinContext(level, p.geometry);
        }
        if (p.layout != null) {
            Layout l = p.layout.getNow(null);
            if (l == null) return;
            install(p, l);
        }
        long now = level.getGameTime();
        if (now >= p.nextRefresh) {
            p.nextRefresh = now + REFRESH;
            refresh(level, p);
        }
        if (!p.heapStop && p.nextTodo < p.todo.size() && heapTight()) stopForHeap(p);
        p.ruins.expire(now);
        harvest(level, p, shared);
        if (!p.heapStop && !p.capped) submit(level, p, shared);
        far(level, p, shared);
        frontLods(level, p, now);
        p.ahead.tick(level, p.geometry, s.detonateTime(), false, p.plans::get, now, clock);
        p.far.tick(level, p.geometry, s.detonateTime(), false, p.plans, p.turns, p.nextFar, now, clock);
        if (!p.announced && p.nextTodo >= p.todo.size() && p.submitted.isEmpty() && p.farSubmitted() && p.farRunning.isEmpty()) {
            p.announced = true;
            // line for tests/recording: strike ruins prebuilt (later-loaded chunks still picked up)
            Runtime rt = Runtime.getRuntime();
            Incoming.LOG.info("Ruins for strike #{} ready: plans for loaded chunks {} (chunks loaded during flight {}), from disk {} (heavy zone {} chunks), not from disk {} "
                            + "(unread {}{}; {} s to detonation), plans {} MB, snapshots {} MB, background threads {} busy {} %, heap {} of {} MB",
                    p.strike, p.nearPlans, p.everInMemory.size(), p.farPlans, p.order.length, p.farSkipped, p.unreadable.size(), why(p.unreadWhy),
                    Math.max(0, p.detonateTime - now) / 20,
                    p.plans.bytes() >> 20, p.ruins.shotBytes() >> 20, RuinWorkers.summary(), Math.round(RuinWorkers.utilisation() * 100),
                    (rt.totalMemory() - rt.freeMemory()) >> 20, rt.maxMemory() >> 20);
        }
    }

    /** Reasons descending by chunk count: “: not on disk 1200, not fully generated on disk 30”; empty if none. */
    private static String why(Object2IntOpenHashMap<String> counts) {
        StringBuilder out = new StringBuilder();
        counts.object2IntEntrySet().stream().sorted((x, y) -> Integer.compare(y.getIntValue(), x.getIntValue()))
                .forEach(e -> out.append(out.isEmpty() ? ": " : ", ").append(e.getKey()).append(' ').append(e.getIntValue()));
        return out.toString();
    }

    /** In-memory chunks within ruin radius absent from preparation queue: enqueue nearest first. */
    private static void refresh(ServerLevel level, Prep p) {
        Detonation d = p.geometry;
        double radius = d.ruinRadius();
        LongArrayList fresh = new LongArrayList();
        for (ChunkHolder holder : level.getChunkSource().chunkMap.getChunks()) {
            ChunkPos c = holder.getPos();
            if (p.considered.contains(c.toLong()) || horizontal(c, d) > radius || NuclearTickets.inMemory(level, c.toLong()) == null) continue;
            p.considered.add(c.toLong());
            p.everInMemory.add(c.toLong());
            // past the heavy zone only chunks in memory get plans: this one is expected again
            if (p.zoneRadius >= 0 && horizontal(c, d) > p.zoneRadius) p.ruins.planAgain(c.toLong());
            fresh.add(c.toLong());
        }
        if (fresh.isEmpty()) return;
        // remaining/new chunks by distance (compute key once)
        LongArrayList rest = new LongArrayList(p.todo.subList(p.nextTodo, p.todo.size()));
        rest.addAll(fresh);
        long[] keyed = new long[rest.size()];
        for (int i = 0; i < keyed.length; i++) keyed[i] = (long) (horizontal(new ChunkPos(rest.getLong(i)), d) * 16) << 24 | i;
        java.util.Arrays.sort(keyed);
        p.todo.clear();
        for (long k : keyed) p.todo.add(rest.getLong((int) (k & 0xFFFFFF)));
        p.nextTodo = 0;
    }

    /** Slant range from burst to nearest chunk point at ground level (like ruin queue). */
    private static double nearest(ChunkPos p, Detonation d) {
        double h = horizontal(p, d), dy = d.burst().y - d.groundY();
        return Math.sqrt(h * h + dy * dy);
    }

    /** Complete ready background plans from live chunk, one per work unit. */
    private void harvest(ServerLevel level, Prep p, WorkClock shared) {
        for (int i = 0; i < p.submitted.size() && clock.canStart() && shared.canStart(); ) {
            long c = p.submitted.getLong(i);
            if (!p.ruins.done(c)) {
                if (p.ruins.running(c)) {
                    i++;
                    continue;
                }
                // task removed: chunk unloaded, or its plan hung
                p.submitted.removeLong(i);
                if (p.ruins.failed(c)) p.unplanned(c);
                continue;
            }
            p.submitted.removeLong(i);
            // chunk below full loading (view edge): plan valid, replacement checks against chunk
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(c), ChunkPos.getZ(c));
            long c0 = shared.begin();
            try {
                RuinPlan plan = chunk != null ? p.ruins.collect(level, chunk) : p.ruins.collect(new ChunkPos(c));
                if (plan != null) {
                    keep(level, p, c, plan);
                    p.nearPlans++;
                } else if (p.ruins.running(c)) {
                    p.submitted.add(c); // chunk reloaded: rebuild plan
                } else {
                    p.unplanned(c);
                }
            } catch (RuntimeException e) {
                Incoming.LOG.error("Pre-built ruins: plan for chunk {} failed with an exception; its ruins will be built on the spot", new ChunkPos(c), e);
                if (!p.settled(c)) p.unplanned(c);
            } finally {
                clock.record(shared.end(c0));
            }
        }
    }

    /** Add ready plan to prebuilt ruins; halt further building beyond capacity. */
    private static void keep(ServerLevel level, Prep p, long c, RuinPlan plan) {
        p.plans.put(c, plan);
        if (p.plans.bytes() + RuinWorkers.bufferBytes(level.getHeight()) > PLANS_CAP && !p.capped && p.detonation < 0) {
            p.capped = true;
            p.awaitNothing();
            Incoming.LOG.warn("Ruins for strike #{}: finished plans take {} MB — no more ruins are pre-built (plans {}, heavy zone chunks {})",
                    p.strike, p.plans.bytes() >> 20, p.plans.size(), p.order.length);
        }
    }

    /**
     * Phase 2: heavy zone outside memory. Read chunks in wave-arrival order (each 5×5 window
     * {@link #READS} reads ahead); disk snapshot enters detonation ruins, background threads plan by same
     * rules as in-memory chunks ({@link RuinContext#submitDisk}). Continues after detonation
     * while somebody has a far picture. No world loads; memory under {@link #PLANS_CAP} including plans.
     */
    private void far(ServerLevel level, Prep p, WorkClock shared) {
        if (p.heapStop || !IncomingConfig.SERVER.nukeBlockDamage.get()) return;
        if (p.format == null) {
            p.format = DiskShots.Format.of(level);
            // no preplans beyond heavy-zone edge: neighbor snapshots do not await them
            for (long k : p.edge) if (!p.considered.contains(k)) p.ruins.markNoPlan(k);
        }
        // disk results: snapshots into ruins (states into property table), one work unit per chunk
        for (DiskShots.Read r; may(p, shared) && (r = p.reads.poll()) != null; ) {
            long c = r.pos().toLong();
            p.reading.remove(c);
            boolean outdated = p.outdated.remove(c);
            long c0 = shared.begin();
            try {
                if (r.skip() != null) {
                    if (!outdated) p.unread(c, r.skip().split(":", 2)[0]);
                } else if (p.ruins.wanted(c)) {
                    p.ruins.putDisk(level, r);
                    p.diskShots++;
                }
            } catch (RuntimeException e) {
                p.unread(c, "snapshot failed");
                Incoming.LOG.error("Pre-built ruins: snapshot of chunk {} from disk failed", r.pos(), e);
            } finally {
                spent(shared.end(c0));
            }
        }
        // ready plans
        for (int i = 0; i < p.farRunning.size() && may(p, shared); ) {
            long c = p.farRunning.getLong(i);
            if (p.ruins.running(c) && !p.ruins.done(c)) {
                i++;
                continue;
            }
            p.farRunning.removeLong(i);
            if (!p.ruins.done(c)) {
                // collected elsewhere (ruin queue) or task abandoned
                if (p.ruins.failed(c)) p.unplanned(c);
                continue;
            }
            long c0 = shared.begin();
            try {
                RuinPlan plan = p.ruins.collect(new ChunkPos(c));
                if (plan != null) {
                    keep(level, p, c, plan);
                    p.farPlans++;
                    p.lods.offer(c);
                } else {
                    p.unplanned(c);
                }
            } catch (RuntimeException e) {
                Incoming.LOG.error("Pre-built ruins: plan for chunk {} from disk failed with an exception; its ruins will be built on the spot", new ChunkPos(c), e);
                if (!p.settled(c)) p.unplanned(c);
            } finally {
                spent(shared.end(c0));
            }
        }
        // nobody has a far picture now: the world plans for itself
        if (p.capped || p.detonation >= 0 && !DhUpdates.enabled(level)) return;
        // window read-ahead in wave order; what the plans' cursor has passed needs no reading
        p.nextRead = Math.max(p.nextRead, p.nextFar);
        boolean full = p.detonation >= 0 && landedBytes() > landedCap;
        for (int looks = clock.canStart() && shared.canStart() ? LOOKS : READS; !full && looks > 0 && p.nextRead < p.turns.length && p.reading.size() < READS && memory(level) + READ_BYTES <= PLANS_CAP; looks--) {
            // a window that will be skipped is not read: nobody would take its snapshots
            long c = p.turns[p.nextRead];
            if (!p.settled(c) && window(level, p, c) && !read(level, p, false)) break;
            p.nextRead++;
        }
        // plans in wave order: a ready window goes to background threads, a pending one stops the cursor. Chunks given up
        // by the near preparation go when the wave's order comes to them; the order does not wait for their reads
        int waiting = 0;
        for (var it = p.left.iterator(); it.hasNext() && waiting < LEFT_WINDOWS && !p.capped && may(p, shared); ) {
            long c = it.nextLong();
            // by the eye it has no place of its own: where a player has just been it goes first
            if (p.turns == p.order && p.nextFar < p.order.length && p.distance(c) > p.distance(p.order[p.nextFar])) break;
            Step step = plan(level, p, c, true, waiting == 0, shared);
            if (step == Step.BUSY) return;
            if (step == Step.READING) {
                waiting++;
                continue;
            }
            it.remove();
            p.passed(c);
        }
        while (p.nextFar < p.turns.length && !p.capped && may(p, shared)) {
            long c = p.turns[p.nextFar];
            // the read-ahead has passed this window, but a snapshot is gone: the chunk was in memory then and has left it since, or
            // the property table was reset. Nothing else would read it, and the cursor would wait for good, its read-ahead
            // holding the memory cap; so this one window ignores the cap
            boolean passed = p.nextFar < p.nextRead;
            if (plan(level, p, c, passed, passed, shared) != Step.PASSED) break;
            p.nextFar++;
            p.passed(c);
        }
    }

    /** What the plans of all bursts that have come take: they share {@link #landedCap}. */
    private long landedBytes() {
        long bytes = 0;
        for (Prep p : preps) if (p.detonation >= 0) bytes += p.plans.bytes();
        return bytes;
    }

    /** With little memory left a used plan is not kept at all. */
    private long room(Prep p) {
        return p.heapStop ? 0 : landedCap;
    }

    /** Lets plans go that have done their work: the wave has been there and the far pictures have been given the ruins. The settlement plans these chunks again when it comes to them. */
    private void giveBack(ServerLevel level, Prep p, WorkClock shared) {
        long c0 = shared.begin();
        for (int looks = Math.min(TALLY_SLICE, p.turns.length); looks > 0 && landedBytes() > room(p); looks--) {
            long c = p.turns[p.nextBack];
            p.nextBack = (p.nextBack + 1) % p.turns.length;
            RuinPlan plan = p.plans.get(c);
            if (plan == null || plan == RuinPlan.EMPTY || ScarQueue.due(p.landed, new ChunkPos(c)) >= now || FarLods.waits(level, c) || FarLods.inWorld(level, c)) continue;
            p.plans.remove(c);
            p.gaveBack.put(c, plan.lowered());
        }
        spent(shared.end(c0));
    }

    /** What became of a zone chunk's turn: done with it, its window is being read, or the threads take no more now. */
    private enum Step { PASSED, READING, BUSY }

    /**
     * A zone chunk's turn: its plan goes to background threads once its window is there.
     *
     * @param reads whether what the window lacks is read here (else the read-ahead does it)
     * @param must  those reads ignore the read and memory limits
     */
    private Step plan(ServerLevel level, Prep p, long c, boolean reads, boolean must, WorkClock shared) {
        // also a turn that only passes counts: over land never made tens of thousands follow one another, seconds in one tick
        long c0 = shared.begin();
        try {
            return turn(level, p, c, reads, must);
        } finally {
            spent(shared.end(c0));
        }
    }

    private Step turn(ServerLevel level, Prep p, long c, boolean reads, boolean must) {
        // ready, building, or in-memory chunk with neighbors, preplanned by near preparation
        if (p.ruins.failed(c)) {
            // given back meanwhile ({@link Prep#toDisk}, {@link Prep#arrived}); still built on the spot
            p.unplanned(c);
            return Step.PASSED;
        }
        if (p.settled(c) || readyChunk(level, c) != null) return Step.PASSED;
        if (!window(level, p, c)) {
            // cannot read entire window: chunk ruins after wave
            p.unplanned(c);
            return Step.PASSED;
        }
        if (!missing.isEmpty()) {
            p.await(c);
            if (reads) read(level, p, must);
            return Step.READING;
        }
        // after detonation half the pool is kept for the ruin queue while ruins a player sees wait: their chunks before distant rings
        if (!RuinWorkers.admit(RuinWorkers.Priority.FAR) || p.detonation >= 0 && NuclearWorld.get(level).scars().seenWaiting() && RuinWorkers.inFlight() >= RuinWorkers.capacity() / 2) {
            p.await(c);
            return Step.BUSY;
        }
        if (p.detonation >= 0 && landedBytes() > landedCap) {
            p.await(c);
            return Step.BUSY;
        }
        // bursts without a flight may be many at once, over one place too: they share the room, and wait till another's plans are used
        if (preps.stream().mapToLong(o -> o.plans.bytes()).sum() + RuinWorkers.bufferBytes(level.getHeight()) > PLANS_CAP && preps.size() > 1) {
            p.await(c);
            return Step.BUSY;
        }
        try {
            if (!p.ruins.submitDisk(level, new ChunkPos(c))) {
                p.await(c);
                return Step.BUSY;
            }
            p.farRunning.add(c);
        } catch (RuntimeException e) {
            Incoming.LOG.error("Pre-built ruins: snapshots of chunk {} from disk failed with an exception; its ruins will be built on the spot", new ChunkPos(c), e);
            p.unplanned(c);
        }
        return Step.PASSED;
    }

    /** Looks through a chunk's window: false if it cannot be whole, else {@link #missing} has the chunks without a snapshot. */
    private boolean window(ServerLevel level, Prep p, long c) {
        missing.clear();
        for (int dx = -RuinPlanner.REACH; dx <= RuinPlanner.REACH; dx++) {
            for (int dz = -RuinPlanner.REACH; dz <= RuinPlanner.REACH; dz++) {
                long k = ChunkPos.asLong(ChunkPos.getX(c) + dx, ChunkPos.getZ(c) + dz);
                if (p.ruins.shotAvailable(level, k)) continue;
                if (p.unreadable.containsKey(k)) return false;
                missing.add(k);
            }
        }
        return true;
    }

    /** Starts disk reads of {@link #missing}, within the limits unless {@code must}; whether all are started. */
    private boolean read(ServerLevel level, Prep p, boolean must) {
        for (int i = 0; i < missing.size(); i++) {
            long k = missing.getLong(i);
            if (p.reading.contains(k)) continue;
            if (!must && (p.reading.size() >= READS || memory(level) + READ_BYTES > PLANS_CAP)) return false;
            p.reading.add(k);
            DiskShots.read(p.format, new ChunkPos(k), RuinWorkers.Priority.FAR).thenAccept(p.reads.expect());
        }
        return true;
    }

    /**
     * Wave-reached zone chunks into distant Distant Horizons LODs ({@link FarLods}): disk copy with ready-plan
     * ruins (awaits running plan). Loaded chunks receive ruins/LODs through own path.
     */
    private static void farLods(ServerLevel level, Prep p, Detonation d, long now) {
        for (; p.nextLod < p.order.length; p.nextLod++) {
            long c = p.order[p.nextLod];
            if (ScarQueue.due(d, new ChunkPos(c)) > now) break;
            FarLods.request(level, c, true);
        }
    }

    /**
     * Front zone LOD copies ({@link FrontLods}): built once all zone disk plans submitted/ready (or
     * halted at capacity), using prebuilt-ruin memory remaining after plans, snapshots, reads; after detonation
     * sent to DH for front arrival. Heap exhausted means no copies (LODs via {@link FarLods} after wave).
     */
    private static void frontLods(ServerLevel level, Prep p, long now) {
        if (p.ruins == null) return;
        if (p.heapStop) {
            p.lods.clear(level);
            return;
        }
        boolean plansDone = p.capped || p.farSubmitted() && p.farRunning.isEmpty();
        p.lods.tick(level, p.plans, Math.max(0, PLANS_CAP - memory(level) + p.lods.bytes()), plansDone, now);
    }

    /** Preparation front holds chunk LOD copy ({@link FrontLods#claim}): {@link FrontLods#NONE} if not. */
    int frontClaim(ServerLevel level, long chunk, boolean lights, long now) {
        for (Prep p : preps) {
            if (p.draining) continue;
            int claim = p.lods.claim(level, chunk, lights, now);
            if (claim != FrontLods.NONE) return claim;
        }
        return FrontLods.NONE;
    }

    /** The chunk went to players ruined, ahead of the wave ({@link FarAhead}) or after it ({@link FarLods}), and the world has not applied these ruins yet. */
    boolean shownRuined(long chunk, ScarQueue scars) {
        for (Prep p : preps) {
            if (p.draining || !p.far.sent(chunk) && !p.reached(chunk, now)) continue;
            if (p.detonation < 0 || !scars.ruined(p.detonation, chunk) && (p.gaveBack.containsKey(chunk) || scars.pendingPlan(p.detonation, chunk) || scars.queued(chunk))) return true;
        }
        return false;
    }

    /**
     * The saved chunk is no longer the one its plan was made for: it was in the world meanwhile, and something has changed it, as the crater does. Planned again from the disk.
     *
     * @return whether there is a plan to wait for
     */
    boolean stale(ServerLevel level, long chunk) {
        boolean again = false;
        for (Prep p : preps) {
            if (p.detonation < 0 || !p.plans.containsKey(chunk) || !p.renewed.add(chunk)) continue;
            p.plans.remove(chunk);
            again |= p.again(level, chunk);
        }
        return again;
    }

    /** Somebody asks for ruins whose plan was given back before the world has them: planned once more. Whether there is a plan to wait for. */
    boolean askedAgain(ServerLevel level, long chunk, ScarQueue scars) {
        boolean again = false;
        for (Prep p : preps) if (p.gaveBack.containsKey(chunk) && !p.plans.containsKey(chunk) && !scars.ruined(p.detonation, chunk)) again |= p.left.contains(chunk) || p.ruins.running(chunk) || p.again(level, chunk);
        return again;
    }

    /**
     * The far pictures have had ruins of this chunk, from a plan given back since, that bring it down at least as far as {@code plan}, and the saved world has not: a copy of it as saved, or with the lighter
     * ruins, would put its houses up again.
     */
    boolean shownBetter(long chunk, @Nullable RuinPlan plan, ScarQueue scars) {
        for (Prep p : preps) {
            if (!p.draining && p.gaveBack.containsKey(chunk) && !p.plans.containsKey(chunk) && (plan == null || p.gaveBack.get(chunk) > plan.lowered()) && !scars.ruined(p.detonation, chunk)) return true;
        }
        return false;
    }

    String tempDiag(long chunk, ScarQueue scars) {
        StringBuilder b = new StringBuilder();
        for (Prep p : preps) b.append(p.plans.containsKey(chunk) ? "plan " : "").append(p.gaveBack.containsKey(chunk) ? "gaveBack " : "").append(p.left.contains(chunk) ? "left " : "").append(p.ruins != null && p.ruins.awaited(chunk) ? "awaited " : "").append(scars.ruined(p.detonation, chunk) ? "ruined " : "").append("turns ").append(p.turns.length - p.nextFar).append(" left ").append(p.left.size()).append(" bytes ").append(landedBytes() >> 20);
        return b.toString();
    }

    /** Chunk loaded: front LOD copy unnecessary, world supplies ruins/LODs. */
    void loaded(long chunk) {
        for (Prep p : preps) {
            p.lods.loaded(chunk);
            p.arrived(chunk);
        }
    }

    /** Chunk saved with its blocks final: it can be read from disk. */
    void arrived(long chunk) {
        for (Prep p : preps) p.arrived(chunk);
    }

    /** For tests: strike {@code strike} preparation front LOD copies ({@link FrontLods#stats}); null without preparation. */
    @Nullable
    public long[] frontStats(int strike) {
        for (Prep p : preps) if (p.strike == strike) return p.lods.stats();
        return null;
    }

    /** Replace only the front send-budget clock of an existing preparation (tests). */
    public boolean useFrontClockForTest(int strike, java.util.function.LongSupplier time) {
        for (Prep p : preps) if (p.strike == strike) {
            p.lods.useSendClockForTest(time);
            return true;
        }
        return false;
    }

    /** Ready ruin plan for chunk reached by its detonation's wave, of several bursts' the one that brings it down the most: a lighter one would put its houses up again. Null if none. */
    @Nullable
    RuinPlan arrivedPlan(ServerLevel level, NuclearEvents events, long chunk, long now) {
        RuinPlan most = null;
        for (Prep p : preps) {
            if (p.detonation < 0 || p.draining) continue;
            RuinPlan plan = p.plans.get(chunk);
            if (plan == null || most != null && most != RuinPlan.EMPTY && most.lowered() >= plan.lowered()) continue;
            for (Detonation d : events.detonations()) {
                // a chunk claim protection denied to the detonation gets no ruins in its copy either (NuclearClaims)
                if (d.id() == p.detonation && ScarQueue.due(d, new ChunkPos(chunk)) <= now) {
                    if (!NuclearClaims.get(level).denied(d.id(), chunk)) most = plan;
                    else if (most == null) most = RuinPlan.EMPTY;
                }
            }
        }
        return most;
    }

    /** Every chunk of this burst's zone had its turn, and its plan is there or written; the memory ran out for none. */
    boolean zonePlanned(int detonation) {
        for (Prep p : preps) if (p.detonation == detonation) return !p.draining && !p.heapStop && !p.capped && p.gaveBack.isEmpty() && p.layout == null && p.farSubmitted() && p.farRunning.isEmpty();
        return planned.contains(detonation);
    }

    /** Whether the ruins of a chunk are there to be told of: planned, or written. Without a preparation only the chunk itself knows. */
    boolean hasRuins(int detonation, long chunk, ScarQueue scars) {
        for (Prep p : preps) if (p.detonation == detonation && !p.draining) return p.plans.containsKey(chunk) || scars.ruined(detonation, chunk);
        return true;
    }

    /** Bursts whose whole zone was planned and written. */
    private final it.unimi.dsi.fastutil.ints.IntOpenHashSet planned = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();

    /** A plan of the burst that has reached this chunk is still to come. */
    boolean expects(long chunk) {
        for (Prep p : preps) if (p.detonation >= 0 && p.expects(chunk)) return true;
        return false;
    }

    /** Chunks in order to background threads (snapshots per work unit), while detonation has task capacity. */
    private void submit(ServerLevel level, Prep p, WorkClock shared) {
        while (p.nextTodo < p.todo.size() && RuinWorkers.admit(RuinWorkers.Priority.NEAR) && clock.canStart() && shared.canStart()) {
            // Reserve estimated headroom for a whole new 5x5 snapshot window before capturing it.
            // Final result sizes remain measured estimates, not a total-heap guarantee.
            if (memory(level) + (long) (2 * RuinPlanner.REACH + 1) * (2 * RuinPlanner.REACH + 1) * READ_BYTES > PLANS_CAP) return;
            long c = p.todo.getLong(p.nextTodo++);
            if (p.plans.containsKey(c) || p.ruins.running(c)) continue;
            // chunk without loaded neighbors (loaded-world edge) gets no preplan: unreadable window
            LevelChunk chunk = readyChunk(level, c);
            if (chunk == null) {
                // neighbors not loaded (loaded-world edge): picked up again once loaded, from disk until then
                p.considered.remove(c);
                p.toDisk(c, NuclearWorld.get(level).scars());
                continue;
            }
            long c0 = shared.begin();
            try {
                if (p.ruins.submit(level, chunk)) p.submitted.add(c);
                else {
                    // as many plans running and uncollected as it takes: next tick, not again and again in this one
                    p.nextTodo--;
                    return;
                }
            } catch (RuntimeException e) {
                Incoming.LOG.error("Pre-built ruins: snapshots of chunk {} failed with an exception; its ruins will be built on the spot", new ChunkPos(c), e);
                p.unplanned(c);
            } finally {
                clock.record(shared.end(c0));
            }
        }
    }

    /** Ground heavy-zone radius, blocks (bisection on pressure monotonic with distance). */
    static double heavyRadius(Detonation d) {
        double lo = 0, hi = d.radiusMax();
        for (int i = 0; i < 40; i++) {
            double r = (lo + hi) / 2;
            if (d.psi(new Vec3(d.burst().x + r, d.groundY() + 1, d.burst().z)) >= PSI) lo = r;
            else hi = r;
        }
        return lo;
    }

    /** Heavy-zone layout: its chunks by distance and by turn, and those round it. */
    private record Layout(long[] order, long[] turns, long[] edge) {}

    private static void install(Prep p, Layout l) {
        p.layout = null;
        p.order = l.order;
        p.turns = l.turns;
        p.zoneRadius = heavyRadius(p.geometry) + 16;
        p.edge = l.edge;
    }

    /** Side of the squares the zone is gone through by where the eyes are, as a power of two, chunks: neighbours share the windows they are planned from. */
    private static final int TURN = 3;

    /**
     * The zone's chunks square by square, the nearest to an eye first. After a burst nobody saw coming the wave crosses the zone within seconds and a plan takes tens of milliseconds: from the
     * burst outward every plan would come behind the wave, so what there is time for is spent where it is seen. Nobody: the order of the wave.
     */
    static long[] turns(long[] order, List<ChunkPos> eyes) {
        if (eyes.isEmpty()) return order;
        long[] keyed = new long[order.length], turns = new long[order.length];
        for (int i = 0; i < order.length; i++) {
            int x = ChunkPos.getX(order[i]) >> TURN, z = ChunkPos.getZ(order[i]) >> TURN;
            double near = Double.MAX_VALUE;
            for (ChunkPos e : eyes) near = Math.min(near, Math.hypot((x + .5) * (1 << TURN) - e.x, (z + .5) * (1 << TURN) - e.z));
            // equal ones stay together: the square itself parts them
            keyed[i] = (long) (near * 16) << 40 | (long) ((x * 31 + z) & 0xFFFFF) << 20 | i;
        }
        java.util.Arrays.sort(keyed);
        for (int i = 0; i < keyed.length; i++) turns[i] = order[(int) (keyed[i] & 0xFFFFF)];
        return turns;
    }

    /** World-free background work. */
    private static Layout layout(Detonation d, List<ChunkPos> eyes) {
        double radius = heavyRadius(d) + 16;
        int cx = Mth.floor(d.burst().x) >> 4, cz = Mth.floor(d.burst().z) >> 4, r = Mth.ceil(radius / 16) + 1 + EDGE;
        LongArrayList in = new LongArrayList(), edge = new LongArrayList();
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                ChunkPos c = new ChunkPos(x, z);
                double at = horizontal(c, d);
                if (at <= radius) in.add(c.toLong());
                else if (at <= radius + EDGE * 16 * Mth.SQRT_OF_TWO) edge.add(c.toLong());
            }
        }
        // by distance: keys computed once (distance in sort comparator costs tens of ms for 15 thousand chunks)
        long[] order = in.toLongArray();
        long[] keyed = new long[order.length];
        for (int i = 0; i < order.length; i++) keyed[i] = (long) (horizontal(new ChunkPos(order[i]), d) * 16) << 20 | i;
        java.util.Arrays.sort(keyed);
        long[] byWave = new long[order.length];
        for (int i = 0; i < order.length; i++) byWave[i] = order[(int) (keyed[i] & 0xFFFFF)];
        return new Layout(byWave, turns(byWave, eyes), edge.toLongArray());
    }

    /** Horizontal epicenter distance to nearest chunk point. */
    static double horizontal(ChunkPos p, Detonation d) {
        double x = Math.max(p.getMinBlockX(), Math.min(d.burst().x, p.getMaxBlockX() + 1));
        double z = Math.max(p.getMinBlockZ(), Math.min(d.burst().z, p.getMaxBlockZ() + 1));
        return Math.hypot(x - d.burst().x, z - d.burst().z);
    }

    /**
     * Zone report counted in slices ({@link #TALLY_SLICE} chunks per tick): a 1 Mt zone holds half a million chunks, and
     * one full pass over it cost 100–170 ms in a single tick.
     */
    static final class Tally {
        int cursor, farCursor, done, passed, ready, late, none, unreadable;
        long lateSum, lateMax;
    }

    /** Chunks counted per tick by {@link Tally}, or looked through by {@link #giveBack}: well under a millisecond. */
    private static final int TALLY_SLICE = 4096;

    /** Advances the zone report by one slice; logs it when complete. */
    private static void tally(Prep p, ScarQueue scars, @Nullable Detonation d, long now) {
        Tally t = p.tally;
        if (t == null) return;
        int budget = TALLY_SLICE;
        for (; t.cursor < p.order.length && budget > 0; t.cursor++, budget--) {
            if (!scars.ruined(p.detonation, p.order[t.cursor])) continue;
            t.done++;
            p.gaveBack.remove(p.order[t.cursor]);
        }
        boolean far = d != null && p.loadedAtDetonation != null && p.ruins != null;
        if (far) {
            for (; t.farCursor < p.order.length && budget > 0; t.farCursor++, budget--) {
                long c = p.order[t.farCursor];
                if (p.loadedAtDetonation.contains(c)) continue;
                long wave = d.gameTime() + (long) Math.ceil(d.arrivalTicks(nearest(new ChunkPos(c), d)));
                if (wave > now) continue;
                t.passed++;
                long at = p.ruins.doneAt(c);
                if (at >= 0 && at <= wave) {
                    t.ready++;
                } else if (at >= 0) {
                    t.late++;
                    t.lateSum += at - wave;
                    t.lateMax = Math.max(t.lateMax, at - wave);
                } else if (p.unreadable.containsKey(c)) {
                    t.unreadable++;
                } else {
                    t.none++;
                }
            }
        }
        if (t.cursor < p.order.length || far && t.farCursor < p.order.length) return;
        p.tally = null;
        p.lastTally = t;
        report(p, t, far);
    }

    /** Test line: ruined heavy-zone chunks (in memory at detonation and loaded behind wave), distant rings. */
    private static void report(Prep p, Tally t, boolean far) {
        Incoming.LOG.info("Detonation #{}: zone behind the wave — {} of {} chunks done", p.detonation, t.done, p.order.length);
        if (!far) return;
        // distant rings: outside-memory chunks at detonation already wave-reached, whether plan ready at arrival
        Incoming.LOG.info("Detonation #{}: far rings: ready for the wave {} of {} (after the wave {}: avg {} ticks late, max {}; "
                        + "no plan yet {}, not from disk {}; wave still ahead for {})", p.detonation, t.ready, t.passed, t.late, t.late == 0 ? 0 : t.lateSum / t.late, t.lateMax,
                t.none, t.unreadable, p.farAtDetonation - t.passed);
    }

    /**
     * Live heap above {@link HeapWatch#LIMIT} in two consecutive samples ({@link HeapWatch}: old generation after
     * GC measuring live size): may contain some uncollected matter; one sample does not yet mean pressure.
     */
    private boolean heapTight() {
        HeapWatch watch = HeapWatch.get();
        long measured = watch.measured();
        if (measured != lastMeasured) {
            lastMeasured = measured;
            long live = watch.live();
            heapStrikes = HeapWatch.strikes(heapStrikes, live, watch.limit());
            if (NukeDiag.ON) Incoming.LOG.info("DIAG heap: {} after GC {} MB of {}, consecutive over the limit {}",
                    watch.available() ? "old generation" : "heap", live >> 20, Runtime.getRuntime().maxMemory() >> 20, heapStrikes);
        }
        return heapStrikes >= 2;
    }

    /**
     * For tests: wait until every zone layout building in the background ({@link #layout}) is done, at most
     * {@code millis}; whether all are. A GameTest that finishes the mod's background work at each tick waits here too.
     */
    boolean awaitLayoutsForTest(long millis) {
        long until = System.nanoTime() + millis * 1_000_000L;
        for (Prep p : preps) {
            CompletableFuture<Layout> layout = p.layout;
            if (layout == null) continue;
            try {
                layout.get(Math.max(0, until - System.nanoTime()), java.util.concurrent.TimeUnit.NANOSECONDS);
            } catch (java.util.concurrent.TimeoutException e) {
                return false;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            } catch (java.util.concurrent.ExecutionException e) {
                // the preparation reports and drops a failed layout on its next tick
            }
        }
        return true;
    }

    /** For tests: the preparation's work clock (a counting clock keeps its units per tick off the wall); null: real. */
    public void useClockForTest(@Nullable WorkClock test) {
        clock = test != null ? test : WorkClock.decaying(0.5);
    }

    /** For tests: stop all preparations as under memory pressure. */
    public void stopAllForHeap() {
        for (Prep p : preps) if (!p.heapStop && !p.draining) stopForHeap(p);
    }

    /** Memory tight: retain ready plans, other chunks planned on-site at wave (slower, avoids exhaustion). */
    private static void stopForHeap(Prep p) {
        Runtime rt = Runtime.getRuntime();
        Incoming.LOG.warn("Ruins for strike #{}: heap after GC {} of {} MB — no more ruins are pre-built (plans {}, heavy zone chunks {})",
                p.strike, HeapWatch.get().live() >> 20, rt.maxMemory() >> 20, p.plans.size(), p.order.length);
        p.heapStop = true;
        p.awaitNothing();
    }

    /** Chunk if it and radius-{@link RuinPlanner#REACH} neighbors ready (ruins read them). */
    @Nullable
    private static LevelChunk readyChunk(ServerLevel level, long c) {
        ChunkPos pos = new ChunkPos(c);
        return NuclearTickets.neighbourhoodLoaded(level, pos, RuinPlanner.REACH) ? level.getChunkSource().getChunkNow(pos.x, pos.z) : null;
    }

    // ---------------------------------------------------------------- detonation

    /**
     * Detonation: transfer ready ruins at same location/yield/scale (queue processes their chunks first).
     *
     * @return ready ruins; null if unprepared
     */
    @Nullable
    Handoff handOff(ServerLevel level, Detonation d, long now) {
        for (Prep p : preps) {
            if (!preparedFor(p, d)) continue;
            // the owner has forbidden ruins while it flew: what was built ahead goes
            if (!IncomingConfig.SERVER.nukeBlockDamage.get()) {
                p.draining = true;
                discardPreparation(p);
                continue;
            }
            // A late layout must not block the detonation tick. No plans exist until layout installation;
            // normal scar delivery and durable settlement cover this unprepared strike.
            if (p.layout != null) {
                try {
                    Layout ready = p.layout.getNow(null);
                    if (ready == null) {
                        p.draining = true;
                        discardPreparation(p);
                        continue;
                    }
                    install(p, ready);
                } catch (RuntimeException e) {
                    Incoming.LOG.error("Ruin preparation for strike #{} failed with an exception; dropped", p.strike, e);
                    failed.add(p.strike);
                    p.draining = true;
                    continue;
                }
            }
            long t0 = System.nanoTime();
            p.detonation = d.id();
            p.landed = d;
            // the plans had the whole room; the rest of the zone is planned as they go
            p.capped = false;
            p.handedOff = now;
            p.loadedAtDetonation = inMemory(level, p.geometry != null ? p.geometry : d);
            p.farAtDetonation = p.order.length - p.loadedAtDetonation.size();
            long t1 = System.nanoTime();
            Incoming.LOG.info("Detonation #{}: pre-built ruins — plans for loaded chunks {} (chunks loaded during flight {}), still building {}; from disk {} "
                            + "(zone chunks not loaded at detonation {}), still building {}, not from disk {}; background threads {}", d.id(), p.nearPlans, p.everInMemory.size(),
                    p.submitted.size(), p.farPlans,
                    p.farAtDetonation, p.farRunning.size(), p.farSkipped, RuinWorkers.summary());
            p.nextZoneReport = now + ZONE_REPORT;
            long t2 = System.nanoTime();
            p.lods.handOff(level, d);
            if (NukeDiag.ON) Incoming.LOG.info("DIAG hand-off #{}: far at detonation {} ms ({} chunks), log {} ms, LODs and order {} ms", d.id(),
                    (t1 - t0) / 100_000 / 10.0, p.order.length, (t2 - t1) / 100_000 / 10.0, (System.nanoTime() - t2) / 100_000 / 10.0);
            return p.handoff();
        }
        return null;
    }

    /** The zone's chunks in memory, by the rule that built its order ({@link #layout}). */
    private static LongOpenHashSet inMemory(ServerLevel level, Detonation d) {
        double radius = heavyRadius(d) + 16;
        LongOpenHashSet loaded = new LongOpenHashSet();
        for (ChunkHolder holder : level.getChunkSource().chunkMap.getChunks()) {
            ChunkPos c = holder.getPos();
            if (horizontal(c, d) <= radius && level.getChunkSource().getChunkNow(c.x, c.z) != null) loaded.add(c.toLong());
        }
        return loaded;
    }

    /**
     * A burst without a flight takes the way of one that had it, from the burst on: the ruins nobody holds are planned from disk, the nearest to an eye first ({@link #turns}), go to the far pictures ahead of it
     * where there is time, and with it or soon after where there is none. Without this they waited for {@link RuinSettle}: a city stood whole from afar for minutes.
     * Only for somebody's far picture, the world itself settles in any case.
     */
    @Nullable
    Handoff sudden(ServerLevel level, Detonation d, long now) {
        if (!IncomingConfig.SERVER.nukeBlockDamage.get() || !DhUpdates.enabled(level)) return null;
        Prep p = new Prep(ua.zentix.incoming.net.S2C.RuinAhead.sudden(d.id()), now, readBytes::addAndGet);
        p.geometry = d;
        p.ruins = new RuinContext(level, d);
        List<ChunkPos> eyes = level.players().stream().filter(DhUpdates::shows).map(ServerPlayer::chunkPosition).toList();
        p.layout = CompletableFuture.supplyAsync(() -> layout(d, eyes), Util.backgroundExecutor());
        p.detonation = d.id();
        p.landed = d;
        p.handedOff = now;
        p.loadedAtDetonation = inMemory(level, d);
        p.nextZoneReport = now + ZONE_REPORT;
        p.lods.handOff(level, d);
        preps.add(p);
        return p.handoff();
    }

    /** @param far what goes ahead of the wave to those who do not hold it, by plans {@code order} has from {@code from} on no more */
    record Handoff(Long2ObjectOpenHashMap<RuinPlan> plans, RuinContext ruins, AheadChunks ahead, FarAhead far, java.util.function.Supplier<long[]> order, java.util.function.IntSupplier from) {}

    /**
     * Prepared detonation geometry if detonation matches preparation, otherwise {@code fresh}. Detonation
     * takes its point, ground and visibility, so prebuilt ruins match later-loaded chunk ruins after preparation
     * forgotten (derived from detonation), even if weather changed since ({@link #MAX_LEAD} at most).
     */
    Detonation planned(Detonation fresh) {
        for (Prep p : preps) if (preparedFor(p, fresh)) return p.geometry;
        return fresh;
    }

    /** Preparation matches detonation: not handed off, same location, yield and scale. */
    private static boolean preparedFor(Prep p, Detonation d) {
        Detonation g = p.geometry;
        return p.detonation < 0 && !p.draining && g != null && g.yieldKt() == d.yieldKt() && g.surface() == d.surface() && g.scale() == d.scale()
                && g.burst().distanceTo(d.burst()) <= SAME_PLACE;
    }

    /** Chunks in zone behind wave (ruin summary). */
    private static java.util.function.LongPredicate zone(Prep p) {
        return new LongOpenHashSet(p.order)::contains;
    }

    /** Release unused asynchronous ownership; detached late reads cannot refill a cancelled preparation. */
    private static void discardPreparation(Prep p) {
        if (p.layout != null) {
            p.layout.cancel(false);
            p.layout = null;
        }
        p.reads.invalidate();
        p.reading.clear();
        p.outdated.clear();
        p.awaitNothing();
        p.plans.clear();
    }

    /** Cancellation, world unload, error: queues no longer need ready ruins handed to detonation. */
    public void clear(ServerLevel level, ScarQueue scars) {
        for (Prep p : preps) {
            discardPreparation(p);
            p.lods.clear(level);
            if (p.ruins != null && p.detonation < 0) p.ruins.cancelTasks();
            if (p.detonation >= 0 && !p.draining) scars.dropPrepared(p.detonation, zone(p));
        }
        preps.clear();
        planned.clear();
    }

    /** For tests: the room of plans after the burst, bytes; negative: as in the game. */
    public void landedCapForTest(long bytes) {
        landedCap = bytes < 0 ? LANDED_CAP : bytes;
    }

    /** For tests: whether a plan of the chunk is ready. */
    public boolean planReady(long chunk) {
        for (Prep p : preps) if (p.plans.containsKey(chunk)) return true;
        return false;
    }

    /** For tests: what the ready plans take. */
    public long planBytes() {
        return preps.stream().mapToLong(p -> p.plans.bytes()).sum();
    }
}
