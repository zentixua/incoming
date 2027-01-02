package ua.zentix.matter.blocks;

import java.util.HashMap;
import java.util.Map;

/** A made-up world for tests: a shape for every block, bricks and whole grids of cells computed from it. */
final class BlockWorld {
    @FunctionalInterface
    interface Blocks {
        short at(int x, int y, int z);
    }

    /** Which section stands for the one at a position (repeated walls and empty distance are computed once). */
    @FunctionalInterface
    interface Same {
        int[] section(int x, int y, int z);
    }

    private static final short[] AIR = new short[4096], SOLID = new short[4096];

    static {
        java.util.Arrays.fill(SOLID, ShapeTable.CLOSED);
    }

    final ShapeTable table = new ShapeTable();
    final Blocks blocks;
    private final Same same;
    private final Map<Long, short[]> sections = new HashMap<>();
    private final CellPyramid pyramid = new CellPyramid();
    private final BrickCells.Room room = new BrickCells.Room();
    private final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<GasUnit> units = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();

    BlockWorld(Blocks blocks) {
        this(blocks, (x, y, z) -> new int[]{x, y, z});
    }

    BlockWorld(Blocks blocks, Same same) {
        this.blocks = blocks;
        this.same = same;
    }

    private short[] ids(int x, int y, int z) {
        return sections.computeIfAbsent(GasBricks.key(x, y, z), k -> {
            short[] ids = new short[4096];
            for (int i = 0; i < 4096; i++) ids[i] = blocks.at(x * 16 + (i & 15), y * 16 + (i >> 8), z * 16 + (i >> 4 & 15));
            return java.util.Arrays.equals(ids, AIR) ? AIR : java.util.Arrays.equals(ids, SOLID) ? SOLID : ids;
        });
    }

    static double[] box(double x0, double y0, double z0, double x1, double y1, double z1) {
        return new double[]{x0 / 16, y0 / 16, z0 / 16, x1 / 16, y1 / 16, z1 / 16};
    }

    private GasUnit unit(int kind, int x, int y, int z) {
        int[] as = same.section(x, y, z);
        long key = GasBricks.key(as[0], as[1], as[2]) * 5 + kind;
        GasUnit u = units.get(key);
        if (u == null) units.put(key, u = pyramid.section(ids(as[0], as[1], as[2]), table, kind));
        return u;
    }

    /** 18³ cells, as the provider gives them. */
    byte[] brick(int level, int bx, int by, int bz) {
        return BrickCells.of(level, bx, by, bz, (x, y, z) -> unit(GasLevels.unit(level), x, y, z), room);
    }

    /** A brick at the corner of another world, computed in this one's scratch. */
    byte[] brick(int level, BlockWorld of) {
        return BrickCells.of(level, 0, 0, 0, (x, y, z) -> of.unit(GasLevels.unit(level), x, y, z), room);
    }

    /** Byte {@code what} of cell (x, y, z) of a brick, −1 to 16. */
    static int at(byte[] brick, int what, int x, int y, int z) {
        return brick[(((z + 1) * 18 + y + 1) * 18 + x + 1) * 4 + what] & 0xFF;
    }

    Grid grid(int level) {
        return new Grid(level);
    }

    /** Cells of one level over blocks [0, {@link #SIDE})³ at least: whole bricks, so coarse levels reach past it. */
    final class Grid {
        static final int SIDE = 128;
        final int level, n, m;
        /** Blocks of a cell across and up. */
        final double w, h;
        private final byte[] cells;

        private Grid(int level) {
            this.level = level;
            w = GasLevels.cell(level, false) / 2.0;
            h = GasLevels.cell(level, true) / 2.0;
            int across = (int) Math.max(1, SIDE / (16 * w)), up = (int) Math.max(1, SIDE / (16 * h));
            n = across * 16;
            m = up * 16;
            cells = new byte[n * m * n * 4];
            for (int bz = 0; bz < across; bz++)
                for (int by = 0; by < up; by++)
                    for (int bx = 0; bx < across; bx++) {
                        byte[] b = brick(level, bx, by, bz);
                        for (int z = 0; z < 16; z++)
                            for (int y = 0; y < 16; y++)
                                System.arraycopy(b, (((z + 1) * 18 + y + 1) * 18 + 1) * 4, cells, index(bx * 16, by * 16 + y, bz * 16 + z) * 4, 64);
                    }
        }

        int index(int x, int y, int z) {
            return (z * m + y) * n + x;
        }

        int size() {
            return n * m * n;
        }

        int[] place(int c) {
            return new int[]{c % n, c / n % m, c / n / m};
        }

        /** Openness of the lower face along {@code what} (0 to 2), or the air share (3), 0 to 255. */
        int at(int what, int x, int y, int z) {
            return cells[index(x, y, z) * 4 + what] & 0xFF;
        }

        /** Cells gas reaches from a cell through open faces. */
        boolean[] reach(int x, int y, int z) {
            boolean[] seen = new boolean[size()];
            int[] queue = new int[seen.length], step = {1, n, n * m}, side = {n, m, n};
            int head = 0, tail = 0;
            queue[tail++] = index(x, y, z);
            seen[queue[0]] = true;
            while (head < tail) {
                int c = queue[head++];
                int[] p = place(c);
                for (int axis = 0; axis < 3; axis++) {
                    if (p[axis] > 0 && cells[c * 4 + axis] != 0 && !seen[c - step[axis]]) seen[queue[tail++] = c - step[axis]] = true;
                    if (p[axis] < side[axis] - 1 && cells[(c + step[axis]) * 4 + axis] != 0 && !seen[c + step[axis]]) seen[queue[tail++] = c + step[axis]] = true;
                }
            }
            return seen;
        }
    }

    int line(int x, int y, int z, int direction) {
        return table.lines()[(blocks.at(x, y, z) & 0xFFFF) * 6 + direction] & 0xFFFF;
    }
}
