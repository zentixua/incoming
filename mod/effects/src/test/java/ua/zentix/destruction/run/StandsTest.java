package ua.zentix.destruction.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ua.zentix.destruction.law.Buildings;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Fall;
import ua.zentix.destruction.law.Removals;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Stuffs;
import ua.zentix.destruction.law.Town;

/** A fall has ended when all it touched stands on something that stands, and what hung in the air before it hangs on. */
class StandsTest {
    @BeforeAll
    static void physics() {
        Physics.load(Path.of(System.getProperty("jolt")));
    }

    /** Solid blocks of a box round the origin, {@code far} each way and up to {@code high}, that no way over faces and edges joins to y = -1. */
    private static int hangs(Cells now, int far, int high) {
        Set<Long> seen = new HashSet<>();
        ArrayDeque<int[]> open = new ArrayDeque<>();
        for (int x = -far; x <= far; x++) for (int z = -far; z <= far; z++) if (now.at(x, 0, z).solid() && now.at(x, -1, z).solid() && seen.add(Town.key(x, 0, z))) open.add(new int[]{x, 0, z});
        while (!open.isEmpty()) {
            int[] p = open.poll();
            for (int i = -1; i < 2; i++) for (int j = -1; j < 2; j++) for (int k = -1; k < 2; k++) {
                int x = p[0] + i, y = p[1] + j, z = p[2] + k;
                if (Math.abs(i) + Math.abs(j) + Math.abs(k) > 2 || y < 0 || y > high || Math.max(Math.abs(x), Math.abs(z)) > far || !now.at(x, y, z).solid() || !seen.add(Town.key(x, y, z))) continue;
                open.add(new int[]{x, y, z});
            }
        }
        int n = 0;
        for (int x = -far; x <= far; x++) for (int z = -far; z <= far; z++) for (int y = 0; y <= high; y++) if (now.at(x, y, z).solid() && !seen.contains(Town.key(x, y, z))) n++;
        return n;
    }

    /** A tower of concrete, 14 wide and 40 high. */
    private static Town tower() {
        Town t = new Town();
        for (int y = 0; y < 40; y++) for (int x = 0; x < 14; x++) for (int z = 0; z < 14; z++) if (x == 0 || z == 0 || x == 13 || z == 13 || y % 4 == 3) t.set(x, y, z, Stuffs.CONCRETE);
        return t;
    }

    private static void foot(Collapse c) {
        c.open();
        for (int x = 0; x < 14; x++) for (int z = 0; z < 14; z++) for (int y = 0; y < 3; y++) c.remove(x, y, z, 0, 0, 0, false);
        c.close();
        c.taken();
    }

    private static void run(Collapse c) {
        for (int k = 0; k < 60 * 60 && c.active(); k++) {
            c.step();
            c.taken();
        }
        assertFalse(c.active(), "still falling: " + c.waits());
    }

    /** Stone, soil and what never breaks are ground in the land, not on top of a tower: however thick they lie there, they come down with it. */
    @Test
    void aMassOfStoneOnATowerIsNoGround() {
        for (Stuff top : new Stuff[]{Stuffs.ROCK, Stuffs.SOIL, Stuffs.FIRM}) {
            Town t = tower().box(4, 40, 4, 9, 45, 9, top);
            Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
            foot(c);
            run(c);
            assertEquals(0, hangs(c::at, 50, 60), "in the air, of a tower with " + top.name() + " on it");
            c.free();
            Removals r = new Removals();
            for (int x = 0; x < 14; x++) for (int z = 0; z < 14; z++) for (int y = 0; y < 3; y++) if (t.at(x, y, z).solid()) r.add(x, y, z, 0, 0, 0, false, false);
            assertTrue(Fall.after(t, r, 48).fell.stream().anyMatch(b -> b[1] == 45), "and without motion, " + top.name());
        }
    }

