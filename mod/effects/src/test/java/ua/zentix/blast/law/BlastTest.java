package ua.zentix.blast.law;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.base.api.Material;
import ua.zentix.base.api.Shock;
import ua.zentix.destruction.law.Buildings;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Removals;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Stuffs;

class BlastTest {
    static final double TNT = Charge.ofPower(4), CREEPER = Charge.ofPower(3);

    /** Soil below 0, blocks put on it. */
    static final class Yard implements Cells {
        final Map<Long, Stuff> put = new HashMap<>();
        boolean ground = true;

        @Override
        public Stuff at(int x, int y, int z) {
            Stuff s = put.get(Room.key(x, y, z));
            return s != null ? s : ground && y < 0 ? Stuffs.SOIL : Stuff.AIR;
        }

        Yard box(int x0, int y0, int z0, int x1, int y1, int z1, Stuff s) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) put.put(Room.key(x, y, z), s);
            return this;
        }

        /** Hollow box: walls and roof, its floor the ground. */
        Yard house(int x0, int z0, int x1, int z1, int high, Stuff wall, Stuff roof) {
            box(x0, 0, z0, x1, high - 1, z1, wall).box(x0, high, z0, x1, high, z1, roof);
            return box(x0 + 1, 0, z0 + 1, x1 - 1, high - 1, z1 - 1, Stuff.AIR);
        }
    }

    static Blast boom(Cells c, double x, double y, double z, double kg) {
        Blast b = new Blast();
        b.run(c, x, y, z, kg, 0, -1, 0, Blast.CRATER);
        return b;
    }

    static int count(Blast b, Cells c, Stuff s) {
        int n = 0;
        for (int i = 0; i < b.size; i++) if (c.at(Room.x(b.place[i]), Room.y(b.place[i]), Room.z(b.place[i])) == s) n++;
        return n;
    }

    @Test
    void placesPack() {
        for (int[] p : new int[][]{{0, 0, 0}, {-5, -64, 7}, {29_999_999, 319, -29_999_999}}) {
            long k = Room.key(p[0], p[1], p[2]);
            assertEquals(p[0], Room.x(k));
            assertEquals(p[1], Room.y(k));
            assertEquals(p[2], Room.z(k));
        }
    }

    @Test
    void surfacesTurnTheWaveBack() {
        Yard y = new Yard();
        assertEquals(1, Charge.working(y, .5, 30, .5, 1), .01);
        assertEquals(1.8, Charge.working(y, .5, .1, .5, TNT) / TNT, .01);
        y.box(1, 0, -9, 1, 9, 9, Stuffs.BRICK);
        assertTrue(Charge.working(y, .5, .1, .5, TNT) / TNT > 2.2);
    }

    @Test
    void openWaveIsTheSameAllRound() {
        Blast b = boom(new Yard(), .5, .5, .5, TNT);
        for (int r = 2; r < b.wave.radius(); r += 3) {
            assertEquals(1, b.wave.shareAt(.5 + r, 1.5, .5), .01);
            assertEquals(b.wave.peakAt(.5 + r, .5, .5), b.wave.peakAt(.5, .5, .5 - r), 1);
        }
    }

    /** The same house turned and mirrored breaks the same way, but for the unevenness of its material. */
    @Tag("manual")
    @Test
    void sameOnEverySide() {
        int[] side = new int[4];
        for (int k = 0; k < 40; k++) {
            Yard y = new Yard();
            y.house(-7, -7, 7, 7, 4, Stuffs.BRICK, Stuffs.BRICK);
            int up = k;
            Cells c = (a, b, d) -> y.at(a, b, d);
            Blast b = boom((p, q, s) -> c.at(p - up * 100, q, s), .5 + up * 100, .06, .5, TNT);
            for (int i = 0; i < b.size; i++) {
                int px = Room.x(b.place[i]) - up * 100, pz = Room.z(b.place[i]);
                if (px == 7) side[0]++;
                if (px == -7) side[1]++;
                if (pz == 7) side[2]++;
                if (pz == -7) side[3]++;
            }
        }
        System.out.println("walls of a brick house: " + java.util.Arrays.toString(side));
        for (int s : side) assertTrue(s > 0 && Math.abs(s - side[0]) < .15 * side[0], java.util.Arrays.toString(side));
    }

    @Test
    void wallShadesAndTheWaveTurnsRoundIt() {
        Yard y = new Yard().box(4, 0, -5, 4, 7, 5, Stuffs.FIRM);
        Blast b = boom(y, .5, .5, .5, TNT);
        double right = b.wave.shareAt(6.5, 1, .5), later = b.wave.shareAt(14.5, 1, .5), free = b.wave.shareAt(-13.5, 1, .5);
        System.out.printf("behind a wall: 2 m %.2f, 10 m %.2f, open %.2f%n", right, later, free);
        assertTrue(right < .25 && later > right && later < .8 && free > .99);
    }

    @Test
    void closedCellarKeepsItIn() {
        Yard y = new Yard().house(-4, -4, 4, 4, 4, Stuffs.FIRM, Stuffs.FIRM);
        Blast b = boom(y, .5, .5, .5, TNT);
        assertEquals(0, b.wave.shareAt(7.5, 1, .5));
    }

    /** Two to three blocks wide in a field with the game's factor, one block by the law. */
    @Test
    void craterOfATnt() {
        for (double scale : new double[]{1, Blast.CRATER}) {
            Blast b = new Blast();
            b.run(new Yard(), .5, .06, .5, TNT, 0, -1, 0, scale);
            int x0 = 99, x1 = -99, deep = 0;
            for (int i = 0; i < b.size; i++) {
                x0 = Math.min(x0, Room.x(b.place[i]));
                x1 = Math.max(x1, Room.x(b.place[i]));
                deep = Math.max(deep, -Room.y(b.place[i]));
            }
            System.out.printf("tnt on soil x%.1f: %d blocks, %d wide, %d deep%n", scale, b.size, x1 - x0 + 1, deep);
            if (scale == 1) assertEquals(1, b.size); else assertTrue(x1 - x0 >= 1 && x1 - x0 <= 2 && b.size < 12, "wide");
        }
    }

    /** The larger crater opens no floor the cut does not go through. */
    @Test
    void largerCraterOpensNoFloor() {
        for (Material m : new Material[]{Material.BRICK, Material.CONCRETE}) for (int place = 0; place < 60; place++) {
            int at = place * 40;
            Stuff s = Stuff.of(m, 1);
            Cells floor = (x, y, z) -> y == -1 || y < -8 ? s : Stuff.AIR;
            int[] gone = new int[2];
            for (int i = 0; i < 2; i++) {
                Blast b = new Blast();
                b.run(floor, at + .5, .02, .5, 3, 0, -1, 0, i == 0 ? 1 : Blast.CRATER);
                gone[i] = b.size;
            }
            assertEquals(gone[0], gone[1], m + " at " + at);
        }
    }

    /** A house beside the charge gets no less for the larger crater: its wall is not the ground's. */
    @Tag("manual")
    @Test
    void largerCraterSparesNoHouse() {
        for (Stuff wall : new Stuff[]{Stuffs.BRICK, Stuff.of(Material.CONCRETE, 1), Stuff.of(Material.ROCK, 1)}) for (double kg : new double[]{TNT, 50, 150}) for (int gap = 1; gap <= 2; gap++) {
            int[] house = new int[2];
            double[] behind = new double[2];
            for (int i = 0; i < 2; i++) {
                Yard y = new Yard().house(gap, -5, gap + 10, 5, 4, wall, wall);
                Blast b = new Blast();
                b.run(y, .5, .06, .5, kg, 0, -1, 0, i == 0 ? 1 : Blast.CRATER);
                for (int k = 0; k < b.size; k++) if (Room.y(b.place[k]) >= 0) house[i]++;
                behind[i] = b.wave.shareAt(gap + 1.5, 1, .5);
            }
            String where = wall.name() + ", " + kg + " kg, " + gap + " off";
            assertEquals(house[0], house[1], .1 * house[0] + 1, where);
            assertEquals(behind[0], behind[1], .1 * behind[0] + .01, where);
        }
    }

    @Test
    void waterTakesTheBlast() {
        Yard y = new Yard().box(2, 0, -3, 2, 3, 3, Stuffs.BRICK).box(0, 0, 0, 0, 0, 0, Blast.WATER);
        Blast b = boom(y, .5, .06, .5, TNT);
        assertEquals(0, b.size);
        assertEquals(0, b.wave.peakAt(1.5, .5, .5));
        Yard moat = new Yard().box(5, 0, -3, 5, 3, 3, Stuffs.GLASS).box(3, 0, -9, 4, 12, 9, Blast.WATER);
        assertEquals(0, count(boom(moat, .5, .06, .5, TNT), moat, Stuffs.GLASS));
    }

    @Test
    void creeperAtAWall() {
        for (Stuff s : new Stuff[]{Stuffs.BOARDS, Stuffs.BRICK, Stuffs.MASONRY, Stuffs.CONCRETE}) {
            Yard y = new Yard().box(2, 0, -6, 2, 4, 6, s);
            Blast b = boom(y, .5, .06, .5, CREEPER);
            System.out.println("creeper, " + s.name() + " wall at 1.5 m: " + count(b, y, s));
        }
        Yard brick = new Yard().box(2, 0, -6, 2, 4, 6, Stuffs.BRICK);
        assertTrue(count(boom(brick, .5, .06, .5, CREEPER), brick, Stuffs.BRICK) > 3);
    }

    @Test
    void tntInAHouseOpensIt() {
        for (Stuff s : new Stuff[]{Stuffs.BOARDS, Stuffs.BRICK, Stuffs.CONCRETE}) {
            Yard y = new Yard().house(-5, -4, 5, 4, 4, s, Stuffs.BOARDS).box(-5, 1, 0, -5, 2, 1, Stuffs.GLASS).box(5, 0, 0, 5, 1, 0, Stuff.AIR);
            Blast b = boom(y, .5, .06, .5, TNT);
            System.out.printf("tnt in a %s house: %d walls, %d roof, room %.0f m3 %.0f kPa %.0f ms%n", s.name(), count(b, y, s), count(b, y, Stuffs.BOARDS), b.room.volume, b.room.pressure / 1000, b.room.seconds * 1000);
            assertTrue(count(b, y, Stuffs.BOARDS) > 40);
            for (int i = 1; i < b.size; i++) assertTrue(b.seconds[i] >= b.seconds[i - 1]);
        }
    }

    /** From a hole in the roof half the gases go down: the house bursts, from a charge on the roof they go the same way through what it breaks. */
    @Test
    void gasesGoIntoTheRoomThroughAHole() {
        Yard y = new Yard().house(-4, -4, 4, 4, 4, Stuffs.BRICK, Stuffs.BOARDS), holed = new Yard().house(-4, -4, 4, 4, 4, Stuffs.BRICK, Stuffs.BOARDS).box(0, 4, 0, 0, 4, 0, Stuff.AIR);
        Blast in = new Blast(), hole = new Blast(), on = new Blast(), over = new Blast();
        in.run(y, .5, 2, .5, 50, 0, 0, 0, 1);
        hole.run(holed, .5, 4.2, .5, 50, 0, 0, 0, 1);
        on.run(y, .5, 5.05, .5, 50, 0, -1, 0, 1);
        over.run(y, .5, 9, .5, 50, 0, 0, 0, 1);
        int walls = 0;
        for (int a = -4; a <= 4; a++) for (int b = 0; b < 4; b++) for (int c = -4; c <= 4; c++) if (y.at(a, b, c) == Stuffs.BRICK) walls++;
        String told = "share in / hole / on / over: " + in.room.share + " " + hole.room.share + " " + on.room.share + " " + over.room.share + "; walls " + count(in, y, Stuffs.BRICK) + " " + count(hole, holed, Stuffs.BRICK) + " " + count(on, y, Stuffs.BRICK) + " of " + walls;
        System.out.println(told);
        assertEquals(1, in.room.share, 1e-9, told);
        assertEquals(0, over.room.share, told);
        assertTrue(hole.room.share > .3 && hole.room.share < .6 && on.room.share > .3 && on.room.share < .6, told);
        assertTrue(count(hole, holed, Stuffs.BRICK) > walls / 2 && count(on, y, Stuffs.BRICK) <= count(hole, holed, Stuffs.BRICK), told);
    }

    /** In a block of flats 50 kg takes the rooms next to it, not the house; on its wall the last centimetre changes nothing. */
    @Test
    void gasesSpendThemselvesFromRoomToRoom() {
        Cells flats = Buildings.flats();
        Blast in = new Blast(), before = new Blast(), at = new Blast();
        in.run(flats, 9.5, 4.5, 3.5, 50, 0, 0, 0, 1);
        double far = 0;
        for (int i = 0; i < in.size; i++) {
            long p = in.place[i];
            if (flats.at(Room.x(p), Room.y(p), Room.z(p)) == Stuffs.BRICK) far = Math.max(far, Math.hypot(Room.x(p) - 9, Math.hypot(Room.y(p) - 4, Room.z(p) - 3)));
        }
        before.run(flats, 9.5, 4.5, -.05, 50, 0, 0, 1, 1);
        at.run(flats, 9.5, 4.5, 0, 50, 0, 0, 1, 1);
        System.out.println("flats, 50 kg: inside " + in.size + " up to " + far + " m, on the wall " + before.size + " and " + at.size);
        assertTrue(far > 6 && far < 14, "" + far);
        assertEquals(before.size, at.size, 5);
        assertTrue(before.size > 50 && before.size < in.size, before.size + " of " + in.size);
    }

    /** Nine storeys, four sections, a door in every wall across. */
    private static Yard doors() {
        Yard y = new Yard();
        for (int f = 0; f < 9; f++) for (int x = 0; x < 33; x++) for (int z = 0; z < 13; z++) {
            boolean side = x == 0 || z == 0 || x == 32 || z == 12, wall = side || x % 8 == 0 && z != 6 || z == 4 && x % 8 != 3;
            for (int k = 0; k < 3; k++) if (wall) y.box(x, f * 4 + k, z, x, f * 4 + k, z, side && k == 1 && (x + z) % 4 > 1 && x % 8 != 0 ? Stuffs.GLASS : Stuffs.BRICK);
            y.box(x, f * 4 + 3, z, x, f * 4 + 3, z, Stuffs.CONCRETE);
        }
        return y;
    }

    /** Doors do not make one room of a storey: 50 kg on the front takes the rooms by it, whether they are there or not. */
    @Test
    void gasesGoThroughADoorThinner() {
        Yard y = doors();
        Blast b = new Blast();
        b.run(y, 4.5, 9.5, -.05, 50, 0, 0, 1, 1);
        int far = 0;
        for (int i = 0; i < b.size; i++) if (y.at(Room.x(b.place[i]), Room.y(b.place[i]), Room.z(b.place[i])) != Stuffs.GLASS) far = Math.max(far, Room.x(b.place[i]));
        System.out.println("doors, 50 kg: " + b.size + " broken, brick and floors to " + far + " m, room " + b.room.volume + " m3");
        assertTrue(far > 7 && far <= 20 && b.size > 100, b.size + " to " + far);
        assertEquals(66, b.room.volume, 6);
    }

    /** From touching the front to a metre off it the gases that get in only grow less, without a leap. */
    @Tag("manual")
    @Test
    void nextToAWallIsNearlyOnIt() {
        Yard y = doors();
        double last = 1;
        for (double off = .05; off < 1; off += .05) {
            Blast b = new Blast();
            b.run(y, 12.5, 9.5, -off, 50, 0, 0, off <= ua.zentix.destruction.law.Opening.ball(50) ? 1 : 0, 1);
            if (off == .05) assertTrue(b.room.share > .2, "" + b.room.share);
            else assertTrue(b.room.share < last + .05 && b.room.share > last - .2, off + " m: " + b.room.share + " after " + last);
            last = b.room.share;
        }
    }

    /** A wave's memory goes to the next one, and nothing of the wave with it: whatever went off before, the answers are the same. */
    @Test
    void nothingIsLeftOfTheWaveBefore() {
        Yard house = new Yard().house(-7, -7, 7, 7, 4, Stuffs.BRICK, Stuffs.BOARDS);
        double[] kgs = {TNT, 3000, 8, 450, TNT};
        Blast[] first = new Blast[kgs.length];
        for (int i = 0; i < kgs.length; i++) first[i] = boom(house, .5, .5, .5, kgs[i]);
        for (int round = 0; round < 2; round++) for (int i = 0; i < kgs.length; i++) {
            Blast b = boom(house, .5, .5, .5, kgs[i]);
            assertEquals(first[i].size, b.size);
            for (int k = 0; k < b.size; k++) assertTrue(first[i].place[k] == b.place[k] && first[i].vx[k] == b.vx[k] && first[i].vy[k] == b.vy[k] && first[i].vz[k] == b.vz[k] && first[i].seconds[k] == b.seconds[k], "block " + k);
            for (int x = -66; x <= 66; x += 3) for (int y = -2; y <= 66; y += 4) for (int z = -66; z <= 66; z += 3) {
                assertEquals(first[i].wave.peakAt(x, y, z), b.wave.peakAt(x, y, z));
                assertEquals(first[i].wave.impulseAt(x, y, z), b.wave.impulseAt(x, y, z));
            }
            b.free();
            assertEquals(0, b.wave.impulseAt(1, 1, 1));
        }
        assertEquals(0, new Wave().impulseAt(1, 1, 1), "where no wave has been there is none");
    }

    /** A charge that goes off inside rock, behind boards: what is behind the rock is never looked for, where nothing is known there is no end to it. */
    @Test
    void chargeInRockEnds() {
        for (int side = -1; side <= 1; side += 2) {
            int out = side;
            long[] asked = {0};
            Cells c = (x, y, z) -> {
                if (++asked[0] > 5_000_000) fail("it looks on and on: " + x + " " + y + " " + z);
                return x * out > 1 ? Stuff.AIR : x * out == 1 ? Stuffs.BOARDS : Stuffs.ROCK;
            };
            Blast b = new Blast();
            b.run(c, .5, 1.5, .5, TNT, 0, 0, 0, Blast.CRATER);
            assertTrue(b.size > 0, "the boards stand");
        }
    }

    /** What it costs where it costs most, for a look: a warm machine, the wave and all. Ordinary TNT is counted in the tick. */
    @Tag("manual")
    @Test
    void gasesInNarrowPlaces() {
        Cells cave = (x, y, z) -> y > 6 || y < -6 || Math.floorMod(x * 73856093 ^ y * 19349663 ^ z * 83492791, 100) < 45 ? Stuffs.ROCK : Stuff.AIR;
        for (int w = 0; w < 2; w++) {
            Cells c = w == 0 ? cave : doors();
            Blast b = new Blast();
            long best = Long.MAX_VALUE;
            for (int k = 0; k < 8; k++) {
                long t = System.nanoTime();
                b.run(c, w == 0 ? .5 : 4.5, w == 0 ? .5 : 9.5, w == 0 ? .5 : 7.5, TNT, 0, 0, 0, Blast.CRATER);
                best = Math.min(best, System.nanoTime() - t);
            }
            System.out.printf("TNT in %s: %.1f ms, %.0f m3%n", w == 0 ? "a cave" : "flats", best / 1e6, b.room.volume);
            assertTrue(b.room.share > .99 && b.room.volume < 200, b.room.share + " " + b.room.volume);
        }
    }

    /** Gas on both sides of a wall holds it: a partition with a free end, one of two layers, a pillar. */
    @Test
    void evenGasBreaksNothing() {
        for (int thick = 1; thick <= 2; thick++) for (double kg : new double[]{3, 30}) {
            Yard y = new Yard().house(-7, -7, 7, 7, 4, Stuffs.FIRM, Stuffs.FIRM).box(-thick, 0, -6, -1, 3, 0, Stuffs.BRICK).box(3, 0, 3, 2 + thick, 3, 2 + thick, Stuffs.BRICK);
            Room r = new Room();
            r.run(y, -4.5, 1.5, 3.5, kg, new Removals(), new Long2DoubleOpenHashMap(), (a, b, c, d, e, f, g) -> fail(a + " " + b + " " + c + " goes, " + kg + " kg"));
            assertTrue(r.share > .99 && r.pressure > 20e3, r.share + " " + r.pressure);
        }
    }

    /** Walls and roof of a house go in one turn, some of them under the roof still and some under the sky: whatever its size, a blast has an answer. */
    @Tag("manual")
    @Test
    void wallsAndRoofGoTogether() {
        for (int wide = 3; wide <= 9; wide++) for (int high = 2; high <= 4; high++) for (Stuff of : new Stuff[]{Stuffs.BOARDS, Stuffs.BRICK}) for (double kg : new double[]{8, 19, 50}) {
            // the roof lies on half the length of the walls: where they stood it is covered there and open here
            Yard y = new Yard().house(0, 0, wide + 1, 9, high, of, Stuffs.BOARDS).box(0, high, 5, 0, high, 9, Stuff.AIR).box(wide + 1, high, 5, wide + 1, high, 9, Stuff.AIR);
            for (double z : new double[]{1.5, 4.5, 8.5}) {
                Blast b = new Blast();
                b.run(y, 1.5, 1.5, z, kg, 0, 0, 0, 1);
                b.run(y, -.05, 1.5, z, kg, 1, 0, 0, 1);
            }
        }
    }

    /** Small rooms with their doors in one line are rooms too. */
    @Test
    void roomsInARowAreNotOne() {
        for (int deep = 3; deep <= 5; deep++) {
            Yard y = new Yard().house(-1, -1, (deep + 1) * 10 - 1, 3, 3, Stuffs.BRICK, Stuffs.CONCRETE);
            for (int i = 1; i < 10; i++) y.box((deep + 1) * i - 1, 0, 0, (deep + 1) * i - 1, 2, 2, Stuffs.BRICK).box((deep + 1) * i - 1, 0, 1, (deep + 1) * i - 1, 1, 1, Stuff.AIR);
            Blast b = new Blast();
            b.run(y, 4 * (deep + 1) + 1.5, .5, 1.5, 5, 0, 0, 0, 1);
            assertEquals(deep * 9, b.room.volume, 5);
        }
    }

    /** On a roof over the wall between two rooms the gases go into both by the holes beside it, fewer than over a room, and no place gets none. */
    @Test
    void roofOverAWallLetsTheGasesInToo() {
        Yard y = new Yard().house(-7, -4, 7, 4, 3, Stuffs.BRICK, Stuffs.CONCRETE).box(0, 0, -3, 0, 2, 3, Stuffs.BRICK);
        StringBuilder told = new StringBuilder("share by place:");
        double last = -1, least = 1, room = 0;
        boolean steady = true;
        for (double x = -3.5; x <= 4.5; x += .25) {
            Blast b = new Blast();
            b.run(y, x, 4.02, .5, 50, 0, -1, 0, 1);
            double now = b.room.share;
            told.append(String.format(Locale.ROOT, " %.2f=%.2f", x, now));
            // the block of the slab that lies on the wall stays and shades the hole: a step of one block
            if (last >= 0 && Math.abs(now - last) > .3) steady = false;
            if (x == -3.5) room = now;
            least = Math.min(least, now);
            last = now;
        }
        assertTrue(steady && least > .05 && least < .7 * room, told.toString());
    }

    /** On a floor over a cellar: what the hole does not let down stays in the room, none is lost. */
    @Test
    void holeInAFloorLosesNoGas() {
        for (Stuff floor : new Stuff[]{Stuffs.BOARDS, Stuffs.CONCRETE, Stuffs.ROCK}) {
            Yard y = new Yard().box(-5, 0, -5, 5, 8, 5, Stuffs.BRICK).box(-4, 0, -4, 4, 7, 4, Stuff.AIR).box(-4, 4, -4, 4, 4, 4, floor);
            Blast b = new Blast();
            b.run(y, .5, 5.02, .5, 19, 0, -1, 0, 1);
            assertEquals(1, b.room.share, .02, floor + " through " + b.contact.through);
        }
    }

    /** What the wave throws down between two rooms lets the gases into the second one, and not out of the bunker. */
    @Test
    void brokenInnerWallLetsTheGasesOn() {
        Yard y = new Yard().house(-7, -4, 7, 4, 4, Stuffs.FIRM, Stuffs.FIRM).box(0, 0, -3, 0, 3, 3, Stuffs.BRICK).box(6, 0, -3, 6, 3, 3, Stuffs.GLASS);
        // behind the panes is a third place, shut and empty
        y.box(7, 0, -3, 9, 3, 3, Stuff.AIR).box(10, 0, -4, 10, 4, 4, Stuffs.FIRM).box(8, 0, -4, 9, 3, -4, Stuffs.FIRM).box(8, 0, 4, 9, 3, 4, Stuffs.FIRM).box(8, 4, -4, 9, 4, 4, Stuffs.FIRM);
        Long2DoubleOpenHashMap wave = new Long2DoubleOpenHashMap();
        for (int k = 0; k < 4; k++) for (int z = -3; z <= 3; z++) wave.put(Room.key(0, k, z), 10);
        int[] glass = {0};
        Room r = new Room();
        r.run(y, -4.5, 1.5, .5, 12, new Removals(), wave, (a, b, c, d, e, f, g) -> glass[0] += a == 6 ? 1 : 0);
        assertEquals(168, r.volume, 1);
        assertEquals(28, glass[0], 4);
    }

    /** Over a hollow under a metre of stone a charge makes its hole and no more: the gases have gone before it opens. */
    @Test
    void thickSlabLetsLittleGasIn() {
        for (double kg : new double[]{50, 150}) {
            Yard y = new Yard().box(-9, -5, -9, 9, 0, 9, Stuffs.ROCK).box(-8, -4, -8, 8, -1, 8, Stuff.AIR);
            Blast b = new Blast();
            b.run(y, .5, 1.05, .5, kg, 0, -1, 0, 1);
            System.out.printf("slab, %.0f kg: %d of 289, contact %d through %.2f, share %.2f, %.0f kPa%n", kg, count(b, y, Stuffs.ROCK), b.contact.size, b.contact.through, b.room.share, b.room.pressure / 1000);
            assertTrue(count(b, y, Stuffs.ROCK) < (kg < 100 ? 30 : 200));
        }
    }

    /** Through a roof of thin blocks the hole goes further than the charge digs in soil, and what stays of the charge goes after it into the room. */
    @Test
    void aChargeInAThickRoofGoesIntoTheRoomItOpens() {
        for (int thick : new int[]{4, 7}) {
            Yard t = new Yard().box(-20, -20, -20, 20, -1, 20, Stuffs.CONCRETE).box(-3, -thick - 4, -3, 3, -thick - 1, 3, Stuff.AIR);
            Blast b = new Blast();
            b.run(t, .5, .05, .5, 50, 0, -1, 0, 1, Blast.CRATER);
            assertTrue(b.inside != null, thick + " blocks of concrete are open, and nothing goes into the room");
        }
    }

    /** A bomb in rock goes into the bunker it breaks through to, whole walls in it included, and into none further off. */
    @Test
    void bombGoesIntoABunkerNearIt() {
        for (int gap : new int[]{4, 14}) {
            Yard y = new Yard().box(-20, -40, -20, 20, -1, 20, Stuffs.ROCK).box(-5, -10 - gap - 4, -5, 5, -10 - gap - 1, 5, Stuff.AIR).box(-5, -10 - gap - 4, 3, 5, -10 - gap - 1, 3, Stuffs.BRICK);
            Blast b = new Blast();
            b.run(y, .5, .05, .5, 1000, 0, -1, 0, 10, 1);
            System.out.printf("bomb, bunker %d m under it: %.0f kg into it, %d of 44 of its wall, up %.0f kg%n", gap, b.inside == null ? 0 : b.inside.out, count(b, y, Stuffs.BRICK), b.out);
            assertEquals(gap == 4, b.inside != null);
            assertEquals(gap == 4, count(b, y, Stuffs.BRICK) > 30);
            // who stands over it feels nothing of that wave
            if (gap == 4) assertTrue(b.inside.wave.away() < .01, "" + b.inside.wave.away());
        }
    }

    @Test
    void porchHoldsNoGas() {
        Yard y = new Yard().box(-3, 3, -3, 3, 3, 3, Stuffs.BOARDS);
        assertEquals(0, boom(y, .5, .5, .5, TNT).room.pressure);
    }

    /** Death in the open near where the game has it: 20 damage within 4.3 m of TNT, 2.6 m of a creeper. */
    @Test
    void deathReachesAsFarAsTheGames() {
        for (double[] c : new double[][]{{TNT, 4.3}, {CREEPER, 2.6}}) {
            double r = 0, w = c[0] * 1.8;
            while (Harm.share(Harm.front(Shock.peak(r + .1, w), Shock.impulse(r + .1, w), .6), .5) >= 1) r += .1;
            System.out.printf("%.0f kg: half die within %.1f m, push at 3 / 6 / 10 m %.1f %.1f %.1f m/s%n", c[0], r, Harm.push(Shock.peak(3, w), Shock.impulse(3, w), .6),
                    Harm.push(Shock.peak(6, w), Shock.impulse(6, w), .6), Harm.push(Shock.peak(10, w), Shock.impulse(10, w), .6));
            assertTrue(r > c[1] * .75 && r < c[1] * 1.3, "" + r);
        }
    }

    @Tag("manual")
    @Test
    void cost() {
        Yard y = new Yard().house(-5, -4, 5, 4, 4, Stuffs.BRICK, Stuffs.BOARDS);
        Stuff[] flat = new Stuff[160 * 160 * 160];
        for (int i = 0; i < flat.length; i++) flat[i] = y.at(i / 25600 - 80, i / 160 % 160 - 80, i % 160 - 80);
        Cells c = (a, b, d) -> a < -80 || b < -80 || d < -80 || a >= 80 || b >= 80 || d >= 80 ? Stuff.UNKNOWN : flat[((a + 80) * 160 + b + 80) * 160 + d + 80];
        Blast b = new Blast();
        for (double kg : new double[]{CREEPER, TNT, 50, 450}) {
            long best = Long.MAX_VALUE;
            for (int k = 0; k < (kg > 100 ? 15 : 200); k++) {
                long t = System.nanoTime();
                b.run(c, 12.5, .06, .5, kg, 0, -1, 0, 1);
                best = Math.min(best, System.nanoTime() - t);
            }
            System.out.printf("%.0f kg: %d blocks round, %.2f ms, %d broken%n", kg, b.wave.radius(), best / 1e6, b.size);
        }
    }

    /** How far the weakest wall gives way: the front need not be followed further. */
    @Test
    void frontIsFollowedAsFarAsAnythingBreaks() {
        for (double kg : new double[]{1, CREEPER, TNT, 65, 450, 5000}) {
            double w = kg * 1.8, far = 0;
            for (double r = 1; r < 200; r += .25) {
                Yard y = new Yard();
                y.house(-7, -4, 7, 4, 4, Stuffs.BOARDS, Stuffs.BOARDS);
                for (int x = -6; x <= 6; x += 3) if (ua.zentix.destruction.law.Break.breaks(ua.zentix.destruction.law.Break.ask(y, x, 2, -4, Shock.peak(r, w), Shock.impulse(r, w), 0, 0, 1))) far = r;
            }
            System.out.printf("%.0f kg: boards go to %.1f m, there %.1f kPa %.0f Pa s%n", kg, far, Shock.peak(far, w) / 1000, Shock.impulse(far, w));
            assertTrue(Wave.reach(w) == Wave.FURTHEST || Wave.reach(w) >= far, kg + " kg: " + Wave.reach(w));
        }
    }

    /** A stack of 500 going off one after another: every one asks about what the ones before it left. */
    @Tag("manual")
    @Test
    void fiveHundredTnt() {
        Yard y = new Yard().house(-12, -12, 12, 12, 8, Stuffs.BRICK, Stuffs.CONCRETE);
        Blast b = new Blast();
        java.util.Random r = new java.util.Random(1);
        long all = 0, worst = 0;
        int broken = 0;
        for (int k = 0; k < 500; k++) {
            double x = .5 + r.nextGaussian() * 6, z = .5 + r.nextGaussian() * 6;
            int top = 12;
            while (top > -40 && y.at((int) Math.floor(x), top - 1, (int) Math.floor(z)) == Stuff.AIR) top--;
            long t = System.nanoTime();
            b.run(y, x, top + .06, z, TNT, 0, -1, 0, Blast.CRATER);
            t = System.nanoTime() - t;
            all += t;
            worst = Math.max(worst, t);
            for (int i = 0; i < b.size; i++) y.put.put(b.place[i], Stuff.AIR);
            broken += b.size;
        }
        int deep = 0;
        while (y.at(0, -deep - 1, 0) == Stuff.AIR) deep++;
        System.out.printf("500 tnt: %.0f ms in all, worst %.1f ms, %d blocks, %d deep%n", all / 1e6, worst / 1e6, broken, deep);
    }

    /** 500 TNT in one heap: a pit of tens of blocks, in a time a background thread can give. */
    @Test
    void aHeapDigsAPit() {
        Yard y = new Yard();
        Blast b = new Blast();
        long t = System.nanoTime();
        b.run(y, .5, .06, .5, 500 * TNT, 0, -1, 0, Blast.CRATER);
        t = System.nanoTime() - t;
        int deep = 0, wide = 0;
        for (int i = 0; i < b.size; i++) {
            deep = Math.max(deep, -net.minecraft.core.BlockPos.getY(b.place[i]));
            wide = Math.max(wide, net.minecraft.core.BlockPos.getX(b.place[i]));
        }
        System.out.printf("heap of 500 tnt: %d blocks, %d deep, %d wide, %d ms%n", b.size, deep, 2 * wide + 1, t / 1_000_000);
        assertTrue(b.size > 1500 && deep >= 5, b.size + " blocks, " + deep + " deep");
    }

    /** In water a TNT reaches bodies far beyond its reach in air, a deep one further; a wall or a dry gap stops it. */
    @Test
    void waterCarriesTheShock() {
        Yard sea = new Yard().box(-2, -12, -2, 40, -1, 2, Blast.WATER);
        double[] out = new double[2];
        double man = .6 * .6 * 1.8, cod = .5 * .3 * .3;
        for (double deep : new double[]{1.5, 6}) for (double r : new double[]{4, 7, 10, 15, 20, 30}) {
            Water.hit(sea, .5, -deep, .5, TNT, .5 + r, -deep, .5, man, .5, out);
            double m = out[0];
            Water.hit(sea, .5, -deep, .5, TNT, .5 + r, -deep, .5, cod, .5, out);
            System.out.printf("tnt %.1f m deep, body at %.0f m: a man loses %.2f, a cod %.2f, pushed %.1f m/s%n", deep, r, m, out[0], out[1]);
        }
        Water.hit(sea, .5, -6, .5, TNT, 6.5, -6, .5, man, .5, out);
        assertEquals(1, out[0]);
        Water.hit(sea, .5, -1.5, .5, TNT, 30.5, -1.5, .5, man, .5, out);
        assertTrue(out[0] < .5);
        for (Stuff s : new Stuff[]{Stuffs.BRICK, Stuff.AIR}) {
            Yard cut = new Yard().box(-2, -12, -2, 40, -1, 2, Blast.WATER).box(5, -12, -2, 5, -1, 2, s);
            Water.hit(cut, .5, -6, .5, TNT, 10.5, -6, .5, man, .5, out);
            assertEquals(0, out[0]);
        }
    }

    /** What comes out of the water: much from a puddle, nothing from the deep. */
    @Test
    void deepWaterKeepsTheAirQuiet() {
        double[] at = new double[2];
        for (int k = 0; k < 2; k++) {
            Yard pond = new Yard().box(-6, -4, -6, 6, -1, 6, Blast.WATER);
            Blast b = boom(pond, .5, k == 0 ? -.2 : -3.5, .5, TNT);
            assertEquals(0, b.size);
            at[k] = b.wave.peakAt(5.5, 1, .5);
        }
        assertTrue(at[0] > 20_000 && at[1] == 0, at[0] + " " + at[1]);
    }

    /** A buried charge vents nothing where it throws nothing out, and no kilograms go past what the laws look at. */
    @Test
    void deepAndHugeChargesStayWithinTheLaws() {
        assertEquals(1, Charge.vents(64, 0));
        assertEquals(.125, Charge.vents(64, 2), 1e-9);
        assertEquals(0, Charge.vents(64, 4));
        assertEquals(0, Charge.vents(64, 40));
        assertEquals(Charge.MOST, Charge.ofPower(1e6));
        assertEquals(Charge.MOST, Charge.ofPower(Double.POSITIVE_INFINITY));
        assertEquals(96_000, Charge.held(5000 * Charge.ofPower(4)), 1e-6);
        assertEquals(Charge.MOST, Charge.held(50_000 * Charge.ofPower(4)));
    }

    /** Gone into a floor a metre thick a charge opens as wide a hole as on it; less of the floor bends, for it is pushed from both sides. Only what is cut through counts, not the crater. */
    @Tag("manual")
    @Test
    void chargeInAPlateOpensNoLessThanOnIt() {
        for (Material m : new Material[]{Material.BOARDS, Material.BRICK, Material.CONCRETE}) for (double kg : new double[]{3, 10, 30, 100, 1000, 2400}) {
            Stuff s = Stuff.of(m, 1);
            Cells floor = (x, y, z) -> y == -1 || Math.max(Math.abs(x), Math.abs(z)) > 12 && y < 0 || y < -6 ? s : Stuff.AIR;
            int on = 0;
            for (double deep : new double[]{0, .1, .3, .5, .7, .9}) {
                Blast b = new Blast();
                b.run(floor, .5, .02, .5, kg, 0, -1, 0, deep, deep > 0 ? 1 : Blast.CRATER);
                int cut = 0;
                for (int i = 0; i < b.contact.size; i++) if (!b.contact.crater[i]) cut++;
                if (deep == 0) on = cut;
                assertTrue(cut >= on, m.name() + ", " + kg + " kg " + deep + " m in: " + cut + " of " + on);
            }
        }
    }
}
