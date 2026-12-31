package ua.zentix.lab;

import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.gametest.framework.GameTestServer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.Base;
import ua.zentix.base.inside.Lanes;

/**
 * A GameTest server ticks without pauses, some three thousand ticks a second, while a charge and a fall are counted on background threads in real time: a limit of 2000 ticks
 * was .7 s for them, and a fall that takes a second failed as one that never ends. While the laws count, a tick here lasts up to the game's own 50 ms, so ticks
 * measure what they do in the game. The same as Incoming's own for its tests, which the libraries do not know.
 */
@Mod(Base.ID)
public final class LawPace {
    private static final long TICK = 50_000_000L;
    /** Every law of a blast and a fall goes through these ({@code WorkBudget.background}). */
    private static final ThreadPoolExecutor LAWS = (ThreadPoolExecutor) Lanes.LAWS;
    private static long tickAt = System.nanoTime();

    public LawPace() {
        // the laws are set to work between two ticks: before the next one takes up what they found
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LawPace::waits);
    }

    private static void waits(ServerTickEvent.Pre e) {
        if (!(e.getServer() instanceof GameTestServer)) return;
        while ((LAWS.getActiveCount() > 0 || !LAWS.getQueue().isEmpty()) && System.nanoTime() - tickAt < TICK) LockSupport.parkNanos(100_000);
        tickAt = System.nanoTime();
    }
}
