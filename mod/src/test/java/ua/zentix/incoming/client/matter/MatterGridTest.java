package ua.zentix.incoming.client.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.source.Ground;

import java.nio.ByteBuffer;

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

    /** Ground at 64 to 87, the usual, stands just over a brick of 4 m cells. */
    @Test
    void theSurfaceHasFineCellsAtAnyHeight() {
        for (int ground = -60; ground <= 320; ground++) for (int level = 0; level < 3; level++) {
            int y = Math.floorDiv(ground, (int) (MatterGrid.UP[level] * 16));
            for (int x = -1; x <= 0; x++) for (int z = -1; z <= 0; z++) assertNotNull(grid(ground).make(level, x, y, z), "level " + level + " at " + ground);
        }
    }
}
