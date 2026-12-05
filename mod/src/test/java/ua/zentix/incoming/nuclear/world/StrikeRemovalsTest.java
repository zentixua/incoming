package ua.zentix.incoming.nuclear.world;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which removed cells another open strike's collapse may still count as lost ({@link StrikeRemovals#heldForPeer}): rubble
 * leaves them, else that collapse reads the piece as a support built back, replans and stops with unsupported blocks
 * standing.
 */
class StrikeRemovalsTest {
    @Test
    void anotherOpenStrikesRemovalIsHeldUntilItCloses() {
        StrikeRemovals journal = new StrikeRemovals();
        StrikeRemovals.Source a = journal.source(l -> null), b = journal.source(l -> null);
        long hole = BlockPos.asLong(40, 64, -7), wall = BlockPos.asLong(41, 64, -7);
        a.record(hole, null);
        assertFalse(journal.heldForPeer(hole, a), "a strike's own hole with no other strike open");
        b.record(wall, null);
        assertTrue(journal.heldForPeer(hole, b), "strike A's hole while A is open");
        assertTrue(journal.heldForPeer(hole, a), "a strike's own hole, which open strike B's collapse counts as lost");
        assertFalse(journal.heldForPeer(BlockPos.asLong(40, 65, -7), b), "a cell nobody removed");
        a.close();
        assertFalse(journal.heldForPeer(hole, b), "strike A's hole once A closed");
        assertTrue(journal.heldForPeer(wall, a), "strike B's cell while B is open");
        b.close();
        assertFalse(journal.heldForPeer(wall, null), "every strike closed");
    }
}
