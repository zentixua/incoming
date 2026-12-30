package ua.zentix.destruction.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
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
    @Tag("manual")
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

    /** A house of plain stone with a band of windows round it: over them only its corners carry the roof, and it is no island for that. */
    @Test
    void theRoofOfAStoneHouseIsNoIsland() {
        for (Stuff window : new Stuff[]{Stuffs.GLASS, Stuff.AIR}) for (int thick : new int[]{3, 6}) {
            Town t = new Town();
            for (int x = 0; x < 11; x++) for (int z = 0; z < 11; z++) for (int y = 0; y < 12 + thick; y++) {
                boolean wall = x % 10 == 0 || z % 10 == 0, corner = x % 10 == 0 && z % 10 == 0;
                if (wall || y >= 12) t.set(x, y, z, wall && !corner && (y == 5 || y == 6) ? window : Stuffs.ROCK);
            }
            Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
            c.open();
            for (int x = 0; x < 11; x++) for (int z = 0; z < 11; z++) for (int y = 0; y < 3; y++) if (t.at(x, y, z).solid()) c.remove(x, y, z, 0, 0, 0, true);
            c.close();
            run(c);
            assertEquals(0, hangs(c::at, 50, 60), "in the air, of a stone house with a roof " + thick + " thick and windows of " + window.name());
            c.free();
        }
    }

    /** A rugged top of rock on a house of brick: a block of it that stands alone at its height is no island, nor is the rest for its sake. */
    @Test
    void aRuggedRockOnAHouseIsNoIsland() {
        for (int seed : new int[]{1, 2, 9, 10}) {
            var random = new java.util.Random(seed);
            Town t = new Town().house(0, 0, 5, 5, 7, Stuffs.BRICK, Stuffs.BOARDS);
            for (int x = -3; x < 8; x++) for (int z = -3; z < 8; z++) t.box(x, 8, z, x, 11 + random.nextInt(3), z, Stuffs.ROCK);
            Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
            c.open();
            for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int y = 0; y < 3; y++) if (t.at(x, y, z).solid()) c.remove(x, y, z, 0, 0, 0, true);
            c.close();
            run(c);
            assertEquals(0, hangs(c::at, 50, 60), "in the air, of a rock on a house, " + seed);
            c.free();
        }
    }

    /** A tower of boards or brick that somebody built up to a ledge of an island carries the ledge and not the island. */
    @Test
    void aTowerUnderALedgeCarriesNoIsland() {
        for (boolean cut : new boolean[]{true, false}) {
            Stuff s = cut ? Stuffs.ROCK : Stuffs.SOIL;
            Town t = new Town().box(0, 20, 0, 12, 27, 12, s).box(-1, 20, 6, -1, 21, 6, s).box(-1, 0, 6, -1, 19, 6, cut ? Stuffs.BRICK : Stuffs.BOARDS);
            Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
            c.open();
            if (cut) for (int y = 5; y < 8; y++) c.remove(-1, y, 6, 0, 0, 0, true);
            else c.remove(6, 27, 6, 0, 0, 0, true);
            c.close();
            run(c);
            int left = 0;
            for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) for (int y = 20; y < 28; y++) if (c.at(x, y, z).solid()) left++;
            assertEquals(13 * 13 * 8 - (cut ? 0 : 1), left, "of an island over a tower" + (cut ? " that was cut" : ", a block taken off it"));
            c.free();
        }
    }

    /** An island that a thin bridge of its own stone joins to a cliff is one all the same: the bridge cut, or a crater on the island, takes no more than itself. */
    @Test
    void aThinBridgeOfStoneCarriesNoIsland() {
        for (Stuff s : new Stuff[]{Stuffs.ROCK, Stuffs.SOIL}) for (int bridge : new int[]{20, 23, 27}) for (boolean crater : new boolean[]{false, true}) {
            Town t = new Town().box(-30, 0, -10, -8, 27, 22, s).box(0, 20, 0, 12, 27, 12, s).box(-7, bridge, 6, -1, bridge, 6, s);
            Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
            c.open();
            if (crater) for (int x = 5; x < 8; x++) for (int z = 5; z < 8; z++) for (int y = 25; y < 28; y++) c.remove(x, y, z, 0, 0, 0, true);
            else for (int x = -5; x < -2; x++) c.remove(x, bridge, 6, 0, 0, 0, true);
            c.close();
            run(c);
            int left = 0;
            for (int x = 0; x < 13; x++) for (int z = 0; z < 13; z++) for (int y = 20; y < 28; y++) if (c.at(x, y, z).solid()) left++;
            assertEquals(13 * 13 * 8 - (crater ? 27 : 0), left, "of an island of " + s.name() + ", its bridge at " + bridge + (crater ? ", a crater on it" : " cut"));
            c.free();
        }
    }

    /** An island stays when the bridge to it goes, and so does what somebody hung in the air beside the house. */
    @Tag("manual")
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

    /** The world as a crash left it, by what stood in the places the fall had changed: the look knows an island from a rock that has lost its foot. */
    @Tag("manual")
    @Test
    void anIslandHangsOnAfterACrashAndARockWithoutItsFootDoesNot() {
        for (boolean rock : new boolean[]{false, true}) {
            Town t = new Town().box(0, 10, 0, 17, 25, 17, rock ? Stuffs.ROCK : Stuffs.SOIL);
            if (!rock) t.ground = Stuff.AIR;
            // a corner of the island, the whole foot of the rock
            int wide = rock ? 18 : 6, low = rock ? 0 : 10, high = rock ? 9 : 25, n = 0;
            int[] at = new int[wide * wide * (high - low + 1) * 3];
            Stuff[] was = new Stuff[at.length / 3];
            for (int x = 0; x < wide; x++) for (int z = 0; z < wide; z++) for (int y = low; y <= high; y++) {
                at[n * 3] = x;
                at[n * 3 + 1] = y;
                at[n * 3 + 2] = z;
                was[n++] = rock ? Stuffs.CONCRETE : Stuffs.SOIL;
                t.set(x, y, z, Stuff.AIR);
            }
            Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 2);
            c.resume(at, was);
            run(c);
            if (rock) assertTrue(c.count > 5000, c.count + " blocks of the rock came down");
            else assertEquals(0, c.count, "blocks of the island fell");
            c.free();
        }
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

    /** A rock whose foot was blown out comes down though a second charge has hit a house beside it in the same fall. */
    @Tag("manual")
    @Test
    void aSecondHitElsewhereDoesNotMakeTheFirstForgotten() {
        for (int later : new int[]{4, 30}) {
            Town t = new Town().box(0, 12, 0, 17, 27, 17, Stuffs.ROCK).box(6, 0, 6, 11, 11, 11, Stuffs.ROCK).house(40, 0, 8, 8, 5, Stuffs.BRICK, Stuffs.BOARDS);
            Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
            c.open();
            // one block still flies as the second hit comes: the fall is one
            for (int x = 6; x < 12; x++) for (int z = 6; z < 12; z++) for (int y = 4; y < 8; y++) {
                boolean flies = y == 7 && x == 6;
                c.remove(x, y, z, flies ? -15 : 0, flies ? 6 : 0, 0, !flies);
            }
            c.close();
            for (int k = 0; k < later; k++) c.step();
            c.taken();
            assertTrue(c.active(), "the first is over before the second");
            c.open();
            for (int z = 0; z < 4; z++) for (int y = 0; y < 2; y++) c.remove(40, y, z, 0, 0, 0, false);
            c.close();
            run(c);
            assertEquals(0, hangs(c::at, 60, 60), "in the air after a second hit " + later + " steps later");
            c.free();
        }
    }

    /** A spire of rock higher than any mass that is asked what it lies on comes down when its foot goes. */
    @Tag("manual")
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

    /** A building that has lost too much of its foot comes down after a crash too: what is left is measured by how it stood before, not by how the crash left it. */
    @Tag("manual")
    @Test
    void aHalfFelledBuildingGoesOnFalling() {
        Town t = new Town().box(0, 0, 0, 20, 30, 20, Stuffs.BRICK);
        for (int y = 0; y < 30; y += 5) t.box(1, y, 1, 19, y + 3, 19, Stuff.AIR);
        int[] holes = new int[3 * 2000];
        Stuff[] was = new Stuff[2000];
        int n = 0;
        // three corners of the foot are gone, and the walls between them
        for (int x = 0; x <= 20; x++) for (int z = 0; z <= 20; z++) for (int y = 0; y < 3; y++) if (t.at(x, y, z).solid() && (x > 2 || z > 2)) {
            holes[n * 3] = x;
            holes[n * 3 + 1] = y;
            holes[n * 3 + 2] = z;
            was[n++] = t.at(x, y, z);
        }
        int alone = 0;
        for (boolean crash : new boolean[]{false, true}) {
            Town w = new Town().box(0, 0, 0, 20, 30, 20, Stuffs.BRICK);
            for (int y = 0; y < 30; y += 5) w.box(1, y, 1, 19, y + 3, 19, Stuff.AIR);
            if (crash) for (int i = 0; i < n; i++) w.set(holes[i * 3], holes[i * 3 + 1], holes[i * 3 + 2], Stuff.AIR);
            Collapse c = new Collapse(w, 0, 0, 0, 48, 3000, 1);
            if (crash) c.resume(java.util.Arrays.copyOf(holes, n * 3), java.util.Arrays.copyOf(was, n));
            else {
                c.open();
                for (int i = 0; i < n; i++) c.remove(holes[i * 3], holes[i * 3 + 1], holes[i * 3 + 2], 0, 0, 0, true);
                c.close();
            }
            run(c);
            int fell = crash ? c.count : c.count - n;
            if (crash) assertTrue(fell > 1000 && Math.abs(fell - alone) < alone / 5, fell + " blocks come down after a crash, " + alone + " without one");
            alone = fell;
            assertEquals(0, hangs(c::at, 50, 40), "in the air");
            c.free();
        }
    }

    /** What the question at the end of a fall finds comes down, and nothing else: a rock without its foot is no reason to judge the damaged houses beside it anew, whose thousands of blocks came down after a long quiet. */
    @Tag("manual")
    @Test
    void theEndOfAFallTakesOnlyWhatHangs() {
        // in the last ones a block of rubble comes to lie beside the rock: it holds nothing from there
        int[][] holes = {{1, 6, 3}, {1, 12, 7}, {2, 4, 7}, {1, 4, 3}};
        for (int[] h : holes) {
            Town t = Buildings.flats(), other = Buildings.flats();
            for (int x = 0; x < 37; x++) for (int y = 0; y < 36; y++) for (int z = 0; z < 12; z++) if (other.at(x, y, z) != Stuff.AIR) t.set(x, y, z + 15, other.at(x, y, z));
            t.ground = Stuffs.ROCK;
            t.box(-12, 0, 3, -7, 14, 8, Stuffs.ROCK);
            Collapse c = new Collapse(t, 7, 0, 6, 48, 3000, h[0]);
            c.open();
            for (int x = 0; x < h[1]; x++) for (int z = 0; z < 12; z++) for (int y = 0; y < h[2]; y++) c.remove(x, y, z, 0, 0, 0, false);
            for (int x = -12; x < -6; x++) for (int z = 3; z < 9; z++) for (int y = 0; y < 4; y++) c.remove(x, y, z, 0, 0, 0, true);
            c.close();
            int[] before = {-1};
            c.why = s -> {
                if (before[0] < 0 && s.contains("lost their hold")) before[0] = c.count;
            };
            run(c);
            assertTrue(before[0] > 1000, "a rock hangs, and the end of the fall did not find it: " + hangs(c::at, 60, 60));
            assertEquals(6 * 6 * 11, c.count - before[0], "blocks that went with the rock, hole " + h[1] + " x " + h[2]);
            c.free();
        }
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

    /** A server that went down before the rest of a house had lost its hold finds it hanging, and what stood in the holes beside it says that it did not hang before. */
    @Tag("manual")
    @Test
    void aFallCutShortGoesOn() {
        Town t = new Town().box(0, 10, 0, 13, 30, 13, Stuffs.BRICK).box(20, 10, 0, 28, 10, 8, Stuffs.BRICK).box(-20, 10, 0, -8, 16, 12, Stuffs.SOIL);
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
        int[] at = new int[10 * 3 + 3];
        Stuff[] was = new Stuff[11];
        for (int y = 0; y < 10; y++) {
            at[y * 3] = at[y * 3 + 2] = 3;
            at[y * 3 + 1] = y;
            was[y] = Stuffs.BRICK;
        }
        at[30] = -7;
        at[31] = 12;
        at[32] = 5;
        was[10] = Stuffs.SOIL;
        c.resume(at, was);
        run(c);
        assertTrue(c.count >= 21 * 14 * 14, c.count + " of the house came down");
        assertTrue(c.at(24, 10, 4).solid() && c.at(-14, 13, 6).solid(), "a floor beside no hole, an island with one");
        c.free();
    }

    /**
     * A bridge of one arch, 66 clear, loses its foot at one pier. The look at it ended 48 blocks on, in the middle of the span, and what lay past that end was a hold whatever happened: 14 blocks of the
     * deck stuck out from the far pier. It goes on to that pier now: the deck falls as it does to a look without an end.
     */
    @Test
    void aLookDoesNotEndInTheMiddleOfASpan() {
        for (int second : new int[]{-1, 60}) {
            Town t = new Town().box(0, 0, 0, 2, 19, 4, Stuffs.MASONRY).box(69, 0, 0, 71, 19, 4, Stuffs.MASONRY).box(-14, 0, 0, -12, 20, 4, Stuffs.MASONRY).box(83, 0, 0, 85, 20, 4, Stuffs.MASONRY);
            t.box(-12, 20, 0, 83, 20, 4, Stuffs.CONCRETE);
            for (int x = 3; x < 69; x++) {
                double q = (x - 35.5) / 33.5;
                int y = (int) Math.round(8 + 9 * (1 - q * q));
                t.box(x, y - 1, 0, x, y, 4, Stuffs.MASONRY);
                if ((x - 3) % 4 == 0) t.box(x, y + 1, 2, x, 19, 2, Stuffs.MASONRY);
            }
            Collapse c = new Collapse(t, 1, 0, 2, 48, 3000, 1);
            c.open();
            for (int x = 0; x < 12; x++) for (int y = 0; y < 14; y++) for (int z = 0; z < 5; z++) if (t.at(x, y, z).solid()) c.remove(x, y, z, 0, 0, 0, true);
            c.close();
            for (int k = 0; k < second; k++) {
                c.step();
                c.taken();
            }
            if (second > 0) {
                c.open();
                for (int z = 0; z < 5; z++) c.remove(69, 0, z, 0, 0, 0, true);
                c.close();
            }
            run(c);
            int far = 0;
            for (int x = 40; x < 69; x++) for (int z = 0; z < 5; z++) if (c.at(x, 20, z) == Stuffs.CONCRETE) far = Math.max(far, 69 - x);
            assertTrue(far <= 7, "the deck sticks out " + far + " from the far pier, second charge at step " + second);
            c.free();
        }
    }

    /** A salvo along a bridge that goes on past what is seen: the second cut opens a tick after the first, before that one was judged, and is looked at anew. The first half does not count as built so. */
    @Test
    void aSecondCutDoesNotForgiveTheFirst() {
        Town t = new Town().box(0, 14, 0, 400, 14, 4, Stuffs.CONCRETE);
        for (int x = 0; x <= 400; x += 20) t.box(x, 0, 0, x, 13, 4, Stuffs.CONCRETE);
        Cells seen = (x, y, z) -> Math.abs(x - 110) > 96 ? Stuff.UNKNOWN : t.at(x, y, z);
        for (int second : new int[]{165, 172}) {
            Collapse c = new Collapse(seen, 110, 0, 2, 48, 3000, 1);
            for (int tick = 0; tick < 4; tick++) {
                if (tick == 0 || tick == 1) c.open();
                if (tick == 0 || tick == 3) for (int x = -1; x < 2; x++) for (int z = 0; z < 5; z++) c.remove((tick == 0 ? 110 : second) + x, 14, z, 0, 0, 0, true);
                if (tick == 0 || tick == 3) c.close();
                // as the server does: what is knocked out is told first
                c.wait = tick == 0;
                for (int k = 0; k < 3; k++) c.step();
                c.wait = false;
                c.taken();
            }
            run(c);
            int left = 0;
            for (int x = 101; x < 120; x++) for (int z = 0; z < 5; z++) if (c.at(x, 14, z) == Stuffs.CONCRETE) left++;
            assertTrue(left < 40, left + " blocks of 80 are left of the span cut first, the second cut at " + second);
            c.free();
        }
    }

    /**
     * A tower larger than a look. It ended inside the tower, and the next look judged that by what the first had left it to bear: one block mined and another look, as when a fall beside comes to its
     * end, took 83,000 blocks. The second look measures the tower as it stood when the fall began.
     */
    @Tag("manual")
    @Test
    void aSecondLookTakesNothing() {
        Town t = Buildings.core(45, 45, 48, 13, 6, 3, false);
        for (int storey : new int[]{0, 5, 10, 20}) {
            Collapse c = new Collapse(t, 22, 0, 22, 48, 3000, 1);
            c.open();
            c.remove(1, 4 * storey + 3, 6, 0, 0, 0, true);
            c.close();
            run(c);
            int before = c.count;
            c.again();
            run(c);
            assertTrue(c.looks == 2 && c.count - before < 5, "fell of itself " + (c.count - before) + ", looks " + c.looks);
            c.free();
        }
    }

    /** Rubble that came to rest in a house bore nothing of it when the fall began: a second look that measured the house with it as a part lost it again, and thousands of its 7,335 blocks came down of themselves. */
    @Test
    void rubbleIsNoPartOfTheHouseItLiesIn() {
        Collapse c = new Collapse(Buildings.lobby(5, Stuffs.BRICK), 16, 0, 26, 48, 3000, 6);
        c.open();
        for (int x = -4; x <= 4; x++) for (int y = -4; y <= 4; y++) for (int z = -4; z <= 4; z++) if (x * x + y * y + z * z <= 16) c.remove(16 + x, 7 + y, 26 + z, 0, 0, 0, false);
        c.close();
        run(c);
        int before = c.count;
        c.again();
        run(c);
        assertTrue(c.looks == 2 && c.count - before < 20, "fell of itself " + (c.count - before) + " after " + before + ", looks " + c.looks);
        c.free();
    }

    /** A chunk that came into memory after the fall began: what a second charge undermines there comes down like any other house. */
    @Test
    void aHouseSeenOnlyLaterFallsToo() {
        Town t = new Town();
        for (int k = 0; k < 4; k++) t.house(k * 20, 0, 9, 9, 8, Stuffs.BRICK, Stuffs.BOARDS);
        Collapse c = new Collapse((x, y, z) -> x >= 32 ? Stuff.UNKNOWN : t.at(x, y, z), 4, 0, 4, 48, 3000, 1);
        c.open();
        for (int z = 0; z < 9; z++) for (int y = 0; y < 4; y++) c.remove(0, y, z, 0, 0, 0, true);
        c.close();
        run(c);
        c.refresh(t, (x, y, z, k) -> true);
        c.open();
        for (int x = 40; x < 49; x++) for (int z = 0; z < 9; z++) for (int y = 0; y < 4; y++) if (t.at(x, y, z).solid()) c.remove(x, y, z, 0, 0, 0, true);
        c.close();
        run(c);
        int left = 0;
        for (int x = 40; x < 49; x++) for (int z = 0; z < 9; z++) for (int y = 5; y < 9; y++) if (c.at(x, y, z).solid()) left++;
        assertTrue(left < 20, left + " blocks hang over the house's lost foot");
        c.free();
    }

    /** Somebody puts a plant where a post stood while the fall still runs: a second look takes it for a plant, and the deck it stands under goes with the next post. */
    @Test
    void whatIsPutIntoAHoleIsWhatItIs() {
        Town t = new Town().box(0, 8, 0, 12, 8, 2, Stuffs.CONCRETE), then = new Town().box(0, 8, 0, 12, 8, 2, Stuffs.CONCRETE).box(6, 0, 0, 6, 7, 2, Stuffs.PLANT);
        for (int x : new int[]{0, 6, 12}) t.box(x, 0, 0, x, 7, 2, Stuffs.CONCRETE);
        for (int x : new int[]{0, 12}) then.box(x, 0, 0, x, 7, 2, Stuffs.CONCRETE);
        Collapse c = new Collapse(t, 8, 0, 1, 48, 3000, 1);
        c.open();
        for (int y = 0; y < 8; y++) for (int z = 0; z < 3; z++) c.remove(6, y, z, 0, 0, 0, true);
        c.close();
        run(c);
        c.refresh(then, (x, y, z, b) -> false);
        c.open();
        for (int y = 0; y < 8; y++) for (int z = 0; z < 3; z++) c.remove(12, y, z, 0, 0, 0, true);
        c.close();
        run(c);
        assertTrue(c.count > 60, "only " + c.count + " are gone: the deck stands on a plant");
        c.free();
    }
}
