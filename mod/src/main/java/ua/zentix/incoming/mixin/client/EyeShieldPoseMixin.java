package ua.zentix.incoming.mixin.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.client.nuclear.EyeShieldPose;

/**
 * A player's body at a nuclear flash. The loader has no event between a model's animation and its drawing. After the other mods here
 * (a higher priority goes in later): playerAnimator and Not Enough Animations set the arms at the same place, and we only blend from
 * whatever they left. Nothing is up: one field is read.
 */
@Mixin(value = PlayerModel.class, priority = 1500)
public abstract class EyeShieldPoseMixin {
    @Shadow @Final
    private ModelPart cloak;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void incoming$shieldEyes(LivingEntity entity, float walk, float speed, float age, float yaw, float pitch, CallbackInfo ci) {
        EyeShieldPose.pose((PlayerModel<?>) (Object) this, entity, cloak);
    }
}
