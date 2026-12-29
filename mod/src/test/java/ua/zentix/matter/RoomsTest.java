package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;

import java.nio.ByteBuffer;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What is born behind walls stays on their side at every size of the cells, and the wave of a blast under ground takes nothing off the land over it. */
class RoomsTest {
    interface Full { boolean at(int x, int y, int z); }

    /** Ground up to {@code top} with a hollow in it, a house over it; the first surface is that of the blocks. */
    private static MatterBlocks blocks(int top, Full full) {
        return new MatterBlocks() {
            @Override public float height(float x, float z) { int bx = (int) Math.floor(x), bz = (int) Math.floor(z), y = top + 40; while (y > -80 && !full.at(bx, y - 1, bz)) y--; return y; }
            @Override public Dust kind(float x, float z) { return Dust.EARTH; }
            @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
            @Override public boolean fill(int level, int bx, int by, int bz, ByteBuffer out) { return true; }
            @Override public boolean full(int x, int y, int z) { return full.at(x, y, z); }
        };
    }

    private static boolean in(int v, int from, int size) { return v >= from && v < from + size; }

    /** A cave {@code size} wide, its floor at -{@code deep}, ceiling at -{@code rock}, with a hole {@code hole} wide over its middle. */
    private static MatterBlocks cave(int size, int deep, int rock, int hole) {
        return blocks(0, (x, y, z) -> y < 0 && !(in(x, -size / 2, size) && in(z, -size / 2, size) && y >= -deep && y < -rock) && !(in(x, -hole / 2, hole) && in(z, -hole / 2, hole) && y >= -rock));
    }

    /** A house of walls {@code wall} thick round a room of 5, its low corner at ({@code at}, {@code at}); a door of 1 × 2 where asked. */
    private static MatterBlocks house(int at, int wall, boolean door) {
        int out = 5 + 2 * wall;
        return blocks(0, (x, y, z) -> y < 0 || in(x, at, out) && in(z, at, out) && y < 5 + wall && !(in(x, at + wall, 5) && in(z, at + wall, 5) && y < 5) && !(door && in(x, at + wall + 5, wall) && z == at + wall + 2 && y < 2));
    }

    private static int mid(int at, int wall) { return at + wall + 2; }

    private static Rooms.Room room(MatterBlocks b, double x, double y, double z) {
        double[] at = b.covered(x, y, z, b.walls(x, y, z)); return at == null ? null : Rooms.of(b, at[0], at[1], at[2]);
    }

    /** Wherever a house stands among the cells, those its room gets never hold the room's air and the street's, but at its door. */
    @Test
    void noCellHoldsBothSidesOfAWall() {
        for (int wall = 1; wall <= 4; wall++) for (int at = -8; at < 0; at++) for (boolean door : new boolean[]{false, true}) {
            MatterBlocks b = house(at, wall, door); double mid = at + wall + 2.5; Rooms.Room r = room(b, mid, .5, mid); assertNotNull(r, "a room at " + at);
            int s = (int) r.cell(), both = 0, all = 0; assertTrue(s >= 1 && s <= 4, "cells of " + s);
            for (int x = at + wall; x < at + wall + 5; x++) for (int y = 0; y < 5; y++) for (int z = at + wall; z < at + wall + 5; z++) {
                all++; int cx = Math.floorDiv(x, s) * s, cy = Math.floorDiv(y, s) * s, cz = Math.floorDiv(z, s) * s; boolean street = false;
                for (int i = 0; i < s * s * s && !street; i++) { int p = cx + i % s, q = cy + i / s % s, t = cz + i / (s * s); street = !b.full(p, q, t) && !(in(p, at + wall, 5 + (door && t == mid(at, wall) ? wall : 0)) && in(t, at + wall, 5) && q < 5); }
                if (street) { assertTrue(door, "cells of " + s + " m hold both sides of a shut wall " + wall + " thick at " + at); both++; }
            }
            assertTrue(both <= all * .15, both + " of " + all + " blocks share cells of " + s + " m with the street, wall " + wall + " at " + at + (door ? ", door" : ""));
        }
    }

