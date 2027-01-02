package ua.zentix.matter;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Shape;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A burst in a room stays in it: its walls hold what would rise through them. */
class MatterBlocksTest {
    interface Full { boolean at(int x, int y, int z); }

    /** Ground under y = 0 and what {@code full} adds. */
    private static MatterBlocks blocks(Full full) {
        return new MatterBlocks() {
            @Override public float height(float x, float z) { int y = 64; while (y > 0 && !full((int) Math.floor(x), y - 1, (int) Math.floor(z))) y--; return y; }
            @Override public Dust kind(float x, float z) { return Dust.EARTH; }
            @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
            @Override public boolean fill(int level, int bx, int by, int bz, ByteBuffer out) { return true; }
            @Override public boolean full(int x, int y, int z) { return y < 0 || full.at(x, y, z); }
        };
    }

    /** Air 9 × 9 × 4 blocks under a roof 8 m thick. */
    private static boolean room(int x, int y, int z) {
        return Math.abs(x) <= 6 && Math.abs(z) <= 6 && y < 12 && (Math.abs(x) > 4 || Math.abs(z) > 4 || y >= 4);
    }

    private static Release ball(double x, double y, double z) {
        return Release.of(Emitter.steady(Amounts.matter(10, 0, 0, 0), 0, 1, Shape.ball(x, y, z, 3), Dust.EARTH, 0, 1), .5, 0, .5, 0, 1);
    }

    @Test
    void aRisingBallStaysUnderTheRoof() {
        Release r = ball(1, 20, 0).held(blocks(MatterBlocksTest::room), .5, 0, .5);
        assertTrue(r.y() > 2 && r.y() < 4, "at " + r.y());
        assertEquals(10, r.amounts().soot());
    }

    @Test
    void inTheOpenNothingMoves() {
        for (double[] p : new double[][] {{0, 20, 0}, {5, .1, 0}, {0, 0, 0}, {3, -.5, 0}}) {
            Release r = ball(p[0], p[1], p[2]);
            assertEquals(r, r.held(blocks((x, y, z) -> false), .5, 0, .5));
        }
    }

    /** The point of impact may lie a little inside the block it hit. */
    @Test
    void aBurstInTheFaceOfItsGroundIsFree() {
        Release r = ball(0, 20, 0);
        assertEquals(r, r.held(blocks((x, y, z) -> false), .5, -.02, .5));
    }

    /** The wall above a hole, a beam or an eave does not roof a cloud: the street is beside it. */
    @Test
    void whatStandsAloneAboveHoldsNothing() {
        Release r = ball(0, 20, 0);
        assertEquals(r, r.held(blocks((x, y, z) -> z == 0 && y >= 3), .5, 1.5, .5), "a wall with a hole");
        assertEquals(r, r.held(blocks((x, y, z) -> z == 0 && y == 3), .5, 0, .5), "a beam");
        assertTrue(r.held(blocks((x, y, z) -> y == 5 && Math.abs(x) < 20 && Math.abs(z) < 20), .5, 0, .5).y() < 5, "a hall");
    }

    @Test
    void doorsAndWindowsLeaveItABuilding() {
        assertEquals(MatterBlocks.WAYS, blocks(MatterBlocksTest::room).walls(.5, 0, .5));
        assertEquals(0, blocks((x, y, z) -> false).walls(.5, 0, .5));
        int door = blocks((x, y, z) -> room(x, y, z) && !(x > 4 && y < 2 && Math.abs(z) < 2)).walls(.5, 0, .5);
        assertTrue(door >= MatterBlocks.INSIDE && door < MatterBlocks.WAYS, "a door: " + door);
        assertTrue(blocks((x, y, z) -> z == 0).walls(.5, 0, 1.5) < MatterBlocks.INSIDE, "a house front");
        assertTrue(blocks((x, y, z) -> room(x, y, z) && y < 4).walls(.5, 0, .5) < MatterBlocks.INSIDE, "the roof is gone");
    }

    /** The place of impact may lie deep in a thin floor. */
    @Test
    void aBurstInTheFloorKnowsItsRoom() {
        for (double y : new double[]{-.02, -.55, -1.2}) assertEquals(MatterBlocks.WAYS, blocks(MatterBlocksTest::room).walls(.5, y, .5), "at " + y);
    }

    private static double gas(List<Release> in) { double sum = 0; for (Release r : in) sum += r.amounts().gas(); return sum; }

