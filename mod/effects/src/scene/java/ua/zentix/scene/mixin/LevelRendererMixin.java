package ua.zentix.scene.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.scene.view.LateWeather;

/** Rain and snow wait for the effects layer ({@link LateWeather}). */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Shadow
    private void renderSnowAndRain(LightTexture light, float partial, double x, double y, double z) {}

    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true)
    private void zentix$later(LightTexture light, float partial, double x, double y, double z, CallbackInfo ci) {
        if (LateWeather.hold(this::renderSnowAndRain, light, partial, x, y, z)) ci.cancel();
    }
}
