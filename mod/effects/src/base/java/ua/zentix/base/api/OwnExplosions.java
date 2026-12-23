package ua.zentix.base.api;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.level.Explosion;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.inside.ClaimQuestion;

/**
 * Tells our explosions from everyone else's in the game's explosion events. Whoever takes ordinary explosions over must leave ours alone, and
 * whoever listens to explosions should skip a {@link #question}. Server thread.
 */
public final class OwnExplosions {
    private static final Map<Explosion, Own> OURS = Collections.synchronizedMap(new WeakHashMap<>());

    private record Own(Cause cause, double kg) {}

    private OwnExplosions() {}

    /** An explosion a part made: before its first event. */
    public static <E extends Explosion> E mark(E explosion, Cause cause) {
        return mark(explosion, cause, 0);
    }

    /** @param kg its charge, TNT */
    public static <E extends Explosion> E mark(E explosion, Cause cause, double kg) {
        OURS.put(explosion, new Own(cause, kg));
        return explosion;
    }

    public static boolean is(Explosion explosion) {
        return question(explosion) || OURS.containsKey(explosion);
    }

    /** No explosion at all: {@link BlockWriter} asks claim protection which blocks may change. */
    public static boolean question(Explosion explosion) {
        return explosion instanceof ClaimQuestion;
    }

    /** Null: not ours. */
    public static @Nullable Cause cause(Explosion explosion) {
        if (explosion instanceof ClaimQuestion q) return q.cause;
        Own own = OURS.get(explosion);
        return own == null ? null : own.cause;
    }

    /** Kilograms of TNT in it; 0: not ours, no charge, or its maker has not said. The game's power says less: it is made from them. */
    public static double kg(Explosion explosion) {
        Own own = OURS.get(explosion);
        return own == null ? 0 : own.kg;
    }
}
