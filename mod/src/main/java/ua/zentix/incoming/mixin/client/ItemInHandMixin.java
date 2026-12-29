package ua.zentix.incoming.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.client.fx.layer.NukePass;

/**
 * The first-person hand is drawn and still alone in the depth buffer: the nuclear ball's light goes on it by that depth ({@link NukePass#hand}). NeoForge's last event of the world
 * comes before the hand, the next one after its depth is cleared. Changes nothing of the game's own drawing; without a hold here the hand is only not lit.
 */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandMixin {
    @Inject(method = "renderHandsWithItems", at = @At("TAIL"), require = 0)
    private void incoming$lit(float partialTicks, PoseStack poseStack, MultiBufferSource.BufferSource buffer, LocalPlayer player, int light, CallbackInfo ci) {
        NukePass.hand(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix());
    }
}
