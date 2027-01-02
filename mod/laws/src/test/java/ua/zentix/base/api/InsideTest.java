package ua.zentix.base.api;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class InsideTest {
    private static Inside of(Inside.Shut land) {
        return new Inside(land, -10, -2, -10, 20, 16, 20);
    }

    /** 9 by 7, walls 4 high, a flat roof, a window one block wide in the front. */
    private static boolean house(int x, int y, int z) {
        if (y < 0) return true;
        if (x < 0 || x > 8 || z < 0 || z > 6 || y > 4) return false;
        boolean wall = x == 0 || x == 8 || z == 0 || z == 6;
        return y == 4 || wall && !(z == 0 && x == 3 && y == 1);
    }

    @Test
    void aRoomIsInsideAndItsWindowIsTheWayOut() {
        Inside in = of(InsideTest::house);
        assertTrue(in.at(3, 1, 1) && in.at(7, 3, 5) && in.at(1, 0, 1));
        assertFalse(in.at(3, 1, -1) || in.at(12, 1, 3) || in.at(3, 5, 3));
        assertTrue(in.opens(3, 1, 0, 5), "through the window");
        assertFalse(in.opens(3, 1, 3, 5), "on through the room");
        // a hole that comes later is on the room's side of the wall and of the roof
        assertTrue(in.opens(1, 2, 3, 1) && in.opens(4, 3, 3, 2));
        assertFalse(in.opens(3, 1, -2, 4), "what comes back in is told of by the room's face, once");
    }

    /** Two rooms behind one wall, and a storey over them: the wall and the floor between them are no way out, the outer wall is. */
    @Test
    void aPartitionIsNoWayOut() {
        Inside in = of((x, y, z) -> y < 0 || house(x, y, z) || y < 4 && x == 4 && z > 0 && z < 6);
        assertTrue(in.at(3, 1, 3) && in.at(5, 1, 3));
        assertFalse(in.opens(3, 1, 3, 0) || in.opens(5, 1, 3, 1) || in.opens(3, 0, 3, 3), "partition, and the ground");
        assertTrue(in.opens(1, 1, 3, 1) && in.opens(5, 3, 3, 2));
    }

    @Test
    void aYardAStreetAndABridgeAreNot() {
        assertFalse(of((x, y, z) -> y < 0 || y < 4 && house(x, y, z)).any(), "walls without a roof");
        assertFalse(of((x, y, z) -> y < 0 || y < 9 && (z == 0 || z == 6)).any(), "a street");
        assertFalse(of((x, y, z) -> y < 0 || y == 5 && z >= 0 && z <= 6 || y < 5 && (z == 0 || z == 6)).any(), "under a bridge between its two piers");
    }

    /** A hall without one of its walls is a hall. A cave goes up to its mouth. */
    @Test
    void aHallWithOneSideOpenAndACave() {
        assertTrue(of((x, y, z) -> y < 0 || z > 0 && house(x, y, z)).at(4, 1, 3));
        Inside cave = of((x, y, z) -> x >= 0 && !(Math.abs(z) <= 1 && y >= 0 && y < 3 && x < 15) || y < 0);
        assertTrue(cave.at(0, 1, 0) && cave.opens(0, 1, 0, 1));
        assertFalse(cave.at(-1, 1, 0));
    }
}
