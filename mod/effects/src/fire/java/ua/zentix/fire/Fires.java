package ua.zentix.fire;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Heat;
import ua.zentix.fire.inside.Field;

/**
 * Fires of a world: what anyone may do to them and ask of them. Nothing here burns by itself: a caller hands heat over, usually from
 * {@link ua.zentix.base.api.Consequences#heat}. What burns through is told to the consequences of the cause that lit it. Server thread.
 */
public final class Fires {
    private Fires() {}

    /** Lights a block, if it burns and the cause may burn. */
    public static void light(ServerLevel level, BlockPos at, Cause cause) {
        Field.of(level).light(at, cause);
    }

    /**
     * A flame that is no fire of ours touches a block for so long: what it takes to light it is the block's to say, some seconds for boards.
     *
     * @return whether it burns now
     */
    public static boolean warm(ServerLevel level, BlockPos at, double seconds, Cause cause) {
        Field.of(level).warm(at, seconds, cause);
        return burns(level, at);
    }

    /** Heat of an event: a flash warms what sees it, burning things light what they land on. Give it before the blocks it falls on are removed. */
    public static void heat(ServerLevel level, Heat heat, Cause cause) {
        Field.of(level).heat(heat, cause);
    }

    /** Water over what stands within {@code radius} m, 0..1 of what soaks a block; three quarters put it out. */
    public static void douse(ServerLevel level, BlockPos at, double radius, double water) {
        Field.of(level).douse(at, radius, water);
    }

    /** A block left with a piece or came to rest: as {@link ua.zentix.base.api.Consequences#moved}. */
    public static void moved(ServerLevel level, BlockPos from, @Nullable BlockPos to, int piece, Cause cause) {
        Field.of(level).moved(from, to, piece, cause);
    }

    /** Whether a flame has something left to burn there: not in a block that has burnt out or is protected. True also where the chunk is not ready. */
    public static boolean fuel(ServerLevel level, BlockPos at) {
        return Field.of(level).fuel(at);
    }

    /** Whether the block burns now. */
    public static boolean burns(ServerLevel level, BlockPos at) {
        return Field.of(level).burns(at);
    }

    /** Heat of the smoke at a place in a closed room, 1 a flame's; 0: the air is good. */
    public static double smoke(ServerLevel level, BlockPos at) {
        return Field.of(level).smoke(at);
    }
}
