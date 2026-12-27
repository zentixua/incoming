package ua.zentix.incoming.gametest;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.Explosion;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.entity.StrikeProjectile;

import java.lang.reflect.Field;
import java.util.UUID;

/** Which projectile an explosion belongs to. */
public final class BlastSource {
    private static final Field SOURCE;

    static {
        try {
            SOURCE = Explosion.class.getDeclaredField("damageSource");
            SOURCE.setAccessible(true);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    private BlastSource() {}

    /** Whose explosion: the projectile is the direct source of its damage, also when it burst late or beside its place; {@link Explosion} keeps that source to itself. */
    @Nullable
    public static UUID blastBy(Explosion x) {
        StrikeProjectile p = blastProjectile(x);
        return p == null ? null : p.getUUID();
    }

    /** The projectile itself: already out of the world, with the place and phase of its impact. */
    @Nullable
    public static StrikeProjectile blastProjectile(Explosion x) {
        DamageSource source;
        try {
            source = (DamageSource) SOURCE.get(x);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        return source != null && source.getDirectEntity() instanceof StrikeProjectile p ? p : null;
    }
}
