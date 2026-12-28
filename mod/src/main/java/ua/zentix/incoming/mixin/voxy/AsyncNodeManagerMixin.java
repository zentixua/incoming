package ua.zentix.incoming.mixin.voxy;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.client.VoxyHold;

/**
 * Finished far meshes pass through here on their way to the card: those of land a nuclear wave is about to reach wait in {@link VoxyHold}. Voxy has no interface for it. Where these
 * methods are not found nothing waits, and the far ruins are made when the wave comes.
 */
@Pseudo
@Mixin(targets = "me.cortex.voxy.client.core.rendering.hierachical.AsyncNodeManager", remap = false)
public abstract class AsyncNodeManagerMixin {
    @Inject(method = "start", at = @At("HEAD"), require = 0)
    private void incoming$began(CallbackInfo ci) {
        VoxyHold.began(this);
    }

    @Inject(method = "stop", at = @At("HEAD"), require = 0)
    private void incoming$ended(CallbackInfo ci) {
        VoxyHold.ended(this);
    }

    @Inject(method = "submitGeometryResult", at = @At("HEAD"), cancellable = true, require = 0)
    private void incoming$mesh(@Coerce Object mesh, CallbackInfo ci) {
        if (VoxyHold.keeps(this, mesh)) ci.cancel();
    }

    @Inject(method = "submitChildChange", at = @At("HEAD"), cancellable = true, require = 0)
    private void incoming$children(@Coerce Object section, CallbackInfo ci) {
        if (VoxyHold.keepsChildren(this, section)) ci.cancel();
    }
}
