package ua.zentix.incoming.nuclear.world;

import ua.zentix.incoming.IncomingConfig;

/** The ruin pool as tests of other packages see it. */
public final class RuinPool {
    private RuinPool() {}

    /** Tasks the pool takes at its active threads ({@link RuinWorkers#capacity}): fewer once a busy server has lowered them. */
    public static int capacity() {
        return RuinWorkers.capacity();
    }

    /** Pool of {@code setting} threads from now on ({@code ruin_threads}): the pool takes a new setting with a task. */
    public static void threads(int setting) {
        IncomingConfig.SERVER.nukeRuinThreads.set(setting);
        RuinWorkers.submit(() -> null, RuinWorkers.Priority.FAR);
    }
}
