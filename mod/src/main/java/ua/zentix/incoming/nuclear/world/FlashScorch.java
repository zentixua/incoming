package ua.zentix.incoming.nuclear.world;

import ua.zentix.base.api.WorkClock;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.claim.NuclearClaims;
import ua.zentix.incoming.compat.SableTerrain;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.flash.FlashChar;
import ua.zentix.incoming.nuclear.model.ThermalModel;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.util.Palettes;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;

/**
 * Ground effects at flash time (“cinema-level nuke” plan, step 3): everything thermal fluence does to the world is applied
 * during the pulse itself, not with the wave — burned turf and char, burned plants, melted snow, scorched biomes, face
 * char and fires ({@link RuinPlanner#flash}: flash layer is the ruin plan without dynamic pressure). The wave later
 * applies ruins as before (from the pre-flash world), changing beyond the layer only what it causes: stripped turf,
 * rubble, breaches, extinguished fire share ({@link RuinPlan#apply}).
 * <p>
 * One job per detonation (server thread, shared budget nuclear lane, after ruins reached by the wave, using their
 * remainder: front ruins matter more than distant flash layers, {@link NuclearWorld#tick}). First unit collects
 * in-memory chunks that ruins will reach ({@link ScarQueue#inRange}) and light will mark ({@link #reach}), player-visible
 * first (nearest player first), then others outward from epicenter; visible chunks near their deadline (the tick ruins
 * replace the chunk, {@link #deadline}) also go through the urgent pass ({@link #urgent}); then one unit per chunk for
 * snapshots (detonation
 * ruin cache: same snapshots as ruins) and background layer plan ({@link RuinWorkers}: visible priority for visible
 * chunks); one unit per ready layer writes it like ruins ({@link RuinPlan#applyFlash}: directly to sections, same-tick
 * section packets to players, Distant Horizons LODs). A chunk is applied no earlier than light at its ground point
 * nearest the ball reaches ignition threshold ({@link Detonation#flashTicks}): immediately near epicenter, near pulse
 * end at the edge (15 kt — 1.24 s, 1 Mt — 10 s). Layer fire does not tick before chunk ruins: neither grows nor goes out
 * until then ({@link RuinPlan#applyFlash}).
 * <p>
 * A layer only counts before its deadline: near ground zero the wave follows the flash within ticks (15 kt ground burst at
 * 500 m: ignition tick 1.5, wave tick 10.7; airburst at 592 m: 1.3 and 24.6 at ground zero), at the viewer it takes
 * seconds. Ordered by player distance, ground-zero chunks seen from 1.5 km waited behind the whole view and their fire came
 * with the ruins, on the wave (15 kt scenario: 238 of 859 chunks “after the wave”, layer done in 197 ticks of a 25-tick pulse).
 * <p>
 * Order alone did not fix it: the layer ran last in the nuclear lane, on what pulse, front, ruins and craters left, and
 * their heavy units (crater column 3–5 ms, ruin swaps) kept the lane's estimate above the remainder (DIAG, 15 kt at 1.5 km,
 * wave 0.35: first layer unit on tick 104, written layers a median 122 ticks after ignition; full host pack, ruins ending
 * every tick on the budget: tick 362, 904 of 915 chunks late, no fire lit). So player-visible chunks whose deadline is
 * within {@link #URGENT_TICKS} run right after the ruins players see due this tick and before craters and unseen ruins
 * ({@link #workUrgent}, earliest deadline first); the rest, unseen chunks included, still use what ruins leave
 * ({@link #work}): a unit due now comes before a later deadline, and an unseen layer's timing shows to no one, while
 * unseen front ruins lagged 5 ticks behind it (GameTest {@code ruinsPreparedDuringFlightFallWithFront}). Layer units have their own clock estimate
 * ({@link #KIND}): a 0.2 ms layer unit is not refused for a crater column's.
 * <p>
 * No layer for: chunks the wave reached before the layer (at epicenter; their ruins apply everything at once as before);
 * chunks near Sable craft without in-memory neighbors (Sable reads neighbors at every position — writing would load
 * them; ruins wait for neighbors themselves); new chunks while detonation snapshots and layers exceed
 * {@link NuclearPrep#PLANS_CAP} or heap is tight ({@link HeapWatch}). Chunks loaded after detonation get everything with
 * ruins. Job is non-persistent: pulse lasts seconds; the chunk remembers that the layer lit fire ({@link #mark}).
 */
