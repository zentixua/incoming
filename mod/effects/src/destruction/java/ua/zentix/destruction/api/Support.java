package ua.zentix.destruction.api;

import java.util.Collection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;

/** Who says what comes down when blocks have gone or weakened, in the worlds he is in; elsewhere the law of support here does. He takes it out of the world himself and has it flown by {@link Destruction#fly}. Server thread. */
public interface Support {
    boolean in(ServerLevel level);

    /** These went in this tick, or go before it is over: what they bore is judged in the name of the cause. */
    void took(ServerLevel level, Collection<BlockPos> at, Cause cause);

    /** That block has this share of its strength left; 0: it goes before the tick is over. */
    void weakened(ServerLevel level, BlockPos at, float left, Cause cause);

    /** In that world; null: nobody but the law here. */
    static @Nullable Support of(ServerLevel level) {
        Support s = Destruction.support;
        return s != null && s.in(level) ? s : null;
    }
}
