package ua.zentix.incoming.client.matter.blocks;

import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static ua.zentix.incoming.client.matter.blocks.BlockWorld.box;

/** Bricks at every level from made-up blocks: what is shut stays shut wherever it stands, what is open keeps its share. */
class CellPyramidTest {
    private static final short AIR = ShapeTable.OPEN, STONE = ShapeTable.CLOSED;

    private static int along(int axis, int x, int y, int z) {
        return axis == 0 ? x : axis == 1 ? y : z;
    }

    @Test
    void openAirAndSolidGroundShareTheirBytes() {
        BlockWorld w = new BlockWorld((x, y, z) -> y < 0 ? STONE : AIR);
        for (int l = 0; l < 6; l++) {
            assertSame(BrickCells.OPEN, w.brick(l, 0, 1, 0), "air at level " + l);
            assertSame(BrickCells.CLOSED, w.brick(l, 0, -1, 0), "ground at level " + l);
            byte[] first = w.brick(l, 0, 0, 0);
            assertEquals(0, first[1], "the floor's face");
            assertEquals((byte) 255, first[0]);
            assertEquals((byte) 255, first[64 + 1], "the face above it");
        }
    }

    /** One wall per brick row, one block thick, at every place in a cell and across every axis: one shut face, all others full. */
    @Test
    void wallsHoldAtEveryOffset() {
        for (int level = 0; level < 6; level++) {
            int h = 1 << level;
            for (int axis = 0; axis < 3; axis++)
                for (int offset = 0; offset < h; offset++) {
                    int a = axis, at = 3 * h + offset;
                    BlockWorld w = new BlockWorld((x, y, z) -> along(a, x, y, z) == at ? STONE : AIR,
                            (x, y, z) -> new int[]{a == 0 ? x : 0, a == 1 ? y : 0, a == 2 ? z : 0});
                    byte[] b = w.brick(level, 0, 0, 0);
                    // a wall below the centre plane shuts the cell's own lower face, one above it the next cell's
                    int shut = offset < h / 2 || h == 1 ? 3 : 4;
                    for (int c = 0; c < 4096; c++) {
                        int p = along(a, c & 15, c >> 4 & 15, c >> 8), v = b[c * 4 + a] & 0xFF;
                        boolean closed = p == shut || h == 1 && p == 4;
                        assertEquals(closed ? 0 : 255, v, "level " + level + " axis " + a + " offset " + offset + " cell " + p);
                    }
                }
        }
    }

    /** A 1 × 2 doorway in a wall leaves two block lines, wherever the wall stands. */
    @Test
    void doorwayKeepsItsShare() {
        for (int level = 0; level < 6; level++) {
            int h = 1 << level;
            for (int offset = 0; offset < h; offset++) {
                int at = 3 * h + offset;
                BlockWorld w = new BlockWorld((x, y, z) -> x == at && !(z == 5 && (y == 0 || y == 1)) ? STONE : AIR,
                        (x, y, z) -> new int[]{x, y == 0 ? 0 : 1, z == 0 ? 0 : 1});
                byte[] b = w.brick(level, 0, 0, 0);
                int shut = offset < h / 2 || h == 1 ? 3 : 4, sum = 0, faces = 0;
                for (int z = 0; z < 16; z++)
                    for (int y = 0; y < 16; y++) {
                        int v = b[((z * 16 + y) * 16 + shut) * 4] & 0xFF;
                        sum += v;
                        if (v > 0) faces++;
                    }
                assertEquals(level == 0 ? 2 : 1, faces, "level " + level + " offset " + offset);
                assertEquals(CellPyramid.share(2, (long) h * h) & 0xFF, level == 0 ? sum / 2 : sum, "level " + level + " offset " + offset);
            }
        }
    }

