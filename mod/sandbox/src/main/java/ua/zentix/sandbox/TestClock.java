package ua.zentix.sandbox;

import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.lang.reflect.Field;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * A GameTest server ticks without pauses, hundreds of ticks a second. Two things that go by the clock and not by ticks are put right for it.
 * <p>
 * What is counted on background threads takes real time: a test's limit of 400 ticks was half a second for it on one machine and enough on another. While
 * that counts, a tick lasts as long as the game's own; with nothing to count the server runs on as fast as it can.
 * <p>
 * The game adds 50 ms to its schedule with every tick, so the schedule ran minutes ahead of the clock, and what the game does "while the tick has time" had minutes:
 * a chunk that puts its own unloading back into the queue ({@code ChunkMap.processUnloads}) held one tick for twenty of them. A tick here has the time of one tick, no more and no less.
 */
public final class TestClock {
    private static final long TICK = 50_000_000L;
    private static final Field NEXT = ObfuscationReflectionHelper.findField(MinecraftServer.class, "nextTickTimeNanos");

    /** A test keeps the schedule itself, late ticks included ({@code gametest/RealTicks}). */
    public static boolean kept;

    private final ThreadPoolExecutor counts;
    private long tickAt = System.nanoTime();

    private TestClock(ThreadPoolExecutor counts) {
        this.counts = counts;
    }

    /** From here on, on a GameTest server alone. {@code counts}: the threads whose work the ticks wait for. */
    public static void keep(ThreadPoolExecutor counts) {
        TestClock clock = new TestClock(counts);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, clock::begins);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, clock::ended);
    }

    /** Nor late: what a slow tick took would be missing in all the next ones, for a server that waits for the laws catches nothing up. */
    private void begins(ServerTickEvent.Pre e) {
        if (kept || !(e.getServer() instanceof GameTestServer server)) return;
        try {
            NEXT.setLong(server, System.nanoTime() + TICK);
        } catch (IllegalAccessException x) {
            throw new IllegalStateException(x);
        }
    }

    /** Between two ticks and with the server's tasks going on, as the game waits: within a tick it would count as the tick's own work, and what goes by that would find the server busy. */
    private void ended(ServerTickEvent.Post e) {
        if (!kept && e.getServer() instanceof GameTestServer server) server.tell(new TickTask(server.getTickCount(), () -> waits(server)));
    }

    private void waits(MinecraftServer server) {
        server.managedBlock(() -> counts.getActiveCount() == 0 && counts.getQueue().isEmpty() || System.nanoTime() - tickAt >= TICK);
        tickAt = System.nanoTime();
    }
}
