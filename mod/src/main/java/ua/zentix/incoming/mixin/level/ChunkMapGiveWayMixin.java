package ua.zentix.incoming.mixin.level;

import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import ua.zentix.incoming.work.GiveWay;

/** What of a world's chunks waits while the server's thread waits for another chunk: read by the generation tasks on any thread ({@link GiveWay}). */
@Mixin(ChunkMap.class)
public abstract class ChunkMapGiveWayMixin implements GiveWay.Holder {
    @Unique
    private final GiveWay incoming$giveWay = new GiveWay();

    @Override
    public GiveWay incoming$giveWay() {
        return incoming$giveWay;
    }
}
