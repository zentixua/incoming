package ua.zentix.destruction.game;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.destruction.Destruction;

/** All running falls of a server. */
public final class Falls {
    /** An open event: the caller knocks blocks out as its front passes and closes it when the front has passed; then support is looked at. */
    public interface Event {
        /** Knocks the block out with a speed, m/s; {@code crushed}: only bits are left of it. */
        void remove(BlockPos at, Vec3 speed, boolean crushed);

        void close();
    }

    /** The server thread's time for writing blocks of all falls in a tick, ns. */
    private static final long WRITES = 4_000_000;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("zentix_fall", Comparator.comparingLong(ChunkPos::toLong), 100);

    private final List<Wreck> all = new ArrayList<>();
    private final ExecutorService laws = Executors.newFixedThreadPool(Math.max(1, Math.min(2, Runtime.getRuntime().availableProcessors() / 2)), r -> {
        Thread t = new Thread(r, "Zentix falls");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    private int ids;

    public Event open(ServerLevel level, BlockPos at, @Nullable Entity by) {
        Wreck w = at(level, at, by);
        w.open();
        return new Event() {
            private boolean closed;

            @Override
            public void remove(BlockPos p, Vec3 v, boolean crushed) {
                if (closed) throw new IllegalStateException("the event is closed");
                w.remove(p.getX(), p.getY(), p.getZ(), (float) v.x, (float) v.y, (float) v.z, crushed);
            }

            @Override
            public void close() {
                if (!closed) w.close();
                closed = true;
            }
        };
    }

    /** Heat or water took strength from the block: {@code share} is left of the whole block's, 0: it is gone. */
    public void weakened(ServerLevel level, BlockPos at, float share, @Nullable Entity by) {
        at(level, at, by).weakened(at.getX(), at.getY(), at.getZ(), share);
    }

    /** Is something falling within this many blocks. */
    public boolean busy(ServerLevel level, BlockPos at, int within) {
        for (Wreck w : all) if (w.level == level && w.centre.closerThan(at, within)) return true;
        return false;
    }

    private Wreck at(ServerLevel level, BlockPos at, @Nullable Entity by) {
        for (Wreck w : all) if (w.level == level && w.holds(at)) return w;
        Wreck w = new Wreck(++ids, level, at.immutable(), by);
        all.add(w);
        return w;
    }

    public void tick() {
        if (all.isEmpty()) return;
        long until = System.nanoTime() + WRITES;
        // the first one writes first; another tick begins with another
        for (int i = 0; i < all.size(); i++) {
            Wreck w = all.get(i);
            if (w.ticks % 40 == 0) w.level.getChunkSource().addRegionTicket(TICKET, new ChunkPos(w.centre), (Wreck.REACH >> 4) + 1, new ChunkPos(w.centre));
            if (w.tick(laws, until)) continue;
            w.free();
            all.remove(i--);
            Destruction.LOG.info("Fall {} at {}: {} ticks, {} blocks moved, {} pieces at most; server {} ms, worst tick {}; laws {} ms, late {} ticks; {} KB told", w.id, w.centre.toShortString(), w.ticks, w.moved, w.most,
                    w.nsServer / 1_000_000, w.worstServer / 1e6, w.nsLaws / 1_000_000, w.late, w.bytes / 1024);
        }
        if (all.size() > 1) all.add(all.remove(0));
    }

    public void forget(java.util.UUID player) {
        for (Wreck w : all) w.forget(player);
    }

    /** Ends the falls within this many blocks at once, without the rest of their motion. */
    public void stopNear(ServerLevel level, BlockPos at, int within) {
        for (int i = all.size() - 1; i >= 0; i--) if (all.get(i).level == level && all.get(i).centre.closerThan(at, within)) all.remove(i).finish();
    }

    /** Ends all falls of a level, or of every level if null. */
    public void finish(@Nullable ServerLevel level) {
        for (int i = all.size() - 1; i >= 0; i--) if (level == null || all.get(i).level == level) all.remove(i).finish();
        if (level == null) laws.shutdown();
    }
}
