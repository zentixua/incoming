package ua.zentix.incoming.nuclear.world;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.claim.NuclearClaims;
import ua.zentix.incoming.compat.DhUpdates;
import ua.zentix.incoming.grid.ChunkLights;
import ua.zentix.incoming.grid.PowerGrid;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.util.DiskStatus;

import java.util.ArrayDeque;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Outside-world chunks mod would change on load go directly to Distant Horizons LODs ({@link DhUpdates#offer}): nuke
 * ruins behind wave ({@link NuclearPrep}: ready plan, chunk itself loads only on player approach), ground
 * trace beyond heavy zone ({@link #scorch}), lamps of darkened/relit district
 * ({@code BlackoutWorld}). Read chunk from disk (chunk I/O thread, parsing {@link RuinWorkers}); section copy
 * ({@link DiskShots#readSections}) receives ready-plan ruins ({@link RuinPlan#applyToCopy}: stale plan
 * invalidates copy), or trace planned directly from same copy ({@link DiskShots#readScorch}: snapshot on
 * server thread, {@link RuinPlanner#scorch} plan in background), and current grid lamps ({@link ChunkLights#applyToCopy});
 * send copy to DH as {@link ProtoChunk}. Copy leaves world untouched: later-loaded chunk receives same ruins/lamps
 * through own path. Copy unchanged from disk not sent: DH already has LOD from same blocks.
 * <p>
 * Wave-reached chunk without ready plan checked on disk ({@code Status}, background header read, same rule
 * as disk plan, {@link DiskStatus#scan}): final blocks await plan ({@link #PLAN_WAIT}); partial
 * or absent (explored-world edge: cannot build copy, DH generator would build intact LOD) enters world
 * in 5×5 square ({@link FarZone}): vanilla finishes generation, load path applies ruins, mark sends LOD to DH.
 * 1.17 chunk with below-zero retrogen ({@link DiskStatus.State#FINAL}) that timed out awaiting plan also enters world square. Both only where the server has DH ({@link DhUpdates#horizons}).
 * <p>
 * Only with DH or Voxy players ({@link DhUpdates#room}, {@code compat/VoxyLods}), only chunks within
 * {@link #FAR_CHUNKS} of player: farther DH by default
 * sends no updates, and disk reads share I/O thread with player world loading: they go one behind another ({@link FarReads}),
 * {@link FarPace} new ones per tick; inspect at most {@link #VISITS} requests per tick
 * (heavy zone tens of thousands, nearly all await plans). What a player looks at goes first ({@link FarOrder}).
 */
public final class FarLods {
    /**
     * Player range (chunks, larger axis): default DH player-update range ({@code
     * realTimeUpdates.playerDistance}); same for Voxy player LODs ({@code compat/VoxyLods}).
     */
    public static final int FAR_CHUNKS = 256;
    /** Ticks a chunk may be on its way (read, snapshot, plan and copy, each handed on once a tick): so many times {@link FarPace#now} are at once. */
    private static final int ON_THE_WAY = 4;
    /** Ticks wave-reached chunk awaits ready background plan; afterward no distant ruins (requested light/trace still sent). */
    static final int PLAN_WAIT = 1200;
    /**
     * Maximum queue visits per tick (rest round-robin in later ticks): heavy zone tens of thousands
     * (15278 for Artem), mostly awaiting plan to {@link #PLAN_WAIT}; each needs chunk-holder/ready-plan lookup.
     */
    public static final int VISITS = 256;
    /** Concurrent disk chunk-header reads. */
    static final int SCANS = 32;
    /**
     * Disk state of wave-reached chunk without plan ({@link DiskStatus.State}): header reading; whole or below-zero
     * retrogen (plan may still arrive); partial or absent.
     */
    private static final byte SCANNING = 1, WHOLE = 2, FINAL = 3, PARTIAL = 4;

    /**
     * Chunk queue reason: behind nuke wave, await ruin plan ({@link #RUINS}); district light changed, send LOD
     * even unchanged from disk since DH may retain darkened district ({@link #LIGHTS}); ground trace without
     * ruins, ring beyond heavy zone ({@link #SCORCH}, {@link #scorch}); a player who was not there when it was struck
     * ({@link #TOLD}, {@link #tell}). Multiple simultaneous reasons possible.
     */
    private static final byte RUINS = 1, LIGHTS = 2, SCORCH = 4, TOLD = 8;
    /**
     * Server-thread trace snapshots per tick, tens of microseconds each.
     */
    static final int SHOTS_PER_TICK = 2 * FarPace.AT_MOST;
    /**
     * Maximum trace-snapshot time per tick (first always): detailed-city section has global palette,
     * snapshot ({@code ChunkShot.register}) much costlier than chunk count suggests.
     */
    static final long SHOT_NANOS = 2_000_000;
    /**
     * Maximum ring chunks per tick, including ones far from players (not enqueued): in 30 s wave crosses
     * hundreds of thousands of ring chunks; one-tick traversal would cost tens of ms.
     */
    static final int FEED_PER_TICK = 4 * VISITS;

    /** Queued request: enqueue tick. */
    private record Request(long chunk, long since) {}

    /** Ready background copy (or absence reason); {@code scorched} means ground trace without ruins. */
    record Built(long chunk, @Nullable ProtoChunk copy, boolean ruined, boolean lights, @Nullable String skip, boolean scorched) {
        Built(long chunk, @Nullable ProtoChunk copy, boolean ruined, boolean lights, @Nullable String skip) {
            this(chunk, copy, ruined, lights, skip, false);
        }
    }

    /** Read trace chunk: snapshot on server thread ({@link #shoot}), plan/copy in background. */
    private record Read(long chunk, Ring ring, DiskShots.Scorch scorch, boolean lights, boolean told, long generation) {}

    /**
     * Distant ground trace ({@link #scorch}): chunks out to {@link RuinPlanner#scorchReach} on wave arrival, nearest
     * first; prepared heavy zone excluded: its LODs use ready-plan ruins ({@link #RUINS}).
     */
    private static final class Ring {
        final Detonation d;
        /** Own detonation context: world noise and ruin edge; retains no snapshots, fractures or heightmaps. */
        final RuinContext ruins;
        /** Chunks (nearest horizontal point, {@link NuclearPrep#horizontal}) within {@code (skip, reach]}. */
        final double skip, reach;
        /** Ring chunks by distance, computed in background; empty once traversed (memory). */
        java.util.concurrent.CompletableFuture<long[]> order;
        int next;
        /** Chunks a lamp request brought the trace to before their turn here. */
        final LongOpenHashSet given = new LongOpenHashSet();
        /** Too far from every player when their turn came: offered again when somebody has moved. */
        final it.unimi.dsi.fastutil.longs.LongArrayList left = new it.unimi.dsi.fastutil.longs.LongArrayList();
        boolean told;

        Ring(ServerLevel level, Detonation d, double skip) {
            this.d = d;
            this.ruins = new RuinContext(level, d);
            this.skip = skip;
            this.reach = RuinPlanner.scorchReach(d);
            this.order = java.util.concurrent.CompletableFuture.supplyAsync(() -> layout(d, skip, reach), RuinWorkers.executor(RuinWorkers.Priority.FAR)).exceptionally(e -> {
                Incoming.LOG.error("Far scorch of detonation #{}: ring layout failed", d.id(), e);
                return new long[0];
            });
        }

        /** Ring trace on chunk: within radius and wave arrived (also heavy-zone chunk that timed out awaiting plan). */
        boolean covers(long chunk, long now) {
            ChunkPos pos = new ChunkPos(chunk);
            return NuclearPrep.horizontal(pos, d) <= reach && ScarQueue.due(d, pos) <= now;
        }

        boolean done() {
            long[] o = order.getNow(null);
            return o != null && next >= o.length;
        }
    }

    /** Ring chunks ordered by epicenter distance (any thread): distance key, one numeric sort. */
    private static long[] layout(Detonation d, double skip, double reach) {
        int cx = net.minecraft.util.Mth.floor(d.burst().x) >> 4, cz = net.minecraft.util.Mth.floor(d.burst().z) >> 4;
        int r = net.minecraft.util.Mth.ceil(reach / 16) + 1;
        it.unimi.dsi.fastutil.longs.LongArrayList keyed = new it.unimi.dsi.fastutil.longs.LongArrayList();
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                double h = NuclearPrep.horizontal(new ChunkPos(x, z), d);
                // key: distance (1/16 block) in high bits, chunk offset from epicenter in low bits
                if (h > skip && h <= reach) keyed.add((long) (h * 16) << 32 | (long) (x - cx + 0x8000) << 16 | (z - cz + 0x8000));
            }
        }
        long[] out = keyed.toLongArray();
        java.util.Arrays.sort(out);
        for (int i = 0; i < out.length; i++) out[i] = ChunkPos.asLong(cx + (int) (out[i] >> 16 & 0xFFFF) - 0x8000, cz + (int) (out[i] & 0xFFFF) - 0x8000);
        return out;
    }

    /** Ruins go first and wait for their plans in turn. */
    private final ArrayDeque<Request> ruinQueue = new ArrayDeque<>();
    /**
     * Traces and lamps, one order: a chunk is read once for both. Blackout enqueues entire radius at once (up to 416 thousand light requests), and as a queue of its own it took every read the
     * traces had: the ring of 20 kt advanced by four chunks a second.
     */
    private final FarOrder order = new FarOrder();
    private final FarReads reads = new FarReads();
    private final FarPace pace = new FarPace();
    /** What the near land leaves a player to see ({@link FarOrder#near}), once a second. */
    private record Near(long at, float[] over) {}
    private final java.util.Map<java.util.UUID, Near> near = new java.util.HashMap<>();
    /** This world's trace rings ({@link #scorch}), retained after traversal for light requests within them. */
    private final java.util.List<Ring> rings = new java.util.ArrayList<>();
    /** Read trace chunks awaiting server-thread snapshot. */
    private final ConcurrentLinkedQueue<Read> shots = new ConcurrentLinkedQueue<>();
    /**
     * Queued chunk reasons ({@link #RUINS}, {@link #LIGHTS}, {@link #SCORCH}): second request for same chunk
     * adds reason rather than disappearing; otherwise ruin request for chunk already in light queue would be lost,
     * leaving it without ruins.
     */
    private final Long2ByteOpenHashMap queued = new Long2ByteOpenHashMap();
    /** Chunks being read. */
    private final LongOpenHashSet reading = new LongOpenHashSet();
    /** Those of them that are not ruins: a quarter of the places stays free of them. */
    private final LongOpenHashSet lesserReading = new LongOpenHashSet();
    /** Chunks requested again during read, plus reasons: enqueue again afterward. */
    private final Long2ByteOpenHashMap again = new Long2ByteOpenHashMap();
    /**
     * Chunks queued only for Voxy players whose copy LOD Server Support overwrote ({@link #refresh}): copy
     * sent only to them, not DH/everyone, since DH/others already correct.
     */
    private final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<java.util.Set<java.util.UUID>> refreshFor = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
    private record Completion(Built value, long generation) {}
    private final ConcurrentLinkedQueue<Completion> built = new ConcurrentLinkedQueue<>();
    private long generation;
    /** Wave-reached unplanned chunks: disk state ({@link #SCANNING}, {@link #WHOLE}, {@link #FINAL}, {@link #PARTIAL}); I/O-thread results. */
    private final Long2ByteOpenHashMap disk = new Long2ByteOpenHashMap();
    private final ConcurrentLinkedQueue<long[]> scanned = new ConcurrentLinkedQueue<>();
    private int scanning;
    /** Chunks not whole on disk: load into world as squares. */
    private final FarZone zone = new FarZone();
    @Nullable
    private DiskShots.Format format;
    /**
     * For log/tests: sent to DH (with ruins, trace without ruins), unchanged, stale plan,
     * unreadable, plan timeout, not whole on disk.
     */
    private long sent, sentRuins, sentScorch, unchanged, stale, unread, noPlan, partial;
    /** For tests: maximum queue visits in one tick. */
    private int visitsMax;
    private long nextReport;
    /** Trace snapshot failed previously (log first occurrence). */
    private boolean shotFailed;
    /** Tests: position treated as player ({@link #nearPlayer}), GameTest has no players. */
    @Nullable
    private ChunkPos viewer;
    /** Tests: how that player looks; null: any way. */
    @Nullable
    private FarOrder.Eye viewerEye;

    /** For {@link ModAttachments#FAR_LODS}: per world, unsaved. */
    public FarLods() {}

    public static FarLods get(ServerLevel level) {
        return level.getData(ModAttachments.FAR_LODS);
    }

    /**
     * Outside-world chunk whose lamps/ruins now differ from DH LOD: update LOD if near player.
     *
     * @param ruins chunk behind nuke wave, await ruin plan ({@link #PLAN_WAIT}); otherwise district light changed
     */
    public static void request(ServerLevel level, long chunk, boolean ruins) {
        get(level).request(level, chunk, ruins ? RUINS : LIGHTS);
    }

    /**
     * Chunk whose Voxy player copy LOD Server Support overwrote with intact disk chunk ({@code compat/VoxyLods.stale}):
     * rebuild copy only for that player (DH/others already correct), only if different from disk:
     * ready-plan ruins, ground trace outside heavy zone (without plan, copy there is intact city with trace), district darkness.
     * Otherwise copy equals disk chunk. Loaded chunk sent as current world state, or with the ruins it waits for ({@link #unwritten}), also only to that player.
     */
    public static void refresh(ServerLevel level, long chunk, java.util.UUID player) {
        if (!DhUpdates.enabled(level)) return;
        if (inWorld(level, chunk)) {
            // also one of the rings round a view, which the world holds below full loading
            LevelChunk loaded = ua.zentix.incoming.util.Terrain.inMemory(level, chunk);
            if (loaded != null && !unwritten(level, loaded, player)) ua.zentix.incoming.compat.VoxyLods.sendTo(level, loaded, player);
            return;
        }
        FarLods f = get(level);
        long now = level.getGameTime();
        java.util.Set<java.util.UUID> waiting = f.refreshFor.get(chunk);
        if (waiting != null) {
            waiting.add(player);
            return;
        }
        // already queued for own reason: copy will go to everyone including this player
        if (f.queued.containsKey(chunk) || f.reading.contains(chunk)) return;
        byte kind;
        RuinPlan arrived = NuclearWorld.get(level).prep().arrivedPlan(level, NuclearEvents.get(level), chunk, now);
        Ring ring = f.ringOf(chunk, now);
        // a chunk claim protection denied (empty plan, NuclearClaims) has no ruins or trace to send
        if (arrived != null && arrived != RuinPlan.EMPTY || NuclearWorld.get(level).prep().askedAgain(level, chunk, NuclearWorld.get(level).scars())) kind = RUINS;
        else if (arrived == null && ring != null && !f.inHeavyZone(chunk, now) && !NuclearClaims.get(level).denied(ring.d.id(), chunk)) kind = SCORCH;
        else if (PowerGrid.get(level).dark(ChunkPos.getX(chunk), ChunkPos.getZ(chunk), ua.zentix.incoming.grid.Blackouts.now(level))) kind = LIGHTS;
        // no plan, trace outside heavy zone or darkness: copy equals disk chunk already sent by LSS
        else return;
        f.refreshFor.computeIfAbsent(chunk, c -> new java.util.HashSet<>()).add(player);
        f.queue(level, chunk, kind);
    }

    /**
     * Struck chunk for one player whose far picture has never heard of it ({@link FarTold}): with the ruins planned for it, or as saved where they are written already. Where neither is so yet
     * its ruins go to all who are there once they are written.
     */
    static void tell(ServerLevel level, long chunk, java.util.UUID player) {
        if (inWorld(level, chunk)) {
            refresh(level, chunk, player);
            return;
        }
        FarLods f = get(level);
        // asked for on its own account: it goes to everyone
        if (!f.queued.containsKey(chunk) && !f.reading.contains(chunk)) f.refreshFor.computeIfAbsent(chunk, c -> new java.util.HashSet<>()).add(player);
        else if (f.refreshFor.containsKey(chunk)) f.refreshFor.get(chunk).add(player);
        f.queue(level, chunk, TOLD);
    }

    /**
     * The wave has been at a loaded chunk, and its ruins are not written yet: at the edge of a player's view they may wait minutes for neighbours nobody loads. As it stands it would put its
     * houses up again in a far picture, so it goes as its plan leaves it. Without a plan it goes when there is one ({@link #planless}), or by the world once it is written.
     *
     * @return false: it is to go as it stands
     */
    private static boolean unwritten(ServerLevel level, LevelChunk loaded, java.util.UUID player) {
        ChunkPos pos = loaded.getPos();
        long chunk = pos.toLong();
        Waits w = Waits.of(level, pos);
        if (!w.struck) return false;
        if (w.plan == null) {
            // the ruins of an earlier burst in it are better than nothing
            boolean ruined = loaded.getExistingData(ModAttachments.CHUNK_SCAR).orElse(0) > 0;
            FarLods f = get(level);
            Planless had = f.planless.get(chunk);
            if (had == null) {
                boolean again = NuclearWorld.get(level).prep().askedAgain(level, chunk, NuclearWorld.get(level).scars());
                Incoming.LOG.info("TEMPDIAG planless {} again {} full {} state {}", pos, again, level.getChunkSource().getChunkNow(pos.x, pos.z) != null, NuclearWorld.get(level).scars().diagState(chunk, level.getGameTime()));
                f.planless.put(chunk, had = new Planless(new java.util.HashSet<>(), level.getGameTime()));
            }
            had.players.add(player);
            return !ruined;
        }
        AheadChunks.Copy copy = AheadChunks.Copy.of(level, loaded, w.plan, PowerGrid.get(level).dark(pos.x, pos.z, ua.zentix.incoming.grid.Blackouts.now(level)));
        if (copy != null) ua.zentix.incoming.compat.VoxyLods.sendTo(level, pos, copy::ruined, w.plan.lowered(), player);
        return true;
    }

    /** Whether the wave has brought a chunk ruins that are still to be written there, and the heaviest of them that is planned. */
    private record Waits(boolean struck, @Nullable RuinPlan plan) {
        static Waits of(ServerLevel level, ChunkPos pos) {
            NuclearWorld nuclear = NuclearWorld.get(level);
            boolean struck = false;
            RuinPlan most = null;
            for (Detonation d : nuclear.scars().unwritten(pos, level.getGameTime())) {
                // as every far copy by the stored word of a claim: the write asks, and takes the ruins back if it is refused
                if (NuclearClaims.get(level).denied(d.id(), pos.toLong())) continue;
                RuinContext ctx = nuclear.ruinsIfKept(d.id());
                RuinPlan plan = ctx == null ? null : nuclear.scars().planned(ctx, d, pos.toLong());
                if (plan == RuinPlan.EMPTY) continue;
                struck = true;
                if (plan != null && (most == null || most.lowered() < plan.lowered())) most = plan;
            }
            return new Waits(struck, most);
        }
    }

    /** Chunks of the world whose unwritten ruins nobody has planned yet, for the single players who are to have them: the longest waiting first. */
    private final it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<Planless> planless = new it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<>();
    private record Planless(java.util.Set<java.util.UUID> players, long since) {}
    /** Of them looked at in a tick. */
    private static final int PLANLESS_A_TICK = 8;

    private void planless(ServerLevel level, long now) {
        for (int n = Math.min(PLANLESS_A_TICK, planless.size()); n > 0; n--) {
            long chunk = planless.firstLongKey();
            Planless p = planless.removeFirst();
            Waits w = Waits.of(level, new ChunkPos(chunk));
            // planned or written meanwhile, or it has left the world: asked anew it goes as it is now
            if (!w.struck || w.plan != null || !inWorld(level, chunk)) Incoming.LOG.info("TEMPDIAG planless {} over after {}: struck {} plan {}", new ChunkPos(chunk), now - p.since, w.struck, w.plan != null);
            if (!w.struck || w.plan != null || !inWorld(level, chunk)) for (java.util.UUID player : p.players) refresh(level, chunk, player);
            else if (now - p.since < PLAN_WAIT) planless.put(chunk, p);
        }
    }

    /** Chunks waiting to be read for single players. */
    int toldWaiting() {
        return refreshFor.size();
    }

    /** No ruins wait to be read for this player's far picture. */
    boolean owesNothing(java.util.UUID player) {
        return ruinQueue.isEmpty() && reading.size() == lesserReading.size() && refreshFor.values().stream().noneMatch(s -> s.contains(player));
    }

    /** Chunk inside heavy zone with trace: without plan copy is intact city with trace, not ruins. */
    private boolean inHeavyZone(long chunk, long now) {
        Ring ring = ringOf(chunk, now);
        return ring != null && NuclearPrep.horizontal(new ChunkPos(chunk), ring.d) <= Math.max(ring.skip, NuclearPrep.heavyRadius(ring.d) + 16);
    }

    private void request(ServerLevel level, long chunk, byte kind) {
        if (!DhUpdates.enabled(level) || !nearPlayer(level, chunk)) return;
        refreshFor.remove(chunk);
        // prebuilt heavy-zone copy sends itself with front, including chunk ruins and district light
        if (kind != SCORCH && front(level, chunk, kind == LIGHTS)) return;
        queue(level, chunk, kind);
    }

    /**
     * Chunk with front-held copy ({@link FrontLods#claim}): request belongs to copy; district darkness at front differs from sent
     * copy, so request fresh copy for ruins/light (ruins await plan, hence front).
     */
    private boolean front(ServerLevel level, long chunk, boolean lights) {
        int claim = NuclearWorld.get(level).prep().frontClaim(level, chunk, lights, level.getGameTime());
        if (claim == FrontLods.AFTER_FRONT) {
            queue(level, chunk, RUINS);
            queue(level, chunk, LIGHTS);
        }
        return claim != FrontLods.NONE;
    }

    private void queue(ServerLevel level, long chunk, byte kind) {
        if (reading.contains(chunk)) {
            again.put(chunk, (byte) (again.get(chunk) | kind));
            return;
        }
        byte was = queued.get(chunk);
        if ((was & kind) != 0) return;
        queued.put(chunk, (byte) (was | kind));
        // ruined chunk handled by ruin queue (light/trace with it); its entry in the order is skipped
        if (kind == RUINS) ruinQueue.add(new Request(chunk, level.getGameTime()));
        else if (was == 0) order.add(chunk);
    }

    /**
     * Detonation in DH world: ground trace without ruins ({@link RuinPlanner#scorch}: burned turf, scorch, scorched biomes)
     * into outside-world chunk LODs out to {@link RuinPlanner#scorchReach} (~7.5 km for 15 kt), on wave arrival, nearest
     * first. Without it distant LOD beyond heavy zone stays green: prebuilt ruin plans cover only heavy zone.
     *
     * @param prepared detonation prepared ({@link NuclearPrep}): heavy-zone LODs use ready-plan ruins
     */
    public static void scorch(ServerLevel level, Detonation d, boolean prepared) {
        if (!DhUpdates.enabled(level)) return;
        get(level).rings.add(new Ring(level, d, prepared ? NuclearPrep.heavyRadius(d) + 16 : -1));
    }

    /** Trace rings feed wave-reached chunks. */
    private void feedRings(ServerLevel level, long now) {
        java.util.List<ChunkPos> viewers = null;
        for (Ring ring : rings) {
            long[] order = ring.order.getNow(null);
            if (order == null || ring.done()) continue;
            if (viewers == null) viewers = viewers(level);
            for (int n = FEED_PER_TICK; n > 0 && ring.next < order.length; n--, ring.next++) {
                long chunk = order[ring.next];
                if (ScarQueue.due(ring.d, new ChunkPos(chunk)) > now) break;
                if (ring.given.remove(chunk)) continue;
                if (!near(viewers, chunk)) {
                    ring.left.add(chunk);
                    continue;
                }
                refreshFor.remove(chunk);
                queue(level, chunk, SCORCH);
            }
            if (ring.next >= order.length) {
                if (!ring.told) Incoming.LOG.info("Far scorch of detonation #{}: all {} chunks to {} m handed to the LOD queue, but {} too far from every player", ring.d.id(), order.length,
                        Math.round(ring.reach), ring.left.size());
                ring.told = true;
                ring.order = java.util.concurrent.CompletableFuture.completedFuture(new long[0]);
                ring.next = 0;
                ring.given.clear();
                ring.given.trim();
            }
        }
    }

    /** Once in a while: somebody has come nearer, so the rings go once more through what was too far. */
    private void offerLeft(ServerLevel level) {
        if (rings.stream().allMatch(r -> r.left.isEmpty())) return;
        int where = 1;
        for (ChunkPos p : viewers(level)) where = 31 * where + java.util.Objects.hash(p.x >> FarOrder.SIDE, p.z >> FarOrder.SIDE);
        if (where == stood) return;
        stood = where;
        for (Ring ring : rings) {
            if (!ring.done() || ring.left.isEmpty()) continue;
            ring.order = java.util.concurrent.CompletableFuture.completedFuture(ring.left.toLongArray());
            ring.next = 0;
            ring.left.clear();
        }
    }

    /** Where the players of {@link #offerLeft} stood. */
    private int stood;

    /** Chunks of the players who have a far picture. */
    private java.util.List<ChunkPos> viewers(ServerLevel level) {
        java.util.List<ChunkPos> at = new java.util.ArrayList<>();
        if (viewer != null) at.add(viewer);
        for (ServerPlayer p : level.players()) if (DhUpdates.shows(p)) at.add(p.chunkPosition());
        return at;
    }

    private static boolean near(java.util.List<ChunkPos> viewers, long chunk) {
        int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
        for (ChunkPos at : viewers) if (Math.max(Math.abs(at.x - x), Math.abs(at.z - z)) <= FAR_CHUNKS) return true;
        return false;
    }

    /** Latest ring whose trace covers chunk (server thread); null if none. */
    @Nullable
    private Ring ringOf(long chunk, long now) {
        for (int i = rings.size() - 1; i >= 0; i--) if (rings.get(i).covers(chunk, now)) return rings.get(i);
        return null;
    }

    /** Chunk within DH range ({@link #FAR_CHUNKS}) of a player in this world who has a far picture. */
    static boolean nearPlayer(ServerLevel level, long chunk) {
        int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
        ChunkPos viewer = get(level).viewer;
        if (viewer != null && Math.max(Math.abs(viewer.x - x), Math.abs(viewer.z - z)) <= FAR_CHUNKS) return true;
        for (ServerPlayer p : level.players()) {
            ChunkPos at = p.chunkPosition();
            if (Math.max(Math.abs(at.x - x), Math.abs(at.z - z)) <= FAR_CHUNKS && DhUpdates.shows(p)) return true;
        }
        return false;
    }

    /** Distance from a chunk to the nearest player of this world, chunks. */
    static double nearest(ServerLevel level, long chunk) {
        int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
        ChunkPos viewer = get(level).viewer;
        double least = viewer == null ? Double.MAX_VALUE : Math.hypot(viewer.x - x, viewer.z - z);
        for (ServerPlayer p : level.players()) least = Math.min(least, Math.hypot(p.chunkPosition().x - x, p.chunkPosition().z - z));
        return least;
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.hasData(ModAttachments.FAR_LODS)) get(level).tick(level);
    }

    private void tick(ServerLevel level) {
        if (queued.isEmpty()) {
            // queues contain only removed requests
            ruinQueue.clear();
            order.empty();
        }
        if (level.getGameTime() % 100 == 0) offerLeft(level);
        planless(level, level.getGameTime());
        // Voxy-only requests removed without read (loaded, plan timeout) discarded
        if (!refreshFor.isEmpty() && level.getGameTime() % 20 == 0) refreshFor.keySet().removeIf(c -> !queued.containsKey(c) && !reading.contains(c));
        if (queued.isEmpty() && reading.isEmpty() && scanning == 0 && !zone.busy() && !ringsFeeding()) return;
        long now = level.getGameTime();
        for (Completion b; (b = built.poll()) != null; ) harvest(level, b.value, b.generation);
        shoot(level);
        for (long[] s; (s = scanned.poll()) != null; ) {
            scanning--;
            // result for chunk no longer waiting (cancelled, loaded) unnecessary
            if (s[2] == generation && queued.containsKey(s[0])) disk.put(s[0], (byte) s[1]);
            else disk.remove(s[0]);
        }
        if (!DhUpdates.enabled(level)) {
            // DH gone (DH world closed): nothing to request
            clear(level);
            return;
        }
        feedRings(level, now);
        look(level, now);
        // ruins that wait for plans begin nothing and need no haste
        pace.tick(order.size() > 0 && order.seen(), reads.waiting() > 0);
        int perTick = pace.now(), most = ON_THE_WAY * perTick;
        int room = DhUpdates.room(level) - reading.size(), ruinRoom = DhUpdates.ruinRoom(level) - reading.size();
        NuclearWorld nuclear = NuclearWorld.get(level);
        NuclearEvents events = NuclearEvents.get(level);
        int started = 0, visits = 0;
        // ruins first; traces and lamps get the remainder, at least a quarter of visits: ruin requests awaiting plans
        // rotate round-robin
        int ruinVisits = Math.min(ruinQueue.size(), order.size() == 0 ? VISITS : VISITS - VISITS / 4);
        for (int n = ruinVisits; n > 0 && started < perTick && reading.size() < most && ruinRoom > 0; n--) {
            visits++;
            if (visit(level, ruinQueue.poll(), true, nuclear, events, now)) {
                started++;
                ruinRoom--;
                room--;
            }
        }
        for (; visits < VISITS && started < perTick && reading.size() < most && lesserReading.size() < most - most / 4 && room > 0; ) {
            long chunk = order.take();
            if (chunk == FarOrder.NONE) break;
            visits++;
            if (visit(level, new Request(chunk, now), false, nuclear, events, now)) {
                started++;
                room--;
            }
        }
        visitsMax = Math.max(visitsMax, visits);
        // setting disabled mid-zone: release squares
        if (IncomingConfig.SERVER.nukeFarZone.get()) zone.tick(level);
        else zone.clear(level);
        if (now >= nextReport && sent + unchanged + stale + unread + noPlan + partial > 0) {
            nextReport = now + 600;
            Incoming.LOG.info("Far Distant Horizons LODs ({}): sent {} chunks ({} with ruins, {} scorched), unchanged {}, stale plan {}, unread {}, "
                            + "no plan in time {}, incomplete on disk {} (into the world: {}); queued {} (ruins {}), reading {}, {} a tick{}", level.dimension().location(),
                    sent, sentRuins, sentScorch, unchanged, stale, unread, noPlan, partial, zone.summary(), queued.size(), ruinQueue.size(),
                    reading.size(), pace.now(), ringSummary());
        }
    }

    /** The order learns where the players are, how they look, and how high the loaded land round them is. */
    private void look(ServerLevel level, long now) {
        if (order.size() == 0) return;
        java.util.List<FarOrder.Eye> eyes = new java.util.ArrayList<>();
        if (viewer != null) eyes.add(viewerEye != null ? viewerEye : new FarOrder.Eye(viewer.getMiddleBlockX(), level.getMaxBuildHeight(), viewer.getMiddleBlockZ(), 0, 0, true, null));
        for (ServerPlayer p : level.players()) {
            if (!DhUpdates.shows(p)) continue;
            Near own = near.get(p.getUUID());
            if (own == null || now - own.at >= 20) {
                around(level, p.chunkPosition());
                near.put(p.getUUID(), own = new Near(now, FarOrder.near(p.getX(), p.getEyeY(), p.getZ(), Math.min(FarOrder.NEAR_REACH, 16 * level.getServer().getPlayerList().getViewDistance()), surface(level))));
            }
            double a = Math.toRadians(p.getYHeadRot());
            eyes.add(new FarOrder.Eye(p.getX(), p.getEyeY(), p.getZ(), -Math.sin(a), Math.cos(a), ua.zentix.incoming.work.ChunkDelivery.looksRound(p), own.over));
        }
        if (near.size() > eyes.size()) near.values().removeIf(n -> now - n.at > 20);
        order.look(eyes);
    }

    /** Surface of the loaded land; the last chunk is kept, as one looks along a line. */
    private static FarOrder.Surface surface(ServerLevel level) {
        LevelChunk[] last = {null};
        return (x, z) -> {
            if (last[0] == null || last[0].getPos().x != x >> 4 || last[0].getPos().z != z >> 4) last[0] = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            return last[0] == null ? Integer.MIN_VALUE : last[0].getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15) + 1;
        };
    }

    /** Height of the land of a chunk read from disk, by every fourth column each way. */
    private void surface(ProtoChunk copy) {
        LevelChunkSection[] sections = copy.getSections();
        int sum = 0, top = Integer.MIN_VALUE;
        for (int n = 0; n < 16; n++) {
            int x = (n & 3) * 5, z = (n >> 2) * 5, i = sections.length - 1, y = 15;
            while (i >= 0 && (sections[i].hasOnlyAir() || sections[i].getBlockState(x, y, z).isAir())) {
                if (sections[i].hasOnlyAir() || --y < 0) {
                    i--;
                    y = 15;
                }
            }
            int at = i < 0 ? copy.getMinBuildHeight() : copy.getMinBuildHeight() + 16 * i + y + 1;
            sum += at;
            top = Math.max(top, at);
        }
        order.ground(copy.getPos().toLong(), sum / 16, top);
    }

    /** Heights of the loaded land round a player, a chunk of each square: the nearest hills hide the most. */
    private void around(ServerLevel level, ChunkPos at) {
        int side = 1 << FarOrder.SIDE, r = level.getServer().getPlayerList().getViewDistance() / side + 1;
        for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) {
            int x = ((at.x >> FarOrder.SIDE) + i) * side + side / 2, z = ((at.z >> FarOrder.SIDE) + j) * side + side / 2;
            LevelChunk c = order.unknown(ChunkPos.asLong(x, z)) ? level.getChunkSource().getChunkNow(x, z) : null;
            if (c == null) continue;
            int sum = 0, top = Integer.MIN_VALUE;
            for (int n = 0; n < 16; n++) {
                int y = c.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (n & 3) * 5, (n >> 2) * 5) + 1;
                sum += y;
                top = Math.max(top, y);
            }
            order.ground(c.getPos().toLong(), sum / 16, top);
        }
    }

    /** Trace ring still feeding chunks (or order being computed). */
    private boolean ringsFeeding() {
        for (Ring ring : rings) if (!ring.done()) return true;
        return !shots.isEmpty();
    }

    private String ringSummary() {
        StringBuilder b = new StringBuilder();
        for (Ring ring : rings) {
            long[] o = ring.order.getNow(null);
            if (o != null && ring.next < o.length) b.append(String.format(java.util.Locale.ROOT, "; scorch of detonation #%d: %d of %d chunks to %.0f m", ring.d.id(), ring.next, o.length, ring.reach));
        }
        return b.toString();
    }

    /**
     * Read trace chunks snapshotted on server thread (palette states into property table), at most
     * {@link #SHOTS_PER_TICK} and {@link #SHOT_NANOS} per tick while ruin pool admits tasks; trace plan/copy in background.
     * Unreadable (absent on disk) complete immediately, no pool needed.
     */
    private void shoot(ServerLevel level) {
        if (shots.isEmpty()) return;
        java.util.List<Read> taken = new java.util.ArrayList<>();
        java.util.List<ChunkShot> made = new java.util.ArrayList<>();
        long until = System.nanoTime() + SHOT_NANOS;
        // a plan of soot and its copy take a few ms: with a queue for one tick's ruins a small pool stood idle for most of it. While ruins are prepared their plans enter by the same count
        int tasks = RuinWorkers.capacity() * (NuclearWorld.get(level).prep().idle() ? 4 : 1);
        int tried = 0;
        // server thread only: peek/poll return same chunk
        for (Read r; (r = shots.peek()) != null; ) {
            if (r.generation != generation) {
                shots.poll();
                built.add(new Completion(new Built(r.chunk, null, false, false, "cancelled"), r.generation));
                continue;
            }
            String skip = r.scorch.read().skip();
            if (skip == null && (tried >= SHOTS_PER_TICK || !taken.isEmpty() && System.nanoTime() >= until
                    || RuinWorkers.inFlight() + taken.size() >= tasks)) break;
            shots.poll();
            if (skip != null) {
                built.add(new Completion(new Built(r.chunk, null, false, r.lights, skip), r.generation));
                continue;
            }
            tried++;
            if (r.told && r.scorch.sections().scar() > 0) {
                // its ruins are written, soot and all: soot laid over them anew changes nothing, and the copy would not go
                DiskShots.Format f = format;
                Read ruined = r;
                java.util.concurrent.CompletableFuture.supplyAsync(() -> settled(f, ruined.scorch.sections(), ruined.lights), RuinWorkers.executor(RuinWorkers.Priority.FAR))
                        .exceptionally(e -> new Built(ruined.chunk, null, false, ruined.lights, "error: " + e)).thenAccept(b -> built.add(new Completion(b, ruined.generation)));
                continue;
            }
            try {
                // LOD-copy trace, not ruins: flash-layer chunk already traced
                made.add(ChunkShot.fromDisk(r.scorch.read(), null, null));
                taken.add(r);
            } catch (RuntimeException e) {
                // mod block state with throwing properties: no copy, not “Exception ticking world”
                if (!shotFailed) Incoming.LOG.warn("Far Distant Horizons LODs: snapshot of chunk {} failed, it stays without the scorch (further failures are counted as unread)",
                        new ChunkPos(r.chunk), e);
                shotFailed = true;
                built.add(new Completion(new Built(r.chunk, null, false, r.lights, "snapshot error: " + e), r.generation));
            }
        }
        if (taken.isEmpty()) return;
        RuinPlanner.ensureOwnStates();
        Blast.PropsView view = Blast.publish();
        DiskShots.Format f = format;
        for (int i = 0; i < taken.size(); i++) {
            Read r = taken.get(i);
            RuinContext.Grid g = r.ring.ruins.scorchGrid(level, made.get(i), view);
            java.util.concurrent.CompletableFuture.supplyAsync(() -> build(f, r.scorch.sections(), RuinPlanner.scorch(g), r.lights, true), RuinWorkers.executor(RuinWorkers.Priority.FAR))
                    .exceptionally(e -> new Built(r.chunk, null, false, r.lights, "error: " + e)).thenAccept(b -> built.add(new Completion(b, r.generation)));
        }
    }

    /**
     * Request, of the ruin queue or of the order: removed (in world, not whole on disk, plan timeout), postponed round-robin (awaiting
     * ruin plan), or submitted for read (true).
     */
    private boolean visit(ServerLevel level, Request r, boolean ofRuins, NuclearWorld nuclear, NuclearEvents events, long now) {
        byte kind = queued.get(r.chunk);
        // removed earlier or also requested ruins: handled by ruin queue
        if (kind == 0 || !ofRuins && (kind & RUINS) != 0) return false;
        if (kind == LIGHTS) {
            // front copy built while request waited: light included with it
            int claim = nuclear.prep().frontClaim(level, r.chunk, true, now);
            if (claim == FrontLods.OURS) {
                done(r.chunk);
                return false;
            }
            if (claim == FrontLods.AFTER_FRONT) {
                queued.put(r.chunk, (byte) (RUINS | LIGHTS));
                ruinQueue.add(new Request(r.chunk, now));
                return false;
            }
        }
        boolean ruins = (kind & RUINS) != 0;
        ChunkPos pos = new ChunkPos(r.chunk);
        if (inWorld(level, r.chunk)) {
            // loaded: world supplies ruins/lamps, LOD via their mark (DhUpdates.mark)
            done(r.chunk);
            return false;
        }
        RuinPlan plan = nuclear.prep().arrivedPlan(level, events, r.chunk, now);
        if (nuclear.prep().shownBetter(r.chunk, plan, nuclear.scars())) {
            // the settlement sends it once it is written; whoever asked for the ruins gets them as soon as they are planned again
            if (ruins && nuclear.prep().expects(r.chunk)) ruinQueue.add(r);
            else done(r.chunk);
            return false;
        }
        if (plan == null && ruins) {
            byte state = disk.get(r.chunk);
            if (state == 0 && scanning < SCANS) {
                scan(level, r.chunk);
                state = SCANNING;
            }
            if (state == PARTIAL) {
                // cannot build copy: load into world, ruins via load path (far_zone disabled means wait for player approach)
                done(r.chunk);
                if (IncomingConfig.SERVER.nukeFarZone.get() && DhUpdates.horizons(level)) zone.offer(r.chunk);
                partial++;
                return false;
            }
            if (state != WHOLE && state != FINAL || now - r.since < PLAN_WAIT || nuclear.prep().expects(r.chunk)) {
                ruinQueue.add(r);
                return false;
            }
            noPlan++;
            if (state == FINAL) {
                // unplanned 1.17 chunk: load as square, ruins via load path
                done(r.chunk);
                if (IncomingConfig.SERVER.nukeFarZone.get() && DhUpdates.horizons(level)) zone.offer(r.chunk);
                return false;
            }
            if ((kind & LIGHTS) == 0 && ringOf(r.chunk, now) == null) {
                done(r.chunk);
                return false;
            }
            // district light changed or ground trace present: send copy even without ruins
        }
        done(r.chunk);
        if (format == null) format = DiskShots.Format.of(level);
        reading.add(r.chunk);
        if (!ofRuins) lesserReading.add(r.chunk);
        DiskShots.Format f = format;
        // Voxy-only request: send copy only if different from disk
        boolean lights = (kind & LIGHTS) != 0 && !refreshFor.containsKey(r.chunk);
        boolean told = (kind & TOLD) != 0, only = kind == TOLD;
        // unplanned chunk may carry ground trace (district light included): snapshot, trace plan, copy
        Ring near = plan == null && !only ? ringOf(r.chunk, now) : null;
        // a chunk claim protection denied to the ring's detonation keeps its copy without trace (NuclearClaims)
        Ring ring = near != null && NuclearClaims.get(level).denied(near.d.id(), r.chunk) ? null : near;
        long revision = generation;
        if (ring != null) {
            // one read again for a single player (refresh) is still owed to the others
            if (!ring.done() && !refreshFor.containsKey(r.chunk)) ring.given.add(r.chunk);
            DiskShots.readScorch(f, pos, reads).thenAccept(s -> shots.add(new Read(r.chunk, ring, s, lights, told, revision)));
            return true;
        }
        DiskShots.readSections(f, pos, reads).thenApply(s -> plan == null && told && (only || s.scar() > 0) ? settled(f, s, lights) : build(f, s, plan, lights, false)).exceptionally(e -> new Built(r.chunk, null, false, false, "error: " + e))
                .thenAccept(b -> built.add(new Completion(b, revision)));
        return true;
    }

    /** Request removed: disk state no longer needed (in-flight header result still arrives). */
    private void done(long chunk) {
        queued.remove(chunk);
        if (disk.get(chunk) != SCANNING) disk.remove(chunk);
    }

    /** Disk chunk header ({@link DiskStatus#scan}): header only, chunk I/O thread; result into {@link #scanned}. */
    private void scan(ServerLevel level, long chunk) {
        disk.put(chunk, SCANNING);
        scanning++;
        ConcurrentLinkedQueue<long[]> out = scanned;
        long revision = generation;
        DiskStatus.scan(level, new ChunkPos(chunk)).thenAccept(state -> out.add(new long[]{chunk, switch (state) {
            case WHOLE -> WHOLE;
            case FINAL -> FINAL;
            case PARTIAL -> PARTIAL;
        }, revision}));
    }

    /** Chunk copy with ruins/trace (background): disk sections, plan positions. */
    static Built build(DiskShots.Format f, DiskShots.Sections s, @Nullable RuinPlan plan, boolean lights, boolean scorch) {
        long chunk = s.pos().toLong();
        if (s.skip() != null) return new Built(chunk, null, false, lights, s.skip());
        // disk fingerprints before the plan writes into these sections: Voxy players get only what can differ from disk
        long[] disk = ua.zentix.incoming.compat.LodSections.prints(s.sections());
        int biomes = plan == null ? 0 : plan.applyToCopy(s.sections(), f.biomes(), f.minSection());
        if (biomes < 0) return new Built(chunk, null, false, lights, "stale plan");
        ProtoChunk copy = new ua.zentix.incoming.compat.LodSections.DiskCopy(s.pos(), s.sections(), disk,
                LevelHeightAccessor.create(f.minY(), f.height()), f.biomes(), plan == null ? 0 : plan.lowered());
        copy.setPersistedStatus(ChunkStatus.FULL);
        return new Built(chunk, copy, plan != null && plan.changedBlocks() + biomes > 0, lights, null, scorch);
    }

    /** Copy of a chunk whose ruins are on the disk already, from its surface up: what differs there from the far picture of one who was away nobody knows. */
    private static Built settled(DiskShots.Format f, DiskShots.Sections s, boolean lights) {
        long chunk = s.pos().toLong();
        if (s.skip() != null) return new Built(chunk, null, false, lights, s.skip());
        if (s.scar() == 0) return new Built(chunk, null, false, lights, "not ruined yet");
        LevelChunkSection[] sections = s.sections();
        long[] disk = ua.zentix.incoming.compat.LodSections.prints(sections);
        for (int i = Math.max(0, lowestSurface(sections)); i < disk.length; i++) disk[i] = ~disk[i];
        ProtoChunk copy = new ua.zentix.incoming.compat.LodSections.DiskCopy(s.pos(), sections, disk, LevelHeightAccessor.create(f.minY(), f.height()), f.biomes(), 0);
        copy.setPersistedStatus(ChunkStatus.FULL);
        return new Built(chunk, copy, true, lights, null);
    }

    /** The lowest section that has the top block of some column. */
    static int lowestSurface(LevelChunkSection[] sections) {
        int lowest = sections.length - 1;
        for (int c = 0; c < 256; c++) {
            int i = sections.length - 1;
            column:
            for (; i >= 0; i--) {
                if (sections[i].hasOnlyAir()) continue;
                for (int y = 15; y >= 0; y--) if (!sections[i].getBlockState(c & 15, y, c >> 4).isAir()) break column;
            }
            lowest = Math.min(lowest, i);
        }
        return lowest;
    }

    /** Server thread: lamps by current grid; send to DH if changed from disk (or district light changed). */
    private void harvest(ServerLevel level, Built b, long revision) {
        reading.remove(b.chunk);
        lesserReading.remove(b.chunk);
        byte asked = again.remove(b.chunk);
        for (byte kind : new byte[]{RUINS, SCORCH, LIGHTS, TOLD}) if ((asked & kind) != 0) queue(level, b.chunk, kind);
        if (revision != generation) return;
        if (b.copy == null) {
            if ("stale plan".equals(b.skip)) {
                stale++;
                if (NuclearWorld.get(level).prep().stale(level, b.chunk)) queue(level, b.chunk, RUINS);
            } else unread++;
            return;
        }
        // whatever it was read for, it tells how high the land is
        if (order.unknown(b.chunk)) surface(b.copy);
        // loaded during read: world has own path
        if (inWorld(level, b.chunk)) return;
        // unruined copy for chunk with front-held ruined copy would overwrite it
        if (!b.ruined && front(level, b.chunk, true)) return;
        // no twins on disk: darken if district dark
        boolean dark = PowerGrid.get(level).dark(ChunkPos.getX(b.chunk), ChunkPos.getZ(b.chunk), ua.zentix.incoming.grid.Blackouts.now(level));
        int lamps = dark ? ChunkLights.applyToCopy(level, b.copy, true) : 0;
        java.util.Set<java.util.UUID> only = refreshFor.remove(b.chunk);
        // a dark district's chunk without a lamp is as it was; in one relit the far picture may still hold dark lamps
        if (!b.ruined && lamps == 0 && (!b.lights || dark)) {
            unchanged++;
            return;
        }
        if (only != null) {
            // LSS-overwritten for these players: DH/others already correct
            for (java.util.UUID p : only) ua.zentix.incoming.compat.VoxyLods.sendTo(level, b.copy, p);
            return;
        }
        DhUpdates.offer(level, b.copy);
        sent++;
        if (b.ruined && b.scorched) sentScorch++;
        else if (b.ruined) sentRuins++;
    }

    /**
     * A changed chunk unloaded while LOD delivery was paused: reuse the existing asynchronous disk parser without
     * loading world chunks. Chunk storage reads pending saves too. The caller bounds concurrent requests and retries
     * missing/unreadable data; the copy contains the saved blocks as-is, without applying a second set of ruins.
     */
    public static java.util.concurrent.CompletableFuture<ChunkAccess> savedCopy(ServerLevel level, long chunk) {
        DiskShots.Format format = DiskShots.Format.of(level);
        return DiskShots.readSections(format, new ChunkPos(chunk))
                .thenApply(sections -> {
                    if (sections.skip() != null && sections.skip().startsWith("read error:")) {
                        throw new IllegalStateException(sections.skip());
                    }
                    return (ChunkAccess) build(format, sections, null, false, false).copy();
                });
    }

    /**
     * Tests: loaded chunk copy from save data (like disk), parsed as outside-world chunk, with
     * plan ruins and grid lamps; null if plan does not match copy.
     */
    @Nullable
    public static ProtoChunk testCopy(ServerLevel level, LevelChunk chunk, @Nullable RuinPlan plan) {
        DiskShots.Format f = DiskShots.Format.of(level);
        CompoundTag tag = ChunkSerializer.write(level, chunk);
        Built b = build(f, DiskShots.parseSections(f, chunk.getPos(), tag), plan, false, false);
        if (b.copy == null) return null;
        if (PowerGrid.get(level).dark(chunk.getPos().x, chunk.getPos().z, ua.zentix.incoming.grid.Blackouts.now(level))) ChunkLights.applyToCopy(level, b.copy, true);
        return b.copy;
    }

    /** A copy of this chunk is still to be made, or is being made. */
    static boolean waits(ServerLevel level, long chunk) {
        FarLods f = get(level);
        return f.queued.containsKey(chunk) || f.reading.contains(chunk);
    }

    /**
     * In-memory chunk formerly fully loaded (possibly lowered at view edge): world applies ruins/lamps
     * ({@link ScarQueue}, blackout). In-memory partial chunk (ring around loaded world) counts as outside world:
     * nobody processes it until loaded.
     */
    static boolean inWorld(ServerLevel level, long chunk) {
        ChunkHolder holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(chunk);
        return holder != null && holder.getChunkIfPresentUnchecked(ChunkStatus.FULL) instanceof LevelChunk;
    }

    /**
     * Cancellation, DH gone or server stop: queue unnecessary (in-flight reads finish/discarded), squares
     * {@link FarZone} released before {@code util/StopDrain}, which finishes their started generation.
     */
    public void clear(ServerLevel level) {
        generation++;
        ruinQueue.clear();
        order.clear();
        reads.drop();
        // read trace chunks (shots) finish like in-flight reads
        rings.clear();
        queued.clear();
        again.clear();
        refreshFor.clear();
        planless.clear();
        disk.long2ByteEntrySet().removeIf(e -> e.getByteValue() != SCANNING);
        zone.clear(level);
    }

    /** Tests: chunks near {@code at} treated like player range (DH); null restores actual players only. */
    public static void testViewer(ServerLevel level, @Nullable ChunkPos at) {
        testViewer(level, at, null);
    }

    /** The same for a player who looks somewhere. */
    static void testViewer(ServerLevel level, @Nullable ChunkPos at, @Nullable FarOrder.Eye eye) {
        get(level).viewer = at;
        get(level).viewerEye = eye;
    }

    /** Tests: {@link FarZone} square-generation deadline, ticks; negative restores {@link FarZone#LOAD_LIMIT}. */
    public static void testZoneLoadLimit(ServerLevel level, int ticks) {
        get(level).zone.loadLimit(ticks >= 0 ? ticks : FarZone.LOAD_LIMIT);
    }

    /** Tests: chunks begun in a tick now. */
    int paceForTest() {
        return pace.now();
    }

    /** For tests: maximum queue visits per tick ({@link #VISITS}). */
    public int visitsMax() {
        return visitsMax;
    }

    /**
     * For tests: sent, ruined, unchanged, stale plan, unreadable, plan timeout, not whole on disk,
     * queued, reading, traced.
     */
    public long[] stats() {
        return new long[] {sent, sentRuins, unchanged, stale, unread, noPlan, partial, queued.size(), reading.size(), sentScorch};
    }

    /** For tests: world squares ({@link FarZone#stats}): waiting, held, acquired, released, expired, abandoned, peak loading. */
    public long[] zoneStats() {
        return zone.stats();
    }
}
