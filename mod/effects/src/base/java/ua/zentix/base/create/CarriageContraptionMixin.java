package ua.zentix.base.create;

import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import com.simibubi.create.content.trains.entity.CarriageContraption;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Create draws a carriage's wheels by what the train is, not by its blocks, and asks only whether they are through a portal: wheels that are gone are not to be seen either. */
@Mixin(value = CarriageContraption.class, remap = false)
abstract class CarriageContraptionMixin extends Contraption {
    @Shadow
    public abstract Direction getAssemblyDirection();

    @Inject(method = "isHiddenInPortal(Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"), cancellable = true)
    private void zentix$gone(BlockPos at, CallbackInfoReturnable<Boolean> cir) {
        var b = getBlocks().get(at);
        if (b == null || b.state().isAir()) cir.setReturnValue(true);
    }

    /** Asked of wheels alone: 0 of the first, the second lies so far along. */
    @Inject(method = "isHiddenInPortal(I)Z", at = @At("HEAD"), cancellable = true)
    private void zentix$wheels(int along, CallbackInfoReturnable<Boolean> cir) {
        var b = getBlocks().get(BlockPos.ZERO.relative(getAssemblyDirection(), Math.abs(along)));
        if (b == null || !(b.state().getBlock() instanceof AbstractBogeyBlock<?>)) cir.setReturnValue(true);
    }
}
