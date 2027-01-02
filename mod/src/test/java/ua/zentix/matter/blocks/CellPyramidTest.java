package ua.zentix.matter.blocks;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static ua.zentix.matter.blocks.BlockWorld.at;
import static ua.zentix.matter.blocks.BlockWorld.box;

/** Bricks at every level from made-up blocks: what is shut stays shut wherever it stands, a coarse face is the mean of finer ones. */
class CellPyramidTest {
    private static final short AIR = ShapeTable.OPEN, STONE = ShapeTable.CLOSED;
    private static final int LEVELS = GasLevels.LEVELS;

    private static int along(int axis, int x, int y, int z) {
        return axis == 0 ? x : axis == 1 ? y : z;
    }

    @Tag("manual")
    @Test
    void openAirAndSolidGroundShareTheirBytes() {
        BlockWorld w = new BlockWorld((x, y, z) -> y < 0 ? STONE : AIR);
        for (int l = 0; l < LEVELS; l++) {
            assertSame(BrickCells.OPEN, w.brick(l, 0, 1, 0), "air at level " + l);
            assertSame(BrickCells.CLOSED, w.brick(l, 0, -2, 0), "ground at level " + l);
            byte[] first = w.brick(l, 0, 0, 0);
            assertEquals(0, at(first, 3, 5, -1, 5), "the apron below is ground");
            assertEquals(0, at(first, 1, 5, 0, 5), "the floor's face");
            assertEquals(255, at(first, 0, 5, 0, 5));
            assertEquals(255, at(first, 1, 5, 1, 5), "the face above it");
        }
    }

    /** The scratch goes from brick to brick, of any level and land: nothing of the last one is in the next, and a brick given out is never written again. */
    @Test
    void aBrickIsTheSameInAUsedRoom() {
        BlockWorld used = town(7), spoilt = town(11);
        for (int level = LEVELS - 1; level >= 0; level--) {
            spoilt.brick(LEVELS - 1, 0, 0, 0);
            spoilt.brick(level, 0, 0, 0);
            byte[] fresh = town(7).brick(level, 0, 0, 0), first = spoilt.brick(level, used), kept = first.clone();
            org.junit.jupiter.api.Assertions.assertArrayEquals(fresh, first, "level " + level);
            spoilt.brick(level, 0, 0, 0);
            org.junit.jupiter.api.Assertions.assertArrayEquals(kept, first, "given out at level " + level);
        }
    }

    /** Walls and floors with holes over flat ground. */
    private static BlockWorld town(int step) {
        return new BlockWorld((x, y, z) -> y < 0 || y < 40 && (Math.floorMod(x, step) == 0 || Math.floorMod(z, step + 2) == 0 || Math.floorMod(y, 5) == 0) && Math.floorMod(x * 31 + y * 17 + z * 7, 9) != 0 ? STONE : AIR);
    }

    /** One wall one block thick, at every place in a cell and across every axis: a shut face in each row of cells, wherever it stands. */
    @Tag("manual")
    @Test
    void wallsHoldAtEveryOffset() {
        for (int level = 0; level < LEVELS; level++)
            for (int axis = 0; axis < 3; axis++) {
                double h = GasLevels.cell(level, axis == 1) / 2.0;
                for (int offset = 0; offset < Math.max(1, h); offset++) {
                    int a = axis, wall = (int) (4 * h) + offset;
                    BlockWorld w = new BlockWorld((x, y, z) -> along(a, x, y, z) == wall ? STONE : AIR,
                            (x, y, z) -> new int[]{a == 0 ? x : 0, a == 1 ? y : 0, a == 2 ? z : 0});
                    byte[] b = w.brick(level, 0, 0, 0);
                    String what = "level " + level + " axis " + a + " offset " + offset;
                    for (int z = 0; z < 16; z++)
                        for (int y = 0; y < 16; y++)
                            for (int x = 0; x < 16; x++) {
                                int p = along(a, x, y, z), v = at(b, a, x, y, z);
                                if (p < 4 || p > 6) assertEquals(255, v, what + " cell " + p);
                                else assertTrue(v == 0 || v == 255, what + " cell " + p);
                                if (p == 6) assertTrue(at(b, a, x - (a == 0 ? 1 : 0), y - (a == 1 ? 1 : 0), z - (a == 2 ? 1 : 0)) == 0
                                        || at(b, a, x - (a == 0 ? 2 : 0), y - (a == 1 ? 2 : 0), z - (a == 2 ? 2 : 0)) == 0, what);
                            }
                }
            }
    }

