package ua.zentix.incoming.gametest.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.StructureUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game clears a test's ground by setting each of its 300 000 blocks to air, with neighbour updates, although nearly all are air:
 * over a third of a second for every platform, more than most tests take. What already is as wanted is left alone.
 */
@Mixin(StructureUtils.class)
abstract class StructureUtilsMixin {
    @Inject(method = "clearBlock", at = @At("HEAD"), cancellable = true)
    private static void incoming$leaveClear(int groundY, BlockPos pos, ServerLevel level, CallbackInfo ci) {
        if (level.getBlockState(pos).is(pos.getY() < groundY ? Blocks.STONE : Blocks.AIR)) ci.cancel();
    }
}