    /** Gas waits behind closed walls and leaves over a second once they break, also when the source gives nothing any more; nothing else is touched. */
    @Test
    void pentGasLeavesWithTheWalls() {
        List<Release> shut = new ArrayList<>(List.of(ball(0, 1, 0).vented(3000)));
        double pent = Release.indoors(shut, blocks(MatterBlocksTest::room), .5, 0, .5, 0, .05, 0), out = 0, most = 0;
        assertEquals(3000, pent); assertEquals(0, gas(shut)); assertEquals(10, shut.getFirst().amounts().soot()); assertTrue(shut.getFirst().roofed()); assertEquals(1, shut.size());
        int steps = 0;
        for (; pent > 0 && steps < 200; steps++) { List<Release> none = new ArrayList<>(); pent = Release.indoors(none, blocks((x, y, z) -> false), .5, 0, .5, pent, .05, 0); double now = gas(none); out += now; most = Math.max(most, now); }
        assertTrue(most <= 151, "at once: " + most); assertTrue(steps < 160, "it ends"); assertTrue(out > .75 * 3000 && out <= 3000, "out: " + out);      // it cools meanwhile
    }

    /** An old fire's gas that waited behind walls is as old as the fire: it counted as a fresh cloud for a minute, and took the cells of what is near. */
    @Test
    void pentGasIsAsOldAsItsEvent() {
        List<Release> in = new ArrayList<>(); Release.indoors(in, blocks((x, y, z) -> false), new Release.Room(0, MatterBlocks.HALL, false, true, 300), .5, 0, .5, 500, .05, new Vents());
        assertEquals(1, in.size()); assertEquals(300, in.getFirst().age()); assertTrue(in.getFirst().aside());
    }

    /**
     * A charge has room for its smoke, or it waits: 100 t in a nook gave it all to one cell, which holds a hundredth of it. What the game sets off every day has room at once, in the field, in a house, in a cave.
     */
    @Test
    void aBurstNeedsRoom() {
        // by a cube root of the charge: smoke, dust, heat; with fuel the heat of 23 times its weight in TNT
        java.util.function.DoubleFunction<Amounts> tnt = kg -> Amounts.matter(55 * kg, 83 * kg, 6 * kg, 0).plus(new Amounts(0, 0, 0, 0, 24 * kg, 36 * kg, 5 * kg, 0, 0, 0, 0)); Amounts shahed = tnt.apply(50).plus(Amounts.heat(22.5 * 3e7)), cruise = tnt.apply(250).plus(Amounts.heat(300 * 3e7)), great = tnt.apply(96_000);
        MatterBlocks field = blocks((x, y, z) -> y < 0), nook = blocks((x, y, z) -> x != 0 || y != 0 || z != 0), cave = blocks((x, y, z) -> Math.max(Math.abs(x), Math.abs(z)) > 3 || y < 0 || y > 5), pit = blocks((x, y, z) -> y < 0 && Math.hypot(x, z) + Math.abs(y) > 28);
        assertEquals(MatterBlocks.WAYS, nook.walls(.6, .5, .6), "its own ceiling is a wall"); assertEquals(1, nook.room(.5, .5, .5, 50, 1e9), .9);
        for (Amounts a : List.of(Amounts.NONE, tnt.apply(19.2), shahed, cruise, tnt.apply(2423), great)) assertEquals(1, Release.room(field, .5, .06, .5, a), "a field, " + a);
        for (MatterBlocks b : List.of(blocks(MatterBlocksTest::room), cave)) for (Amounts a : List.of(tnt.apply(19.2), shahed, cruise)) assertEquals(1, Release.room(b, .5, .06, .5, a), "a room, " + a);
        assertEquals(1, Release.room(nook, .5, .06, .5, tnt.apply(19.2)), "one TNT in obsidian");
        assertTrue(Release.room(nook, .5, .06, .5, great) < 2e-3); assertTrue(Release.room(nook, .5, .5, .5, great) < 2e-3); assertTrue(Release.room(cave, .5, .06, .5, great) < .4);
        assertEquals(1, Release.room(pit, .5, -20, .5, great), "the crater has opened");
        // what it had before counts: both together are what it holds, and a full one takes no more
        Amounts all = Amounts.matter(1000, 400, 0, 0), half = Amounts.matter(300, 200, 0, 0);
        assertEquals(.5, Release.rest(.5, all, Amounts.NONE), 1e-9); assertEquals(500, 300 + Release.rest(.5, all, half) * 700, 1e-9); assertEquals(0, Release.rest(.2, all, half)); assertEquals(1, Release.rest(1, all, half));
        double before = 1; for (double kg = 1; kg < 1e6; kg *= 2) { double now = Release.room(cave, .5, .06, .5, tnt.apply(kg)); assertTrue(now <= before, "of more less has room"); before = now; }
    }

