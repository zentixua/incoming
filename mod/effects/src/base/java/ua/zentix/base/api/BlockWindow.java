package ua.zentix.base.api;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import ua.zentix.base.inside.Shots;

/**
 * Blocks as every law sees them: a shot of the world, what is left of one, a planned city. Never a level, so a law runs on any thread and
 * loads no chunk.
 */
public interface BlockWindow {
    /** Air where the window cannot see: ask {@link #known}, or take {@link #facts}. */
    BlockState at(int x, int y, int z);

    /** False outside the window and where no chunk was in memory. */
    boolean known(int x, int y, int z);

    /** The whole section round a place is air for sure, as far as the window goes: a reader need not look into it. False is no answer. */
    default boolean empty(int x, int y, int z) {
        return false;
    }

    default BlockFacts facts(int x, int y, int z) {
        return known(x, y, z) ? BlockFacts.of(at(x, y, z)) : BlockFacts.UNKNOWN;
    }

    /**
     * What stands in {@code box} now. Main thread of the level's side; the shot itself is read on any thread. Takes whole sections and shares them
     * with everyone who asks in the same tick, so a generous box costs little:
     * what {@link BlockWriter} changes is seen at once, what the game or another mod changes after the first asker of the tick, from the next tick on.
     */
    static Shot shot(Level level, BoundingBox box) {
        return Shots.take(level, box);
    }

    /** A shot was found out of date in its own tick: the next one asked for is taken anew. */
    static void stale(Level level) {
        Shots.forget(level);
    }

    /** The same place after these blocks ({@link BlockPos#asLong}) are gone. The set is read, not copied. */
    static BlockWindow without(BlockWindow from, LongSet gone) {
        return new BlockWindow() {
            @Override
            public BlockState at(int x, int y, int z) {
                return gone.contains(BlockPos.asLong(x, y, z)) ? Blocks.AIR.defaultBlockState() : from.at(x, y, z);
            }

            @Override
            public boolean known(int x, int y, int z) {
                return from.known(x, y, z);
            }

            @Override
            public boolean empty(int x, int y, int z) {
                return from.empty(x, y, z);
            }
        };
    }

    /** A window that remembers how the world stood. */
    interface Shot extends BlockWindow {
        BoundingBox box();

        /** Whether the block still is as in the shot: ask before acting on an old answer. Main thread; false where the chunk has gone. */
        boolean current(Level level, int x, int y, int z);
    }
}
