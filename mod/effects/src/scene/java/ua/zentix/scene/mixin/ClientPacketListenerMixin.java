package ua.zentix.scene.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.scene.Glow;

/** Lamps of the scene step aside while the server's light comes in ({@link Glow#away}). */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
    @Shadow private ClientLevel level;

    @Inject(method = "applyLightData", at = @At("HEAD"))
    private void zentix$away(int x, int z, ClientboundLightUpdatePacketData data, CallbackInfo ci) {
        Glow.away(level, x, z);
    }

    @Inject(method = "applyLightData", at = @At("RETURN"))
    private void zentix$back(int x, int z, ClientboundLightUpdatePacketData data, CallbackInfo ci) {
        Glow.back(level);
    }
}
