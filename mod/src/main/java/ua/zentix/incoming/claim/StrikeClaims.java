package ua.zentix.incoming.claim;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.incoming.api.ClaimQuery;

import java.util.List;
import java.util.function.Function;

/**
 * One conventional strike's questions to claim protection from Incoming's own writers (fragments, fires its flash lights), held by its blast area. The
 * charge and what follows from it ask through the libraries ({@code warhead.StrikeWiring}) in the same name. A chunk that refused the strike there, or
 * that a listener took a block of from the charge's own list, is closed here too ({@link BlockWriter#closed}).
 */
public final class StrikeClaims implements BlockGate {
    private final Function<ServerLevel, ClaimQuery> query;
    @Nullable
    private ClaimQuery made;
    @Nullable
    private Cause cause;

    /** @param query the strike's query, built when first needed (its explosion's source is known by then) */
    public StrikeClaims(Function<ServerLevel, ClaimQuery> query) {
        this.query = query;
    }

    /** The event the libraries' writers know the strike by. */
    public void of(Cause cause) {
        this.cause = cause;
    }

    /** Remove from {@code positions} what the strike may not change; one event per {@link Claims#BATCH} positions. */
    @Override
    public void filter(ServerLevel level, List<BlockPos> positions) {
        if (cause != null) positions.removeIf(BlockWriter.of(level, cause)::closed);
        if (positions.isEmpty()) return;
        if (made == null) made = query.apply(level);
        long[] at = new long[positions.size()];
        for (int i = 0; i < at.length; i++) at[i] = positions.get(i).asLong();
        LongOpenHashSet refused = new LongOpenHashSet();
        if (Claims.offer(level, made, at, 0, at.length, refused::add, false) > 0) positions.removeIf(p -> refused.contains(p.asLong()));
    }
}