    /** Rock as thick as a cell asks for no finer ones: a deep cave costs nothing. */
    @Test
    void aDeepCaveHasWideCells() {
        assertEquals(4, room(cave(15, 32, 16, 0), .5, -31.5, .5).cell()); assertEquals(4, room(cave(40, 28, 16, 0), .5, -27.5, .5).cell());
    }

    /** Under a hole in the roof it is a cave still; a street, a yard, a pit, a field and the foot of a wall are none. */
    @Test
    void whatStandsUnderARoof() {
        for (int hole = 0; hole <= 3; hole++) for (int size : new int[]{5, 15, 40}) assertNotNull(room(cave(size, 12, 4, hole), .5, -11.5, .5), "cave of " + size + ", hole of " + hole);
        assertNotNull(room(cave(60, 60, 4, 0), .5, -59.5, .5), "a cavern whose walls are out of reach");
        assertNull(room(blocks(0, (x, y, z) -> y < 0), .5, .5, .5), "a field"); assertNull(room(blocks(0, (x, y, z) -> y < 0 || y < 20 && Math.abs(x) >= 5), .5, .5, .5), "a street");
        assertNull(room(blocks(0, (x, y, z) -> y < 0 || y < 12 && (Math.abs(x) >= 6 || Math.abs(z) >= 6)), .5, .5, .5), "a yard"); assertNull(room(blocks(0, (x, y, z) -> y < 0 && !(y >= -4 && Math.abs(x) < 3 && Math.abs(z) < 3)), .5, -3.5, .5), "a pit");
        assertNull(room(blocks(0, (x, y, z) -> y < 0 || z < 0 && y < 12), .5, 1.5, .2), "the foot of a wall");
        assertNull(room(blocks(0, (x, y, z) -> y < 0 || y == 8 && Math.abs(z) < 4), .5, .5, .5), "under a bridge");
    }

    /** What a charge's wave takes off the ground round it, m² of the map's cells. */
    private static double lifted(MatterBlocks b, double from, float side) {
        double[] r = {0, 60}, none = {0, 0}, one = {1, 1}; Front law = new Front(r, none, one, one, List.of(Dust.EARTH), new double[][]{one}, new double[][]{none}, new double[][]{none}, none, 1); double sum = 0;
        for (float x = -side; x < side; x++) for (float z = -side; z < side; z++) sum += Waves.patch(b, law, .5f, from, .5f, x + .5f, z + .5f, 1, Math.hypot(x, z)).fine();
        return sum;
    }

    /** Off the land over a shut cave the blast in it takes nothing, through a hole only what the hole shows, at the mouth of a tunnel what lies before it; in the open all as ever. */
    @Test
    void aBlastInACaveLiftsNothingOverIt() {
        double all = lifted(cave(5, 9, 4, 0), Double.NaN, 30), shut = lifted(cave(40, 12, 4, 0), -11, 30), hole = lifted(cave(40, 12, 4, 3), -11, 30);
        assertTrue(all > 3000, "in the open " + all); assertEquals(0, shut); assertTrue(hole > 0 && hole < all / 20, "through a hole " + hole + " of " + all);
        MatterBlocks hill = blocks(16, (x, y, z) -> y < 0 || y < 16 && z < 5 && !(Math.abs(x) <= 2 && y < 4)); double mouth = lifted(hill, .5, 30);
        assertTrue(mouth > hole && mouth < all / 2, "before a tunnel's mouth " + mouth + " of " + all);
    }

