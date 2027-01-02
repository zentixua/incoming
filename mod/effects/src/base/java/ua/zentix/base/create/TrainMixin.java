package ua.zentix.base.create;

import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraption;
import com.simibubi.create.content.trains.entity.Train;
import java.util.List;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A train put back on its rails without one of its bogeys creeps to where it is mended: Create counts on wheels it no longer has, and would run it at full speed. */
@Mixin(value = Train.class, remap = false)
abstract class TrainMixin {
    /** Blocks a tick: 2 m/s (est.). */
    private static final float CREEPS = .1F;

    @Shadow public List<Carriage> carriages;

    @Inject(method = {"maxSpeed", "maxTurnSpeed"}, at = @At("RETURN"), cancellable = true)
    private void zentix$creeps(CallbackInfoReturnable<Float> cir) {
        if (cir.getReturnValueF() <= CREEPS) return;
        for (Carriage c : carriages) {
            var e = c.anyAvailableEntity();
            if (e == null || !(e.getContraption() instanceof CarriageContraption is) || zentix$rolls(is, BlockPos.ZERO) && (!c.isOnTwoBogeys() || zentix$rolls(is, BlockPos.ZERO.relative(is.getAssemblyDirection(), c.bogeySpacing)))) continue;
            cir.setReturnValue(CREEPS);
            return;
        }
    }

    private static boolean zentix$rolls(CarriageContraption c, BlockPos at) {
        var b = c.getBlocks().get(at);
        return b != null && b.state().getBlock() instanceof AbstractBogeyBlock<?>;
    }
}
