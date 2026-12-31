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
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.work.ChunkDelivery;

import java.util.List;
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
 * replace the chunk, {@link #deadline}) go before both ({@link #urgent}); then one unit per chunk for
 * snapshots (detonation
 * ruin cache: same snapshots as ruins) and background layer plan ({@link RuinWorkers}: visible priority for visible
 * chunks); one unit per ready layer writes it like ruins ({@link RuinPlan#applyFlash}: directly to sections, same-tick
 * section packets to players, Distant Horizons LODs). A chunk players see is applied at once, one nobody sees no earlier than light at its
 * ground point nearest the ball reaches ignition threshold ({@link Detonation#flashTicks}): immediately near epicenter, near pulse
 * end at the edge (15 kt — 1.24 s, 1 Mt — 10 s). What the light sets burning burns from then on ({@link NukeFires}).
 * <p>
 * A layer only counts before its deadline: near ground zero the wave follows the flash within ticks (15 kt ground burst at
 * 500 m: ignition tick 1.5, wave tick 10.7; airburst at 592 m: 1.3 and 24.6 at ground zero), at the viewer it takes
 * seconds. Ordered by player distance, ground-zero chunks seen from 1.5 km waited behind the whole view and their fire came
 * with the ruins, on the wave (15 kt scenario: 238 of 859 chunks “after the wave”, layer done in 197 ticks of a 25-tick pulse).
 * <p>
 * Order alone did not fix it: the layer ran last in the nuclear lane, on what pulse, front, ruins and craters left, and
 * their heavy units (crater column 3–5 ms, ruin swaps) kept the lane's estimate above the remainder (DIAG, 15 kt at 1.5 km,
 * wave 0.35: first layer unit on tick 104, written layers a median 122 ticks after ignition; full host pack, ruins ending
 * every tick on the budget: tick 362, 904 of 915 chunks late, no fire lit). So the chunks players look at run, in the first second, before
 * all ruins while the picture is white ({@link #workWhite}), then right after the
 * ruins players see due this tick and before craters and unseen ruins ({@link #workUrgent}): those whose deadline is within
 * {@link #URGENT_TICKS} first, then the rest. When only the near deadlines ran there, the ground of the whole view burnt square by
 * square seconds after the flash, right before the dust wall. All others use what ruins leave
 * ({@link #work}): their layer's timing shows to no one, while
 * unseen front ruins lagged 5 ticks behind it (GameTest {@code ruinsPreparedDuringFlightFallWithFront}). Layer units have their own clock estimate
 * ({@link #KIND}): a 0.2 ms layer unit is not refused for a crater column's.
 * <p>
 * No layer for: chunks the wave reached before the layer (at epicenter; their ruins apply everything at once as before);
 * chunks near Sable craft without in-memory neighbors (Sable reads neighbors at every position — writing would load
 * them; ruins wait for neighbors themselves); new chunks while detonation snapshots and layers exceed
 * {@link NuclearPrep#PLANS_CAP} or heap is tight ({@link HeapWatch}). Chunks loaded after detonation get everything with
 * ruins. Job is non-persistent: pulse lasts seconds.
 */
public final class FlashScorch {
    /**
     * Deadline horizon of the urgent pass, ticks ({@link #workUrgent}): snapshot, background build and write must fit before the
     * deadline. Builds are ready the next tick (DIAG: median 1, p90 1–4, max 7 ticks after submit); 20 ticks keep margin
     * under load (est.).
     */
    static final int URGENT_TICKS = 20;
    /** So long the land in sight goes before the ruins, ticks: the white hides both (15 kt at 740 m by day: .45 s). */
    static final int WHITE_TICKS = 10;
    /**
     * Until then it still goes first, but takes only {@link #SHARED_NANOS} of a tick. After that nothing hurries: what is planned is written ({@link #LATER_NANOS} a tick),
     * and the rest waits for what the ruins leave ({@link #work}), or comes with them. A city's layers took a quarter of the threads that plan its ruins for ten seconds, and
     * the wave wrote over them within four.
     */
    static final int SHARED_TICKS = 20;
    static final long SHARED_NANOS = 10_000_000, LATER_NANOS = 3_000_000;
    /** Of a chunk's window so much is taken in one piece, ns: some snapshots of a millisecond or two. */
    private static final long WINDOW_NANOS = 2_000_000;
    /** Unit kind in the nuclear lane clock ({@link WorkClock#canStart(int)}): one chunk's snapshot or write, 0.1–0.5 ms. */
    static final int KIND = 1;
    /**
     * Unit kind of the one-off collection ({@link #collect}: every chunk holder in memory, light per chunk), a piece of it: its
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
    /** Of the seen ones, the first this many are where a player looks ({@link ChunkDelivery#inSight}): they lead {@link #order}. */
    private int sightCount;
    /** Chunks whose layer went out of date before it was written, once each: planned anew ({@link #place}). */
    private final it.unimi.dsi.fastutil.ints.IntOpenHashSet again = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();
    /** Of the seen chunks, those whose burnt land has gone to their viewers ({@link #tell}). */
    private final java.util.BitSet out = new java.util.BitSet();
    /** Tick each chunk was written: the few blocks that go one by one leave with the world's next tick. */
    private long[] written;
    /** Chunks that went whole, or go so: none of their blocks waits for the world's next tick. */
    private final java.util.BitSet whole = new java.util.BitSet();
    /** {@link #workWhite} is at work. */
    private boolean white;
    /** The burst is no older than {@link #SHARED_TICKS}. */
    private boolean fresh;
    /** {@link #stepBack} is done. */
    private boolean back;
    /** Of a tick for the passes before the ruins planned ahead, ns; the tick, and {@link #nanos} at its start. */
    private long most = Long.MAX_VALUE, tick = Long.MIN_VALUE, before;
    /** By player: how many chunks had gone out at the last word to them, {@link #ALL} after the last one. */
    private final java.util.Map<java.util.UUID, Integer> told = new java.util.HashMap<>();
    private static final int ALL = -1;
    /** The player {@link #tell} comes to next. */
    private int tellNext;
    private static final long TELL_NANOS = 3_000_000;
    /** Layers submitted to background: chunk index in {@link #order} → task. In submission order. */
    private final it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap<Build> building = new it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap<>();
    private int applied, stale, late, gone, waiting, skipped, failures, blocks, fires, kept;
    /** Late chunks (“after the wave”): nearest and farthest ground range from epicenter, blocks. */
    private double lateNear = Double.MAX_VALUE, lateFar;
    /** Chunks (indexes in {@link #order}) waiting for disk reads of their window; chunks that waited. */
    private final it.unimi.dsi.fastutil.ints.IntArrayList reading = new it.unimi.dsi.fastutil.ints.IntArrayList();
    private int read;
    /** {@link #start} results. */
    private static final int BUSY = 0, READING = 1, DONE = 2;
    private long nanos, lastApplied = -1;
    private final FlashTally tally = new FlashTally();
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

    // ---------------------------------------------------------------- work

    /**
     * Light scorch reach, horizontal blocks from epicenter: ground scorch ({@link RuinPlanner#scorchReach}), fires (ignition
     * threshold, no slope gain: {@link ThermalModel#ignite}), face char (light at ball height); capped at ruin radius — no wave
     * ruins beyond it.
     */
    public static double reach(Detonation d) {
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
        if (!write(level, ctx, scars, budget, now, clock, Long.MAX_VALUE, Integer.MAX_VALUE)) return false;
        if (!retryReading(level, ctx, clock, Long.MAX_VALUE, Integer.MAX_VALUE)) return false;
        while (next < order.length) {
            if (started[next]) {
                next++;
                continue;
            }
            if (start(level, ctx, next, clock) == BUSY) return false;
            next++;
        }
        if (!building.isEmpty() || !reading.isEmpty() || !tell(level, now)) return false;
        Incoming.LOG.info("Nuclear detonation #{}: flash scorch — {} of {} chunks ({} seen by players) in {} ticks (pulse {} ticks), {} ms on the server thread, the longest piece {}; "
                        + "{} blocks, {} fires lit; {} stale, {} after the wave{}, {} unloaded, {} at aircraft without neighbours, {} over the memory limit, "
                        + "{} kept by claim protection, {} read window neighbours from disk first{}",
                d.id(), applied, order.length, seenCount, lastApplied < 0 ? 0 : lastApplied - d.gameTime(),
                String.format(java.util.Locale.ROOT, "%.1f", d.pulseTicks()), nanos / 1_000_000, tally, blocks, fires, stale, late,
                late > 0 ? String.format(java.util.Locale.ROOT, " (%.0f–%.0f blocks from ground zero)", lateNear, lateFar) : "", gone, waiting, skipped, kept, read,
                failures > 0 ? ", " + failures + " failed" : "");
        return true;
    }

    /**
     * Pass of the land where players look, in the nuclear lane after seen ruins due this tick and before craters and unseen ruins (server thread), while the burst is young
     * ({@link #SHARED_TICKS}): first unit (collection), writes, chunks whose window finished reading, submissions. Chunks whose deadline is within {@link #URGENT_TICKS} go
     * first, earliest deadline first; then the others, nearest player first. Later only writes. All else waits for {@link #work}, after ruins.
     */
    public void workUrgent(ServerLevel level, long now, WorkClock clock) {
        if (order == null && !collect(level, clock)) return;
        RuinContext ctx = NuclearWorld.get(level).ruins(level, d, now);
        ScarQueue scars = NuclearWorld.get(level).scars();
        ColumnScar.Budget budget = fixedBudget != null ? fixedBudget : scars.budget(level, d);
        urgent(level, ctx, scars, budget, now, clock, sightCount);
        if (only == null) send(level);
        FlashTally.begin();
        tell(level, now);
        tally.end(Long.MIN_VALUE, age(level), FlashTally.Part.TELL);
    }

    private void send(ServerLevel level) {
        FlashTally.begin();
        ChunkDelivery.sendFlash(level);
        tally.end(Long.MIN_VALUE, age(level), FlashTally.Part.SEND);
    }

    private long age(ServerLevel level) {
        return level.getGameTime() - d.gameTime();
    }

    /**
     * The land in sight while the picture is white, before the ruins of the same burst: nobody sees them through it, and their look-ahead took the ticks it lasts.
     * Then the two share the tick until {@link #SHARED_TICKS}.
     */
    public void workWhite(ServerLevel level, long now, WorkClock clock) {
        if (now - d.gameTime() > SHARED_TICKS || order == null && !collect(level, clock)) return;
        NuclearWorld world = NuclearWorld.get(level);
        white = true;
        try {
            urgent(level, world.ruins(level, d, now), world.scars(), fixedBudget != null ? fixedBudget : world.scars().budget(level, d), now, clock, sightCount);
        } finally {
            white = false;
        }
    }

    /** What {@link #collect} and {@link #reach} compute, for nothing ({@link FlashRehearsal}). */
    static void rehearse(ServerLevel level, Detonation d) {
        FlashScorch flash = new FlashScorch(d);
        // a crowd that looks: the loops over it are compiled before the first burst, not in its white
        ChunkDelivery.Look one = new ChunkDelivery.Look(net.minecraft.server.level.ChunkTrackingView.of(level.getChunkAt(level.getSharedSpawnPos()).getPos(), 12), 0, 0, 0, 0, false);
        for (int i = 0; i < 20; i++) {
            flash.gather(level);
            flash.ranked = flash.seenCount = flash.sightCount = 0;
            flash.rank(java.util.Collections.nCopies(40, one), flash.in.size());
            flash.arrange();
        }
        // its queue of plans: classes of the library of collections
        flash.building.put(0, new Build(java.util.concurrent.CompletableFuture.completedFuture(RuinPlan.EMPTY)));
        for (var e : flash.building.int2ObjectEntrySet()) if (!e.getValue().task.isDone()) throw new IllegalStateException();
        flash.building.int2ObjectEntrySet().iterator().next();
        flash.building.remove(0);
    }

    /** The first {@code count} chunks of {@link #order}. false — no room this tick. */
    private boolean urgent(ServerLevel level, RuinContext ctx, ScarQueue scars, ColumnScar.Budget budget, long now, WorkClock clock, int count) {
        long age = now - d.gameTime();
        fresh = age <= SHARED_TICKS;
        if (tick != now) {
            tick = now;
            before = nanos;
        }
        most = age <= WHITE_TICKS ? Long.MAX_VALUE : fresh ? SHARED_NANOS : LATER_NANOS;
        try {
            if (!fresh) {
                stepBack();
                return write(level, ctx, scars, budget, now, clock, Long.MAX_VALUE, count);
            }
            return urgentUpTo(level, ctx, scars, budget, now, clock, count);
        } finally {
            most = Long.MAX_VALUE;
        }
    }

    /** The white is over: plans that still wait for a thread give their place to the ruins' and are asked for again when those leave room ({@link #work}). */
    private void stepBack() {
        if (back) return;
        back = true;
        for (var it = building.int2ObjectEntrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (e.getValue().task.isDone() || RuinWorkers.started(e.getValue().task)) continue;
            e.getValue().task.cancel(false);
            started[e.getIntKey()] = false;
            it.remove();
        }
        next = 0;
    }

    private boolean urgentUpTo(ServerLevel level, RuinContext ctx, ScarQueue scars, ColumnScar.Budget budget, long now, WorkClock clock, int count) {
        long age = now - d.gameTime();
        if (!write(level, ctx, scars, budget, now, clock, now + URGENT_TICKS, count)) return false;
        if (!retryReading(level, ctx, clock, now + URGENT_TICKS, count)) return false;
        ctx.still(true);
        try {
            for (int i = nextUrgent; i < byDeadline.length && ends[byDeadline[i]] <= now + URGENT_TICKS; i++) {
                int k = byDeadline[i];
                if (k < count && !started[k] && start(level, ctx, k, clock) == BUSY) return false;
                if (i == nextUrgent && started[k]) nextUrgent++;
            }
        } finally {
            ctx.still(false);
        }
        if (!write(level, ctx, scars, budget, now, clock, Long.MAX_VALUE, count)) return false;
        if (!retryReading(level, ctx, clock, Long.MAX_VALUE, count)) return false;
        ctx.still(true);
        try {
            while (next < count) {
                if (!started[next] && start(level, ctx, next, clock) == BUSY) return false;
                next++;
            }
        } finally {
            ctx.still(false);
        }
        // a pool of few threads, or of none free, has the rest: what is left of the lane goes into it before the land nobody looks at
        for (var e : building.int2ObjectEntrySet()) {
            int k = e.getIntKey();
            if (k >= count || e.getValue().task.isDone()) continue;
            if (!admits(clock, k)) return false;
            long t0 = clock.begin();
            FlashTally.begin();
            boolean helped = RuinWorkers.help(e.getValue().task);
            tally.end(order[k], age, FlashTally.Part.PLAN);
            if (helped) nanos += clock.end(t0, KIND);
        }
        return write(level, ctx, scars, budget, now, clock, Long.MAX_VALUE, count);
    }

    /**
     * Tells each player when none of the land they look at is still to come: their client then shows what has come together ({@code client/FlashSections}).
     * Said anew after more has gone out, for who has turned round meanwhile; the last word says that all is there. A chunk that waits for its neighbours from disk,
     * at the edge of the land, does not hold up the view. true — all told.
     */
    private boolean tell(ServerLevel level, long now) {
        if (only != null) return true;
        it.unimi.dsi.fastutil.ints.IntArrayList left = new it.unimi.dsi.fastutil.ints.IntArrayList();
        for (int k = 0; k < seenCount; k++) {
            if (out.get(k)) continue;
            // at its wave the chunk is the ruins' and comes with them
            if (ends[k] < now || started[k] && (written[k] < now || whole.get(k)) && !building.containsKey(k) && !reading.contains(k) && !ChunkDelivery.waits(level, order[k])) out.set(k);
            else left.add(k);
        }
        int gone = out.cardinality();
        List<ServerPlayer> players = level.players();
        long until = System.nanoTime() + TELL_NANOS;
        for (int i = 0; i < players.size(); i++) {
            // the rest of a crowd is asked in the next tick: 43 players held against 1359 chunks took 10 ms the first time
            if (i > 0 && System.nanoTime() > until) return false;
            ServerPlayer p = players.get(tellNext++ % players.size());
            // also to who holds none of them: a client waits for the word from the burst on
            Integer had = told.get(p.getUUID());
            // what waits for a slow line comes one by one: the client shows it from time to time without a word
            boolean all = left.isEmpty() && !ChunkDelivery.owesInSight(level, p);
            if (had != null && (had == ALL || !all && had == gone) || looksAt(p, left) || ChunkDelivery.owesInSight(level, p)) continue;
            told.put(p.getUUID(), all ? ALL : gone);
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new S2C.FlashDone(d.id(), all));
        }
        return left.isEmpty();
    }

    /** Whether one of the chunks stands where the player looks. */
    private boolean looksAt(ServerPlayer p, it.unimi.dsi.fastutil.ints.IntArrayList chunks) {
        ChunkDelivery.Look look = ChunkDelivery.Look.of(p);
        for (int i = 0; i < chunks.size(); i++) {
            int k = chunks.getInt(i);
            if (look.inSight(new ChunkPos(order[k])) && (partial.contains(k) || !reading.contains(k))) return true;
        }
        return false;
    }

    /** First units: the chunks ({@link #gather}), who looks at them ({@link #rank}), their order ({@link #arrange}). false — not all of it had room this tick. */
    private boolean collect(ServerLevel level, WorkClock clock) {
        long now = level.getGameTime();
        while (order == null) {
            // by its estimate a full server refused it for twenty ticks, and the land burnt long after the white: a piece a tick goes while that lasts
            boolean first = listed != now && now - d.gameTime() <= WHITE_TICKS;
            if (!first && !clock.canStart(COLLECT)) return false;
            listed = now;
            long t0 = clock.begin();
            FlashTally.begin();
            if (in == null) gather(level);
            // a small one is all done at once
            if (ranked == in.size() && gathered) {
                arrange();
                FlashTally.lap(FlashTally.Part.ORDER);
            } else if (gathered || in.size() <= LOOKED_AT) {
                List<ChunkDelivery.Look> looks = new java.util.ArrayList<>();
                for (ServerPlayer p : level.players()) looks.add(ChunkDelivery.Look.of(p));
                do rank(looks, LOOKED_AT); while (ranked < in.size() && System.nanoTime() - t0 < LIST_NANOS);
                if (ranked == in.size() && in.size() <= LOOKED_AT) arrange();
            }
            gathered = true;
            tally.end(Long.MIN_VALUE, now - d.gameTime(), FlashTally.Part.LIST);
            nanos += clock.end(t0, COLLECT);
        }
        return true;
    }

    /** Lane admission for a unit of chunk {@code k}: visible chunks get the visible extension ({@link ScarQueue#SEEN_BUSY_NANOS}). */
    private boolean admits(WorkClock clock, int k) {
        if (nanos - before >= most) return false;
        // the first unit of a session may take fifty times its like: by its estimate the lane then stood for ticks, and the white lasts ten. Without it a tick is over by a unit at most
        if (white && k < sightCount) return !clock.workedThisTick() || !clock.overdueVisible(ScarQueue.SEEN_BUSY_NANOS);
        return seen[k] ? clock.canStartVisible(KIND, ScarQueue.SEEN_BUSY_NANOS) : clock.canStart(KIND);
    }

    /**
     * Write ready layers whose light has come and whose deadline is no later than {@code until}, of the first {@code count} of {@link #order};
     * abandon stuck ones. The urgent pass writes earliest deadline first: layers the
     * regular pass submitted nearest player first otherwise kept that order once urgent, and a 4 ms remainder spent on 19
     * later deadlines left the one due now to its ruins (review of #663). Without a deadline layers go in submission order.
     * false — lane refused a unit this tick.
     */
    private boolean write(ServerLevel level, RuinContext ctx, ScarQueue scars, ColumnScar.Budget budget, long now, WorkClock clock, long until, int count) {
        it.unimi.dsi.fastutil.ints.IntArrayList ready = new it.unimi.dsi.fastutil.ints.IntArrayList();
        for (var it = building.int2ObjectEntrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            int k = e.getIntKey();
            Build b = e.getValue();
            if (!b.task.isDone()) {
                if (abandoned(b, k, now)) it.remove();
                continue;
            }
            if (due[k] > now || ends[k] > until || k >= count) continue;
            ready.add(k);
        }
        if (until != Long.MAX_VALUE) ready.sort((it.unimi.dsi.fastutil.ints.IntComparator) (x, y) -> Long.compare(ends[x], ends[y]));
        for (int i = 0; i < ready.size(); i++) {
            int k = ready.getInt(i);
            if (!admits(clock, k)) return false;
            Build b = building.remove(k);
            long t0 = clock.begin();
            FlashTally.begin();
            try {
                place(level, ctx, scars, k, b.task, budget, now);
            } catch (RuntimeException ex) {
                failed(k, ex);
            } finally {
                tally.end(order[k], now - d.gameTime(), FlashTally.Part.CHECK);
                nanos += clock.end(t0, KIND);
            }
            if (only == null && k < sightCount && i % ChunkDelivery.PER_TICK == ChunkDelivery.PER_TICK - 1) send(level);
        }
        return true;
    }

    /**
     * Chunks whose window neighbours were reading from disk ({@link #reading}) with deadline no later than {@code until},
     * of the first {@code count} of {@link #order}: those now complete start, in their order. false — lane refused.
     */
    private boolean retryReading(ServerLevel level, RuinContext ctx, WorkClock clock, long until, int count) {
        for (int i = 0; i < reading.size(); ) {
            int k = reading.getInt(i);
            if (ends[k] > until || k >= count) {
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
        // first of all only while it is about to be seen, else behind every ruin of the burst
        RuinWorkers.Priority priority = fresh && k < sightCount ? RuinWorkers.Priority.FLASH : RuinWorkers.Priority.NEAR;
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
        // planned in flight: only the write is left
        RuinPlan foreseen = NuclearWorld.get(level).scars().planned(ctx, d, key);
        if (foreseen != null && foreseen.layer != null && !again.contains(k)) {
            building.put(k, new Build(java.util.concurrent.CompletableFuture.completedFuture(foreseen.layer)));
            return DONE;
        }
        // snapshots and layer plans retain memory until the wave: no new ones beyond the limit or with a tight heap
        if (ctx.shotBytes() >= NuclearPrep.PLANS_CAP || heap.tight()) {
            skipped++;
            return DONE;
        }
        piece = clock.begin();
        FlashTally.begin();
        try {
            // one light for every path: the layer's window is the ruins' window; neighbors outside memory (view edge) are
            // read from disk first, in the background, and the ruins reuse those snapshots
            // a window none of whose neighbours was asked for before is 25 snapshots, tens of milliseconds in one piece
            while (!ctx.takeReads(level, WINDOW_NANOS)) if (!another(level, clock, k)) return BUSY;
            partial.remove(k);
            if (ctx.requestWindow(level, chunk.getPos(), priority) > 0) {
                if (!reading.contains(k)) {
                    reading.add(k);
                    read++;
                }
                return READING;
            }
            while (!ctx.takeWindow(level, chunk.getPos(), WINDOW_NANOS)) if (!another(level, clock, k)) return BUSY;
            FlashTally.lap(FlashTally.Part.SNAPSHOT);
            RuinContext.Grid g = ctx.flashGrid(level, chunk.getPos(), true);
            building.put(k, new Build(RuinWorkers.submit(() -> {
                RuinWorkers.checkStop();
                return RuinPlanner.flash(g);
            }, priority)));
        } catch (RuntimeException ex) {
            failed(k, ex);
        } finally {
            tally.end(key, age(level), FlashTally.Part.PLAN);
            nanos += clock.end(piece, KIND);
        }
        return DONE;
    }

    /** When the piece of {@link #start} under way began. */
    private long piece;

    /** One piece of chunk {@code k}'s snapshots is done and another waits: begun if the lane has room, else the chunk stands with those that read. */
    private boolean another(ServerLevel level, WorkClock clock, int k) {
        tally.end(order[k], age(level), FlashTally.Part.SNAPSHOT);
        nanos += clock.end(piece, KIND);
        piece = clock.begin();
        FlashTally.begin();
        if (admits(clock, k)) return true;
        if (!reading.contains(k)) reading.add(k);
        partial.add(k);
        return false;
    }

    /** Of {@link #reading}, those whose window is in memory and only half taken: the view waits for them. */
    private final it.unimi.dsi.fastutil.ints.IntOpenHashSet partial = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();

    /**
     * For tests: work until every layer is written or no longer needed ({@code now} as game time), waiting for
     * background layers and for disk reads of window neighbors outside memory (at most a minute, like
     * {@code RuinPlans.planWithWindow}).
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
            FlashTally.lap(FlashTally.Part.CLAIMS);
            return;
        }
        FlashTally.lap(FlashTally.Part.CLAIMS);
        int lit = plan.applyFlash(level, chunk, d, budget);
        if (lit < 0) {
            // the world changed since: once more, from the chunk as it is now
            if (again.add(k)) reading.add(k);
            else stale++;
            return;
        }
        // in one packet, or whole; what has caught fire goes with the world's next tick
        if (seen[k] && (ChunkDelivery.flash(level, key) || plan.toldWhole && lit == 0)) whole.set(k);
        applied++;
        blocks += plan.changedBlocks();
        fires += lit;
        lastApplied = now;
        written[k] = now;
        // chunk ruins no longer need snapshot (plan ready or building): only neighbors would hold it until wave — retake it
        if (scars.hasPlan(ctx, d, key)) ctx.dropShot(key);
    }

    /** A piece of {@link #collect}, ns, and how many chunks are held against the players between two looks at the clock (43 players over 1973 chunks at once: 40 ms, before Java had compiled it). */
    private static final long LIST_NANOS = 3_000_000;
    private static final int LOOKED_AT = 64;
    /** While {@link #collect} goes on: the chunks, how many of them are ranked, {@link #gather} had a piece of its own, the tick of the last piece. */
    @Nullable
    private LongArrayList in;
    private int ranked;
    private boolean gathered;
    private long listed = Long.MIN_VALUE;
    private double[] rank;
    private boolean[] watched, sight;

    /** Scorched chunks: fully in memory, within ruin radius. */
    private void gather(ServerLevel level) {
        in = new LongArrayList();
        if (only != null) {
            in.addElements(0, only);
        } else {
            double reach = reach(d);
            for (ChunkHolder holder : level.getChunkSource().chunkMap.getChunks()) {
                ChunkPos p = holder.getPos();
                // ruins only reach the ruin queue radius (ground range, as scorch)
                if (NuclearPrep.horizontal(p, d) <= reach && ScarQueue.inRange(p, d) && level.getChunkSource().getChunkNow(p.x, p.z) != null) in.add(p.toLong());
            }
        }
        rank = new double[in.size()];
        watched = new boolean[in.size()];
        sight = new boolean[in.size()];
    }

    /** The next {@code some} of them: whether a player holds them and looks at them, and how near he is. */
    private void rank(List<ChunkDelivery.Look> players, int some) {
        for (int end = Math.min(in.size(), ranked + some); ranked < end; ranked++) {
            int i = ranked;
            ChunkPos p = new ChunkPos(in.getLong(i));
            double best = Double.MAX_VALUE;
            boolean looked = false;
            for (ChunkDelivery.Look player : players) {
                if (!player.holds(p)) continue;
                double dx = p.getMiddleBlockX() + 0.5 - player.x(), dz = p.getMiddleBlockZ() + 0.5 - player.z();
                best = Math.min(best, dx * dx + dz * dz);
                looked = looked || player.inSight(p);
            }
            if (best < Double.MAX_VALUE) best = Math.sqrt(best);
            watched[i] = best < Double.MAX_VALUE || ScarQueue.seenInTest(p.toLong());
            sight[i] = watched[i] && (best == Double.MAX_VALUE || looked);
            // in sight before the rest a player holds, those before all invisible (offsets greater than any world distance)
            rank[i] = watched[i] ? (best < Double.MAX_VALUE ? best : 0) + (sight[i] ? 0 : 1e8) : 1e9 + NuclearPrep.horizontal(p, d);
        }
    }

    /** {@link #order} and the application time of each. */
    private void arrange() {
        int n = in.size();
        Integer[] idx = new Integer[n];
        for (int i = 0; i < n; i++) idx[i] = i;
        java.util.Arrays.sort(idx, (x, y) -> Double.compare(rank[x], rank[y]));
        ends = new long[n];
        started = new boolean[n];
        order = new long[n];
        due = new long[n];
        seen = new boolean[n];
        written = new long[n];
        for (int j = 0; j < n; j++) {
            int i = idx[j];
            ChunkPos p = new ChunkPos(in.getLong(i));
            order[j] = p.toLong();
            seen[j] = watched[i];
            ends[j] = deadline(d, p);
            if (seen[j]) seenCount++;
            if (sight[i]) sightCount++;
            if (seen[j]) {
                // presentation: by the law the far land would char up to the pulse's end, in squares, long after the white is gone; what burns is the same
                due[j] = d.gameTime();
                continue;
            }
            // light at the chunk's ground point nearest the ball: ignition threshold reached there before the rest of the chunk
            double x = Mth.clamp(d.burst().x, p.getMinBlockX(), p.getMaxBlockX() + 1), z = Mth.clamp(d.burst().z, p.getMinBlockZ(), p.getMaxBlockZ() + 1);
            due[j] = d.gameTime() + (long) Math.ceil(d.flashTicks(d.fluence(new Vec3(x, d.groundY() + 1, z)), ThermalModel.ignite(d.yieldKt())));
        }
        byDeadline = urgent(seen, ends);
        in = null;
        rank = null;
        watched = sight = null;
    }
}
