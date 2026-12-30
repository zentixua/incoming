package ua.zentix.incoming.rig;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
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
 * inside it. Fed by {@code ServerChunkCacheMixin} and {@code TickingBlockEntityMixin}; tools/soak.py finds the lines by {@code SYNC WAIT}.
 */
public final class SyncWait {
    private static final Field LOADING = ObfuscationReflectionHelper.findField(DistanceManager.class, "tickets");
    private static final Field TICKING = ObfuscationReflectionHelper.findField(DistanceManager.class, "tickingTicketsTracker");
    private static final Field TICKING_TICKETS = ObfuscationReflectionHelper.findField(TickingTracker.class, "tickets");
    /** Shorter waits are not told, ms. */
    private static final long TOLD = 50;

    /** A block entity in its tick made the server wait. */
    public record Wait(ServerLevel level, ChunkPos ticking, ChunkPos asked, String tickets, double ms) {}

    /** The block entity in its tick now, on the server thread. */
    public static @Nullable BlockEntity ticking;
    private static final List<Wait> WAITS = new ArrayList<>();

    private SyncWait() {}

    /** Waits of block entities since the last call (tests). */
    public static List<Wait> take() {
        List<Wait> all = List.copyOf(WAITS);
        WAITS.clear();
        return all;
    }

    public static void around(ServerLevel level, int x, int z, Runnable wait) {
        BlockEntity who = ticking;
        if (who == null || who.getLevel() != level || Terrain.ready(level, x, z)) {
            long t = System.nanoTime();
            wait.run();
            double ms = (System.nanoTime() - t) / 1e6;
            if (ms > TOLD) Incoming.LOG.warn("SYNC WAIT {} ms for {}, no block entity\n{}", ms, new ChunkPos(x, z), stack());
            return;
        }
        ChunkPos at = new ChunkPos(who.getBlockPos());
        String tickets = tickets(level, at);
        long t = System.nanoTime();
        wait.run();
        double ms = (System.nanoTime() - t) / 1e6;
        WAITS.add(new Wait(level, at, new ChunkPos(x, z), tickets, ms));
        if (ms > TOLD) Incoming.LOG.warn("SYNC WAIT {} ms for {}, asked by {} at {} in {}; {}\n{}", ms, new ChunkPos(x, z), BlockEntityType.getKey(who.getType()), who.getBlockPos().toShortString(), at, tickets, stack());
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
