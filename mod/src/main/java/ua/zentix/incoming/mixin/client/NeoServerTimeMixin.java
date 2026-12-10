package ua.zentix.incoming.mixin.client;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.handlers.ClientPayloadHandler;
import net.neoforged.neoforge.network.payload.ClientboundCustomSetTimePayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.client.ClientStall;

/**
 * NeoForge's own time payload, which a NeoForge server sends in place of vanilla's packet ({@code MinecraftServer.synchronizeTime})
 * to every client with its channel: the server's game time before it replaces the level's ({@link ClientStall}). Observes only.
 */
@Mixin(value = ClientPayloadHandler.class, remap = false)
public abstract class NeoServerTimeMixin {
    @Inject(method = "handle(Lnet/neoforged/neoforge/network/payload/ClientboundCustomSetTimePayload;Lnet/neoforged/neoforge/network/handling/IPayloadContext;)V",
            at = @At("HEAD"))
    private static void incoming$serverTime(ClientboundCustomSetTimePayload payload, IPayloadContext context, CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        if (level != null) ClientStall.serverTime(level.getGameTime(), payload.gameTime());
    }
}
