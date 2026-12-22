package ua.zentix.incoming.client.matter.blocks;

/**
 * From blocks to cells of any size (without Minecraft, covered by unit tests).
 * <p>
 * A cell keeps one connected body of air, its largest; its air share is that body's. Openness between cells of one block is the
 * share of block lines from centre plane to centre plane that gas can pass within the kept bodies ({@link GasShape}). Above that
 * a face is the mean of the finer faces under it, a finer face counting only when the finer cells on both its sides belong to the
 * kept bodies. A plain mean would leak: a wall that runs inside a coarse cell touches none of its faces. With the bodies every
 * open face is a real way for gas between blocks, so no chain of open faces crosses anything shut, at any size.
 * <p>
 * Built bottom up: a cell joins its children where the faces between them are open and keeps the joined body with the most air.
 * Air a child gave up stays lost above it. The lowest bit of a cell's air share tells whether its own coarse cell keeps it ({@link #air}). One thread, buffers reused.
 */
final class CellPyramid {
    /** Child i of a cell: x = i & 1, y = i >> 1 & 1, z = i >> 2. Pairs joined through the face across each axis. */
    private static final int[] BIT = {1, 2, 4};

    /** Free half lines per direction: layer of cells along the axis × 256 lines of blocks across it. */
    private final short[][] half = new short[6][16 * 256], next = new short[6][16 * 256];
    /** Open lines (sixteenths of a block) of each cell's lower face per axis, inside the section. */
    private final int[][] open = new int[3][4096];
    private final long[] body = new long[4096], nextBody = new long[512];
    private final byte[] through = new byte[4096 * 3];
    private final boolean[] kept = new boolean[4096];