    /** A 1 × 2 opening in a wall at a cell's side, across every axis and off the middle: its share of that one face, no other. */
    @Tag("manual")
    @Test
    void openingsKeepTheirShareWhereTheyAre() {
        for (int axis = 0; axis < 3; axis++)
            for (int level = 1; level < LEVELS; level++) {
                int a = axis, u = axis == 0 ? 1 : 0, v = axis == 2 ? 1 : 2;
                int ha = GasLevels.cell(level, a == 1) / 2, hu = GasLevels.cell(level, u == 1) / 2, hv = GasLevels.cell(level, v == 1) / 2, far = 5 * hu + hu / 2;
                BlockWorld w = new BlockWorld((x, y, z) -> along(a, x, y, z) == 3 * ha && !(along(u, x, y, z) == far && along(v, x, y, z) >= 0 && along(v, x, y, z) < 2) ? STONE : AIR,
                        (x, y, z) -> new int[]{a == 0 || u == 0 ? x : Math.clamp(x, -1, 1), a == 1 || u == 1 ? y : Math.clamp(y, -1, 1), Math.clamp(z, -1, a == 2 ? 100 : 1)});
                byte[] b = w.brick(level, 0, 0, 0);
                for (int z = 0; z < 16; z++)
                    for (int y = 0; y < 16; y++)
                        for (int x = 0; x < 16; x++) {
                            if (along(a, x, y, z) != 3) continue;
                            boolean hole = along(u, x, y, z) == 5 && along(v, x, y, z) < (level == 1 ? 2 : 1);
                            assertEquals(hole ? CellPyramid.share(level == 1 ? 1 : 2, (long) hu * hv) & 0xFF : 0, at(b, a, x, y, z),
                                    "axis " + a + " level " + level + " cell " + x + " " + y + " " + z);
                        }
            }
    }

