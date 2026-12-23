package ua.zentix.base.inside;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.api.WorkBudget;

/** The tick's work, simple for now: one window after the worlds have ticked. The scheduler with an early window and reserves moves in behind the same calls. */
public final class Lanes {
    /** All parts together, a tick; and on a server that is late already. */
    static final long FULL = 30_000_000, LATE = 2_000_000;

    private record Lane(ResourceLocation id, int order, double share, WorkBudget.Worker worker) {}

    /** Registered at setup, the same for every world. */
    private static final List<Lane> LANES = new CopyOnWriteArrayList<>();

    private static final AtomicInteger NUMBER = new AtomicInteger();
    public static final ExecutorService THREADS = Executors.newFixedThreadPool(Math.clamp(Runtime.getRuntime().availableProcessors() / 2, 1, 2), r -> {
        Thread t = new Thread(r, "Zentix effects " + NUMBER.incrementAndGet());
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    private Lanes() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> run(e.getServer(), e::hasTime));
    }

    public static synchronized void add(ResourceLocation id, int order, double share, WorkBudget.Worker worker) {
        if (LANES.stream().anyMatch(l -> l.id.equals(id))) throw new IllegalStateException("lane " + id + " is registered already");
        LANES.add(new Lane(id, order, share, worker));
        LANES.sort(Comparator.comparingInt(Lane::order));
    }

    /** Asked before every unit: a tick that had a millisecond left when we began is late after it. */
    private static boolean left(long start, BooleanSupplier hasTime) {
        return System.nanoTime() - start < (hasTime.getAsBoolean() ? FULL : LATE);
    }

    /** Each lane its share first, at least one unit; then what is left, in order. */
    static void run(MinecraftServer server, BooleanSupplier hasTime) {
        long start = System.nanoTime();
        boolean[] waits = new boolean[LANES.size()];
        for (int i = 0; i < waits.length; i++) {
            Lane lane = LANES.get(i);
            long began = System.nanoTime();
            do waits[i] = lane.worker.unit(server);
            while (waits[i] && System.nanoTime() - began < lane.share * FULL && left(start, hasTime));
        }
        for (int i = 0; i < waits.length; i++)
            while (waits[i] && hasTime.getAsBoolean() && left(start, hasTime)) waits[i] = LANES.get(i).worker.unit(server);
    }
}