    /** Across every axis, far from the origin on one side only: rows and columns of a face are not swapped at any level. */
    @Test
    void openingsStandWhereTheyAre() {
        for (int axis = 0; axis < 3; axis++)
            for (int level = 0; level < 6; level++) {
                int a = axis, u = axis == 0 ? 1 : 0, v = axis == 2 ? 1 : 2, h = 1 << level, far = 5 * h + h / 2;
                BlockWorld w = new BlockWorld((x, y, z) -> along(a, x, y, z) == 3 * h && !(along(u, x, y, z) == far && along(v, x, y, z) < 2) ? STONE : AIR,
                        (x, y, z) -> new int[]{a == 0 || u == 0 ? x : Math.clamp(x, -1, 1), a == 1 || u == 1 ? y : Math.clamp(y, -1, 1), Math.clamp(z, -1, a == 2 ? 31 : 1)});
                byte[] b = w.brick(level, 0, 0, 0);
                for (int c = 0; c < 4096; c++) {
                    int x = c & 15, y = c >> 4 & 15, z = c >> 8;
                    if (along(a, x, y, z) != 3) continue;
                    boolean hole = along(u, x, y, z) == 5 && along(v, x, y, z) < (level == 0 ? 2 : 1);
                    assertEquals(hole ? CellPyramid.share(level == 0 ? 1 : 2, (long) h * h) & 0xFF : 0, b[c * 4 + a] & 0xFF,
                            "axis " + a + " level " + level + " cell " + x + " " + y + " " + z);
                }
            }
    }

    /** What stands in walls: shapes that must hold on the axis they close, as boxes in sixteenths. */
    private static short[] holding(ShapeTable t, int axis) {
        double[][] leaves = {{0, 3}, {13, 16}, {7, 9}, {0, 16}};
        short[] out = new short[leaves.length];
        for (int i = 0; i < out.length; i++) {
            double a = leaves[i][0], b = leaves[i][1];
            out[i] = t.id(GasShape.of(new double[][]{axis == 0 ? box(a, 0, 0, b, 16, 16) : axis == 1 ? box(0, a, 0, 16, b, 16) : box(0, 0, a, 16, 16, b)}));
        }
        return out;
    }

    /**
     * Closed boxes of random size and place, each wall of doors, panes, trapdoors or stone inside a stone frame: at no level
     * does gas get from a cell all of whose air is outside to one all of whose air is inside.
     */
    @Test
    void closedBoxesNeverLeak() {
        SplittableRandom r = new SplittableRandom(7);
        int[] checked = new int[6];
        for (int n = 0; n < 60; n++) {
            int[] lo = new int[3], hi = new int[3], leaf = new int[6];
            // every third box is large enough to hold cells of 16 and 32 blocks
            boolean large = n % 3 == 0;
            for (int a = 0; a < 3; a++) {
                lo[a] = 2 + r.nextInt(large ? 28 : 60);
                hi[a] = large ? 98 + r.nextInt(14) : lo[a] + 2 + r.nextInt(62);
            }
            for (int d = 0; d < 6; d++) leaf[d] = r.nextInt(4);
            short[][] walls = new short[3][];
            BlockWorld w = new BlockWorld((x, y, z) -> {
                int[] p = {x, y, z};
                int border = 0, face = 0;
                for (int a = 0; a < 3; a++) {
                    if (p[a] < lo[a] || p[a] > hi[a]) return AIR;
                    if (p[a] == lo[a] || p[a] == hi[a]) {
                        border++;
                        face = a * 2 + (p[a] == hi[a] ? 1 : 0);
                    }
                }
                return border == 0 ? AIR : border > 1 ? STONE : walls[face >> 1][leaf[face]];
            }, (x, y, z) -> new int[]{beyond(x), beyond(y), beyond(z)});
            for (int a = 0; a < 3; a++) walls[a] = holding(w.table, a);
            for (int level = 0; level < 6; level++) checked[level] += sealed(w, level, lo, hi, "box " + n);
        }
        for (int c : checked) assertTrue(c > 60, "cells inside boxes were looked at: " + java.util.Arrays.toString(checked));
    }

    /** Everything from block 128 on, and below 0, is air there. */
    private static int beyond(int section) {
        return section < 0 || section > 8 ? 8 : section;
    }

