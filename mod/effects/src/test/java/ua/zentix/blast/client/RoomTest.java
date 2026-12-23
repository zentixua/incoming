package ua.zentix.blast.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.MatterBlocks;

class RoomTest {
    private static final double OPEN = Double.POSITIVE_INFINITY;

    @Test
    void wallsHoldTheBallThoughOneWayIsOpen() {
        // walls four metres off at the sides, the roof at three
        Room.Way box = (dx, dy, dz) -> {
            double k = Math.min(4 / Math.max(Math.abs(dx), Math.abs(dz)), dy > 0 ? 3 / dy : OPEN);
            return k * Math.sqrt(dx * dx + dy * dy + dz * dz);
        };
        Room.Way window = (dx, dy, dz) -> dx > 0 && dy == 0 && dz == 0 ? OPEN : box.to(dx, dy, dz), hole = (dx, dy, dz) -> dx == 0 && dz == 0 ? OPEN : box.to(dx, dy, dz);
        Room.Way noWall = (dx, dy, dz) -> dx > 0 ? OPEN : box.to(dx, dy, dz), noRoof = (dx, dy, dz) -> dy > 0 ? OPEN : box.to(dx, dy, dz);
        assertEquals(3, Room.of(box, MatterBlocks.INSIDE).near(), 1e-9);
        assertEquals(3, Room.of(window, MatterBlocks.INSIDE).near(), 1e-9, "a window");
        assertEquals(4, Room.of(hole, MatterBlocks.INSIDE).near(), 1e-9, "the hole the bomb came in by");
        assertEquals(OPEN, Room.of(noWall, MatterBlocks.INSIDE).near(), "a wall is gone");
        assertEquals(OPEN, Room.of(noRoof, MatterBlocks.INSIDE).near(), "the roof is gone");
        assertEquals(OPEN, Room.of(window, MatterBlocks.WAYS).near(), "not shut on all sides");
        assertEquals(1, Room.of((dx, dy, dz) -> .2, MatterBlocks.INSIDE).near(), 1e-9);
        // who stands in the room sees all of the fire, who looks from over the hole or from the yard only what the walls leave
        for (Room.Way w : new Room.Way[]{box, window, hole}) {
            Room.Walls walls = Room.of(w, MatterBlocks.INSIDE);
            assertTrue(walls.hold(3, 0, -3), "in a corner");
            assertFalse(walls.hold(0, 6, 0), "over the roof");
            assertFalse(walls.hold(6, 0, 0), "outside");
        }
        assertFalse(Room.of(noRoof, MatterBlocks.INSIDE).hold(0, 0, 0));
    }
}
