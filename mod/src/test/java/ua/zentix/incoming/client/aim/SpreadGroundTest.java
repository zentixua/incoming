package ua.zentix.incoming.client.aim;

import org.junit.jupiter.api.Test;

import java.nio.FloatBuffer;
import java.util.function.IntBinaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the zone in the sight lies on: poles and wires do not bear it, roofs and cliffs do, and unknown land is said to be so. */
class SpreadGroundTest {
    private static final long ALL = Long.MAX_VALUE / 4;

    private static SpreadGround.Source of(IntBinaryOperator top) {
        return (cx, cz, out) -> {
            for (int i = 0; i < 256; i++) out[i] = (short) top.applyAsInt(cx * 16 + (i & 15), cz * 16 + (i >> 4));
            return SpreadGround.Answer.READ;
        };
    }

    private static SpreadGround read(IntBinaryOperator top) {
        SpreadGround g = new SpreadGround();
        assertTrue(g.read(0, 0, 30, 100, ALL, of(top)));
        return g;
    }

    /** A power line: a pole a block wide every ten, a wire between them, a two-block trunk; across the borders of chunks as well. */
    @Test
    void polesWiresAndTrunksAreLookedThrough() {
        SpreadGround g = read((x, z) -> z == -1 ? (Math.floorMod(x, 10) == 0 ? 80 : 78) : x >= 15 && x < 17 && z >= 15 && z < 17 ? 75 : 64);
        for (int x = -60; x < 60; x++) assertEquals(64, g.at(x, -1), "under the wire at " + x);
        for (int x = 15; x < 17; x++) for (int z = 15; z < 17; z++) assertEquals(64, g.at(x, z), "trunk");
    }

    @Test
    void roofsKeepTheirCornersAndCliffsTheirBrows() {
        SpreadGround g = read((x, z) -> x >= -3 && x < 0 && z >= 14 && z < 19 ? 74 : x >= 20 ? 100 : 64);
        for (int x = -6; x < 6; x++) for (int z = 10; z < 24; z++) assertEquals(x >= -3 && x < 0 && z >= 14 && z < 19 ? 74 : 64, g.at(x, z), x + " " + z);
        for (int x = 16; x < 24; x++) assertEquals(x >= 20 ? 100 : 64, g.at(x, 5));
    }

    /** Far land comes later: until it is there the map is not whole and the circle over it not known, however often it was asked for, and it is asked for again at the next tick. */
    @Test
    void groundStillOnItsWayIsNotKnownGround() {
        SpreadGround g = new SpreadGround();
        boolean[] here = {false};
        SpreadGround.Source land = (cx, cz, out) -> {
            boolean far = cx >= 2;
            java.util.Arrays.fill(out, (short) (far && !here[0] ? SpreadGround.UNKNOWN : 64));
            return !far || here[0] ? SpreadGround.Answer.READ : cx < 5 ? SpreadGround.Answer.WAITED : SpreadGround.Answer.BEYOND;
        };
        for (int t = 100; t < 103; t++) g.read(0, 0, 40, t, ALL, land);
        assertFalse(g.complete());
        assertFalse(g.known(0, 0, 40));
        assertTrue(g.known(0, 0, 30), "a circle on read ground alone");
        here[0] = true;
        assertTrue(g.read(0, 0, 40, 103, ALL, land));
        assertTrue(g.complete());
        assertTrue(g.known(0, 0, 40));
        assertEquals(64, g.at(40, 0));
    }

    /** What nobody has asked for round the zone does not hold it back, but is no known ground when the sight comes there. */
    @Test
    void groundBeyondWhatIsReadIsNotWaitedForAndNotKnown() {
        SpreadGround g = new SpreadGround();
        SpreadGround.Source land = (cx, cz, out) -> {
            java.util.Arrays.fill(out, (short) (cx < 4 ? 64 : SpreadGround.UNKNOWN));
            return cx < 4 ? SpreadGround.Answer.READ : SpreadGround.Answer.BEYOND;
        };
        g.read(0, 0, 40, 100, ALL, land);
        assertTrue(g.complete());
        assertTrue(g.known(0, 0, 40));
        g.read(40, 0, 40, 101, ALL, land);
        assertFalse(g.known(40, 0, 40));
    }

