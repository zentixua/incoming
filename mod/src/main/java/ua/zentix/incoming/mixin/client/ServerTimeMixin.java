package ua.zentix.incoming.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.client.ClientStall;

/**
 * The server's game time arriving, on the client thread and in packet order, before it replaces the level's own: how far a
 * blocked client thread left the level behind ({@link ClientStall}). NeoForge has no event for it. Observes only.
 */
@Mixin(ClientPacketListener.class)
public abstract class ServerTimeMixin {
    @Inject(method = "handleSetTime", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;setGameTime(J)V"))
    private void incoming$serverTime(ClientboundSetTimePacket packet, CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        if (level != null) ClientStall.serverTime(level.getGameTime(), packet.getGameTime());
    }
}
