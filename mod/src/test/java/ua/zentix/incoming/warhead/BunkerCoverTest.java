package ua.zentix.incoming.warhead;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BunkerCoverTest {
    /** Charge GBU-57, kg TNT. */
    private static final double MOP = 2423;

    /**
     * The bomb has broken through the roof of the 1 block (top 75, height map 76) and explodes in the room below it: its move next to the charge
     *  (below the roof to the bottom of the room) and the edge of the wall above the top is not moved - the charge is shallow, the explosion breaks out.
     */
    @Test
    void shaftUnderThinRoofBreaches() {
        int[] ring = {76, 76, 66, 76, 76, 66, 76, 80};
        int top = BunkerCover.surface(ring);
        assertEquals(76, top);
        assertEquals(6, BunkerCover.depth(top, 70));
        assertTrue(new BuriedBlast(MOP, BunkerCover.depth(top, 70)).breaches());
    }

    /**
     * A B-2 bomb going off in the player's own room (Artem 07.12, lead note 10.12): the room around the charge is open
     * wider than its bore, so the charge is untamped (depth 0) and goes off whole in the room, heard and seen as a
     * blast in air muffled by the walls, not as 0.35 % of it from a buried charge (8.5 of 2,423 kg). A bore in soil
     * (open only in the charge column) and a charge against a wall (a minority of the ring open) stay tamped.
     */
    @Test
    void chargeInAnOpenRoomIsUntamped() {
        assertTrue(BunkerCover.inVoid(new boolean[]{true, true, true, true, true, true, true, true}), "room");
        assertTrue(BunkerCover.inVoid(new boolean[]{true, true, true, false, true, true, false, false}), "room corner: 5 of 8 open");
        assertFalse(BunkerCover.inVoid(new boolean[8]), "bore in soil");
        assertFalse(BunkerCover.inVoid(new boolean[]{true, true, true, true, false, false, false, false}), "half open: tamped");
        assertEquals(0, BunkerCover.depth(70, 70.5), "cover is the charge itself");
        BuriedBlast room = new BuriedBlast(MOP, BunkerCover.depth(70, 70.5));
        assertEquals(MOP, room.airCharge(0.1), 1e-9, "the whole charge in the room");
    }

    /** Movement in open ground on the 24 block: top - ground around, not the bottom of the movement; explosion underground, no breakthrough. */
    @Test
    void shaftInOpenSoilStaysUnderground() {
        int[] ring = {64, 64, 65, 64, 63, 64, 64, 64};
        int top = BunkerCover.surface(ring);
        assertEquals(64, top);
        assertEquals(24, BunkerCover.depth(top, 40));
        assertFalse(new BuriedBlast(MOP, BunkerCover.depth(top, 40)).breaches());
    }

    /** The breakthrough boundary is the scaled depth 1 m/kg^⅓: for 2,4 t - 13,4 m; a meter shallower - a breakthrough, a meter deeper - no. */
    @Test
    void breachBoundaryIsScaledDepthOne() {
        double edge = Math.cbrt(MOP);
        assertTrue(new BuriedBlast(MOP, edge - 1).breaches());
        assertFalse(new BuriedBlast(MOP, edge + 1).breaches());
    }

    /** The ring does not change (the copy is sorted). */
    @Test
    void ringIsNotModified() {
        int[] ring = {80, 60, 70, 64, 64, 64, 64, 64};
        BunkerCover.surface(ring);
        assertEquals(80, ring[0]);
        assertEquals(60, ring[1]);
    }
}
