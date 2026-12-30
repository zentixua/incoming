package ua.zentix.incoming.rig.mixin;

import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.rig.SyncWait;

/** Tells {@link SyncWait} which block entity is in its tick. */
@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity")
abstract class TickingBlockEntityMixin {
    @Shadow
    @Final
    private BlockEntity blockEntity;

    @Inject(method = "tick", at = @At("HEAD"))
    private void incoming$begins(CallbackInfo ci) {
        SyncWait.ticking = blockEntity;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void incoming$ends(CallbackInfo ci) {
        SyncWait.ticking = null;
    }
}
