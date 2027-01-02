package ua.zentix.base.inside;

import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.ClaimAsk;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Craft;

/** What claim protection answers one event, and what it has refused it. */
public final class Claims {
    /**
     * Places a question. Open Parties and Claims removes protected ones through the list's iterator, each removal shifting the rest: a fully protected
     * list of n costs n²/2 moves, 1024 keeps it under a millisecond.
     */
    private static final int BATCH = 1024;

    private final ServerLevel level;
    private final Cause cause;
    /** Chunks where any place was refused: claims go by chunk, and an event that comes back later in the same place is not asked again. */
    private final LongOpenHashSet refused = new LongOpenHashSet();

    /** Places allowed in this tick: a writer looks before it changes, and nobody claims land between the two. The next tick asks anew. */
    private final LongOpenHashSet allowed = new LongOpenHashSet();
    private int tick = -1;

    /** Stands for what exploded, which is gone by the time a wall falls or a fire spreads; never in the world. Some claim mods let through what has no source. */
    private @Nullable Entity by;

    public Claims(ServerLevel level, Cause cause) {
        this.level = level;
        this.cause = cause;
    }

    /** Leaves what may be changed, in the same order. A place whose chunk is not ready is refused unasked: a handler that reads it would load it. */
    public void filter(List<BlockPos> at) {
        filter(at, true);
    }

    /** @param again whether the same places may be asked about once more in this tick, so that the answer is worth keeping */
    public void filter(List<BlockPos> at, boolean again) {
        LongOpenHashSet closed = Refusals.of(level, cause.event());
        // the blocks of a craft lie in a far corner of the world and answer to its own physics
        var open = new Long2BooleanOpenHashMap();
        at.removeIf(p -> !level.isInWorldBounds(p) || !open.computeIfAbsent(ChunkPos.asLong(p), (long c) -> !refused.contains(c) && !closed.contains(c) && ready(p) && !Craft.inPlotGrid(level, new ChunkPos(c))));
        if (at.isEmpty()) return;
        int now = level.getServer().getTickCount();
        if (now != tick) allowed.clear();
        tick = now;
        List<BlockPos> ask = at;
        if (!allowed.isEmpty()) {
            ask = new ArrayList<>();
            for (BlockPos p : at) if (!allowed.contains(p.asLong())) ask.add(p);
        }
        boolean all = true;
        for (int from = 0; from < ask.size(); from += BATCH) all &= ask(ask.subList(from, Math.min(ask.size(), from + BATCH)), again);
        // nobody has anything against it, in most places
        if (all) return;
        // where one place was refused its whole chunk is, and a later batch may have closed a chunk an earlier one had passed
        at.removeIf(p -> refused.contains(ChunkPos.asLong(p)));
    }

    /** Closes the chunk to every writer of the event. */
    public void close(BlockPos at) {
        Refusals.add(level, cause.event(), ChunkPos.asLong(at));
    }

    public boolean closed(BlockPos at) {
        return Refusals.of(level, cause.event()).contains(ChunkPos.asLong(at));
    }

    /** The chunk and the eight round it: a block that goes tells its neighbours, wire carries it on, and a read of a chunk that is not ready would load it. */
    public boolean ready(BlockPos at) {
        return ready(level, at);
    }

    public static boolean ready(ServerLevel level, BlockPos at) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
            if (level.getChunkSource().getChunkNow((at.getX() >> 4) + x, (at.getZ() >> 4) + z) == null) return false;
        return true;
    }

    /** Writes the answer down: what is allowed for this tick, a chunk that refused for good. @return whether nothing was refused */
    private boolean ask(List<BlockPos> at, boolean again) {
        var question = question(at.getFirst());
        List<BlockPos> list = question.getToBlow();
        list.addAll(at);
        ((ClaimAsk) question).ask(level, new ArrayList<>());
        boolean all = list.size() == at.size();
        if (all && !again) return true;
        Set<BlockPos> left = all ? null : new HashSet<>(list);
        for (BlockPos p : at) if (all || left.contains(p)) allowed.add(p.asLong()); else refused.add(ChunkPos.asLong(p));
        return all;
    }

    /** Takes out bodies that may not be hurt. */
    public void spare(List<? extends Entity> bodies) {
        if (bodies.isEmpty()) return;
        List<Entity> list = new ArrayList<>(bodies);
        ((ClaimAsk) question(bodies.getFirst().blockPosition())).ask(level, list);
        if (list.size() == bodies.size()) return;
        Set<Entity> left = new HashSet<>(list);
        bodies.removeIf(b -> !left.contains(b));
    }

    /** Listeners read the world round the centre and may act there (Create Diesel Generators burns fuel within 2 blocks): the middle of a ready chunk, in air. */
    private Explosion question(BlockPos near) {
        Vec3 at = new Vec3((near.getX() & ~15) + 8.5, level.getMaxBuildHeight() - 2.5, (near.getZ() & ~15) + 8.5);
        if (by == null && cause.by() != null) by = cause.by().create(level);
        if (by != null) by.moveTo(at);
        Explosion own = Consequences.of(cause).question(level, at, by, cause);
        return own instanceof ClaimAsk ? own : new ClaimQuestion(level, cause, by, at);
    }
}
