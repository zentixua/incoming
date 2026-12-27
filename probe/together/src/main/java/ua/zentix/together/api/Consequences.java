package ua.zentix.together.api;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Where an event's effects on other parts go. A mod registers its wiring once, and an event finds it by its {@link Cause}: code cannot be saved
 * with a fire that outlives a restart. Nothing registered, nothing follows; no part looks for another.
 */
public interface Consequences {
    Consequences NONE = new Consequences() {};
    Map<ResourceLocation, Consequences> WIRED = new ConcurrentHashMap<>();

    static void register(ResourceLocation origin, Consequences to) { WIRED.put(origin, to); }
    static Consequences of(Cause c) { return WIRED.getOrDefault(c.origin(), NONE); }

    default void heat(Heat h, Cause c) {}
    /** The block keeps this share of its strength, counted from the whole block; 0: gone. */
    default void weakened(BlockPos at, float left, Cause c) {}
    /**
     * A block left its place, and later came to rest at another ({@code to} null: in the air or crumbled). Found missing by this scene: without it a
     * burning wall that falls leaves its fire hanging in the air and lies in the pile unburnt.
     */
    default void moved(BlockPos from, @Nullable BlockPos to, int piece, Cause c) {}
}
