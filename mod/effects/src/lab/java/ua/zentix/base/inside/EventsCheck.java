package ua.zentix.base.inside;

import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Running;

/** For GameTests: an event goes through its packets as to a client, and this level plays the client. */
public final class EventsCheck {
    private EventsCheck() {}

    private static RegistryFriendlyByteBuf wire(ServerLevel level) {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess(), ConnectionType.NEOFORGE);
    }

    public static void began(ServerLevel level, int id, Running.Type<?> type, Cause cause, Vec3 at, long age, Object state) {
        var b = wire(level);
        Events.Began.CODEC.encode(b, new Events.Began(id, type, cause, at, age, state));
        Events.began(level, Events.Began.CODEC.decode(b));
    }

    /** What a player has been told. @param age ticks; @param bytes of the packet */
    public record Told(int id, Vec3 at, long age, Object state, int bytes) {}

    /** The news of an event of {@code type} in a packet; null: it is another packet. */
    public static @Nullable Told told(ServerLevel level, Object packet, Running.Type<?> type) {
        if (!(packet instanceof ClientboundCustomPayloadPacket p) || !(p.payload() instanceof Events.Began e) || e.of() != type) return null;
        var b = wire(level);
        Events.Began.CODEC.encode(b, e);
        int bytes = b.readableBytes();
        var read = Events.Began.CODEC.decode(b);
        return new Told(read.id(), read.at(), read.age(), read.state(), bytes);
    }

    /** An event of a type only the server has, then something else in the same buffer. */
    public static boolean skipsUnknown(ServerLevel level, Running.Type<Integer> like, Cause cause) {
        var known = wire(level);
        Events.Began.CODEC.encode(known, new Events.Began(-8, like, cause, Vec3.ZERO, 0, 5));
        var b = wire(level);
        b.writeVarInt(known.readVarInt());
        known.readResourceLocation();
        b.writeResourceLocation(ua.zentix.base.Base.id("nobody_knows"));
        b.writeBytes(known);
        b.writeVarInt(77);
        var read = Events.Began.CODEC.decode(b);
        Events.began(level, read);
        return read.of() == null && b.readVarInt() == 77;
    }

    public static void changed(ServerLevel level, int id, Running.Type<?> type, Object state) {
        var b = wire(level);
        Events.Changed.CODEC.encode(b, new Events.Changed(id, type, state));
        Events.changed(level, Events.Changed.CODEC.decode(b));
    }

    public static void ended(ServerLevel level, int id) {
        Events.ended(level, id);
    }

    /** One piece of news in a packet: of which event or chunk, and its bytes. */
    public record News(long of, byte[] what) {}

    /** The news of that kind in a packet, in their order; none: it is another packet. */
    public static java.util.List<News> news(Object packet, Running.News of) {
        if (!(packet instanceof ClientboundCustomPayloadPacket p) || !(p.payload() instanceof Events.Page page)) return java.util.List.of();
        return page.items().stream().filter(i -> i.news().equals(of.id())).map(i -> new News(i.of(), i.what())).toList();
    }

    /** What a packet of ours says, in words: {@code +id} an event begins, {@code -id} it ends, {@code name:of=bytes} a piece of news, each page in brackets; "" for any other. */
    public static String says(net.minecraft.network.protocol.common.custom.CustomPacketPayload p) {
        return switch (p) {
            case Events.Began b -> "+" + b.id();
            case Events.Ended e -> "-" + e.id();
            case Events.Page page -> {
                var b = Unpooled.buffer();
                Events.Page.CODEC.encode(new net.minecraft.network.FriendlyByteBuf(b), page);
                StringBuilder s = new StringBuilder("[");
                for (Events.Item i : Events.Page.CODEC.decode(new net.minecraft.network.FriendlyByteBuf(b)).items()) s.append(s.length() > 1 ? " " : "").append(i.news().getPath()).append(':').append(i.of()).append('=').append(new String(i.what()));
                yield s.append(']').toString();
            }
            default -> "";
        };
    }
}
