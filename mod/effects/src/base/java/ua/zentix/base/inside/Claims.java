package ua.zentix.base.inside;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import ua.zentix.base.api.Cause;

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

    public Claims(ServerLevel level, Cause cause) {
        this.level = level;
        this.cause = cause;
    }

    /** Leaves what may be changed, in the same order. A place whose chunk is not ready is refused unasked: a handler that reads it would load it. */
    public void filter(List<BlockPos> at) {
        at.removeIf(p -> !level.isInWorldBounds(p) || refused.contains(ChunkPos.asLong(p)) || level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null);
        if (at.isEmpty()) return;
        List<BlockPos> kept = new ArrayList<>(at.size());
        for (int from = 0; from < at.size(); from += BATCH) kept.addAll(ask(at.subList(from, Math.min(at.size(), from + BATCH))));
        at.clear();
        at.addAll(kept);
        // a later batch may have closed a chunk an earlier one had passed
        if (!refused.isEmpty()) at.removeIf(p -> refused.contains(ChunkPos.asLong(p)));
    }

    private List<BlockPos> ask(List<BlockPos> at) {
        BlockPos first = at.getFirst();
        // listeners read the world round the centre: the middle of a ready chunk, never its edge
        var question = new ClaimQuestion(level, cause, new Vec3((first.getX() & ~15) + 8.5, first.getY() + .5, (first.getZ() & ~15) + 8.5));
        List<BlockPos> list = question.getToBlow();
        list.addAll(at);
        EventHooks.onExplosionDetonate(level, question, new ArrayList<>(), 0);
        if (list.equals(at)) return at;
        Set<BlockPos> left = new HashSet<>(list);
        List<BlockPos> kept = new ArrayList<>(left.size());
        for (BlockPos p : at) if (left.contains(p)) kept.add(p); else refused.add(ChunkPos.asLong(p));
        return kept;
    }
}