    /** The land's own steps stay: a ridge one block high and wide is ground. */
    @Test
    void aStepOfTheLandIsGround() {
        SpreadGround g = read((x, z) -> x == 7 ? 65 : 64);
        assertEquals(65, g.at(7, 7));
    }

    @Test
    void unknownLandIsSaidToBeSoAndDoesNotSpoilItsNeighbours() {
        SpreadGround g = read((x, z) -> x >= 16 ? SpreadGround.UNKNOWN : 64);
        assertEquals(64, g.at(15, 3));
        assertEquals(SpreadGround.UNKNOWN, g.at(16, 3));
    }

    /** The coarse map is never lower than a column under it, or the ray would pass through a house. */
    @Test
    void theCoarseMapStandsOverTheFineOne() {
        SpreadGround g = read((x, z) -> x == 40 && z == 40 ? SpreadGround.UNKNOWN : 60 + Math.floorMod(x * 7 + z * 13, 23) + (x > 20 ? 30 : 0));
        int side = g.side(), wide = side / SpreadGround.COARSE;
        FloatBuffer fine = FloatBuffer.allocate(side * side), coarse = FloatBuffer.allocate(wide * wide);
        g.lay(fine, coarse);
        for (int z = 0; z < side; z++)
            for (int x = 0; x < side; x++) {
                assertEquals(g.at(g.fromX() * 16 + x, g.fromZ() * 16 + z), fine.get(z * side + x));
                assertTrue(coarse.get(z / SpreadGround.COARSE * wide + x / SpreadGround.COARSE) >= fine.get(z * side + x));
            }
        int cell = (40 - g.fromZ() * 16) / SpreadGround.COARSE * wide + (40 - g.fromX() * 16) / SpreadGround.COARSE;
        assertTrue(coarse.get(cell) > 32000, "a cell with an unknown column stops the ray");
    }

    /** With no time at all a chunk is read a call, the middle first; a map that did not change is not laid again; a block put later is seen. */
    @Test
    void readsTheMiddleFirstAndOnlyWhatChangedLater() {
        SpreadGround g = new SpreadGround();
        int[] top = {64};
        SpreadGround.Source land = of((x, z) -> top[0]);
        assertTrue(g.read(8, 8, 1, 100, 0, land));
        assertEquals(64, g.at(8, 8));
        assertEquals(SpreadGround.UNKNOWN, g.at(24, 8));
        g.read(8, 8, 1, 100, ALL, land);
        assertEquals(64, g.at(24, 8));
        assertFalse(g.read(8, 8, 1, 101, ALL, land));
        assertFalse(g.read(8, 8, 1, 200, ALL, land), "the same land read again");
        top[0] = 70;
        assertFalse(g.read(8, 8, 1, 201, ALL, land), "fresh enough");
        assertTrue(g.read(8, 8, 1, 300, ALL, land));
        assertEquals(70, g.at(8, 8));
    }

    /** With time for one chunk a call the outermost still have their turn: far tops are known late, and the zone's edge is there. */
    @Test
    void theFarChunksAreReadAgainToo() {
        SpreadGround g = new SpreadGround();
        int[] top = {SpreadGround.UNKNOWN};
        SpreadGround.Source land = of((x, z) -> top[0]);
        g.read(8, 8, 150, 100, ALL, land);
        assertTrue(g.complete());
        top[0] = 64;
        int side = g.side() / 16;
        for (int n = 0; n < side * side; n++) g.read(8, 8, 150, 130 + n / 3, 0, land);
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) assertEquals(64, g.at((g.fromX() + x) * 16, (g.fromZ() + z) * 16), x + " " + z);
    }
}
