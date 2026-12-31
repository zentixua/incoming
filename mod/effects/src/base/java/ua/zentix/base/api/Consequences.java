package ua.zentix.base.api;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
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

    /** Whether fire passes from block to block; else only what was lit burns. Asked while it burns, also on a thread of the laws: look at no world. */
    default boolean spreads(Cause cause) {
        return true;
    }

    /**
     * The explosion claim protection is asked with about what the event changes: a {@link ClaimAsk} centred at {@code at}, zero radius, {@code KEEP}. A mod whose own
     * explosions have a source and a damage of their own gives them here, so that a claim answers the event and all that follows from it alike. Null: a
     * question in the name of the answerable player, or of {@code by} when there is none.
     *
     * @param by what exploded ({@link Cause#by}): a stand-in never in the world, for the thing itself is gone by now
     */
    default @Nullable Explosion question(ServerLevel level, Vec3 at, @Nullable Entity by, Cause cause) {
        return null;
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
