package ua.zentix.incoming.mixin.xaero;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.client.Quiet;

/**
 * While a nuclear wave passes ({@link Quiet}) Xaero's World Map does not redraw its map on the render thread: every chunk the wave changes is
 * drawn anew there, 4-5 ms a frame on an RTX 4060 laptop. It finds the changed chunks afterwards by itself. An open screen (its map) is served.
 * Checked on World Map 1.47.0; without the target nothing happens.
 */
@Pseudo
@Mixin(targets = "xaero.map.MapProcessor", remap = false)
public abstract class MapWaitsMixin {
    @Inject(method = "onRenderProcess", at = @At("HEAD"), cancellable = true, require = 0)
    private void incoming$later(Minecraft game, CallbackInfo ci) {
        if (Quiet.map()) ci.cancel();
    }
}
