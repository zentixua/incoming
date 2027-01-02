package ua.zentix.incoming.compat;

import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.net.ChunkLine;
import ua.zentix.incoming.net.LodBatchFlow;
import ua.zentix.incoming.net.LodDiag;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.world.FarLods;
import ua.zentix.incoming.registry.ModAttachments;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * World changes made by the mod, for players' Voxy LODs ({@code client/VoxyIngest}): alongside Distant Horizons through
 * the same path ({@link DhUpdates}: loaded chunk marks, copies of chunks outside the world, heavy-zone copies at the front).
 * Voxy is a client mod with no server component: it builds its LODs from chunks received by the client and cannot see
 * changes in chunks the client does not have (distant ruins, detonation scorch and district darkness —
 * {@code nuclear/world/FarLods} copies, present neither in the world nor on disk; a crater in a server-loaded chunk far
 * from the player). The server therefore sends such chunks to players with Voxy ({@link C2S.LodMods}) via
 * {@link S2C.VoxyChunk} (sections with light — {@link LodSections}).
 * <ul>
 * <li>Recipients: players in the same world with Voxy within {@link FarLods#FAR_CHUNKS} chunks who do not have this chunk
 * (Voxy rebuilds chunks the player sees itself from vanilla packets).</li>
 * <li>Rate: as fast as the client acknowledges, within a window of unacknowledged bytes that follows the queue it builds
 * ({@link LodBatchFlow}, {@link #WINDOW_MIN}–{@link #WINDOW_MAX}), sent by
 * its network event loop with one chunk write outstanding and headroom left for game packets. The player queue is
 * limited to {@link #QUEUE_BYTES}, a fresh copy of a chunk replaces its waiting copy. Queue space is {@link #room}:
 * {@link DhUpdates} uses it to deliver chunks even without DH.</li>
 * <li>A copy is built in the background (light from its blocks, {@link CopyLight}); a loaded chunk is snapshotted on the
 * server thread.</li>
 * </ul>
 * With LOD Server Support on the server: it broadcasts world-saved chunks itself (live chunk or disk — already with ruins),
 * but a chunk outside the world is sent only on the client's first comparison, from disk, so intact: the client reports
 * such a chunk ({@link C2S.VoxyStale}) and the server resends the copy ({@link #stale}). Non-persistent attachment of the
 * main world: server players, their queues and copies being built.
 */
public final class VoxyLods {
    /** Headroom below Netty's high watermark for normal game traffic (transport policy, not a physical quantity). */
    static final int WRITE_HEADROOM = 16 * 1024;
    /** Even with a raised Netty watermark, do not add LODs behind more than this many pending bytes. */
    static final int MAX_PENDING_BYTES = 32 * 1024;
    /**
     * Most bytes sent and not yet acknowledged by the client, whatever buffers lie between (Netty, kernel,
     * proxy, line): what can wait ahead of game packets. Counted at the wire, times {@link #WIRE_RATIO}: 2.5 MiB is
     * about 275 KB on the wire, just above the 240 KB that Artem's LTE link (4.5 MB/s, 54 ms round trip) holds in
     * flight, so such a line stays full. One chunk larger than the window goes alone.
     */
    static final int WINDOW_MAX = 5 << 19;
    /**
     * Section bytes per byte on the wire for ruin chunks as sent (trimmed to what the strike changed, deflated): 9.5
     * (341.5 MB of sections in 35.8 MB, 14 282 chunks after a 300 kt strike, Zearth rig 28.11.2026). The window's sizes are
     * in section bytes at this ratio, whatever a chunk's own is ({@link Viewer#pump}).
     */
    static final double WIRE_RATIO = 9.5;
    /** The window never closes below this: two batches, so acknowledgements keep coming on any line. */
    static final int WINDOW_MIN = 128 * 1024;
    /**
     * Our own queue the window allows beyond the line's bandwidth-delay product ({@link LodBatchFlow}): LEDBAT's largest
     * TARGET (RFC 6817). It is also how much of another sender's queue (LSS on the same connection) the window holds its
     * share against: after a strike with LSS re-sending columns, mark-to-ack times on the LTE rig were 65 ms above base
     * at p90 (26.11.2026). A 25 ms target there gave ruins 6 % of the line beside a 100 ms foreign queue (simulation,
     * `VoxyLodsSharedLineTest`), this one 38 %. On slow lines it is the queue game packets wait behind while a backlog
     * streams, 88–222 ms from 4.5 down to 0.6 MB/s (`slowerLinesKeepTheLineFullWithAShortQueue`). A socket that caps
     * unsent data (`tcp_notsent_lowat`; rig: at most 47 KB unsent, against 2.5 MB without) leaves the window's bytes
     * beyond TCP's own window in the stock, behind game packets (by mechanism, not measured on a slow line).
     */
    static final long TARGET_NANOS = 100_000_000;
    /** A batch mark, so an acknowledgement, at least every this many section bytes: the window refills as chunks land. */
    static final int BATCH_BYTES = 64 * 1024;
    /**
     * Chunks the server thread keeps ready on the network event loop, topped up every tick: the window plus what a fast
     * line sends within a tick, so acknowledgements between ticks find chunks to send. It is also the one rate ceiling:
     * 3.5 MiB a tick, 70 MiB/s of sections at 20 TPS (about 7.7 MB/s on the wire at {@link #WIRE_RATIO}).
     */
    static final int STOCK_BYTES = 7 << 19;
    /**
     * Chunks a player gets in a tick at most. Voxy builds the mesh of each anew on every core it has, some 26 ms of a laptop's processor a chunk (RTX 4060 laptop, a city under 15 kt,
     * 26.12.2026: 13 911 chunks in 26 s held all cores at 91-99 % for ten seconds, 8 FPS).
     */
    static final int CHUNKS_A_TICK = 12;
    /**
     * And while that processor is full: in the first seconds of the same strike 14 of its 16 threads were busy, the frame waited for a core and ran a third slower on it (26.12.2026).
     * What stood tallest still goes, and the rest is made up for as soon as there is room (est.).
     */
    static final int CHUNKS_AT_LEAST = 4;
    /** So many reports in a row of a full processor, half a second each or more: it is no longer a strike's first seconds but a slow machine, and the far city may not wait for minutes (est.). */
    static final int FULL_AT_MOST = 8;
    /** Most a tick while the player's processor has cores to spare: from the sixth second on half of that laptop's had nothing to do, and the towers of the far city still waited (est.). */
    static final int CHUNKS_AT_MOST = 48;
    /** The pace grows below the first and falls above the second load of the player's processor, percent ({@link C2S.LodBatchReceived#load}). */
    private static final int SPARE = 70, FULL = 85;
    /** Side of a square of chunks sent together, as a power of two: its neighbours share meshes, which are then built once and not for each of them. */
    static final int TILE = 3;
    /** Section bytes one pump task writes before it yields the event loop to other connections and game packets. */
    static final int PUMP_BYTES = 256 * 1024;
    /**
     * Chunks per player whose last bytes are remembered ({@link Viewer#offer}): no more than the client remembers to
     * report LSS overwrites of ({@link C2S.VoxyStale#REMEMBERED}), 4 MiB of map at most.
     */
    static final int REMEMBERED = C2S.VoxyStale.REMEMBERED;
    /** Maximum waiting player queue size; this does not bound bytes already handed to the connection. */
    static final long QUEUE_BYTES = 48L << 20;
    /**
     * How full of it {@link #room} still asks for chunks, and how full for those where something tall has fallen. At {@link #CHUNKS_A_TICK} a city's wave fills it for tens of seconds, and
     * what does not fit is lost for good: the rest is for chunks larger than was thought and for those still being built. Grass and soot may not take the room of falling towers.
     */
    static final long ASKED_BYTES = 16L << 20, FALLEN_BYTES = 40L << 20;
    /** Estimated chunk size (for {@link #room}): 24 sections with palettes and surface light — ~40 KB before compression. */
    static final int CHUNK_BYTES = 40 * 1024;
    /** From so many waiting chunks on their own mean size counts: a city's copies are of 10 KB. */
    private static final int ENOUGH = 64;
    /**
     * Maximum LSS-overwritten chunks a player can report per second: each costs a disk header read or a read and copy;
     * the client itself reports at most {@link C2S.VoxyStale#PER_TICK} per tick; excess reports are dropped.
     */
    static final int STALE_PER_SECOND = 256;
    /**
     * A client with a waiting queue that acknowledges fewer section bytes than this in so many ticks no longer sets the pace
     * for the others: 4 MiB in 30 s is 15 KB/s on the wire ({@link #WIRE_RATIO}), a line the game itself does not play on (est.).
     */
    static final long LEAST_TAKEN = 4L << 20;
    static final int JUDGE_TICKS = 600;

    /**
     * Player with Voxy. The server thread keeps their chunks in order (chunk → packet; a fresh copy replaces a waiting one
     * in place) and hands at most {@link #STOCK_BYTES} at a time to the connection's network event loop, which sends them
     * within the acknowledged window ({@link LodBatchFlow}) as Netty allows and continues on each acknowledgement
     * without waiting for a server tick.
     */
    static final class Viewer {
        final LinkedHashMap<Long, S2C.VoxyChunk> queue = new LinkedHashMap<>();
        long bytes, dropped;
        /** Chunks written to the connection (event loop), read and reset by the server thread's minute report. */
        final AtomicLong sent = new AtomicLong();
        @Nullable
        private final Channel channel;
        private final BiConsumer<CustomPacketPayload, PacketSendListener> transport;
        /** Server thread → event loop: chunks taken from the queue, not yet written. */
        private final ConcurrentLinkedQueue<S2C.VoxyChunk> stock = new ConcurrentLinkedQueue<>();
        private final AtomicLong stockBytes = new AtomicLong();
        private final AtomicBoolean pumpQueued = new AtomicBoolean();
        /** Event loop only. */
        final LodBatchFlow flow = new LodBatchFlow(WINDOW_MIN, WINDOW_MAX, BATCH_BYTES, TARGET_NANOS);
        private final LongSupplier clock;
        /** One chunk write outstanding, from hand-over to the write completion callback. Event loop only. */
        private boolean writing, pumping;
        /** {@link LodDiag}: mark times by batch ID (event loop); chunks and bytes written this second, bytes in flight. */
        private final ArrayDeque<long[]> diagMarks = new ArrayDeque<>();
        private volatile long diagInFlight, diagWindow;
        private volatile int diagChunks;
        private volatile long diagBytes;

        Viewer(@Nullable Channel channel, BiConsumer<CustomPacketPayload, PacketSendListener> transport) {
            this(channel, transport, System::nanoTime);
        }

        /** Bytes that went to the player's wire so far ({@link ChunkLine#wire}); null: no line, section bytes count as they are. */
        @Nullable
        private final LongSupplier wire;

        Viewer(@Nullable Channel channel, BiConsumer<CustomPacketPayload, PacketSendListener> transport, LongSupplier clock) {
            this(channel, transport, clock, null);
        }

        Viewer(@Nullable Channel channel, BiConsumer<CustomPacketPayload, PacketSendListener> transport, LongSupplier clock, @Nullable LongSupplier wire) {
            this.wire = wire;
            this.channel = channel;
            this.transport = transport;
            this.clock = clock;
        }

        static Viewer of(ServerPlayer player) {
            Connection connection = player.connection.getConnection();
            // Straight to the Connection, which writes at once on its own event loop; the player's send wrapper only
            // adds NeoForge's channel check, already passed: the client announced Voxy with this mod's own packet.
            ChunkLine line = ChunkLine.of(connection.channel());
            return new Viewer(connection.channel(), (packet, listener) -> connection.send(new ClientboundCustomPayloadPacket(packet), listener), System::nanoTime, line == null ? null : line::wire);
        }

        /**
         * Server thread. A chunk with the same bytes as the last one queued for this player in this world is not sent
         * again: its Voxy already has it (2 719 of 17 390 chunks after a 300 kt strike, 28.11.2026), and a Flashback
         * recording would keep each copy. Whatever else writes the chunk into the client's Voxy {@link #forget}s it:
         * the server sending the chunk itself (Voxy rebuilds what the player sees) and LOD Server Support (its overwrite
         * reported by the client).
         */
        void offer(long chunk, S2C.VoxyChunk packet) {
            offer(chunk, packet, print(packet.sections()));
        }

        void offer(long chunk, S2C.VoxyChunk packet, long print) {
            if (last.containsKey(chunk) && last.get(chunk) == print) {
                repeats++;
                return;
            }
            S2C.VoxyChunk was = queue.remove(chunk);
            if (was != null) bytes -= was.sections().length;
            if (bytes + packet.sections().length > QUEUE_BYTES) {
                dropped++;
                last.remove(chunk);
                return;
            }
            queue.put(chunk, packet);
            bytes += packet.sections().length;
            // a bound, not a cache policy: past it, chunks may go again once
            if (last.size() >= REMEMBERED) last.clear();
            last.put(chunk, print);
        }

        /** The client's Voxy no longer holds what was sent for {@code chunk}: the player received it or LSS wrote it. */
        void forget(long chunk) {
            last.remove(chunk);
        }

        /** Last queued bytes by chunk, as {@link #print}: server thread. */
        private final it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap last = new it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap();
        /** Chunks not sent again since the minute report: same bytes as the last queued ({@link #offer}). */
        long repeats;

        /** Chunks a tick now. */
        private volatile float pace = CHUNKS_A_TICK;
        /** Reports in a row of a full processor. Event loop. */
        private int full;

        /** Event loop: the player's processor is {@code load} percent busy; -1: not known. */
        void loaded(int load) {
            if (load < 0) return;
            full = load > FULL ? full + 1 : 0;
            if (load < SPARE) pace = Math.clamp(pace * 1.4f, CHUNKS_A_TICK, CHUNKS_AT_MOST);
            else if (full == 0 || full > FULL_AT_MOST) pace = Math.max(pace > CHUNKS_A_TICK && full > 0 ? pace * .7f : pace, CHUNKS_A_TICK);
            else pace = pace > CHUNKS_A_TICK ? Math.max(pace * .7f, CHUNKS_A_TICK) : CHUNKS_AT_LEAST;
        }

        /** Server thread, every tick: top up the event loop's stock and let it send. Never waits for the network. */
        void drain() {
            if (queue.isEmpty()) pace = CHUNKS_A_TICK;
            stockUp((int) pace);
            if (!stock.isEmpty()) schedulePump();
        }

        /** Any thread: one pump task at a time on the connection's event loop. */
        private void schedulePump() {
            if (channel == null || !channel.isActive() || !pumpQueued.compareAndSet(false, true)) return;
            channel.eventLoop().execute(() -> {
                pumpQueued.set(false);
                pump();
            });
        }

        void stockUp() {
            stockUp(Integer.MAX_VALUE);
        }

        /** Server thread: up to {@code most} chunks, square by square ({@link #TILE}): first where the tallest thing to the player's eye has fallen, then the nearest. */
        private void stockUp(int most) {
            while (most > 0 && !queue.isEmpty() && stockBytes.get() < STOCK_BYTES) {
                long tile = firstTile();
                for (Iterator<Map.Entry<Long, S2C.VoxyChunk>> q = queue.entrySet().iterator(); q.hasNext() && most > 0 && stockBytes.get() < STOCK_BYTES; ) {
                    Map.Entry<Long, S2C.VoxyChunk> e = q.next();
                    if (tile(e.getKey()) != tile) continue;
                    S2C.VoxyChunk packet = e.getValue();
                    q.remove();
                    fallen.remove((long) e.getKey());
                    bytes -= packet.sections().length;
                    stock.add(packet);
                    stockBytes.addAndGet(packet.sections().length);
                    most--;
                }
            }
        }

        private static long tile(long chunk) {
            return ChunkPos.asLong(ChunkPos.getX(chunk) >> TILE, ChunkPos.getZ(chunk) >> TILE);
        }

        /** Of the waiting chunks' squares, the one where something has fallen that stood tallest to the player's eye; where nothing has, the nearest; of equal ones, the one that waits longest. */
        private long firstTile() {
            long best = 0, least = Long.MAX_VALUE;
            double most = 0;
            for (long chunk : queue.keySet()) {
                int fell = fallen.get(chunk);
                if (fell == 0 && most > 0) continue;
                long tile = tile(chunk);
                if (fell > 0) {
                    double seen = fell / Math.max(1, Math.hypot(ChunkPos.getX(chunk) - atX, ChunkPos.getZ(chunk) - atZ));
                    if (seen > most) {
                        most = seen;
                        best = tile;
                    }
                    continue;
                }
                long dx = ChunkPos.getX(tile) - (atX >> TILE), dz = ChunkPos.getZ(tile) - (atZ >> TILE), far = dx * dx + dz * dz;
                if (far < least) {
                    least = far;
                    best = tile;
                }
            }
            return best;
        }

        /** By how many blocks a chunk's top has fallen since the player last got it, whichever of its copies is the one that waits. */
        private final it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap fallen = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();

        void fell(long chunk, int blocks) {
            if (fallen.size() >= REMEMBERED) fallen.clear();
            fallen.put(chunk, Math.max(blocks, fallen.get(chunk)));
        }

        /** Chunk the player is in. */
        private int atX, atZ;

        long stockBytes() {
            return stockBytes.get();
        }

        /** Server thread: a dimension change drops what the client no longer needs, including the stock. */
        void clear() {
            queue.clear();
            last.clear();
            fallen.clear();
            bytes = 0;
            for (S2C.VoxyChunk packet; (packet = stock.poll()) != null; ) stockBytes.addAndGet(-packet.sections().length);
        }

        /**
         * Event loop: write stocked chunks while the window has room and Netty has headroom for game packets, one
         * outstanding write at a time (its completion continues here), then mark the batch for acknowledgement.
         */
        void pump() {
            if (pumping) return; // a write completed synchronously inside this loop
            pumping = true;
            long written = 0;
            try {
                while (!writing && transportWritable(channel) && flow.hasRoom()) {
                    if (written >= PUMP_BYTES) {
                        schedulePump(); // yield: the event loop serves other connections and this player's game packets
                        break;
                    }
                    S2C.VoxyChunk packet = stock.poll();
                    if (packet == null) break;
                    int size = packet.sections().length;
                    stockBytes.addAndGet(-size);
                    writing = true;
                    long before = wire == null ? 0 : wire.getAsLong();
                    try {
                        transport.accept(packet, PacketSendListener.thenRun(this::written));
                    } catch (RuntimeException | Error error) {
                        writing = false;
                        throw error;
                    }
                    // what the line carries, in section bytes of a usual chunk: burnt grass packs forty times, a ruined house five, and the grass's pace is not the line's
                    flow.chunkSent(wire == null ? size : (int) ((wire.getAsLong() - before) * WIRE_RATIO));
                    written += size;
                    sent.incrementAndGet();
                    if (LodDiag.ON) {
                        diagChunks++;
                        diagBytes += size;
                    }
                    if (flow.markDue(!stock.isEmpty())) mark();
                }
                // A small mark needs no Netty headroom: without it the client could never acknowledge the last chunks.
                if (flow.markDue(!stock.isEmpty() && (writing || transportWritable(channel)))) mark();
            } finally {
                pumping = false;
            }
            if (LodDiag.ON) {
                diagInFlight = flow.inFlight();
                diagWindow = flow.window();
            }
        }

        /**
         * Write completion. Inside {@link #pump} its loop continues; otherwise pump as a new task: Netty completes the
         * write before it subtracts the bytes from the channel's pending count, so a pump from here would see a full
         * channel and stop until the next tick.
         */
        private void written() {
            writing = false;
            if (!pumping) schedulePump();
        }

        private void mark() {
            int id = flow.mark(clock.getAsLong());
            if (LodDiag.ON) {
                diagMarks.add(new long[]{id, LodDiag.now()});
                LodDiag.log("srv mark batch=%d chunks=%d inFlight=%d stock=%d", id, flow.markedChunks(), flow.inFlight(), stockBytes.get());
            }
            transport.accept(new S2C.LodBatchFinished(id, flow.markedChunks()), null);
        }

        /** Event loop: the client acknowledged marks up to {@code id}; send what the freed window allows. */
        void acknowledged(int id) {
            long before = flow.inFlight();
            boolean accepted = flow.acknowledge(id, clock.getAsLong());
            acknowledged.addAndGet(before - flow.inFlight());
            if (LodDiag.ON) {
                long markedAt = 0;
                while (!diagMarks.isEmpty() && diagMarks.peek()[0] <= id) markedAt = diagMarks.poll()[1];
                LodDiag.log("srv ack batch=%d ok=%s markToAckMs=%d inFlight=%d window=%d", id, accepted, markedAt == 0 ? -1 : LodDiag.now() - markedAt,
                        flow.inFlight(), flow.window());
            }
            if (accepted) pump();
        }

        private static boolean transportWritable(@Nullable Channel channel) {
            if (channel == null || !channel.isActive() || !channel.isWritable() || ChunkLine.owes(channel)) return false;
            long room = channel.bytesBeforeUnwritable();
            long pending = channel.config().getWriteBufferHighWaterMark() - room;
            return room >= WRITE_HEADROOM && pending <= MAX_PENDING_BYTES;
        }

        void diagSecond(String name, int latencyMs) {
            int chunks = diagChunks;
            long sentBytes = diagBytes;
            diagChunks = 0;
            diagBytes = 0;
            if (chunks == 0 && queue.isEmpty() && stock.isEmpty()) return;
            LodDiag.log("srv sec player=%s latencyMs=%d queue=%d/%dKiB stock=%dKiB inFlight=%dKiB window=%dKiB sentChunks=%d sentKiB=%d dropped=%d",
                    name, latencyMs, queue.size(), bytes >> 10, stockBytes.get() >> 10, diagInFlight >> 10, diagWindow >> 10, chunks, sentBytes >> 10, dropped);
        }

        @Nullable
        ResourceKey<Level> dimension;
        /** Section bytes the client has acknowledged. Event loop writes, server thread reads. */
        private final AtomicLong acknowledged = new AtomicLong();
        /** {@link #acknowledged} and the server tick when the queue was last judged ({@link #judge}). */
        private long judgedBytes, judgedAt = Long.MIN_VALUE;
        private boolean behind;

        /**
         * Server thread, every tick: a client whose queue is half full ({@link #room} closes a little before {@link
         * #ASKED_BYTES}) and that takes less than {@link #LEAST_TAKEN} in
         * {@link #JUDGE_TICKS} holds up nobody else ({@link VoxyLods#room}). It still gets what its queue holds.
         */
        void judge(long tick) {
            if (bytes < ASKED_BYTES / 2 || judgedAt == Long.MIN_VALUE) behind = false;
            else if (tick - judgedAt < JUDGE_TICKS) return;
            else behind = acknowledged.get() - judgedBytes < LEAST_TAKEN;
            judgedAt = tick;
            judgedBytes = acknowledged.get();
        }

        boolean behind() {
            return behind;
        }
    }

    /** Built copy: recipient and earliest world tick for delivery ({@code notBefore}). */
    private record Built(ResourceKey<Level> dimension, long chunk, @Nullable byte[] data, List<UUID> to, long notBefore, int lowered) {}

    /** The connection's viewer, for acknowledgements handled on its network thread. */
    private static final AttributeKey<Viewer> VIEWER = AttributeKey.valueOf("incoming:voxy_lods");
    private final Map<UUID, Viewer> viewers = new HashMap<>();
    /** Worlds with Voxy players (per tick): {@link #wanted} is called for every chunk mark. */
    private final Set<ResourceKey<Level>> levels = new HashSet<>();
    private final ConcurrentLinkedQueue<Built> built = new ConcurrentLinkedQueue<>();
    /** Built copies whose time has not yet come (heavy-zone copies wait for the wave front). */
    private final List<Built> held = new ArrayList<>();
    private long heldBytes;
    /** By how many blocks a loaded chunk's top has fallen, told right before its {@link #send}. */
    private final it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap fell = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
    /** Copies being built (their queue space is already reserved for {@link #room}). */
    private int building;
    /** The last of each chunk's copies being built, by world. Server thread. */
    private final Map<ResourceKey<Level>, Map<Long, CompletableFuture<Void>>> last = new HashMap<>();
    private long nextReport;
    /** Chunks each player has reported as overwritten this second ({@link #stale}): kept here, or announcing Voxy again would start the count anew. */
    private final Map<UUID, Integer> staleReported = new HashMap<>();

    /** For {@link ModAttachments#VOXY_LODS}: on the main world, non-persistent. */
    public VoxyLods() {}

    private static VoxyLods get(MinecraftServer server) {
        return server.overworld().getData(ModAttachments.VOXY_LODS);
    }

    /** The player's client has Voxy. Server thread. */
    public static boolean shows(ServerPlayer player) {
        return get(player.server).viewers.containsKey(player.getUUID());
    }

    private static final ResourceLocation LSS_SESSION = ResourceLocation.fromNamespaceAndPath("lss", "session_config");

    /**
     * LOD Server Support fills this player's far picture with land they have never been near, as it lies on the server's disk: struck land whose ruins are not written yet stands whole there.
     * Its channel is on the connection only where both sides have it.
     */
    public static boolean givenLand(ServerPlayer player) {
        return player.connection != null && player.connection.getConnection().channel() != null && player.connection.hasChannel(LSS_SESSION);
    }

    /** Nothing waits to be sent to this player's far picture. Server thread. */
    public static boolean hasAll(ServerPlayer player) {
        Viewer viewer = get(player.server).viewers.get(player.getUUID());
        return viewer != null && viewer.queue.isEmpty() && viewer.stockBytes() == 0;
    }

    /** The player got these blocks of the chunk by another way and gives them to Voxy itself: the same ones need not go again. */
    public static void gave(ServerPlayer player, long chunk, byte[] sections) {
        Viewer viewer = get(player.server).viewers.get(player.getUUID());
        if (viewer != null) viewer.last.put(chunk, print(sections));
    }

    /** This world has a player with Voxy. Server thread. */
    public static boolean wanted(ServerLevel level) {
        return get(level.getServer()).levels.contains(level.dimension());
    }

    /**
     * How many more chunks can be delivered now: space in the fullest queue of this world's Voxy players, by the size of
     * those waiting there, {@link #CHUNK_BYTES} while they are few; no players — {@link Integer#MAX_VALUE}. A client that
     * takes nothing does not count ({@link Viewer#judge}), unless there is no other.
     */
    public static int room(ServerLevel level) {
        return room(level, ASKED_BYTES);
    }

    /** The same for chunks where something tall has fallen ({@link #fell}) and those held for the front. */
    public static int fallenRoom(ServerLevel level) {
        return room(level, FALLEN_BYTES);
    }

    /** The top of a loaded chunk, whose {@link #send} comes next, has fallen by {@code blocks} where it fell most: its copy goes before those of grass and soot. Server thread. */
    static void fell(ServerLevel level, long chunk, int blocks) {
        VoxyLods v = get(level.getServer());
        if (v.levels.contains(level.dimension())) v.fell.put(chunk, blocks);
    }

    private static int room(ServerLevel level, long full) {
        VoxyLods v = get(level.getServer());
        long free = Long.MAX_VALUE, stuck = Long.MAX_VALUE;
        for (Map.Entry<UUID, Viewer> e : v.viewers.entrySet()) {
            Viewer viewer = e.getValue();
            if (viewer.dimension != level.dimension()) continue;
            long own = (full - viewer.bytes - v.heldBytes - (long) v.building * CHUNK_BYTES) / (viewer.queue.size() < ENOUGH ? CHUNK_BYTES : viewer.bytes / viewer.queue.size());
            if (viewer.behind()) stuck = Math.min(stuck, own);
            else free = Math.min(free, own);
        }
        if (free == Long.MAX_VALUE) free = stuck;
        if (free == Long.MAX_VALUE) return Integer.MAX_VALUE;
        return (int) Math.max(0, Math.min(Integer.MAX_VALUE, free));
    }

    /**
     * Chunk of world {@code level}, for Voxy LODs of players who do not have it: a loaded chunk ({@link LevelChunk}) as it is
     * now, a copy outside the world as built (do not modify it afterward). Server thread.
     */
    public static void send(ServerLevel level, ChunkAccess chunk) {
        send(level, chunk, Long.MIN_VALUE);
    }

    /**
     * The same, but delivered to the player no earlier than world tick {@code notBefore}: a heavy-zone copy
     * ({@link DhUpdates#sendHeld}) goes to DH its delay before front arrival, whereas Voxy ingests sections immediately —
     * LODs must not change before the front.
     */
    public static void send(ServerLevel level, ChunkAccess chunk, long notBefore) {
        send(level, chunk, notBefore, null);
    }

    /**
     * Chunk for one player with Voxy (LOD Server Support overwrote the mod's copy with the disk chunk,
     * {@code FarLods.refresh}): DH and other players already have correct LODs. Server thread.
     */
    public static void sendTo(ServerLevel level, ChunkAccess chunk, UUID player) {
        send(level, chunk, Long.MIN_VALUE, player);
    }

    /** Whether a far copy of the chunk is for this player: they have a far picture that reaches it, and do not hold it. Server thread. */
    public static boolean takes(ServerLevel level, ChunkPos pos, UUID player) {
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(player);
        return p != null && p.level() == level && shows(p) && near(p, pos) && !level.getChunkSource().chunkMap.getPlayers(pos, false).contains(p);
    }

    /** The same as bytes, for one who {@link #takes} it: they are still to be made ({@code sections}, on a thread of its own; null: nothing goes); {@code lowered}: as {@link #fell}. Server thread. */
    public static void sendTo(ServerLevel level, ChunkPos pos, Supplier<byte[]> sections, int lowered, UUID player) {
        VoxyLods v = get(level.getServer());
        v.build(level.dimension(), pos, sections, List.of(player), Long.MIN_VALUE, lowered);
    }

    /** A chunk's copies go out in the order they were asked for: an older one still being built would undo a newer one. */
    private void build(ResourceKey<Level> dim, ChunkPos pos, Supplier<byte[]> sections, List<UUID> to, long notBefore, int lowered) {
        Map<Long, CompletableFuture<Void>> last = this.last.computeIfAbsent(dim, d -> new HashMap<>());
        building++;
        last.put(pos.toLong(), last.getOrDefault(pos.toLong(), CompletableFuture.completedFuture(null)).thenApplyAsync(x -> sections.get(), BUILDERS).handle((data, error) -> {
            if (error != null) Incoming.LOG.warn("Voxy LOD of changed chunk {} not built", pos, error);
            built.add(new Built(dim, pos.toLong(), error == null ? data : null, to, notBefore, lowered));
            return null;
        }));
    }

    /**
     * Threads that build the copies: two, and they give way to all others. A nuclear wave changes a city's thousands of chunks within seconds, and in the game's own pool they held every
     * core, so that the frame and the server's tick waited.
     */
    private static final Executor BUILDERS = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "Incoming far copies");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    private static void send(ServerLevel level, ChunkAccess chunk, long notBefore, @Nullable UUID only) {
        VoxyLods v = get(level.getServer());
        if (!v.levels.contains(level.dimension())) return;
        ChunkPos pos = chunk.getPos();
        boolean loaded = chunk instanceof LevelChunk;
        int lowered = chunk instanceof LodSections.DiskCopy d ? d.lowered : v.fell.remove(pos.toLong());
        List<UUID> to = new ArrayList<>();
        Set<ServerPlayer> seeing = loaded ? new HashSet<>(level.getChunkSource().chunkMap.getPlayers(pos, false)) : Set.of();
        for (ServerPlayer p : level.players()) {
            Viewer viewer = v.viewers.get(p.getUUID());
            if (viewer != null && seeing.contains(p)) viewer.forget(pos.toLong()); // its Voxy rebuilds it from the world
            if (viewer == null || only != null && !only.equals(p.getUUID()) || seeing.contains(p) || !near(p, pos)) continue;
            to.add(p.getUUID());
        }
        if (to.isEmpty()) return;
        ResourceKey<Level> dim = level.dimension();
        // a chunk's copies go out in the order they were asked for: an older one still being built would undo a newer one
        Map<Long, CompletableFuture<Void>> last = v.last.computeIfAbsent(dim, d -> new HashMap<>());
        CompletableFuture<Void> before = last.get(pos.toLong());
        if (before != null && before.isDone()) before = null;
        if (loaded) {
            Built now = new Built(dim, pos.toLong(), LodSections.ofLoaded(level, chunk), to, notBefore, lowered);
            if (before == null && v.built.isEmpty()) {
                v.enqueue(level.getServer(), now);
                return;
            }
            v.building++;
            if (before == null) v.built.add(now);
            else last.put(pos.toLong(), before.thenRun(() -> v.built.add(now)));
            return;
        }
        boolean sky = level.dimensionType().hasSkyLight();
        v.build(dim, pos, () -> LodSections.ofCopy(chunk, sky), to, notBefore, lowered);
    }

    /** 64-bit fingerprint of a chunk's bytes: CRC32C in the high half, {@code Arrays.hashCode} in the low, the length mixed in. */
    static long print(byte[] b) {
        java.util.zip.CRC32C crc = new java.util.zip.CRC32C();
        crc.update(b);
        return crc.getValue() << 32 ^ (java.util.Arrays.hashCode(b) & 0xffffffffL) ^ (long) b.length << 40;
    }

    private static boolean near(ServerPlayer p, ChunkPos pos) {
        ChunkPos at = p.chunkPosition();
        return near(at.x, at.z, pos.x, pos.z);
    }

    /** In longs: a client may name any chunk, and the difference of two ints can overflow to a small one. */
    static boolean near(long atX, long atZ, long x, long z) {
        return Math.max(Math.abs(atX - x), Math.abs(atZ - z)) <= FarLods.FAR_CHUNKS;
    }

    private void enqueue(MinecraftServer server, Built b) {
        ServerLevel level = server.getLevel(b.dimension);
        if (level != null && level.getGameTime() < b.notBefore) {
            held.add(b);
            heldBytes += b.data.length;
            return;
        }
        S2C.VoxyChunk packet = new S2C.VoxyChunk(b.dimension.location(), ChunkPos.getX(b.chunk), ChunkPos.getZ(b.chunk), b.data);
        long print = print(b.data);
        for (UUID id : b.to) {
            Viewer viewer = viewers.get(id);
            if (viewer == null || viewer.dimension != b.dimension) continue;
            viewer.offer(b.chunk, packet, print);
            if (b.lowered > 0 && viewer.queue.containsKey(b.chunk)) viewer.fell(b.chunk, b.lowered);
        }
    }

    public static void onServerTick(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        if (!server.overworld().hasData(ModAttachments.VOXY_LODS)) return;
        get(server).tick(server);
    }

    private void tick(MinecraftServer server) {
        if (!held.isEmpty()) {
            List<Built> due = new ArrayList<>(held);
            held.clear();
            heldBytes = 0;
            for (Built b : due) enqueue(server, b);
        }
        takeBuilt(server);
        for (Map<Long, CompletableFuture<Void>> world : last.values()) world.values().removeIf(CompletableFuture::isDone);
        levels.clear();
        if (server.getTickCount() % 20 == 0) staleReported.clear();
        for (Iterator<Map.Entry<UUID, Viewer>> it = viewers.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Viewer> entry = it.next();
            ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            Viewer viewer = entry.getValue();
            follow(viewer, p);
            if (LodDiag.ON && server.getTickCount() % 20 == 0) viewer.diagSecond(p.getGameProfile().getName(), p.connection.latency());
            viewer.atX = p.chunkPosition().x;
            viewer.atZ = p.chunkPosition().z;
            viewer.drain();
            viewer.judge(server.getTickCount());
        }
        long now = server.getTickCount();
        if (now >= nextReport) {
            nextReport = now + 1200;
            for (Map.Entry<UUID, Viewer> entry : viewers.entrySet()) {
                Viewer v = entry.getValue();
                long sent = v.sent.getAndSet(0);
                if (sent + v.dropped + v.repeats == 0) continue;
                ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
                Incoming.LOG.info("Voxy LODs of changed chunks to {}: sent {}, queued {} ({} KiB), dropped {} (queue full), not repeated {}",
                        p == null ? entry.getKey() : p.getGameProfile().getName(), sent, v.queue.size(), v.bytes >> 10, v.dropped, v.repeats);
                v.dropped = 0;
                v.repeats = 0;
            }
        }
    }

    private void takeBuilt(MinecraftServer server) {
        for (Built b; (b = built.poll()) != null; ) {
            building--;
            if (b.data != null) enqueue(server, b);
        }
    }

    private void follow(Viewer viewer, ServerPlayer p) {
        ResourceKey<Level> dim = p.level().dimension();
        if (dim != viewer.dimension) {
            // different world: the client no longer needs the previous world's chunks
            viewer.dimension = dim;
            viewer.clear();
        }
        levels.add(dim);
    }

    /**
     * A player with Voxy came into another world, by a portal or by a respawn: from now on its changes are for them. A respawn is asked for between two ticks, and what
     * that world had to tell in the next one, before the end of the tick, found nobody to tell it to.
     */
    public static void onChangedWorld(PlayerEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !p.server.overworld().hasData(ModAttachments.VOXY_LODS)) return;
        VoxyLods v = get(p.server);
        Viewer viewer = v.viewers.get(p.getUUID());
        if (viewer != null) v.follow(viewer, p);
    }

    /** Network thread: the client has Voxy room for every batch up to the acknowledged mark. */
    public static void batchReceived(C2S.LodBatchReceived packet, IPayloadContext context) {
        Channel channel = context.connection().channel();
        Viewer viewer = channel.attr(VIEWER).get();
        if (viewer == null) return;
        Runnable then = () -> {
            viewer.loaded(packet.load());
            viewer.acknowledged(packet.id());
        };
        if (channel.eventLoop().inEventLoop()) then.run();
        else channel.eventLoop().execute(then);
    }

    /** The client reported whether it renders Voxy, into which the mod ingests chunks. Server thread. */
    public static void lodMods(C2S.LodMods packet, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer p)) return;
        VoxyLods v = get(p.getServer());
        Channel channel = p.connection.getConnection().channel();
        if (!packet.voxy()) {
            Viewer gone = v.viewers.remove(p.getUUID());
            if (gone != null) gone.clear();
            channel.attr(VIEWER).set(null);
            return;
        }
        Viewer viewer = channel.attr(VIEWER).get();
        if (viewer == null) {
            viewer = Viewer.of(p);
            channel.attr(VIEWER).set(viewer);
        }
        v.viewers.put(p.getUUID(), viewer);
        viewer.dimension = p.level().dimension();
        v.levels.add(viewer.dimension);
    }

    /**
     * LOD Server Support overwrote chunks sent by the mod on the client: resend them if they still differ from disk
     * ({@link FarLods#refresh}); LSS sends loaded chunks live — a mark will fix those. Server thread.
     */
    public static void stale(C2S.VoxyStale packet, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer p)) return;
        VoxyLods v = get(p.getServer());
        Viewer viewer = v.viewers.get(p.getUUID());
        if (viewer == null) return;
        ServerLevel level = p.serverLevel();
        // forgetting is free, the budget is for refreshes
        for (long chunk : packet.chunks()) viewer.forget(chunk);
        int n = 0, left = v.staleLeft(p.getUUID());
        for (long chunk : packet.chunks()) {
            if (n >= left) break;
            if (!near(p, new ChunkPos(chunk))) continue;
            FarLods.refresh(level, chunk, p.getUUID());
            n++;
        }
        if (n > 0) v.staleReported.merge(p.getUUID(), n, Integer::sum);
        if (n > 0) Incoming.LOG.debug("Voxy LODs: {} chunks overwritten by LOD Server Support at {}, sent again if still changed", n, p.getGameProfile().getName());
    }

    /** How many more overwritten chunks the player can report this second ({@link #STALE_PER_SECOND}). */
    private int staleLeft(UUID player) {
        return STALE_PER_SECOND - staleReported.getOrDefault(player, 0);
    }

    /** Checks: the same for {@code player}. */
    static int testStaleLeft(ServerPlayer player) {
        return get(player.server).staleLeft(player.getUUID());
    }

    /** Checks: {@code viewer} stands for player {@code id} (null removes it). */
    public static void testViewer(MinecraftServer server, UUID id, @Nullable Viewer viewer) {
        if (viewer == null) get(server).viewers.remove(id);
        else get(server).viewers.put(id, viewer);
    }

    /** Checks: what waits for player {@code id} has gone. */
    static void testSent(MinecraftServer server, UUID id) {
        Viewer viewer = get(server).viewers.get(id);
        if (viewer == null) return;
        viewer.queue.clear();
        viewer.bytes = 0;
        for (S2C.VoxyChunk p; (p = viewer.stock.poll()) != null; ) viewer.stockBytes.addAndGet(-p.sections().length);
    }

    /** Checks: the copies being made are finished and queued at once. */
    static void testBuilt(MinecraftServer server) {
        VoxyLods v = get(server);
        for (Map<Long, CompletableFuture<Void>> world : v.last.values()) world.values().forEach(CompletableFuture::join);
        v.takeBuilt(server);
    }

    /** Checks: what is kept for player {@code id}. */
    @Nullable
    static Viewer testViewerOf(MinecraftServer server, UUID id) {
        return get(server).viewers.get(id);
    }

    /** Checks: whether {@code chunk} was queued for player {@code id}. */
    static boolean testHolds(MinecraftServer server, UUID id, long chunk) {
        Viewer viewer = get(server).viewers.get(id);
        return viewer != null && viewer.last.containsKey(chunk);
    }

    /**
     * The server sent a world chunk to a player: their Voxy rebuilds it from that, so a later copy with the bytes last
     * queued to them is no repeat ({@link Viewer#offer}). Server thread.
     */
    public static void onChunkSent(net.neoforged.neoforge.event.level.ChunkWatchEvent.Sent e) {
        ServerPlayer p = e.getPlayer();
        if (p.getServer() == null || !p.getServer().overworld().hasData(ModAttachments.VOXY_LODS)) return;
        Viewer viewer = get(p.getServer()).viewers.get(p.getUUID());
        if (viewer != null) viewer.forget(e.getPos().toLong());
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && p.getServer() != null && p.getServer().overworld().hasData(ModAttachments.VOXY_LODS)) {
            get(p.getServer()).viewers.remove(p.getUUID());
        }
    }
}
