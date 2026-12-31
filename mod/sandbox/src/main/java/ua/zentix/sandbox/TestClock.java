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
 * A GameTest server ticks without pauses, hundreds of ticks a second. Two things that go by the clock and not by ticks are put right for it.
 * <p>
 * What is counted on background threads takes real time: a test's limit of 400 ticks was half a second for it on one machine and enough on another. While
 * that counts, a tick lasts as long as the game's own; with nothing to count the server runs on as fast as it can.
 * <p>
 * The game adds 50 ms to its schedule with every tick, so the schedule ran minutes ahead of the clock, and what the game does "while the tick has time" had minutes:
 * a chunk that puts its own unloading back into the queue ({@code ChunkMap.processUnloads}) held one tick for twenty of them. A tick here has the time of one tick.
 */
public final class TestClock {
    private static final long TICK = 50_000_000L;
    private static final Field NEXT = ObfuscationReflectionHelper.findField(MinecraftServer.class, "nextTickTimeNanos");

    private final ThreadPoolExecutor counts;
    private long tickAt = System.nanoTime();

    private TestClock(ThreadPoolExecutor counts) {
        this.counts = counts;
    }

    /** From here on, on a GameTest server alone. {@code counts}: the threads whose work the ticks wait for. */
    public static void keep(ThreadPoolExecutor counts) {
        TestClock clock = new TestClock(counts);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, clock::begins);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, clock::ends);
    }

    /** Only ahead is it wrong: a server that is late has less time, as in the game. */
    private void begins(ServerTickEvent.Pre e) {
        if (!(e.getServer() instanceof GameTestServer server)) return;
        long latest = System.nanoTime() + TICK;
        try {
            if (NEXT.getLong(server) - latest > 0) NEXT.setLong(server, latest);
        } catch (IllegalAccessException x) {
            throw new IllegalStateException(x);
        }
    }

    private void ends(ServerTickEvent.Post e) {
        if (!(e.getServer() instanceof GameTestServer)) return;
        while ((counts.getActiveCount() > 0 || !counts.getQueue().isEmpty()) && System.nanoTime() - tickAt < TICK) LockSupport.parkNanos(200_000);
        tickAt = System.nanoTime();
    }
}
