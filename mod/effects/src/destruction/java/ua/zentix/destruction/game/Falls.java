package ua.zentix.destruction.game;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.destruction.DestructionMod;

/** All running falls of a server. */
public final class Falls {
    private static final TicketType<ChunkPos> TICKET = TicketType.create("zentix_fall", Comparator.comparingLong(ChunkPos::toLong), 100);

    private final List<Wreck> all = new ArrayList<>();
    private int ids, next;

    /** The running fall the event belongs to, or a new one. */
    public Wreck at(ServerLevel level, BlockPos at, Cause cause) {
        for (Wreck w : all) if (w.takes(level, at, cause)) {
            w.places.add(at.immutable());
            return w;
        }
        Wreck w = new Wreck(++ids, level, at.immutable(), cause);
        all.add(w);
        return w;
    }

    public boolean busy(ServerLevel level, BlockPos at, int within) {
        for (Wreck w : all) if (w.near(level, at, within)) return true;
        return false;
    }

    /** Whether the fall still goes on. */
    public boolean runs(Wreck w) {
        return all.contains(w);
    }

    /** Before the lanes of the tick. */
    public void tick(MinecraftServer server) {
        if (all.isEmpty()) return;
        for (int i = 0; i < all.size(); i++) {
            Wreck w = all.get(i);
            if (w.stays && w.ticks % 40 == 0) hold(w);
            if (w.collect()) continue;
            w.free();
            all.remove(i--);
            DestructionMod.LOG.debug("Fall {} at {}: {} ticks, {} blocks moved, {} pieces at most; server {} ms, worst portion {}; laws {} ms (frame {}, physics {}, longest {}), late {} ticks; {} KB told", w.id, w.centre.toShortString(), w.ticks, w.moved, w.most,
                    w.nsServer / 1_000_000, w.worstServer / 1e6, w.nsLaws / 1_000_000, w.nsFrame / 1_000_000, w.nsPhysics / 1_000_000, w.longest / 1_000_000, w.late, w.bytes / 1024);
        }
        // between two ticks: players who came up have been told how things stand by then
        server.tell(new TickTask(server.getTickCount(), () -> all.forEach(Wreck::order)));
    }

    /**
     * What is in memory round the fall stays there. Nothing is loaded and nothing begins to tick for it: a block that ticks beside a chunk still being
     * made waits for that chunk, and the server with it.
     */
    private static void hold(Wreck w) {
        ChunkPos c = new ChunkPos(w.centre);
        int far = (Wreck.SEEN >> 4) + 1;
        for (int z = c.z - far; z <= c.z + far; z++) for (int x = c.x - far; x <= c.x + far; x++) {
            if (w.level.getChunkSource().getChunkNow(x, z) == null) continue;
            ChunkPos p = new ChunkPos(x, z);
            w.level.getChunkSource().addRegionTicket(TICKET, p, 0, p);
        }
    }

    /** A unit of the lane: a few blocks of one fall, the next time of another. */
    public boolean write() {
        for (int i = 0; i < all.size(); i++) if (all.get(next++ % all.size()).write()) return true;
        return false;
    }

    /** Ends the falls within this many blocks at once, without the rest of their motion. */
    public void finish(ServerLevel level, BlockPos at, int within) {
        for (int i = all.size() - 1; i >= 0; i--) if (all.get(i).near(level, at, within)) all.remove(i).finish();
    }

    /** Ends all falls of a level, or of every level if null. */
    public void finish(@Nullable ServerLevel level) {
        for (int i = all.size() - 1; i >= 0; i--) if (level == null || all.get(i).level == level) all.remove(i).finish();
    }
}
