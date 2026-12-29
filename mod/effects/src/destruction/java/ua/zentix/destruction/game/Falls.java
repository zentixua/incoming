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
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.destruction.DestructionMod;

/** All running falls of a server. */
public final class Falls {
    private static final TicketType<ChunkPos> TICKET = TicketType.create("zentix_fall", Comparator.comparingLong(ChunkPos::toLong), 100);

    private final List<Wreck> all = new ArrayList<>();
    private int ids, next;
    /** This run of the server. */
    final long run = java.util.UUID.randomUUID().getMostSignificantBits();

    private record Left(ServerLevel level, LevelChunk chunk) {}

    /** Chunks read with blocks that an earlier run left in the air. */
    private final List<Left> left = new ArrayList<>();

    /** A chunk has been read. */
    public void read(ServerLevel level, LevelChunk c) {
        if (Aloft.waits(c, run)) left.add(new Left(level, c));
    }

    public void forget(ServerLevel level) {
        left.removeIf(l -> l.level == level);
    }

    /** One chunk a tick, once those round it are there. */
    private void lay() {
        for (int i = 0; i < left.size(); i++) {
            Left l = left.get(i);
            ChunkPos p = l.chunk.getPos();
            // it left again, and is read again another time
            if (l.level.getChunkSource().getChunkNow(p.x, p.z) != l.chunk) {
                left.remove(i--);
                continue;
            }
            if (!BlockWriter.of(l.level, Cause.of(Base.id("fall"), null, null, WorldRules.ALL)).ready(p.getMiddleBlockPosition(0))) continue;
            left.remove(i);
            DestructionMod.LOG.info("Destruction: {} blocks that were falling when the server went down lie down at {}", Aloft.lay(l.level, l.chunk), p);
            return;
        }
    }

    /** For tests: {@link Wreck#early} of the fall there. */
    public int early(ServerLevel level, BlockPos at) {
        for (Wreck w : all) if (w.near(level, at, 1)) return w.early();
        return 0;
    }

    /** For tests: as if the server had crashed now and the world were read again: falls there are forgotten. Returns blocks that were in the air. */
    public int crash(ServerLevel level, BlockPos at) {
        int n = 0;
        for (int i = all.size() - 1; i >= 0; i--) {
            if (!all.get(i).near(level, at, Wreck.REACH)) continue;
            Wreck w = all.remove(i);
            w.crash();
            ChunkPos c = new ChunkPos(w.centre);
            for (int z = c.z - 6; z <= c.z + 6; z++) for (int x = c.x - 6; x <= c.x + 6; x++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                n += Aloft.again(level, chunk);
                read(level, chunk);
            }
        }
        return n;
    }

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
        if (!left.isEmpty()) lay();
        if (all.isEmpty()) return;
        for (int i = 0; i < all.size(); i++) {
            Wreck w = all.get(i);
            if (w.stays && w.ticks % 40 == 0) hold(w);
            if (w.collect()) {
                if (w.rested()) for (Wreck beside : all) if (beside.meets(w)) beside.again();
                if (!w.endless()) continue;
                DestructionMod.LOG.warn("Destruction: the fall at {} does not end by itself and is laid down as it is; it waits for: {}", w.centre.toShortString(), w.waits());
                all.remove(i--);
                w.finish();
                continue;
            }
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
