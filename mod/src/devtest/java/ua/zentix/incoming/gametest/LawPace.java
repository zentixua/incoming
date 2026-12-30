package ua.zentix.incoming.gametest;

import net.minecraft.gametest.framework.GameTestServer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.inside.Lanes;

import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.locks.LockSupport;

/**
 * A GameTest server ticks without pauses, hundreds of ticks a second, while a charge and a fall are counted on background threads
 * in real time: a test's limit of 400 ticks was half a second for them on one machine and enough on another. While the laws count, a tick here
 * lasts as long as the game's own, so ticks measure the same as in the game; with nothing to count the server runs on as fast as it can.
 */
final class LawPace {
    private static final long TICK = 50_000_000L;
    /** Every counted law of the libraries goes through these ({@code WorkBudget.background}). */
    private static final ThreadPoolExecutor LAWS = (ThreadPoolExecutor) Lanes.THREADS;

    private static long tickAt = System.nanoTime();

    private LawPace() {}

    static void onTickEnd(ServerTickEvent.Post e) {
        if (!(e.getServer() instanceof GameTestServer)) return;
        while ((LAWS.getActiveCount() > 0 || !LAWS.getQueue().isEmpty()) && System.nanoTime() - tickAt < TICK) LockSupport.parkNanos(200_000);
        tickAt = System.nanoTime();
    }
}
