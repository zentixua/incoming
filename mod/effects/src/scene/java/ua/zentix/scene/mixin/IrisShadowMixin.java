package ua.zentix.scene.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.culling.Frustum;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.scene.Shadows;

/**
 * Iris has no event for its shadow map: {@link Shadows} are drawn when its blocks and entities are, whether or not the pack lets entities cast (its lighter
 * profiles do not: these are parts of buildings). Without Iris it is not applied.
 */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shadows.ShadowRenderer", remap = false)
abstract class IrisShadowMixin {
    @Shadow
    public static Matrix4f MODELVIEW;
    @Shadow
    public static Frustum FRUSTUM;

    @Inject(method = "renderShadows", at = @At(value = "INVOKE", target = "Lnet/irisshaders/iris/shadows/ShadowRenderer;copyPreTranslucentDepth(Lnet/irisshaders/iris/mixin/LevelRendererAccessor;)V"),
            require = 0, remap = false)
    private void zentix$bodies(@Coerce Object levelRenderer, Camera camera, CallbackInfo ci) {
        PoseStack pose = new PoseStack();
        pose.mulPose(MODELVIEW);
        Shadows.draw(pose.last(), FRUSTUM, camera.getPosition());
    }
}