public final class FlashScorch {
    /**
     * Deadline horizon of the urgent pass, ticks ({@link #workUrgent}): snapshot, background build and write must fit before the
     * deadline. Builds are ready the next tick (DIAG: median 1, p90 1–4, max 7 ticks after submit); 20 ticks keep margin
     * under load (est.).
     */
    static final int URGENT_TICKS = 20;
    /** Unit kind in the nuclear lane clock ({@link WorkClock#canStart(int)}): one chunk's snapshot or write, 0.1–0.5 ms. */
    static final int KIND = 1;
    /**
     * Unit kind of the one-off collection ({@link #list}: every chunk holder in memory, light per chunk), milliseconds: its
     * cost is not a chunk unit's, and as the same kind it refused the 0.2 ms units after it (review of #663).
     */
    static final int COLLECT = 2;

    final Detonation d;
    /** Chunks specified by a check (null — in-memory chunks within scorch radius). */
    @Nullable
    private final long[] only;
    @Nullable
    private final ColumnScar.Budget fixedBudget;
    /** Chunks in order (player-visible first) and each application time (game time); null — not collected yet. */
    @Nullable
    private long[] order;
    private long[] due;
    /** Per chunk in {@link #order}: last tick its layer still precedes its ruins ({@link #deadline}). */
    private long[] ends;
    /** Per chunk in {@link #order}: handled by a submit unit (submitted, late, gone, waiting, skipped). */
    private boolean[] started;
    /** Indices into {@link #order} of player-visible chunks by deadline, earliest first; {@link #nextUrgent} — first not yet past the urgent pass. */
    private int[] byDeadline;
    private int nextUrgent;
    private boolean[] seen;
    private int next, seenCount;
    /** Layers submitted to background: chunk index in {@link #order} → task. In submission order. */
    private final Map<Integer, Build> building = new LinkedHashMap<>();
    private int applied, stale, late, gone, waiting, skipped, failures, blocks, fires, kept;
    /** Late chunks (“after the wave”): nearest and farthest ground range from epicenter, blocks. */
    private double lateNear = Double.MAX_VALUE, lateFar;
    /** Chunks (indexes in {@link #order}) waiting for disk reads of their window; chunks that waited. */
    private final it.unimi.dsi.fastutil.ints.IntArrayList reading = new it.unimi.dsi.fastutil.ints.IntArrayList();
    private int read;
    /** {@link #start} results. */
    private static final int BUSY = 0, READING = 1, DONE = 2;
    private long nanos, lastApplied = -1;
    private final HeapWatch.Tracker heap = new HeapWatch.Tracker();

    /** Background layer: task and work start time (game time; −1 — still waiting in pool queue). */
    private static final class Build {
        final Future<RuinPlan> task;
        long since = -1;

        Build(Future<RuinPlan> task) {
            this.task = task;
        }
    }

    FlashScorch(Detonation d) {
        this(d, null, null);
    }

    private FlashScorch(Detonation d, @Nullable long[] only, @Nullable ColumnScar.Budget budget) {
        this.d = d;
        this.only = only;
        this.fixedBudget = budget;
    }

    /** For checks: flash layer only for these chunks (fully in memory), with its own fire counter (null: the detonation's, as in play). */
    public static FlashScorch forTest(Detonation d, long[] chunks, @Nullable ColumnScar.Budget budget) {
        return new FlashScorch(d, chunks.clone(), budget);
    }

    public Detonation detonation() {
        return d;
    }

    /** Chunks with layer applied (checks). */
    public int appliedChunks() {
        return applied;
    }

    /** Chunks without layer: near Sable craft whose neighbors are not in memory (checks). */
    public int waitingChunks() {
        return waiting;
    }

    // ---------------------------------------------------------------- chunk mark

    /** Detonation {@code id}'s flash layer lit fire in the chunk (server thread; saved with chunk). */
    static void mark(LevelChunk chunk, int id) {
        chunk.setData(ModAttachments.FLASH_LAYER, id);
        chunk.setUnsaved(true);
    }

    /** Chunk has detonation {@code id}'s flash layer with fire, but no ruins yet. */
    public static boolean marked(LevelChunk chunk, int id) {
        return marks(chunk.getExistingData(ModAttachments.FLASH_LAYER).orElse(0), id);
    }

