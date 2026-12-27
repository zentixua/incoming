package ua.zentix.explosions.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.explosions.PointBlank;

/**
 * Point Blank counts its explosions by its own copy of the game's code, which leaves out the event all explosions of the game send: neither we nor
 * claims hear of them. One that is ours goes by the game's own code instead, event included; its author's lists stay empty.
 */
@Pseudo
@Mixin(targets = "com.vicmatskiv.pointblank.explosion.CustomExplosion", remap = false)
abstract class PointBlankExplosionMixin extends Explosion {
    @Shadow
    private Level level;

    private PointBlankExplosionMixin(Level level, Entity source, double x, double y, double z, float power, boolean fire, BlockInteraction blocks) {
        super(level, source, x, y, z, power, fire, blocks);
    }

    @Inject(method = "explode()V", at = @At("HEAD"), cancellable = true)
    private void zentix_explosions$game(CallbackInfo ci) {
        if (!(level instanceof ServerLevel) || !PointBlank.takes(this)) return;
        super.explode();
        PointBlank.gone(this);
        ci.cancel();
    }

    @Inject(method = "explode()V", at = @At("RETURN"))
    private void zentix_explosions$gone(CallbackInfo ci) {
        if (level instanceof ServerLevel) PointBlank.gone(this);
    }
}
