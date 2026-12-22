package ua.zentix.incoming.client.matter.blocks;

import java.util.Arrays;

/**
 * Bytes of one brick (16³ cells) from the units it covers and their lower neighbours (without Minecraft). Order: x fastest, then
 * y, then z, as a 3D texture takes them; 4 bytes a cell: openness of the −x, −y and −z faces (0 closed to 255 open), share of
 * the cell that is air.
 */
final class BrickCells {
    static final int SIDE = 16, BYTES = SIDE * SIDE * SIDE * 4;
    /** Shared by every brick of open air or solid ground: never written. */
    static final byte[] OPEN = new byte[BYTES], CLOSED = new byte[BYTES];

    static {
        Arrays.fill(OPEN, (byte) 255);
    }

    /** Units by their position from the brick's first one; −1 on one axis is the lower neighbour. */
    @FunctionalInterface
    interface Units {
        GasUnit at(int x, int y, int z);
    }

    private BrickCells() {}

    /** Units a brick of {@code level} spans along an axis. */
    static int units(int level) {
        return level == 5 ? SIDE : 1 << level;
    }

    static byte[] of(int level, Units units) {
        int n = units(level), per = SIDE / n, side = level == 5 ? 32 : 16;
        byte[] out = new byte[BYTES];
        boolean allOpen = true, allClosed = true;
        GasUnit open = GasUnit.open(level), closed = GasUnit.closed(level);
        int[] count = new int[per * per];
        for (int z = 0; z < n; z++)
            for (int y = 0; y < n; y++)
                for (int x = 0; x < n; x++) {
                    GasUnit u = units.at(x, y, z);
                    allOpen &= u == open;
                    allClosed &= u == closed;
                    if (u == closed) continue;
                    int at = ((z * per) * SIDE + y * per) * SIDE + x * per;
                    for (int cz = 0; cz < per; cz++)
                        for (int cy = 0; cy < per; cy++) {
                            int to = (at + (cz * SIDE + cy) * SIDE) * 4;
                            if (u.cells() == null) Arrays.fill(out, to, to + per * 4, (byte) 255);
                            else System.arraycopy(u.cells(), (cz * per + cy) * per * 4, out, to, per * 4);
                        }
                    for (int axis = 0; axis < 3; axis++) {
                        GasUnit low = units.at(axis == 0 ? x - 1 : x, axis == 1 ? y - 1 : y, axis == 2 ? z - 1 : z);
                        short[] a = low.border()[axis * 2 + 1], b = u.border()[axis * 2];
                        boolean free = a == GasUnit.free(side) && b == a, none = a == GasUnit.none(side) || b == GasUnit.none(side);
                        allOpen &= free;
                        if (!free && !none) count(a, b, side, level, count, per);
                        for (int row = 0; row < per; row++)
                            for (int col = 0; col < per; col++) {
                                int c = switch (axis) {
                                    case 0 -> (col * SIDE + row) * SIDE;
                                    case 1 -> row * SIDE * SIDE + col;
                                    default -> row * SIDE + col;
                                };
                                out[(at + c) * 4 + axis] = free ? (byte) 255 : none ? 0
                                        : CellPyramid.share(count[row * per + col], 16L << 2 * level);
                            }
                    }
                }
        return allOpen ? OPEN : allClosed ? CLOSED : out;
    }

    private static void count(short[] a, short[] b, int side, int level, int[] count, int per) {
        Arrays.fill(count, 0);
        for (int row = 0; row < side; row++)
            for (int col = 0; col < side; col++) {
                int v = a[row * side + col] & b[row * side + col] & 0xFFFF;
                if (v != 0) count[(row >> level) * per + (col >> level)] += Integer.bitCount(v);
            }
    }
}
