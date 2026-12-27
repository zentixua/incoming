package ua.zentix.base.inside;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.ClaimAsk;

/**
 * No explosion: the question to claim protection. Its {@code ExplosionEvent.Detonate} carries the places about to change; a handler takes out what it
 * protects, as from any explosion; or the bodies about to be hurt. Never finalised, so it neither sounds nor shows, and no packet leaves. Zero radius.
 */
public final class ClaimQuestion extends Explosion implements ClaimAsk {
    private final Cause cause;

    /** @param by what exploded; it is the source when no player is answerable, as of an explosion nobody lit */
    ClaimQuestion(ServerLevel level, Cause cause, @Nullable Entity by, Vec3 at) {
        this(level, cause, asker(level, cause.player()), by, at);
    }

    private ClaimQuestion(ServerLevel level, Cause cause, @Nullable Player asker, @Nullable Entity by, Vec3 at) {
        super(level, asker != null ? asker : by, level.damageSources().source(asker == null ? DamageTypes.EXPLOSION : DamageTypes.PLAYER_EXPLOSION, asker != null ? asker : by), null, at.x, at.y, at.z,
                0, false, BlockInteraction.DESTROY_WITH_DECAY, ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION, SoundEvents.GENERIC_EXPLODE);
        this.cause = cause;
    }

    @Override
    public Cause cause() {
        return cause;
    }

    /**
     * The answerable player wherever they are. Of one who has left, a stand-in with their id: without it the same event would become nobody's half way, which
     * some claim mods let through and others stop.
     */
    private static @Nullable Player asker(ServerLevel level, @Nullable UUID id) {
        if (id == null) return null;
        Player here = level.getServer().getPlayerList().getPlayer(id);
        if (here != null) return here;
        var names = level.getServer().getProfileCache();
        return FakePlayerFactory.get(level, names == null ? new GameProfile(id, "") : names.get(id).orElseGet(() -> new GameProfile(id, "")));
    }
}
