package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Dust;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.*;

/** Under the Nether's roof and deep underground every brick is solid: the rehearsal had none there, so its programs never ran and the first strike waited for them. */
class MatterWarmTest {
    private static final MatterBlocks ROCK = new MatterBlocks() {
        @Override public float height(float x, float z) { return 127; }
        @Override public Dust kind(float x, float z) { return Dust.GREY; }
        @Override public boolean full(int x, int y, int z) { return true; }
        @Override public boolean solid(int level, int bx, int by, int bz) { return true; }
        @Override public boolean fill(int level, int bx, int by, int bz, ByteBuffer out) { for (int i = 0; i < out.capacity(); i++) out.put(i, (byte) 0); return false; }
    };

    @Test
    void theRehearsalHasBricksInsideRock() {
        assertNull(new MatterGrid(64, ROCK).make(0, 0, 0, 0));
        MatterBlocks open = new MatterWarm.Meadow(ROCK, 30);
        assertNotNull(new MatterGrid(64, open).make(0, 0, 0, 0));
        assertEquals(30, open.height(5, 5));
        ByteBuffer cells = ByteBuffer.allocateDirect(18 * 18 * 18 * 4); assertTrue(open.fill(0, 0, 0, 0, cells));
        for (int i = 0; i < 18 * 18 * 18; i++) assertEquals(-1, cells.getInt(4 * i));
    }
}
