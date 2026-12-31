package ua.zentix.sandbox;

import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.lang.reflect.Field;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.locks.LockSupport;

/**
 * The clock of a GameTest server, which ticks without pauses, hundreds of ticks a second, while everything beside the tick goes by real time. Two things of the game are kept:
 * <ul>
 * <li>While laws are counted on other threads a tick lasts as long as the game's own: else a test's limit of 400 ticks was half a second for a fall on one machine and enough on
 * another. With nothing to count the server runs on as fast as it can.</li>
 * <li>The next tick is due a tick from now at most. Each tick moves the schedule on by 50 ms however short it was, so it ran minutes ahead, and what the game does "while there is time"
 * had minutes: a chunk whose neighbours are still being made goes back into the queue of those to unload, and a server went round that queue for 21 minutes in one tick.</li>
 * </ul>
 */
public final class TestClock {
    private static final long TICK = 50_000_000L;
    private static final Field NEXT = ObfuscationReflectionHelper.findField(MinecraftServer.class, "nextTickTimeNanos");

    private static long tickAt = System.nanoTime();

    private TestClock() {}

    /** @param laws what the laws are counted on beside the tick */
    public static void keep(ThreadPoolExecutor laws) {
        // before anything reads the schedule at the end of a tick
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ServerTickEvent.Post e) -> {
            if (e.getServer() instanceof GameTestServer s) due(s);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Post e) -> {
            if (!(e.getServer() instanceof GameTestServer)) return;
            while ((laws.getActiveCount() > 0 || !laws.getQueue().isEmpty()) && System.nanoTime() - tickAt < TICK) LockSupport.parkNanos(200_000);
            tickAt = System.nanoTime();
        });
    }

    private static void due(MinecraftServer server) {
        try {
            NEXT.setLong(server, Math.min(NEXT.getLong(server), System.nanoTime() + TICK));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
