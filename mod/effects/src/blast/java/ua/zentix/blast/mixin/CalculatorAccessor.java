package ua.zentix.blast.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.EntityBasedExplosionDamageCalculator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whose code answers for the blocks. */
@Mixin(EntityBasedExplosionDamageCalculator.class)
public interface CalculatorAccessor {
    @Accessor("source")
    Entity zentix$source();
}
