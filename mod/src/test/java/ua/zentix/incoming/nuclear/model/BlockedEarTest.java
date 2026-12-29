package ua.zentix.incoming.nuclear.model;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.strike.WeaponType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The ear after a close blast ({@link BlockedEar}): closes at once, opens within a minute highs last, leaves only a mild dullness. */
class BlockedEarTest {
    private static BlockedEar after(double share, double seconds) {
        BlockedEar e = new BlockedEar();
        e.blast(share);
        for (int i = 0; i < Math.round(seconds * 20); i++) e.step(1 / 20.0);
        return e;
    }

    @Test
    void theWorldFallsAwayWithinTwoSeconds() {
        assertEquals(0, after(1, 0).lowLoss(0), 0);
        assertTrue(after(1, 2).lowLoss(0) > 0.95 * BlockedEar.LOW_DB);
        assertTrue(after(1, 2).shelf(0) > 0.95 * BlockedEar.SHELF_DB);
        assertTrue(after(1, 4).lowLoss(0) <= BlockedEar.LOW_DB && after(1, 4).shelf(0) <= BlockedEar.SHELF_DB);
    }

    @Test
    void hearingComesBackHighsLastWithinAMinute() {
        double low = after(1, 15).lowLoss(0) / BlockedEar.LOW_DB, high = after(1, 15).shelf(0) / BlockedEar.SHELF_DB;
        assertTrue(low < 0.2 && high > 0.3, low + " " + high);
        assertTrue(after(1, 35).shelf(0) < 3);
        BlockedEar minute = after(1, 60);
        assertFalse(minute.closed());
        assertEquals(0, minute.lowLoss(0) + minute.shelf(0), 0);
    }

    /** A weaker blast closes the ear less and for a shorter time, down to nothing where the threshold shift begins. */
    @Test
    void weakerBlastsAProportionateShorterShare() {
        assertEquals(0, BlockedEar.share(0), 0);
        assertEquals(1, BlockedEar.share(HearingModel.TRAUMA_SHIFT), 0);
        assertFalse(after(0, 1).closed());
        assertTrue(after(0.3, 1.5).shelf(0) < 0.31 * BlockedEar.SHELF_DB);
        assertTrue(after(0.3, 15).shelf(0) < 1.5);
        // a nuclear wave 70 km away (0.02 psi) or a Shahed 100 blocks away do nothing
        assertEquals(0, BlockedEar.share(HearingModel.shift(HearingModel.exposure(1000 * BlastModel.kpa(0.02)))), 0);
        assertEquals(0, BlockedEar.share(HearingModel.shift(HearingModel.blastExposureAt(WeaponType.DRONE.spec().charge(), 100))), 0);
    }

    /** The shift of game hours and torn eardrums play as a mild dullness, never cotton wool; small losses as they are. */
    @Test
    void whatLastsIsMild() {
        assertEquals(0, BlockedEar.mild(0, 9), 0);
        assertEquals(1, BlockedEar.mild(1, 9), 0.06);
        assertTrue(BlockedEar.mild(80, BlockedEar.MILD_HIGH_DB) <= 9 && BlockedEar.mild(80, BlockedEar.MILD_LOW_DB) <= 3);
        // over a lasting dullness the closed ear is as deep as over a healthy one, not deeper
        assertEquals(after(1, 4).shelf(0), after(1, 4).shelf(6), 0.5);
        assertEquals(6, after(1, 90).shelf(6), 0);
    }

    /** A weaker blast during a stronger one's seconds neither opens the ear nor starts it anew; a stronger one closes it further. */
    @Test
    void theStrongerBlastLeads() {
        BlockedEar a = after(1, 3), b = after(1, 3);
        b.blast(0.2);
        for (int i = 0; i < 40; i++) {
            a.step(0.05);
            b.step(0.05);
        }
        assertEquals(a.shelf(0), b.shelf(0), 0);
        // late, when the lows are half back but the highs are not: the highs stay closed
        BlockedEar late = after(1, 9.2);
        double closed = late.shelf(0);
        late.blast(0.44);
        for (int i = 0; i < 20; i++) late.step(0.05);
        assertTrue(late.shelf(0) > closed - 5, closed + " " + late.shelf(0));
        BlockedEar c = after(0.3, 3);
        double was = c.shelf(0);
        c.blast(1);
        assertEquals(was, c.shelf(0), 0, "no jump");
        for (int i = 0; i < 40; i++) c.step(0.05);
        assertTrue(c.shelf(0) > 0.9 * BlockedEar.SHELF_DB);
    }
}
