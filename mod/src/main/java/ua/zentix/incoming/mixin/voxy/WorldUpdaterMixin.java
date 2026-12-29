package ua.zentix.incoming.mixin.voxy;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.client.replay.FarRecorder;

/**
 * Every change of the far land passes here with the old one still in place: a Flashback recording keeps both ({@link FarRecorder}). Voxy tells nobody of a change beforehand. Where the
 * method is not found, a recording shows far land as it is now.
 */
@Pseudo
@Mixin(targets = "me.cortex.voxy.common.world.WorldUpdater", remap = false)
public abstract class WorldUpdaterMixin {
    @Inject(method = "insertUpdate", at = @At("HEAD"), require = 0)
    private static void incoming$changing(@Coerce Object into, @Coerce Object section, CallbackInfo ci) {
        FarRecorder.changing(into, section);
    }
}
