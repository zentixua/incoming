package ua.zentix.matter.blocks;

import java.util.Arrays;

/**
 * Bytes of one brick, 16³ cells with an apron of one (18³), from the units it covers (without Minecraft). Order: x fastest, then
 * y, then z, as a 3D texture takes them; 4 bytes a cell: openness of the −x, −y and −z faces (0 closed to 255 open), share of the
 * cell that is its kept air, odd where the next coarser cell keeps that air too ({@link CellPyramid#air}; not told between the
 * flat levels: their cells are larger than rooms).
 */
final class BrickCells {
    static final int SIDE = 18, BYTES = SIDE * SIDE * SIDE * 4;
    /** Shared by every brick of open air or solid ground: never written. */
    static final byte[] OPEN = new byte[BYTES], CLOSED = new byte[BYTES];

    static {
        Arrays.fill(OPEN, (byte) 255);
    }

    /** Units by chunk section. */
    @FunctionalInterface
    interface Units {
        GasUnit at(int x, int y, int z);
    }

    /**
     * Scratch of whoever computes bricks, kept from brick to brick: the two coarsest levels work in some 4 MB, and that made anew for each brick that was most of the garbage while there was smoke in a town.
     * One thread at a time.
     */
    static final class Room {
        private final byte[] out = new byte[BYTES];
        private final int[][] count = new int[3][256];
        /** The flat units of a box, and what they are joined into, once or twice. */
        private final Grid[] grids = {new Grid(), new Grid(), new Grid()};
        private boolean[] kept = {};
    }

    private BrickCells() {}

    static byte[] of(int level, int bx, int by, int bz, Units units, Room room) {
        boolean open = true, closed = true;
        for (int z = GasLevels.first(level, false, bz); z <= GasLevels.last(level, false, bz) && (open || closed); z++)
            for (int y = GasLevels.first(level, true, by); y <= GasLevels.last(level, true, by); y++)
                for (int x = GasLevels.first(level, false, bx); x <= GasLevels.last(level, false, bx); x++) {
                    GasUnit u = units.at(x, y, z);
                    open &= u == GasUnit.OPEN;
                    closed &= u == GasUnit.CLOSED;
                }
        if (open) return OPEN;
        if (closed) return CLOSED;
        byte[] out = room.out;
        Arrays.fill(out, (byte) 0);
        if (level == 0) halves(bx * 16 - 1, by * 16 - 1, bz * 16 - 1, units, out);
        else if (level <= GasLevels.UNITS) cells(level - 1, bx * 16 - 1, by * 16 - 1, bz * 16 - 1, units, out, room.count);
        else joined(level, bx, by, bz, units, out, room);
        return Arrays.equals(out, OPEN) ? OPEN : Arrays.equals(out, CLOSED) ? CLOSED : out.clone();
    }

    /** Cells of the units' own size from cell (x0, y0, z0). */
    private static void cells(int unit, int x0, int y0, int z0, Units units, byte[] out, int[][] count) {
        int n = 16 / GasLevels.across(unit), m = 16 / GasLevels.up(unit);
        for (int sz = Math.floorDiv(z0, n); sz <= Math.floorDiv(z0 + SIDE - 1, n); sz++)
            for (int sy = Math.floorDiv(y0, m); sy <= Math.floorDiv(y0 + SIDE - 1, m); sy++)
                for (int sx = Math.floorDiv(x0, n); sx <= Math.floorDiv(x0 + SIDE - 1, n); sx++) {
                    GasUnit u = units.at(sx, sy, sz);
                    if (u == GasUnit.CLOSED) continue;
                    border(units.at(sx - 1, sy, sz), u, 0, unit, count[0]);
                    border(units.at(sx, sy - 1, sz), u, 1, unit, count[1]);
                    border(units.at(sx, sy, sz - 1), u, 2, unit, count[2]);
                    for (int z = Math.max(z0, sz * n); z < Math.min(z0 + SIDE, sz * n + n); z++)
                        for (int y = Math.max(y0, sy * m); y < Math.min(y0 + SIDE, sy * m + m); y++)
                            for (int x = Math.max(x0, sx * n); x < Math.min(x0 + SIDE, sx * n + n); x++) {
                                int lx = x - sx * n, ly = y - sy * m, lz = z - sz * n, c = (lz * m + ly) * n + lx;
                                int to = (((z - z0) * SIDE + y - y0) * SIDE + x - x0) * 4;
                                out[to] = (byte) (lx > 0 ? u.at(c, 0) : count[0][ly * n + lz]);
                                out[to + 1] = (byte) (ly > 0 ? u.at(c, 1) : count[1][lz * n + lx]);
                                out[to + 2] = (byte) (lz > 0 ? u.at(c, 2) : count[2][ly * n + lx]);
                                out[to + 3] = (byte) u.at(c, 3);
                            }
                }
    }

