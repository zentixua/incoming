package ua.zentix.base.create;

import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import ua.zentix.base.inside.CreateParts;

/** Sails are counted once, as the windmill is assembled: one that loses them would turn as fast as before. */
@Mixin(value = BearingContraption.class, remap = false)
abstract class BearingContraptionMixin implements CreateParts.Sails {
    @Shadow protected int sailBlocks;

    @Override
    public void zentix$sails(int left) {
        sailBlocks = left;
    }
}
