package ua.zentix.world;

import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * Which save of a chunk a copy of it is. One that concerns the engine is marked with a number of its own, never given twice; the game drops the mark when it saves the chunk without us, so a copy
 * without it, or with one nobody knows, is land somebody else has changed. All others go by the world's time the game writes.
 */
public final class Stamp {
    private static final String KEY = "zentix_effects:saved";
    /** Starts from the clock, in microseconds: a run that was cut off cannot have given later ones. Thread-safe, and says nothing about a world. */
    private static final AtomicLong LAST = new AtomicLong();

    private Stamp() {}

    /** Above nought for a mark of ours, below for the world's time, nought where the game writes none: what lies about in a chunk. */
    public static long of(CompoundTag chunk) {
        return chunk.contains(KEY, Tag.TAG_LONG) ? chunk.getLong(KEY) : chunk.contains("LastUpdate", Tag.TAG_LONG) ? -1 - chunk.getLong("LastUpdate") : 0;
    }

    /** The same save as another copy. */
    static void as(CompoundTag chunk, long stamp) {
        if (stamp > 0) chunk.putLong(KEY, stamp);
    }

    static long mark(CompoundTag chunk) {
        long now = Util.getEpochMillis() * 1000, stamp = LAST.updateAndGet(l -> Math.max(l + 1, now));
        chunk.putLong(KEY, stamp);
        return stamp;
    }
}