    /** Openness (0 to 255) of the faces between two units across {@code axis}, by rows as in {@link GasShape} and columns of cells. */
    private static void border(GasUnit low, GasUnit high, int axis, int unit, int[] count) {
        int w = GasLevels.across(unit), h = axis == 1 ? w : GasLevels.up(unit), cols = 16 / w, n = 16 / h * cols;
        Arrays.fill(count, 0, n, 0);
        short[] a = low.border()[axis * 2 + 1], b = high.border()[axis * 2];
        if (a == GasUnit.NONE || b == GasUnit.NONE) return;
        if (a == GasUnit.FREE && b == a) {
            Arrays.fill(count, 0, n, 255);
            return;
        }
        for (int k = 0; k < 256; k++) count[(k >> 4) / h * cols + (k & 15) / w] += Integer.bitCount(a[k] & b[k] & 0xFFFF);
        for (int i = 0; i < n; i++) count[i] = CellPyramid.share(count[i], 16L * w * h) & 0xFF;
    }

    /**
     * Cells of half a block from half block (x0, y0, z0): each has its block's air; its face on the block's side is the block's,
     * the one in the block's middle is what passes from side to side.
     */
    private static void halves(int x0, int y0, int z0, Units units, byte[] out) {
        int bx0 = x0 >> 1, by0 = y0 >> 1, bz0 = z0 >> 1, n = SIDE / 2 + 1;
        int[] low = new int[3];
        for (int bz = bz0; bz < bz0 + n; bz++)
            for (int by = by0; by < by0 + n; by++)
                for (int bx = bx0; bx < bx0 + n; bx++) {
                    int sx = bx >> 4, sy = by >> 4, sz = bz >> 4, lx = bx & 15, ly = by & 15, lz = bz & 15, c = (lz << 4 | ly) << 4 | lx;
                    GasUnit u = units.at(sx, sy, sz);
                    if (u == GasUnit.CLOSED) continue;
                    low[0] = lx > 0 ? u.at(c, 0) : meet(units.at(sx - 1, sy, sz), u, 0, ly << 4 | lz);
                    low[1] = ly > 0 ? u.at(c, 1) : meet(units.at(sx, sy - 1, sz), u, 1, lz << 4 | lx);
                    low[2] = lz > 0 ? u.at(c, 2) : meet(units.at(sx, sy, sz - 1), u, 2, ly << 4 | lx);
                    for (int i = 0; i < 8; i++) {
                        int x = bx * 2 + (i & 1) - x0, y = by * 2 + (i >> 1 & 1) - y0, z = bz * 2 + (i >> 2) - z0;
                        if (Math.min(x, Math.min(y, z)) < 0 || Math.max(x, Math.max(y, z)) >= SIDE) continue;
                        int to = ((z * SIDE + y) * SIDE + x) * 4;
                        for (int a = 0; a < 3; a++) out[to + a] = (byte) ((i >> a & 1) == 0 ? low[a] : u.through(c, a));
                        out[to + 3] = CellPyramid.air((byte) u.at(c, 3), true);    // both halves are in their block's body
                    }
                }
    }

    private static int meet(GasUnit low, GasUnit high, int axis, int line) {
        return CellPyramid.share(Integer.bitCount(low.border()[axis * 2 + 1][line] & high.border()[axis * 2][line] & 0xFFFF), 16) & 0xFF;
    }

    /** A box of cells: openness of the low faces and kept air, shares of 1. */
    private static final class Grid {
        int nx, ny, nz;
        /** As long as the largest box so far. */
        final float[][] face = {{}, {}, {}};
        float[] air = {};

        /** All shut. */
        Grid empty(int nx, int ny, int nz) {
            this.nx = nx;
            this.ny = ny;
            this.nz = nz;
            int n = nx * ny * nz;
            for (int a = 0; a < 3; a++) face[a] = zeros(face[a], n);
            air = zeros(air, n);
            return this;
        }

        private static float[] zeros(float[] had, int n) {
            if (had.length < n) return new float[n];
            Arrays.fill(had, 0, n, 0);
            return had;
        }
    }

    /** The two coarsest levels, joined from units of 16 × 8. The low faces of the box's own lowest cells are not needed, nor filled. */
    private static void joined(int level, int bx, int by, int bz, Units units, byte[] out, Room room) {
        // from cell −2 to 16: the apron's low faces need the kept air beyond them
        int across = 1 << level - 5, up = level == 7 ? 2 : 1;
        Grid g = flat((bx * 16 - 2) * across, (by * 16 - 2) * up, (bz * 16 - 2) * across, 19 * across, 19 * up, 19 * across, units, room.grids[0]);
        g = join(g, 1, room.grids[1], room);
        if (level == 7) g = join(g, 2, room.grids[2], room);
        for (int z = 0, to = 0; z < SIDE; z++)
            for (int y = 0; y < SIDE; y++)
                for (int x = 0; x < SIDE; x++, to += 4) {
                    int c = ((z + 1) * g.ny + y + 1) * g.nx + x + 1;
                    for (int a = 0; a < 3; a++) out[to + a] = share(g.face[a][c]);
                    out[to + 3] = CellPyramid.air(share(g.air[c]), true);
                }
    }

