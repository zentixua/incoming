package ua.zentix.destruction.game;

import io.netty.buffer.ByteBuf;
import java.util.function.Consumer;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import ua.zentix.base.Base;

/** What the server tells of a running fall: that it is there, a tick of it, that it is over. */
public final class FallPackets {
    /** Client's ears; the server's classes never name the client's. */
    public static Consumer<Fall> client = f -> {};

    private FallPackets() {}

    /** {@code kind} 0: a fall with this origin begins or is joined; 1: a tick; 2: over. */
    public record Fall(int id, byte kind, int x, int y, int z, byte[] told) implements CustomPacketPayload {
        public static final Type<Fall> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Base.ID, "fall"));
        static final StreamCodec<ByteBuf, Fall> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Fall::id, ByteBufCodecs.BYTE, Fall::kind, ByteBufCodecs.VAR_INT, Fall::x, ByteBufCodecs.VAR_INT, Fall::y,
                ByteBufCodecs.VAR_INT, Fall::z, ByteBufCodecs.byteArray(1 << 20), Fall::told, Fall::new);

        @Override
        public Type<Fall> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent e) {
        e.registrar("1").playToClient(Fall.TYPE, Fall.CODEC, (f, c) -> client.accept(f));
    }
}
