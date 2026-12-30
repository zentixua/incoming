package ua.zentix.incoming.mixin.level;

import net.minecraft.server.level.ChunkGenerationTask;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.work.GiveWay;

/**
 * Holds a chunk's generation task between two of its steps while the server's thread waits for another chunk ({@link GiveWay}, the reason is there).
 * No event sees generation tasks. Remove when the game orders the work of all its worlds by what the server waits for.
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapGiveWayMixin implements GiveWay.Holder {
    @Unique
    private final GiveWay<ChunkGenerationTask> incoming$giveWay = new GiveWay<>(this::runGenerationTask);

    @Shadow
    private void runGenerationTask(ChunkGenerationTask task) {
        throw new AssertionError();
    }

    @Override
    public GiveWay<?> incoming$giveWay() {
        return incoming$giveWay;
    }

    @Inject(method = "runGenerationTask", at = @At("HEAD"), cancellable = true)
    private void incoming$holdBack(ChunkGenerationTask task, CallbackInfo ci) {
        if (incoming$giveWay.holds(task.getCenter().getPos().toLong(), task)) ci.cancel();
    }
}