    /** An island stays when the bridge to it goes, and so does what somebody hung in the air beside the house. */
    @Test
    void whatHungBeforeHangsOn() {
        Town t = tower().box(20, 20, 0, 32, 26, 12, Stuffs.SOIL).box(14, 23, 5, 19, 23, 7, Stuffs.BOARDS).box(3, 30, -2, 5, 30, -2, Stuffs.CONCRETE);
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
        foot(c);
        run(c);
        for (int x = 20; x <= 32; x++) for (int z = 0; z <= 12; z++) for (int y = 20; y <= 26; y++) assertTrue(c.at(x, y, z).solid(), "the island at " + x + " " + y + " " + z);
        for (int x = 3; x <= 5; x++) assertTrue(c.at(x, 30, -2).solid(), "what hung by itself at " + x);
        assertEquals(13 * 13 * 7 + 3, hangs(c::at, 50, 60), "and nothing else");
        c.free();
    }

    /** Rubble that comes to lie between a house and a platform somebody hung under it does not make the platform a part of the house. */
    @Test
    void whatRubbleReachesHangsOn() {
        Town t = new Town().box(0, 10, 0, 6, 10, 6, Stuffs.CONCRETE).box(-3, 0, 3, -3, 10, 3, Stuffs.CONCRETE).box(-2, 10, 3, -1, 10, 3, Stuffs.CONCRETE).box(-1, 7, -1, 8, 7, 8, Stuffs.BRICK);
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
        c.open();
        for (int x = -3; x < 0; x++) c.remove(x, 10, 3, 0, 0, 0, true);
        c.close();
        run(c);
        assertTrue(c.count >= 49, "the floor over it came down: " + c.count);
        for (int x = -1; x <= 8; x++) for (int z = -1; z <= 8; z++) assertTrue(c.at(x, 7, z).solid(), "the platform at " + x + " " + z);
        c.free();
    }

