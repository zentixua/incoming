package ua.zentix.incoming.mixin.level;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ChunkGenerationTask;
import net.minecraft.server.level.GeneratingChunkMap;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import ua.zentix.incoming.work.GiveWay;

import java.util.concurrent.CompletableFuture;

/**
 * Between two steps a chunk's generation task asks whether it must give way to the chunk the server's thread waits for ({@link GiveWay}, the reason is
 * there): if so it waits as it does for a step of its own, and the game starts it again when that is over. No event sees generation tasks.
 * Remove when the game orders the work of all its worlds by what the server waits for.
 */
@Mixin(ChunkGenerationTask.class)
public abstract class ChunkStepMixin {
    @Shadow
    @Final
    private GeneratingChunkMap chunkMap;
    @Shadow
    @Final
    private ChunkPos pos;

    @WrapOperation(method = "runUntilWait",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkGenerationTask;waitForScheduledLayer()Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<?> incoming$giveWay(ChunkGenerationTask task, Operation<CompletableFuture<?>> step) {
        CompletableFuture<?> over = chunkMap instanceof GiveWay.Holder h ? h.incoming$giveWay().hold(pos.toLong()) : null;
        return over != null ? over : step.call(task);
    }
}