    /** {@code marker} (from chunk or disk data) belongs to detonation {@code id}'s layer. */
    static boolean marks(int marker, int id) {
        return id > 0 && marker == id;
    }

    /** Detonation {@code id}'s ruins applied: remove its layer mark (and older marks). */
    static void unmark(LevelChunk chunk, int id) {
        int was = chunk.getExistingData(ModAttachments.FLASH_LAYER).orElse(0);
        if (was == 0 || was > id) return;
        chunk.removeData(ModAttachments.FLASH_LAYER);
        chunk.setUnsaved(true);
    }

    /**
     * Chunk loaded with layer mark but no ruins will follow — detonation forgotten ({@link NuclearEvents}, neither active
     * nor past, nor cleared after its wave reached the chunk) — true: layer fire needs ticks ({@link #burnOut}, during
     * world tick: ticks cannot yet be scheduled on load). If already ruined, remove mark here too.
     */
    static boolean forgotten(LevelChunk chunk, NuclearEvents events) {
        int id = chunk.getExistingData(ModAttachments.FLASH_LAYER).orElse(0);
        if (id == 0) return false;
        if (chunk.getExistingData(ModAttachments.CHUNK_SCAR).orElse(0) >= id) {
            unmark(chunk, id);
            return false;
        }
        return events.detonations().stream().noneMatch(e -> e.id() == id) && events.past().stream().noneMatch(e -> e.id() == id)
                && events.cleared().stream().noneMatch(c -> c.detonation().id() == id && ScarQueue.reached(chunk.getPos(), c));
    }