    /** Through a door goes what a door lets through, the rest waits, and none is lost; a fire's gas does not notice. */
    @Test
    void aDoorLetsLittleGasOut() {
        MatterBlocks house = blocks((x, y, z) -> room(x, y, z) && !(x > 4 && y < 2 && z == 0)); double pent = 0, out = 0;
        assertEquals(2, house.opening(.5, 0, .5, 1e9, MatterBlocks.HALL));
        for (int step = 1; step <= 4; step++) {
            List<Release> in = new ArrayList<>(List.of(ball(0, 1, 0).vented(700), ball(0, 1, 0).vented(300)));
            pent = Release.indoors(in, house, .5, 0, .5, pent, .05, 0); double now = gas(in);
            assertTrue(now <= 2 * Release.VENT * .05 + 1e-3, "out: " + now); out += now; assertEquals(1000 * step, out + pent, 80 * step); assertEquals(10, in.getFirst().amounts().soot());
        }
        List<Release> fire = new ArrayList<>(List.of(ball(0, 1, 0).vented(1.5)));
        assertEquals(0, Release.indoors(fire, house, .5, 0, .5, 0, .05, 0)); assertEquals(1.5, fire.getFirst().amounts().gas());
    }

    /** The card is told what stands in the open, what bursts under a roof and what burns on there: only the last has a hottest air ({@code src_m.csh}). */
    @Test
    void theCardKnowsAFireUnderARoof() {
        Release r = ball(0, 1, 0); int at = Release.CLEAR - 4; Release[] all = {r, r.aged(), r.roof().aged(1), r.roof().aged()}; float[] says = {0, 0, 1, 2};
        for (int i = 0; i < all.length; i++) { ByteBuffer b = ByteBuffer.allocate(Release.BYTES); all[i].write(b, 1); assertEquals(says[i], b.getFloat(at), "release " + i); }
    }

    private static Release.Room fire(int walls) { return new Release.Room(walls, MatterBlocks.HALL, true, false, Float.POSITIVE_INFINITY); }

    /** One door lets out as much however many fires burn behind it: each counted it as its own, and a burning house blew through it at 400 m/s. Who stands behind a wall has a way of its own. */
    @Test
    void anOpeningIsSharedByAllWhoStandBeforeIt() {
        MatterBlocks house = blocks((x, y, z) -> room(x, y, z) && !(x > 4 && y < 2 && z == 0)); double door = 2 * Release.BREATH * .1; Vents vents = new Vents();
        for (int step = 0; step < 3; step++) {
            double all = 0; vents.clear();
            for (int i = 0; i < 12; i++) { List<Release> in = new ArrayList<>(List.of(ball(0, 1, 0).vented(20))); assertEquals(0, Release.indoors(in, house, fire(house.walls(.5, 0, .5)), .5, 0, .5, 0, .1, vents), "a fire's gas does not wait"); all += gas(in); assertEquals(10, in.getFirst().amounts().soot()); }
            assertEquals(door, all, 1e-3, "step " + step);
        }
        MatterBlocks two = blocks((x, y, z) -> house.full(x, y, z) || house.full(x - 10, y, z)); vents.clear();
        for (double x : new double[] {.5, 10.5}) { List<Release> in = new ArrayList<>(List.of(ball((float) x, 1, 0).vented(20))); Release.indoors(in, two, fire(MatterBlocks.INSIDE), x, 0, .5, 0, .1, vents); assertTrue(gas(in) > .9 * door || x < 1, "the next house: " + gas(in)); }
    }

