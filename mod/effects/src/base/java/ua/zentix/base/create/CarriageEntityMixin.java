package ua.zentix.base.create;

import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import ua.zentix.base.inside.CreateParts;

/** On a player's side a carriage finds its train once, as it comes into sight, and would stay with one that has parted since. */
@Mixin(value = CarriageContraptionEntity.class, remap = false)
abstract class CarriageEntityMixin implements CreateParts.Coupled {
    @Shadow private Carriage carriage;

    @Override
    public void zentix$leaves() {
        carriage = null;
    }
}
