package ua.zentix.base.api;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/**
 * Where the effects of one part on another go. A mod registers its wiring once, under its own id, and every event finds it by its
 * {@link Cause#origin}: code cannot be saved with a fire that outlives a restart. Nothing registered, nothing follows; no part looks for another
 * or asks which mods are installed. Server thread.
 */
public interface Consequences {
    Consequences NONE = new Consequences() {};

    /** Called once for a mod, at its setup. */
    static void register(ResourceLocation origin, Consequences to) {
        if (Wiring.ALL.putIfAbsent(origin, to) != null) throw new IllegalStateException("consequences of " + origin + " are registered already");
    }

    static Consequences of(Cause cause) {
        return Wiring.ALL.getOrDefault(cause.origin(), NONE);
    }

    /** Whether fire passes from block to block; else only what was lit burns. Asked while it burns. */
    default boolean spreads(Cause cause) {
        return true;
    }

    /** Heat is given before the blocks it falls on are removed: what burns must still be there to take it. */
    default void heat(ServerLevel level, Heat heat, Cause cause) {}

    /** The block keeps this share of the strength it had whole; 0: it holds nothing and goes. */
    default void weakened(ServerLevel level, BlockPos at, float left, Cause cause) {}

    /** How much of the block's face is charred now, 0..1: its flying and fallen pieces look the same. */
    default void charred(ServerLevel level, BlockPos at, float share, Cause cause) {}

    /**
     * A block left its place with a piece, and later came to rest: called with {@code to} null when it leaves, and with both when it lands, or with
     * {@code to} null and {@code piece} -1 when it crumbled. What burns on it goes along.
     *
     * @param piece the piece that carries it, one number for an event of destruction
     */
    default void moved(ServerLevel level, BlockPos from, @Nullable BlockPos to, int piece, Cause cause) {}
}

final class Wiring {
    static final Map<ResourceLocation, Consequences> ALL = new ConcurrentHashMap<>();

    private Wiring() {}
}
