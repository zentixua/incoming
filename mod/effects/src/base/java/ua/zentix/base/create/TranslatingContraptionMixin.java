package ua.zentix.base.create;

import com.simibubi.create.content.contraptions.TranslatingContraption;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import ua.zentix.base.inside.CreateParts;

/** A lift, piston or gantry remembers which of its blocks may run against something for as long as it goes one way: a block of them that is gone ends the game at the next step, a player's too. */
@Mixin(value = TranslatingContraption.class, remap = false)
abstract class TranslatingContraptionMixin implements CreateParts.Runs {
    @Shadow protected Set<BlockPos> cachedColliders;

    @Override
    public void zentix$looks() {
        cachedColliders = null;
    }
}