    private static byte share(float v) {
        return CellPyramid.share((long) Math.ceil(v * 1e6), 1_000_000);
    }

    private static Grid flat(int x0, int y0, int z0, int nx, int ny, int nz, Units units, Grid into) {
        Grid g = into.empty(nx, ny, nz);
        for (int z = 0; z < nz; z++)
            for (int y = 0; y < ny; y++) {
                int sy = y0 + y >> 1, layer = y0 + y & 1;
                for (int x = 0; x < nx; x++) {
                    GasUnit u = units.at(x0 + x, sy, z0 + z);
                    if (u == GasUnit.CLOSED) continue;
                    int c = (z * ny + y) * nx + x;
                    g.air[c] = u.at(layer, 3) / 255f;
                    if (x > 0) g.face[0][c] = side(units.at(x0 + x - 1, sy, z0 + z), u, 0, layer);
                    if (z > 0) g.face[2][c] = side(units.at(x0 + x, sy, z0 + z - 1), u, 2, layer);
                    if (y > 0) g.face[1][c] = layer == 1 ? u.at(1, 1) / 255f : lines(units.at(x0 + x, sy - 1, z0 + z), u, 1, 0, 256);
                }
            }
        return g;
    }

    private static float side(GasUnit low, GasUnit high, int axis, int layer) {
        return lines(low, high, axis, layer * 128, 128);
    }

    private static float lines(GasUnit low, GasUnit high, int axis, int from, int n) {
        short[] a = low.border()[axis * 2 + 1], b = high.border()[axis * 2];
        if (a == GasUnit.NONE || b == GasUnit.NONE) return 0;
        if (a == GasUnit.FREE && b == a) return 1;
        int sum = 0;
        for (int k = from; k < from + n; k++) sum += Integer.bitCount(a[k] & b[k] & 0xFFFF);
        return sum / (16f * n);
    }

    /** Cells of 2 × {@code up} × 2 of the grid's, by the law of {@link CellPyramid}. */
    private static Grid join(Grid g, int up, Grid into, Room room) {
        Grid out = into.empty(g.nx / 2, g.ny / up, g.nz / 2);
        int cells = g.nx * g.ny * g.nz;
        if (room.kept.length < cells) room.kept = new boolean[cells];
        else Arrays.fill(room.kept, 0, cells, false);
        boolean[] kept = room.kept, across = new boolean[24];
        int[] child = new int[8], self = {0, 1, 2, 3, 4, 5, 6, 7};
        long[] body = new long[8];
        int children = 4 * up;
        for (int z = 0; z < out.nz; z++)
            for (int y = 0; y < out.ny; y++)
                for (int x = 0; x < out.nx; x++) {
                    float sum = 0;
                    Arrays.fill(body, 0);
                    Arrays.fill(across, false);
                    for (int i = 0; i < 8; i++) {
                        if (up == 1 && (i & 2) != 0) continue;
                        int c = child[i] = ((z * 2 + (i >> 2)) * g.ny + y * up + (i >> 1 & 1)) * g.nx + x * 2 + (i & 1);
                        sum += g.air[c];
                        body[i] = (long) (g.air[c] * 1e6);
                        for (int a = 0; a < 3; a++) across[a * 8 + i] = (i >> a & 1) != 0 && g.face[a][c] > 0;
                    }
                    if (sum == 0) continue;
                    int keep = CellPyramid.keep(across, self, body);
                    float most = 0;
                    for (int i = 0; i < 8; i++) if ((keep >> i & 1) != 0) {
                        kept[child[i]] = true;
                        most += g.air[child[i]];
                    }
                    out.air[(z * out.ny + y) * out.nx + x] = most / children;
                }
        int[] step = {1, g.nx, g.nx * g.ny};
        for (int z = 0; z < out.nz; z++)
            for (int y = 0; y < out.ny; y++)
                for (int x = 0; x < out.nx; x++) {
                    int c = (z * out.ny + y) * out.nx + x;
                    if (out.air[c] == 0) continue;
                    for (int a = 0; a < 3; a++) {
                        if ((a == 0 ? x : a == 1 ? y : z) == 0) continue;
                        float sum = 0;
                        for (int i = 0; i < 8; i++) {
                            if ((i >> a & 1) != 0 || up == 1 && (i & 2) != 0) continue;
                            int k = ((z * 2 + (i >> 2)) * g.ny + y * up + (i >> 1 & 1)) * g.nx + x * 2 + (i & 1);
                            if (kept[k] && kept[k - step[a]]) sum += g.face[a][k];
                        }
                        out.face[a][c] = sum / (a == 1 ? 4 : 2 * up);
                    }
                }
        return out;
    }
}
