package ua.zentix.incoming.net;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.util.AttributeKey;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.net.InetSocketAddress;

/**
 * A player's line: what goes over it, and how many whole chunks ({@code work/ChunkDelivery}) may stand in it. A wave changes hundreds of the chunks a player holds within
 * seconds, some megabytes on the wire: a line of 2 Mbit/s carries that in ten seconds and more, and all the game's own packets, the keep-alive too, wait behind it, whatever buffer
 * it stands in (#526; at 15 s vanilla throws the player out). As for far chunks a window of what the client has not acknowledged follows the line ({@link LodBatchFlow}); the client
 * answers a mark on its network thread at once, so what is measured is the line and not the frame. The window begins wide enough for the first chunks of an ordinary line to go at once.
 * <p>
 * Bytes are counted at the wire, compressed: a chunk of burnt grass packs forty times, a ruined house five, and a window in uncompressed bytes takes the grass's pace for the line's.
 * <p>
 * The flow is the connection's event loop's; the server thread asks {@link #free} and hands over. A connection inside one computer has no line.
 */
public final class ChunkLine {
    /** Wire bytes: at 2 Mbit/s the least is an eighth of a second, the start half a second; the most a line of 30 MB/s holds in 50 ms. */
    static final long LEAST = 32 << 10, START = 128 << 10, MOST = 3 << 19;
    private static final int BATCH = 64 << 10;
    /** Own queue beyond the line's length, as for far chunks ({@code VoxyLods.TARGET_NANOS}). */
    private static final long TARGET_NANOS = 100_000_000;
    private static final AttributeKey<ChunkLine> LINE = AttributeKey.valueOf("incoming:chunk_line");

    private final Channel channel;
    private final LodBatchFlow flow;
    /** Bytes that went to the wire, and how many had when the open tick's chunks began. Event loop. */
    private long wire, from;
    private volatile boolean room = true, owes;
    /** Chunks handed over whose bytes are not counted yet. Server thread sets, event loop clears. */
    private volatile boolean open;

    private ChunkLine(Channel channel, LodBatchFlow flow) {
        this.channel = channel;
        this.flow = flow;
        channel.pipeline().addFirst("incoming_line", new ChannelOutboundHandlerAdapter() {
            @Override
            public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
                if (msg instanceof ByteBuf b) wire += b.readableBytes();
                super.write(ctx, msg, promise);
            }
        });
    }

    /** The player's line; null: none to spare (single player, a stand-in of a test). Server thread. */
    @Nullable
    public static ChunkLine of(ServerPlayer p) {
        Channel channel = p.connection == null ? null : p.connection.getConnection().channel();
        return channel == null ? null : of(channel);
    }

    @Nullable
    public static ChunkLine of(Channel channel) {
        ChunkLine line = channel.attr(LINE).get();
        if (line == null && channel.isActive() && channel.remoteAddress() instanceof InetSocketAddress)
            channel.attr(LINE).set(line = new ChunkLine(channel, new LodBatchFlow(LEAST, START, MOST, BATCH, TARGET_NANOS)));
        return line;
    }

    /** GameTest only: a line that holds so many bytes at a time. */
    public static void narrow(Channel channel, int bytes) {
        channel.attr(LINE).set(new ChunkLine(channel, new LodBatchFlow(bytes, bytes, BATCH, TARGET_NANOS)));
    }

    /** Bytes that went to the wire so far. Event loop: a packet written there is counted when the write returns. */
    public long wire() {
        return wire;
    }

    /** Another tick's chunks may go. Server thread. */
    public boolean free() {
        // in this order: the event loop writes the room first
        return !open && room;
    }

    /** Whether the player's line takes more; without one, always. By what has gone through it: this tick's own packets are not asked for, they are few ({@link #carry}). */
    public static boolean free(ServerPlayer p) {
        ChunkLine line = of(p);
        return line == null || line.takes();
    }

    /** As {@link #free()}, but while a tick's chunks are still being counted too. */
    boolean takes() {
        return room;
    }

    /** One packet of a chunk over the line, counted with the whole ones. */
    public static void carry(ServerPlayer p, net.minecraft.network.protocol.common.custom.CustomPacketPayload packet) {
        ChunkLine line = of(p);
        if (line != null) line.begin();
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, packet);
        if (line != null) line.end(p);
    }

    /** Before the first chunk of a tick. Server thread, as {@link #end}: the chunks' own writes come to the event loop between the two. */
    public void begin() {
        open = true;
        channel.eventLoop().execute(() -> from = wire);
    }

    /** After the last chunk of a tick: they are counted, and a mark follows them. */
    public void end(ServerPlayer p) {
        channel.eventLoop().execute(() -> {
            flow.chunkSent((int) (wire - from));
            p.connection.getConnection().send(new ClientboundCustomPayloadPacket(new S2C.ChunksSent(flow.mark(System.nanoTime()))));
            room = flow.hasRoom();
            open = false;
        });
    }

    /** Chunks the player holds wait for the line: far ones ({@code compat/VoxyLods}) let them go first. */
    public void owes(boolean yes) {
        owes = yes;
    }

    /** Any thread. */
    public static boolean owes(Channel channel) {
        ChunkLine line = channel.attr(LINE).get();
        return line != null && line.owes;
    }

    /** Network thread, the connection's event loop. */
    public static void received(C2S.ChunksReceived packet, IPayloadContext context) {
        received(context.connection().channel(), packet.id());
    }

    public static void received(Channel channel, int id) {
        ChunkLine line = channel.attr(LINE).get();
        if (line == null) return;
        line.flow.acknowledge(id, System.nanoTime());
        line.room = line.flow.hasRoom();
    }
}