    private static int sealed(BlockWorld w, int level, int[] lo, int[] hi, String what) {
        BlockWorld.Grid g = w.grid(level);
        // from the far corner: a large cell at the near one may be mostly inside the box
        boolean[] seen = g.reach(g.n - 1, g.n - 1, g.n - 1);
        int h = g.h, inside = 0;
        assertTrue(seen[g.n - 1], "another corner is outside too");
        for (int z = 0; z < g.n; z++)
            for (int y = 0; y < g.n; y++)
                for (int x = 0; x < g.n; x++) {
                    if (x * h <= lo[0] || y * h <= lo[1] || z * h <= lo[2] || (x + 1) * h > hi[0] || (y + 1) * h > hi[1] || (z + 1) * h > hi[2]) continue;
                    inside++;
                    assertFalse(seen[(z * g.n + y) * g.n + x], what + " leaks at level " + level + " into cell " + x + " " + y + " " + z);
                }
        return inside;
    }

    /**
     * Any blocks at all: all cells gas can reach one from another through open faces hold air of one and the same body of
     * blocks, so no cell is entered through one body and left through another. Noise of stone, slabs, leaves of doors and panes.
     */
    @Test
    void everyOpenFaceIsAWayBetweenBlocks() {
        SplittableRandom r = new SplittableRandom(11);
        for (double solid : new double[]{0.35, 0.55, 0.62, 0.7}) {
            short[] map = new short[128 * 128 * 128];
            BlockWorld w = new BlockWorld((x, y, z) -> (x | y | z) < 0 || x > 127 || y > 127 || z > 127 ? STONE : map[(y * 128 + z) * 128 + x]);
            short[] odd = {holding(w.table, 0)[0], holding(w.table, 0)[2], holding(w.table, 1)[1], holding(w.table, 2)[2],
                    w.table.id(GasShape.of(new double[][]{box(0, 0, 0, 16, 8, 16)}))};
            for (int i = 0; i < map.length; i++) map[i] = r.nextDouble() < solid ? STONE : r.nextInt(3) == 0 ? odd[r.nextInt(odd.length)] : AIR;
            int[] body = bodies(w);
            for (int level = 1; level < 6; level++) {
                int h = 1 << level;
                BlockWorld.Grid g = w.grid(level);
                int n = Math.min(g.n, 128 / h), open = 0;
                int[] step = {1, n, n * n}, queue = new int[n * n * n];
                boolean[] seen = new boolean[queue.length];
                for (int from = 0; from < queue.length; from++) {
                    if (seen[from]) continue;
                    seen[from] = true;
                    int head = 0, tail = 0;
                    queue[tail++] = from;
                    java.util.Set<Integer> common = null;
                    while (head < tail) {
                        int c = queue[head++];
                        int[] p = {c % n, c / n % n, c / n / n};
                        for (int d = 0; d < 6; d++) {
                            int axis = d >> 1, up = d & 1, to = up == 1 ? c + step[axis] : c - step[axis];
                            if (p[axis] == (up == 1 ? n - 1 : 0)) continue;
                            if (g.at(axis, p[0] + (axis == 0 ? up : 0), p[1] + (axis == 1 ? up : 0), p[2] + (axis == 2 ? up : 0)) == 0) continue;
                            open++;
                            if (!seen[to]) seen[queue[tail++] = to] = true;
                        }
                        if (tail == 1) break;
                        if (common == null) common = in(body, p, h);
                        else common.retainAll(in(body, p, h));
                        assertFalse(common.isEmpty(), "level " + level + " cell " + java.util.Arrays.toString(p));
                    }
                }
                if (solid < 0.5 && level < 4) assertTrue(open > 0, "level " + level + " has open faces");
            }
        }
    }

    private static java.util.Set<Integer> in(int[] body, int[] cell, int h) {
        java.util.Set<Integer> out = new java.util.HashSet<>();
        for (int y = cell[1] * h; y < (cell[1] + 1) * h; y++)
            for (int z = cell[2] * h; z < (cell[2] + 1) * h; z++)
                for (int x = cell[0] * h; x < (cell[0] + 1) * h; x++) if (body[(y * 128 + z) * 128 + x] != 0) out.add(body[(y * 128 + z) * 128 + x]);
        return out;
    }

