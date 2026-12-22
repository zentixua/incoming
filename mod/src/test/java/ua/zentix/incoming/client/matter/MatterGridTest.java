package ua.zentix.incoming.client.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.source.Ground;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Where a strike stands on the ground there are cells of every size, whatever the ground's height. */
class MatterGridTest {
    private static MatterGrid grid(int ground) {
        return new MatterGrid(512, new MatterBlocks() {
            @Override public float height(float x, float z) { return ground; }
            @Override public Ground kind(float x, float z) { return Ground.TURF; }
            @Override public boolean solid(int level, int bx, int by, int bz) { return GameBlocks.under((int) ((by + 1) * MatterGrid.UP[level] * 16), ground); }
            @Override public void fill(int level, int bx, int by, int bz, ByteBuffer out) {}
            @Override public boolean full(int x, int y, int z) { return y < ground; }
        });
    }

    /** A house of blocks one thick, 9 m high, over ground at 64, none of it read yet: the room is air, its walls and roof hold. */
    @Test
    void aRoomNotReadYetIsOpenInside() {
        GameBlocks.Open open = (x, y, z) -> y >= 64 && !(Math.max(Math.abs(x), Math.abs(z)) == 5 && y < 73 || Math.max(Math.abs(x), Math.abs(z)) <= 5 && y == 72);
        java.util.function.IntBinaryOperator top = (x, z) -> Math.max(Math.abs(x), Math.abs(z)) <= 5 ? 73 : 64;
        ByteBuffer bare = ByteBuffer.allocate(18 * 18 * 18 * 4), out = ByteBuffer.allocate(18 * 18 * 18 * 4);
        GameBlocks.estimate(0, 0, 8, 0, top, null, bare); GameBlocks.estimate(0, 0, 8, 0, top, open, out);
        assertEquals(0, air(bare, 2, 4, 2)); assertEquals(255, air(out, 2, 4, 2));
        assertEquals(255, out.get(at(2, 4, 2)) & 255, "from cell to cell in the room");
        assertEquals(0, air(out, 10, 4, 2), "the wall"); assertEquals(0, out.get(at(10, 4, 2)) & 255, "nothing passes it");
        assertEquals(0, air(out, 2, 16, 2), "the roof"); assertEquals(0, out.get(at(2, 0, 2) + 1) & 255, "the floor");
        assertEquals(255, air(out, 14, 4, 2), "the street");
    }

    private static int at(int x, int y, int z) { return (((z + 1) * 18 + y + 1) * 18 + x + 1) * 4; }
    private static int air(ByteBuffer b, int x, int y, int z) { return b.get(at(x, y, z) + 3) & 255; }

    /** Ground at 64 to 87, the usual, stands just over a brick of 4 m cells. */
    @Test
    void theSurfaceHasFineCellsAtAnyHeight() {
        for (int ground = -60; ground <= 320; ground++) for (int level = 0; level < 3; level++) {
            int y = Math.floorDiv(ground, (int) (MatterGrid.UP[level] * 16));
            for (int x = -1; x <= 0; x++) for (int z = -1; z <= 0; z++) assertNotNull(grid(ground).make(level, x, y, z), "level " + level + " at " + ground);
        }
    }
}