    /** A cave is looked at as far as the gas of its burst reaches: 40 m wide, it was the field, and all gas of 10 t came at once out of a hole of three. */
    @Test
    void aWideCaveHoldsAGreatBurst() {
        MatterBlocks cave = blocks((x, y, z) -> (Math.max(Math.abs(x), Math.abs(z)) > 20 || y < 0 || y > 12) && !(Math.max(Math.abs(x), Math.abs(z)) < 2 && y > 12));
        double gas = 45000, far = Release.far(gas); assertEquals(MatterBlocks.HALL, Release.far(200)); assertTrue(far > 30 && far < 60, "" + far);
        assertTrue(cave.opening(.5, 0, .5, 1e9, MatterBlocks.HALL) > 100, "by the near look it is open"); assertEquals(9, cave.opening(.5, 0, .5, 1e9, far), 1);
        List<Release> in = new ArrayList<>(List.of(ball(0, 1, 0).vented(5000))); double pent = Release.indoors(in, cave, new Release.Room(MatterBlocks.INSIDE, far, false, false, 0), .5, 0, .5, 0, .05, new Vents());
        assertTrue(gas(in) <= 10 * Release.VENT * .05); assertEquals(5000, gas(in) + pent, 1);
        // a hangar with a wide gate and a hill 35 m before it: the gate leads out, though no way goes on for as far as the gas reaches
        MatterBlocks hangar = blocks((x, y, z) -> x > 35 || (Math.max(Math.abs(x), Math.abs(z)) == 15 || y == 10 && Math.max(Math.abs(x), Math.abs(z)) < 15) && y <= 10 && !(x == 15 && y < 8 && Math.abs(z) < 8));
        assertTrue(hangar.opening(.5, 0, .5, 1e9, far) > 30, "" + hangar.opening(.5, 0, .5, 1e9, far));
    }

    /** What is walled but open to the sky, or has a wide mouth, holds nothing back; the field neither. */
    @Test
    void anOpeningCountsByItsSize() {
        MatterBlocks yard = blocks((x, y, z) -> Math.max(Math.abs(x), Math.abs(z)) == 11 && y < 12), shaft = blocks((x, y, z) -> Math.max(Math.abs(x), Math.abs(z)) == 4 && y < 20);
        assertTrue(yard.walls(.5, 0, .5) >= MatterBlocks.INSIDE); assertTrue(yard.opening(.5, 0, .5, 1e9, MatterBlocks.HALL) > 250, "a courtyard: " + yard.opening(.5, 0, .5, 1e9, MatterBlocks.HALL));
        double up = shaft.opening(.5, 0, .5, 1e9, MatterBlocks.HALL); assertTrue(up > 25 && up < 64, "a shaft of 7 m: " + up);
        assertEquals(0, blocks(MatterBlocksTest::room).opening(.5, 0, .5, 1e9, MatterBlocks.HALL));
        for (MatterBlocks b : List.of(yard, blocks((x, y, z) -> false))) {
            List<Release> in = new ArrayList<>(List.of(ball(0, 1, 0).vented(900)));
            assertEquals(0, Release.indoors(in, b, .5, 0, .5, 0, .05, 0)); assertEquals(900, gas(in), 1e-3); assertEquals(1, in.size());
        }
    }

    /** Most cells are settled by the lowest and highest column under them: the bytes are those of summing every column of every cell. */
    @Tag("manual")
    @Test
    void theEstimateIsTheSumOverItsColumns() {
        java.util.Random r = new java.util.Random(4);
        for (int round = 0; round < 40; round++) {
            int l = r.nextInt(MatterGrid.LEVELS), rough = r.nextInt(30), by = r.nextInt(3) - 1, seed = r.nextInt(); float s = MatterGrid.ACROSS[l], t = MatterGrid.UP[l];
            java.util.function.IntBinaryOperator top = (x, z) -> (int) (by * 16 * t + 5 + rough * Math.sin(x * .7 + seed) * Math.cos(z * .3));
            ByteBuffer out = ByteBuffer.allocateDirect(18 * 18 * 18 * 4).order(java.nio.ByteOrder.nativeOrder()); GameBlocks.estimate(l, 1, by, -2, top, null, out);
            int k = GameBlocks.Columns.samples(l);
            for (int z = 0; z < 18; z++) for (int y = 0; y < 18; y++) for (int x = 0; x < 18; x++) {
                float low = (by * 16 + y - 1) * t, ox = 0, oy = 0, oz = 0, w = 0;
                for (int j = 0; j < k; j++) for (int i = 0; i < k; i++) {
                    int here = column(top, s, k, x, z, i, j); float f = share(low, t, here);
                    w += f; if (here <= low - Math.min(t, 1) * .5f) oy++;
                    if (i == 0) ox += Math.min(f, share(low, t, column(top, s, k, x, z, -1, j)));
                    if (j == 0) oz += Math.min(f, share(low, t, column(top, s, k, x, z, i, -1)));
                }
                int at = ((z * 18 + y) * 18 + x) * 4; String where = "level " + l + " cell " + x + " " + y + " " + z;
                assertEquals((byte) Math.round(ox / k * 255), out.get(at), where); assertEquals((byte) Math.round(oy / (k * k) * 255), out.get(at + 1), where);
                assertEquals((byte) Math.round(oz / k * 255), out.get(at + 2), where); assertEquals(MatterBlocks.air(w / (k * k)), out.get(at + 3), where);
            }
        }
    }

