package ua.zentix.destruction.game;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import ua.zentix.base.Base;
import ua.zentix.base.api.Running;
import ua.zentix.destruction.run.Track;

/** What the server tells of a running fall: what is in the air when a player comes to it, then a tick at a time. */
public final class FallPackets {
    private static final int MOST = 1 << 21;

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

    /** A tick of a fall, as {@link Track} writes it. */
    public static final Running.News TICK = Running.news(Base.id("fall"));

    private FallPackets() {}

    /** Loads the class, and so registers what it tells. */
    public static void load() {}
}
