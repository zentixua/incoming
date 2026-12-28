package ua.zentix.scene.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.scene.view.LateWeather;
import ua.zentix.scene.view.SeeThrough;

/** Rain and snow wait for the effects layer ({@link LateWeather}), and clouds hide it no more than a pane does ({@link SeeThrough#clouds}). */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Shadow
    private void renderSnowAndRain(LightTexture light, float partial, double x, double y, double z) {}

    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true)
    private void zentix$later(LightTexture light, float partial, double x, double y, double z, CallbackInfo ci) {
        if (LateWeather.hold(this::renderSnowAndRain, light, partial, x, y, z)) ci.cancel();
    }

    private static final String CLOUDS = "Lnet/minecraft/client/renderer/LevelRenderer;renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V";

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = CLOUDS))
    private void zentix$beforeClouds(CallbackInfo ci) { SeeThrough.clouds(true); }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = CLOUDS, shift = At.Shift.AFTER))
    private void zentix$afterClouds(CallbackInfo ci) { SeeThrough.clouds(false); }
}