    /** A room is known once however many burst in it, keeps its cells while it holds matter, and only the nearest of too many do. */
    @Test
    void aRoomIsKeptWhileItHoldsMatter() {
        Rooms rooms = new Rooms(); MatterBlocks b = house(0, 1, false); for (int i = 0; i < 5; i++) rooms.add(b, 3.5, .5, 3.5, 0, false);
        assertEquals(1, rooms.now(b, r -> true, 1, 0, 0, 0, 1024).size()); assertEquals(1, rooms.now(b, r -> true, 100, 0, 0, 0, 1024).size());
        assertEquals(1, rooms.now(b, r -> false, 102, 0, 0, 0, 1024).size()); assertEquals(0, rooms.now(b, r -> false, 112, 0, 0, 0, 1024).size());
        MatterBlocks street = blocks(0, (x, y, z) -> y < 0 || house(0, 1, false).full(Math.floorMod(x, 20), y, z)); for (int i = 0; i < 20; i++) rooms.add(street, 20 * i + 3.5, .5, 3.5, 0, false);
        List<Rooms.Room> kept = rooms.now(street, r -> true, 1, 0, 0, 0, 1024); assertEquals(Rooms.MOST, kept.size()); assertTrue(kept.stream().allMatch(r -> r.x0() < 20 * Rooms.MOST));
    }

    /** The blast that breaks the roof ends the room: its smoke is in the open from then on. */
    @Test
    void aRoomWithoutARoofIsNone() {
        boolean[] gone = {false}; MatterBlocks whole = house(0, 1, false), b = blocks(0, (x, y, z) -> whole.full(x, y, z) && !(gone[0] && y >= 0)); Rooms rooms = new Rooms();
        rooms.add(b, 3.5, .5, 3.5, 0, false); assertEquals(1, rooms.now(b, r -> true, .1, 0, 0, 0, 1024).size()); gone[0] = true;
        assertEquals(1, rooms.now(b, r -> true, 1, 0, 0, 0, 1024).size()); assertEquals(0, rooms.now(b, r -> true, 6, 0, 0, 0, 1024).size());
    }

    /** The blast opens the roof right over itself: the rest of the cave holds its smoke still. */
    @Test
    void aHoleOverTheBurstDoesNotEndTheRoom() {
        boolean[] gone = {false}; MatterBlocks shut = cave(15, 12, 4, 0), hole = cave(15, 12, 4, 3), b = blocks(0, (x, y, z) -> (gone[0] ? hole : shut).full(x, y, z));
        for (boolean told : new boolean[]{true, false}) {
            Rooms rooms = new Rooms(); gone[0] = false; rooms.add(b, .5, -11.5, .5, 0, false); gone[0] = true;
            if (told) { double[] at = b.covered(.5, -11.5, .5, b.walls(.5, -11.5, .5)); rooms.add(b, at[0], at[1], at[2], 1, true); }
            assertEquals(1, rooms.now(b, r -> true, told ? 1 : 6, 0, 0, 0, 1024).size()); assertEquals(1, rooms.now(b, r -> true, 20, 0, 0, 0, 1024).size());
        }
    }

    /** Smoke that is shut in never thins away: far from the eye its room does not hold bricks for ever, and all rooms together leave most of them to the rest. */
    @Test
    void roomsLeaveBricksToTheRest() {
        MatterBlocks b = house(0, 1, false); Rooms rooms = new Rooms(); rooms.add(b, 3.5, .5, 3.5, 0, false);
        assertEquals(1, rooms.now(b, r -> true, 500, 100, 0, 0, 1024).size()); assertEquals(0, rooms.now(b, r -> true, 501, 300, 0, 0, 1024).size());
        MatterBlocks street = blocks(0, (x, y, z) -> y < 0 || house(0, 1, false).full(Math.floorMod(x, 40), y, z)); for (int i = 0; i < 12; i++) rooms.add(street, 40 * i + 3.5, .5, 3.5, 0, false);
        List<Rooms.Room> few = rooms.now(street, r -> true, 1, 0, 0, 0, 64); assertTrue(!few.isEmpty() && few.stream().mapToInt(Rooms.Room::bricks).sum() <= 64 * Rooms.SHARE, few.size() + " rooms");
    }
}
