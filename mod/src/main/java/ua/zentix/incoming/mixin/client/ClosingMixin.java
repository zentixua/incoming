package ua.zentix.incoming.mixin.client;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.matter.Matter;

/**
 * The thread that makes the smoke's programs leaves the driver before the game's window goes. {@code GameShuttingDownEvent} does not come while the game still loads, and that is when the thread is at work.
 */
@Mixin(Minecraft.class)
abstract class ClosingMixin {
    @Inject(method = "close", at = @At("HEAD"))
    private void incoming$quit(CallbackInfo ci) { Matter.quit(); }
}
