package ua.zentix.base.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.item.FallingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ua.zentix.base.inside.Grains;

/** Whose cause a falling block falls for goes along with it: see {@link Grains}. */
@Mixin(FallingBlockEntity.class)
abstract class FallingBlockEntityMixin {
    @ModifyReturnValue(method = "fall", at = @At("RETURN"))
    private static FallingBlockEntity zentix$falls(FallingBlockEntity grain) {
        Grains.falls(grain);
        return grain;
    }

    @WrapMethod(method = "tick")
    private void zentix$moves(Operation<Void> tick) {
        Grains.moves((FallingBlockEntity) (Object) this, () -> tick.call());
    }
}
