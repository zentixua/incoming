package ua.zentix.base.inside;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.Cause;

/**
 * No explosion: the question to claim protection. Its {@code ExplosionEvent.Detonate} carries the places about to change; a handler takes out what it
 * protects, as from any explosion. Never finalised, so it neither sounds nor shows, and no packet leaves. Zero radius, no entities.
 */
public final class ClaimQuestion extends Explosion {
    public final Cause cause;

    ClaimQuestion(ServerLevel level, Cause cause, Vec3 at) {
        super(level, cause.player(level), cause.damage(level, cause.player() == null ? DamageTypes.EXPLOSION : DamageTypes.PLAYER_EXPLOSION), null, at.x, at.y, at.z,
                0, false, BlockInteraction.DESTROY_WITH_DECAY, ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION, SoundEvents.GENERIC_EXPLODE);
        this.cause = cause;
    }
}
