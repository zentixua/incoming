package ua.zentix.incoming.client.matter.blocks;

import java.util.Arrays;

/**
 * Blocks of one 16³ section as taken on the game thread, turned into shape numbers on the worker. {@link #OPEN} and
 * {@link #CLOSED} are recognised by identity and need no work.
 */
@FunctionalInterface
interface SectionBlocks {
    SectionBlocks OPEN = (table, out) -> Arrays.fill(out, ShapeTable.OPEN), CLOSED = (table, out) -> Arrays.fill(out, ShapeTable.CLOSED);

    /** Fills {@code out} (index y·256 + z·16 + x) with numbers of {@code table}. */
    void shapes(ShapeTable table, short[] out);

    /** Solid below {@code height} (1 to 15), air above: its units are computed once. */
    record Flat(int height) implements SectionBlocks {
        private static final Flat[] OF = new Flat[16];

        static {
            for (int h = 1; h < 16; h++) OF[h] = new Flat(h);
        }

        @Override
        public void shapes(ShapeTable table, short[] out) {
            Arrays.fill(out, 0, height * 256, ShapeTable.CLOSED);
            Arrays.fill(out, height * 256, 4096, ShapeTable.OPEN);
        }
    }

    /** Section with its bottom at {@code bottom} of a column known only by its ground: solid below {@code ground} (4 × 4 heights, z·4 + x). */
    static SectionBlocks ground(int bottom, int[] ground) {
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int g : ground) {
            low = Math.min(low, g);
            high = Math.max(high, g);
        }
        if (high <= bottom) return OPEN;
        if (low >= bottom + 16) return CLOSED;
        if (low == high) return Flat.OF[low - bottom];
        return (table, out) -> {
            for (int i = 0; i < 4096; i++) {
                int y = i >> 8, z = i >> 4 & 15, x = i & 15;
                out[i] = bottom + y < ground[(z >> 2) << 2 | x >> 2] ? ShapeTable.CLOSED : ShapeTable.OPEN;
            }
        };
    }
}
