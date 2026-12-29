package ua.zentix.destruction.law;

/**
 * The ways up and down one column of cells, for whatever looks for a place to lie. {@link Stuff#UNKNOWN} is solid at every height, so nothing climbs through it and nothing
 * lies in it: what is known ends there. Both ways have an end whatever the cells answer. Above the top of the world is air: a climb ends there, and the world refuses the block.
 */
public final class Column {
    /** No free cell is known above. */
    public static final int NOWHERE = Integer.MIN_VALUE;
    /** Blocks: no world of the game is taller, and rubble comes down no farther in one go. */
    private static final int TALLEST = 4096, DEEPEST = 384;

    private Column() {}

    /** Whether something is in a cell, by the asker's own count. */
    @FunctionalInterface
    public interface Full {
        boolean at(int x, int y, int z);
    }

    /** The first free cell from {@code y} up, or {@link #NOWHERE}. */
    public static int up(Cells cells, Full full, int x, int y, int z) {
        for (int k = 0; k < TALLEST; k++, y++) {
            if (cells.at(x, y, z) == Stuff.UNKNOWN) return NOWHERE;
            if (!full.at(x, y, z)) return y;
        }
        return NOWHERE;
    }

    /** The lowest free cell from {@code y} down. */
    public static int down(Full full, int x, int y, int z) {
        for (int k = 0; k < DEEPEST && !full.at(x, y - 1, z); k++) y--;
        return y;
    }
}
