package ua.zentix.incoming.client.matter.blocks;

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
    private final Map<Long, GasUnit> units = new HashMap<>();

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

    private GasUnit unit(int level, int x, int y, int z) {
        if (level < 5) {
            int[] as = same.section(x, y, z);
            x = as[0];
            y = as[1];
            z = as[2];
        }
        long key = GasBricks.key(x, y, z) * 6 + level;
        GasUnit u = units.get(key);
        if (u != null) return u;
        if (level == 5) {
            GasUnit[] eight = new GasUnit[8];
            for (int i = 0; i < 8; i++) eight[i] = unit(4, 2 * x + (i & 1), 2 * y + (i >> 1 & 1), 2 * z + (i >> 2));
            u = CellPyramid.join(eight);
        } else {
            u = pyramid.section(ids(x, y, z), table, level);
        }
        units.put(key, u);
        return u;
    }

    byte[] brick(int level, int bx, int by, int bz) {
        int n = BrickCells.units(level);
        return BrickCells.of(level, (x, y, z) -> unit(level, bx * n + x, by * n + y, bz * n + z));
    }

    Grid grid(int level) {
        return new Grid(level);
    }

    /** Cells of one level over blocks [0, {@link #SIDE})³ (levels above 3: the first brick, which reaches past them). */
    final class Grid {
        static final int SIDE = 128;
        final int level, h, n;
        private final byte[] cells;

        private Grid(int level) {
            this.level = level;
            h = 1 << level;
            int bricks = Math.max(1, SIDE / (16 * h));
            n = bricks * 16;
            cells = new byte[n * n * n * 4];
            for (int bz = 0; bz < bricks; bz++)
                for (int by = 0; by < bricks; by++)
                    for (int bx = 0; bx < bricks; bx++) {
                        byte[] b = brick(level, bx, by, bz);
                        for (int i = 0; i < 4096; i++)
                            System.arraycopy(b, i * 4, cells, 4 * (((bz * 16 + (i >> 8)) * n + by * 16 + (i >> 4 & 15)) * n + bx * 16 + (i & 15)), 4);
                    }
        }

        /** Openness of the lower face along {@code axis} (0 to 2), or the air share (3), 0 to 255. */
        int at(int what, int x, int y, int z) {
            return cells[((z * n + y) * n + x) * 4 + what] & 0xFF;
        }

        /** Cells gas reaches from a cell through open faces, index (z·n + y)·n + x. */
        boolean[] reach(int x, int y, int z) {
            boolean[] seen = new boolean[n * n * n];
            int[] queue = new int[seen.length];
            int head = 0, tail = 0;
            queue[tail++] = (z * n + y) * n + x;
            seen[queue[0]] = true;
            int[] step = {1, n, n * n};
            while (head < tail) {
                int c = queue[head++];
                int[] p = {c % n, c / n % n, c / n / n};
                for (int axis = 0; axis < 3; axis++) {
                    if (p[axis] > 0 && cells[c * 4 + axis] != 0 && !seen[c - step[axis]]) seen[queue[tail++] = c - step[axis]] = true;
                    if (p[axis] < n - 1 && cells[(c + step[axis]) * 4 + axis] != 0 && !seen[c + step[axis]]) seen[queue[tail++] = c + step[axis]] = true;
                }
            }
            return seen;
        }
    }

    /**
     * The definition computed directly: in each cell the bodies of blocks joined inside it, its largest, and the lines from
     * centre plane to centre plane that stay in the two largest. Openness of cell (x, y, z)'s lower face along {@code axis}.
     */
    double exact(int level, int axis, int x, int y, int z) {
        int h = 1 << level;
        if (level == 0) {
            int[] low = {x, y, z};
            low[axis]--;
            return Integer.bitCount(line(low[0], low[1], low[2], axis * 2 + 1) & line(x, y, z, axis * 2)) / 16.0;
        }
        int[] a = {x, y, z}, b = {x, y, z};
        a[axis]--;
        boolean[] lower = largest(h, a), upper = largest(h, b);
        int open = 0;
        for (int r = 0; r < h; r++)
            for (int c = 0; c < h; c++) {
                int bits = 0xFFFF;
                for (int k = -h / 2; k < h / 2 && bits != 0; k++) {
                    int[] p = axis == 0 ? new int[]{x * h + k, y * h + r, z * h + c} : axis == 1 ? new int[]{x * h + c, y * h + k, z * h + r}
                            : new int[]{x * h + c, y * h + r, z * h + k};
                    int i = (Math.floorMod(p[1], h) * h + Math.floorMod(p[2], h)) * h + Math.floorMod(p[0], h);
                    if (!(k < 0 ? lower : upper)[i]) bits = 0;
                    else bits &= line(p[0], p[1], p[2], axis * 2) & line(p[0], p[1], p[2], axis * 2 + 1);
                }
                open += Integer.bitCount(bits);
            }
        return open / (16.0 * h * h);
    }

    int line(int x, int y, int z, int direction) {
        return table.lines()[(blocks.at(x, y, z) & 0xFFFF) * 6 + direction] & 0xFFFF;
    }

    private boolean[] largest(int h, int[] cell) {
        int n = h * h * h, best = 0;
        long most = 0;
        int[] body = new int[n], queue = new int[n];
        for (int s = 0, id = 0; s < n; s++) {
            if (body[s] != 0) continue;
            body[s] = ++id;
            int head = 0, tail = 0;
            queue[tail++] = s;
            long volume = 0;
            while (head < tail) {
                int i = queue[head++], x = cell[0] * h + i % h, z = cell[2] * h + i / h % h, y = cell[1] * h + i / h / h;
                volume += table.body(blocks.at(x, y, z));
                for (int d = 0; d < 6; d++) {
                    int up = (d & 1) * 2 - 1, axis = d >> 1, nx = x + (axis == 0 ? up : 0), ny = y + (axis == 1 ? up : 0), nz = z + (axis == 2 ? up : 0);
                    if (Math.floorDiv(nx, h) != cell[0] || Math.floorDiv(ny, h) != cell[1] || Math.floorDiv(nz, h) != cell[2]) continue;
                    int j = (Math.floorMod(ny, h) * h + Math.floorMod(nz, h)) * h + Math.floorMod(nx, h);
                    if (body[j] != 0 || (line(x, y, z, d) & line(nx, ny, nz, d ^ 1)) == 0) continue;
                    body[j] = id;
                    queue[tail++] = j;
                }
            }
            if (volume > most) {
                most = volume;
                best = id;
            }
        }
        boolean[] out = new boolean[n];
        for (int i = 0; i < n; i++) out[i] = body[i] == best && most > 0;
        return out;
    }
}
