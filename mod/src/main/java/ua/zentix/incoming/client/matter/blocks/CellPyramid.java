package ua.zentix.incoming.client.matter.blocks;

/**
 * From blocks to cells of any level (without Minecraft, covered by unit tests).
 * <p>
 * Openness of a face is the share of block lines from the centre plane of one cell to the centre plane of the other along
 * which gas can pass. That share alone leaks: where the side wall of a closed box runs through a coarse cell, lines outside
 * the wall stay open into a cell whose centre is inside the box. So each cell keeps one connected body of air, its largest,
 * and a line counts only while it runs in the kept bodies. Every open face is then a real way for gas between blocks, so no
 * chain of open faces crosses anything shut, at any level.
 * <p>
 * Built bottom up: a block is the cell of level 0 ({@link GasShape}); a cell of the next level joins its eight children where
 * the faces between them are open and keeps the joined body with the most air. The half line of the parent is the whole line of
 * the child on that side (both its halves). Air a child gave up stays lost above it: streets and rooms along a wall get up to
 * a quarter of a cell narrower than an exact fill gives ({@code CellPyramidTest} compares). One thread, buffers reused.
 */
final class CellPyramid {
    static final int LEVELS = 6;
    /** Child i of a cell: x = i & 1, y = i >> 1 & 1, z = i >> 2. Pairs joined through the face across each axis. */
    private static final int[] BIT = {1, 2, 4};

    /** Free half lines per direction: layer of cells along the axis × 256 lines of blocks across it. */
    private final short[][] half = new short[6][16 * 256], next = new short[6][16 * 256];
    /** Open lines (sixteenths of a block) of each cell's lower face per axis, inside the section. */
    private final int[][] open = new int[3][4096];
    private long[] air = new long[4096], body = new long[4096], nextAir = new long[512], nextBody = new long[512];
    private final boolean[] kept = new boolean[4096];

    /** Cells of {@code level} (0 to 4) over a section; {@code blocks} are {@link ShapeTable} numbers, index y·256 + z·16 + x. */
    GasUnit section(short[] blocks, ShapeTable table, int level) {
        short first = blocks[0];
        if (first == ShapeTable.OPEN || first == ShapeTable.CLOSED) {
            boolean same = true;
            for (int i = 1; i < 4096 && same; i++) same = blocks[i] == first;
            if (same) return first == ShapeTable.OPEN ? GasUnit.open(level) : GasUnit.closed(level);
        }
        blocks(blocks, table);
        for (int l = 0; ; l++) {
            faces(half, 16 >> l, l);
            if (l == level) return unit(level);
            join(l);
        }
    }

    private void blocks(short[] blocks, ShapeTable table) {
        short[] lines = table.lines();
        short[] mx = half[0], px = half[1], my = half[2], py = half[3], mz = half[4], pz = half[5];
        for (int y = 0, i = 0; y < 16; y++)
            for (int z = 0; z < 16; z++)
                for (int x = 0; x < 16; x++, i++) {
                    short id = blocks[i];
                    int s = (id & 0xFFFF) * 6, ax = x << 8 | y << 4 | z, ay = y << 8 | z << 4 | x, az = z << 8 | y << 4 | x;
                    mx[ax] = lines[s];
                    px[ax] = lines[s + 1];
                    my[ay] = lines[s + 2];
                    py[ay] = lines[s + 3];
                    mz[az] = lines[s + 4];
                    pz[az] = lines[s + 5];
                    int c = z << 8 | y << 4 | x;
                    air[c] = table.air(id);
                    body[c] = table.body(id);
                }
    }

