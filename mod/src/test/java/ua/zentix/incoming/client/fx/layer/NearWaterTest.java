package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NearWaterTest {
    /** A chunk keeps its tile wherever the player stands, and the shader finds it by the block's own coordinate. */
    @Test
    void aTileIsTheChunksOwn() {
        for (int centre : new int[]{-100, -33, -1, 0, 7, 31, 1000}) {
            for (int i = 0; i < NearWater.SIDE; i++) {
                int c = NearWater.chunk(i, centre);
                assertEquals(i, Math.floorMod(c, NearWater.SIDE));
                assertTrue(c >= centre - NearWater.SIDE / 2 && c < centre + NearWater.SIDE / 2);
                assertEquals(16 * i + 3.5f, NearWater.place(16 * c + 3.5), 0);
            }
        }
    }
}