    /** An island so large that a look takes it for land loses its crater and not itself, though what is left is no longer so large. */
    @Test
    void aLargeIslandLosesItsCraterAlone() {
        for (int thick : new int[]{3, 6}) {
            int wide = thick == 3 ? 27 : 19;
            Town t = new Town().box(0, 40, 0, wide - 1, 39 + thick, wide - 1, Stuffs.SOIL);
            t.ground = Stuff.AIR;
            Collapse c = new Collapse(t, 0, 40, 0, 48, 3000, 1);
            for (int hit = 0; hit < 2; hit++) {
                c.open();
                for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) for (int y = 40; y < 40 + thick; y++) c.remove(x + hit * 8, y, z, 0, 0, 0, true);
                c.close();
                run(c);
            }
            assertEquals(2 * 49 * thick, c.count, "blocks that left an island " + thick + " thick");
            c.free();
        }
    }

    /** The same after a crash: what the look knew is saved, and the next server leaves the island where it is. */
    @Test
    void aLargeIslandHangsOnAfterACrash() {
        Town t = new Town().box(0, 40, 0, 26, 45, 26, Stuffs.SOIL);
        t.ground = Stuff.AIR;
        Collapse c = new Collapse(t, 0, 40, 0, 48, 3000, 1);
        c.open();
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) for (int y = 40; y < 46; y++) c.remove(x, y, z, 0, 0, 0, true);
        c.close();
        c.step();
        Set<Long> hung = new HashSet<>();
        for (int i = 0; i < c.hung.length; i += 3) hung.add(Town.key(c.hung[i], c.hung[i + 1], c.hung[i + 2]));
        Collapse next = new Collapse(c::at, 0, 40, 0, 48, 3000, 2);
        next.resume(new int[]{6, 42, 3, 3, 42, 6}, (x, y, z) -> hung.contains(Town.key(x, y, z)));
        assertFalse(next.active(), "the island falls");
        next.free();
        c.free();
    }

    /** A second charge on the top of a rock that has just lost its foot does not make it an island. */
    @Test
    void aSecondHitDoesNotHoldWhatTheFirstCutOff() {
        Town t = new Town().box(0, 0, 0, 5, 20, 5, Stuffs.ROCK);
        t.ground = Stuffs.ROCK;
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
        c.open();
        for (int x = 0; x < 6; x++) for (int z = 0; z < 6; z++) for (int y = 0; y < 4; y++) c.remove(x, y, z, 0, 0, 0, x > 0);
        c.close();
        for (int k = 0; k < 6; k++) c.step();
        c.open();
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) c.remove(x, 20, z, 0, 0, 0, true);
        c.close();
        run(c);
        assertTrue(c.count > 600, c.count + " blocks came down");
        assertEquals(0, hangs(c::at, 50, 40), "in the air");
        c.free();
    }

    /** A spire of rock higher than any mass that is asked what it lies on comes down when its foot goes. */
    @Test
    void aSpireWithoutItsFootComesDown() {
        Town t = new Town().box(0, 0, 0, 11, 44, 11, Stuffs.ROCK);
        t.ground = Stuffs.ROCK;
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
        c.open();
        for (int x = 0; x < 12; x++) for (int z = 0; z < 12; z++) for (int y = 0; y < 4; y++) c.remove(x, y, z, 0, 0, 0, true);
        c.close();
        run(c);
        assertTrue(c.count > 6000, c.count + " blocks came down");
        assertEquals(0, hangs(c::at, 60, 60), "in the air");
        c.free();
    }

    /** A tree in the air over a cave's mouth hung there before; the crown of the one felled beside it did not hold it. */
    @Test
    void leavesThatGoTakeNothingWithThem() {
        Town t = new Town().box(0, 0, 0, 0, 6, 0, Stuffs.LOG).box(-2, 5, -2, 2, 7, 2, Stuffs.LEAVES).box(0, 5, 0, 0, 6, 0, Stuffs.LOG).box(3, 5, 0, 3, 9, 0, Stuffs.LOG);
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
        c.open();
        c.remove(0, 0, 0, 0, 0, 0, true);
        c.close();
        run(c);
        assertTrue(c.count > 40, "the tree falls: " + c.count);
        for (int y = 5; y < 10; y++) assertTrue(c.at(3, y, 0).solid(), "the trunk in the air at " + y);
        c.free();
    }

    /** A rock on its foot is land; with the foot gone it hangs, whatever it was. */
    @Test
    void landCutOffFromTheLandComesDown() {
        Town t = new Town().box(0, 0, 0, 5, 20, 5, Stuffs.ROCK);
        t.ground = Stuffs.ROCK;
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
        c.open();
        for (int x = 0; x < 6; x++) for (int z = 0; z < 6; z++) for (int y = 0; y < 4; y++) c.remove(x, y, z, 0, 0, 0, true);
        c.close();
        c.taken();
        run(c);
        assertTrue(c.count > 600, c.count + " blocks came down");
        assertEquals(0, hangs(c::at, 50, 40), "in the air");
        c.free();
    }

    /** The far end of a deck stands beyond what is looked at. Whoever takes its pier while the fall runs tells nobody: the fall asks before it ends. */
    @Test
    void whatLosesItsFarHoldDuringTheFallComesDown() {
        Town t = new Town().box(0, 0, 0, 1, 20, 4, Stuffs.CONCRETE).box(2, 20, 0, 80, 20, 4, Stuffs.CONCRETE).box(79, 0, 0, 80, 19, 4, Stuffs.CONCRETE);
        for (int x = 10; x < 79; x += 5) t.box(x, 0, 0, x, 19, 4, Stuffs.CONCRETE);
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
        c.open();
        for (int y = 0; y < 3; y++) for (int z = 0; z < 5; z++) for (int x = 0; x < 2; x++) c.remove(x, y, z, 0, 0, 0, false);
        for (int x = 10; x < 25; x += 5) for (int y = 0; y < 20; y++) for (int z = 0; z < 5; z++) c.remove(x, y, z, 0, 0, 0, false);
        c.close();
        for (int k = 0; k < 30; k++) {
            c.step();
            c.taken();
        }
        t.box(25, 0, 0, 80, 19, 4, Stuff.AIR);
        run(c);
        assertEquals(0, hangs(c::at, 90, 40), "in the air");
        c.free();
    }

    /** Chains go with what they hang on: in the hall that falls, down to its ground, beside a wall, and under the far end of a deck that only the question at the end finds; one that hung on nothing hangs on. */
    @Test
    void chainsGoWithWhatTheyHangOn() {
        Town t = tower().box(6, 28, 6, 6, 34, 6, Stuffs.FENCE).box(3, 0, 6, 3, 2, 6, Stuffs.FENCE).box(15, 0, 4, 15, 9, 4, Stuffs.MASONRY).box(14, 5, 4, 14, 35, 4, Stuffs.FENCE);
        t.box(14, 35, 9, 80, 35, 11, Stuffs.CONCRETE).box(79, 0, 9, 80, 34, 11, Stuffs.CONCRETE).box(75, 20, 10, 75, 34, 10, Stuffs.FENCE);
        for (int x = 20; x < 79; x += 5) t.box(x, 0, 9, x, 34, 11, Stuffs.CONCRETE);
        t.box(-2, 20, 6, -2, 27, 6, Stuffs.FENCE);
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
        foot(c);
        for (int k = 0; k < 30; k++) {
            c.step();
            c.taken();
        }
        t.box(20, 0, 9, 74, 34, 11, Stuff.AIR).box(76, 0, 9, 80, 34, 11, Stuff.AIR);
        run(c);
        int left = 0;
        for (int x = -10; x <= 90; x++) for (int y = 4; y < 60; y++) for (int z = -10; z <= 20; z++) if (c.at(x, y, z) == Stuffs.FENCE) left++;
        assertEquals(8, left, "links in the air, of them 8 that hung on nothing before");
        c.free();
    }

    /** A stop in the middle of a fall leaves nothing in the air: rubble that lay on what falls from under it comes down too, and is told from where it lay. */
    @Test
    void aStopLeavesNothingInTheAir() {
        for (int seed = 1; seed < 4; seed++) for (int at : new int[]{15, 40, 90}) {
            Collapse c = new Collapse(Buildings.quarter(6, 1, 6), 0, 0, 0, 48, 3000, seed);
            // the world as the server would have it, by what it is told
            Set<Long> gone = new HashSet<>(), lies = new HashSet<>();
            c.open();
            for (int x = 0; x < 6; x++) for (int z = 0; z < 12; z++) for (int y = 8; y < 12; y++) c.remove(x, y, z, 0, 0, 0, false);
            c.close();
            for (int k = 0; k < at; k++) {
                tell(c, gone, lies);
                c.step();
            }
            tell(c, gone, lies);
            c.finish();
            tell(c, gone, lies);
            assertFalse(c.active());
            Town was = Buildings.quarter(6, 1, 6);
            assertEquals(0, hangs(c::at, 50, 40), "in the air, seed " + seed + ", stopped after " + at);
            assertEquals(0, hangs((x, y, z) -> lies.contains(Town.key(x, y, z)) ? Stuffs.BRICK : gone.contains(Town.key(x, y, z)) ? Stuff.AIR : was.at(x, y, z), 50, 40), "in the world");
            c.free();
        }
    }

    private static void tell(Collapse c, Set<Long> gone, Set<Long> lies) {
        for (int i = 0; i < c.left.size(); i++) {
            long k = Town.key(c.leftX(i), c.leftY(i), c.leftZ(i));
            if (!lies.remove(k)) assertTrue(gone.add(k), "left twice");
        }
        for (Collapse.Rest r : c.rests) assertTrue(lies.add(Town.key(r.x(), r.y(), r.z())), "two in one cell");
        c.taken();
    }

    /** A server that went down before the rest of a house had lost its hold finds it hanging, and the holes beside it say that it did not hang before. */
    @Test
    void aFallCutShortGoesOn() {
        Town t = new Town().box(0, 10, 0, 13, 30, 13, Stuffs.BRICK).box(20, 10, 0, 28, 10, 8, Stuffs.BRICK).box(-20, 10, 0, -8, 16, 12, Stuffs.SOIL);
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
        // the island is known to have hung: the fall had a hole in it
        c.resume(new int[]{3, 9, 3, 13, 9, 13, -8, 9, 5}, (x, y, z) -> x == -14 && y == 13 && z == 6);
        assertTrue(c.active());
        run(c);
        assertTrue(c.count >= 21 * 14 * 14, c.count + " of the house came down");
        assertTrue(c.at(24, 10, 4).solid() && c.at(-14, 13, 6).solid(), "a floor beside no hole, an island");
        c.free();
    }
}
