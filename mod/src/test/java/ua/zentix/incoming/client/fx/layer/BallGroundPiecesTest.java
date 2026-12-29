package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import java.util.BitSet;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the card gets of the height maps ({@link BallGround}): every changed tile once, in few pieces. */
class BallGroundPiecesTest {
    @Test
    void everyTileOnceAndNoOther() {
        Random r = new Random(5);
        for (int most : new int[]{1, 7, 256}) for (double share : new double[]{.02, .3, .9, 1}) {
            BitSet tiles = new BitSet();
            for (int i = 0; i < 64 * 64; i++) if (r.nextDouble() < share) tiles.set(i);
            BitSet was = (BitSet) tiles.clone(), got = new BitSet();
            int[] all = BallGround.pieces(tiles, 64, most);
            for (int k = 0; k < all.length; k += 4) {
                assertTrue(all[k] + all[k + 2] <= 64 && all[k + 1] + all[k + 3] <= 64 && all[k + 2] * all[k + 3] <= most);
                for (int z = 0; z < all[k + 3]; z++) for (int x = 0; x < all[k + 2]; x++) {
                    int i = (all[k + 1] + z) * 64 + all[k] + x;
                    assertTrue(!got.get(i), "twice");
                    got.set(i);
                }
            }
            assertEquals(was, got);
            assertTrue(tiles.isEmpty());
        }
        BitSet ring = new BitSet();
        for (int i = 0; i < 20; i++) { ring.set(10 * 64 + 10 + i); ring.set(29 * 64 + 10 + i); ring.set((10 + i) * 64 + 10); ring.set((10 + i) * 64 + 29); }
        assertEquals(4 * 4, BallGround.pieces(ring, 64, 256).length, "a ring round the eye is its four sides");
    }
}
