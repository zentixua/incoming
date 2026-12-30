package ua.zentix.incoming.mixin.voxy;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.zentix.incoming.client.replay.FarLand;

/**
 * A replay opens the player's own far database; here it gets one that is only read ({@link FarLand#opened}). Voxy has no such setting. Where the method is not found, a replay shows far land
 * as it is now and nothing of it is written.
 */
@Pseudo
@Mixin(targets = "me.cortex.voxy.client.VoxyClientInstance", remap = false)
public abstract class VoxyClientInstanceMixin {
    @Inject(method = "createStorage", at = @At("RETURN"), cancellable = true, require = 0)
    private void incoming$copy(CallbackInfoReturnable<Object> cir) {
        cir.setReturnValue(FarLand.opened(cir.getReturnValue(), this));
    }
}
