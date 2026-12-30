package ua.zentix.destruction.law;

/** Blocks as the laws see them: a window on the world or on a snapshot. Never null: {@link Stuff#AIR} for nothing, {@link Stuff#UNKNOWN} where the window cannot see. */
@FunctionalInterface
public interface Cells {
    Stuff at(int x, int y, int z);

    /** Share of what it can bend before it is lost that the block has bent already, 0..1: a cracked wall ({@link Break#strain}). */
    default double strain(int x, int y, int z) {
        return 0;
    }

    /** Ground torn off the ground round it: it stands on what is under it and holds on to nothing beside it. Its stuff is {@link Stuff#kept}. */
    default boolean loosened(int x, int y, int z) {
        return false;
    }

    /** It stood there when the fall began and does not any more: a second look measures by it, but has room for as many standing blocks as the first. */
    default boolean gone(int x, int y, int z) {
        return false;
    }
}
