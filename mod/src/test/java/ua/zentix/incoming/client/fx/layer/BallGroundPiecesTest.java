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
        for (int most : new int[]{1, 7, 256, 64 * 64}) for (double share : new double[]{.02, .3, .9, 1}) {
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

    /** Of a changed chunk each map reads again the texels in it, and no other: 256, 16 and one; before, 256 of each map. */
    @Test
    void aChangedChunkIsReadAloneInEveryMap() {
        for (int map = 0; map < BallGround.CELL.length; map++) {
            int cell = BallGround.CELL[map], tile = cell * BallGround.TILE, reads = 0;
            for (int cx = -9; cx < 9; cx++) {
                byte[] part = new byte[4];
                int start = Math.floorDiv(cx * 16, tile) * tile, x0 = BallGround.part(cx * 16, start, cell, true), x1 = BallGround.part(cx * 16 + 15, start, cell, false);
                assertTrue(BallGround.widen(part, 0, true, x0, 0, x1, 0));
                for (int i = 0; i < BallGround.TILE; i++) assertEquals(start + i * cell + cell / 2 >> 4 == cx, i >= part[0] && i <= part[2], "map " + map + ", chunk " + cx + ", texel " + i);
                reads = x1 - x0 + 1;
            }
            assertEquals(16 / cell, reads);
        }
        byte[] part = new byte[4];
        BallGround.widen(part, 0, true, 3, 4, 5, 6);
        BallGround.widen(part, 0, false, 1, 5, 4, 9);
        assertEquals("[1, 4, 5, 9]", java.util.Arrays.toString(part), "two changes: all between them");
        assertTrue(!BallGround.widen(part, 0, true, 16, 0, 15, 0), "a change between the texels of a coarse map");
        int far = 1 << 23;
        assertEquals(0, BallGround.part(-far, 512, 16, true));
        assertEquals(15, BallGround.part(far, 512, 16, false), "all of the land");
    }
}
