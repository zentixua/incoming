package ua.zentix.base.create;

import com.simibubi.create.content.contraptions.ControlledContraptionEntity;
import com.simibubi.create.content.contraptions.IControlContraption;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import ua.zentix.base.inside.CreateParts;

/** The bearing or pulley has to hear that its machine has nothing left, or it waits for it for ever. */
@Mixin(value = ControlledContraptionEntity.class, remap = false)
abstract class ControlledEntityMixin implements CreateParts.Led {
    @Shadow
    protected abstract IControlContraption getController();

    @Override
    public @Nullable BlockEntity zentix$by() {
        return getController() instanceof BlockEntity b ? b : null;
    }
}