    /**
     * The detonation whose layer is in the chunk will not produce ruins: schedule fire ticks as for placement
     * ({@code FireBlock.onPlace}: 30–39 ticks), remove mark (server thread, chunk fully in memory).
     */
    static void burnOut(ServerLevel level, LevelChunk chunk) {
        LevelChunkSection[] sections = chunk.getSections();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        ChunkPos pos = chunk.getPos();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection s = sections[i];
            if (s.hasOnlyAir() || !Palettes.contains(s.getStates(), st -> st.getBlock() instanceof BaseFireBlock)) continue;
            int y0 = chunk.getSectionYFromSectionIndex(i) << 4;
            for (int k = 0; k < 4096; k++) {
                BlockState st = s.getBlockState(k & 15, k >> 8, (k >> 4) & 15);
                if (!(st.getBlock() instanceof BaseFireBlock)) continue;
                m.set(pos.getMinBlockX() + (k & 15), y0 + (k >> 8), pos.getMinBlockZ() + ((k >> 4) & 15));
                level.scheduleTick(m.immutable(), st.getBlock(), 30 + (int) (RuinPlanner.hash(m.getX(), m.getY(), m.getZ(), 31) * 10));
            }
        }
        chunk.removeData(ModAttachments.FLASH_LAYER);
        chunk.setUnsaved(true);
    }

    /**
     * For checks: marked chunk reloaded ({@link #forgotten}), detonation forgotten: schedule fire ticks immediately
     * ({@link #burnOut}). false — detonation still known or no mark.
     */
    public static boolean burnOutForTest(ServerLevel level, LevelChunk chunk) {
        if (!forgotten(chunk, NuclearEvents.get(level))) return false;
        burnOut(level, chunk);
        return true;
    }

    // ---------------------------------------------------------------- work

    /**
     * Light scorch reach, horizontal blocks from epicenter: ground scorch ({@link RuinPlanner#scorchReach}), fires (ignition
     * threshold, no slope gain: {@link ThermalModel#ignite}), face char (light at ball height); capped at ruin radius — no wave
     * ruins beyond it.
     */
    static double reach(Detonation d) {
        double lo = 0, hi = d.ruinRadius();
        for (int i = 0; i < 40; i++) {
            double r = (lo + hi) / 2;
            Vec3 ground = new Vec3(d.burst().x + r, d.groundY() + 1, d.burst().z), high = new Vec3(d.burst().x + r, d.burst().y, d.burst().z);
            if (d.fluence(ground) >= ThermalModel.ignite(d.yieldKt()) || FlashChar.possible(d.fluence(high), FlashChar.CHARS) || FlashChar.possible(d.fluence(high), FlashChar.SOOTS)) lo = r;
            else hi = r;
        }
        // 5 % margin: ground above the burst's ground sits nearer the ball (a 100-block hill: +1–2 % light at the ignition edge)
        return Math.max(Math.min(d.ruinRadius(), lo * 1.05), RuinPlanner.scorchReach(d));
    }

    /**
     * Work fitting within budget (server thread). Order: collect chunks, write ready layers whose time has come, start chunks
     * whose window neighbours finished reading from disk, then submit next layers to background. Log a chunk's failure and
     * continue others.
     *
     * @return true — layer applied to all chunks (or no longer needed)
     */
    public boolean work(ServerLevel level, long now, WorkClock clock) {
        if (order == null && !collect(level, clock)) return false;
        RuinContext ctx = NuclearWorld.get(level).ruins(level, d, now);
        ScarQueue scars = NuclearWorld.get(level).scars();
        ColumnScar.Budget budget = fixedBudget != null ? fixedBudget : scars.budget(level, d);
        if (!write(level, ctx, scars, budget, now, clock, Long.MAX_VALUE, false)) return false;
        if (!retryReading(level, ctx, now, clock, Long.MAX_VALUE, false)) return false;
        while (next < order.length) {
            if (started[next]) {
                next++;
                continue;
            }
            if (start(level, ctx, next, clock) == BUSY) return false;
            next++;
        }
        if (!building.isEmpty() || !reading.isEmpty()) return false;
        Incoming.LOG.info("Nuclear detonation #{}: flash scorch — {} of {} chunks ({} seen by players) in {} ticks (pulse {} ticks), {} ms on the server thread; "
                        + "{} blocks, {} fires lit; {} stale, {} after the wave{}, {} unloaded, {} at aircraft without neighbours, {} over the memory limit, "
                        + "{} kept by claim protection, {} read window neighbours from disk first{}",
                d.id(), applied, order.length, seenCount, lastApplied < 0 ? 0 : lastApplied - d.gameTime(),
                String.format(java.util.Locale.ROOT, "%.1f", d.pulseTicks()), nanos / 1_000_000, blocks, fires, stale, late,
                late > 0 ? String.format(java.util.Locale.ROOT, " (%.0f–%.0f blocks from ground zero)", lateNear, lateFar) : "", gone, waiting, skipped, kept, read,
                failures > 0 ? ", " + failures + " failed" : "");
        return true;
    }

    /**
     * Urgent pass in the nuclear lane, after seen ruins due this tick and before craters and unseen ruins (server thread):
     * player-visible chunks whose deadline is within {@link #URGENT_TICKS} — first unit (collection), writes whose light has
     * come, chunks whose window finished reading, submissions — earliest deadline first. Everything else waits for
     * {@link #work}, after ruins.
     */
    public void workUrgent(ServerLevel level, long now, WorkClock clock) {
        if (order == null && !collect(level, clock)) return;
        RuinContext ctx = NuclearWorld.get(level).ruins(level, d, now);
        ScarQueue scars = NuclearWorld.get(level).scars();
        ColumnScar.Budget budget = fixedBudget != null ? fixedBudget : scars.budget(level, d);
        if (!write(level, ctx, scars, budget, now, clock, now + URGENT_TICKS, true)) return;
        if (!retryReading(level, ctx, now, clock, now + URGENT_TICKS, true)) return;
        while (nextUrgent < byDeadline.length && ends[byDeadline[nextUrgent]] <= now + URGENT_TICKS) {
            int k = byDeadline[nextUrgent];
            if (!started[k] && start(level, ctx, k, clock) == BUSY) return;
            nextUrgent++;
        }
    }

    /** First unit: collect chunks ({@link #list}). false — no room this tick. */
    private boolean collect(ServerLevel level, WorkClock clock) {
        if (!clock.canStart(COLLECT)) return false;
        long t0 = clock.begin();
        list(level);
        nanos += clock.end(t0, COLLECT);
        return true;
    }

    /** Lane admission for a unit of chunk {@code k}: visible chunks get the visible extension ({@link ScarQueue#SEEN_BUSY_NANOS}). */
    private boolean admits(WorkClock clock, int k) {
        return seen[k] ? clock.canStartVisible(KIND, ScarQueue.SEEN_BUSY_NANOS) : clock.canStart(KIND);
    }

    /**
     * Write ready layers whose light has come and whose deadline is no later than {@code until} (player-visible ones only
     * when {@code seenOnly}); abandon stuck ones. The urgent pass ({@code seenOnly}) writes earliest deadline first: layers the
     * regular pass submitted nearest player first otherwise kept that order once urgent, and a 4 ms remainder spent on 19
     * later deadlines left the one due now to its ruins (review of #663). The regular pass writes in submission order.
     * false — lane refused a unit this tick.
     */
    private boolean write(ServerLevel level, RuinContext ctx, ScarQueue scars, ColumnScar.Budget budget, long now, WorkClock clock, long until, boolean seenOnly) {
        it.unimi.dsi.fastutil.ints.IntArrayList ready = new it.unimi.dsi.fastutil.ints.IntArrayList();
        for (Iterator<Map.Entry<Integer, Build>> it = building.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Build> e = it.next();
            int k = e.getKey();
            Build b = e.getValue();
            if (!b.task.isDone()) {
                if (abandoned(b, k, now)) it.remove();
                continue;
            }
            if (due[k] > now || ends[k] > until || seenOnly && !seen[k]) continue;
            ready.add(k);
        }
        if (seenOnly) ready.sort((it.unimi.dsi.fastutil.ints.IntComparator) (x, y) -> Long.compare(ends[x], ends[y]));
        for (int i = 0; i < ready.size(); i++) {
            int k = ready.getInt(i);
            if (!admits(clock, k)) return false;
            Build b = building.remove(k);
            long t0 = clock.begin();
            try {
                place(level, ctx, scars, k, b.task, budget, now);
            } catch (RuntimeException ex) {
                failed(k, ex);
            } finally {
                nanos += clock.end(t0, KIND);
            }
        }
        return true;
    }

    /**
     * Chunks whose window neighbours were reading from disk ({@link #reading}) with deadline no later than {@code until}
     * (player-visible only when {@code seenOnly}): those now complete start, in their order. false — lane refused.
     */
    private boolean retryReading(ServerLevel level, RuinContext ctx, long now, WorkClock clock, long until, boolean seenOnly) {
        for (int i = 0; i < reading.size(); ) {
            int k = reading.getInt(i);
            if (ends[k] > until || seenOnly && !seen[k]) {
                i++;
                continue;
            }
            int r = start(level, ctx, k, clock);
            if (r == BUSY) return false;
            if (r == DONE) reading.removeInt(i);
            else i++;
        }
        return true;
    }

    /**
     * Start chunk {@code k}'s layer (server thread): {@link #BUSY} — no budget or pool room now, retry; {@link #READING}
     * — window neighbors outside memory still reading from disk (kept in {@link #reading}); {@link #DONE} — submitted or not
     * needed.
     */
    private int start(ServerLevel level, RuinContext ctx, int k, WorkClock clock) {
        RuinWorkers.Priority priority = seen[k] ? RuinWorkers.Priority.SEEN : RuinWorkers.Priority.NEAR;
        if (!RuinWorkers.admit(priority) || !admits(clock, k)) return BUSY;
        started[k] = true;
        long key = order[k];
        LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
        if (chunk == null) {
            gone++;
            return DONE;
        }
        if (ruined(ctx, chunk)) {
            late(k);
            return DONE;
        }
        // near Sable craft, writing reads neighbors: without them, wait for ruins when neighbors arrive (queue waits)
        if (SableTerrain.watched(level, chunk) && !NuclearTickets.neighbourhoodLoaded(level, chunk.getPos(), 1)) {
            waiting++;
            return DONE;
        }
        // snapshots and layer plans retain memory until the wave: no new ones beyond the limit or with a tight heap
        if (ctx.shotBytes() >= NuclearPrep.PLANS_CAP || heap.tight()) {
            skipped++;
            return DONE;
        }
        long t0 = clock.begin();
        try {
            // one light for every path: the layer's window is the ruins' window; neighbors outside memory (view edge) are
            // read from disk first, in the background, and the ruins reuse those snapshots
            if (ctx.requestWindow(level, chunk.getPos(), priority) > 0) {
                if (!reading.contains(k)) {
                    reading.add(k);
                    read++;
                }
                return READING;
            }
            RuinContext.Grid g = ctx.flashGrid(level, chunk.getPos(), true);
            building.put(k, new Build(RuinWorkers.submit(() -> {
                RuinWorkers.checkStop();
                return RuinPlanner.flash(g);
            }, priority)));
        } catch (RuntimeException ex) {
            failed(k, ex);
        } finally {
            nanos += clock.end(t0, KIND);
        }
        return DONE;
    }

    /**
     * For tests: work until every layer is written or no longer needed ({@code now} as game time), waiting for
     * background layers and for disk reads of window neighbors outside memory (at most a minute, like
     * {@code RuinPlanner.planWithWindow}).
     *
     * @return finished
     */
    public boolean finishForTest(ServerLevel level, long now) {
        long until = System.nanoTime() + 60_000_000_000L;
        WorkClock clock = WorkClock.counting(1_000_000L);
        while (System.nanoTime() < until) {
            clock.start(10_000_000_000L);
            if (work(level, now, clock)) return true;
            RuinWorkers.awaitForTest(RuinWorkers.Priority.NEAR, 60_000);
            if (!reading.isEmpty()) java.util.concurrent.locks.LockSupport.parkNanos(1_000_000L);
        }
        return false;
    }

    /** Cancel, stop: background layers no longer needed. */
    void cancel() {
        for (Build b : building.values()) b.task.cancel(false);
        building.clear();
        reading.clear();
    }

    /**
     * Background layer running over {@link RuinContext#TASK_AGE_LIMIT} ticks (from work start, not enqueue) is abandoned:
     * otherwise a stuck task would hold work (and {@link NuclearWorld#busy}) forever. Chunk gets everything with ruins.
     */
    private boolean abandoned(Build b, int k, long now) {
        if (!RuinWorkers.started(b.task)) {
            b.since = -1;
            return false;
        }
        if (b.since < 0) b.since = now;
        if (now - b.since < RuinContext.TASK_AGE_LIMIT) return false;
        b.task.cancel(true);
        RuinWorkers.expired();
        if (failures++ < 3) {
            Incoming.LOG.warn("Nuclear detonation #{}: flash scorch of chunk {} not ready in {} ticks — abandoned (the wave brings it with the ruins)",
                    d.id(), new ChunkPos(order[k]), RuinContext.TASK_AGE_LIMIT);
        }
        return true;
    }

    /** Chunk failed: log the first failures, continue other chunks; this one gets everything with ruins. */
    private void failed(int k, Throwable e) {
        if (failures++ < 3) Incoming.LOG.error("Nuclear detonation #{}: flash scorch of chunk {} failed", d.id(), new ChunkPos(order[k]), e);
    }

    /** Chunk {@code k} gets no layer: the wave (its ruins) came first or will before the layer could be written. */
    private void late(int k) {
        late++;
        double r = NuclearPrep.horizontal(new ChunkPos(order[k]), d);
        lateNear = Math.min(lateNear, r);
        lateFar = Math.max(lateFar, r);
    }

    /** Last tick a layer written to chunk {@code p} still precedes its ruins (ruins replace it {@link ScarQueue#EARLY} before {@link ScarQueue#due}). */
    public static long deadline(Detonation d, ChunkPos p) {
        return ScarQueue.due(d, p) - ScarQueue.EARLY - 1;
    }

    /**
     * Urgent-pass order ({@link #workUrgent}): player-visible chunks only, earliest deadline first ({@link #deadline}; ties keep
     * input order). The regular order stays nearest player first: ground zero seen from afar, the tightest deadline, comes
     * here when its deadline nears, while the chunks around the player still light at the flash (earliest deadline for the
     * whole view put the player's own chunks last: fire there at tick 27 instead of 7, full host pack, 15 kt at 1.5 km).
     */
    static int[] urgent(boolean[] seen, long[] deadline) {
        Integer[] idx = new Integer[seen.length];
        for (int i = 0; i < idx.length; i++) idx[i] = i;
        java.util.Arrays.sort(idx, (a, b) -> Long.compare(deadline[a], deadline[b]));
        return java.util.Arrays.stream(idx).mapToInt(Integer::intValue).filter(k -> seen[k]).toArray();
    }

    /** Chunk already ruined (wave arrived before layer): no layer needed. */
    private boolean ruined(RuinContext ctx, LevelChunk chunk) {
        return ctx.applied(chunk.getPos().toLong()) != null || chunk.getExistingData(ModAttachments.CHUNK_SCAR).orElse(0) >= d.id();
    }

    /** Write a ready layer to the chunk. */
    private void place(ServerLevel level, RuinContext ctx, ScarQueue scars, int k, Future<RuinPlan> task, ColumnScar.Budget budget, long now) {
        long key = order[k];
        RuinPlan plan;
        try {
            plan = task.get();
        } catch (java.util.concurrent.ExecutionException e) {
            failed(k, e.getCause());
            return;
        } catch (InterruptedException | java.util.concurrent.CancellationException e) {
            return;
        }
        LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
        if (chunk == null) {
            gone++;
            return;
        }
        if (ruined(ctx, chunk)) {
            late(k);
            return;
        }
        // writing needs neighbors (nearby Sable craft, edge block entity), but absent: ruins wait for them themselves
        if (plan.waitsNeighbours(level, chunk) > 0) {
            waiting++;
            return;
        }
        long[] at = plan.writes(chunk);
        if (!NuclearClaims.get(level).allows(level, d, key, at, at.length)) {
            // claim protection keeps the chunk: no layer (its ruins are denied too, NuclearClaims)
            kept++;
            return;
        }
        int lit = plan.applyFlash(level, chunk, d, budget);
        if (lit < 0) {
            stale++;
            return;
        }
        applied++;
        blocks += plan.changedBlocks();
        fires += lit;
        lastApplied = now;
        // chunk ruins no longer need snapshot (plan ready or building): only neighbors would hold it until wave — retake it
        if (scars.hasPlan(ctx, d, key)) ctx.dropShot(key);
    }

    /**
     * Scorched chunks (fully in memory, within ruin radius), in {@link #order}; application time for each.
     */
    private void list(ServerLevel level) {
        LongArrayList in = new LongArrayList();
        if (only != null) {
            in.addElements(0, only);
        } else {
            double reach = reach(d);
            for (ChunkHolder holder : level.getChunkSource().chunkMap.getChunks()) {
                ChunkPos p = holder.getPos();
                // ruins only reach the ruin queue radius (ground range, as scorch): without them layer fire would never receive ticks
                if (NuclearPrep.horizontal(p, d) <= reach && ScarQueue.inRange(p, d) && level.getChunkSource().getChunkNow(p.x, p.z) != null) in.add(p.toLong());
            }
        }
        List<ServerPlayer> players = level.players();
        int n = in.size();
        double[] rank = new double[n];
        boolean[] watched = new boolean[n];
        for (int i = 0; i < n; i++) {
            ChunkPos p = new ChunkPos(in.getLong(i));
            double best = Double.MAX_VALUE;
            for (ServerPlayer player : players) {
                if (!player.getChunkTrackingView().contains(p)) continue;
                best = Math.min(best, Math.hypot(p.getMiddleBlockX() + 0.5 - player.getX(), p.getMiddleBlockZ() + 0.5 - player.getZ()));
            }
            watched[i] = best < Double.MAX_VALUE || ScarQueue.seenInTest(p.toLong());
            // visible before all invisible (offset greater than any world distance)
            rank[i] = watched[i] ? (best < Double.MAX_VALUE ? best : 0) : 1e9 + NuclearPrep.horizontal(p, d);
        }
        Integer[] idx = new Integer[n];
        for (int i = 0; i < n; i++) idx[i] = i;
        java.util.Arrays.sort(idx, (x, y) -> Double.compare(rank[x], rank[y]));
        ends = new long[n];
        started = new boolean[n];
        order = new long[n];
        due = new long[n];
        seen = new boolean[n];
        for (int j = 0; j < n; j++) {
            int i = idx[j];
            ChunkPos p = new ChunkPos(in.getLong(i));
            order[j] = p.toLong();
            seen[j] = watched[i];
            ends[j] = deadline(d, p);
            if (seen[j]) seenCount++;
            // light at the chunk's ground point nearest the ball: ignition threshold reached there before the rest of the chunk
            double x = Mth.clamp(d.burst().x, p.getMinBlockX(), p.getMaxBlockX() + 1), z = Mth.clamp(d.burst().z, p.getMinBlockZ(), p.getMaxBlockZ() + 1);
            due[j] = d.gameTime() + (long) Math.ceil(d.flashTicks(d.fluence(new Vec3(x, d.groundY() + 1, z)), ThermalModel.ignite(d.yieldKt())));
        }
        byDeadline = urgent(seen, ends);
    }
}
