package ua.zentix.incoming.client;

import java.util.Arrays;

/** When the first house breaks, and the last, in each of Voxy's sections over one square of 32 by 32 chunks, by its five levels: two chunks wide, then four, up to the whole square. */
final class FirstFalls {
    private final double[][] at = new double[5][], until = new double[5][];
    private double last = Double.NEGATIVE_INFINITY;

    FirstFalls() {
        for (int level = 0; level < 5; level++) {
            Arrays.fill(at[level] = new double[256 >> 2 * level], Double.POSITIVE_INFINITY);
            Arrays.fill(until[level] = new double[256 >> 2 * level], Double.POSITIVE_INFINITY);
        }
    }

    private static int cell(int level, int chunkX, int chunkZ) {
        return (chunkX & 31) >> level + 1 << 4 - level | (chunkZ & 31) >> level + 1;
    }

    void add(int chunkX, int chunkZ, double breaks) {
        last = Math.max(last, breaks);
        for (int level = 0; level < 5; level++) {
            int cell = cell(level, chunkX, chunkZ);
            until[level][cell] = at[level][cell] == Double.POSITIVE_INFINITY ? breaks : Math.max(until[level][cell], breaks);
            at[level][cell] = Math.min(at[level][cell], breaks);
        }
    }

    /** In the section of this level over the chunk; infinite: nothing breaks there. */
    double first(int level, int chunkX, int chunkZ) {
        return at[level][cell(level, chunkX, chunkZ)];
    }

    /** The last in it; infinite too where nothing breaks. */
    double last(int level, int chunkX, int chunkZ) {
        return until[level][cell(level, chunkX, chunkZ)];
    }

    double last() {
        return last;
    }
}
