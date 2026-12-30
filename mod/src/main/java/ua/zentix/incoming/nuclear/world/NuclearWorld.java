package ua.zentix.incoming.nuclear.world;

import ua.zentix.base.api.WorkClock;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.flash.FlashShadows;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.nuclear.radiation.MobFallout;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.registry.ModAttachments;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Live nuclear processes for a dimension: shock front on entities/craft; light pulse
 * and prompt radiation on entities, chunk damage queue, craters and mob fallout under shared time budget
 * (one per server tick across dimensions: {@link #clock(MinecraftServer)}).
 * No heavy work on detonation tick: snapshots (entities/chunks in range) and actual work all budgeted.
 * Unsaved: derived from {@link NuclearEvents} (detonations, crater progress) and chunk marks;
 * entity pulse not repeated after restart (lasts fractions of second), front continues from previous position.
 */
public final class NuclearWorld {
    /** Minimum interval between slow nuclear-tick logs, ticks. */
    private static final int SLOW_LOG_PERIOD = 100;

    private final ScarQueue scars = new ScarQueue();
    /** Detonation ruins by ID ({@link RuinContext}) while detonation has queued work. */
    private final it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<RuinContext> ruins = new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();
    /**
     * Idle-ruin cleanup interval and retention, ticks (work means plan
     * or replacement; chunks awaiting neighbors do not count: world edge may await player for hours, detonation ruins take
     * tens of MB). Chunk whose neighbors arrive later builds ruins with new context.
     */
    private static final int RUINS_SWEEP = 100, RUINS_IDLE = 600;
    private final NuclearPrep prep = new NuclearPrep();
    private final RuinSettle settle = new RuinSettle();

    /** For tests: this world's settlement pass. */
    RuinSettle settleForTest() {
        return settle;
    }
    private final List<PulseJob> pulses = new ArrayList<>();
    /** Flash silhouettes per detonation ({@link FlashShadows}): bodies snapshotted at detonation tick. */
    private final List<FlashShadows> shadows = new ArrayList<>();
    /** Ground light at flash ({@link FlashScorch}): flash layer for in-memory chunks, before wave. */
    private final List<FlashScorch> scorches = new ArrayList<>();
    private final List<CraterJob> craters = new ArrayList<>();
    private final MobFallout mobFallout = new MobFallout();
    private final LateExposure late = new LateExposure();
    private final BlastFront blast = new BlastFront();
    /**
     * Detonation sites still held loaded after the burst ({@code NuclearStrikes}): released once the detonation's ruins
     * in the area's loaded chunks are written, so none of them unloads first and gets its ruins and Distant Horizons LOD
     * only after the wave ({@link FarLods}); the area's own lease ends the hold at the latest.
     */
    private record GroundHold(int detonation, ChunkPos centre, int radius, Runnable release) {}
    private final List<GroundHold> groundHolds = new ArrayList<>();
    private long lastFrontNanos, lastPulseNanos, lastScorchNanos, lastCraterNanos, lastScarNanos, lastPrepNanos, lastFalloutNanos, lastSettleNanos;
    /** Bursts whose wave is on its way: their ruins still go ahead of it to the players. */
    private final List<Ahead> ahead = new ArrayList<>();

    private static final class Ahead {
        final Detonation d;
        final AheadChunks chunks;
        /** The wave leaves the last ruins, tick. */
        final long last;

        Ahead(Detonation d, AheadChunks chunks) {
            this.d = d;
            this.chunks = chunks;
            this.last = d.gameTime() + (long) d.arrivalTicks(d.ruinRadius());
        }
    }

    /** Unfinished saved craters resumed (after world load). */
    private boolean restored;
    /** World game time of last slow-tick log. */
    private long lastSlowLog = Long.MIN_VALUE / 2;

    /** For {@link ModAttachments#NUCLEAR_WORLD}: per world, lives while loaded, unsaved. */
    public NuclearWorld() {}

    /**
     * One detonation's ruins still settling in the saved world ({@link RuinSettle}), for {@code /incoming status} and the
     * clear report.
     *
     * @param cleared ended by an operator's clear: settles only where its wave had reached
     * @param settled saved chunk positions gone through
     * @param total   positions in its zone; -1 until the pass first lays it out
     */
    public record Settling(int detonation, double yieldKt, boolean cleared, State state, long settled, long total) {
        /** Waiting for its wave to cross the zone, queued behind another detonation's pass, or settling now. */
        public enum State { WAVE, QUEUED, SETTLING }
    }

    /** Detonations whose ruins still settle in the saved world, by number. */
    public java.util.List<Settling> settling(ServerLevel level) {
        return settle.progress(level, NuclearEvents.get(level));
    }

    /** Ruin queue (tests). */
    public ScarQueue scars() {
        return scars;
    }

    /** Chunk ruins about to appear: nearby bodies remember window/wall as front will find them. */
    void beforeRuins(ServerLevel level, Detonation d, net.minecraft.world.level.chunk.LevelChunk chunk) {
        blast.remember(level, d, chunk);
    }

    /** Chunk ruins buried body: queue burial injury with wave hits. */
    void buried(Detonation d, net.minecraft.world.entity.LivingEntity e) {
        blast.bury(d, e);
    }

    /** Ruin detonation geometry: preparation location if prepared ({@link NuclearPrep#planned}), otherwise {@code fresh}. */
    public Detonation planned(Detonation fresh) {
        return prep.planned(fresh);
    }

    /**
     * For tests: heavy-zone LOD copies for {@code strike} front while preparation alive: built, sent, late,
     * send minus front arrival (minimum/maximum), loaded, evicted, front early, build failures,
     * nothing to show, awaiting send, bytes, reading, awaiting read; null without preparation.
     */
    @Nullable
    public long[] frontLodStats(int strike) {
        return prep.frontStats(strike);
    }

    /**
     * For tests: layouts building in the background done, the zones of all preparations ({@link NuclearPrep}) and the
     * ruin settlement's pass ({@link RuinSettle}), each waited for at most {@code millis}; whether all are.
     */
    public boolean awaitLayoutsForTest(long millis) {
        return prep.awaitLayoutsForTest(millis) && settle.awaitLayoutForTest(millis);
    }

    /** For tests: the preparation's own work clock ({@link NuclearPrep}); {@code null} puts back the real one. */
    public void usePreparationClockForTest(@Nullable WorkClock clock) {
        prep.useClockForTest(clock);
    }

    /** Deterministic front send-budget clock for an existing preparation; other clocks stay real (tests). */
    public boolean useFrontClockForTest(int strike, java.util.function.LongSupplier time) {
        return prep.useFrontClockForTest(strike, time);
    }

    /** Prebuilt ruins: ready plans also needed by distant LODs ({@link FarLods}). */
    NuclearPrep prep() {
        return prep;
    }

    public static NuclearWorld get(ServerLevel level) {
        return level.getData(ModAttachments.NUCLEAR_WORLD);
    }

    /** Detonation ruins across chunks, shared by preparation (after detonation), queue and tests. */
    RuinContext ruins(ServerLevel level, Detonation d, long now) {
        RuinContext ctx = ruins.get(d.id());
        if (ctx == null) ruins.put(d.id(), ctx = new RuinContext(level, d));
        ctx.used = now;
        return ctx;
    }

    /** Detonation ruins if still in memory (does not create). */
    @Nullable
    RuinContext ruinsIfKept(int detonation) {
        return ruins.get(detonation);
    }

    /** For tests: forget detonation ruins as after idle/restart (flash layer remains only chunk mark). */
    public void forgetRuinsForTest(int detonation) {
        RuinContext ctx = ruins.remove(detonation);
        if (ctx != null) ctx.cancelTasks();
    }

    /** Unused for long and no work except waiting neighbors: forget (fracture/old ruin-block memory). */
    private void sweepRuins(long now) {
        if (now % RUINS_SWEEP != 0) return;
        ruins.int2ObjectEntrySet().removeIf(e -> {
            if (now - e.getValue().used <= RUINS_IDLE || scars.pending(e.getIntKey())) return false;
            e.getValue().cancelTasks();
            // plans that wait for neighbours hold it too
            scars.dropParked(e.getIntKey());
            return true;
        });
        // no ruins/preparation: release traversal buffers (tall city window tens of MB)
        if (ruins.isEmpty() && prep.idle()) releaseBuffers();
    }

    private static void releaseBuffers() {
        Collapse.releaseBuffers();
        Blast.releaseBuffers();
        RuinWindow.releaseBuffers();
    }

    /** Tests: front hits stay queued while held (a clear that comes before the budget works them). */
    private boolean holdFrontHits;

    public void holdFrontHitsForTest(boolean hold) {
        holdFrontHits = hold;
    }

    /** Tests: front hits of {@code detonation} on bodies and craft waiting for the budget. */
    public int queuedFrontHitsForTest(int detonation) {
        return blast.queued(detonation);
    }

    /**
     * {@code d}'s blast front at {@code now}: travelling, or its hits on bodies and craft still queued. A nuclear round's
     * impact work ({@link ua.zentix.incoming.nuclear.NuclearEvents.Impact}).
     */
    public boolean frontBusy(Detonation d, long now) {
        return now <= BlastFront.frontEnd(d) || blast.pending(d.id());
    }

    /**
     * {@code d}'s crater is being dug: a live job (a failed one is dropped for this session; its saved progress resumes
     * after a restart, a later run, like ruins on a later chunk load). Saved unfinished craters become live jobs on the
     * first tick after a world load, before the impact settle reads this.
     */
    public boolean craterDigging(Detonation d) {
        for (CraterJob job : craters) if (job.detonation().id() == d.id()) return true;
        return false;
    }

    /**
     * Whether nuclear queues have server-thread work (NUCLEAR lane {@code WorkScheduler}: while present, impacts
     * do not take entire shared budget).
     */
    public boolean busy() {
        return !pulses.isEmpty() || late.busy() || !shadows.isEmpty() || !scorches.isEmpty() || !craters.isEmpty() || scars.size() > 0 || !prep.idle() || blast.busy() || settle.busy();
    }

    /** Retained preparation and active-context estimates, without the shared worker buffers. */
    long retainedRuinBytes() {
        long bytes = prep.retainedBytes();
        for (RuinContext ctx : ruins.values()) bytes += ctx.retainedBytes();
        return bytes;
    }

    /**
     * Ruin memory that admission caps ({@link NuclearPrep#PLANS_CAP}) bound: everything but durable per-chunk marks
     * ({@link RuinContext#durableBytes}) and applied chunks' old blocks kept for their neighbors
     * ({@link RuinContext#keptBytes}). Durable marks grow with the ruined area (a whole-map settlement) and are bounded
     * by the heap guard; kept old blocks grow with a settlement ring's circumference and are freed only as the ring moves
     * on, so they have their own cap ({@link #KEPT_CAP}). Counted against the admission caps, either stops a large
     * settlement for good (admission waits for memory only admitted chunks free: 1000 kt, 2048 positions waiting at
     * window 1) and starves a later strike's preparation.
     */
    long workingRuinBytes() {
        long bytes = prep.retainedBytes();
        for (RuinContext ctx : ruins.values()) bytes += ctx.workingBytes();
        return bytes;
    }

    /**
     * Who holds {@link #workingRuinBytes} (settlement report): preparation and the three largest detonation
     * contexts with their waiting windows and tasks, so a stall at zero room names its holder.
     */
    String workingReport() {
        StringBuilder out = new StringBuilder();
        out.append("preparation ").append(prep.retainedBytes() >> 20).append(" MB");
        List<RuinContext> top = new ArrayList<>(ruins.values());
        top.sort(Comparator.comparingLong(RuinContext::workingBytes).reversed());
        long rest = 0;
        for (int i = 0; i < top.size(); i++) {
            RuinContext ctx = top.get(i);
            if (i >= 3) {
                rest += ctx.workingBytes();
                continue;
            }
            RuinContext.Memory m = ctx.memory();
            out.append(", #").append(ctx.d.id()).append(' ').append(ctx.workingBytes() >> 20).append(" MB (")
                    .append(m.shotCount()).append(" snapshots, ").append(m.windows()).append(" windows, ").append(m.tasks()).append(" tasks)");
        }
        if (top.size() > 3) out.append(", ").append(top.size() - 3).append(" more detonations ").append(rest >> 20).append(" MB");
        return out.toString();
    }

    /**
     * Old blocks kept for neighbors' windows, per level: the band about three times a settlement ring's circumference
     * (1000 kt over the bench city: ~1000 chunks at radius 55 chunks). Half of {@link NuclearPrep#PLANS_CAP}, as
     * settlement's own admission room ({@link #settleMemoryRoom}): a pass and its kept blocks together stay within the
     * cap. Above it the oldest go first ({@link RuinContext#evictKept}): a neighbor planned later reads that ruined chunk
     * as its original world, as after a restart.
     */
    static final long KEPT_CAP = NuclearPrep.PLANS_CAP / 2;

    long keptRuinBytes() {
        long bytes = 0;
        for (RuinContext ctx : ruins.values()) bytes += ctx.keptBytes();
        return bytes;
    }

    /**
     * Keeps old blocks under {@link #KEPT_CAP} within the clock: largest context of a detonation whose wave is over
     * first, a live detonation's last (its kept blocks serve ruins players may be watching).
     */
    void trimKept(NuclearEvents events, WorkClock clock) {
        long over = keptRuinBytes() - KEPT_CAP;
        if (over <= 0) return;
        it.unimi.dsi.fastutil.ints.IntOpenHashSet live = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();
        for (Detonation d : events.detonations()) live.add(d.id());
        while (over > 0 && clock.canStart()) {
            RuinContext pick = null;
            for (var e : ruins.int2ObjectEntrySet()) {
                RuinContext ctx = e.getValue();
                if (ctx.keptBytes() == 0) continue;
                if (pick == null || live.contains(pick.d.id()) && !live.contains(ctx.d.id())
                        || live.contains(pick.d.id()) == live.contains(ctx.d.id()) && ctx.keptBytes() > pick.keptBytes()) pick = ctx;
            }
            long freed = pick == null ? 0 : pick.evictKept(over, clock);
            if (freed == 0) return;
            over -= freed;
        }
    }

    /** Leave room for loaded-player work and its background windows before admitting settlement chunks. */
    long settleMemoryRoom(ServerLevel level) {
        return Math.max(0, NuclearPrep.PLANS_CAP / 2 - NuclearPrep.memory(level, false));
    }

    /** No strike in flight is being prepared in any dimension ({@link NuclearPrep#preparing}). */
    boolean settleCanAdmit(ServerLevel level) {
        for (ServerLevel other : level.getServer().getAllLevels()) {
            if (other.hasData(ModAttachments.NUCLEAR_WORLD) && get(other).prep.preparing()) return false;
        }
        return true;
    }

    /**
     * Settlement grows a long ring: cold snapshots are re-readable, old changed blocks/heights are not. Every context:
     * a settled chunk takes the ruins of every detonation over it at once, each in its own context.
     */
    void trimSettleCache(WorkClock clock) {
        if (ruins.isEmpty()) return;
        int[] ids = ruins.keySet().toIntArray();
        int visits = TRIM_VISITS;
        for (int i = 0; i < ids.length && visits > 0; i++) {
            RuinContext ctx = ruins.get(ids[Math.floorMod(trimFrom + i, ids.length)]);
            visits -= ctx.trimShots(NuclearPrep.PLANS_CAP / 8, clock, visits);
        }
        trimFrom++;
    }

    /**
     * Snapshots a settlement cache trim visits per tick, across contexts, starting at a different one each tick. Each
     * visit checks the snapshot's 5×5 square for windows in use; dozens of detonations over a held chunk area hold
     * thousands of snapshots, and visiting them all spent the whole nuclear lane every tick.
     */
    private static final int TRIM_VISITS = 1024;
    private int trimFrom;

    /** Ruin-queue jobs inspected last tick (budget tests). */
    public int scarInspectedLastTick() {
        return scars.inspectedLastTick();
    }

    public int queuedChunks() {
        return scars.size();
    }

    /** Prebuilt ruins: ready count across flying strikes. */
    public int plannedChunks() {
        return prep.plannedChunks();
    }

    /** Chunk squares held by ruin preparation. */
    public int prepTiles() {
        return prep.heldTiles();
    }

    /** For tests: stop prebuilding ruins, as under memory pressure. */
    public void stopPrepForHeap() {
        prep.stopAllForHeap();
    }

    /** Ready-plan, on-site and stale-plan counts. */
    public int[] ruinStats() {
        return scars.ruinStats();
    }

    /** Queued chunks holding neighbor ticket (tests). */
    public long[] scarHolds() {
        return scars.heldChunks();
    }

    public int craterJobs() {
        return craters.size();
    }

    /** Detonations whose entity light pulse still runs. */
    public int pulseJobs() {
        return pulses.size();
    }

    /**
     * Last-tick times for front on entities/craft, light/radiation (including flash silhouettes), ground flash layer,
     * craters, ruin queue, prebuilt ruins, mob fallout and disk settlement, ns.
     */
    public long[] lastNanos() {
        return new long[]{lastFrontNanos, lastPulseNanos, lastScorchNanos, lastCraterNanos, lastScarNanos, lastPrepNanos, lastFalloutNanos, lastSettleNanos};
    }

    /** Last-tick ruin queue: “inspected N, waited M” (slow nuclear-tick line). */
    public String scarSummary() {
        return scars.tickSummary();
    }

    /**
     * Nuclear work-budget clock shared by server: common-budget nuclear deadline per server tick, not
     * dimension. Lives in overworld (like vanilla shared server data), present throughout server lifetime.
     */
    public static WorkClock clock(MinecraftServer server) {
        return server.overworld().getData(ModAttachments.NUCLEAR_CLOCK);
    }

    /** Replace budget clock (counting clock for tests, {@link WorkClock#counting}). */
    public static void useClock(MinecraftServer server, WorkClock clock) {
        server.overworld().setData(ModAttachments.NUCLEAR_CLOCK, clock);
    }

    /** Slow tick logged at most every 5 s (tools/logscan.py): true if due, updates mark. */
    public boolean slowLogDue(long now) {
        if (now - lastSlowLog < SLOW_LOG_PERIOD) return false;
        lastSlowLog = now;
        return true;
    }

    // ---------------------------------------------------------------- events

    /**
     * Detonation: process entities in light/radiation range and currently loaded chunks in destruction range
     * under budget, including snapshots (later-loaded chunks handled on load). Nothing heavy on detonation tick.
     *
     * @param owner launcher (credited for damage)
     */
    public void onDetonation(ServerLevel level, Detonation d, @Nullable UUID owner) {
        long[] t = new long[8];
        t[0] = System.nanoTime();
        pulses.add(new PulseJob(level, d, owner));
        t[1] = System.nanoTime();
        // snapshot bodies before walls now: pulse (PulseJob) and wave later burn, kill or move them
        FlashShadows flash = IncomingConfig.SERVER.nukeBlockDamage.get() || IncomingConfig.SERVER.nukeFires.get() ? FlashShadows.of(level, d) : null;
        if (flash != null) shadows.add(flash);
        t[2] = System.nanoTime();
        // ground light during pulse, before wave: burned ground, scorch, fires (chunks collected by first work unit)
        scorches.add(new FlashScorch(d));
        blast.onDetonation(d, owner);
        t[3] = System.nanoTime();
        NuclearPrep.Handoff ready = prep.handOff(level, d, level.getGameTime());
        t[4] = System.nanoTime();
        try {
            onDetonation(level, d, ready);
        } finally {
            t[5] = System.nanoTime();
            if (NukeDiag.ON) Incoming.LOG.info("DIAG detonation #{} tick: pulse {} ms, shadows {} ms, scorch and front {} ms, hand-off {} ms, rest {} ms",
                    d.id(), (t[1] - t[0]) / 100_000 / 10.0, (t[2] - t[1]) / 100_000 / 10.0, (t[3] - t[2]) / 100_000 / 10.0, (t[4] - t[3]) / 100_000 / 10.0, (t[5] - t[4]) / 100_000 / 10.0);
        }
    }

    private void onDetonation(ServerLevel level, Detonation d, NuclearPrep.@Nullable Handoff ready) {
        long t0 = System.nanoTime();
        if (ready != null) {
            // prebuilt and on-site ruins identical: preparation fractures/applied ruins pass to detonation
            ready.ruins().used = level.getGameTime();
            ruins.put(d.id(), ready.ruins());
            scars.scanLoaded(d, ready.plans());
        }
        else scars.scanLoaded(d);
        // a burst nobody saw coming takes the same way, in the time its wave leaves
        ahead.add(new Ahead(d, ready != null ? ready.ahead() : new AheadChunks(ua.zentix.incoming.net.S2C.RuinAhead.sudden(d.id()))));
        if (NukeDiag.ON) Incoming.LOG.info("DIAG detonation #{}: scan loaded {} ms", d.id(), (System.nanoTime() - t0) / 100_000 / 10.0);
        // distant ground trace into DH LODs: beyond heavy zone (its LODs use ready-plan ruins), or all if unprepared
        FarLods.scorch(level, d, ready != null);
        if (d.surface() && IncomingConfig.SERVER.nukeCrater.get() && IncomingConfig.SERVER.nukeBlockDamage.get()
                && CraterModel.formsCrater(d.hobMetres(), d.yieldKt())) {
            craters.add(new CraterJob(d, 0));
            NuclearEvents.get(level).craterProgress(d.id(), 0, false);
        }
    }

    /**
     * Living entity enters the level ({@code EntityJoinLevelEvent}): loaded from disk — receives what detonations did at its
     * place while it was not in memory ({@link LateExposure}); spawned — marked as settled.
     */
    public void onEntityJoin(ServerLevel level, net.minecraft.world.entity.LivingEntity e, boolean fromDisk) {
        late.joined(level, e, fromDisk, pulses);
    }

    public void onChunkLoad(ServerLevel level, LevelChunk chunk) {
        // front LOD copy unnecessary: world supplies chunk ruins/LODs
        prep.loaded(chunk.getPos().toLong());
        NuclearEvents events = NuclearEvents.get(level);
        for (Detonation d : events.past()) scars.offer(chunk, d);
        for (Detonation d : events.detonations()) scars.offer(chunk, d);
        for (NuclearEvents.Cleared c : events.cleared()) if (ScarQueue.reached(chunk.getPos(), c)) scars.offer(chunk, c.detonation());
    }

    /** A chunk goes to disk: with its blocks final, preparation in flight may read it from there now. */
    public static void onChunkSave(net.neoforged.neoforge.event.level.ChunkDataEvent.Save e) {
        if (e.getLevel() instanceof ServerLevel level && level.hasData(ModAttachments.NUCLEAR_WORLD) && ua.zentix.incoming.util.DiskStatus.of(e.getData()).blocksFinal()) {
            get(level).prep.arrived(e.getChunk().getPos().toLong());
        }
    }

    public void onChunkUnload(ServerLevel level, LevelChunk chunk) {
        scars.drop(level, chunk.getPos());
        // unloaded chunk's background plans: snapshots differ from chunk that will reload
        for (RuinContext ctx : ruins.values()) ctx.forget(chunk.getPos().toLong());
        prep.forget(chunk.getPos().toLong());
    }

    /** Chunk sent to player (detonation summary: sent before ruins). */
    public void onChunkSent(ServerLevel level, LevelChunk chunk) {
        scars.sent(chunk.getPos().toLong(), level.getGameTime());
    }

    /** Withhold player chunk until wave-reached ruins applied ({@code PlayerChunkSenderMixin}). */
    public boolean withholds(ServerLevel level, long chunk) {
        return scars.withholds(chunk, level.getGameTime());
    }

    /** Ruins of this chunk are still to be written ({@link ScarQueue#coming}). */
    public boolean ruinsComing(long chunk) {
        return scars.coming(chunk);
    }

    /** This chunk is written down with its ruins, which come within seconds ({@link ScarQueue#savedWithRuins}). */
    public boolean savedWithRuins(ServerLevel level, long chunk) {
        // a frozen world's ruins do not come, its savings go on
        return level.tickRateManager().runsNormally() && scars.savedWithRuins(chunk, level.getGameTime());
    }

    /**
     * Whether players far away were already given this chunk's ruins, which the world is yet to apply: a copy of it as it still stands, only scorched or with its lamps out, would put the
     * houses up again in their far picture. It goes with the ruins.
     */
    public boolean shownRuined(long chunk) {
        return prep.shownRuined(chunk, scars);
    }

    /** Whether any chunks withheld (fast check). */
    public boolean mayWithhold() {
        return scars.mayWithhold();
    }

    /**
     * Server stop (leaving single-player): abandon all ruin work, preparation (disk reads, squares behind
     * wave), queues, background plans; stop/await background threads ({@link RuinWorkers#shutdown}):
     * after exit no ruin computation or retained memory. None of this saved anyway.
     * Release zone/preparation tickets here before vanilla unload loop (also removes all tickets except
     * {@code UNKNOWN}, but only within its loops, and does not stop disk reads/ruin tasks). Generation
     * already started by tickets then completed by {@link ua.zentix.incoming.util.StopDrain}.
     *
     * @return background threads stopped within deadline
     */
    public static boolean onServerStopping(net.minecraft.server.MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            if (!level.hasData(ModAttachments.NUCLEAR_WORLD)) continue;
            try {
                get(level).clear(level);
            } catch (RuntimeException e) {
                Incoming.LOG.error("Ruins: shutdown in {} failed with an exception", level.dimension().location(), e);
            }
        }
        return RuinWorkers.shutdown();
    }

    /**
     * An operator's clear ({@link NuclearEvents#clear} first): every queue stopped as by {@link #clear} except the hits
     * the fronts already queued on bodies and craft ({@link BlastFront#stopFronts}), which are still worked under the
     * budget (a body its light pulse had not yet reached takes the hit without it: the pulse queue stops with the rest);
     * then what the blasts already did resumes from saved state: unfinished craters of cleared detonations keep digging, chunks in memory
     * that their waves had reached are queued again, and the settlement pass takes their reached zones
     * ({@link RuinSettle}).
     */
    public void endAftermath(ServerLevel level) {
        NuclearEvents events = NuclearEvents.get(level);
        java.util.List<CraterJob> digging = new java.util.ArrayList<>();
        craters.removeIf(c -> events.cleared(c.detonation().id()) != null && digging.add(c));
        stopQueues(level);
        // bodies and craft the fronts already reached keep their hits (BlastFront#stopFronts)
        blast.stopFronts();
        craters.addAll(digging);
        for (net.minecraft.server.level.ChunkHolder holder : level.getChunkSource().chunkMap.getChunks()) {
            LevelChunk chunk = NuclearTickets.inMemory(level, holder.getPos().toLong());
            if (chunk == null) continue;
            for (NuclearEvents.Cleared c : events.cleared()) if (ScarQueue.reached(chunk.getPos(), c)) scars.offer(chunk, c.detonation());
        }
    }

    /** Cancel: queues stopped (destruction not restored). */
    public void clear(ServerLevel level) {
        stopQueues(level);
        blast.clear();
    }

    /**
     * Keep detonation {@code detonation}'s site ({@code radius} chunks around {@code centre}) loaded until its ruins
     * there are written ({@link ScarQueue#ruinsPendingAround}), then run {@code release}.
     */
    public void holdGroundUntilRuins(int detonation, ChunkPos centre, int radius, Runnable release) {
        groundHolds.add(new GroundHold(detonation, centre, radius, release));
    }

    private void releaseGround() {
        groundHolds.removeIf(g -> {
            if (scars.ruinsPendingAround(g.detonation(), g.centre(), g.radius())) return false;
            g.release().run();
            return true;
        });
    }

    /** Every queue but the blast fronts' stopped. */
    private void stopQueues(ServerLevel level) {
        groundHolds.forEach(g -> g.release().run());
        groundHolds.clear();
        // preparation before FarLods: copies return claimed requests there, to be removed with its queues
        settle.clear(level);
        prep.clear(level, scars);
        FarLods.get(level).clear(level);
        scars.clear(level);
        ahead.clear();
        ruins.values().forEach(RuinContext::cancelTasks);
        ruins.clear();
        pulses.clear();
        late.clear();
        shadows.clear();
        scorches.forEach(FlashScorch::cancel);
        scorches.clear();
        craters.forEach(c -> c.release(level));
        craters.clear();
        mobFallout.clear();
        releaseBuffers();
    }

    // ---------------------------------------------------------------- tick

    /**
     * Nuclear lane after pulse, shadows and front, earliest deadline first; the one place this order lives ({@link #tick},
     * GameTest {@code flashLayerBeatsABusyLane}). Returns {@link System#nanoTime} at each stage start and at the end.
     * <ol>
     * <li>{@code seenRuins} — ruins a player sees, due this tick, before the crater: its columns would take the whole lane
     * for seconds after a large ground burst, and the wave would pass intact chunks in view ({@link ScarQueue#workSeen}); in the first ticks of a burst the
     * burnt land in sight goes before them, the picture is white ({@link FlashScorch#workWhite});</li>
     * <li>{@code urgentFlash} — flash layers players see whose deadline is near ({@link FlashScorch#workUrgent}): ahead of
     * seen ruins due now, glass in view stayed whole 3 ticks after the wave (GameTest seenRuinsKeepUpWithCrater); after
     * craters and unseen ruins the layer got nothing until the wave (15 kt, full host pack: 904 of 915 chunks late);</li>
     * <li>{@code planAhead} — background plans for chunks in view whose wave is up to 15 s away ({@link ScarQueue#planAhead}):
     * after the layers due now, before the craters, which would push them back into the last second before the wave;</li>
     * <li>{@code craters}, then {@code ruins} — unseen ruins;</li>
     * <li>{@code flash} — the rest of each flash layer on what wave-reached ruins leave: when the front crosses many chunks
     * per tick, distant layers ahead delayed front ruins for ticks (25 tick units to layers, none to ruins). A wave-reached
     * layer is unnecessary: ruins apply everything (built from the pre-flash world). Detonations progress independently.</li>
     * </ol>
     */
    public static long[] afterFront(Runnable seenRuins, Runnable urgentFlash, Runnable planAhead, Runnable craters, Runnable ruins, Runnable flash) {
        long[] at = new long[7];
        at[0] = System.nanoTime();
        seenRuins.run();
        at[1] = System.nanoTime();
        urgentFlash.run();
        at[2] = System.nanoTime();
        planAhead.run();
        at[3] = System.nanoTime();
        craters.run();
        at[4] = System.nanoTime();
        ruins.run();
        at[5] = System.nanoTime();
        flash.run();
        at[6] = System.nanoTime();
        return at;
    }

    /** @param clock server-tick budget, shared across dimensions (already started) */
    public void tick(ServerLevel level, WorkClock clock) {
        long now = level.getGameTime();
        NuclearEvents events = NuclearEvents.get(level);
        if (!restored) restore(events);
        sweepRuins(now);
        releaseGround();
        // background plans: stuck ones fall back to server thread; active threads follow server tick
        for (RuinContext ctx : ruins.values()) ctx.expire(now);
        RuinWorkers.adapt(level.getServer());
        // light before wave: faster; wave-killed bodies already received pulse
        long pulseStart = System.nanoTime();
        while (!pulses.isEmpty()) {
            PulseJob job = pulses.getFirst();
            try {
                if (!job.work(level, clock)) break;
            } catch (RuntimeException e) {
                Incoming.LOG.error("Thermal pulse of detonation #{} failed with an exception; dropped", job.detonation().id(), e);
            }
            pulses.removeFirst();
        }
        // bodies loaded after the pulse or the front passed their place: before the front and ruins of this tick
        try {
            late.work(level, clock, pulses);
        } catch (RuntimeException e) {
            Incoming.LOG.error("Late nuclear exposure failed with an exception; queue dropped", e);
            late.clear();
        }
        // flash silhouettes after pulse (damage more important than visuals), before wave: ruins at body position do not await them
        while (!shadows.isEmpty()) {
            FlashShadows job = shadows.getFirst();
            try {
                if (!job.work(level, clock)) break;
            } catch (RuntimeException e) {
                Incoming.LOG.error("Flash shadows of detonation #{} failed with an exception; dropped", job.detonation().id(), e);
            }
            shadows.removeFirst();
        }
        long frontStart = System.nanoTime();
        lastPulseNanos = frontStart - pulseStart;
        try {
            blast.advance(level, events.detonations(), now);
            if (!holdFrontHits) blast.work(level, clock, id -> pulses.stream().noneMatch(p -> p.detonation().id() == id));
        } catch (RuntimeException e) {
            // retain front reach, otherwise everyone inside hit again
            Incoming.LOG.error("Blast wave on entities failed with an exception; queued hits dropped", e);
            blast.dropHits();
        }
        lastFrontNanos = System.nanoTime() - frontStart;
        if (now % 1200 == 0) scars.retainBudgets(events);
        long[] at = afterFront(() -> {
            for (FlashScorch job : scorches) {
                try {
                    job.workWhite(level, now, clock);
                } catch (RuntimeException e) {
                    Incoming.LOG.error("Flash scorch of detonation #{} failed with an exception (white pass)", job.detonation().id(), e);
                }
            }
            scars.workSeen(level, now, clock);
        }, () -> {
            for (FlashScorch job : scorches) {
                try {
                    job.workUrgent(level, now, clock);
                } catch (RuntimeException e) {
                    Incoming.LOG.error("Flash scorch of detonation #{} failed with an exception (urgent pass)", job.detonation().id(), e);
                }
            }
        }, () -> scars.planAhead(level, now, clock), () -> digCraters(level, events, clock), () -> scars.work(level, now, clock), () -> {
            for (java.util.Iterator<FlashScorch> it = scorches.iterator(); it.hasNext(); ) {
                FlashScorch job = it.next();
                try {
                    if (job.work(level, now, clock)) it.remove();
                } catch (RuntimeException e) {
                    Incoming.LOG.error("Flash scorch of detonation #{} failed with an exception; dropped (the wave brings it with the ruins)",
                            job.detonation().id(), e);
                    job.cancel();
                    it.remove();
                }
            }
        });
        lastCraterNanos = at[4] - at[3];
        lastScarNanos = at[1] - at[0] + at[3] - at[2] + at[5] - at[4];
        long urgentNanos = at[2] - at[1];
        long prepStart = System.nanoTime();
        lastScorchNanos = prepStart - at[5] + urgentNanos;
        // prebuilt ruins use remaining budget: already traveling wave matters more
        try {
            prep.tick(level, events, scars, clock);
        } catch (RuntimeException e) {
            Incoming.LOG.error("Ruin preparation failed with an exception; dropped", e);
            prep.clear(level, scars);
        }
        sendAhead(level, now, clock);
        long falloutStart = System.nanoTime();
        lastPrepNanos = falloutStart - prepStart;
        try {
            mobFallout.work(level, events.falloutSources(), clock);
        } catch (RuntimeException e) {
            Incoming.LOG.error("Mob fallout failed with an exception; pass reset", e);
            mobFallout.clear();
        }
        long settleStart = System.nanoTime();
        lastFalloutNanos = settleStart - falloutStart;
        trimKept(events, clock);
        settle.work(level, events, clock);
        lastSettleNanos = System.nanoTime() - settleStart;
        // from launch to the last settled chunk: ruins and settlement change blocks through the world; conventional
        // impact work too (blasts, collapse falls)
        boolean impacts = level.hasData(ua.zentix.incoming.registry.ModAttachments.STRIKE_WORLD)
                && !ua.zentix.incoming.strike.StrikeWorld.get(level).idle();
        NuclearTickets.holdOrigin(level, ua.zentix.incoming.compat.SableTerrain.present() && (busy() || !events.scheduled().isEmpty() || impacts));
    }

    /** Chunks the waves have still to reach, to those who will see them ({@link AheadChunks}). */
    private void sendAhead(ServerLevel level, long now, WorkClock clock) {
        ahead.removeIf(a -> now > a.last);
        for (Ahead a : ahead) {
            RuinContext ctx = ruins.get(a.d.id());
            if (ctx != null) a.chunks.tick(level, a.d, now, true, c -> scars.planned(ctx, a.d, c), now, clock);
        }
    }

    /**
     * Crater jobs in turn while budget permits. A failed crater removed alone (with tickets);
     * saved progress remains, so restart resumes digging from same chunk.
     */
    private void digCraters(ServerLevel level, NuclearEvents events, WorkClock clock) {
        while (!craters.isEmpty() && clock.canStart()) {
            CraterJob job = craters.getFirst();
            CraterJob.Step s;
            long u0 = clock.begin();
            try {
                s = job.step(level, level.random);
            } catch (RuntimeException e) {
                Incoming.LOG.error("Crater of detonation #{} failed with an exception; dropped", job.detonation().id(), e);
                job.release(level);
                craters.removeFirst();
                continue;
            } finally {
                clock.end(u0);
            }
            events.craterProgress(job.detonation().id(), job.progress(), s == CraterJob.Step.DONE);
            double[] ground = job.surveyedGround();
            if (s != CraterJob.Step.DONE && ground != null) events.craterGround(job.detonation().id(), ground);
            if (s == CraterJob.Step.DONE) craters.removeFirst();
            else if (s == CraterJob.Step.WAIT) break;
        }
    }

    /** After world load: resume unfinished craters from stopped chunk. */
    private void restore(NuclearEvents events) {
        restored = true;
        // a crater keeps digging after its detonation is forgotten (NuclearEvents.prune) or cleared (NuclearEvents.clear)
        events.craters().forEach((id, done) -> java.util.stream.Stream.of(events.detonations().stream(), events.past().stream(),
                        events.cleared().stream().map(NuclearEvents.Cleared::detonation)).flatMap(x -> x)
                .filter(d -> d.id() == id).findFirst().ifPresent(d -> craters.add(new CraterJob(d, done, events.craterGround(id)))));
    }
}
