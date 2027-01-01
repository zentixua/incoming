package ua.zentix.destruction.client.mixin;

import net.minecraft.client.renderer.ViewArea;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.destruction.client.Drawn;

/** A wall that has let go stands on the screen until its pieces can be drawn ({@link Drawn#held}): without this a section something else changes in loses it some frames before. Sodium: {@code client/sodium}. */
@Mixin(ViewArea.class)
abstract class ViewAreaMixin {
    @Inject(method = "setDirty", at = @At("HEAD"), cancellable = true)
    private void zentix$held(int x, int y, int z, boolean important, CallbackInfo ci) {
        if (Drawn.held(x, y, z)) ci.cancel();
    }
}
