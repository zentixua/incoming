package ua.zentix.base.api;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;

/**
 * How the cores of a machine are shared out: one law for the pools made here. Each says how many threads it is good for; together they never work on more than
 * the game can spare ({@link #most}), what a player waits for first. Threads over that wait: a priority alone holds nothing back on Linux, where Java ignores it.
 * <p>
 * Short work that anyone may do (a table read ahead, a mesh) goes to the game's own pool, {@code Util.backgroundExecutor}, and needs none.
 */
public final class Cores {
    /** Whose work goes first when there are not threads for all. One place is kept for the other, or a city's ruins would hold up its far picture for minutes. */
    public enum Order {
        /** A player waits to see it: what falls, what a wave has struck. */
        NOW,
        /** It can come some seconds later: far land, maps, what is prepared ahead. */
        LATER
    }

    private static final Places ALL = new Places(most(Runtime.getRuntime().availableProcessors(), FMLEnvironment.dist == Dist.CLIENT));

    private Cores() {}

    /** Threads for the laws of blasts and falls: two of four cores, then a third of them. Several large falls at once want one each. */
    public static int laws() {
        return laws(Runtime.getRuntime().availableProcessors());
    }

    static int laws(int cores) {
        return cores < 6 ? Math.clamp(cores / 2, 1, 2) : Math.clamp(cores / 3, 2, 8);
    }

    /**
     * Threads for what bursts do to buildings: of all the game can spare but two, which the falls seen meanwhile keep, or a raid of many questions of a second each would hold them up. On four cores as many as for {@link #laws}. Measured on four
     * cores only.
     */
    public static int bursts() {
        return bursts(Runtime.getRuntime().availableProcessors(), FMLEnvironment.dist == Dist.CLIENT);
    }

    static int bursts(int cores, boolean client) {
        return Math.max(laws(cores), room(cores, client) - 2);
    }

    /** Threads of the game's own pool that help one fall with its laws, and as many of Jolt's: for one alone uses a single one of {@link #laws}. */
    public static int help() {
        return help(Runtime.getRuntime().availableProcessors(), FMLEnvironment.dist == Dist.CLIENT);
    }

    static int help(int cores, boolean client) {
        return Math.clamp(Math.min(client ? cores / 2 - 1 : cores / 2, room(cores, client) - 1), 0, 7);
    }

    /**
     * Falls at work and all who help them are no more than this together: many falls share out the cores by themselves. One core is left beside the server thread's for the game's workers, the collector and
     * the disk: with that one taken too the server thread, on four cores, stood ready without a core for two ms more of every tick.
     */
    public static int room() {
        return room(Runtime.getRuntime().availableProcessors(), FMLEnvironment.dist == Dist.CLIENT);
    }

    static int room(int cores, boolean client) {
        return Math.max(0, cores - (client ? 3 : 2));
    }

    /**
     * Threads of all pools at work at once: all cores but the server thread's, one for the game's own work beside it (chunks, garbage) and, with a client in the game, the one that
     * draws. Never fewer than the laws have, or a fall on a small machine would be late.
     */
    static int most(int cores, boolean client) {
        return Math.max(laws(cores), room(cores, client));
    }

    /** A pool of so many threads, in the order the work comes. */
    public static ThreadPoolExecutor pool(String name, int threads, Order order) {
        return pool(name, threads, order, new LinkedBlockingQueue<>());
    }

    /** Threads that have nothing to do for half a minute go. A task may not wait for another one's: with every place taken it would wait for ever. */
    public static ThreadPoolExecutor pool(String name, int threads, Order order, BlockingQueue<Runnable> queue) {
        return pool(ALL, name, threads, order, queue);
    }

    static ThreadPoolExecutor pool(Places places, String name, int threads, Order order, BlockingQueue<Runnable> queue) {
        AtomicInteger number = new AtomicInteger();
        var pool = new ThreadPoolExecutor(threads, threads, 30, TimeUnit.SECONDS, queue, r -> {
            Thread t = new Thread(r, name + " " + number.incrementAndGet());
            t.setDaemon(true);
            t.setPriority(order == Order.NOW ? Thread.NORM_PRIORITY - 1 : Thread.MIN_PRIORITY);
            return t;
        }) {
            @Override
            protected void beforeExecute(Thread t, Runnable r) {
                places.take(order);
            }

            @Override
            protected void afterExecute(Runnable r, Throwable failed) {
                places.give(order);
            }
        };
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }

    static final class Places {
        private final int most;
        /** By {@link Order}. */
        private final int[] taken = new int[2], waiting = new int[2];

        Places(int most) {
            this.most = most;
        }

        synchronized void take(Order order) {
            boolean stopped = false;
            waiting[order.ordinal()]++;
            while (!stopped && !free(order)) {
                try {
                    wait();
                } catch (InterruptedException e) {
                    // its pool closes: the task begins at once and sees that for itself
                    stopped = true;
                }
            }
            waiting[order.ordinal()]--;
            taken[order.ordinal()]++;
            if (stopped) Thread.currentThread().interrupt();
            // who stood back for this one may go now
            notifyAll();
        }

        synchronized void give(Order order) {
            taken[order.ordinal()]--;
            notifyAll();
        }

        private boolean free(Order order) {
            int left = most - taken[0] - taken[1];
            // the one kept: LATER waits and has none, and there is more than one in all
            boolean kept = most > 1 && waiting[1] > 0 && taken[1] == 0;
            return left > 0 && (order == Order.NOW ? left > 1 || !kept : kept || waiting[0] == 0);
        }

        /** Threads that wait for a place (for tests). */
        synchronized int waiting() {
            return waiting[0] + waiting[1];
        }
    }
}
