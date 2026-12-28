package ua.zentix.explosions.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import ua.zentix.explosions.Barred;

/** Create Big Cannons asks others by {@code ProjectileDamageEvent} before a shell goes off, and empties its list of blocks only when all is over: too late for whoever took them in between. */
@Pseudo
@Mixin(targets = "rbasamoyai.createbigcannons.remix.CustomExplosion$Impl", remap = false)
abstract class BigCannonsExplosionMixin implements Barred {
    @Shadow
    protected boolean canDamageTerrain;

    @Override
    public boolean zentix_explosions$barred() {
        return !canDamageTerrain;
    }
}