    /** Bodies of blocks joined through their faces over [0, 128)³, 0 for blocks without air. */
    private static int[] bodies(BlockWorld w) {
        int n = 128, id = 0;
        int[] body = new int[n * n * n], queue = new int[body.length];
        for (int s = 0; s < body.length; s++) {
            if (body[s] != 0 || w.table.body(w.blocks.at(s % n, s / n / n, s / n % n)) == 0) continue;
            body[s] = ++id;
            int head = 0, tail = 0;
            queue[tail++] = s;
            while (head < tail) {
                int i = queue[head++], x = i % n, z = i / n % n, y = i / n / n;
                for (int d = 0; d < 6; d++) {
                    int up = (d & 1) * 2 - 1, nx = x + (d >> 1 == 0 ? up : 0), ny = y + (d >> 1 == 1 ? up : 0), nz = z + (d >> 1 == 2 ? up : 0);
                    if ((nx | ny | nz) < 0 || nx >= n || ny >= n || nz >= n) continue;
                    int j = (ny * n + nz) * n + nx;
                    if (body[j] != 0 || (w.line(x, y, z, d) & w.line(nx, ny, nz, d ^ 1)) == 0) continue;
                    body[j] = id;
                    queue[tail++] = j;
                }
            }
        }
        return body;
    }

    /** A house with a door leaf: shut it is sealed, open gas comes in, at every cell size that has a cell inside. */
    @Test
    void houseThroughItsDoor() {
        for (int shift = 0; shift < 4; shift++) {
            int x0 = 40 + shift, z0 = 40 + shift;
            int[] lo = {x0, 15, z0}, hi = {x0 + 14, 26, z0 + 12};
            for (boolean open : new boolean[]{false, true}) {
                short[] door = new short[1];
                BlockWorld w = new BlockWorld((x, y, z) -> {
                    if (y < 16) return STONE;
                    if (x < lo[0] || x > hi[0] || z < lo[2] || z > hi[2] || y > hi[1]) return AIR;
                    if (x > lo[0] && x < hi[0] && z > lo[2] && z < hi[2] && y < hi[1]) return AIR;
                    return x == lo[0] && z == lo[2] + 5 && y < 18 ? door[0] : STONE;
                });
                door[0] = w.table.id(GasShape.of(new double[][]{open ? box(0, 0, 0, 16, 16, 3) : box(0, 0, 0, 3, 16, 16)}));
                for (int level = 0; level < 3; level++) {
                    BlockWorld.Grid g = w.grid(level);
                    boolean inside = g.reach(0, g.n - 1, 0)[(((z0 + 6 >> level) * g.n) + (20 >> level)) * g.n + (x0 + 7 >> level)];
                    assertEquals(open, inside, "door " + (open ? "open" : "shut") + ", level " + level + ", shift " + shift);
                }
            }
        }
    }

    /** A 7 × 7 pit 5 deep in flat ground: gas gets to its floor from above and not through its walls. */
    @Test
    void pitIsOpenFromAbove() {
        BlockWorld w = new BlockWorld((x, y, z) -> y >= 64 || x >= 40 && x < 47 && z >= 40 && z < 47 && y >= 59 ? AIR : STONE);
        for (int level = 0; level < 2; level++) {
            BlockWorld.Grid g = w.grid(level);
            int x = 43 >> level, y = 60 >> level;
            assertTrue(g.reach(0, g.n - 1, 0)[(x * g.n + y) * g.n + x], "floor reached at level " + level);
            assertEquals(255, g.at(1, x, 62 >> level, x), "open upward");
            assertEquals(0, g.at(0, 40 >> level, y, x), "wall");
            assertEquals(0, g.at(1, x, 59 >> level, x), "floor");
            assertEquals(0, g.at(3, 0, y, 0), "solid ground beside it");
        }
        // 4-block cells: the pit's columns [40, 44) × [56, 60) hold one layer of it, under two open cells
        assertTrue(w.grid(2).reach(0, 31, 0)[(10 * 32 + 15) * 32 + 10]);
    }

