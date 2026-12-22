package ua.zentix.incoming.client.matter.blocks;

import java.util.Arrays;

/**
 * Cells of one level over a cube of blocks, immutable: a chunk section (16³ blocks, levels 0 to 4) or, for level 5, one 32³ cell.
 * Holds the finished bytes of its cells except the faces on its own lower border (they need the neighbour,
 * {@link BrickCells}), and the free lines on all six borders.
 *
 * @param cells  4 bytes a cell in brick order (x fastest, then y, then z): openness of the −x, −y, −z faces and the air share;
 *               null when the unit is uniform ({@link #uniformAir})
 * @param border free lines per direction (−x, +x, −y, +y, −z, +z) from the centre plane of the border cells to the unit's
 *               face, 16 bits a block, rows as in {@link GasShape}; {@link #free} and {@link #none} arrays are shared
 * @param air    air volume and the volume of the kept body, {@link GasShape#VOLUME} a block
 */
record GasUnit(int perSide, byte[] cells, boolean uniformAir, short[][] border, long air, long body) {
    private static final short[][] FREE = {new short[256], new short[1024]}, NONE = {new short[256], new short[1024]};
    private static final GasUnit[] OPEN = new GasUnit[6], CLOSED = new GasUnit[6];

    static {
        for (short[] a : FREE) Arrays.fill(a, (short) 0xFFFF);
        for (int level = 0; level < 6; level++) {
            int side = level == 5 ? 32 : 16;
            long volume = (long) side * side * side * GasShape.VOLUME;
            short[] free = free(side), none = none(side);
            OPEN[level] = new GasUnit(side >> level, null, true, new short[][]{free, free, free, free, free, free}, volume, volume);
            CLOSED[level] = new GasUnit(side >> level, null, false, new short[][]{none, none, none, none, none, none}, 0, 0);
        }
    }

    static GasUnit open(int level) {
        return OPEN[level];
    }

    static GasUnit closed(int level) {
        return CLOSED[level];
    }

    static short[] free(int side) {
        return FREE[side >> 5];
    }

    static short[] none(int side) {
        return NONE[side >> 5];
    }

    /** The array itself, or the shared one when all its lines are free or none is. */
    static short[] shared(short[] lines, int side) {
        short first = lines[0];
        if (first != 0 && first != (short) 0xFFFF) return lines;
        for (short v : lines) if (v != first) return lines;
        return first == 0 ? none(side) : free(side);
    }

    /** Heap bytes this unit holds of its own (shared arrays and uniform units: none), for the memory readout. */
    int bytes() {
        if (cells == null) return 0;
        int n = 160 + cells.length;
        for (short[] b : border) if (b != free(b.length == 256 ? 16 : 32) && b != none(b.length == 256 ? 16 : 32)) n += 16 + 2 * b.length;
        return n;
    }
}