    /** Counts {@link #open} for the faces between the cells of the section ({@code n} a side, 2^{@code l} blocks each). */
    private void faces(short[][] h, int n, int l) {
        int bits = 4 - l;
        for (int axis = 0; axis < 3; axis++) {
            int[] out = open[axis];
            java.util.Arrays.fill(out, 0, n * n * n, 0);
            short[] low = h[axis * 2 + 1], high = h[axis * 2];
            for (int c = 1; c < n; c++) {
                int a = (c - 1) << 8, b = c << 8;
                for (int row = 0; row < 16; row++) {
                    for (int col = 0; col < 16; col++) {
                        int k = row << 4 | col, v = low[a | k] & high[b | k] & 0xFFFF;
                        if (v != 0) out[cell(axis, c, row >> l, col >> l, bits)] += Integer.bitCount(v);
                    }
                }
            }
        }
    }

    /** Cell index (z, y, x) of the cell in layer {@code c} along {@code axis}, at (row, col) across it. */
    static int cell(int axis, int c, int row, int col, int bits) {
        return switch (axis) {
            case 0 -> (col << bits | row) << bits | c;
            case 1 -> (row << bits | c) << bits | col;
            default -> (c << bits | row) << bits | col;
        };
    }

    /** Level {@code l} to {@code l + 1}: joins each eight children, keeps the largest body, extends the half lines. */
    private void join(int l) {
        int n = 16 >> l, bits = 4 - l, m = n >> 1, up = bits - 1;
        int[] child = new int[8];
        boolean[] across = new boolean[24];
        for (int z = 0; z < m; z++)
            for (int y = 0; y < m; y++)
                for (int x = 0; x < m; x++) {
                    long sum = 0;
                    for (int i = 0; i < 8; i++) {
                        child[i] = ((z << 1 | i >> 2) << bits | (y << 1 | i >> 1 & 1)) << bits | (x << 1 | i & 1);
                        sum += air[child[i]];
                    }
                    for (int axis = 0; axis < 3; axis++)
                        for (int i = 0; i < 8; i++) across[axis * 8 + i] = (i & BIT[axis]) != 0 && open[axis][child[i]] > 0;
                    int keep = keep(across, child, body);
                    long most = 0;
                    for (int i = 0; i < 8; i++) {
                        kept[child[i]] = (keep >> i & 1) != 0;
                        if (kept[child[i]]) most += body[child[i]];
                    }
                    int p = (z << up | y) << up | x;
                    nextAir[p] = sum;
                    nextBody[p] = most;
                }
        for (int axis = 0; axis < 3; axis++) {
            short[] low = half[axis * 2], high = half[axis * 2 + 1];
            for (int side = 0; side < 2; side++) {
                short[] out = next[axis * 2 + side];
                for (int p = 0; p < m; p++) {
                    int c = p << 1 | side;
                    for (int row = 0; row < 16; row++)
                        for (int col = 0; col < 16; col++) {
                            int k = row << 4 | col;
                            out[p << 8 | k] = kept[cell(axis, c, row >> l, col >> l, bits)] ? (short) (low[c << 8 | k] & high[c << 8 | k]) : 0;
                        }
                }
            }
        }
        for (int d = 0; d < 6; d++) System.arraycopy(next[d], 0, half[d], 0, m << 8);
        System.arraycopy(nextAir, 0, air, 0, m * m * m);
        System.arraycopy(nextBody, 0, body, 0, m * m * m);
    }

    /**
     * Children (bits) of the joined body with the most air, the first of equal ones; {@code across[axis · 8 + i]}: child i is
     * joined to its lower neighbour along the axis; {@code body[child[i]]} its volume.
     */
    private static int keep(boolean[] across, int[] child, long[] body) {
        int seen = 0, best = 0;
        long most = 0;
        for (int start = 0; start < 8; start++) {
            if ((seen >> start & 1) != 0 || body[child[start]] == 0) continue;
            int joined = 1 << start, before;
            do {
                before = joined;
                for (int axis = 0; axis < 3; axis++)
                    for (int i = 0; i < 8; i++)
                        if (across[axis * 8 + i]) {
                            int pair = 1 << i | 1 << (i ^ BIT[axis]);
                            if ((joined & pair) != 0) joined |= pair;
                        }
            } while (joined != before);
            seen |= joined;
            long volume = 0;
            for (int i = 0; i < 8; i++) if ((joined >> i & 1) != 0) volume += body[child[i]];
            if (volume > most) {
                most = volume;
                best = joined;
            }
        }
        return best;
    }

