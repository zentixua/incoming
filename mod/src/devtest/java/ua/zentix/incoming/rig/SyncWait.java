package ua.zentix.incoming.rig;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.Util;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.level.TickingTracker;
import net.minecraft.util.SortedArraySet;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.util.Terrain;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The server thread waited for a chunk still being made: who asked and which tickets let it tick. The tickets are read before the wait, for they change
 * inside it. Fed by {@code ServerChunkCacheMixin} and {@code TickingBlockEntityMixin}; the lines begin with {@code SYNC WAIT}.
 */
public final class SyncWait {
    private static final Field LOADING = ObfuscationReflectionHelper.findField(DistanceManager.class, "tickets");
    private static final Field TICKING = ObfuscationReflectionHelper.findField(DistanceManager.class, "tickingTicketsTracker");
    private static final Field TICKING_TICKETS = ObfuscationReflectionHelper.findField(TickingTracker.class, "tickets");
    /** Shorter waits are not told, ms. */
    private static final long TOLD = 50;

    /** The block entity in its tick now, on the server thread. */
    public static @Nullable BlockEntity ticking;

    private SyncWait() {}

    public static void around(ServerLevel level, int x, int z, Runnable wait) {
        BlockEntity who = ticking;
        if (who == null || who.getLevel() != level || Terrain.ready(level, x, z)) {
            java.util.concurrent.ForkJoinPool pool = Util.backgroundExecutor() instanceof java.util.concurrent.ForkJoinPool p ? p : null;
            long queued = pool == null ? 0 : pool.getQueuedTaskCount() + pool.getQueuedSubmissionCount();
            long t = System.nanoTime();
            Busy busy = new Busy();
            try {
                wait.run();
            } finally {
                busy.over = true;
            }
            double ms = (System.nanoTime() - t) / 1e6;
            if (ms > 500) Incoming.LOG.warn("SYNC WAIT's pool meanwhile, share of samples: {}", busy.told());
            if (ms > TOLD) Incoming.LOG.warn("SYNC WAIT {} ms for {} of {}, no block entity, {} tasks before it in the game's pool\n{}", ms, new ChunkPos(x, z), level.dimension().location(), queued, stack());
            return;
        }
        ChunkPos at = new ChunkPos(who.getBlockPos());
        String tickets = tickets(level, at);
        long t = System.nanoTime();
        wait.run();
        double ms = (System.nanoTime() - t) / 1e6;
        if (ms > TOLD) Incoming.LOG.warn("SYNC WAIT {} ms for {}, asked by {} at {} in {}; {}\n{}", ms, new ChunkPos(x, z), BlockEntityType.getKey(who.getType()), who.getBlockPos().toShortString(), at, tickets, stack());
    }

    /** What the game's shared pool did during one wait: every 20 ms the step of each worker (a dev game renames them by their work), from the second tenth of a second on. */
    private static final class Busy {
        private static final java.util.concurrent.ScheduledExecutorService WATCH = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "sync-wait-watch");
            t.setDaemon(true);
            return t;
        });
        volatile boolean over;
        private final java.util.Map<String, Integer> seen = new java.util.TreeMap<>();
        private int samples;

        Busy() {
            WATCH.schedule(this::look, 100, java.util.concurrent.TimeUnit.MILLISECONDS);
        }

        private synchronized void look() {
            if (over) return;
            ThreadGroup all = Thread.currentThread().getThreadGroup();
            while (all.getParent() != null) all = all.getParent();
            Thread[] threads = new Thread[all.activeCount() + 64];
            int n = all.enumerate(threads);
            for (int i = 0; i < n; i++) if (threads[i] instanceof java.util.concurrent.ForkJoinWorkerThread) seen.merge(step(threads[i].getStackTrace()), 1, Integer::sum);
            samples++;
            WATCH.schedule(this::look, 20, java.util.concurrent.TimeUnit.MILLISECONDS);
        }

        private static String step(StackTraceElement[] stack) {
            for (int i = stack.length - 1; i >= 0; i--) {
                StackTraceElement f = stack[i];
                String c = f.getClassName();
                if (c.startsWith("ua.zentix") || c.endsWith("ChunkStatusTasks") || c.endsWith("ThreadedLevelLightEngine") || c.endsWith("ChunkGenerator")) return c.substring(c.lastIndexOf('.') + 1) + "." + f.getMethodName().replaceAll("lambda\\$|\\$\\d+", "");
            }
            return stack.length == 0 ? "gone" : stack[0].getMethodName().equals("park") ? "idle" : stack[0].getClassName() + "." + stack[0].getMethodName();
        }

        synchronized String told() {
            return samples + " samples " + seen;
        }
    }

    /** Tickets that let blocks of a chunk tick: of the ticking tracker, then of the loading one (both must reach level 32). */
    @SuppressWarnings("unchecked")
    private static String tickets(ServerLevel level, ChunkPos at) {
        try {
            DistanceManager distances = level.getChunkSource().chunkMap.getDistanceManager();
            return "ticks by " + reaching((Long2ObjectOpenHashMap<SortedArraySet<Ticket<?>>>) TICKING_TICKETS.get(TICKING.get(distances)), at)
                    + "; loaded by " + reaching((Long2ObjectOpenHashMap<SortedArraySet<Ticket<?>>>) LOADING.get(distances), at);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<String> reaching(Long2ObjectOpenHashMap<SortedArraySet<Ticket<?>>> tickets, ChunkPos at) {
        List<String> out = new ArrayList<>();
        tickets.forEach((pos, set) -> {
            ChunkPos from = new ChunkPos(pos);
            int far = from.getChessboardDistance(at);
            for (Ticket<?> t : set) if (t.getTicketLevel() + far <= 32) out.add(t.getType() + " " + t.getTicketLevel() + " at " + from + " (" + far + " off)");
        });
        return out;
    }

    /** Lets blocks tick round a chunk as a player standing there does, without a player and without loading anything (tests). */
    public static void simulate(ServerLevel level, ChunkPos at, int distance, boolean on) {
        try {
            TickingTracker ticking = (TickingTracker) TICKING.get(level.getChunkSource().chunkMap.getDistanceManager());
            int ticket = ChunkLevel.byStatus(FullChunkStatus.ENTITY_TICKING) - distance;
            if (on) ticking.addTicket(TicketType.PLAYER, at, ticket, at);
            else ticking.removeTicket(TicketType.PLAYER, at, ticket, at);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String stack() {
        return StackWalker.getInstance().walk(s -> s.skip(3).limit(28).map(f -> "    " + f).collect(Collectors.joining("\n")));
    }
}
