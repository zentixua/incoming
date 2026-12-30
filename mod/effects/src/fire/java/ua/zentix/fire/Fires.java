package ua.zentix.fire;

import java.util.function.LongConsumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Heat;
import ua.zentix.fire.inside.Field;
import ua.zentix.fire.inside.PutOut;
import ua.zentix.fire.inside.Seen;

/**
 * Fires of a world: what anyone may do to them and ask of them. Nothing here burns by itself: a caller hands heat over, usually from
 * {@link ua.zentix.base.api.Consequences#heat}. What burns through is told to the consequences of the cause that lit it. Server thread.
 */
public final class Fires {
    private Fires() {}

    /** Lights a block, if it burns and the cause may burn. Where the chunks round it are not in memory it waits for them, saved with its own. */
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

    /**
     * Wind of a wave went through a chunk, and its blocks may have been {@link #wrote written} past the world: fire on blocks that are others now is forgotten, and what
     * {@code stays} denies is blown out; the char stays.
     */
    public static void gust(ServerLevel level, LevelChunk chunk, Predicate<BlockPos> stays) {
        Field.of(level).gust(chunk, stays);
    }

    /** Blocks of a chunk were written past the world, whole sections at once: what a fire has read of it holds no more. Everyone who writes so tells it. */
    public static void wrote(ServerLevel level, LevelChunk chunk) {
        Field.wrote(level, chunk);
    }

    /** Whether fire has touched blocks of the chunk: some may have burnt away. */
    public static boolean touched(LevelChunk chunk) {
        return Field.touched(chunk);
    }

    /** Whether a fire can take the block out of the world: it burns through or bursts. */
    public static boolean consumes(BlockState block) {
        return Field.consumes(block);
    }

    /** Client: every place it sees burn, by {@link BlockPos#asLong}. Main thread. */
    public static void seen(Level level, LongConsumer to) {
        Seen.flames(level, (at, flames) -> to.accept(at));
    }

    /** Water over what stands within {@code radius} m, 0..1 of what soaks a block; three quarters put it out. */
    public static void douse(ServerLevel level, BlockPos at, double radius, double water) {
        Field.of(level).douse(at, radius, water);
    }

    /**
     * Gives the server the command {@code /clearfire}. The library has no command until a mod asks for it here, in its constructor; however many ask, there is one.
     */
    public static void command() {
        PutOut.FIRES.command();
    }

    /**
     * Every fire of every world goes out within some ticks: what burns by these laws, fuel, what falls burning, the game's own fire but on what burns for ever,
     * and what is saved in chunks not in memory. What has burnt stays burnt; smoke in the air stays ({@link ua.zentix.base.api.CleanAir}).
     */
    public static void out(MinecraftServer server) {
        PutOut.all(server, null, t -> {});
    }

    /** Whether the game's own fire there is about to be put out: it lights nothing more. */
    public static boolean goes(ServerLevel level, BlockPos fire) {
        return PutOut.goes(level, fire);
    }

    /** Whether all fires were put out at that game time or later: an event of before then lights nothing more. Both sides. */
    public static boolean outSince(Level level, long time) {
        return PutOut.FIRES.since(level, time);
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

    /** Heat of the smoke at a point in a closed room, 1 a flame's; 0: the air is good, as under the layer that hangs from the ceiling. */
    public static double smoke(ServerLevel level, Vec3 at) {
        return Field.of(level).smoke(at);
    }
}
