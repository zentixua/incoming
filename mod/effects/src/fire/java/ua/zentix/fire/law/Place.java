package ua.zentix.fire.law;

import org.jetbrains.annotations.Nullable;

/** The blocks round a fire. */
@FunctionalInterface
public interface Place {
    /** Null: not known now (its chunk is not ready). The fire waits at such a place and goes on when it is. */
    @Nullable Stuff at(int x, int y, int z);

    /** One number for a place, as {@code BlockPos.asLong}. */
    static long key(int x, int y, int z) {
        return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFFL;
    }
}
