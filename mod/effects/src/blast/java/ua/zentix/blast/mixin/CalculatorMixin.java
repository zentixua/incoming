package ua.zentix.blast.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ua.zentix.blast.run.Sight;

/** The game looks at a body for its harm here, and once more for its push in the explosion itself ({@link ExplosionMixin}). */
@Mixin(ExplosionDamageCalculator.class)
abstract class CalculatorMixin {
    @WrapOperation(method = "getEntityDamageAmount", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Explosion;getSeenPercent(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/Entity;)F"))
    private float zentix$share(Vec3 at, Entity body, Operation<Float> count, Explosion x) {
        // without ExplosionMixin (this file of mixins is not required) the game counts for itself
        Sight s = x instanceof Sight.Seeing seen ? seen.zentix$sight() : null;
        return s == null ? count.call(at, body) : s.share(at, body, count);
    }
}
