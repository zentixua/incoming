package ua.zentix.incoming.gametest;

import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.sandbox.TestClock;

import java.lang.reflect.Field;
import java.util.function.Consumer;

/**
 * A dedicated server's tick loop inside a GameTest server, for benches of work that lives between ticks (disk chunk
 * decodes) and paces itself by the tick schedule ({@code work.ChunkLoadPace}). A GameTest server ticks without pauses
 * ({@code GameTestServer.waitUntilNextTick} only runs queued tasks), so its schedule ({@code nextTickTimeNanos})
 * would run ahead of the clock and is set to one tick from now in each ({@code sandbox.TestClock}). Here it is kept at
 * 20 ticks a second, as {@code MinecraftServer.runServer} keeps it (a tick over 2 s late restarts it from now), and the time to the next
 * scheduled start is spent the vanilla way: running the server's tasks (chunk decodes, light, saves) while waiting, and
 * after the scheduled start only while tasks remain, up to 50 ms past the tick's end
 * ({@code delayedTasksMaxNextTickTimeNanos}). The wait runs after every other Post listener, so tick times
 * ({@code getTickTimesNanos}, written before Post) do not include it and the mod's tick-end measurements see the real
 * gap. Install for one bench only; {@link #remove} takes the listeners off.
 */
public final class RealTicks {
    private static final long TICK = 50_000_000L, CATCH_UP = 2_000_000_000L, DELAYED = 50_000_000L;
    private static final Field NEXT = ObfuscationReflectionHelper.findField(MinecraftServer.class, "nextTickTimeNanos"),
            DELAYED_UNTIL = ObfuscationReflectionHelper.findField(MinecraftServer.class, "delayedTasksMaxNextTickTimeNanos"),
            MAY_DELAY = ObfuscationReflectionHelper.findField(MinecraftServer.class, "mayHaveDelayedTasks");
    private final Consumer<ServerTickEvent.Post> schedule = this::schedule, idle = this::idle;
    private long scheduled;
    private boolean removed;

    private RealTicks() {}

    public static RealTicks install() {
        RealTicks t = new RealTicks();
        TestClock.kept = true;
        // before ChunkLoadPace.onTickEnd (LOWEST, registered at mod start) reads the schedule; idle after it
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, t.schedule);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, t.idle);
        return t;
    }

    public void remove() {
        if (removed) return;
        removed = true;
        TestClock.kept = false;
        NeoForge.EVENT_BUS.unregister(schedule);
        NeoForge.EVENT_BUS.unregister(idle);
    }

    private void schedule(ServerTickEvent.Post e) {
        long now = System.nanoTime();
        scheduled = scheduled == 0 || now - scheduled > CATCH_UP ? now + TICK : scheduled + TICK;
        try {
            NEXT.setLong(e.getServer(), scheduled);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void idle(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        long end = System.nanoTime(), until = Math.max(scheduled, end + DELAYED);
        try {
            // MinecraftServer.pollTask runs chunk tasks only while haveTime(): the delayed-task deadline vanilla sets
            DELAYED_UNTIL.setLong(server, until);
            MAY_DELAY.setBoolean(server, true);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException(ex);
        }
        server.managedBlock(() -> System.nanoTime() >= scheduled);
        // vanilla keeps running delayed tasks past the scheduled start while there are any
        while (System.nanoTime() < until && server.pollTask()) {
            // pollTask runs one
        }
    }
}
