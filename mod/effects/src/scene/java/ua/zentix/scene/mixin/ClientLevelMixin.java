package ua.zentix.scene.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.scene.Glow;

/** Lamps of the scene light again once the server's light of this frame is in ({@link Glow#back}). */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
    @Inject(method = "pollLightUpdates", at = @At("RETURN"))
    private void zentix$back(CallbackInfo ci) {
        Glow.back((ClientLevel) (Object) this);
    }
}
