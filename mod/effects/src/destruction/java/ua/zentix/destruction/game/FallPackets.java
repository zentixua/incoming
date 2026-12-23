package ua.zentix.destruction.game;

import io.netty.buffer.ByteBuf;
import java.util.Arrays;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import ua.zentix.base.Base;
import ua.zentix.base.api.Running;

/** What the server tells of a running fall: what is in the air when a player comes to it, then a tick at a time. */
public final class FallPackets {
    private static final int MOST = 1 << 21;

    /** Client's ears; the server's classes never name the client's. */
    public static Consumer<Tick> client = f -> {};

    /** Whole fall for one who comes to it: origin of its places, and everything that moves. */
    public record Whole(BlockPos origin, byte[] told) {
        static final StreamCodec<RegistryFriendlyByteBuf, Whole> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Whole::origin, ByteBufCodecs.byteArray(MOST), Whole::told, Whole::new);

        @Override
        public boolean equals(Object o) {
            return o instanceof Whole w && w.origin.equals(origin) && Arrays.equals(w.told, told);
        }

        @Override
        public int hashCode() {
            return origin.hashCode() * 31 + Arrays.hashCode(told);
        }
    }

    public static final Running.Type<Whole> FALL = Running.type(Base.id("fall"), Whole.CODEC);

    private FallPackets() {}

    /** A tick of the fall {@code id}. */
    public record Tick(int id, byte[] told) implements CustomPacketPayload {
        public static final Type<Tick> TYPE = new Type<>(Base.id("fall_tick"));
        static final StreamCodec<ByteBuf, Tick> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Tick::id, ByteBufCodecs.byteArray(MOST), Tick::told, Tick::new);

        @Override
        public Type<Tick> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent e) {
        e.registrar(Base.version()).playToClient(Tick.TYPE, Tick.CODEC, (f, c) -> client.accept(f));
    }
}
