package ua.zentix.fire.law;

import org.jetbrains.annotations.Nullable;

/** The blocks round a fire. */
@FunctionalInterface
public interface Place {
    /** Null: not known now (its chunk is not ready). The fire waits at such a place and goes on when it is. */
    @Nullable Stuff at(int x, int y, int z);

    /** Whether {@link #at} answers here now: a whole column does or does not. */
    default boolean ready(int x, int z) {
        return at(x, 0, z) != null;
    }

    /** Nothing stands over this height here, as far as is known without looking. */
    default int top(int x, int z) {
        return Integer.MAX_VALUE;
    }

    /** Whether rain that falls would reach the open air here: not in a desert. */
    default boolean rains(int x, int y, int z) {
        return true;
    }

    /** How damp what grows here is; {@code common}: the fire's own answer. */
    default double damp(int x, int y, int z, double common) {
        return common;
    }

    /** What was read of the cube of 16 round a place is let go of for its age: from now on the world is asked again. */
    default void anew(int x, int y, int z) {}

    /** One number for a place, as {@code BlockPos.asLong}. */
    static long key(int x, int y, int z) {
        return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFFL;
    }

    static int x(long key) {
        return (int) (key >> 38);
    }

    static int y(long key) {
        return (int) (key << 52 >> 52);
    }

    static int z(long key) {
        return (int) (key << 26 >> 38);
    }
}
