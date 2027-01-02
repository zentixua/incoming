package ua.zentix.base.create;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.StructureTransform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import ua.zentix.base.inside.CreateParts;

/** Where the blocks of a machine lie that was laid down in the middle of a burst: it says so to itself alone. */
@Mixin(value = AbstractContraptionEntity.class, remap = false)
abstract class ContraptionEntityMixin implements CreateParts.Moved {
    @Shadow
    protected abstract StructureTransform makeStructureTransform();

    @Override
    public StructureTransform zentix$laid() {
        return makeStructureTransform();
    }
}
