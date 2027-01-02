package ua.zentix.sandbox;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.Deflater;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.connection.ConnectionType;

/**
 * What the server tells the player during an effect, as it would go over a real line: each packet written out, framed and packed as the game does from 256 bytes on, though in
 * one process nothing is. By packet: how many, and bytes. In {@code capture.json} of every take ({@code sent}), and the word {@code sent} for an effect without one.
 */
final class Sent {
    private static final int PACKS = 256;
    /** Of one tick: bytes by packet. */
    private record Tick(int tick, Map<String, int[]> kinds) {}

    private static final List<Tick> TICKS = new ArrayList<>();

    private Sent() {}

    static void listen() {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            var out = GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(p.registryAccess(), ConnectionType.NEOFORGE));
            p.connection.getConnection().channel().pipeline().addBefore("packet_handler", "sandbox_sent", new ChannelDuplexHandler() {
                private final Deflater packs = new Deflater();

                @Override
                public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
                    if (msg instanceof Packet<?> packet) weigh(out, packet, packs, p.server.getTickCount());
                    super.write(ctx, msg, promise);
                }
            });
        });
    }

    @SuppressWarnings("unchecked")
    private static void weigh(ProtocolInfo<ClientGamePacketListener> out, Packet<?> packet, Deflater packs, int tick) {
        if (packet instanceof BundlePacket<?> many) {
            many.subPackets().forEach(one -> weigh(out, one, packs, tick));
            return;
        }
        ByteBuf to = Unpooled.buffer();
        int bytes;
        try {
            out.codec().encode(to, (Packet<? super ClientGamePacketListener>) packet);
            bytes = to.readableBytes();
            if (bytes >= PACKS) {
                packs.setInput(to.array(), 0, bytes);
                packs.finish();
                byte[] into = new byte[8192];
                int packed = 0;
                while (!packs.finished()) packed += packs.deflate(into);
                packs.reset();
                bytes = packed + size(bytes);
            } else bytes++;
            bytes += size(bytes);
        } catch (RuntimeException e) {
            return; // one that only this process can carry
        } finally {
            to.release();
        }
        String kind = packet instanceof ClientboundCustomPayloadPacket c ? c.payload().type().id().toString() : packet.type().id().getPath();
        synchronized (TICKS) {
            if (TICKS.isEmpty() || TICKS.getLast().tick != tick) TICKS.add(new Tick(tick, new TreeMap<>()));
            int[] k = TICKS.getLast().kinds.computeIfAbsent(kind, x -> new int[2]);
            k[0]++;
            k[1] += bytes;
        }
    }

    private static int size(int n) {
        int s = 1;
        while ((n >>>= 7) != 0) s++;
        return s;
    }

    /** From now on: the effect begins. */
    static void anew() {
        synchronized (TICKS) {
            TICKS.clear();
        }
    }

    /** Since then: {@code {"bytes": …, "worstTick": …, "worstSecond": …, "kinds": {"kind": [packets, bytes]}}}. What the game sends whatever goes on is in it under its own names. */
    static String json() {
        Map<String, int[]> all = new TreeMap<>();
        int sum = 0, tick = 0, second = 0;
        synchronized (TICKS) {
            int[] by = new int[TICKS.size()];
            for (int i = 0, from = 0, last = 0; i < by.length; i++) {
                for (var k : TICKS.get(i).kinds.entrySet()) {
                    int[] a = all.computeIfAbsent(k.getKey(), x -> new int[2]);
                    a[0] += k.getValue()[0];
                    a[1] += k.getValue()[1];
                    by[i] += k.getValue()[1];
                }
                sum += by[i];
                last += by[i];
                while (TICKS.get(from).tick <= TICKS.get(i).tick - 20) last -= by[from++];
                tick = Math.max(tick, by[i]);
                second = Math.max(second, last);
            }
        }
        StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "{\"bytes\": %d, \"worstTick\": %d, \"worstSecond\": %d, \"kinds\": {", sum, tick, second));
        all.forEach((k, v) -> b.append(b.charAt(b.length() - 1) == '{' ? "" : ", ").append('"').append(k).append("\": [").append(v[0]).append(", ").append(v[1]).append(']'));
        return b.append("}}").toString();
    }
}
