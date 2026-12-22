package ua.zentix.incoming.client.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.source.Amounts;
import ua.zentix.incoming.client.matter.source.Emitter;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.Shape;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A burst in a room stays in it: its walls hold what would rise through them. */
class MatterBlocksTest {
    interface Full { boolean at(int x, int y, int z); }

    /** Ground under y = 0 and what {@code full} adds. */
    private static MatterBlocks blocks(Full full) {
        return new MatterBlocks() {
            @Override public float height(float x, float z) { return 0; }
            @Override public Ground kind(float x, float z) { return Ground.TURF; }
            @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
            @Override public boolean fill(int level, int bx, int by, int bz, ByteBuffer out) { return true; }
            @Override public boolean full(int x, int y, int z) { return y < 0 || full.at(x, y, z); }
        };
    }

    /** Air 9 × 9 × 4 blocks under a roof 8 m thick. */
    private static boolean room(int x, int y, int z) {
        return Math.abs(x) <= 6 && Math.abs(z) <= 6 && y < 12 && (Math.abs(x) > 4 || Math.abs(z) > 4 || y >= 4);
    }

    private static Release ball(double x, double y, double z) {
        return Release.of(Emitter.steady(Amounts.matter(10, 0, 0, 0), 0, 1, Shape.ball(x, y, z, 3), Ground.TURF, 0, 1), .5, 0, .5, 0, 1);
    }

    @Test
    void aRisingBallStaysUnderTheRoof() {
        Release r = ball(1, 20, 0).held(blocks(MatterBlocksTest::room), .5, 0, .5);
        assertTrue(r.y() > 2 && r.y() < 4, "at " + r.y());
        assertEquals(10, r.amounts().soot());
    }

    @Test
    void inTheOpenNothingMoves() {
        for (double[] p : new double[][] {{0, 20, 0}, {5, .1, 0}, {0, 0, 0}, {3, -.5, 0}}) {
            Release r = ball(p[0], p[1], p[2]);
            assertEquals(r, r.held(blocks((x, y, z) -> false), .5, 0, .5));
        }
    }

    /** The point of impact may lie a little inside the block it hit. */
    @Test
    void aBurstInTheFaceOfItsGroundIsFree() {
        Release r = ball(0, 20, 0);
        assertEquals(r, r.held(blocks((x, y, z) -> false), .5, -.02, .5));
    }

    /** The wall above a hole, a beam or an eave does not roof a cloud: the street is beside it. */
    @Test
    void whatStandsAloneAboveHoldsNothing() {
        Release r = ball(0, 20, 0);
        assertEquals(r, r.held(blocks((x, y, z) -> z == 0 && y >= 3), .5, 1.5, .5), "a wall with a hole");
        assertEquals(r, r.held(blocks((x, y, z) -> z == 0 && y == 3), .5, 0, .5), "a beam");
        assertTrue(r.held(blocks((x, y, z) -> y == 5 && Math.abs(x) < 20 && Math.abs(z) < 20), .5, 0, .5).y() < 5, "a hall");
    }

    @Test
    void doorsAndWindowsLeaveItABuilding() {
        assertEquals(MatterBlocks.WAYS, blocks(MatterBlocksTest::room).walls(.5, 0, .5));
        assertEquals(0, blocks((x, y, z) -> false).walls(.5, 0, .5));
        int door = blocks((x, y, z) -> room(x, y, z) && !(x > 4 && y < 2 && Math.abs(z) < 2)).walls(.5, 0, .5);
        assertTrue(door >= MatterBlocks.INSIDE && door < MatterBlocks.WAYS, "a door: " + door);
        assertTrue(blocks((x, y, z) -> z == 0).walls(.5, 0, 1.5) < MatterBlocks.INSIDE, "a house front");
        assertTrue(blocks((x, y, z) -> room(x, y, z) && y < 4).walls(.5, 0, .5) < MatterBlocks.INSIDE, "the roof is gone");
    }

    /** The place of impact may lie deep in a thin floor. */
    @Test
    void aBurstInTheFloorKnowsItsRoom() {
        for (double y : new double[]{-.02, -.55, -1.2}) assertEquals(MatterBlocks.WAYS, blocks(MatterBlocksTest::room).walls(.5, y, .5), "at " + y);
    }

    /** Gas waits behind closed walls and leaves whole when they break; nothing else is touched. */
    @Test
    void pentGasLeavesWithTheWalls() {
        Release r = ball(0, 1, 0).vented(30);
        List<Release> shut = new ArrayList<>(List.of(r)), open = new ArrayList<>(List.of(r));
        double pent = Release.indoors(shut, blocks(MatterBlocksTest::room), .5, 0, .5, 0);
        assertEquals(30, pent); assertEquals(0, shut.getFirst().amounts().gas()); assertEquals(10, shut.getFirst().amounts().soot()); assertTrue(shut.getFirst().roofed());
        assertEquals(0, Release.indoors(open, blocks((x, y, z) -> false), .5, 0, .5, pent));
        assertEquals(60, open.getFirst().amounts().gas()); assertFalse(open.getFirst().roofed());
    }
}
