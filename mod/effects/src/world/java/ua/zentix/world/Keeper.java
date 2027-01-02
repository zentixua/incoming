package ua.zentix.world;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

/** The engine at the two places where the game's chunks go to the disk and come from it. Both are called on the game's own threads beside the server's, never in a tick. */
public interface Keeper {
    /** This copy is about to be written to its region: all that was logged until it was made has to be on the disk when this returns. */
    void writing(ChunkPos at, CompoundTag chunk);

    /** It is in its region now. */
    void written(ChunkPos at, CompoundTag chunk);

    /**
     * This copy was read and is of the game's present version: what comes back is where the world stood when it was cut off. The copy itself may still wait to be written and is not changed.
     */
    CompoundTag read(CompoundTag chunk);

    /** What the game's own objects are given to hold a keeper, for no event is there. */
    interface Holder {
        void zentix$keep(@Nullable Keeper by);
    }
}
