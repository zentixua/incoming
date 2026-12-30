package ua.zentix.incoming.api;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.ClaimAsk;
import ua.zentix.incoming.registry.ModDamageTypes;
import ua.zentix.incoming.registry.ModEntities;
import ua.zentix.incoming.registry.ModParticles;
import ua.zentix.incoming.registry.ModSounds;

/**
 * Not a physical explosion: Incoming's question to claim protection. Before Incoming changes blocks outside a real
 * charge's own vanilla explosion (a crater, broken glass, a collapse, fire, fragment dents, nuclear ruins, the flash,
 * distant LOD copies), it posts {@code ExplosionEvent.Detonate} on {@code NeoForge.EVENT_BUS} with an explosion of this
 * class: zero radius, block interaction {@code KEEP}, its block list the positions about to change. A handler removes the positions it protects, as it
 * does for any explosion, and Incoming leaves those positions as they are. A query with an empty block list and with
 * entities asks the same about bodies the blast is about to hurt. The event is posted on the
 * server thread, only for positions in chunks already in memory, and centred where the world is in memory around the
 * centre (some explosion listeners read blocks near it). Nothing else follows: the query is never finalized and
 * sends no explosion packet; entities, sounds, explosions and block changes a listener answers it with do not come into the
 * world ({@link ClaimAsk#ask}). Listeners that react to explosions themselves (effects, sounds, power grids) should still
 * skip it ({@code event.getExplosion() instanceof ClaimQuery}). {@code ua.zentix.base.api.OwnExplosions.question(explosion)}
 * tells every such question, those of the explosions and fires mods too, which are of another class.
 * <p>
 * Attribution follows the cause: a conventional strike's query carries its projectile as the direct source and the
 * strike damage source, as the strike's own explosion does (after the impact, a stand-in of the same entity type that is
 * never in the world), and never its owner; a nuclear detonation's query, whoever asks it, carries a stand-in of the
 * ICBM: one detonation is one cause whatever brought it, and some claim mods let through what has no source.
 */
public final class ClaimQuery extends Explosion implements ClaimAsk {
    @Nullable
    private final Entity direct;
    @Nullable
    private final DamageSource source;
    @Nullable
    private final Cause cause;

    public ClaimQuery(ServerLevel level, @Nullable Entity direct, @Nullable DamageSource source, Vec3 at) {
        this(level, direct, source, at, null);
    }

    /** @param cause the event it asks for, when the libraries ask */
    public ClaimQuery(ServerLevel level, @Nullable Entity direct, @Nullable DamageSource source, Vec3 at, @Nullable Cause cause) {
        this(level, direct == null && source != null && source.is(ModDamageTypes.NUCLEAR_BLAST) ? icbm(level, at) : direct, source, cause, at);
    }

    private ClaimQuery(ServerLevel level, @Nullable Entity direct, @Nullable DamageSource source, @Nullable Cause cause, Vec3 at) {
        super(level, direct, source, null, at.x, at.y, at.z, 0f, false, BlockInteraction.KEEP, ModParticles.NONE.get(),
                ModParticles.NONE.get(), ModSounds.SILENT);
        this.direct = direct;
        this.source = source;
        this.cause = cause;
    }

    @Override
    @Nullable
    public Cause cause() {
        return cause;
    }

    @Nullable
    private static Entity icbm(ServerLevel level, Vec3 at) {
        Entity icbm = ModEntities.ICBM.get().create(level);
        if (icbm != null) icbm.moveTo(at);
        return icbm;
    }

    /** The same question centred at {@code at} (a handler may read the world around the centre). */
    public ClaimQuery at(ServerLevel level, Vec3 at) {
        return new ClaimQuery(level, direct, source, at, cause);
    }
}
