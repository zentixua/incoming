package ua.zentix.incoming.client.matter.blocks;

import java.util.Arrays;

/**
 * Cells of one kind ({@link GasLevels#UNITS}) over a chunk section, immutable. Holds the finished bytes of its cells except the
 * faces on its own lower border (they need the neighbour, {@link BrickCells}), and the free lines on all six borders.
 *
 * @param cells   4 bytes a cell, x fastest, then y, then z: openness of the −x, −y, −z faces and the share of the cell that is
 *                its kept air; null when the unit is uniform ({@link #uniformAir})
 * @param through for cells of one block: what passes from side to side of the block along x, y, z, 3 bytes a cell; else null
 * @param border  free lines per direction (−x, +x, −y, +y, −z, +z) in the half blocks at the unit's face, 16 bits a block, rows as
 *                in {@link GasShape}; {@link #FREE} and {@link #NONE} are shared
 */
record GasUnit(byte[] cells, byte[] through, boolean uniformAir, short[][] border) {
    static final short[] FREE = new short[256], NONE = new short[256];
    static final GasUnit OPEN, CLOSED;

    static {
        Arrays.fill(FREE, (short) 0xFFFF);
        OPEN = new GasUnit(null, null, true, new short[][]{FREE, FREE, FREE, FREE, FREE, FREE});
        CLOSED = new GasUnit(null, null, false, new short[][]{NONE, NONE, NONE, NONE, NONE, NONE});
    }

    /** Byte {@code what} (0 to 2 a face inside the unit, 3 the air) of a cell. */
    int at(int cell, int what) {
        return cells == null ? uniformAir ? 255 : 0 : cells[cell * 4 + what] & 0xFF;
    }

    int through(int cell, int axis) {
        return through == null ? uniformAir ? 255 : 0 : through[cell * 3 + axis] & 0xFF;
    }

    /** The array itself, or the shared one when all its lines are free or none is. */
    static short[] shared(short[] lines) {
        short first = lines[0];
        if (first != 0 && first != (short) 0xFFFF) return lines;
        for (short v : lines) if (v != first) return lines;
        return first == 0 ? NONE : FREE;
    }

    /** Heap bytes this unit holds of its own (shared arrays and uniform units: none), for the memory readout. */
    int bytes() {
        if (cells == null) return 0;
        int n = 160 + cells.length + (through == null ? 0 : through.length);
        for (short[] b : border) if (b != FREE && b != NONE) n += 16 + 2 * b.length;
        return n;
    }
}
