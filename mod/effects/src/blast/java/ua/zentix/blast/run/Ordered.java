package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Furnishing;
import ua.zentix.base.api.OwnExplosions;
import ua.zentix.blast.api.Detonation;
import ua.zentix.blast.law.Charge;

/** Charges a mod asks for by kilograms. The game's explosion made for them carries the damage, the drops and the events; it is never run or sent. */
public final class Ordered {
    /** m */
    private static final double OFF = .05;

    private Ordered() {}

    /** On a face the point is in the block itself or before it by the way the numbers round: the wave begins before it. */
    static Vec3 open(Detonation d) {
        return d.into() == null ? d.at() : d.at().relative(d.into(), -OFF);
    }

    public static void go(ServerLevel level, Detonation d, Consumer<Detonation.Answer> then, Runnable gone) {
        BlockPos at = BlockPos.containing(d.at());
        if (level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4) == null) {
            then.accept(Detonation.Answer.NOT_READY);
            return;
        }
        Cause cause = d.cause();
        DamageSource by = d.source() != null ? d.source() : level.damageSources().explosion(d.body(), cause.player(level));
        var goes = !cause.may().breaks() ? Explosion.BlockInteraction.KEEP
                : level.getGameRules().getBoolean(GameRules.RULE_BLOCK_EXPLOSION_DROP_DECAY) ? Explosion.BlockInteraction.DESTROY_WITH_DECAY : Explosion.BlockInteraction.DESTROY;
        Explosion x = OwnExplosions.mark(new Explosion(level, d.body(), by, null, d.at().x, d.at().y, d.at().z, (float) Math.cbrt(d.kg() / Charge.PER_POWER), false, goes,
                ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION, BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.EMPTY)), cause, d.kg());
        if (EventHooks.onExplosionStart(level, x)) {
            then.accept(Detonation.Answer.REFUSED);
            return;
        }
        Vec3 open = open(d);
        Blasts.ALL.ask(level, new Blasts.Waiting(new Author(x, (e, b) -> !cause.may().breaks() && Furnishing.is(b)), cause, open, d.kg(), null, List.of(), cause.may().breaks(), List.of(), new LongOpenHashSet(), new Blasts.Order(d, then, gone)));
    }
}