    private GasUnit unit(int level) {
        int n = 16 >> level, cells = n * n * n, lines = 16 << 2 * level;
        long volume = (long) GasShape.VOLUME << 3 * level;
        byte[] out = new byte[cells * 4];
        long airSum = 0, bodySum = 0;
        for (int c = 0; c < cells; c++) {
            for (int axis = 0; axis < 3; axis++) out[c * 4 + axis] = share(open[axis][c], lines);
            out[c * 4 + 3] = share(air[c], volume);
            airSum += air[c];
            bodySum += body[c];
        }
        short[][] border = new short[6][];
        for (int d = 0; d < 6; d++) {
            int from = (d & 1) == 0 ? 0 : (n - 1) << 8;
            border[d] = GasUnit.shared(java.util.Arrays.copyOfRange(half[d], from, from + 256), 16);
        }
        return new GasUnit(n, out, false, border, airSum, bodySum);
    }

    /** {@code part} of {@code whole} as a byte: 0 only for none, 255 only for all, so a crack never closes nor a wall fades. */
    static byte share(long part, long whole) {
        if (part <= 0) return 0;
        if (part >= whole) return (byte) 255;
        return (byte) Math.max(1, Math.min(254, (part * 255 + whole / 2) / whole));
    }

    /** One 32³ cell of level 5 from its eight sections at level 4, child order x, y, z as {@link #BIT}. */
    static GasUnit join(GasUnit[] eight) {
        boolean allOpen = true, allClosed = true;
        for (GasUnit u : eight) {
            allOpen &= u == GasUnit.open(4);
            allClosed &= u == GasUnit.closed(4);
        }
        if (allOpen) return GasUnit.open(5);
        if (allClosed) return GasUnit.closed(5);
        int[] child = {0, 1, 2, 3, 4, 5, 6, 7};
        long[] body = new long[8];
        boolean[] across = new boolean[24];
        long air = 0, most = 0;
        for (int i = 0; i < 8; i++) {
            body[i] = eight[i].body();
            air += eight[i].air();
            for (int axis = 0; axis < 3; axis++)
                across[axis * 8 + i] = (i & BIT[axis]) != 0 && meets(eight[i ^ BIT[axis]].border()[axis * 2 + 1], eight[i].border()[axis * 2]);
        }
        int keep = keep(across, child, body);
        for (int i = 0; i < 8; i++) if ((keep >> i & 1) != 0) most += body[i];
        // rows and columns across each axis as in GasShape: (y, z), (z, x), (y, x)
        int[] rowBit = {2, 4, 2}, colBit = {4, 1, 1};
        short[][] border = new short[6][];
        for (int d = 0; d < 6; d++) {
            int axis = d >> 1;
            short[] out = new short[1024];
            for (int i = 0; i < 8; i++) {
                if ((keep >> i & 1) == 0 || ((i & BIT[axis]) != 0) != ((d & 1) != 0)) continue;
                short[] low = eight[i].border()[axis * 2], high = eight[i].border()[axis * 2 + 1];
                int row0 = (i & rowBit[axis]) != 0 ? 16 : 0, col0 = (i & colBit[axis]) != 0 ? 16 : 0;
                for (int row = 0; row < 16; row++)
                    for (int col = 0; col < 16; col++) out[(row0 + row) << 5 | col0 + col] = (short) (low[row << 4 | col] & high[row << 4 | col]);
            }
            border[d] = GasUnit.shared(out, 32);
        }
        return new GasUnit(1, new byte[]{0, 0, 0, share(air, (long) GasShape.VOLUME << 15)}, false, border, air, most);
    }

    private static boolean meets(short[] a, short[] b) {
        for (int i = 0; i < a.length; i++) if ((a[i] & b[i]) != 0) return true;
        return false;
    }
}
