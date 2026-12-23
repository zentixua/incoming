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
    private static final Map<Explosion, Cause> OURS = Collections.synchronizedMap(new WeakHashMap<>());

    private OwnExplosions() {}

    /** An explosion a part made: before its first event. */
    public static <E extends Explosion> E mark(E explosion, Cause cause) {
        OURS.put(explosion, cause);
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
        return explosion instanceof ClaimQuestion q ? q.cause : OURS.get(explosion);
    }
}
