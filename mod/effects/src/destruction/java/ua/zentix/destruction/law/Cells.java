package ua.zentix.destruction.law;

/** Blocks as the laws see them: a window on the world or on a snapshot. Never null: {@link Stuff#AIR} for nothing, {@link Stuff#UNKNOWN} where the window cannot see. */
@FunctionalInterface
public interface Cells {
    Stuff at(int x, int y, int z);
}
