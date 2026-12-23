package ua.zentix.fires.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.base.api.Craft;
import ua.zentix.fires.OrdinaryFire;

/** The game's fire ages, drowns in rain and dies by itself as ever. Where it would eat a block or jump on, ours takes over. */
@Mixin(FireBlock.class)
abstract class FireBlockMixin {
    @Inject(method = "tick", cancellable = true, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/level/block/FireBlock;checkBurnOut(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;ILnet/minecraft/util/RandomSource;ILnet/minecraft/core/Direction;)V"))
    private void zentix_fires$spread(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        // a fire of another mod that builds on this one keeps its own ways
        if (!state.is(Blocks.FIRE)) return;
        // nor does ours reach into a craft: there the game's burns as ever
        if (Craft.inPlotGrid(level, new ChunkPos(pos))) return;
        OrdinaryFire.touches(level, pos);
        ci.cancel();
    }
}
