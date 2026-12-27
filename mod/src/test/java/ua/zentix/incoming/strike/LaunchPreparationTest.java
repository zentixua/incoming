package ua.zentix.incoming.strike;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.codec.ByteBufCodecs;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LaunchPreparationTest {
    @Test
    void automaticGrowsWithYield() {
        int k = LaunchPreparation.DEFAULT_PER_DECADE;
        assertEquals(0, LaunchPreparation.automatic(1, k));
        assertEquals(0, LaunchPreparation.automatic(15, k));
        assertEquals(90, LaunchPreparation.automatic(100, k));
        assertEquals(200, LaunchPreparation.automatic(1000, k));
        assertEquals(0, LaunchPreparation.automatic(1000, 0));
        assertEquals(LaunchPreparation.MAX_SECONDS, LaunchPreparation.automatic(1000, 3600));
    }

    @Test
    void preparationSurvivesSavingAndSending() {
        for (int prep : new int[]{Loadout.Nuke.AUTO, 0, 90, LaunchPreparation.MAX_SECONDS}) {
            for (int kt : new int[]{1, Loadout.Nuke.MAX_YIELD}) {
                Loadout.Nuke n = new Loadout.Nuke(kt, true, false, prep);
                assertEquals(n, Loadout.Nuke.CODEC.parse(NbtOps.INSTANCE, Loadout.Nuke.CODEC.encodeStart(NbtOps.INSTANCE, n).getOrThrow()).getOrThrow());
                ByteBuf buf = Unpooled.buffer();
                Loadout.Nuke.STREAM_CODEC.encode(buf, n);
                assertEquals(n, Loadout.Nuke.STREAM_CODEC.decode(buf));
            }
        }
        assertEquals(Loadout.Nuke.AUTO, Loadout.Nuke.CODEC.parse(NbtOps.INSTANCE, new CompoundTag()).getOrThrow().prepSeconds());
    }

    /** A recording made before preparation existed: plain yield and two flags. */
    @Test
    void olderRecordingReadsAsAutomatic() {
        ByteBuf old = Unpooled.buffer();
        ByteBufCodecs.VAR_INT.encode(old, 100);
        old.writeBoolean(true);
        old.writeBoolean(false);
        assertEquals(new Loadout.Nuke(100, true, false), Loadout.Nuke.STREAM_CODEC.decode(old));
    }
}
