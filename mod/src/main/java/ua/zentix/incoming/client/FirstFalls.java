package ua.zentix.incoming.client;

import java.util.Arrays;

/** When the first house breaks in each of Voxy's sections over one square of 32 by 32 chunks, by its five levels: two chunks wide, then four, up to the whole square. */
final class FirstFalls {
    private final double[][] at = new double[5][];
    private double last = Double.NEGATIVE_INFINITY;

    FirstFalls() {
        for (int level = 0; level < 5; level++) Arrays.fill(at[level] = new double[256 >> 2 * level], Double.POSITIVE_INFINITY);
    }

    private static int cell(int level, int chunkX, int chunkZ) {
        return (chunkX & 31) >> level + 1 << 4 - level | (chunkZ & 31) >> level + 1;
    }

    void add(int chunkX, int chunkZ, double breaks) {
        last = Math.max(last, breaks);
        for (int level = 0; level < 5; level++) {
            int cell = cell(level, chunkX, chunkZ);
            at[level][cell] = Math.min(at[level][cell], breaks);
        }
    }

    /** In the section of this level over the chunk; infinite: nothing breaks there. */
    double first(int level, int chunkX, int chunkZ) {
        return at[level][cell(level, chunkX, chunkZ)];
    }

    double last() {
        return last;
    }
}