    /** Fractions: a floor of bottom slabs shuts downward at once and leaves half of the side lines. */
    @Test
    void slabsKeepTheirHalf() {
        short[] slab = new short[1];
        BlockWorld w = new BlockWorld((x, y, z) -> y < 0 ? STONE : y == 0 ? slab[0] : AIR);
        slab[0] = w.table.id(GasShape.of(new double[][]{box(0, 0, 0, 16, 8, 16)}));
        for (int level = 0; level < 6; level++) {
            byte[] b = w.brick(level, 0, 0, 0);
            double h = 1 << level;
            assertEquals(255 * (h - 0.5) / h, b[4 * (16 * 16 * 3 + 3)] & 0xFF, 0.51, "side of the lowest cell, level " + level);
            assertEquals(255 * (h - 0.5) / h, b[4 * (16 * 16 * 3 + 3) + 3] & 0xFF, 0.51, "its air");
            assertEquals(0, b[1], "floor");
            assertEquals(255, b[64 + 1] & 0xFF, "upward");
        }
    }

    /** Streets and houses over rough ground: how far the bottom-up cells are from the definition computed directly. */
    @Test
    void closeToTheExactFillInATown() {
        BlockWorld w = town();
        for (int level = 0; level < 5; level++) {
            BlockWorld.Grid g = w.grid(level);
            int n = Math.min(g.n, 128 / g.h), faces = 0, missed = 0, extra = 0;
            double off = 0, mean = 0;
            SplittableRandom r = new SplittableRandom(3);
            for (int k = 0; k < (level < 3 ? 4000 : 1200); k++) {
                int x = 1 + r.nextInt(n - 1), y = 1 + r.nextInt(n - 1), z = 1 + r.nextInt(n - 1), axis = r.nextInt(3);
                double exact = w.exact(level, axis, x, y, z), have = g.at(axis, x, y, z) / 255.0;
                if ((exact == 0 || exact == 1) && have == exact) continue;
                faces++;
                off += Math.abs(have - exact);
                mean += exact;
                if (have == 0 && exact > 0.1) missed++;
                if (have > 0.1 && exact == 0) extra++;
            }
            System.out.printf(Locale.ROOT, "level %d: %d partial faces, mean openness %.3f, mean difference %.4f, shut though open %d, open though shut %d%n",
                    level, faces, mean / Math.max(1, faces), off / Math.max(1, faces), missed, extra);
            if (level < 2) assertEquals(0, off, 0.51 / 255 * faces, "levels 0 and 1 are the definition itself");
            assertTrue(off / Math.max(1, faces) < 0.12, "level " + level + ": " + off / faces);
        }
    }

    static BlockWorld town() {
        return new BlockWorld((x, y, z) -> {
            int ground = 40 + (int) Math.round(4 * Math.sin(x * 0.05) + 3 * Math.cos(z * 0.07));
            if (y < ground) return STONE;
            int cx = Math.floorDiv(x, 21), cz = Math.floorDiv(z, 19), lx = Math.floorMod(x, 21), lz = Math.floorMod(z, 19);
            int width = 9 + Math.floorMod(cx * 7 + cz * 3, 6), depth = 8 + Math.floorMod(cx * 5 + cz * 11, 6), top = 47 + 4 * Math.floorMod(cx + cz * 2, 5);
            if (lx > width || lz > depth || y > top) return AIR;
            boolean wall = lx == 0 || lx == width || lz == 0 || lz == depth, floor = (y - 47) % 4 == 0;
            if (floor) return STONE;
            if (!wall) return AIR;
            boolean window = (y - 47) % 4 == -2 || (y - 47) % 4 == 2, opening = (lx + lz) % 4 == 2 && window && Math.floorMod(cx, 2) == 0;
            return opening ? AIR : STONE;
        });
    }
}
