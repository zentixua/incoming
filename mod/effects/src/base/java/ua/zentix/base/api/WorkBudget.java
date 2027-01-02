package ua.zentix.base.api;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.Util;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import ua.zentix.base.inside.Lanes;

/** The work all parts together may do in a server tick, and the threads they share. One budget: parts divide it, nobody adds to it. */
public final class WorkBudget {
    private WorkBudget() {}

    /**
     * @param most   of the tick's budget it takes at most, 0..1
     * @param leaves of the budget it leaves to lanes behind it while they have work, 0..1
     * @param early  it also works before the worlds tick, in the time the simulation will not need: for what a player waits to see. A window that is
     *               short costs nothing; the one after the worlds is always there
     */
    public record Share(double most, double leaves, boolean early) {}

    /** Work in many short units with a queue of its own, such as a {@link UnitQueue} a world. */
    public interface Lane {
        /** Whether it has work: lanes before it then leave it its part. */
        boolean pending(MinecraftServer server);

        /** Its clock: one a server, kept with the overworld ({@link WorkClock#decaying}). */
        WorkClock clock(MinecraftServer server);

        /**
         * Works until the clock stops it: {@link WorkClock#canStart} before each unit, {@link WorkClock#end} after it. Once or twice a tick.
         *
         * @param levels every world, beginning with another one each tick
         */
        void work(MinecraftServer server, List<ServerLevel> levels, WorkClock clock);

        /** The lane's last window in this tick is over. */
        default void after(MinecraftServer server, List<ServerLevel> levels) {}
    }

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
     */
    public static void lane(ResourceLocation id, int order, Share share, Lane lane) {
        Lanes.add(id, order, share, lane);
    }

    /**
     * The simple kind, after the worlds only.
     *
     * @param share of the tick's work it may take at most, 0..1
     */
    public static void lane(ResourceLocation id, int order, double share, Worker worker) {
        lane(id, order, new Share(share, 0, false), new Simple(worker));
    }

    private static final class Simple implements Lane {
        private final Worker worker;
        /** One server runs in a game at a time; what it holds are measurements, not the world's state. */
        private final WorkClock clock = WorkClock.decaying(.5);
        private boolean waits;

        Simple(Worker worker) {
            this.worker = worker;
        }

        @Override
        public boolean pending(MinecraftServer server) {
            return waits;
        }

        @Override
        public WorkClock clock(MinecraftServer server) {
            return clock;
        }

        @Override
        public void work(MinecraftServer server, List<ServerLevel> levels, WorkClock clock) {
            do {
                long began = clock.begin();
                waits = worker.unit(server);
                clock.end(began);
            } while (waits && clock.canStart());
        }
    }

    /** The mod that has a setting for it says how much a tick may take, ns; 30 ms without it. */
    public static void perTick(LongSupplier nanos) {
        Lanes.budget(nanos);
    }

    public static long perTick() {
        return Lanes.budget();
    }

    /** Time of all lanes in the server's tick of this number, ns; the last 100 are kept. */
    public static long ownNanos(int tick) {
        return Lanes.ownNanos(tick);
    }

    /**
     * What a lane has spent in a tick.
     *
     * @param nanos  both windows
     * @param before of it, before the worlds
     * @param early  that window was open
     */
    public record Spent(long nanos, long before, boolean early) {}

    /** Whether that lane has work now. */
    public static boolean waits(MinecraftServer server, ResourceLocation lane) {
        return Lanes.pending(server, lane);
    }

    /** This tick so far. */
    public static Spent spent(MinecraftServer server, ResourceLocation lane) {
        return Lanes.spent(server, lane);
    }

    /** The game had chunks to unload this tick whether it had time or not. */
    public static boolean unloadDebt(MinecraftServer server) {
        return Lanes.timing(server).hasUnloadDebt();
    }

    /**
     * Counts on a shared thread; give it a {@link BlockWindow.Shot}, never a level. Take the answer up on the server thread
     * ({@code thenAcceptAsync(…, server)}), and check {@link BlockWindow.Shot#current} before acting on it.
     *
     * @param kind whose work it is: kinds go by turns, however much one of them has asked for
     */
    public static <T> CompletableFuture<T> background(String kind, Supplier<T> task) {
        return CompletableFuture.supplyAsync(task, r -> Lanes.law(kind, r));
    }

    /**
     * For work on shared threads that can itself be cut into parts.
     *
     * @param threads the game's own, which may be busy: whoever asks must be able to do without
     * @param help    how many of them one piece of work may ask for
     * @param room    how many threads all such work under way and its helpers may keep busy together, less than there are
     */
    public record Helpers(Executor threads, int help, int room) {}

    public static Helpers helpers() {
        return new Helpers(Util.backgroundExecutor(), Cores.help(), Cores.room());
    }
}