    private static float share(float low, float t, int top) { return Math.clamp((low + t - top) / t, 0, 1); }

    /** In a house a cell whose middle block lets gas through is open, to those beside it too; every other cell is as the surfaces alone say. */
    @Test
    void openBlocksUnderARoofOpenTheirCells() {
        for (int l : new int[]{0, 1, 3}) {
            float s = MatterGrid.ACROSS[l], t = MatterGrid.UP[l]; java.util.function.IntBinaryOperator top = (x, z) -> 40 + Math.floorMod(x * 7 + z * 13, 9);
            GameBlocks.Open open = (x, y, z) -> Math.floorMod(x * 31 + y * 17 + z * 11, 5) < 2; int by = Math.floorDiv((int) (40 / t), 16);
            ByteBuffer in = ByteBuffer.allocateDirect(18 * 18 * 18 * 4).order(java.nio.ByteOrder.nativeOrder()), out = ByteBuffer.allocateDirect(18 * 18 * 18 * 4).order(java.nio.ByteOrder.nativeOrder());
            GameBlocks.estimate(l, 1, by, -2, top, open, in); GameBlocks.estimate(l, 1, by, -2, top, null, out); int ways = 0;
            for (int z = 0; z < 18; z++) for (int y = 0; y < 18; y++) for (int x = 0; x < 18; x++) {
                int i = ((z * 18 + y) * 18 + x) * 4; String at = l + ": " + x + " " + y + " " + z;
                if (out.getInt(i) == -1 || !way(open, s, t, by, x, y, z)) { assertEquals(out.getInt(i), in.getInt(i), at); continue; }
                ways++; assertEquals(MatterBlocks.air(1), in.get(i + 3), at);
                assertEquals(way(open, s, t, by, x - 1, y, z) ? -1 : out.get(i), in.get(i), at); assertEquals(way(open, s, t, by, x, y - 1, z) ? -1 : out.get(i + 1), in.get(i + 1), at); assertEquals(way(open, s, t, by, x, y, z - 1) ? -1 : out.get(i + 2), in.get(i + 2), at);
            }
            assertTrue(ways > 500, l + ": " + ways);
        }
    }

    /** The block in the middle of cell (x, y, z) of brick (1, by, -2) with its apron lets gas through. */
    private static boolean way(GameBlocks.Open open, float s, float t, int by, int x, int y, int z) {
        return open.at((int) Math.floor((16 - .5f + x) * s), (int) Math.floor((by * 16 - .5f + y) * t), (int) Math.floor((-32 - .5f + z) * s));
    }

    /** Surface of sample (i, j) of the column of cells (x, z) of brick (1, -2), as the estimate takes it. */
    private static int column(java.util.function.IntBinaryOperator top, float s, int k, int x, int z, int i, int j) {
        return top.applyAsInt((int) Math.floor((16 - 2 + ((x + 1) * k + i + .5f) / k) * s), (int) Math.floor((-32 - 2 + ((z + 1) * k + j + .5f) / k) * s));
    }

    /** Surfaces read eight a frame are those read at once, and a brick is ready only when all of them are. */
    @Test
    void surfacesReadInPiecesAreTheSame() {
        for (int l = 0; l < MatterGrid.LEVELS; l++) {
            java.util.function.IntBinaryOperator land = (x, z) -> 64 + Math.floorMod(x * 7 + z * 13, 23);
            GameBlocks.Columns whole = new GameBlocks.Columns(l, 1, -2, land), parts = new GameBlocks.Columns(l, 1, -2, land);
            org.junit.jupiter.api.Assertions.assertTrue(whole.go(() -> false)); int frames = 1; while (!parts.go(() -> true)) frames++;
            org.junit.jupiter.api.Assertions.assertEquals((whole.n * whole.n + 7) / 8, frames); org.junit.jupiter.api.Assertions.assertArrayEquals(whole.h, parts.h);
            org.junit.jupiter.api.Assertions.assertArrayEquals(whole.least, parts.least); org.junit.jupiter.api.Assertions.assertArrayEquals(whole.most, parts.most);
            org.junit.jupiter.api.Assertions.assertEquals(whole.highest, parts.highest);
        }
    }
}
