package ua.zentix.blast.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.MatterBlocks;

class RoomTest {
    private static final double OPEN = Double.POSITIVE_INFINITY;

    /** What is full, m from the middle. */
    private interface Full {
        boolean at(double x, double y, double z);
    }

    private static Room.Way in(Full full) {
        return (x, y, z, dx, dy, dz) -> {
            double far = Math.sqrt(dx * dx + dy * dy + dz * dz);
            for (double d = 0; d < far; d += .01) if (full.at(x + dx * d / far, y + dy * d / far, z + dz * d / far)) return d;
            return OPEN;
        };
    }

    private static double near(Full full, int shut) {
        return Room.of(in(full), shut, MatterBlocks.HALL).near();
    }

    private static double near(Full full) {
        return near(full, MatterBlocks.INSIDE);
    }

    private static boolean beyond(double half, double x, double z) {
        return Math.max(Math.abs(x), Math.abs(z)) >= half;
    }

    @Test
    void wallsHoldTheBallThoughOneWayIsOpen() {
        // walls four metres off at the sides, the ceiling at three
        Full box = (x, y, z) -> beyond(4, x, z) || y >= 3;
        Full window = (x, y, z) -> box.at(x, y, z) && !(x > 0 && Math.abs(y) < 1 && Math.abs(z) < 1), hole = (x, y, z) -> box.at(x, y, z) && !(y > 0 && Math.max(Math.abs(x), Math.abs(z)) < 1.5);
        assertEquals(3, near(box), .02);
        assertEquals(3, near(window), .02, "a window");
        assertEquals(4, near(hole), .02, "the hole the bomb came in by");
        assertEquals(1.5, near((x, y, z) -> beyond(1.5, x, z) || y >= 2 && beyond(.5, x, z)), .02, "a hole in the ceiling of a closet");
        assertEquals(OPEN, near((x, y, z) -> box.at(x, y, z) && x < 3.9), "a wall is gone");
        assertEquals(OPEN, near((x, y, z) -> beyond(4, x, z) && y < 3), "the roof is gone");
        assertEquals(OPEN, near(window, MatterBlocks.WAYS), "not shut on all sides");
        assertEquals(1, near((x, y, z) -> beyond(.2, x, z) || y >= .2), 1e-9);
        // who stands in the room sees all of the fire, who looks from over the hole or from the yard only what the walls leave
        for (Full f : new Full[]{box, window, hole}) {
            Room.Walls walls = Room.of(in(f), MatterBlocks.INSIDE, MatterBlocks.HALL);
            assertTrue(walls.hold(3, 0, -3), "in a corner");
            assertFalse(walls.hold(0, 6, 0), "over the roof");
            assertFalse(walls.hold(6, 0, 0), "outside");
        }
    }

    /** A cave 40 m wide holds the ball of 10 t as a cellar holds that of one TNT: looked at only 24 m far it was the open. A wide yard holds neither. */
    @Test
    void aWideCaveHoldsAGreatBall() {
        Full cave = (x, y, z) -> beyond(20, x, z) || y >= 10 && beyond(1.5, x, z);
        assertEquals(OPEN, Room.of(in(cave), MatterBlocks.INSIDE, MatterBlocks.HALL).near());
        assertEquals(14, Room.of(in(cave), MatterBlocks.INSIDE, 36).near(), .2);
        assertEquals(OPEN, Room.of(in((x, y, z) -> beyond(20, x, z) && y < 10), MatterBlocks.INSIDE, 36).near());
    }

    /** All ways but the one straight up end at walls there, and still nothing keeps a ball from rising. */
    @Test
    void wallsWithoutARoofAreNoRoom() {
        assertEquals(OPEN, near((x, y, z) -> beyond(1.5, x, z) && y < 4), "a pit");
        assertEquals(OPEN, near((x, y, z) -> beyond(6, x, z) && y < 8), "a small yard");
        assertEquals(OPEN, near((x, y, z) -> beyond(10, x, z) && y < 12), "a yard");
        assertEquals(OPEN, near((x, y, z) -> beyond(6, x, z) && y < 8 || Math.abs(x) < .5 && y >= 7 && y < 8, MatterBlocks.INSIDE), "a beam over it");
        assertFalse(Room.of(in((x, y, z) -> beyond(6, x, z) && y < 8), MatterBlocks.INSIDE, MatterBlocks.HALL).hold(0, 0, 0));
    }
}
