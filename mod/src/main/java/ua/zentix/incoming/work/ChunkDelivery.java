package ua.zentix.incoming.work;

import ua.zentix.incoming.nuclear.world.NuclearWorld;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.net.C2S;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.PacketDistributor;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.compat.DhUpdates;
import ua.zentix.incoming.compat.VoxyLods;
import ua.zentix.incoming.net.ChunkLine;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.strike.CameraLink;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * How our in-place block changes (nuclear ruins, blackout lamps) reach the players already holding the chunk.
 * <p>
 * Few changed positions go as vanilla section deltas ({@code ChunkHolder.blockChanged}, like {@code setBlock}). A chunk
 * changed in many positions goes as one whole-chunk packet, the way a chunk normally reaches a client: the client copies
 * its sections at once and takes the light from the packet. Section deltas make the client set every block one by one
 * on its render thread and propagate light for each itself (the server's light is already computed): about 16 µs a
 * block in the host pack (9 setting it, 55–63 % of that Voxy re-snapshotting the section per block; 7 client light), so
 * the 247 thousand positions a 15 kt wave sends within 10 s around a viewer at 1.5 km froze the client 2.2 s and then
 * 1.8 s (wave-hitch run 19.11.2026). A lamp switching off costs the client more: its block-light removal spreads over
 * the lamp's whole light radius, and the 91.6 thousand lamps a 1 Mt blackout darkens around a viewer at 3.9 km during
 * the wave's passage put 42 % of the client's render thread into light updates (passage-stutter run 24.11.2026). A whole
 * chunk costs the client about 0.55 ms (decode, light from the packet, Voxy and Sodium once per chunk; same run, world
 * load).
 * <p>
 * A whole chunk waits for light because a packet built on the write tick could show new blocks in old light.
 * Consecutive writes share one pending send, fenced by the light checks of the latest write. The fence completes
 * on the light thread and the send runs on the chunk cache's main-thread queue, after the section light marks queued
 * there. An earlier fence could send newer blocks in older light. While a delivery waits, vanilla's light broadcast
 * for that chunk is held for up to {@link #HOLD_LIMIT} ticks per hold ({@link #onLevelTickPre}). Light from the
 * chunk's new blocks or from a changed neighbour could otherwise reach the client's old blocks.
 * <p>
 * Chunks whose light is done go out at the next world tick in the order they became ready, at most {@link #PER_TICK}
 * a tick to each viewer: a wave crossing a city in view readies hundreds of chunks within seconds, up to a hundred in
 * one tick, and the client handles every packet that arrived before its next frame. From {@link #READY_LIMIT} ticks
 * after its first write a chunk may use twice the budget ({@link #LATE_PER_TICK}): pacing then adds only what a late
 * clump needs to spread. A chunk out of sight of all its viewers ({@link #unseen}: to the side or behind, and not near) goes
 * after those in view, a few a tick, until someone turns to it or {@link #UNSEEN_LIMIT} ticks have passed: over half of what
 * a wave readies round a player stands behind their back, and the client took it in while it was busiest. The camera of a
 * third-person view from the front, and of a replay seen from elsewhere, is not known here: there it shows. A waiting chunk stays in its pending delivery, so its light broadcast stays held and a later
 * write still joins it.
 * <p>
 * A player whose line is full ({@link ChunkLine}) gets the chunk later, alone and as it is by then ({@link #sendOwed}); the others do not wait for them.
 */
public final class ChunkDelivery {
    /** Client render-thread cost of one whole chunk from the server, ns (host pack, wave-hitch run 19.11.2026). */
    static final long CHUNK_NANOS = 550_000;
    /** Client render-thread cost of one position in a section delta, ns: setting it 9 µs plus its light 7 µs (same run). */
    static final long POSITION_NANOS = 16_000;
    /** Changed positions from which a watched chunk goes whole: where the deltas would cost the client more. */
    public static final int WHOLE_FROM = (int) ((CHUNK_NANOS + POSITION_NANOS - 1) / POSITION_NANOS);

    /** Threshold in force ({@link #WHOLE_FROM}; GameTests set it to send the same ruins both ways). */
    private static int wholeFrom = WHOLE_FROM;

    /**
     * Ticks a chunk's light broadcast may be held for its whole-chunk send: a light fence that never completes (stopped
     * light engine) must not leave the client's light stale for good. 10 s, far beyond the 35 ticks measured at most.
     */
    static final int HOLD_LIMIT = 200;

    /**
     * Client render-thread time per server tick vanilla gives chunk packets: the client asks for as many chunks a tick
     * as it handles in 7 ms ({@code ChunkBatchSizeCalculator.getDesiredChunksPerTick}).
     */
    static final long CLIENT_TICK_NANOS = 7_000_000;
    /** Whole chunks sent to one viewer per server tick: {@link #CLIENT_TICK_NANOS} at {@link #CHUNK_NANOS} a chunk. */
    public static final int PER_TICK = (int) (CLIENT_TICK_NANOS / CHUNK_NANOS);
    /**
     * Ticks after its first write from which a ready chunk no longer waits for its viewers' {@link #PER_TICK}: 1 s, the
     * ruins' acceptance (in view p99 1 s, at most 2 s behind their wave; nuclear-world.md). Pacing adds no delay past
     * it; the write's own lag behind the front and a slower light fence come on top, as before pacing.
     */
    public static final int READY_LIMIT = 20;
    /**
     * Whole chunks per viewer and tick once they are past {@link #READY_LIMIT}: twice the budget (14 ms of client time),
     * so a late clump of fences spreads over a few ticks instead of reaching the client in one.
     */
    public static final int LATE_PER_TICK = 2 * PER_TICK;
    /**
     * Whole chunks per viewer and tick with a flash's marks ({@link #flash}): the picture is white for some ten ticks, and at {@link #PER_TICK} the land round the
     * player went on turning brown in squares long after. Four times the budget for the few ticks the view takes. Over a network no more than {@link #PER_TICK} go at
     * once, and the next only while the line has room ({@link ChunkLine#free}): a slow one holds no more than ever.
     */
    public static final int FLASH_PER_TICK = 4 * PER_TICK;
    /** Ticks a ready chunk that no viewer looks at may wait: 2 s, the ruins' acceptance out of view (nuclear-world.md). */
    public static final int UNSEEN_LIMIT = 40;
    /** Chunks whose centre is nearer than this to a viewer, blocks, never wait for a look: one walks into them. */
    static final double NEAR = 48;
    /** Cosine of the angle from the look beyond which a chunk is out of sight: 75 degrees, a wide field of view (110) and a chunk's own width. */
    public static final double ASIDE = 0.26;
    /** A look steeper than this, degrees, sees ground on all sides. */
    private static final float STEEP = 35;
    /** Whole chunks per viewer and tick in force ({@link #PER_TICK}, late ones twice that; GameTests set less). */
    private static int perTick = PER_TICK;

    /** Ticks after a login by which a client with a far picture has said so, on a slow line too (est.). */
    private static final int SAYS_WITHIN = 1200;

    /** Chunks waiting to go to their viewers whole (world attachment, never saved). */
    private final Long2ObjectOpenHashMap<PendingWhole> wholeWaiting = new Long2ObjectOpenHashMap<>();
    /** Fenced revisions ready to send, in the order their light completed (server thread). */
    private final ArrayDeque<Ready> ready = new ArrayDeque<>();

    /** Chunks that went to the others while a player's line was full ({@link ChunkLine}), by player. */
    private final Map<UUID, Debt> owed = new HashMap<>();
    /** What was owed to players who left the server: their far pictures still show it as it was ({@link #settleAway}). */
    private final java.util.LinkedHashMap<UUID, LongLinkedOpenHashSet> away = new java.util.LinkedHashMap<>();
    /** Of so many players that is kept, those who left last: most who left long ago never come back. */
    static final int AWAY_MOST = 64;
    /** Chunks each viewer has had since the last tick's sending ({@link #sendFlash}). */
    private Object2IntOpenHashMap<ServerPlayer> early = new Object2IntOpenHashMap<>();
    /** Lines that carry chunks of this tick. */
    private final Map<ServerPlayer, ChunkLine> using = new HashMap<>();

    /** The chunks a player is owed, over the connection that was too slow for them (it stays the same through a respawn, not through a new login). */
    private record Debt(ServerGamePacketListenerImpl connection, LongLinkedOpenHashSet chunks) {}

    /** A fenced revision of a pending delivery. */
    private record Ready(long key, long revision) {}
    /** Unique write revisions for whole deliveries, including across chunk reloads. */
    private long wholeRevision;

    /** Statistics for the ruin summary line (server thread). */
    static long wholeChunks, wholePositions, deltaChunks, deltaPositions, lagTicksSum, lagTicksMax, gone, held, expired;
    /** Ticks ready chunks waited for their viewers' budget (sum, max) and those sent beyond it, late. */
    static long paceSum, paceMax, paceForced;
    /** Chunks that waited for a player's slow line and went to them alone. */
    static long owedChunks;
    /** Blackout lamp positions among them (whole, deltas). */
    static long lampWhole, lampDeltas;

    /** One pending whole-chunk delivery, owned by the server thread. */
    static final class PendingWhole {
        private final LevelChunk chunk;
        private final long firstWrite;
        private long holdSince;
        private long revision;
        private long positions;
        /** Game time its first fence completed (-1: none yet): the wait for the viewers' budget counts from it. */
        private long readySince = -1;
        private boolean holding = true;
        /** Game time at which it was last found out of its viewers' sight. */
        private long unseen = Long.MIN_VALUE;
        /** Burnt by a flash still in the picture. */
        private boolean flash;

        private PendingWhole(LevelChunk chunk, long firstWrite) {
            this.chunk = chunk;
            this.firstWrite = firstWrite;
            this.holdSince = firstWrite;
        }

        private void expireHold(long now) {
            if (holding && now - holdSince >= HOLD_LIMIT) {
                holding = false;
                expired++;
            }
        }
    }

    /** World attachment ({@link ModAttachments#CHUNK_DELIVERY}). */
    public ChunkDelivery() {}

    private static ChunkDelivery get(ServerLevel level) {
        return level.getData(ModAttachments.CHUNK_DELIVERY);
    }

    /** Whether a chunk with {@code changed} positions goes to its viewers whole. */
    public static boolean whole(int changed) {
        return changed >= wholeFrom;
    }

    /** GameTest only: set the whole chunks per viewer and tick, return the previous value. */
    public static int perTick(int n) {
        int was = perTick;
        perTick = n;
        return was;
    }

    /** GameTest only: set the threshold, return the previous one. */
    public static int wholeFrom(int threshold) {
        int was = wholeFrom;
        wholeFrom = threshold;
        return was;
    }

    /** Viewers holding the chunk, as vanilla's own broadcast finds them ({@code ChunkHolder.broadcastChanges}). */
    public static List<ServerPlayer> viewers(ChunkHolder holder) {
        return holder.playerProvider.getPlayers(holder.getPos(), false);
    }

    /** Count a chunk sent as {@code positions} section-delta positions. */
    public static void deltas(int positions) {
        deltaChunks++;
        deltaPositions += positions;
    }

    /**
     * Fence this revision of a pending whole-chunk delivery (server thread; the chunk's sections and light checks
     * are already written and queued). Only the latest revision can serialize the live chunk.
     */
    public static void wholeAfterLight(ServerLevel level, LevelChunk chunk, int positions) {
        wholeAfterLight(level, chunk, positions, true);
    }

    /** @param relit the write changes the chunk's light; one that does not, with nothing else pending, has no light to wait for */
    public static void wholeAfterLight(ServerLevel level, LevelChunk chunk, int positions, boolean relit) {
        ChunkPos pos = chunk.getPos();
        long key = pos.toLong();
        ChunkDelivery world = get(level);
        PendingWhole pending = world.wholeWaiting.get(key);
        long written = level.getGameTime();
        boolean alone = pending == null || pending.chunk != chunk;
        if (alone) {
            pending = new PendingWhole(chunk, written);
            world.wholeWaiting.put(key, pending);
        }
        pending.expireHold(written);
        if (!pending.holding) {
            pending.holdSince = written;
            pending.holding = true;
        }
        pending.positions += positions;
        long revision = ++world.wholeRevision;
        pending.revision = revision;
        if (alone && !relit) {
            fenced(level, pos, revision);
            return;
        }
        var main = level.getChunkSource().chunkMap.mainThreadExecutor;
        level.getChunkSource().getLightEngine().waitForPendingTasks(pos.x, pos.z)
                .thenRunAsync(() -> fenced(level, pos, revision), main::tell);
    }

    /** Blocks of a live chunk were written past the world ({@link ua.zentix.base.api.BlockWriter.Sends}): whole after its light where they are many or the chunk is to go whole already; false: as section deltas. */
    public static boolean changed(ServerLevel level, LevelChunk chunk, int positions, boolean relit) {
        boolean goes = whole(positions) || waiting(level, chunk);
        if (goes) wholeAfterLight(level, chunk, positions, relit);
        else deltas(positions);
        return goes;
    }

    /** The chunk just written carries the marks of a flash: it goes while the picture is white ({@link #FLASH_PER_TICK}). false: it does not go whole. */
    public static boolean flash(ServerLevel level, long chunk) {
        PendingWhole pending = get(level).wholeWaiting.get(chunk);
        if (pending != null) pending.flash = true;
        return pending != null;
    }

    /** Whether the chunk is still to go whole to its viewers. */
    public static boolean waits(ServerLevel level, long chunk) {
        return get(level).wholeWaiting.containsKey(chunk);
    }

    /** The fence of {@code revision} completed (server thread): the latest revision joins the send queue. */
    private static void fenced(ServerLevel level, ChunkPos pos, long revision) {
        ChunkDelivery world = get(level);
        PendingWhole pending = world.wholeWaiting.get(pos.toLong());
        if (pending == null || pending.revision != revision) return;
        if (pending.readySince < 0) pending.readySince = level.getGameTime();
        world.ready.add(new Ready(pos.toLong(), revision));
    }

    /**
     * Send ready chunks in order while their viewers have budget this tick, those in someone's view first; a chunk
     * {@link #READY_LIMIT} ticks after its first write may use twice the budget. A chunk goes to all its viewers at once,
     * charging each. Out of sight a few a tick go ({@link #unseenPerTick}), so that little is left for who turns round,
     * and what has waited {@link #UNSEEN_LIMIT} ticks goes as those in view do.
     */
    private void sendReady(ServerLevel level) {
        if (!away.isEmpty()) settleAway(level);
        Object2IntOpenHashMap<ServerPlayer> spent = early;
        early = new Object2IntOpenHashMap<>();
        if (ready.isEmpty() && owed.isEmpty()) return;
        sendOwed(level, spent);
        sendReady(level, spent, false, false);
        sendReady(level, spent, true, false);
        endLines();
    }

    /** Whether a chunk where the player looks, or stands near, still waits for room in their line. */
    public static boolean owesInSight(ServerLevel level, ServerPlayer p) {
        Debt debt = get(level).owed.get(p.getUUID());
        if (debt == null) return false;
        List<ServerPlayer> one = List.of(p);
        for (LongIterator c = debt.chunks().iterator(); c.hasNext(); ) if (inSight(one, new ChunkPos(c.nextLong()))) return true;
        return false;
    }

    /**
     * Sends what a flash has just burnt in sight at once, out of the next tick's share: a tick is a tenth of the time the picture is white. Called again and again
     * while the view is written, for who is on a line of room for a few at a time.
     */
    public static void sendFlash(ServerLevel level) {
        ChunkDelivery world = get(level);
        if (world.ready.isEmpty()) return;
        world.sendReady(level, world.early, false, true);
        world.endLines();
    }

    private void endLines() {
        using.forEach((p, line) -> line.end(p));
        using.clear();
    }

    /**
     * What a slow line had no room for, as the chunk is now, the nearest first. A slow player's debt is no one else's: it takes nothing from the others' budget, and they get the
     * chunk in time. Who has left the chunk behind gets it into their far picture: {@link VoxyLods} passed them over while they held it.
     */
    private void sendOwed(ServerLevel level, Object2IntOpenHashMap<ServerPlayer> spent) {
        Long2ObjectOpenHashMap<ClientboundLevelChunkWithLightPacket> made = new Long2ObjectOpenHashMap<>();
        for (Iterator<Map.Entry<UUID, Debt>> it = owed.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Debt> debt = it.next();
            LongLinkedOpenHashSet chunks = debt.getValue().chunks();
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(debt.getKey());
            if (p == null || p.connection != debt.getValue().connection()) {
                left(debt.getKey(), chunks);
                it.remove();
                continue;
            }
            ChunkLine line = ChunkLine.of(p);
            // in another dimension: what they left here is settled when they are back
            boolean here = p.level() == level;
            if (here) {
                for (LongIterator c = chunks.iterator(); c.hasNext(); ) {
                    long key = c.nextLong();
                    if (p.getChunkTrackingView().contains(ChunkPos.getX(key), ChunkPos.getZ(key))) continue;
                    c.remove();
                    DhUpdates.mark(level, new ChunkPos(key), level.getGameTime());
                }
                while (!chunks.isEmpty() && spent.getInt(p) < perTick && free(p, line)) {
                    long key = nearest(chunks, p.chunkPosition());
                    chunks.remove(key);
                    LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
                    // still to go by the game itself, as it is by then; or changed again: that delivery is theirs too
                    if (chunk == null || p.connection.chunkSender.isPending(key) || wholeWaiting.containsKey(key)) continue;
                    ClientboundLevelChunkWithLightPacket packet = made.get(key);
                    if (packet == null) made.put(key, packet = new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null));
                    send(p, packet, line);
                    spent.addTo(p, 1);
                    owedChunks++;
                }
            }
            if (chunks.isEmpty()) it.remove();
            // by the world they are in: another one's debt must not say for it that nothing waits
            if (line != null) line.owes(get(p.serverLevel()).owed.containsKey(p.getUUID()));
        }
    }

    /** Keeps what was owed to a player who has left. */
    void left(UUID player, LongLinkedOpenHashSet chunks) {
        LongLinkedOpenHashSet all = away.remove(player);
        if (all == null) all = chunks;
        else all.addAll(chunks);
        away.put(player, all);
        if (away.size() > AWAY_MOST) away.pollFirstEntry();
    }

    /** Whether something is kept for a player who has left (for tests). */
    boolean keeps(UUID player) {
        return away.containsKey(player);
    }

    /**
     * Who logs in again gets from the game what stands round them, as it is; what they left with and do not see now goes into their far picture, once the client has said
     * that it has one ({@link VoxyLods#shows}: some ticks after the login). As any change, not to who is farther than a far picture reaches.
     */
    private void settleAway(ServerLevel level) {
        for (Iterator<Map.Entry<UUID, LongLinkedOpenHashSet>> it = away.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, LongLinkedOpenHashSet> left = it.next();
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(left.getKey());
            if (p == null || p.level() != level) continue;
            boolean shows = VoxyLods.shows(p);
            if (!shows && p.tickCount < SAYS_WITHIN) continue;
            it.remove();
            if (!shows) continue;
            for (LongIterator c = left.getValue().iterator(); c.hasNext(); ) {
                long key = c.nextLong();
                if (!p.getChunkTrackingView().contains(ChunkPos.getX(key), ChunkPos.getZ(key))) DhUpdates.mark(level, new ChunkPos(key), level.getGameTime());
            }
        }
    }

    private static long nearest(LongLinkedOpenHashSet chunks, ChunkPos to) {
        long best = chunks.firstLong(), least = Long.MAX_VALUE;
        for (LongIterator c = chunks.iterator(); c.hasNext(); ) {
            long key = c.nextLong(), dx = ChunkPos.getX(key) - to.x, dz = ChunkPos.getZ(key) - to.z, far = dx * dx + dz * dz;
            if (far < least) {
                least = far;
                best = key;
            }
        }
        return best;
    }

    private void send(ServerPlayer p, ClientboundLevelChunkWithLightPacket packet, @Nullable ChunkLine line) {
        if (line != null && using.putIfAbsent(p, line) == null) line.begin();
        p.connection.send(packet);
    }

    /** Whether the line takes this tick's chunks: asked once a tick, before the first of them. */
    private boolean free(ServerPlayer p, @Nullable ChunkLine line) {
        return line == null || using.containsKey(p) || line.free();
    }

    /** Those in view and, {@code behind}, after them those out of sight; {@code burnt}: only a flash's. */
    private void sendReady(ServerLevel level, Object2IntOpenHashMap<ServerPlayer> spent, boolean behind, boolean burnt) {
        long now = level.getGameTime();
        Object2IntOpenHashMap<ServerPlayer> slice = new Object2IntOpenHashMap<>();
        int full = 0, lateFull = 0, players = level.players().size(), unseen = 0;
        for (int n : spent.values()) {
            if (n >= perTick) full++;
            if (n >= 2 * perTick) lateFull++;
        }
        for (Iterator<Ready> it = ready.iterator(); it.hasNext(); ) {
            Ready r = it.next();
            PendingWhole pending = wholeWaiting.get(r.key());
            if (pending == null || pending.revision != r.revision()) {
                // a later write superseded this revision; its own fence queues it again
                it.remove();
                continue;
            }
            if (burnt && !pending.flash) continue;
            // found by the first pass of this tick
            if (behind && pending.unseen != now) continue;
            long pace = now - pending.readySince;
            // what waited out of sight is no late clump until it has waited its turn as well
            boolean late = behind ? pace >= UNSEEN_LIMIT + READY_LIMIT : now - pending.firstWrite >= READY_LIMIT;
            // every player in the level used up this entry's budget: skip the lookups (in the first pass the look is still to be asked)
            boolean flash = pending.flash && !behind;
            if (players > 0 && lateFull >= players && !flash || behind && players > 0 && !late && full >= players) continue;
            if (behind && pace < UNSEEN_LIMIT && unseen >= unseenPerTick()) continue;
            ChunkHolder holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(r.key());
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(r.key()), ChunkPos.getZ(r.key()));
            if (chunk != pending.chunk || holder == null) {
                // unloaded meanwhile: a player who loads it again gets it as it is now
                it.remove();
                wholeWaiting.remove(r.key());
                gone++;
                continue;
            }
            List<ServerPlayer> viewers = viewers(holder);
            if (!behind && !viewers.isEmpty() && unseen(viewers, chunk.getPos())) {
                pending.unseen = now;
                continue;
            }
            boolean within = budget(viewers, spent, perTick);
            if (!within && !(late && budget(viewers, spent, 2 * perTick)) && !(flash && budget(viewers, spent, perTick * FLASH_PER_TICK / PER_TICK) && lines(viewers, slice))) continue;
            if (behind && pace < UNSEEN_LIMIT) unseen++;
            it.remove();
            wholeWaiting.remove(r.key());
            if (viewers.isEmpty()) continue;
            // made for the first who has room: hundreds may be ready in a tick for a player who takes none of them yet
            ClientboundLevelChunkWithLightPacket packet = null;
            for (ServerPlayer p : viewers) {
                ChunkLine line = ChunkLine.of(p);
                Debt debt = owed.get(p.getUUID());
                if (line != null && (debt != null || !free(p, line))) {
                    if (debt == null) {
                        owed.put(p.getUUID(), debt = new Debt(p.connection, new LongLinkedOpenHashSet()));
                        line.owes(true);
                    }
                    debt.chunks().add(r.key());
                    continue;
                }
                if (packet == null) packet = new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null);
                send(p, packet, line);
                if (line != null) slice.addTo(p, 1);
                int sent = spent.addTo(p, 1) + 1;
                if (sent == perTick) full++;
                if (sent == 2 * perTick) lateFull++;
            }
            long lag = now - pending.firstWrite;
            wholeChunks++;
            wholePositions += pending.positions;
            lagTicksSum += lag;
            lagTicksMax = Math.max(lagTicksMax, lag);
            paceSum += pace;
            paceMax = Math.max(paceMax, pace);
            if (!within) paceForced++;
        }
    }

    /** Whole chunks out of sight that go a tick before their limit: a quarter of the budget. */
    static int unseenPerTick() {
        return Math.max(1, perTick / 4);
    }

    /** A player's look, asked for once where it is held against thousands of chunks. */
    public record Look(net.minecraft.server.level.ChunkTrackingView view, double x, double z, float yaw, float pitch, boolean elsewhere) {
        public static Look of(ServerPlayer p) {
            return new Look(p.getChunkTrackingView(), p.getX(), p.getZ(), p.getYHeadRot(), p.getXRot(), looksElsewhere(p));
        }

        public boolean holds(ChunkPos pos) {
            return view.contains(pos);
        }

        /** The same as {@link ChunkDelivery#inSight}. */
        public boolean inSight(ChunkPos pos) {
            return holds(pos) && (elsewhere || !unseen(pos.getMiddleBlockX() - x, pos.getMiddleBlockZ() - z, yaw, pitch));
        }
    }

    /** Whether one of the players who hold the chunk looks towards it or stands near it. */
    public static boolean inSight(List<ServerPlayer> players, ChunkPos pos) {
        for (ServerPlayer p : players) if (p.getChunkTrackingView().contains(pos) && !unseen(List.of(p), pos)) return true;
        return false;
    }

    /** Whether none of the viewers looks towards the chunk or stands near it. */
    private static boolean unseen(List<ServerPlayer> viewers, ChunkPos pos) {
        for (ServerPlayer p : viewers) {
            if (looksElsewhere(p) || !unseen(pos.getMiddleBlockX() - p.getX(), pos.getMiddleBlockZ() - p.getZ(), p.getYHeadRot(), p.getXRot())) return false;
        }
        return true;
    }

    /** Who watches through another's eyes or a weapon's camera looks elsewhere, and a rider's look may be the craft's own. */
    private static boolean looksElsewhere(ServerPlayer p) {
        return p.getCamera() != p || p.isPassenger() || CameraLink.current(p).isPresent();
    }

    /** Whether the way a player's head is turned does not tell what he sees: he looks elsewhere, or steeply up or down. */
    public static boolean looksRound(ServerPlayer p) {
        return Math.abs(p.getXRot()) > STEEP || looksElsewhere(p);
    }

    /** Whether a chunk centred (dx, dz) from a viewer who looks along {@code yaw} and {@code pitch}, degrees, is out of sight. */
    static boolean unseen(double dx, double dz, float yaw, float pitch) {
        double away = Math.sqrt(dx * dx + dz * dz);
        if (away < NEAR || Math.abs(pitch) > STEEP) return false;
        double a = Math.toRadians(yaw);
        return -Math.sin(a) * dx + Math.cos(a) * dz < ASIDE * away;
    }

    /** Whether none of those on a line has had a tick's share of whole chunks at one go. */
    private static boolean lines(List<ServerPlayer> players, Object2IntOpenHashMap<ServerPlayer> slice) {
        for (ServerPlayer p : players) if (slice.getInt(p) >= perTick) return false;
        return true;
    }

    /** Whether every viewer has had fewer than {@code limit} whole chunks this tick; one who is owed some gets this one later anyway. */
    private boolean budget(List<ServerPlayer> players, Object2IntOpenHashMap<ServerPlayer> spent, int limit) {
        for (ServerPlayer p : players) if (spent.getInt(p) >= limit && !owed.containsKey(p.getUUID())) return false;
        return true;
    }

    /**
     * Before the world ticks (its chunk cache broadcasts light changes at the end of its tick): send ready chunks, then
     * drop the pending light broadcast of chunks still waiting to go whole; the whole chunk carries their light.
     */
    public static void onLevelTickPre(LevelTickEvent.Pre e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        ChunkDelivery w = get(level);
        w.sendReady(level);
        if (w.wholeWaiting.isEmpty()) return;
        long now = level.getGameTime();
        for (var it = w.wholeWaiting.long2ObjectEntrySet().fastIterator(); it.hasNext(); ) {
            var en = it.next();
            PendingWhole pending = en.getValue();
            long key = en.getLongKey();
            pending.expireHold(now);
            if (!pending.holding) {
                // The latest fence can still deliver the blocks after the vanilla light broadcast resumes.
                if (level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key)) != pending.chunk) {
                    it.remove();
                    gone++;
                }
                continue;
            }
            ChunkHolder holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(key);
            if (holder != null && holder.getTickingChunk() == pending.chunk && hold(holder)) held++;
        }
    }

    /** Clear the holder's pending light broadcast; whether there was one. */
    public static boolean hold(ChunkHolder holder) {
        boolean any = !holder.skyChangedLightSectionFilter.isEmpty() || !holder.blockChangedLightSectionFilter.isEmpty();
        holder.skyChangedLightSectionFilter.clear();
        holder.blockChangedLightSectionFilter.clear();
        return any;
    }

    /** The client asks of chunks no ruins came for. The answer goes after all that was sent to them before; of what it has lost the chunk itself follows, when the line takes it. */
    public static void asked(C2S.ChunksAsked packet, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer p) asked(p, packet);
    }

    static void asked(ServerPlayer p, C2S.ChunksAsked packet) {
        if (!(p.level() instanceof ServerLevel level)) return;
        long[] hidden = standing(level, p, packet.hidden().stream().mapToLong(Long::longValue).toArray()), lost = standing(level, p, packet.lost().stream().mapToLong(Long::longValue).toArray());
        if (hidden.length + lost.length == 0) return;
        PacketDistributor.sendToPlayer(p, new S2C.ChunksStand(java.util.stream.LongStream.concat(java.util.Arrays.stream(hidden), java.util.Arrays.stream(lost)).limit(C2S.ChunksAsked.MAX).toArray()));
        if (lost.length > 0) get(level).owed.computeIfAbsent(p.getUUID(), k -> new Debt(p.connection, new LongLinkedOpenHashSet())).chunks().addAll(new LongArrayList(lost));
    }

    /** GameTest only: the client asks for this chunk anew. */
    public static void lost(ServerPlayer p, ChunkPos chunk) {
        asked(p, new C2S.ChunksAsked(List.of(), List.of(chunk.toLong())));
    }

    /** Those of which the player has got the last word: no ruins are to be written, nothing waits for its light, for the others' budget or for the player's line. */
    public static long[] standing(ServerLevel level, ServerPlayer p, long[] chunks) {
        ChunkDelivery world = get(level);
        Debt debt = world.owed.get(p.getUUID());
        NuclearWorld nuclear = NuclearWorld.get(level);
        return java.util.Arrays.stream(chunks).filter(c -> p.getChunkTrackingView().contains(ChunkPos.getX(c), ChunkPos.getZ(c)) && !world.wholeWaiting.containsKey(c) && (debt == null || !debt.chunks().contains(c))
                && !p.connection.chunkSender.isPending(c) && !nuclear.ruinsComing(c)).toArray();
    }

    /** Whether the chunk waits to go whole (GameTests). */
    public static boolean waiting(ServerLevel level, ChunkPos pos) {
        return get(level).wholeWaiting.containsKey(pos.toLong());
    }

    /** A further write to the same live chunk joins its pending whole delivery, regardless of size. */
    public static boolean waiting(ServerLevel level, LevelChunk chunk) {
        PendingWhole pending = get(level).wholeWaiting.get(chunk.getPos().toLong());
        return pending != null && pending.chunk == chunk;
    }

    /**
     * Deliver blackout lamps switched in place in a live chunk (server thread; the sections are written and their light
     * checks queued): as section deltas, or whole after its light when they are many, the chunk has more lamps to switch
     * in a later pass ({@code more}: a budgeted unit stops mid-chunk, and the threshold is about the chunk, not the
     * pass), or a whole delivery is already pending. The ruins decide the same way ({@code RuinWrite}).
     */
    public static void lamps(ServerLevel level, LevelChunk chunk, LongList positions, boolean more) {
        if (positions.isEmpty()) return;
        ChunkHolder holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(chunk.getPos().toLong());
        boolean ticking = holder != null && holder.getTickingChunk() != null && !viewers(holder).isEmpty();
        if ((ticking && (more || whole(positions.size()))) || waiting(level, chunk)) {
            lampWhole += positions.size();
            wholeAfterLight(level, chunk, positions.size());
            return;
        }
        if (ticking) {
            deltas(positions.size());
            lampDeltas += positions.size();
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 0; i < positions.size(); i++) level.getChunkSource().blockChanged(m.set(positions.getLong(i)));
    }

    /** Summary line part; resets the counters. */
    public static String describe() {
        String s = String.format(java.util.Locale.ROOT,
                "whole chunks %d (%d positions, sent %.1f ticks after the write on average, at most %d; waited for the "
                        + "viewers' %d a tick %.1f ticks on average, at most %d, sent beyond it %d ticks after the write %d; unloaded first %d; later over a slow line %d; "
                        + "light broadcasts held for them %d, holds expired %d), section deltas %d positions in %d chunks; "
                        + "of the positions blackout lamps: %d whole, %d as deltas",
                wholeChunks, wholePositions, wholeChunks == 0 ? 0.0 : (double) lagTicksSum / wholeChunks, lagTicksMax, PER_TICK,
                wholeChunks == 0 ? 0.0 : (double) paceSum / wholeChunks, paceMax, READY_LIMIT, paceForced, gone, owedChunks, held, expired,
                deltaPositions, deltaChunks, lampWhole, lampDeltas);
        wholeChunks = wholePositions = deltaChunks = deltaPositions = lagTicksSum = lagTicksMax = gone = held = expired = 0;
        paceSum = paceMax = paceForced = owedChunks = 0;
        lampWhole = lampDeltas = 0;
        return s;
    }
}
