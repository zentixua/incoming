package ua.zentix.incoming.warhead;

import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SeededContainerLoot;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.claim.Claims;
import ua.zentix.incoming.api.ClaimQuery;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.compat.SubLevels;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.world.ColumnScar;
import ua.zentix.incoming.nuclear.world.StrikeRemovals;
import ua.zentix.incoming.nuclear.world.StrikeSupport;
import ua.zentix.incoming.strike.ImpactCost;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.incoming.work.UnitQueue;
import ua.zentix.incoming.work.WorkScheduler;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * What a conventional strike's blast left without support falls: the nuclear ruin support law ({@code Collapse}, via
 * {@link StrikeSupport}) over the blocks the strike's explosions removed ({@link BlastArea#removedAt}). A missile through
 * a tower's lower floors brings down what those floors held; a hole that every block above still spans stands.
 * <p>
 * Impact work after the strike's explosions: with one of the server's solve slots ({@link StrikeSupport#tryReserve}),
 * snapshots of the chunks within {@link StrikeSupport#REACH} of a removal and their neighbors in timed portions; the
 * solve on a background worker; then the fall (its own job, {@link Fall}, queued when the solve starts) in timed
 * portions ({@link #PORTION_NANOS}, at least one block): claim handlers may keep positions
 * ({@code ExplosionEvent.Detonate} events attributed to the strike, {@link #OFFER_UNIT} positions each; a kept
 * load-bearing block cancels the fall); blocks changed since the snapshot stay; writes only
 * where the chunk and its neighbors are ready and never into the Sable plot grid; a block that holds items is removed
 * as the game removes a broken block, so its contents come out ({@link #remove}). The rubble share falls as vanilla falling blocks while the strike's falling limit has room ({@link CraterFalls}),
 * otherwise lands at once where it would come to rest, spread around its column by fall height
 * ({@link StrikeSupport#spread}). Collapse dust and rumble: one {@link S2C.Collapse} for the fallen material.
 * <p>
 * Cost per strike is bounded by what its blast reached (removal count, chunks within reach); a salvo adds jobs to the
 * impact lane's budget, never more per tick.
 */
final class StrikeCollapse implements UnitQueue.Job {
    /** Snapshot, fall and landing portion: continue while shorter, as the explosion's block portions ({@link StagedExplosion}). */
    static final long PORTION_NANOS = 5_000_000;
    /** Vanilla falling-block gravity and drag per tick ({@code FallingBlockEntity.tick}). */
    private static final double GRAVITY = 0.04, DRAG = 0.98;

    /** Replans after the world changed under a plan ({@link #replan}): a support built while it was solved or fell. */
    static final int MAX_REPLANS = 2;

    private final BlastArea area;
    private final List<StagedExplosion> after;
    private final Vec3 centre;
    /** Positions taken as removed (the strike's; for a replan also what the earlier plan dropped) and their states before. */
    private final it.unimi.dsi.fastutil.longs.LongArrayList removedAt;
    private final List<BlockState> removedWas;
    /** Replans before this plan. */
    private final int replans;
    /** This collapse and its replans: measurement shared by the chain. */
    final Stats stats;
    /** What this plan dropped, for a replan ({@link #replan}). */
    private final it.unimi.dsi.fastutil.longs.LongArrayList droppedAt = new it.unimi.dsi.fastutil.longs.LongArrayList();
    private final List<BlockState> droppedWas = new ArrayList<>();
    @Nullable
    private StrikeSupport support;
    /** Snapshots done and the solve started: {@link Fall} holds it now. */
    private boolean handedOver;
    @Nullable
    private StrikeSupport.Result result;
    /** Positions claim handlers kept ({@link #prepare}). */
    private LongOpenHashSet kept = new LongOpenHashSet();
    /** Preparation cursors: removals checked for a support built back, fall positions offered to claim handlers. */
    @Nullable
    private LongIterator holes, beside;
    private int offered, peerWindow, peerSource, peerOffered;
    private boolean claimsChanged;
    private boolean prepared;
    private int next, nextFluid;
    private @Nullable Long2ObjectLinkedOpenHashMap<Dust> sharedDust;
    /** Rubble that lands without a live falling block: source and state. */
    private final List<Landing> landings = new ArrayList<>();
    private int landed;
    /** Tests: portion clock (null: impact lane clock). */
    @Nullable
    LongSupplier clock;
    /** Tests: runs once when the solve is in, before preparation (a world change between solve and fall). */
    @Nullable
    Runnable beforeFall;
    /**
     * Measurement of a collapse and its replans: blocks dropped, falling entities, rubble placed at once, positions changed
     * since the snapshot or kept by claims or unready chunks, chunks solved, fall portions and the largest one (blocks),
     * replans and what plans found stale had dropped by then; every job of the chain ended (tests).
     */
    static final class Stats {
        int dropped, live, direct, placed, changed, solved, portions, largestPortion, replans, droppedByStale;
        boolean finished;
        /** Jobs of the chain not yet ended. */
        private int open;
    }

    private record Landing(BlockPos from, BlockState state) {}

    /** Least mean fall a collapse reports, m: above 0, which marks subsidence ({@link S2C.Collapse#fall}). */
    static final double FALL_MIN = 0.5;

    /** Material this fall removed in one chunk, with how far it fell. Other falls can consume candidates between portions. */
    private static final class Dust {
        private final Reference2IntOpenHashMap<BlockState> kinds = new Reference2IntOpenHashMap<>();
        private int blocks, bottom = Integer.MAX_VALUE, most;
        private double x, z, fell;
        private @Nullable BlockState common;

        void add(BlockPos p, BlockState state, int fall) {
            blocks++;
            x += p.getX() + 0.5;
            fell += fall;
            z += p.getZ() + 0.5;
            bottom = Math.min(bottom, p.getY());
            int count = kinds.addTo(state, 1) + 1;
            if (count > most) {
                most = count;
                common = state;
            }
        }
    }

    StrikeCollapse(BlastArea area, List<StagedExplosion> after, Vec3 centre) {
        this(area, after, centre, area.removedAt(), area.removedWas(), 0, new Stats());
    }

    private StrikeCollapse(BlastArea area, List<StagedExplosion> after, Vec3 centre, it.unimi.dsi.fastutil.longs.LongArrayList removedAt,
                           List<BlockState> removedWas, int replans, Stats stats) {
        this.area = area.retain();
        this.after = after;
        this.centre = centre;
        this.removedAt = removedAt;
        this.removedWas = removedWas;
        this.replans = replans;
        this.stats = stats;
        stats.open++;
    }

    /** One job of the chain ended; the last sets {@link Stats#finished}. */
    private void closed() {
        if (--stats.open == 0) stats.finished = true;
    }

    /** Queue the collapse of a strike whose explosions are {@code after}, holding {@code area}. */
    static StrikeCollapse queue(ServerLevel level, BlastArea area, List<StagedExplosion> after, Vec3 centre) {
        StrikeCollapse job = new StrikeCollapse(area, after, centre);
        StrikeWorld.get(level).impacts().add(level, job);
        return job;
    }

    /** Area ready and a solve slot held (the explosions are done: their removals are final). */
    @Override
    public boolean ready(ServerLevel level) {
        // the cheap slot test first: a backlog of waiting collapses costs no area readiness scans
        if (support == null && !removedAt.isEmpty() && !StrikeSupport.slotFree()) return false;
        if (!area.ready(level)) return false;
        if (support == null) {
            if (removedAt.isEmpty() || !area.rules().blockDamage()) return true;
            // the slot first: a waiting collapse holds nothing but its strike area
            if (!StrikeSupport.tryReserve()) return false;
            support = new StrikeSupport(level, removedAt, removedWas, area.collapseSource());
            // the fall's writes need the Sable origin chunk loaded (Fall#ready): requested now, loaded while this solves
            if (ua.zentix.incoming.compat.SableTerrain.present()) ua.zentix.incoming.nuclear.world.NuclearTickets.holdOrigin(level, true);
        }
        return true;
    }

    @Override
    public boolean dynamicReadiness() {
        return true;
    }

    @Override
    public boolean blocked() {
        return Warheads.pending(after);
    }

    @Override
    public int unitKind() {
        return ImpactCost.Kind.COLLAPSE.ordinal();
    }

    /**
     * Snapshot units; the last one starts the solve and hands over to {@link Fall}, a job queued then: its wait for the
     * solve counts from that moment ({@link UnitQueue#GIVE_UP_TICKS} from queueing), not from the strike.
     */
    @Override
    public boolean step(ServerLevel level) {
        if (support == null) return false;
        long t0 = System.nanoTime();
        support.snapshot(watch(level), PORTION_NANOS);
        // counted: blocks fallen; a snapshot unit drops none
        area.record(level, ImpactCost.Kind.COLLAPSE, System.nanoTime() - t0, 0);
        if (!support.started()) return true;
        StrikeWorld.get(level).impacts().add(level, new Fall());
        handedOver = true;
        return false;
    }

    @Override
    public void end(ServerLevel level) {
        if (!handedOver) {
            if (support != null) support.cancel();
            closed();
        }
        area.release(level);
    }

    @Override
    public String describe() {
        return "Collapse at " + BlockPos.containing(centre).toShortString();
    }

    private LongSupplier watch(ServerLevel level) {
        return clock != null ? clock : WorkScheduler.impactClock(level.getServer()).sampler();
    }

    /** The fall: waits for the solve, then removal and landing portions. Holds the strike area. */
    private final class Fall implements UnitQueue.Job {
        Fall() {
            area.retain();
        }

        @Override
        public boolean ready(ServerLevel level) {
            return support.done() && area.ready(level) && originReady(level);
        }

        @Override
        public boolean dynamicReadiness() {
            return true;
        }

        @Override
        public int unitKind() {
            return ImpactCost.Kind.COLLAPSE.ordinal();
        }

        @Override
        public boolean step(ServerLevel level) {
            long t0 = System.nanoTime();
            int n = 0;
            boolean more;
            if (!prepared) {
                prepare(level);
                more = true;
            } else if (next < result.at().length) {
                n = fall(level);
                more = true;
            } else if (sharedDust != null && !sharedDust.isEmpty()) {
                LongSupplier watch = watch(level);
                announceShared(level, watch, watch.getAsLong());
                more = true;
            } else if (nextFluid < result.fluidTicks().length) {
                fluid(level);
                more = true;
            } else {
                n = land(level);
                more = landed < landings.size();
            }
            area.record(level, ImpactCost.Kind.COLLAPSE, System.nanoTime() - t0, n);
            return more;
        }

        @Override
        public void end(ServerLevel level) {
            support.cancel();
            if (Incoming.LOG.isDebugEnabled()) {
                Incoming.LOG.debug("Collapse at {}: recorded removals with peers {}, chunks {}, solved {}, fell {} (falling {}, landed at once {}), stayed {}, replans {}",
                        BlockPos.containing(centre).toShortString(), support.recordedRemovals(), support.chunks(), stats.solved, stats.dropped,
                        stats.live, stats.placed, stats.changed, stats.replans);
            }
            area.release(level);
            closed();
        }

        @Override
        public String describe() {
            return "Collapse fall at " + BlockPos.containing(centre).toShortString();
        }
    }

    /** Fall positions per claim-handler event ({@link #prepare}): handlers visit each, as for a blast's own list. */
    static final int OFFER_UNIT = 1024;

    /**
     * Solve arrived (ordered on the worker), in timed portions: abandoned if a removal the solve used holds a
     * load-bearing block again; claim handlers keep their positions ({@link #OFFER_UNIT} a unit).
     */
    private void prepare(ServerLevel level) {
        if (result == null && beforeFall != null) {
            Runnable r = beforeFall;
            beforeFall = null;
            r.run();
        }
        if (result == null) {
            try {
                result = support.result();
            } catch (Exception e) {
                Incoming.LOG.warn("Collapse at {} failed: {}", BlockPos.containing(centre).toShortString(), e.toString());
                result = null;
            }
            if (result == null || result.at().length == 0) {
                result = emptyResult();
                prepared = true;
                support.releaseCapture();
                return;
            }
            stats.solved += result.solved();
            holes = result.lostPositions().iterator();
            beside = result.watch().iterator();
            if (sharedDust == null && !result.peerClaims().isEmpty()) sharedDust = new Long2ObjectLinkedOpenHashMap<>();
        }
        LongSupplier watch = watch(level);
        long start = watch.getAsLong();
        // a support built back into the hole while the solve ran: the plan no longer describes the world
        for (int i = 0; holes.hasNext(); i++) {
            BlockPos at = BlockPos.of(holes.nextLong());
            BlockState now;
            if (Terrain.ready(level, at) && holds(level, at.asLong(), now = level.getBlockState(at))) {
                // the solve decides again whether what it holds up still lacks support
                replan(level, refilled(at, now));
                prepared = true;
                return;
            }
            if ((i & 63) == 63 && watch.getAsLong() - start >= PORTION_NANOS) return;
        }
        // a support built beside what falls while the solve ran: found before anything falls, not when the fall order
        // first reaches a block next to it (by then the blocks before it in that order are down)
        for (int i = 0; beside.hasNext(); i++) {
            BlockPos at = BlockPos.of(beside.nextLong());
            BlockState now;
            if (Terrain.ready(level, at) && holds(level, at.asLong(), now = level.getBlockState(at))) {
                replan(level, "a support beside the plan at " + at.toShortString() + " (" + name(now) + ")");
                prepared = true;
                return;
            }
            if ((i & 63) == 63 && watch.getAsLong() - start >= PORTION_NANOS) return;
        }
        long[] all = result.at();
        if (offered < all.length) {
            // protection (claims) as for the blast itself: handlers filter the positions of an explosion's Detonate; a
            // zero-radius explosion without entities, so no handler reads it as a new blast (blackout, damage)
            int end = Math.min(all.length, offered + OFFER_UNIT);
            StrikeRemovals.Source source = area.collapseSource();
            Explosion e = source != null ? source.explosion(level)
                    : after.getFirst().attributed(level, centre);
            BlockPos protectedBlock = protectedBearing(level, e, null, offered, end, true);
            if (protectedBlock != null) {
                Incoming.LOG.info("Collapse at {} kept standing: claim protection keeps load-bearing {}",
                        BlockPos.containing(centre).toShortString(), protectedBlock.toShortString());
                result = emptyResult();
                prepared = true;
                support.releaseCapture();
                return;
            }
            offered = end;
            if (offered < all.length || !result.peerClaims().isEmpty()) return;
        }
        if (peerWindow < result.peerClaims().size()) {
            StrikeSupport.PeerClaims peer = result.peerClaims().get(peerWindow);
            int end = Math.min(peer.indices().length, peerOffered + OFFER_UNIT);
            StrikeRemovals.Source source = peer.sources().get(peerSource);
            if (!support.excludedPeer(source)) {
                Explosion e = source.explosion(level);
                BlockPos protectedBlock = protectedBearing(level, e, peer.indices(), peerOffered, end, false);
                if (protectedBlock == null && end < peer.indices().length) {
                    peerOffered = end;
                    return;
                }
                if (protectedBlock != null) {
                    claimsChanged |= support.excludePeer(source);
                    Incoming.LOG.info("Collapse at {} excludes peer at {}: claim protection keeps load-bearing {}",
                            BlockPos.containing(centre).toShortString(), BlockPos.containing(e.center()).toShortString(),
                            protectedBlock.toShortString());
                }
            }
            peerOffered = 0;
            if (++peerSource < peer.sources().size()) return;
            peerSource = 0;
            if (++peerWindow < result.peerClaims().size()) return;
        }
        if (claimsChanged) {
            claimsChanged = false;
            offered = peerWindow = peerSource = peerOffered = 0;
            kept = new LongOpenHashSet();
            result = null;
            support.retryClaims();
            return;
        }
        prepared = true;
        support.releaseCapture();
        if (sharedDust == null) announce(level, result.base(), result.fall(), result.common(), result.mass());
    }

    /** Each local cloud starts over its chunk's fallen material. Packet fan-out shares the fall deadline. */
    private void announceShared(ServerLevel level, LongSupplier watch, long start) {
        while (!sharedDust.isEmpty()) {
            Dust dust = sharedDust.removeFirst();
            announce(level, new Vec3(dust.x / dust.blocks, dust.bottom, dust.z / dust.blocks), dust.fell / dust.blocks, dust.common,
                    dust.blocks);
            if (watch.getAsLong() - start >= PORTION_NANOS) return;
        }
    }

    /**
     * Dust and sound of the fallen material: a block of wall or floor stands for {@link StrikeSupport#MATERIAL} m³ of real
     * material, falling {@code fall} m on average (at least the half metre the clatter law takes for material falling at all).
     */
    private void announce(ServerLevel level, @Nullable Vec3 base, double fall, @Nullable BlockState common, int mass) {
        if (base != null) {
            GroundMaterial m = common == null ? null : GroundMaterial.of(common);
            ua.zentix.incoming.strike.StrikeClouds.send(level, base, IncomingConfig.SERVER.farRange.get(),
                    new S2C.Collapse(base, (m == null ? GroundMaterial.BRICK : m).ordinal(), (float) (mass * StrikeSupport.MATERIAL),
                            (float) Math.max(FALL_MIN, fall)));
        }
    }

    /**
     * Keep decorative blocks directly and return the first protected bearing block for a support-based retry. In the
     * strike's {@code own} context a chunk its real explosion's claim handlers denied stays denied ({@link BlastArea#claims}).
     */
    private @Nullable BlockPos protectedBearing(ServerLevel level, Explosion e, @Nullable int[] indices, int from, int end, boolean own) {
        long[] all = result.at();
        // asked through Claims (centre and readiness guards); a position in a chunk not in memory is not asked and not
        // protected: the fall skips it unwritten (writable), so it must not stop the collapse as a protected bearing block
        long[] ask = new long[end - from];
        int n = 0;
        for (int i = from; i < end; i++) {
            long at = all[indices == null ? i : indices[i]];
            if (Terrain.ready(level, BlockPos.getX(at) >> 4, BlockPos.getZ(at) >> 4)) ask[n++] = at;
        }
        ClaimQuery q = e instanceof ClaimQuery c ? c : new ClaimQuery(level, e.getDirectSourceEntity(), null, e.center());
        LongOpenHashSet refused = new LongOpenHashSet();
        if (n > 0) Claims.offer(level, q, ask, 0, n, refused::add, false);
        for (int i = from; i < end; i++) {
            int index = indices == null ? i : indices[i];
            long at = all[index];
            if (!refused.contains(at) && !(own && area.claims().denied(ChunkPos.asLong(BlockPos.getX(at) >> 4, BlockPos.getZ(at) >> 4)))) continue;
            if (StrikeSupport.bearing(result.was()[index])) return BlockPos.of(at);
            kept.add(at);
        }
        return null;
    }

    private static StrikeSupport.Result emptyResult() {
        return StrikeSupport.Result.EMPTY;
    }

    /**
     * The world changed under this plan before it was done (a support built back into a hole or beside what falls, while
     * it was solved or fell): what is left of it is dropped, and a new plan over the strike's removals and what this one
     * dropped decides again from fresh snapshots, at most {@link #MAX_REPLANS} times (then the rest stays standing).
     */
    private void replan(ServerLevel level, String why) {
        result = emptyResult();
        next = 0;
        stats.droppedByStale += droppedAt.size();
        String at = BlockPos.containing(centre).toShortString();
        if (replans >= MAX_REPLANS) {
            Incoming.LOG.info("Collapse at {} stopped: {} after {} replans", at, why, replans);
            return;
        }
        Incoming.LOG.info("Collapse at {} replanned: {}", at, why);
        stats.replans++;
        it.unimi.dsi.fastutil.longs.LongArrayList removals = new it.unimi.dsi.fastutil.longs.LongArrayList(removedAt);
        List<BlockState> states = new ArrayList<>(removedWas);
        removals.addAll(droppedAt);
        states.addAll(droppedWas);
        StrikeCollapse again = new StrikeCollapse(area, after, centre, removals, states, replans + 1, stats);
        again.clock = clock;
        StrikeWorld.get(level).impacts().add(level, again);
    }

    /**
     * A load-bearing block now beside {@code p} where the solve saw none ({@link StrikeSupport.Result#watch}) or in one of
     * the holes it took as lost: the plan no longer describes what holds {@code p}. Strike rubble that came to rest there
     * ({@link ua.zentix.incoming.nuclear.world.StrikeRemovals#looseRubble}) is no such block. Its chunk and neighbours are ready
     * ({@link #writable}).
     */
    private @Nullable String stale(ServerLevel level, BlockPos p, BlockPos.MutableBlockPos m) {
        it.unimi.dsi.fastutil.longs.LongSet watch = result.watch(), lost = result.lostPositions();
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            m.setWithOffset(p, d);
            long q = m.asLong();
            if (!watch.contains(q) && !lost.contains(q)) continue;
            BlockState now = level.getBlockState(m);
            if (!holds(level, q, now)) continue;
            return lost.contains(q) ? refilled(m, now) : "a support beside " + p.toShortString() + " (" + name(now) + ")";
        }
        return null;
    }

    /**
     * A block at {@code at} that holds up what the plan drops: load-bearing, and not strike rubble that came to rest there
     * (loose rubble of this strike's or a peer's, {@link ua.zentix.incoming.nuclear.world.StrikeRemovals#looseRubble}).
     */
    private static boolean holds(ServerLevel level, long at, BlockState st) {
        return StrikeSupport.bearing(st) && !StrikeWorld.get(level).collapseRemovals().looseRubble(at, st);
    }

    private String refilled(BlockPos at, BlockState now) {
        return (support.peerLoss(at.asLong()) ? "a peer removal refilled at " : "a removed block is back at ") + at.toShortString() + " (" + name(now) + ")";
    }

    private static String name(BlockState st) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock()).toString();
    }

    /** Sable reads block-entity shapes at the origin on a block change: the fall writes once that chunk is loaded. */
    private static boolean originReady(ServerLevel level) {
        return !ua.zentix.incoming.compat.SableTerrain.present() || level.getChunkSource().getChunkNow(0, 0) != null;
    }

    /** Timed portion of the fall. */
    private int fall(ServerLevel level) {
        LongSupplier watch = watch(level);
        long start = watch.getAsLong();
        int n = 0;
        CraterFalls falls = CraterFalls.get(level);
        Long2BooleanOpenHashMap safe = new Long2BooleanOpenHashMap();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        long[] at = result.at();
        while (next < at.length) {
            int i = next++;
            BlockPos p = BlockPos.of(at[i]);
            BlockState st = result.was()[i];
            String stale;
            if (kept.contains(at[i]) || !writable(level, p.getX(), p.getZ(), safe) || level.getBlockState(p) != st
                    || modded(st) && !Terrain.readyAround(level, Vec3.atCenterOf(p), 16 * StrikeSupport.MODDED_REACH)) {
                stats.changed++;
            } else if ((stale = stale(level, p, m)) != null) {
                replan(level, stale);
                break;
            } else {
                boolean item = remove(level, p, st, result.to()[i]);
                if (sharedDust != null && StrikeSupport.bearing(st)) {
                    long chunk = ChunkPos.asLong(p.getX() >> 4, p.getZ() >> 4);
                    // removed bottom-up: what it falls onto now is where it comes to rest
                    sharedDust.computeIfAbsent(chunk, key -> new Dust()).add(p, st, p.getY() - rest(level, p.getX(), p.getY(), p.getZ(), m) - 1);
                }
                droppedAt.add(at[i]);
                droppedWas.add(st);
                StrikeRemovals.Source source = area.collapseSource();
                if (source != null) source.record(at[i], st);
                stats.dropped++;
                n++;
                BlockState rubble = item ? null : result.rubble()[i];
                if (rubble != null) fallFrom(level, p, rubble, falls, m);
                // strike rubble that came to rest on it after the snapshot (the plan never saw it) comes down with it
                StrikeRemovals removals = StrikeWorld.get(level).collapseRemovals();
                for (BlockPos up = p.above(); up.getY() < level.getMaxBuildHeight(); up = up.above()) {
                    BlockState on = level.getBlockState(up);
                    if (!removals.looseRubble(up.asLong(), on)) break;
                    removals.forget(up.asLong());
                    ColumnScar.replace(level, up, on, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                    fallFrom(level, up, on, falls, m);
                }
            }
            if (watch.getAsLong() - start >= PORTION_NANOS) break;
        }
        if (n > 0) {
            stats.portions++;
            stats.largestPortion = Math.max(stats.largestPortion, n);
        }
        if (next >= result.at().length && sharedDust != null && !sharedDust.isEmpty()
                && watch.getAsLong() - start < PORTION_NANOS) announceShared(level, watch, start);
        return n;
    }

    /** Rubble {@code rubble} comes down from {@code from} (already empty): a live falling block while there is room, else directly. */
    private void fallFrom(ServerLevel level, BlockPos from, BlockState rubble, CraterFalls falls, BlockPos.MutableBlockPos m) {
        if (falls.room(level, from)) drop(level, from, rubble, m);
        else {
            landings.add(new Landing(from, rubble));
            stats.direct++;
        }
    }

    /** Fluid beside what fell flows: scheduled ticks, in timed portions. */
    private void fluid(ServerLevel level) {
        LongSupplier watch = watch(level);
        long start = watch.getAsLong();
        long[] ticks = result.fluidTicks();
        while (nextFluid < ticks.length) {
            BlockPos p = BlockPos.of(ticks[nextFluid++]);
            if (Terrain.ready(level, p)) {
                FluidState f = level.getFluidState(p);
                if (!f.isEmpty()) level.scheduleTick(p, f.getType(), f.getType().getTickDelay(level));
            }
            if (watch.getAsLong() - start >= PORTION_NANOS) break;
        }
    }

    /**
     * A write at column {@code x, z} touches only loaded chunks: its chunk and all eight neighbors ready (a block change
     * reads its neighbors; Sable's change hook too), and not the Sable plot grid (craft blocks are not the world).
     */
    private static boolean writable(ServerLevel level, int x, int z, Long2BooleanOpenHashMap cache) {
        long c = ChunkPos.asLong(x >> 4, z >> 4);
        if (cache.containsKey(c)) return cache.get(c);
        boolean ok = Terrain.neighbourhoodReady(level, x >> 4, z >> 4) && !SubLevels.inPlotGrid(level, new ChunkPos(c));
        cache.put(c, ok);
        return ok;
    }

    /**
     * Remove a fallen block as the game removes a broken one, so nothing it holds is lost: a block that keeps its drops
     * ({@link StrikeSupport#keepsDrops}: a block entity, or an inventory through the loader's item-handler capability)
     * drops as a vanilla explosion drops it ({@link Block#dropResources} with its block entity: a shulker box keeps its contents in the item), then the
     * block's own removal ({@code onRemove}) spills what it keeps inside: a chest's contents, a Create vault's or depot's,
     * a jukebox's disc. Nothing is cleared first (the nuclear ruins clear, {@link ColumnScar#replace}). An unopened loot
     * container drops with its loot unrolled ({@link #dropWithLoot}).
     *
     * @return the block dropped as an item (it lands as no rubble then)
     */
    private static boolean remove(ServerLevel level, BlockPos p, BlockState st, BlockState to) {
        boolean item = false;
        BlockEntity be = st.hasBlockEntity() ? level.getBlockEntity(p) : null;
        if (StrikeSupport.keepsDrops(level, p, st, be)) {
            if (be instanceof RandomizableContainerBlockEntity r && r.getLootTable() != null) dropWithLoot(level, p, st, r);
            else Block.dropResources(st, level, p, be);
            item = true;
        }
        ColumnScar.replaceKeeping(level, p, st, to);
        return item;
    }

    /**
     * An unopened loot container (a village or ruin chest, barrel, dispenser) drops as {@link Block#dropResources} drops
     * it, drop event included, its own item carrying the unrolled table and seed ({@code container_loot}, which
     * {@link RandomizableContainerBlockEntity} restores when placed): placed and opened, it rolls them then. Rolling here
     * reads structures for explorer maps, hundreds of ms in one fall portion. Other loot containers (a decorated pot
     * restores no {@code container_loot}) drop as usual and their {@code onRemove} rolls the loot, as a hand break does;
     * so does a chest whose drops a mod's {@link BlockDropsEvent} listener cancelled. With {@code doTileDrops} off the
     * table is dropped unrolled (no roll inside the fall).
     */
    private static void dropWithLoot(ServerLevel level, BlockPos p, BlockState st, RandomizableContainerBlockEntity be) {
        if (!level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) {
            Block.dropResources(st, level, p, be);
            be.setLootTable(null);
            return;
        }
        SeededContainerLoot loot = new SeededContainerLoot(be.getLootTable(), be.getLootTableSeed());
        boolean carried = false;
        List<ItemEntity> drops = new ArrayList<>();
        for (ItemStack stack : Block.getDrops(st, level, p, be)) {
            if (stack.isEmpty()) continue;
            if (!carried && stack.is(st.getBlock().asItem())) {
                if (!stack.has(DataComponents.CONTAINER_LOOT)) stack.set(DataComponents.CONTAINER_LOOT, loot);
                carried = true;
            }
            // Block.popResource's placement; NeoForge's capture that feeds the drop event is private to Block
            double h = EntityType.ITEM.getHeight() / 2.0;
            ItemEntity e = new ItemEntity(level, p.getX() + 0.5 + Mth.nextDouble(level.random, -0.25, 0.25),
                    p.getY() + 0.5 + Mth.nextDouble(level.random, -0.25, 0.25) - h, p.getZ() + 0.5 + Mth.nextDouble(level.random, -0.25, 0.25), stack);
            e.setDefaultPickUpDelay();
            drops.add(e);
        }
        // CommonHooks.handleBlockDrops, which does not tell whether a listener cancelled the drops
        BlockDropsEvent event = NeoForge.EVENT_BUS.post(new BlockDropsEvent(level, p, st, be, drops, null, ItemStack.EMPTY));
        if (event.isCanceled()) return;
        for (ItemEntity e : event.getDrops()) level.addFreshEntity(e);
        st.spawnAfterBreak(level, p, ItemStack.EMPTY, false);
        if (event.getDroppedExperience() > 0) st.getBlock().popExperience(level, p, event.getDroppedExperience());
        if (carried) be.setLootTable(null);
    }

    /** A non-vanilla block entity: its removal may read far ({@link StrikeSupport#MODDED_REACH}). */
    private static boolean modded(BlockState st) {
        return st.hasBlockEntity() && !"minecraft".equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock()).getNamespace());
    }

    /**
     * A live falling block from {@code from} (already empty): moves sideways so that it comes down where the spread
     * around its column puts it ({@link StrikeSupport#spread}), lands as vanilla places a falling block.
     */
    private void drop(ServerLevel level, BlockPos from, BlockState rubble, BlockPos.MutableBlockPos m) {
        int fall = from.getY() - rest(level, from.getX(), from.getY(), from.getZ(), m);
        double[] off = StrikeSupport.spread(from.getX(), from.getY(), from.getZ(), fall);
        FallingBlockEntity e = FallingBlockEntity.fall(level, from, rubble);
        CraterFalls.markRubble(e, area.rules().debrisStay());
        if (area.rules().debrisStay()) StrikeWorld.get(level).collapseRemovals().falling(e);
        // where it comes to rest (as the direct landing puts it): claim-protected there, it falls but places nothing
        int x = Mth.floor(from.getX() + 0.5 + off[0]), z = Mth.floor(from.getZ() + 0.5 + off[1]);
        if (area.rules().debrisStay() && Terrain.ready(level, x >> 4, z >> 4)
                && !area.claims().allows(level, new BlockPos(x, rest(level, x, from.getY(), z, m) + 1, z))) e.disableDrop();
        double ticks = fallTicks(Math.max(1, fall));
        e.setDeltaMovement(off[0] / ticks, 0, off[1] / ticks);
        stats.live++;
    }

    /**
     * Ticks a vanilla falling block takes to drop {@code h} blocks ({@link #GRAVITY}, {@link #DRAG}); horizontal speed
     * decays by the same drag, so a constant speed over this time is close enough for the spread (presentation).
     */
    static double fallTicks(double h) {
        double y = 0, v = 0;
        int t = 0;
        while (y < h && t < 200) {
            v = (v + GRAVITY) * DRAG;
            y += v;
            t++;
        }
        return Math.max(1, t);
    }

    /** Rubble without a live falling block, in timed portions, after every fall is out of the way. */
    private int land(ServerLevel level) {
        if (!area.rules().debrisStay()) {
            landed = landings.size();
            return 0;
        }
        LongSupplier watch = watch(level);
        long start = watch.getAsLong();
        int n = 0;
        Long2BooleanOpenHashMap safe = new Long2BooleanOpenHashMap();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        while (landed < landings.size()) {
            Landing l = landings.get(landed++);
            BlockPos from = l.from();
            if (writable(level, from.getX(), from.getZ(), safe)) {
                int fall = from.getY() - rest(level, from.getX(), from.getY(), from.getZ(), m);
                double[] off = StrikeSupport.spread(from.getX(), from.getY(), from.getZ(), fall);
                int x = Mth.floor(from.getX() + 0.5 + off[0]), z = Mth.floor(from.getZ() + 0.5 + off[1]);
                // spread into a standing wall or a chunk not safe to write: comes down in its own column
                if (!writable(level, x, z, safe) || !FallingBlock.isFree(level.getBlockState(m.set(x, from.getY(), z)))) {
                    x = from.getX();
                    z = from.getZ();
                }
                int y = rest(level, x, from.getY(), z, m) + 1;
                BlockPos at = new BlockPos(x, y, z);
                BlockState there = level.getBlockState(at);
                // under water rubble sinks away, as in the nuclear pile (RuinPlanner#buries)
                if (y < level.getMaxBuildHeight() && FallingBlock.isFree(there) && there.getFluidState().isEmpty() && area.claims().allows(level, at)) {
                    ColumnScar.replace(level, at, there, l.state());
                    StrikeWorld.get(level).collapseRemovals().rubble(at.asLong(), level.getBlockState(at));
                    stats.placed++;
                    n++;
                }
            }
            if (watch.getAsLong() - start >= PORTION_NANOS) break;
        }
        return n;
    }

    /** Highest position below {@code y} in the column that a falling block would rest on ({@link FallingBlock#isFree} not). */
    private static int rest(ServerLevel level, int x, int y, int z, BlockPos.MutableBlockPos m) {
        int bottom = level.getMinBuildHeight();
        for (int k = y - 1; k >= bottom; k--) {
            if (!FallingBlock.isFree(level.getBlockState(m.set(x, k, z)))) return k;
        }
        return bottom - 1;
    }
}
