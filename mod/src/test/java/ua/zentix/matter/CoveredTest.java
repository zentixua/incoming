package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;

import java.nio.ByteBuffer;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The wave of a blast under ground takes nothing off the land over it. */
class CoveredTest {
    interface Full { boolean at(int x, int y, int z); }

    /** Ground up to {@code top} with a hollow in it, a house over it; the first surface is that of the blocks. */
    private static MatterBlocks blocks(int top, Full full) {
        return new MatterBlocks() {
            @Override public float height(float x, float z) { int bx = (int) Math.floor(x), bz = (int) Math.floor(z), y = top + 40; while (y > -80 && !full.at(bx, y - 1, bz)) y--; return y; }
            @Override public Dust kind(float x, float z) { return Dust.EARTH; }
            @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
            @Override public boolean fill(int level, int bx, int by, int bz, ByteBuffer out) { return true; }
            @Override public boolean full(int x, int y, int z) { return full.at(x, y, z); }
        };
    }

    private static boolean in(int v, int from, int size) { return v >= from && v < from + size; }

    /** A cave {@code size} wide, its floor at -{@code deep}, ceiling at -{@code rock}, with a hole {@code hole} wide over its middle. */
    private static MatterBlocks cave(int size, int deep, int rock, int hole) {
        return blocks(0, (x, y, z) -> y < 0 && !(in(x, -size / 2, size) && in(z, -size / 2, size) && y >= -deep && y < -rock) && !(in(x, -hole / 2, hole) && in(z, -hole / 2, hole) && y >= -rock));
    }

    private static double[] covered(MatterBlocks b, double x, double y, double z) { return b.covered(x, y, z, b.walls(x, y, z)); }

    /** Under a hole in the roof it is a cave still; a street, a yard, a pit, a field and the foot of a wall are none. */
    @Test
    void whatStandsUnderARoof() {
        for (int hole = 0; hole <= 3; hole++) for (int size : new int[]{5, 15, 40}) assertNotNull(covered(cave(size, 12, 4, hole), .5, -11.5, .5), "cave of " + size + ", hole of " + hole);
        assertNotNull(covered(cave(60, 60, 4, 0), .5, -59.5, .5), "a cavern whose walls are out of reach");
        assertNull(covered(blocks(0, (x, y, z) -> y < 0), .5, .5, .5), "a field"); assertNull(covered(blocks(0, (x, y, z) -> y < 0 || y < 20 && Math.abs(x) >= 5), .5, .5, .5), "a street");
        assertNull(covered(blocks(0, (x, y, z) -> y < 0 || y < 12 && (Math.abs(x) >= 6 || Math.abs(z) >= 6)), .5, .5, .5), "a yard"); assertNull(covered(blocks(0, (x, y, z) -> y < 0 && !(y >= -4 && Math.abs(x) < 3 && Math.abs(z) < 3)), .5, -3.5, .5), "a pit");
        assertNull(covered(blocks(0, (x, y, z) -> y < 0 || z < 0 && y < 12), .5, 1.5, .2), "the foot of a wall");
        assertNull(covered(blocks(0, (x, y, z) -> y < 0 || y == 8 && Math.abs(z) < 4), .5, .5, .5), "under a bridge");
    }


    /** What a charge's wave takes off the ground round it, m² of the map's cells. */
    private static double lifted(MatterBlocks b, double from, float side) {
        double[] r = {0, 60}, none = {0, 0}, one = {1, 1}; Front law = new Front(r, none, one, one, List.of(Dust.EARTH), new double[][]{one}, new double[][]{none}, new double[][]{none}, none, 1); double sum = 0;
        for (float x = -side; x < side; x++) for (float z = -side; z < side; z++) sum += Waves.patch(b, law, .5f, from, .5f, null, x + .5f, z + .5f, 1, Math.hypot(x, z), 0).fine();
        return sum;
    }

    /** Off the land over a shut cave the blast in it takes nothing, through a hole only what the hole shows, at the mouth of a tunnel what lies before it; in the open all as ever. */
    @Test
    void aBlastInACaveLiftsNothingOverIt() {
        double all = lifted(cave(5, 9, 4, 0), Double.NaN, 30), shut = lifted(cave(40, 12, 4, 0), -11, 30), hole = lifted(cave(40, 12, 4, 3), -11, 30);
        assertTrue(all > 3000, "in the open " + all); assertEquals(0, shut); assertTrue(hole > 0 && hole < all / 20, "through a hole " + hole + " of " + all);
        MatterBlocks hill = blocks(16, (x, y, z) -> y < 0 || y < 16 && z < 5 && !(Math.abs(x) <= 2 && y < 4)); double mouth = lifted(hill, .5, 30);
        assertTrue(mouth > hole && mouth < all / 2, "before a tunnel's mouth " + mouth + " of " + all);
    }
}
