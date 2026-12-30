package ua.zentix.blast.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.zentix.blast.run.Sight;

/** Tells an explosion that goes through its bodies that the world is no longer the one it has looked over: no event of the game tells of every change. */
@Mixin(LevelChunk.class)
abstract class ChunkMixin {
    @Shadow
    @Final
    Level level;

    @Inject(method = "setBlockState", at = @At("HEAD"))
    private void zentix$changes(BlockPos at, BlockState to, boolean moved, CallbackInfoReturnable<BlockState> cir) {
        if (!level.isClientSide) Sight.changes++;
    }
}
