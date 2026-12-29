package ua.zentix.destruction.client.sweep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ua.zentix.destruction.client.sweep.FarSides.Kind;
import ua.zentix.destruction.client.sweep.FarSides.Quad;

/** Pieces that stand in the place of a far picture: the light, the windows and the edges that picture had. */
class FarCutTest {
    private static BlockState wall, window, air;
    private static Map<BlockState, FarSides> looks;

    @BeforeAll
    static void blocks() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        wall = Blocks.BRICKS.defaultBlockState();
        window = Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState();
        air = Blocks.AIR.defaultBlockState();
        looks = Map.of(wall, new FarSides(FarSides.sides(cube(0xFF996559), Kind.SOLID), true, false, false, 0, -1),
                window, new FarSides(FarSides.sides(cube(0x7F6699D8), Kind.SHEER), true, true, false, 0, -1), air, new FarSides(new FarSides.Side[6], false, false, false, 0, -1));
    }

    private static List<Quad> cube(int argb) {
        List<Quad> out = new ArrayList<>();
        float[][] all = {{0, 0, 1, 0, 0, 0, 1, 0, 0, 1, 0, 1}, {0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0}, {1, 1, 0, 1, 0, 0, 0, 0, 0, 0, 1, 0},
                {0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1, 1}, {0, 1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1}, {1, 1, 1, 1, 0, 1, 1, 0, 0, 1, 1, 0}};
        for (float[] c : all) out.add(new Quad(c, new float[8], (u, v) -> argb, false));
        return out;
    }

    /** A wall of eight by eight cells of two blocks with a window of one cell, open to the south; behind it the ground of a room. */
    private static List<int[]> south(int grain, boolean glazed) {
        return south(grain, glazed, true);
    }

    private static List<int[]> south(int grain, boolean glazed, boolean far) {
        Cells c = new Cells(0, 64, 0, 8, 8, 1, 2);
        c.far = far;
        for (int j = -1; j <= 8; j++) for (int k = -1; k <= 1; k++) for (int i = -1; i <= 8; i++) {
            boolean in = k == 0 && i >= 0 && j >= 0 && i < 8 && j < 8;
            c.set(i, j, k, !in ? air : glazed && i == 3 && j == 4 ? window : wall, 2, 15);
            if (in) c.take(i, j, k);
        }
        int[] cells = c.gone.stream().toArray();
        int[] out = Cut.sides(c, cells, new int[c.states.length], new int[c.states.length], new double[3], grain, white(c), looks::get, s -> 7, 0x12345678);
        List<int[]> south = new ArrayList<>();
        for (int o = 0; o < out.length; o += Cut.FACE) {
            int[] f = java.util.Arrays.copyOfRange(out, o, o + Cut.FACE);
            float[] a = corner(f, 0), b = corner(f, 1), d = corner(f, 3);
            // the way it looks: the corners run against the clock
            double nz = (b[0] - a[0]) * (d[1] - a[1]) - (b[1] - a[1]) * (d[0] - a[0]);
            if (Math.abs(a[2] - 2) < .02 && Math.abs(b[2] - 2) < .02 && Math.abs(d[2] - 2) < .02 && nz > 0) south.add(f);
        }
        return south;
    }

    private static int[] white(Cells c) {
        int[] t = new int[c.states.length];
        java.util.Arrays.fill(t, -1);
        return t;
    }

    private static float[] corner(int[] f, int n) {
        float[] out = new float[3];
        for (int k = 0; k < 3; k++) out[k] = (f[(n * 3 + k) / 2] >>> ((n * 3 + k) % 2) * 16 & 0xFFFF) / (k == 1 ? 128f : 256f) - 8;
        return out;
    }

    private static double area(int[] f) {
        float[] a = corner(f, 0), b = corner(f, 2);
        return Math.abs((a[0] - b[0]) * (a[1] - b[1]));
    }

    @Test
    void alikeSidesAreOneFace() {
        List<int[]> faces = south(4, false);
        assertEquals(1, faces.size());
        assertEquals(256, area(faces.getFirst()), 1);
        assertEquals(0x996559, faces.getFirst()[10] & 0xFFFFFF);
        assertEquals(Cut.SHADED | Cut.BACK, faces.getFirst()[10] >>> 24, "its other side is gone once it flies, and it stands for that too");
        assertEquals(255, faces.getFirst()[15] >>> 16 & 255);
        assertEquals(7, faces.getFirst()[15] & 0xFFFF);
    }

    /** Voxy looks the light up in the middle of its place in the picture of light, 8 more than the game's own corner of it: a side in the sun was darker by a twentieth. */
    @Test
    void lightIsThatOfTheOpenCell() {
        assertEquals((2 * 16 + 8 | 15 * 16 + 8 << 8) * 0x10001, south(4, false).getFirst()[12]);
        assertEquals((2 * 16 | 15 * 16 << 8) * 0x10001, south(4, false, false).getFirst()[12], "where the game drew it, the game's");
    }

    /** Cut in cells of eight blocks a window of two was gone from the house while it stood. */
    @Test
    void aWindowSmallerThanAPieceStays() {
        List<int[]> faces = south(8, true);
        assertTrue(faces.size() > 1 && faces.size() <= 5, "wall round a hole: " + faces.size());
        int[] glass = faces.stream().filter(f -> (f[15] & Cut.SHEER) != 0).findFirst().orElseThrow();
        assertEquals(4, area(glass), .1);
        assertEquals(0x6699D8, glass[10] & 0xFFFFFF, "blue");
        assertEquals(127, glass[15] >>> 16 & 255);
        assertEquals(256, faces.stream().mapToDouble(FarCutTest::area).sum(), 1.5);
    }

    /** Of a pane in a front the side one sees stays, whatever its own light, and the one towards the room goes; as the house comes apart both go. */
    @Test
    void aPaneKeepsTheSideOneSees() {
        Cells c = new Cells(0, 64, 0, 1, 1, 1, 2);
        c.far = true;
        for (int k = -1; k <= 1; k++) for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) c.set(i, j, k, i == 0 && j == 0 && k == 0 ? window : i == 0 && j == 0 ? air : wall, 0, k == 1 ? 15 : k == 0 ? 14 : 9);
        c.take(0, 0, 0);
        int[] out = Cut.sides(c, c.gone.stream().toArray(), new int[c.states.length], new int[c.states.length], new double[3], 4, white(c), looks::get, s -> 7, 0);
        int fronts = 0;
        for (int o = 0; o < out.length; o += Cut.FACE) {
            int[] f = java.util.Arrays.copyOfRange(out, o, o + Cut.FACE);
            float[] a = corner(f, 0), b = corner(f, 1), d = corner(f, 3);
            double nz = (b[0] - a[0]) * (d[1] - a[1]) - (b[1] - a[1]) * (d[0] - a[0]);
            if (Math.abs(nz) < .1) continue;
            assertTrue(nz > 0, "the side towards the room");
            assertTrue((f[10] >>> 24 & Cut.STANDS) != 0, "glass still in a wall that has come apart");
            fronts++;
        }
        assertEquals(1, fronts);
    }

    /** A box with an odd number of layers in larger cells: the air over its roof was dark, and the roof black. */
    @Test
    void aRoofIsLitInLargerCells() {
        for (int high = 1; high < 12; high++) {
            Cells c = new Cells(0, 64, 0, 16, high, 16, 1);
            for (int j = -1; j <= high; j++) for (int k = -1; k <= 16; k++) for (int i = -1; i <= 16; i++) {
                c.set(i, j, k, j >= 0 && j < high ? wall : air, 0, j == high ? 15 : 0);
                if (j >= 0 && j < high && i >= 0 && k >= 0 && i < 16 && k < 16) c.take(i, j, k);
            }
            for (int size = 2; size <= 16; size *= 2) {
                c = c.coarser();
                assertEquals(15, c.light[c.at(0, c.ny, 0)] >> 4 & 15, high + " layers in cells of " + size);
            }
        }
    }

    /** A brick wall with white floors has the colour of both from afar, in light, not that of the block on top. */
    @Test
    void largerCellsHaveTheMeanColour() {
        BlockState white = Blocks.WHITE_CONCRETE.defaultBlockState();
        FarSides[] of = new FarSides[4 * 4 * 4];
        FarSides pale = new FarSides(FarSides.sides(cube(0xFFD0D0D0), Kind.SOLID), true, false, false, 0, -1);
        Cells c = new Cells(0, 64, 0, 2, 2, 2, 1);
        for (int j = 0; j < 2; j++) for (int k = 0; k < 2; k++) for (int i = 0; i < 2; i++) {
            c.set(i, j, k, j == 1 ? white : wall, 0, 15);
            c.take(i, j, k);
            of[c.at(i, j, k)] = j == 1 ? pale : looks.get(wall);
        }
        Cells wide = c.coarser();
        int[][] mean = Cut.means(c, wide, of, white(c));
        int south = mean[3][wide.at(0, 0, 0)] >> 16 & 255, up = mean[1][wide.at(0, 0, 0)] >> 16 & 255;
        assertEquals(FarSides.number((FarSides.light(0x99) + FarSides.light(0xD0)) / 2), south, 1);
        assertEquals(0xD0, up, 1);
    }

    /** A front of glass in large cells is a wall of its colour: it does not go with the first blow, and neither of its sides is missing. */
    @Test
    void aGlassFrontInLargeCellsFallsAsAWall() {
        Cells c = new Cells(0, 64, 0, 1, 1, 1, 4);
        c.far = true;
        for (int k = -1; k <= 1; k++) for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) c.set(i, j, k, i == 0 && j == 0 && k == 0 ? window : air, 0, k == 1 ? 15 : 9);
        c.take(0, 0, 0);
        c.mean = new int[6][c.states.length];
        for (int[] side : c.mean) java.util.Arrays.fill(side, 0xFF6699D8);
        int[] out = Cut.sides(c, c.gone.stream().toArray(), new int[c.states.length], new int[c.states.length], new double[3], 4, white(c), looks::get, s -> 7, 0);
        assertEquals(6, out.length / Cut.FACE);
        int left = 0;
        for (int o = 0; o < out.length; o += Cut.FACE) {
            assertEquals(0, out[o + 15] & Cut.SHEER);
            if ((out[o + 10] >>> 24 & Cut.STANDS) == 0) left++;
        }
        assertEquals(3, left, "one of each two sides goes on as both");
    }

    /** The game's own renderer draws a pane from afar whole, for its smaller textures are nowhere less than a tenth opaque; full glass has none, and Voxy lets through what the holes do. */
    @Test
    void aPaneIsAsWholeAsItWasDrawn() {
        for (boolean far : new boolean[] {false, true}) for (boolean mipped : new boolean[] {false, true}) {
            Cells c = new Cells(0, 64, 0, 1, 1, 1, 1);
            c.far = far;
            for (int j = -1; j <= 1; j++) for (int k = -1; k <= 1; k++) for (int i = -1; i <= 1; i++) c.set(i, j, k, i == 0 && j == 0 && k == 0 ? window : air, 0, 15);
            c.take(0, 0, 0);
            List<Quad> holes = new ArrayList<>();
            for (Quad q : cube(0)) holes.add(new Quad(q.corners(), new float[] {0, 0, 0, 1, 1, 1, 1, 0}, (u, v) -> Math.abs(u - .5f) > .4f || Math.abs(v - .5f) > .4f ? -1 : 0, false));
            FarSides glass = new FarSides(FarSides.sides(holes, Kind.CUTOUT), true, false, false, 0, -1, !mipped, mipped);
            int[] out = Cut.sides(c, c.gone.stream().toArray(), new int[c.states.length], new int[c.states.length], new double[3], 2, white(c), s -> s == window ? glass : looks.get(s), s -> 7, 0);
            int alpha = out[15] >>> 16 & 255;
            if (mipped && !far) assertEquals(255, alpha);
            else assertEquals(.36 * 255, alpha, 25, "far " + far + " mipped " + mipped);
        }
    }

    /** A front of glass in large cells is a wall to the wind too, or it was off long before the walls beside it. */
    @Test
    void aGlassFrontInLargeCellsWeighsAsAWall() {
        Cells c = new Cells(0, 64, 0, 1, 1, 1, 4);
        c.set(0, 0, 0, window, 0, 15);
        float pane = Cut.catches(c, c.at(0, 0, 0));
        c.mean = new int[6][c.states.length];
        float front = Cut.catches(c, c.at(0, 0, 0));
        c.set(0, 0, 0, wall, 0, 15);
        assertEquals(Cut.catches(c, c.at(0, 0, 0)), front);
        assertTrue(pane > 10 * front);
    }

    /** What Voxy drew stays so in larger cells, or a thin pane counted as whole there. */
    @Test
    void largerCellsKeepWhoDrewThem() {
        Cells c = new Cells(0, 64, 0, 4, 4, 4, 1);
        assertTrue(!c.coarser().far);
        c.far = true;
        assertTrue(c.coarser().far && c.coarser().coarser().far);
    }

    /** Trees in large cells turn brown with the flash as those near by do: their faces are known, and their colour follows the biome's by the share it has in them. */
    @Test
    void crownsInLargeCellsFollowTheBiome() {
        List<Quad> grown = new ArrayList<>();
        for (Quad q : cube(0xFF808080)) grown.add(new Quad(q.corners(), q.uv(), q.texels(), true));
        FarSides leaves = new FarSides(FarSides.sides(grown, Kind.SOLID), true, false, false, 0, 0);
        for (boolean far : new boolean[] {false, true}) {
            Cells c = new Cells(0, 64, 0, 1, 1, 1, 4);
            c.far = far;
            for (int j = -1; j <= 1; j++) for (int k = -1; k <= 1; k++) for (int i = -1; i <= 1; i++) c.set(i, j, k, i == 0 && j == 0 && k == 0 ? window : air, 0, 15);
            c.take(0, 0, 0);
            c.mean = new int[6][c.states.length];
            for (int[] side : c.mean) java.util.Arrays.fill(side, 0xFF204010);
            int[] green = new int[c.states.length];
            java.util.Arrays.fill(green, 0x40A020);
            Cut.Tints t = new Cut.Tints();
            int[] out = Cut.sides(c, c.gone.stream().toArray(), new int[c.states.length], new int[c.states.length], new double[3], 4, green, s -> s == window ? leaves : looks.get(s), s -> 7, 0, t);
            assertEquals(6, out.length / Cut.FACE);
            assertEquals(far ? 0 : 6, t.faces.size(), "what Voxy draws learns it with the ruins");
            if (far) continue;
            assertEquals(0x204010, t.colour(0, 0x40A020), "the same colour, the same face");
            int brown = t.colour(0, 0x805010);
            assertEquals(0x40, brown >> 16 & 255, 2);
            assertEquals(0x20, brown >> 8 & 255, 2);
            assertEquals(0x08, brown & 255, 2);
        }
    }

    /** Joined up or not, cut into whatever pieces, no side of a house is lost and none is drawn twice. */
    @Test
    void everyOpenSideIsCovered() {
        for (boolean far : new boolean[] {true, false}) for (int grain : new int[] {1, 2, 4}) {
            java.util.Random r = new java.util.Random(7);
            Cells c = new Cells(0, 64, 0, 16, 24, 16, 1);
            c.far = far;
            for (int j = 0; j < 24; j++) for (int k = 0; k < 16; k++) for (int i = 0; i < 16; i++) {
                boolean shell = i == 0 || i == 15 || k == 0 || k == 15 || j % 4 == 3;
                if (!shell || r.nextInt(9) == 0) continue;
                c.set(i, j, k, j % 4 == 1 && i % 4 == 2 ? window : wall, 0, r.nextInt(3) + 13);
                if (r.nextInt(12) > 0) c.take(i, j, k);
            }
            int[] cells = c.gone.stream().toArray(), slab = new int[c.states.length], piece = new int[c.states.length];
            for (int a : cells) piece[a] = (slab[a] = r.nextInt(2)) * 40 + a % 40;
            double open = 0;
            for (int a : cells) for (int step : new int[] {1, -1, 18, -18, 18 * 18, -18 * 18}) {
                BlockState b = c.states[a + step];
                // glass a few pixels large has no side towards the darker
                if (b != wall && !(grain > 1 && c.states[a] == window && (c.light[a + step] >> 4 & 15) < (c.light[a - step] >> 4 & 15))) open++;
            }
            int[] out = Cut.sides(c, cells, slab, piece, new double[3 * 80], grain, white(c), looks::get, s -> 7, 0);
            double covered = 0;
            for (int o = 0; o < out.length; o += Cut.FACE) {
                if ((out[o + 10] >>> 24 & (Cut.IN_SLAB | Cut.IN_PIECE)) != 0) continue;
                int[] f = java.util.Arrays.copyOfRange(out, o, o + Cut.FACE);
                float[] a = corner(f, 0), b = corner(f, 1), d = corner(f, 3);
                double x = 0, y = 0;
                for (int k = 0; k < 3; k++) {
                    x += Math.abs(b[k] - a[k]);
                    y += Math.abs(d[k] - a[k]);
                }
                covered += Math.round(x) * Math.round(y);
            }
            assertEquals(open, covered, "far " + far + " grain " + grain);
        }
    }
}