    /**
     * The law the solver relies on: a face is the mean of the finer faces under it wherever the finer cells on both its sides are
     * whole air, and never more than that mean. Town, all levels.
     */
    @Tag("manual")
    @Test
    void aFaceIsTheMeanOfTheFinerOnes() {
        BlockWorld w = town();
        int apart = 0;
        for (int level = 1; level < LEVELS; level++) {
            int up = GasLevels.cell(level, true) / GasLevels.cell(level - 1, true), same = 0, partial = 0;
            // town ground is near y = 40 to 70
            int by = Math.floorDiv(48, 8 * GasLevels.cell(level, true));
            byte[] b = w.brick(level, 0, by, 0);
            byte[][] fine = new byte[8][];
            for (int i = 0; i < 8; i++) if (up == 2 || (i & 2) == 0) fine[i] = w.brick(level - 1, i & 1, by * up + (i >> 1 & 1), i >> 2);
            for (int z = 0; z < 16; z++)
                for (int y = 0; y < 16; y++)
                    for (int x = 0; x < 16; x++) {
                        // the coarse cell's air is that of its finer cells marked as its own, all of them and no other
                        double air = 0;
                        for (int i = 0; i < 4 * up; i++) {
                            int qx = x * 2 + (i & 1), qz = z * 2 + (i >> 1 & 1), qy = y * up + (i >> 2);
                            int v = at(fine[qx >> 4 | (qy >> 4) << 1 | (qz >> 4) << 2], 3, qx & 15, qy & 15, qz & 15);
                            if ((v & 1) == 1) air += v;
                            else if (v > 0) apart++;
                        }
                        if (level < 6) assertEquals(air / (4 * up), at(b, 3, x, y, z), 3.01, "air at level " + level);
                        for (int axis = 0; axis < 3; axis++) {
                            int[] n = {2, up, 2};
                            int from = axis == 1 ? 1 : 0, across = axis == 2 ? 1 : 2;
                            double sum = 0;
                            boolean whole = true;
                            for (int i = 0; i < n[from == 1 ? 0 : axis == 0 ? 1 : 0]; i++)
                                for (int j = 0; j < n[across]; j++) {
                                    int[] q = {x * 2, y * up, z * 2};
                                    q[axis == 0 ? 1 : 0] += i;
                                    q[across] += j;
                                    byte[] f = fine[q[0] >> 4 | (q[1] >> 4) << 1 | (q[2] >> 4) << 2];
                                    int fx = q[0] & 15, fy = q[1] & 15, fz = q[2] & 15;
                                    sum += at(f, axis, fx, fy, fz);
                                    whole &= at(f, 3, fx, fy, fz) == 255 && at(f, 3, fx - (axis == 0 ? 1 : 0), fy - (axis == 1 ? 1 : 0), fz - (axis == 2 ? 1 : 0)) == 255;
                                }
                            double mean = sum / (n[axis == 0 ? 1 : 0] * n[across]);
                            int v = at(b, axis, x, y, z);
                            String what = "level " + level + " axis " + axis + " cell " + x + " " + y + " " + z;
                            assertTrue(v <= mean + 1.01, what + ": " + v + " over " + mean);
                            if (Math.abs(v - mean) <= 1.01) same++;
                            else partial++;
                            if (whole) assertEquals(255, v, what);
                        }
                    }
            assertTrue(partial < 0.04 * (same + partial), "level " + level + ": faces short of the mean " + partial + " of " + (same + partial));
        }
        assertTrue(apart > 0, "rooms of the town are apart from its street");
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
     * Closed boxes of random size and place (the two coarsest levels: {@link #aHallIsClosedToTheCoarsestCells}), each wall of doors, panes, trapdoors or stone inside a stone frame: at no level
     * does gas get from a cell all of whose air is outside to one all of whose air is inside.
     */
    @Tag("manual")
    @Test
    void closedBoxesNeverLeak() {
        SplittableRandom r = new SplittableRandom(7);
        int[] checked = new int[6];
        for (int n = 0; n < 24; n++) {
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
            // half blocks: 16 million cells a box, so a few boxes
            for (int level = n % 12 == 0 ? 0 : 1; level < 6; level++) checked[level] += sealed(w, level, lo, hi, "box " + n);
        }
        for (int l = 0; l < 6; l++) assertTrue(checked[l] > (l < 5 ? 24 : 4), "cells inside boxes were looked at: " + Arrays.toString(checked));
    }

    /** The coarsest cells: a hall 400 wide with one block of wall, floor and roof. */
    @Tag("manual")
    @Test
    void aHallIsClosedToTheCoarsestCells() {
        for (int shift : new int[]{0, 5, 31, 63}) {
            int lo = 100 + shift, hi = 500 + shift, floor = 20 + shift % 16, roof = floor + 150;
            BlockWorld w = new BlockWorld((x, y, z) -> x < lo || x > hi || z < lo || z > hi || y < floor || y > roof || x > lo && x < hi && z > lo && z < hi && y > floor && y < roof ? AIR : STONE);
            BlockWorld.Grid g = w.grid(7);
            boolean[] seen = g.reach(0, 0, 0);
            assertFalse(seen[g.index(4, 6, 4)], "shift " + shift);
            assertTrue(seen[g.index(15, 0, 15)]);
            assertEquals(255, g.at(3, 4, 6, 4), "the hall's own air");
        }
    }

    /** Everything from block 128 on, and below 0, is air there. */
    private static int beyond(int section) {
        return section < 0 || section > 8 ? 8 : section;
    }

    private static int sealed(BlockWorld w, int level, int[] lo, int[] hi, String what) {
        BlockWorld.Grid g = w.grid(level);
        // from the far corner: a large cell at the near one may be mostly inside the box
        boolean[] seen = g.reach(g.n - 1, g.m - 1, g.n - 1);
        int inside = 0;
        assertTrue(seen[g.n - 1], "another corner is outside too");
        for (int c = 0; c < g.size(); c++) {
            int[] p = g.place(c);
            if (p[0] * g.w <= lo[0] || p[1] * g.h <= lo[1] || p[2] * g.w <= lo[2] || (p[0] + 1) * g.w > hi[0] || (p[1] + 1) * g.h > hi[1] || (p[2] + 1) * g.w > hi[2]) continue;
            inside++;
            assertFalse(seen[c], what + " leaks at level " + level + " into cell " + Arrays.toString(p));
        }
        return inside;
    }

    /**
     * Any blocks at all: all cells gas can reach one from another through open faces hold air of one and the same body of
     * blocks, so no cell is entered through one body and left through another. Noise of stone, slabs, leaves of doors and panes.
     */
    @Tag("manual")
    @Test
    void everyOpenFaceIsAWayBetweenBlocks() {
        SplittableRandom r = new SplittableRandom(11);
        for (double solid : new double[]{0.35, 0.55, 0.7}) {
            short[] map = new short[128 * 128 * 128];
            BlockWorld w = new BlockWorld((x, y, z) -> (x | y | z) < 0 || x > 127 || y > 127 || z > 127 ? STONE : map[(y * 128 + z) * 128 + x],
                    (x, y, z) -> (x | y | z) < 0 || x > 7 || y > 7 || z > 7 ? new int[]{-1, -1, -1} : new int[]{x, y, z});
            short[] odd = {holding(w.table, 0)[0], holding(w.table, 0)[2], holding(w.table, 1)[1], holding(w.table, 2)[2],
                    w.table.id(GasShape.of(new double[][]{box(0, 0, 0, 16, 8, 16)}))};
            for (int i = 0; i < map.length; i++) map[i] = r.nextDouble() < solid ? STONE : r.nextInt(3) == 0 ? odd[r.nextInt(odd.length)] : AIR;
            int[] body = bodies(w);
            for (int level = solid < 0.5 ? 0 : 1; level < LEVELS; level++) {
                BlockWorld.Grid g = w.grid(level);
                int open = 0;
                int[] step = {1, g.n, g.n * g.m}, side = {g.n, g.m, g.n}, queue = new int[g.size()];
                boolean[] seen = new boolean[queue.length];
                for (int from = 0; from < queue.length; from++) {
                    if (seen[from]) continue;
                    seen[from] = true;
                    int head = 0, tail = 0;
                    queue[tail++] = from;
                    Set<Integer> common = null;
                    while (head < tail) {
                        int c = queue[head++];
                        int[] p = g.place(c);
                        for (int d = 0; d < 6; d++) {
                            int axis = d >> 1, up = d & 1, to = up == 1 ? c + step[axis] : c - step[axis];
                            if (p[axis] == (up == 1 ? side[axis] - 1 : 0)) continue;
                            if (g.at(axis, p[0] + (axis == 0 ? up : 0), p[1] + (axis == 1 ? up : 0), p[2] + (axis == 2 ? up : 0)) == 0) continue;
                            open++;
                            if (!seen[to]) seen[queue[tail++] = to] = true;
                        }
                        if (tail == 1) break;
                        if (common == null) common = in(body, p, g);
                        else common.retainAll(in(body, p, g));
                        assertFalse(common.isEmpty(), "level " + level + " cell " + Arrays.toString(p));
                    }
                }
                if (solid < 0.5 && level < 5) assertTrue(open > 0, "level " + level + " has open faces");
            }
        }
    }

    private static Set<Integer> in(int[] body, int[] cell, BlockWorld.Grid g) {
        Set<Integer> out = new HashSet<>();
        for (int y = (int) (cell[1] * g.h); y < Math.min(128, (cell[1] + 1) * g.h); y++)
            for (int z = (int) (cell[2] * g.w); z < Math.min(128, (cell[2] + 1) * g.w); z++)
                for (int x = (int) (cell[0] * g.w); x < Math.min(128, (cell[0] + 1) * g.w); x++) if (body[(y * 128 + z) * 128 + x] != 0) out.add(body[(y * 128 + z) * 128 + x]);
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

    /** A house with a door leaf: shut it is sealed, open gas comes in; its room counts as no air of a cell that also holds street. */
    @Tag("manual")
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
                for (int level = shift == 1 ? 0 : 1; level < 4; level++) {
                    BlockWorld.Grid g = w.grid(level);
                    boolean inside = g.reach(0, g.m - 1, 0)[g.index((int) ((x0 + 7) / g.w), (int) (20 / g.h), (int) ((z0 + 6) / g.w))];
                    assertEquals(open, inside, "door " + (open ? "open" : "shut") + ", level " + level + ", shift " + shift);
                }
                // a cell of 64 × 16 over the whole house: its air without the room is 247, with it 252
                if (!open) assertEquals(245, at(w.brick(7, 0, 0, 0), 3, 0, 1, 0), 2, "the shut room is not the street's air");
            }
        }
    }

    /** A shut room of 6 blocks inside a flat cell of 16 that is mostly street: its own cell of 8 is marked as apart, no other is. */
    @Test
    void aShutRoomIsMarkedAsApart() {
        for (boolean door : new boolean[]{false, true}) {
            BlockWorld w = new BlockWorld((x, y, z) -> y < 16 || x >= 33 && x < 41 && y < 24 && z >= 33 && z < 41
                    && !(x > 33 && x < 40 && y > 16 && y < 23 && z > 33 && z < 40) && !(door && x == 40 && y == 17 && z == 35) ? STONE : AIR);
            BlockWorld.Grid g = w.grid(4);
            int room = g.at(3, 4, 2, 4), street = g.at(3, 5, 2, 5);
            assertTrue(room > 0, "the room's own cell");
            assertEquals(door ? 1 : 0, room & 1, "door " + door);
            assertEquals(1, street & 1, "street");
            assertEquals(1, w.grid(3).at(3, 9, 5, 9) & 1, "a cell inside the room belongs to the room's cell");
        }
    }

    /** A 7 × 7 pit 5 deep in flat ground: gas gets to its floor from above and not through its walls. */
    @Tag("manual")
    @Test
    void pitIsOpenFromAbove() {
        BlockWorld w = new BlockWorld((x, y, z) -> y >= 64 || x >= 40 && x < 47 && z >= 40 && z < 47 && y >= 59 ? AIR : STONE);
        for (int level = 0; level < 4; level++) {
            BlockWorld.Grid g = w.grid(level);
            int x = (int) (43 / g.w), y = (int) (61 / g.h);
            assertTrue(g.reach(0, g.m - 1, 0)[g.index(x, y, x)], "reached at level " + level);
            assertTrue(g.at(1, x, (int) (64 / g.h), x) > 0, "open upward");
            assertEquals(0, g.at(0, (int) (40 / g.w), y, x), "wall");
            assertEquals(0, g.at(1, x, (int) (59 / g.h), x), "floor");
            assertEquals(0, g.at(3, 0, y, 0), "solid ground beside it");
        }
    }

    /** A floor of bottom slabs shuts downward at once and leaves half of its layer at the sides. */
    @Tag("manual")
    @Test
    void slabsKeepTheirHalf() {
        short[] slab = new short[1];
        BlockWorld w = new BlockWorld((x, y, z) -> y < 0 ? STONE : y == 0 ? slab[0] : AIR);
        slab[0] = w.table.id(GasShape.of(new double[][]{box(0, 0, 0, 16, 8, 16)}));
        for (int level = 1; level < LEVELS; level++) {
            byte[] b = w.brick(level, 0, 0, 0);
            double h = GasLevels.cell(level, true) / 2.0;
            assertEquals(255 * (h - 0.5) / h, at(b, 0, 3, 0, 3), 1.01, "side of the lowest cell, level " + level);
            assertEquals(255 * (h - 0.5) / h, at(b, 3, 3, 0, 3), 2.01, "its air");
            assertEquals(0, at(b, 1, 3, 0, 3), "floor");
            assertEquals(255, at(b, 1, 3, 1, 3), "upward");
        }
        byte[] halves = w.brick(0, 0, 0, 0);
        assertEquals(128, at(halves, 3, 3, 0, 3), 1, "half cells take their block's air");
        assertEquals(0, at(halves, 1, 3, 1, 3), "and nothing passes up through the slab");
        assertEquals(128, at(halves, 0, 3, 0, 3));
        assertEquals(128, at(halves, 0, 4, 1, 3), "along the block's middle too");
    }

    /** Neighbouring bricks agree: the apron is what the neighbour has inside. */
    @Test
    void apronsAreTheNeighboursCells() {
        BlockWorld w = town();
        for (int level = 0; level < LEVELS; level++) {
            int by = Math.floorDiv(50, 8 * GasLevels.cell(level, true));
            byte[] b = w.brick(level, 1, by, 1), left = w.brick(level, 0, by, 1), below = w.brick(level, 1, by - 1, 1), corner = w.brick(level, 2, by + 1, 2);
            for (int i = 0; i < 16; i++)
                for (int j = 0; j < 16; j++)
                    for (int what = 0; what < 4; what++) {
                        assertEquals(at(left, what, 15, i, j), at(b, what, -1, i, j), "level " + level);
                        assertEquals(at(below, what, i, 15, j), at(b, what, i, -1, j), "level " + level);
                        assertEquals(at(corner, what, 0, 0, 0), at(b, what, 16, 16, 16), "level " + level);
                    }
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
            // the same 128 × 128 blocks over and over: coarse bricks reach over a thousand
        }, (x, y, z) -> new int[]{x & 7, Math.clamp(y, -1, 8), z & 7});
    }
}
