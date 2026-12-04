package ua.zentix.incoming.nuclear.world;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which removed cells are still another open strike's ({@link StrikeRemovals#openRemoval}): rubble waits for them. */
class StrikeRemovalsTest {
    @Test
    void anotherOpenStrikesRemovalIsHeldUntilItCloses() {
        StrikeRemovals journal = new StrikeRemovals();
        StrikeRemovals.Source a = journal.source(l -> null), b = journal.source(l -> null);
        long hole = BlockPos.asLong(40, 64, -7), wall = BlockPos.asLong(41, 64, -7);
        a.record(hole, null);
        b.record(wall, null);
        assertTrue(journal.openRemoval(hole, b), "strike A's hole while A is open");
        assertFalse(journal.openRemoval(hole, a), "a strike's own hole");
        assertFalse(journal.openRemoval(BlockPos.asLong(40, 65, -7), b), "a cell nobody removed");
        a.close();
        assertFalse(journal.openRemoval(hole, b), "strike A's hole once A closed");
        assertTrue(journal.openRemoval(wall, a), "strike B's cell while B is open");
    }
}