    /** Cells of kind {@code unit} over a section; {@code blocks} are {@link ShapeTable} numbers, index y·256 + z·16 + x. */
    GasUnit section(short[] blocks, ShapeTable table, int unit) {
        short first = blocks[0];
        if (first == ShapeTable.OPEN || first == ShapeTable.CLOSED) {
            boolean same = true;
            for (int i = 1; i < 4096 && same; i++) same = blocks[i] == first;
            if (same) return first == ShapeTable.OPEN ? GasUnit.OPEN : GasUnit.CLOSED;
        }
        blocks(blocks, table);
        for (int l = 0; ; l++) {
            faces(half, 16 >> l, l);
            if (l == unit) return unit(l);
            if (l == 3) return flat();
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
                    body[c] = table.body(id);
                    for (int a = 0; a < 3; a++) through[c * 3 + a] = share(Integer.bitCount(lines[s + a * 2] & lines[s + a * 2 + 1] & 0xFFFF), 16);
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

    /** Joins each eight cells of level {@code l}: {@link #kept} the children of the body kept, {@link #nextBody} its volume. */
    private void keep(int l) {
        int n = 16 >> l, bits = 4 - l, m = n >> 1, up = bits - 1;
        int[] child = new int[8];
        boolean[] across = new boolean[24];
        for (int z = 0; z < m; z++)
            for (int y = 0; y < m; y++)
                for (int x = 0; x < m; x++) {
                    for (int i = 0; i < 8; i++) child[i] = ((z << 1 | i >> 2) << bits | (y << 1 | i >> 1 & 1)) << bits | (x << 1 | i & 1);
                    for (int axis = 0; axis < 3; axis++)
                        for (int i = 0; i < 8; i++) across[axis * 8 + i] = (i & BIT[axis]) != 0 && open[axis][child[i]] > 0;
                    int keep = keep(across, child, body);
                    long most = 0;
                    for (int i = 0; i < 8; i++) {
                        kept[child[i]] = (keep >> i & 1) != 0;
                        if (kept[child[i]]) most += body[child[i]];
                    }
                    int p = (z << up | y) << up | x;
                    nextBody[p] = most;
                }
    }

    /** Level {@code l} to {@code l + 1}: keeps the largest body of each eight children and the lines of its children at each side. */
    private void join(int l) {
        keep(l);
        int n = 16 >> l, bits = 4 - l, m = n >> 1;
        for (int axis = 0; axis < 3; axis++) {
            for (int side = 0; side < 2; side++) {
                short[] in = half[axis * 2 + side], out = next[axis * 2 + side];
                for (int p = 0; p < m; p++) {
                    int c = p << 1 | side;
                    for (int row = 0; row < 16; row++)
                        for (int col = 0; col < 16; col++) {
                            int k = row << 4 | col;
                            out[p << 8 | k] = kept[cell(axis, c, row >> l, col >> l, bits)] ? in[c << 8 | k] : 0;
                        }
                }
            }
        }
        for (int d = 0; d < 6; d++) System.arraycopy(next[d], 0, half[d], 0, m << 8);
        System.arraycopy(nextBody, 0, body, 0, m * m * m);
    }

    /**
     * Children (bits) of the joined body with the most air, the first of equal ones; {@code across[axis · 8 + i]}: child i is
     * joined to its lower neighbour along the axis; {@code body[child[i]]} its volume.
     */
    static int keep(boolean[] across, int[] child, long[] body) {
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

    private GasUnit unit(int l) {
        int n = 16 >> l, cells = n * n * n, lines = 16 << 2 * l;
        long volume = (long) GasShape.VOLUME << 3 * l;
        byte[] out = new byte[cells * 4];
        if (l < 3) keep(l);
        else keepFlat();
        for (int c = 0; c < cells; c++) {
            for (int axis = 0; axis < 3; axis++) out[c * 4 + axis] = share(open[axis][c], lines);
            out[c * 4 + 3] = air(share(body[c], volume), kept[c]);
        }
        return new GasUnit(out, l == 0 ? through.clone() : null, false, border(n));
    }

    private short[][] border(int n) {
        short[][] border = new short[6][];
        for (int d = 0; d < 6; d++) {
            int from = (d & 1) == 0 ? 0 : (n - 1) << 8;
            border[d] = GasUnit.shared(java.util.Arrays.copyOfRange(half[d], from, from + 256));
        }
        return border;
    }

    /** As {@link #keep}, for the two cells of 16 × 8 × 16 made of the eight of 8 blocks, one over the other. */
    private void keepFlat() {
        int[] child = {0, 1, 2, 3, 4, 5, 6, 7};
        for (int y = 0; y < 2; y++) {
            long[] layer = new long[8];
            boolean[] across = new boolean[24];
            for (int i = 0; i < 8; i++) {
                if ((i >> 1 & 1) != y) continue;
                layer[i] = body[i];
                across[i] = (i & 1) != 0 && open[0][i] > 0;
                across[16 + i] = (i & 4) != 0 && open[2][i] > 0;
            }
            int keep = keep(across, child, layer);
            long most = 0;
            for (int i = 0; i < 8; i++) if ((i >> 1 & 1) == y) {
                kept[i] = (keep >> i & 1) != 0;
                if (kept[i]) most += layer[i];
            }
            nextBody[y] = most;
        }
    }

    private GasUnit flat() {
        keepFlat();
        byte[] out = new byte[8];
        for (int y = 0; y < 2; y++) out[y * 4 + 3] = air(share(nextBody[y], 2048L * GasShape.VOLUME), true);
        for (int d = 0; d < 6; d++)
            for (int c = 0; c < 2; c++)
                for (int k = 0; k < 256; k++) if (!kept[cell(d >> 1, c, k >> 7, k >> 3 & 1, 1)]) half[d][c << 8 | k] = 0;
        int between = 0;
        for (int k = 0; k < 256; k++) between += Integer.bitCount(half[3][k] & half[2][256 | k] & 0xFFFF);
        out[4 + 1] = share(between, 4096);
        return new GasUnit(out, null, false, border(2));
    }

    /**
     * An air share with its lowest bit telling whether the cell is of the body its coarse cell keeps: odd if so, even for a room
     * apart from it, whose cells take nothing from the coarse one.
     */
    static byte air(byte share, boolean kept) {
        int v = share & 0xFF;
        return v == 0 ? 0 : kept ? (byte) (v == 254 ? 253 : v | 1) : (byte) Math.max(2, v & ~1);
    }

    /** {@code part} of {@code whole} as a byte: 0 only for none, 255 only for all, so a crack never closes nor a wall fades. */
    static byte share(long part, long whole) {
        if (part <= 0) return 0;
        if (part >= whole) return (byte) 255;
        return (byte) Math.max(1, Math.min(254, (part * 255 + whole / 2) / whole));
    }
}
