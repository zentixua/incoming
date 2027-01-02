package ua.zentix.blast.run;

import java.util.Collection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import ua.zentix.base.api.Cause;
import ua.zentix.destruction.api.Support;
import ua.zentix.world.WorldLaws;

/** What goes without a burst is told to the engine, which says what comes down. Neither knows the other: here they meet, as {@link Falling} for what flies. */
final class Holding implements Support {
    @Override
    public boolean in(ServerLevel level) {
        return Bursts.on && WorldLaws.there(level);
    }

    @Override
    public void took(ServerLevel level, Collection<BlockPos> at, Cause cause) {
        WorldLaws.took(level, at, cause);
    }

    @Override
    public void weakened(ServerLevel level, BlockPos at, float left, Cause cause) {
        WorldLaws.weakened(level, at, left, cause);
    }
}
