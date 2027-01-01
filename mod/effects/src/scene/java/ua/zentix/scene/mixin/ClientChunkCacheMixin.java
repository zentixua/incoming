package ua.zentix.scene.mixin;

import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.scene.light.LightAside;

/** Sections are marked on the render thread only: light worked out on another ({@link LightAside}) tells of them when it is done. */
@Mixin(ClientChunkCache.class)
abstract class ClientChunkCacheMixin {
    @Inject(method = "onLightUpdate", at = @At("HEAD"), cancellable = true)
    private void zentix$aside(LightLayer layer, SectionPos at, CallbackInfo ci) {
        if (LightAside.takes(at.asLong())) ci.cancel();
    }
}
