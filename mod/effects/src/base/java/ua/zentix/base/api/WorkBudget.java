package ua.zentix.base.api;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import ua.zentix.base.inside.Lanes;

/** The work all parts together may do in a server tick, and the threads they share. One budget: parts divide it, nobody adds to it. */
public final class WorkBudget {
    private WorkBudget() {}

    /** Work that waits, done in units of a fraction of a millisecond. */
    @FunctionalInterface
    public interface Worker {
        /** Does one unit; false: nothing is left. Called again and again while the lane has time; at least once a tick, however late the server is. */
        boolean unit(MinecraftServer server);
    }

    /**
     * Registers a lane, once, at setup.
     *
     * @param order lower goes first: 0 what a player sees break, 100 what follows it, 200 what nobody waits for
     * @param share of the tick's work it may take at most while others wait, 0..1
     */
    public static void lane(ResourceLocation id, int order, double share, Worker worker) {
        Lanes.add(id, order, share, worker);
    }

    /**
     * Counts on a shared thread; give it a {@link BlockWindow.Shot}, never a level. Take the answer up on the server thread
     * ({@code thenAcceptAsync(…, server)}), and check {@link BlockWindow.Shot#current} before acting on it.
     */
    public static <T> CompletableFuture<T> background(Supplier<T> task) {
        return CompletableFuture.supplyAsync(task, Lanes.THREADS);
    }
}
