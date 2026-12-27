package ua.zentix.explosions.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.world.level.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import ua.zentix.blast.run.Takeover;

/** Create Big Cannons tells the clients of an explosion itself, for its own cloud and sound: of one shown by us it says nothing. */
@Pseudo
@Mixin(targets = "rbasamoyai.createbigcannons.CreateBigCannons", remap = false)
abstract class BigCannonsMixin {
    @WrapWithCondition(method = "handleCustomExplosion", at = @At(value = "INVOKE",
            target = "Lrbasamoyai/createbigcannons/remix/CustomExplosion;sendExplosionToClient(Lnet/minecraft/server/level/ServerPlayer;)V"))
    private static boolean zentix_explosions$shown(@Coerce Object explosion, net.minecraft.server.level.ServerPlayer player) {
        return !(explosion instanceof Explosion x && Takeover.took(x));
    }
}
