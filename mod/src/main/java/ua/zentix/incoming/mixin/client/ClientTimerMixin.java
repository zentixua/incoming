package ua.zentix.incoming.mixin.client;

import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.zentix.incoming.client.ClientStall;

/**
 * The client ticks a frame asks for ({@code Minecraft.runTick} runs at most ten of them): {@link ClientStall} counts the ones
 * vanilla drops after a blocked client thread. Observes only; the timer is untouched.
 */
@Mixin(DeltaTracker.Timer.class)
public abstract class ClientTimerMixin {
    @Inject(method = "advanceTime", at = @At("RETURN"))
    private void incoming$asked(long time, boolean advanceGameTime, CallbackInfoReturnable<Integer> cir) {
        if (advanceGameTime) ClientStall.frame(cir.getReturnValueI());
    }
}
