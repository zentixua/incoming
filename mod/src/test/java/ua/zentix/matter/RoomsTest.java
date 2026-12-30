package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Shape;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What is born behind walls stays on their side at every size of the cells. */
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

    /** A room is known once however many burst in it, keeps its cells while it holds matter, and only the nearest of too many do. */
    @Test
    void aRoomIsKeptWhileItHoldsMatter() {
        Rooms rooms = new Rooms(); MatterBlocks b = house(0, 1, false); for (int i = 0; i < 5; i++) rooms.add(b, 3.5, .5, 3.5, 0, false);
        assertEquals(1, rooms.now(b, r -> true, SEEN, 1, 0, 0, 0, 1024).size()); assertEquals(1, rooms.now(b, r -> true, SEEN, 100, 0, 0, 0, 1024).size());
        assertEquals(1, rooms.now(b, r -> false, SEEN, 102, 0, 0, 0, 1024).size()); assertEquals(0, rooms.now(b, r -> false, SEEN, 112, 0, 0, 0, 1024).size());
        MatterBlocks street = blocks(0, (x, y, z) -> y < 0 || house(0, 1, false).full(Math.floorMod(x, 20), y, z)); for (int i = 0; i < 20; i++) rooms.add(street, 20 * i + 3.5, .5, 3.5, 0, false);
        List<Rooms.Room> kept = rooms.now(street, r -> true, SEEN, 1, 0, 0, 0, 1024); assertEquals(Rooms.MOST, kept.size()); assertTrue(kept.stream().allMatch(r -> r.x0() < 20 * Rooms.MOST));
    }

    /** The blast that breaks the roof ends the room: its smoke is in the open from then on. */
    @Test
    void aRoomWithoutARoofIsNone() {
        boolean[] gone = {false}; MatterBlocks whole = house(0, 1, false), b = blocks(0, (x, y, z) -> whole.full(x, y, z) && !(gone[0] && y >= 0)); Rooms rooms = new Rooms();
        rooms.add(b, 3.5, .5, 3.5, 0, false); assertEquals(1, rooms.now(b, r -> true, SEEN, .1, 0, 0, 0, 1024).size()); gone[0] = true;
        assertEquals(1, rooms.now(b, r -> true, SEEN, 1, 0, 0, 0, 1024).size()); assertEquals(0, rooms.now(b, r -> true, SEEN, 6, 0, 0, 0, 1024).size());
    }

    /** The blast opens the roof right over itself: the rest of the cave holds its smoke still. */
    @Test
    void aHoleOverTheBurstDoesNotEndTheRoom() {
        boolean[] gone = {false}; MatterBlocks shut = cave(15, 12, 4, 0), hole = cave(15, 12, 4, 3), b = blocks(0, (x, y, z) -> (gone[0] ? hole : shut).full(x, y, z));
        for (boolean told : new boolean[]{true, false}) {
            Rooms rooms = new Rooms(); gone[0] = false; rooms.add(b, .5, -11.5, .5, 0, false); gone[0] = true;
            if (told) { double[] at = b.covered(.5, -11.5, .5, b.walls(.5, -11.5, .5)); rooms.add(b, at[0], at[1], at[2], 1, true); }
            assertEquals(1, rooms.now(b, r -> true, SEEN, told ? 1 : 6, 0, 0, 0, 1024).size()); assertEquals(1, rooms.now(b, r -> true, SEEN, 20, 0, 0, 0, 1024).size());
        }
    }

    /** Smoke that is shut in never thins away: far from the eye its room does not hold bricks for ever, and all rooms together leave most of them to the rest. */
    @Test
    void roomsLeaveBricksToTheRest() {
        MatterBlocks b = house(0, 1, false); Rooms rooms = new Rooms(); rooms.add(b, 3.5, .5, 3.5, 0, false);
        assertEquals(1, rooms.now(b, r -> true, SEEN, 500, 100, 0, 0, 1024).size()); assertEquals(0, rooms.now(b, r -> true, SEEN, 501, 300, 0, 0, 1024).size());
        MatterBlocks street = blocks(0, (x, y, z) -> y < 0 || house(0, 1, false).full(Math.floorMod(x, 40), y, z)); for (int i = 0; i < 12; i++) rooms.add(street, 40 * i + 3.5, .5, 3.5, 0, false);
        List<Rooms.Room> few = rooms.now(street, r -> true, SEEN, 1, 0, 0, 0, SLOTS); assertTrue(few.size() < 12, "not all"); assertTrue(!few.isEmpty() && bricks(few) <= SLOTS * Rooms.SHARE, few.size() + " rooms, bricks " + bricks(few)); assertEquals(12, few.size() + rooms.beyond.size(), "the others are known: their smoke waits");
    }

    /** A wall that nobody could tell the two sides of asks for no cells, and smoke in it does not wait for any; between the two bounds it stays as it was, or a room would come and go with every reading. */
    @Test
    void aWallThatPartsNothingSeenKeepsNoCells() {
        MatterBlocks b = house(0, 1, false); Rooms rooms = new Rooms(); rooms.add(b, 3.5, .5, 3.5, 0, false); double[] contrast = {.5}, at = {1};
        for (double[] c : new double[][]{{.5, 1}, {.03, 1}, {.01, 0}, {.03, 0}, {.06, 1}}) {
            contrast[0] = c[0]; assertEquals((int) c[1], rooms.now(b, r -> true, (r, born) -> contrast[0], at[0]++, 0, 0, 0, 1024).size(), "a contrast of " + c[0]); assertTrue(rooms.beyond.isEmpty(), "nothing waits");
        }
    }

    /** In a burning town every room is asked in its turn, the far ones too, and once the burst is over all walls count again. */
    @Test
    void everyRoomHasItsTurn() {
        MatterBlocks town = blocks(0, (x, y, z) -> y < 0 || house(0, 1, false).full(Math.floorMod(x, 20), y, z)); Rooms rooms = new Rooms(); for (int i = 0; i < Rooms.KNOWN; i++) rooms.add(town, 20 * i + 3.5, .5, 3.5, 0, false);
        java.util.Set<Rooms.Room> asked = new java.util.HashSet<>(); for (int k = 1; k <= 8; k++) rooms.now(town, r -> true, (r, born) -> { asked.add(r); return 0; }, .1 * k, 0, 0, 0, 1024);
        assertEquals(Rooms.KNOWN, asked.size()); assertEquals(0, rooms.now(town, r -> true, (r, born) -> 0, .9, 0, 0, 0, 1024).size()); assertEquals(Rooms.MOST, rooms.now(town, r -> true, null, 1, 0, 0, 0, 1024).size());
    }

    /** The rock round a cave is no air: smoke in it counts against the dust its own air would hold. */
    @Test
    void aBrickKnowsItsAir() {
        Brick b = new Brick(0, 3, 0, 0, 0, 0); ByteBuffer of = ByteBuffer.allocate(18 * 18 * 18 * 4); for (int x = 1; x <= 2; x++) of.put(4 * (x + 18 * (1 + 18)) + 3, (byte) 255);
        b.air(of); assertEquals(2 * 64, b.airy(), 1e-3); b.child[0] = b; assertEquals(0, b.airy(), 1e-3);
    }

    /** In clean air a wall counts whatever stands behind it, thick or thin; in dust only for smoke over that, seen through what lies before it. */
    @Test
    void onlyDustOutsideMakesAWallNothing() {
        for (double smoke : new double[]{0, 1, 1e6}) assertEquals(1, MatterEngine.told(smoke, 0, 0));
        assertEquals(0, MatterEngine.told(0, 100, 0)); assertTrue(MatterEngine.told(100, 100, 1) > Rooms.SEEN); assertTrue(MatterEngine.told(1e6, 100, 4) < Rooms.UNSEEN);
    }

    /** What a room was given counts for it alone, and fades. */
    @Test
    void aRoomKnowsWhatWasBornInIt() {
        MatterBlocks b = house(0, 1, false); Rooms rooms = new Rooms(); rooms.add(b, 3.5, .5, 3.5, 0, false); double[] of = {0}; java.util.function.ToDoubleBiFunction<Rooms.Room, Double> reads = (r, born) -> { of[0] = born; return 1; };
        rooms.given(List.of(new Release(3.5f, 1, 3.5f, Shape.ball(0, 0, 0, 1), new Amounts(2, 3, 0, 0, 0, 5, 7, 1, 1, 1, 1), 0, 0, Dust.EARTH, true), puff(-20, 0)), .05); rooms.now(b, r -> true, reads, .1, 0, 0, 0, 1024); assertEquals(5, of[0], 1e-9);
        rooms.given(List.of(), 10); rooms.now(b, r -> true, reads, 1, 0, 0, 0, 1024); assertEquals(5 / Math.E, of[0], 1e-9);
    }

    /** The few smallest cells do not cut the step of all the air; where many bricks need the parts, they get them. */
    @Test
    void aHandfulOfSmallCellsDoesNotSetTheStep() {
        int[] few = new int[MatterGrid.LEVELS], many = new int[MatterGrid.LEVELS]; double[] fast = new double[MatterGrid.LEVELS]; for (int l = 0; l < fast.length; l++) fast[l] = 200 / MatterGrid.ACROSS[l];
        few[1] = 28; few[2] = 38; few[4] = 340; many[1] = 340; many[4] = 66;
        assertEquals(1, MatterEngine.shared(fast, few, .1)); assertEquals(3, MatterEngine.shared(fast, many, .1)); assertEquals(0, MatterEngine.shared(fast, new int[MatterGrid.LEVELS], .1));
    }

    private static final java.util.function.ToDoubleBiFunction<Rooms.Room, Double> SEEN = (r, born) -> 1;
    private static final int SLOTS = 160;
    private static int bricks(List<Rooms.Room> of) { var all = Rooms.sets(); return of.stream().mapToInt(r -> r.bricks(all)).sum(); }

    private static Release puff(float x, int seed) { return new Release(x, 1, 0, Shape.ball(0, 0, 0, 1), new Amounts(2, 3, 0, 0, 0, 5, 7, 1, 1, 1, 1), 0, seed, Dust.EARTH, true); }
    private static double soot(List<Release> of) { return of.stream().mapToDouble(r -> r.amounts().soot()).sum(); }

    /** Short of bricks a room keeps its smoke waiting, whole and in its own place, and lets it go when they are there; what stands elsewhere goes on as given. */
    @Test
    void smokeWaitsInsideWhereNoBricksAre() {
        List<Release> shut = new ArrayList<>(), out = new ArrayList<>(); Release free = puff(-1, 0); boolean[] first = {false};
        java.util.function.Function<Release, Object> waits = r -> r.x() < 0 || first[0] && r.x() < 50 ? null : r.x() < 50 ? "one house" : "the other";
        for (int k = 0; k < 100; k++) out.addAll(MatterEngine.closed(List.of(free, puff(10, k), puff(100, k), puff(101, k)), shut, waits));
        assertEquals(100, out.size()); assertTrue(out.stream().allMatch(r -> r == free)); assertEquals(2, shut.size(), "it does not pile up");
        assertEquals(600, soot(shut), 1e-9); assertEquals(0, shut.stream().mapToDouble(r -> r.amounts().gas()).sum(), "its throw is spent");
        first[0] = true; out = MatterEngine.closed(List.of(), shut, waits);
        assertEquals(200, soot(out), 1e-9); assertTrue(out.stream().allMatch(r -> r.x() == 10), "the smoke of a house comes out in that house"); assertEquals(400, soot(shut), 1e-9);
    }
}
