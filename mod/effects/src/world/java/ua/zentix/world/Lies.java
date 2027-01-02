package ua.zentix.world;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

/** The engine where the game saves and reads what lies about in a chunk, apart from its blocks and in a time of its own. */
public interface Lies {
    /** Whether a chunk with nothing in it has to be written all the same: what fell there and is gone would come back after a cut. Server thread. */
    boolean concerns(ChunkPos at);

    /** This copy is made and will be written. Server thread. */
    void saving(ChunkPos at, CompoundTag things);

    /** An empty copy is written as the game writes it, without a mark. Server thread. */
    void unmarked(ChunkPos at);

    /** This copy was read, null: there is none. Any thread. */
    void read(ChunkPos at, @Nullable CompoundTag things);

    /** What the game's own object is given to hold it, for no event is there. */
    interface Holder {
        void zentix$lies(@Nullable Lies by);

        /** Whether the game knows that nothing lies there and does not read its save when it comes back. Server thread. */
        boolean zentix$unread(long chunk);
    }
}
