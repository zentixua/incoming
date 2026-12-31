package ua.zentix.incoming.gametest;

import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.inside.Lanes;

import java.lang.reflect.Field;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.locks.LockSupport;

/**
 * A GameTest server ticks without pauses, hundreds of ticks a second, while a charge and a fall are counted on background threads
 * in real time: a test's limit of 400 ticks was half a second for them on one machine and enough on another. While the laws count, a tick here
 * lasts as long as the game's own, so ticks measure the same as in the game; with nothing to count the server runs on as fast as it can.
 * <p>
 * And at the end of every tick the next one is due a tick from now. Each tick moves the schedule on by 50 ms however short it was, so it ran minutes ahead, and what the game does
 * "while there is time" had minutes: a chunk whose neighbours are still being made goes back into the queue of those to unload, and a server went round that queue for 21 minutes in one tick.
 */
final class LawPace {
    private static final long TICK = 50_000_000L;
    /** Every counted law of the libraries goes through these ({@code WorkBudget.background}). */
    private static final ThreadPoolExecutor LAWS = (ThreadPoolExecutor) Lanes.LAWS;

    private static final Field NEXT = ObfuscationReflectionHelper.findField(MinecraftServer.class, "nextTickTimeNanos");

    private static long tickAt = System.nanoTime();

    private LawPace() {}

    /** Before anything reads the schedule at the end of a tick ({@code HIGHEST}). */
    static void due(ServerTickEvent.Post e) {
        // from now, not only no later: a test that waits inside its ticks would else be behind for good after one long tick, and on a server that is behind our chunk loads come one in four ticks
        if (e.getServer() instanceof GameTestServer server) due(server, TICK);
    }

    /** The next tick is due so many ns from now. */
    static void due(MinecraftServer server, long in) {
        try {
            NEXT.setLong(server, System.nanoTime() + in);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException(ex);
        }
    }

    static void onTickEnd(ServerTickEvent.Post e) {
        if (!(e.getServer() instanceof GameTestServer)) return;
        while ((LAWS.getActiveCount() > 0 || !LAWS.getQueue().isEmpty()) && System.nanoTime() - tickAt < TICK) LockSupport.parkNanos(200_000);
        tickAt = System.nanoTime();
    }
}
