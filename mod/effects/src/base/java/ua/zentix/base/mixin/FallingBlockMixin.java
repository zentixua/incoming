package ua.zentix.base.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ua.zentix.base.inside.Grains;

/** The game has no event for a block that reacts to its neighbour; without this mixin powder that hung in the air falls at any change of ours beside it. */
@Mixin(FallingBlock.class)
abstract class FallingBlockMixin {
    @WrapOperation(method = "updateShape", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelAccessor;scheduleTick(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;I)V"))
    private void zentix$stays(LevelAccessor level, BlockPos at, Block block, int delay, Operation<Void> wait, @Local(argsOnly = true) Direction to) {
        if (!Grains.stays(level, at, block, to)) wait.call(level, at, block, delay);
    }

    @WrapOperation(method = "onPlace", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;scheduleTick(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;I)V"))
    private void zentix$lies(Level level, BlockPos at, Block block, int delay, Operation<Void> wait) {
        Grains.lies(level, at, block);
        wait.call(level, at, block, delay);
    }

    @WrapMethod(method = "tick")
    private void zentix$leaves(BlockState state, ServerLevel level, BlockPos at, RandomSource random, Operation<Void> tick) {
        Grains.leaves(level, at, () -> tick.call(state, level, at, random));
    }
}
