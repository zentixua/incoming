package ua.zentix.blast.mixin;

import net.minecraft.world.entity.item.PrimedTnt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.blast.run.Charges;

/** Thousands of lit TNT in one tick go off by several ({@link Charges}): the game has no event before a TNT goes off that knows of the others. */
@Mixin(PrimedTnt.class)
abstract class PrimedTntMixin implements Charges.Turn {
    /** World time of its last turn. */
    @Unique
    private long zentix$turn = -1;

    @Inject(method = "tick", at = @At("HEAD"))
    private void zentix$turn(CallbackInfo ci) {
        zentix$turn = ((PrimedTnt) (Object) this).level().getGameTime();
    }

    @Override
    public boolean zentix$had(long tick) {
        return zentix$turn == tick;
    }

    @Inject(method = "explode", at = @At("HEAD"))
    private void zentix$together(CallbackInfo ci) {
        Charges.goesOff((PrimedTnt) (Object) this);
    }
}
