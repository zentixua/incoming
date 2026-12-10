package ua.zentix.incoming.client.fx;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A clip through chunks the client does not hold proves nothing ({@link ChunkLine}). */
class ChunkLineTest {
    /**
     * A player 400 blocks from a charge in a cave, with chunks loaded 12 around them: the line leaves the loaded area,
     * so the charge is not taken as in the player's void: the clip reads the rest as air.
     */
    @Test
    void aLineOutOfTheLoadedAreaIsNotClear() {
        int r = 12;
        assertFalse(ChunkLine.loaded(0, 0, 400, 0, (x, z) -> Math.abs(x) <= r && Math.abs(z) <= r));
        assertTrue(ChunkLine.loaded(0, 0, 150, 90, (x, z) -> Math.abs(x) <= r && Math.abs(z) <= r), "inside the loaded area");
        assertTrue(ChunkLine.loaded(5, 5, 5, 5, (x, z) -> x == 0 && z == 0), "same point");
        assertFalse(ChunkLine.loaded(-3, 2, 3, 2, (x, z) -> x == 0), "crossing into chunk -1");
        // a line grazing the corner of chunk (1, 1) for well under a block between held chunks
        assertFalse(ChunkLine.loaded(15.5, 17.0, 17.0, 15.5, (x, z) -> !(x == 1 && z == 1)), "grazed corner");
        assertTrue(ChunkLine.loaded(15.9, 15.0, 15.0, 15.9, (x, z) -> x == 0 && z == 0), "inside one chunk");
    }
}
