package ua.zentix.destruction.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.destruction.law.Buildings;
import ua.zentix.destruction.law.Opening;
import ua.zentix.destruction.law.Removals;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Stuffs;
import ua.zentix.destruction.law.Town;

class CollapseTest {
    @BeforeAll
    static void physics() {
        Physics.load(Path.of(System.getProperty("jolt")));
    }

    static int box(Collapse c, int x0, int y0, int z0, int x1, int y1, int z1) {
        int n = 0;
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) if (c.remove(x, y, z, 0, 1, -3, false)) n++;
        return n;
    }

    /** What the lists of changes add up to. */
    static final class World {
        final LongOpenHashSet gone = new LongOpenHashSet(), lies = new LongOpenHashSet();
        int most, bits;

        void take(Collapse c) {
            for (int b : c.left) if (!lies.remove(Town.key(c.cellX(b) - c.x0, c.cellY(b) - c.y0, c.cellZ(b) - c.z0))) gone.add(Town.key(c.cellX(b) - c.x0, c.cellY(b) - c.y0, c.cellZ(b) - c.z0));
            for (Collapse.Rest r : c.rests) assertTrue(lies.add(Town.key(r.x() - c.x0, r.y() - c.y0, r.z() - c.z0)), "two blocks in one cell");
            most = Math.max(most, c.pieces.size());
            bits += c.crumbs.size();
            c.taken();
        }
    }

    static World run(String name, Collapse c) {
        World w = new World();
        w.take(c);
        int k = 0;
        long worst = 0, at = System.nanoTime();
        for (; k < 60 * 60 && c.active(); k++) {
            long t = System.nanoTime();
            c.step();
            worst = Math.max(worst, System.nanoTime() - t);
            w.take(c);
        }
        double all = (System.nanoTime() - at) / 1e6;
        System.out.printf("%-26s %.1f s long, %4d gone, %4d lie, %4d bits, %4d pieces at most; %.0f ms (frame %.0f, physics %.0f, pieces %.0f), worst step %.1f ms%n", name, k / 60.0, w.gone.size(),
                w.lies.size(), w.bits, w.most, all, c.nsFrame / 1e6, c.nsPhysics / 1e6, c.nsPieces / 1e6, worst / 1e6);
        assertFalse(c.active(), "still running after a minute");
        return w;
    }

    /** Dust is of the energy a fall has and no longer than it: no more broke than the house could give by coming down, and nothing gives once its last piece lies. */
    @Test
    void dustIsOfTheFallAndEndsWithIt() {
        Town house = Buildings.tower();
        double falls = 0, broke = 0;
        for (int x = 0; x < 7; x++) for (int y = 0; y < 38; y++) for (int z = 0; z < 7; z++) falls += house.at(x, y, z).mass() * Collapse.G * y;
        Collapse c = new Collapse(house, 0, 0, 0, 48, 3000, 1);
        c.open();
        for (int x = 0; x < 7; x++) for (int y = 0; y < 4; y++) for (int z = 0; z < 7; z++) c.remove(x, y, z, 0, 0, 0, false);
        c.close();
        c.taken();
        int moved = 0, gave = 0, k = 0;
        for (; k < 60 * 60 && c.active(); k++) {
            boolean moves = !c.pieces.isEmpty();
            c.step();
            if (moves || !c.pieces.isEmpty()) moved = k;
            for (Collapse.Blow b : c.blows) {
                broke += b.broke();
                gave = k;
            }
            c.taken();
        }
        // what the pieces were told to do is over; a while later still nothing
        for (int i = 0; i < 120; i++) c.step();
        assertTrue(c.blows.isEmpty(), "dust after the fall");
        assertTrue(gave > 0 && gave <= moved, gave + " of " + moved);
        assertTrue(broke > .1 * falls && broke < falls, broke + " J of " + falls);
        c.free();
    }

    /**
     * No blow tells more than the pieces had to lose in that step, however they break: a slab that went to bits told the energy of its crumbs with that of the
     * whole and once more by themselves, a sixth too much.
     */
    @Tag("manual")
    @Test
    void aPieceThatBreaksTellsItsEnergyOnce() {
        double had = 0, told = 0;
        for (int seed = 1; seed < 12; seed++) {
            Collapse c = new Collapse((x, y, z) -> y < 0 ? Stuffs.CONCRETE : y == 8 && x >= 0 && x < 3 && z >= 0 && z < 3 || x == 0 && z == 0 && y >= 0 && y < 8 ? Stuffs.BRICK : Stuff.AIR, 0, 0, 0, 16, 3000, seed);
            c.open();
            for (int y = 0; y < 8; y++) c.remove(0, y, 0, 0, 0, 0, true);
            c.close();
            c.taken();
            had += 9 * Stuffs.BRICK.mass() * Collapse.G * 8;
            for (int k = 0; k < 3000 && c.active(); k++) {
                c.step();
                for (Collapse.Blow b : c.blows) {
                    told += b.joules();
                    assertTrue(b.broke() <= b.joules() * 1.0001, b.toString());
                }
                c.taken();
            }
            c.free();
        }
        assertTrue(told > .9 * had && told < 1.02 * had, told / had + " of the energy");
    }

    /** What burnt through or was washed out had no blow: it is heard as it goes and gives no dust. A block ground up by an event gives it. */
    @Test
    void whatBurnsThroughGivesNoDust() {
        for (boolean burnt : new boolean[]{true, false}) {
            Collapse c = new Collapse((x, y, z) -> y < 0 ? Stuffs.SOIL : x == 0 && y == 0 && z == 0 ? Stuffs.LOG : Stuff.AIR, 0, 0, 0, 48, 3000, 1);
            if (burnt) c.weakened(0, 0, 0, 0);
            else c.remove(0, 0, 0, 0, 0, 0, true);
            assertEquals(1, c.crumbs.size());
            assertEquals(burnt ? 0 : 80 * Stuffs.LOG.mass(), c.blows.stream().mapToDouble(Collapse.Blow::broke).sum(), 1e-3);
            assertTrue(c.blows.stream().mapToDouble(Collapse.Blow::joules).sum() > 0, "heard");
            c.free();
        }
    }

    @Tag("manual")
    @Test
    void theEndOfABlockComesDown() {
        Collapse c = new Collapse(Buildings.flats(), 0, 0, 0, 48, 3000, 1);
        c.open();
        box(c, 0, 0, 0, 5, 7, 11);
        c.close();
        World w = run("flats, two lower storeys", c);
        assertTrue(w.gone.size() > 1200 && w.lies.size() > 150);
        for (long k : w.gone) assertTrue((k >> 40) - 4096 < 24, "the far end stands");
        c.free();
        // a log may ask after the end: the physics is gone, and a question to it would stop the whole game
        assertFalse(c.waits().contains("bodies"), c.waits());
    }

    /** A fire weakens a house block by block, tick after tick: the house is not taken in anew for each of them, and what burnt through still brings it down. */
    @Tag("manual")
    @Test
    void aFireDoesNotLookAtTheHouseForEveryBlock() {
        Collapse c = new Collapse(Buildings.flats(), 0, 0, 0, 48, 3000, 1);
        // far apart, so that none lies in the look the one before has asked for
        for (int k = 0; k < 60; k++) {
            for (int x = 0; x < 37; x += 6) c.weakened(x, k % 3, k / 3 % 12, .9f);
            c.step();
        }
        assertEquals(0, c.looks, "nobody asks for a look at boards that have only begun to burn");
        for (int k = 0; k < 180; k++) {
            for (int x = 0; x < 18; x++) if (k % 12 == x % 12) for (int y = 0; y < 3; y++) c.weakened(x, y, k / 12 % 12, 0);
            c.step();
            c.taken();
        }
        run("flats, burnt from below", c);
        System.out.println("fire: " + c.looks + " looks");
        assertTrue(c.looks > 0 && c.looks <= 5, c.looks + " looks in three seconds");
        assertTrue(c.count > 1000, c.count + " blocks came down");
        c.free();
    }

    /** A shelf that burns in a house is seen to go, and the house is not worked out for it, whether it is known to bear nothing or that has to be asked. */
    @Test
    void aBurntShelfAsksForNoLook() {
        for (boolean bears : new boolean[]{false, true}) {
            Town t = Buildings.flats().set(3, 4, 3, Stuffs.GOODS);
            Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
            for (float left : new float[]{.9f, .6f, .3f, 0}) {
                c.weakened(3, 4, 3, left, bears);
                c.step();
            }
            World w = run("a shelf in flats, " + (bears ? "asked about" : "not asked about"), c);
            assertEquals(0, c.looks, "looks");
            assertEquals(1, w.gone.size());
            c.free();
        }
    }

    private static ua.zentix.destruction.law.Cells posts(Stuff one, Stuff two) {
        return (x, y, z) -> y < 0 ? Stuffs.SOIL : y == 6 && x >= 0 && x < 5 && z >= 0 && z < 3 ? Stuffs.BRICK : z == 1 && y < 6 && y >= 0 ? x == 2 ? one : x == 4 ? two : Stuff.AIR : Stuff.AIR;
    }

    /** One post burns and the slab stands on the other, which goes by another fall: asked again, the slab comes down. */
    @Test
    void aSlabWhosePostsWentToTwoFallsComesDown() {
        Collapse c = new Collapse(posts(Stuffs.BRICK, Stuffs.LOG), 0, 0, 0, 48, 3000, 1);
        for (int y = 0; y < 6; y++) c.weakened(4, y, 1, 0);
        run("one post burnt", c);
        assertEquals(0, c.looks, "it stands on the other");
        c.refresh(posts(Stuff.AIR, Stuff.AIR), (x, y, z, b) -> false);
        c.again();
        run("the other taken by another fall", c);
        assertTrue(c.count >= 21, c.count + " blocks came down");
        c.free();
    }

    /** The world as the fall has made it by now. */
    private static ua.zentix.destruction.law.Cells seen(Collapse c) {
        java.util.Map<Long, Stuff> all = new java.util.HashMap<>();
        for (int x = -20; x < 50; x++) for (int y = -8; y < 50; y++) for (int z = -20; z < 50; z++) all.put(Town.key(x, y, z), c.at(x, y, z));
        return (x, y, z) -> all.getOrDefault(Town.key(x, y, z), y < 0 ? Stuffs.SOIL : Stuff.AIR);
    }

    /** What another fall left lying in the gap of this house is no part of it: it shifts as long as that fall goes on, and the house is not looked at again for it. Something built there is. */
    @Test
    void rubbleOfAnotherFallCallsForNoLook() {
        for (boolean loose : new boolean[]{true, false}) {
            Collapse c = new Collapse(Buildings.flats(), 0, 0, 0, 48, 3000, 1);
            c.open();
            for (int x = 0; x < 4; x++) for (int y = 1; y < 4; y++) c.remove(x, y, 0, 0, 0, 0, true);
            c.close();
            run("a hole in a front", c);
            int looks = c.looks, went = c.count;
            for (int step = 0; step < 4; step++) {
                int at = step;
                Lying theirs = new Lying();
                if (loose) theirs.add(at, 1, 0);
                Collapse.Own own = (x, y, z, b) -> b >= 0;
                ua.zentix.destruction.law.Cells is = seen(c);
                c.refresh((x, y, z) -> x == at && y == 1 && z == 0 ? Stuffs.BRICK : y > 0 && y < 4 && x >= 0 && x < 4 && z == 0 ? Stuff.AIR : is.at(x, y, z), own, theirs);
                c.again();
                run("something else lies in the hole", c);
                assertEquals(Stuffs.BRICK, c.at(at, 1, 0), "what flies meets it all the same");
            }
            if (loose) assertEquals(looks, c.looks, "looks for rubble");
            else assertTrue(c.looks > looks, "looks for what was built");
            c.anew();
            run("looked at anew", c);
            assertTrue(c.count - went < 20, c.count - went + " blocks fell of themselves");
            c.free();
        }
    }

    /** A heap of another fall lay there before this one began, and a slab leans on it: told that it is rubble the slab stays; when the heap goes it is so many blocks less, and the slab comes down. */
    @Test
    void aHeapThatLayThereBeforeIsAPartOfWhatWasLookedAt() {
        Lying heap = new Lying();
        for (int y = 0; y < 6; y++) heap.add(2, y, 1);
        Collapse c = new Collapse(posts(Stuffs.BRICK, Stuffs.LOG), 0, 0, 0, 48, 3000, 1);
        c.open();
        for (int y = 0; y < 6; y++) c.remove(4, y, 1, 0, 0, 0, true);
        c.close();
        run("a slab on a post and a heap loses the post", c);
        int looks = c.looks, went = c.count;
        for (int k = 0; k < 3; k++) {
            c.refresh(seen(c), (x, y, z, b) -> b >= 0, heap);
            c.again();
            run("told of the heap", c);
        }
        assertEquals(looks, c.looks, "looks");
        assertEquals(went, c.count, "blocks that fell for being told");
        ua.zentix.destruction.law.Cells is = seen(c);
        c.refresh((x, y, z) -> heap.at(x, y, z) ? Stuff.AIR : is.at(x, y, z), (x, y, z, b) -> b >= 0, new Lying());
        run("the heap is gone", c);
        assertEquals(looks, c.looks, "looks");
        assertEquals(went + 15, c.count, "the slab");
        c.free();
    }

    /** A large heap of another fall comes to lie in the house: looked at anew the house is measured as it stood when the fall began, without the heap, and nothing falls of itself. */
    @Test
    void aHeapThatCameIsNoPartOfTheHouse() {
        Collapse c = new Collapse(Buildings.flats(), 0, 0, 0, 48, 3000, 1);
        c.open();
        for (int y = 1; y < 3; y++) c.remove(0, y, 0, 0, 0, 0, true);
        c.close();
        run("a corner", c);
        int went = c.count;
        Lying heap = new Lying();
        ua.zentix.destruction.law.Cells is = seen(c);
        for (int x = 1; x < 9; x++) for (int z = 1; z < 9; z++) for (int y = 0; y < 8; y++) if (is.at(x, y, z).form() == Stuff.Form.VOID) heap.add(x, y, z);
        c.refresh((x, y, z) -> heap.at(x, y, z) ? Stuffs.BRICK : is.at(x, y, z), (x, y, z, b) -> b >= 0, heap);
        int looks = c.looks;
        c.anew();
        run("a heap in it, looked at anew", c);
        assertEquals(looks + 1, c.looks);
        assertEquals(went, c.count, "blocks that fell of themselves");
        c.free();
    }

    /** What lies of this fall burns away, piece by piece: what lay on it comes down, and the house is not looked at again. */
    @Test
    void rubbleThatBurnsCallsForNoLook() {
        Collapse c = new Collapse(Buildings.flats(), 0, 0, 0, 48, 3000, 1);
        c.open();
        for (int x = 0; x < 8; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 8; z++) c.remove(x, y, z, 0, 0, 0, false);
        c.close();
        World w = run("a corner of flats", c);
        int looks = c.looks, went = c.count, burnt = 0;
        List<int[]> lies = new ArrayList<>();
        for (int x = -12; x < 24; x++) for (int y = 0; y < 12; y++) for (int z = -12; z < 24; z++) if (w.lies.contains(Town.key(x, y, z))) lies.add(new int[]{x, y, z});
        for (int k = 0; k < lies.size() && burnt < 12; k += 7) {
            int x = lies.get(k)[0], y = lies.get(k)[1], z = lies.get(k)[2];
            if (!c.at(x, y, z).solid()) continue;
            ua.zentix.destruction.law.Cells is = seen(c);
            c.refresh((px, py, pz) -> px == x && py == y && pz == z ? Stuff.AIR : is.at(px, py, pz), (px, py, pz, at) -> at >= 0 && !(px == x && py == y && pz == z));
            burnt++;
            run("a piece of rubble burnt", c);
        }
        assertTrue(burnt > 3, burnt + " burnt");
        assertEquals(looks, c.looks, "looks");
        assertTrue(c.count - went < 5, c.count - went + " blocks of the house came down");
        c.free();
    }

    /** Another fall takes the posts of a slab this one knows: they are blocks less, no reason to look at the whole anew, and the slab comes down. */
    @Test
    void whatAnotherFallTookIsLessInTheSameLook() {
        Collapse c = new Collapse(posts(Stuffs.BRICK, Stuffs.LOG), 0, 0, 0, 48, 3000, 1);
        c.open();
        c.remove(0, 6, 0, 0, 0, 0, true);
        c.close();
        run("a corner of a slab on two posts", c);
        assertEquals(1, c.looks);
        int went = c.count;
        ua.zentix.destruction.law.Cells is = seen(c);
        c.refresh((x, y, z) -> y >= 0 && y < 6 ? Stuff.AIR : is.at(x, y, z), (x, y, z, b) -> b >= 0);
        run("the posts taken by another fall", c);
        assertEquals(1, c.looks, "looks");
        assertTrue(c.count - went >= 14, c.count - went + " blocks came down");
        c.free();
    }

    /** What is built where a post has burnt stands there for the fall too. */
    @Test
    void aPostBuiltAnewBears() {
        Collapse c = new Collapse(posts(Stuffs.BRICK, Stuffs.LOG), 0, 0, 0, 48, 3000, 1);
        for (int y = 0; y < 6; y++) c.weakened(4, y, 1, 0);
        run("one post burnt", c);
        c.refresh(posts(Stuffs.BRICK, Stuffs.BRICK), (x, y, z, b) -> false);
        for (int y = 0; y < 6; y++) assertEquals(Stuffs.BRICK, c.at(4, y, 1));
        c.free();
    }

    /** What fire took is first asked about close by, and what comes down is what the widest look from the beginning brings down. */
    @Tag("manual")
    @Test
    void aNearLookFellsWhatAWideOneDoes() {
        int[][] burnt = {{0, 0, 0, 2, 2, 11}, {0, 0, 0, 14, 2, 5}, {18, 0, 0, 18, 2, 0}, {6, 1, 1, 7, 2, 10}, {14, 3, 0, 15, 5, 0}, {29, 0, 9, 30, 2, 12}, {13, 7, 9, 14, 8, 10}};
        Town[] towns = {Buildings.flats(), Buildings.quarter(4, 2, 6), Buildings.lobby(6, Stuffs.CONCRETE)};
        for (Town t : towns) for (int[] b : burnt) {
            int[] went = new int[2];
            for (int wide = 0; wide < 2; wide++) {
                Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
                if (wide == 1) c.asksNear = false;
                for (int x = b[0]; x <= b[3]; x++) for (int y = b[1]; y <= b[4]; y++) for (int z = b[2]; z <= b[5]; z++) if (c.at(x, y, z).solid()) c.weakened(x, y, z, 0);
                went[wide] = run(wide == 1 ? "burnt, looked at widely" : "burnt, looked at near", c).gone.size();
                c.free();
            }
            assertEquals(went[1], went[0], "asked close by first");
        }
    }

    /** A fire goes from block to block through a house, each losing its strength bit by bit. */
    private static Collapse burns(Town t, long seed, boolean keeps) {
        SplittableRandom rnd = new SplittableRandom(seed);
        Collapse c = new Collapse(t, 13, 0, 13, 48, 3000, 1);
        c.keepsNear = keeps;
        int y0 = 3 + 4 * rnd.nextInt(3), x = rnd.nextInt(27), z = rnd.nextInt(30);
        List<int[]> lit = new ArrayList<>();
        for (int tick = 0; tick < 700; tick++) {
            if (tick % 20 == 0 && tick < 400) {
                x = Math.clamp(x + rnd.nextInt(5) - 2, 0, 26);
                z = Math.clamp(z + rnd.nextInt(5) - 2, 0, 36);
                lit.add(new int[]{x, y0 + rnd.nextInt(3) - 1, z, tick, rnd.nextInt(3)});
            }
            // a third of them only chars
            for (int[] b : lit) if ((tick - b[3]) % 40 == 0 && tick - b[3] <= (b[4] == 0 ? 80 : 200) && c.at(b[0], b[1], b[2]).solid()) c.weakened(b[0], b[1], b[2], 1 - (tick - b[3]) / 200f);
            for (int k = 0; k < 3; k++) c.step();
            c.taken();
        }
        return c;
    }

    /** What the last answer knew is kept for the next: a fire that goes on through a house brings down, block for block and in the same order, what it does with the house asked anew every second. */
    @Test
    void aFireAskedAboutBitByBitFellsTheSame() {
        int fell = 0, stood = 0;
        for (Town t : new Town[]{Buildings.lobby(4, Stuffs.BOARDS), Buildings.lobby(4, Stuffs.CONCRETE), Buildings.flats()}) for (long seed = 1; seed <= 3; seed++) {
            Collapse kept = burns(t, seed, true), anew = burns(t, seed, false);
            assertEquals(anew.count, kept.count, "blocks that went, fire " + seed);
            for (int i = 0; i < kept.count; i++) assertTrue(kept.fromX[i] == anew.fromX[i] && kept.fromY[i] == anew.fromY[i] && kept.fromZ[i] == anew.fromZ[i], "block " + i + " of fire " + seed);
            if (kept.looks > 0) fell++;
            else stood++;
            kept.free();
            anew.free();
        }
        assertTrue(fell > 0 && stood > 0, fell + " fires brought something down, " + stood + " nothing");
    }

    /** Blocks that char here and there in a house and stay ask about it once a second; the house is taken in anew only when the fire has left its corners, not every time. */
    @Test
    void aFireThatFellsNothingLooksAnewOnlyWhereItGoesOn() {
        Collapse c = new Collapse(Buildings.flats(), 0, 0, 0, 48, 3000, 1);
        int[][] at = {{0, 3, 0}, {36, 31, 11}, {5, 7, 3}, {20, 11, 8}, {12, 15, 5}, {30, 19, 9}, {9, 23, 2}, {25, 27, 7}};
        for (int s = 0; s < 40; s++) {
            int[] b = at[s % at.length];
            c.weakened(b[0], b[1], b[2], .74f - s / at.length * .05f);
            for (int k = 0; k < 66; k++) c.step();
            c.taken();
        }
        assertEquals(0, c.count, "blocks came down");
        assertEquals(0, c.looks, "wide looks");
        assertTrue(c.nears <= at.length, c.nears + " near looks");
        c.free();
    }

    /** Timber of a mine touches the roof of a cave, and that goes on for miles: what burns there is asked about without going along it. */
    @Test
    void aFireInAMineDoesNotGoAlongTheCaves() {
        Town t = Buildings.caves();
        int burnt = 0;
        for (int x = 40; x < 120; x += 3) {
            int y = 10;
            while (y < 60 && !(t.at(x, y, 80).form() == Stuff.Form.VOID && t.at(x, y - 1, 80).solid() && t.at(x, y + 2, 80).form() == Stuff.Form.VOID)) y++;
            int top = y;
            while (top < 70 && !t.at(x, top, 80).solid()) top++;
            // a higher prop falls over, which is another law
            if (top - y > 6) continue;
            t.box(x, y, 80, x, top - 2, 80, Stuffs.FENCE).set(x, top - 1, 80, Stuffs.BOARDS);
            Collapse c = new Collapse(t, x, top - 1, 80, 48, 3000, 1);
            c.weakened(x, top - 1, 80, 0);
            for (int k = 0; k < 6; k++) c.step();
            assertEquals(1, c.count, "blocks gone at " + x);
            assertEquals(0, c.looks, "wide looks at " + x);
            assertTrue(c.nears > 0 && c.widest() < 700, c.widest() + " blocks looked at for one board at " + x);
            c.free();
            burnt++;
        }
        assertTrue(burnt > 7, burnt + " places for a prop");
    }

    /** Where a block burns in a house the bonds beside it yield and hand their load on: a house that is seen whole, and of which nothing comes down for it, is not looked at once more. */
    @Test
    void bondsThatOnlyYieldAskForNoWideLook() {
        Town t = new Town().house(0, 0, 15, 15, 4, Stuffs.BRICK, Stuffs.CONCRETE).box(7, 0, 1, 7, 3, 13, Stuffs.BRICK).box(0, 5, 0, 14, 8, 0, Stuffs.BRICK).box(0, 5, 14, 14, 8, 14, Stuffs.BRICK);
        t.box(0, 5, 1, 0, 8, 13, Stuffs.BRICK).box(14, 5, 1, 14, 8, 13, Stuffs.BRICK).box(0, 9, 0, 14, 9, 14, Stuffs.CONCRETE);
        for (int[] b : new int[][]{{14, 8, 5, 14, 8, 8}, {7, 2, 4, 7, 3, 6}, {5, 8, 11, 7, 8, 14}, {0, 8, 7, 0, 8, 10}}) {
            Collapse c = new Collapse(t, b[0], b[1], b[2], 48, 3000, 1);
            int burnt = 0;
            for (int x = b[0]; x <= b[3]; x++) for (int y = b[1]; y <= b[4]; y++) for (int z = b[2]; z <= b[5]; z++) if (c.at(x, y, z).solid()) {
                c.weakened(x, y, z, 0);
                burnt++;
            }
            for (int k = 0; k < 120; k++) c.step();
            assertEquals(burnt, c.count, "blocks gone");
            assertEquals(0, c.looks, "wide looks");
            c.free();
        }
    }

    /** The end of a near look bears more than what goes on there: a deep wall on posts far apart loses the one in its middle, a tower some at its foot, and what comes down is what a wide look brings down. */
    @Test
    void theEndOfANearLookHoldsNothingUp() {
        for (Stuff s : new Stuff[]{Stuffs.LOG, Stuffs.CONCRETE}) for (int far : new int[]{14, 18, 24, 30}) {
            Town t = new Town().box(0, 5, 0, 2 * far, 12, 0, s);
            for (int k = 0; k < 3; k++) t.box(k * far, 0, 0, k * far, 4, 0, s);
            same(t, new int[]{far, 0, 0, far, 4, 0}, s.name() + " on posts " + far + " apart");
        }
        // the near hold bears most of it, and what hangs from the end is hardly further than it was
        same(new Town().box(0, 5, 0, 39, 11, 0, Stuffs.LOG).box(0, 0, 0, 0, 4, 0, Stuffs.LOG).box(9, 0, 0, 9, 4, 0, Stuffs.LOG).box(39, 0, 0, 39, 4, 0, Stuffs.LOG), new int[]{9, 0, 0, 9, 4, 0}, "posts 9 and 30 apart");
        Town tower = Buildings.core(37, 37, 20, 13, 6, 3, true);
        for (int[] b : new int[][]{{0, 0, 0, 0, 2, 0}, {0, 0, 0, 13, 2, 0}, {13, 0, 13, 13, 2, 13}, {13, 0, 0, 18, 2, 18}}) same(tower, b, "a tower without " + Arrays.toString(b));
    }

    private static void same(Town t, int[] b, String what) {
        int[] went = new int[2];
        for (int wide = 0; wide < 2; wide++) {
            Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
            c.asksNear = wide == 0;
            for (int x = b[0]; x <= b[3]; x++) for (int y = b[1]; y <= b[4]; y++) for (int z = b[2]; z <= b[5]; z++) if (c.at(x, y, z).solid()) c.weakened(x, y, z, 0);
            for (int k = 0; k < 240; k++) c.step();
            went[wide] = c.count;
            c.free();
        }
        assertEquals(went[1], went[0], what);
    }

    /** A look that is kept knows of a fence that went from under a roof meanwhile, though nobody told the fall. */
    @Test
    void whatIsKeptKnowsOfAFenceThatWent() {
        Town[] t = new Town[2];
        for (int i = 0; i < 2; i++) {
            t[i] = new Town().box(0, 3, 0, 2, 3, 2, Stuffs.BOARDS).box(0, 0, 0, 0, 2, 0, Stuffs.LOG);
            if (i == 0) t[i].box(2, 0, 0, 2, 2, 0, Stuffs.FENCE).box(0, 0, 2, 0, 2, 2, Stuffs.FENCE).box(2, 0, 2, 2, 2, 2, Stuffs.FENCE);
        }
        Collapse c = new Collapse(t[0], 0, 0, 0, 48, 3000, 1);
        c.weakened(0, 1, 0, .7f);
        run("a post chars", c);
        c.refresh(t[1], (x, y, z, b) -> false);
        c.weakened(0, 1, 0, 0);
        run("the post burns through, the fences are gone", c);
        assertTrue(c.count >= 10, c.count + " blocks came down");
        c.free();
    }

    /** A block that burnt before the fall was told of it is one change, not one with every new look at the world. */
    @Test
    void aBlockGoneBeforeItWasToldIsLookedAtOnce() {
        Town whole = Buildings.flats(), burnt = Buildings.flats().set(5, 7, 3, Stuff.AIR);
        Collapse c = new Collapse(whole, 0, 0, 0, 48, 3000, 1);
        c.weakened(5, 7, 3, .7f);
        run("a block chars", c);
        for (int i = 0; i < 10; i++) {
            c.refresh(burnt, (x, y, z, b) -> false);
            c.again();
            for (int k = 0; k < 66; k++) c.step();
            c.refresh(burnt, (x, y, z, b) -> false);
            c.weakened(6, 7, 3, .74f - i * .01f);
            for (int k = 0; k < 66; k++) c.step();
        }
        assertEquals(0, c.looks, "wide looks");
        assertTrue(c.nears <= 13, c.nears + " near looks");
        c.free();
    }

    /** What bears a look at its edge may stand on a pier far beyond it: with that one gone the look is made anew, whether another fall took it or somebody dug it away. */
    @Test
    void whatIsKeptKnowsOfAPierFarBeyondIt() {
        for (boolean again : new boolean[]{false, true}) {
            Town[] t = new Town[2];
            for (int i = 0; i < 2; i++) {
                t[i] = new Town().box(0, 6, 0, 20, 13, 2, Stuffs.LOG).box(0, 0, 0, 0, 5, 2, Stuffs.LOG).box(6, 0, 0, 6, 5, 2, Stuffs.LOG);
                if (i == 0) t[i].box(20, 0, 0, 20, 5, 2, Stuffs.LOG);
            }
            Collapse c = new Collapse(t[0], 0, 0, 0, 48, 3000, 1);
            for (int y = 0; y < 6; y++) for (int z = 0; z < 3; z++) c.weakened(0, y, z, 0);
            c.weakened(0, 6, 1, .74f);
            run("one pier burns", c);
            assertEquals(18, c.count, "the rest stands on the others");
            assertEquals(0, c.looks, "wide looks");
            c.refresh(t[1], (x, y, z, b) -> b == -1);
            if (again) c.again();
            else c.weakened(0, 6, 1, .73f);
            run("the other is gone", c);
            assertTrue(c.count >= 500, c.count + " blocks came down, " + again);
            c.free();
        }
    }

    /** Two fires at the ends of a street are asked about each for itself: neither look goes over the houses between them, and one that creeps on is no reason to look at the other anew. */
    @Test
    void firesFarApartAreAskedAboutEachForItself() {
        Collapse c = new Collapse(Buildings.quarter(3, 5, 4), 48, 0, 48, 48, 3000, 1);
        for (int s = 0; s < 40; s++) {
            c.weakened(1 + s % 5, 7, 1 + s / 5 % 4, .7f - s / 20 * .1f);
            if (s % 10 == 0) c.weakened(98, 7, 98, .7f - s / 10 * .05f);
            for (int k = 0; k < 66; k++) c.step();
            c.taken();
        }
        assertEquals(0, c.count, "blocks came down");
        assertTrue(c.nears <= 4, c.nears + " near looks");
        assertTrue(c.widest() < 20_000, c.widest() + " blocks in one of them");
        c.free();
    }

    /** The fire takes the post out of the world and the world is looked at anew before the fall hears of it: what stood on the post comes down all the same. */
    @Test
    void aPostThatBurntBeforeItWasToldIsMissed() {
        for (boolean seen : new boolean[]{false, true}) {
            boolean[] burnt = new boolean[1];
            Collapse c = new Collapse(post(new boolean[1]), 0, 0, 0, 48, 3000, 1);
            for (int y = 0; y < 14; y++) c.weakened(4, y, 4, .8f);
            c.step();
            burnt[0] = true;
            if (seen) c.refresh(post(burnt), (x, y, z, b) -> false);
            for (int y = 0; y < 14; y++) c.weakened(4, y, 4, 0);
            run("a slab whose post burnt, " + (seen ? "seen first" : "told first"), c);
            assertTrue(c.count >= 200, c.count + " blocks came down");
            c.free();
        }
    }

    private static ua.zentix.destruction.law.Cells post(boolean[] burnt) {
        return (x, y, z) -> y < 0 ? Stuffs.SOIL : y >= 14 && y <= 16 && x >= 0 && x < 9 && z >= 0 && z < 9 || !burnt[0] && x == 4 && z == 4 && y < 14 ? Stuffs.BRICK : Stuff.AIR;
    }

    /** A slab nine wide on one post, over flat ground. */
    private static Collapse slab() {
        return new Collapse((x, y, z) -> y < 0 ? Stuffs.SOIL : y >= 14 && y <= 16 && x >= 0 && x < 9 && z >= 0 && z < 9 || x == -1 && z == 4 && y <= 16 ? Stuffs.BRICK : Stuff.AIR, 0, 0, 0, 48, 3000, 1);
    }

    /** A hollow box, five wide. */
    private static Hull craft(Stuff of) {
        return new Hull((x, y, z) -> x > 100 && x < 104 && y > 0 && y < 4 && z > 0 && z < 4 ? Stuff.AIR : of, 100, 0, 0, 5, 5, 5, 1);
    }

    @Tag("manual")
    @Test
    void aCraftUnderASlabIsCrushed() {
        int boards = crushed(Stuffs.BOARDS), metal = crushed(Stuffs.METAL);
        System.out.println("craft under a slab: broken of 98: boards " + boards + ", metal " + metal);
        assertTrue(boards > 60 && metal < boards * 3 / 4, boards + " boards, " + metal + " metal");
    }

    private static int crushed(Stuff of) {
        Collapse c = slab();
        c.open();
        box(c, -1, 0, 4, -1, 13, 4);
        c.close();
        Hull h = craft(of);
        Vector3f given = new Vector3f(), where = new Vector3f();
        int broken = 0, first = -1;
        for (int t = 0; t < 1200 && c.active(); t++) {
            h.place(2, 0, 2, new Quaternionf(), 0, 0, 0);
            c.hulls(java.util.List.of(h));
            for (int i = 0; i < 3; i++) c.step();
            if (h.given(given, where) && first < 0) {
                first = t;
                assertTrue(given.y < 0, "pushed " + given);
            }
            broken += h.broken.size() / 3;
            for (Collapse.Rest r : c.rests) assertFalse(h.full(r.x() + .5f, r.y() + .5f, r.z() + .5f), "rubble in the craft");
            c.taken();
        }
        assertTrue(first > 20, "met at tick " + first);
        c.free();
        return broken;
    }

    @Test
    void aCraftIsStillThereAfterAPauseAndTheGroundIsNoBlow() {
        Collapse c = new Collapse((x, y, z) -> y < 0 ? Stuffs.SOIL : x == 0 && y == 20 && z == 0 || x == 6 && y == 8 && z == 0 ? Stuffs.BRICK : Stuff.AIR, 0, 0, 0, 48, 3000, 1);
        Hull h = craft(Stuffs.BOARDS);
        Vector3f given = new Vector3f(), where = new Vector3f(), all = new Vector3f();
        for (int t = 0; t < 200; t++) {
            if (t == 0 || t == 150) {
                c.open();
                if (t == 0) c.remove(6, 8, 0, 0, 0, 0, false);
                else c.remove(0, 20, 0, 12, 0, 0, false);
                c.close();
            }
            boolean pause = t > 100 && t < 150;
            // it comes down on the ground at 3 m/s all the time: its owner stops it, not the pieces
            h.place(4, t < 150 ? 0 : 16, -2, new Quaternionf(), 0, t < 150 ? -3 : 0, 0);
            c.hulls(pause ? java.util.List.of() : java.util.List.of(h));
            for (int i = 0; i < 3; i++) c.step();
            boolean touched = h.given(given, where);
            if (t < 150 && touched) assertTrue(given.y < .1, "a brick on its deck lifts it by " + given.y);
            if (t >= 150 && touched) all.add(given);
            c.taken();
        }
        assertTrue(all.x > .15 && all.x < .6 && Math.abs(all.y) < .3, "" + all);
        c.free();
    }

    /** A craft under way takes a block along on its deck, and one that cannot get on drags it: the block comes to rest on it all the same. */
    @Tag("manual")
    @Test
    void aBlockOnACraftUnderWayComesToRest() {
        for (boolean held : new boolean[]{false, true}) for (float speed : new float[]{.3f, 1, 2, 3, 6}) for (float up : new float[]{0, .5f}) for (int in = 0; in < 2; in++) {
            Collapse c = new Collapse((x, y, z) -> y < 0 ? Stuffs.SOIL : x == 0 && y == 20 && z == 0 ? Stuffs.BRICK : Stuff.AIR, 0, 0, 0, 48, 3000, 1);
            Hull h = craft(Stuffs.METAL);
            c.open();
            c.remove(0, 20, 0, 0, 0, 0, false);
            c.close();
            int t = 0;
            for (; t < 1200 && (t < 2 || c.active()); t++) {
                float way = held ? 0 : speed * t / 20;
                h.place(-2 + way, (in == 1 ? 17.5f : 14.5f) + (held ? 0 : up * way), -2, new Quaternionf(), speed, up * speed, 0);
                c.hulls(java.util.List.of(h));
                for (int i = 0; i < 3; i++) c.step();
                c.taken();
            }
            assertTrue(t < 200, "a block on a craft, held " + held + ", " + speed + " m/s, up " + up + ", inside " + in + ": " + t + " ticks, " + c.waits());
            c.free();
        }
    }

    /** A craft that pushes in vain says it is under way: a block that lies on the ground beside it is at rest all the same. */
    @Test
    void aBlockBesideACraftThatIsHeldBackComesToRest() {
        for (float speed : new float[]{1, 3, 6}) {
            Collapse c = new Collapse((x, y, z) -> y < 0 ? Stuffs.SOIL : x == 0 && y == 3 && z == 0 ? Stuffs.BRICK : Stuff.AIR, 0, 0, 0, 48, 3000, 1);
            Hull h = craft(Stuffs.METAL);
            c.open();
            c.remove(0, 3, 0, 0, 0, 0, false);
            c.close();
            int t = 0;
            for (; t < 1200 && (t < 2 || c.active()); t++) {
                h.place(1.1f, 0, -2, new Quaternionf(), speed, 0, 0);
                c.hulls(java.util.List.of(h));
                for (int i = 0; i < 3; i++) c.step();
                c.taken();
            }
            assertTrue(t < 200, "beside a craft held back at " + speed + " m/s: " + t + " ticks, " + c.waits());
            c.free();
        }
    }

    @Test
    void aBlockThatHitsACraftInTheAirGivesItItsSpeed() {
        Collapse c = new Collapse((x, y, z) -> y < 0 ? Stuffs.SOIL : x == 0 && y == 20 && z == 0 ? Stuffs.BRICK : Stuff.AIR, 0, 0, 0, 48, 3000, 1);
        c.open();
        c.remove(0, 20, 0, 12, 0, 0, false);
        c.close();
        Hull h = craft(Stuffs.BOARDS);
        Vector3f given = new Vector3f(), where = new Vector3f(), all = new Vector3f();
        for (int t = 0; t < 40; t++) {
            h.place(4, 16, -2, new Quaternionf(), 0, 0, 0);
            c.hulls(java.util.List.of(h));
            for (int i = 0; i < 3; i++) c.step();
            if (h.given(given, where)) all.add(given);
            c.taken();
        }
        // the block weighs 1, the box of boards 98 times .35
        System.out.println("a block at 12 m/s gave a craft " + all);
        assertTrue(all.x > .15 && all.x < .6, "" + all);
        c.free();
    }

    /** A tower whose foot is gone stands on its rubble for long; the wave of a great burst that goes over it then takes it at once, as it takes one that stands. */
    @Test
    void aWaveTakesATowerThatIsComingDown() {
        float[] down = new float[2];
        for (int wave = 0; wave < 2; wave++) {
            Town house = Buildings.tower();
            Collapse c = new Collapse(house, 0, 0, 0, 48, 3000, 1);
            c.open();
            for (int x = 0; x < 7; x++) for (int y = 0; y < 4; y++) for (int z = 0; z < 7; z++) c.remove(x, y, z, 0, 0, 0, true);
            c.close();
            int most = 0, blocks = 0;
            for (int k = 0; k < 60 * 60 && c.active(); k++) {
                if (k == 20) {
                    for (Piece p : c.pieces) blocks += p.size();
                    // behind it, here, before it: each place once
                    if (wave == 1) for (int r = 560; r < 660; r += 20) c.gust(-600, 0, 3, r, r + 20, (x, y, z) -> 9000);
                    for (Piece p : c.pieces) most = Math.max(most, p.size());
                    var all = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();
                    int after = 0;
                    for (Collapse.Crumb b : c.crumbs) if (all.add(b.block())) after++;
                    for (Piece p : c.pieces) for (int b : p.block) assertTrue(all.add(b) && ++after > 0, "block " + b + " is there twice");
                    if (wave == 1) {
                        assertTrue(most < 60, "a part of " + most + " blocks stayed whole");
                        assertTrue(after >= blocks, "blocks are lost: " + after + " of " + blocks);
                        double way = c.pieces.stream().mapToDouble(p -> p.speed.x).average().orElse(0);
                        assertTrue(way > 1, "it goes with the wave, " + way + " m/s");
                    }
                }
                c.step();
                float top = 0;
                for (Piece p : c.pieces) if (p.at.y > 12) top = c.time;
                down[wave] = Math.max(down[wave], top);
                c.taken();
            }
            c.free();
        }
        System.out.printf("a tower without its foot is under 12 m after %.1f s, with a wave after %.1f s%n", down[0], down[1]);
        assertTrue(down[1] < 4 && down[1] <= down[0], down[1] + " s");
    }

    /** A wave too weak to break a piece pushes it, and what it has not reached it leaves alone. */
    @Test
    void aWeakWaveOnlyPushes() {
        for (int k = 0; k < 2; k++) {
            boolean far = k == 1;
            Collapse c = new Collapse((x, y, z) -> y < 0 ? Stuffs.SOIL : x == 0 && z >= 0 && z < 3 && y >= 20 && y < 23 ? Stuffs.BRICK : x == 0 && z == 0 && y < 20 ? Stuffs.BRICK : Stuff.AIR, 0, 0, 0, 48, 3000, 1);
            c.open();
            for (int y = 0; y < 20; y++) c.remove(0, y, 0, 0, 0, 0, true);
            c.close();
            for (int i = 0; i < 12; i++) c.step();
            Piece p = c.pieces.stream().max(java.util.Comparator.comparingInt(Piece::size)).orElseThrow();
            int n = c.pieces.size();
            c.gust(-100, 20, 1, far ? 0 : 90, far ? 90 : 110, (x, y, z) -> 150);
            assertEquals(n, c.pieces.size());
            if (far) assertEquals(0, p.speed.x, 1e-3);
            else {
                assertEquals(150 * 9 / p.kg, p.speed.x, .05 * 150 * 9 / p.kg);
                for (int i = 0; i < 5; i++) c.gust(-100, 20, 1, 0, 200, (x, y, z) -> 1e6);
                for (Piece q : c.pieces) assertTrue(q.speed.length() < 22, q.speed + " m/s");
            }
            c.free();
        }
    }

    @Tag("manual")
    @Test
    void aBlockBlownOutDoesNotFlyFar() {
        for (Stuff of : new Stuff[]{Stuffs.BOARDS, Stuffs.BRICK}) for (int v : new int[]{15, 25, 35, 45, 60}) {
            StringBuilder s = new StringBuilder();
            double most = 0;
            for (int up = 0; up <= 45; up += 15) for (int seed = 1; seed < (of == Stuffs.BOARDS ? 60 : 6); seed++) {
                Collapse c = new Collapse((x, y, z) -> y < 0 ? Stuffs.SOIL : x == 0 && y == 2 && z == 0 ? of : Stuff.AIR, 0, 0, 0, 200, 3000, seed);
                c.open();
                c.remove(0, 2, 0, (float) (v * Math.cos(Math.toRadians(up))), (float) (v * Math.sin(Math.toRadians(up))), 0, false);
                c.close();
                String end = "none";
                for (int t = 0; t < 2000 && c.active(); t++) {
                    c.step();
                    for (Collapse.Rest r : c.rests) {
                        end = "" + r.x();
                        most = Math.max(most, r.x());
                    }
                    for (Collapse.Crumb r : c.crumbs) end = "bits at " + Math.round(r.x());
                    c.taken();
                }
                if (!end.equals("bits at 1")) s.append(" ").append(end);
                c.free();
            }
            assertTrue(most < 75, of.name() + " at " + v + " m/s lies " + most + " m away");
            System.out.println("one block of " + of.name() + " at " + v + " m/s, 0 to 45 degrees up, lies" + s);
        }
    }

    /** A brick block that skips over the grass and stays whole draws no trail of dust; the same block that goes to bits gives all it has. */
    @Tag("manual")
    @Test
    void aBlockThatStaysWholeMakesLittleDust() {
        for (boolean crushed : new boolean[]{false, true}) {
            float took = 0, broke = 0;
            for (int seed = 1; seed < 8; seed++) {
                Collapse c = new Collapse((x, y, z) -> y < 0 ? Stuffs.SOIL : x == 0 && y == 2 && z == 0 ? Stuffs.BRICK : Stuff.AIR, 0, 0, 0, 200, 3000, seed);
                c.open();
                c.remove(0, 2, 0, 15, 2, 0, crushed);
                c.close();
                for (int t = 0; t < 2000 && (c.active() || t == 0); t++) {
                    c.step();
                    boolean bits = !c.crumbs.isEmpty() && !crushed;
                    // without what tore it out
                    for (Collapse.Blow b : c.blows) if (!bits && b.joules() > 0) {
                        took += b.joules();
                        broke += b.broke();
                    }
                    c.taken();
                }
                c.free();
            }
            assertTrue(took > 10_000, "took " + took);
            assertTrue(crushed ? broke >= took : broke < .15 * took, broke + " of " + took);
        }
    }

    /** A wall that a blast tears out gives dust where it stood, more the harder it is hit, but no more than crushed concrete leaves: at rest only what goes to bits gives any. */
    @Test
    void aBlockTornOutGivesDustWhereItStood() {
        float[] sum = new float[4];
        float[] speed = {0, 10, 30, 60};
        for (int i = 0; i < speed.length; i++) for (int seed = 1; seed < 20; seed++) {
            Collapse c = new Collapse((x, y, z) -> y < 0 ? Stuffs.SOIL : x == 0 && y == 2 && z == 0 ? Stuffs.BRICK : Stuff.AIR, 0, 0, 0, 200, 3000, seed);
            c.open();
            c.remove(0, 2, 0, speed[i], 0, 0, false);
            for (Collapse.Blow b : c.blows) {
                assertEquals(0, b.joules(), "heard as the blast itself");
                assertEquals(2.5, b.y(), .01);
                sum[i] += b.broke() / 19 / (float) Stuffs.BRICK.mass();
            }
            c.free();
        }
        System.out.println("a brick block torn out at 0, 10, 30, 60 m/s: J/kg that broke it " + Arrays.toString(sum));
        assertTrue(sum[0] < 20 && sum[1] > sum[0] && sum[1] < 25 && sum[2] > 100 && sum[3] >= sum[2] && sum[3] <= 240.1, Arrays.toString(sum));
    }

    @Tag("manual")
    @Test
    void theTowerFallsOver() {
        Collapse c = new Collapse(Buildings.tower(), 0, 0, 0, 48, 3000, 1);
        c.open();
        box(c, 0, 1, 0, 6, 5, 3);
        c.close();
        World w = run("tower, foot cut", c);
        int far = 0;
        for (long k : w.lies) if ((k & 0xFFFFF) - 4096 < -10) far++;
        assertTrue(far > 60, "falls toward the cut: " + far);
        c.free();
    }

    @Test
    void nothingFallsWhileOpenAndAnUnclosedEventClosesItself() {
        Collapse c = new Collapse(Buildings.cottage(), 0, 0, 0, 48, 3000, 1);
        c.open();
        for (int y = 0; y < 2; y++) box(c, -1, y, -1, 11, y, 9);
        int out = c.left.size();
        for (int i = 0; i < 50; i++) c.step();
        assertEquals(out, c.left.size());
        World w = run("cottage, left open", c);
        assertTrue(c.late && w.gone.size() > 250);
        c.free();
    }

    @Tag("manual")
    @Test
    void aSecondEventJoins() {
        Collapse c = new Collapse(Buildings.flats(), 0, 0, 0, 48, 3000, 1);
        c.open();
        box(c, 0, 0, 0, 5, 7, 11);
        c.close();
        World w = new World();
        for (int i = 0; i < 60; i++) {
            c.step();
            w.take(c);
        }
        c.open();
        assertTrue(box(c, 30, 0, 0, 36, 3, 11) > 50);
        c.close();
        World v = run("flats, the other end later", c);
        int right = 0;
        for (long k : v.gone) if ((k >> 40) - 4096 > 29) right++;
        assertTrue(right > 1000, "second end: " + right);
        c.free();
    }

    @Tag("manual")
    @Test
    void aStopGivesTheEnd() {
        Collapse c = new Collapse(Buildings.flats(), 0, 0, 0, 48, 3000, 1);
        c.open();
        box(c, 0, 0, 0, 5, 7, 11);
        c.close();
        World w = new World();
        for (int i = 0; i < 90; i++) {
            c.step();
            w.take(c);
        }
        assertFalse(c.pieces.isEmpty());
        c.finish();
        w.take(c);
        assertFalse(c.active());
        assertTrue(w.lies.size() > 100);
        assertEquals(c.count, w.lies.size() + w.bits, "blocks that lie or went to bits");
        c.free();
    }

    @Tag("manual")
    @Test
    void aFarPlaceIsTheSame() {
        Town t = Buildings.tower();
        int far = 20_000_000;
        Collapse c = new Collapse((x, y, z) -> t.at(x - far, y, z + far), far, 0, -far, 48, 3000, 1);
        c.open();
        box(c, far, 1, -far, far + 6, 5, -far + 3);
        c.close();
        assertTrue(run("tower, 20 million away", c).lies.size() > 100);
        c.free();
    }

    @Test
    void fireTakesThePosts() {
        Town t = new Town().box(0, 6, 0, 8, 6, 8, Stuffs.BOARDS);
        for (int x : new int[]{0, 8}) for (int z : new int[]{0, 8}) t.box(x, 0, z, x, 5, z, Stuffs.LOG);
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
        for (float left : new float[]{.8f, .2f}) {
            for (int x : new int[]{0, 8}) for (int z : new int[]{0, 8}) for (int y = 0; y < 6; y++) c.weakened(x, y, z, left);
            World w = run("posts at " + left, c);
            assertEquals(left < .5f, w.gone.size() > 60);
        }
        c.free();
    }

    @Test
    void aHeapIsLeftOfAHouse() {
        for (double kg : new double[]{20, 50, 150}) {
            Town t = new Town().house(0, 0, 8, 8, 4, Stuffs.BRICK, Stuffs.BRICK);
            Removals r = Opening.contact(t, 4, 5, 4, 0, -1, 0, 0, kg, 1, new Removals());
            Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
            c.open();
            int dust = 0;
            for (int i = 0; i < r.size; i++) {
                c.remove(r.x[i], r.y[i], r.z[i], r.vx[i], r.vy[i], r.vz[i], r.crushed[i]);
                if (r.crushed[i]) dust++;
            }
            c.close();
            World w = run("house, %.0f kg on the roof".formatted(kg), c);
            int in = 0;
            for (long k : w.lies) {
                long x = (k >> 40) - 4096, z = (k & 0xFFFFF) - 4096;
                if (x >= 0 && x < 8 && z >= 0 && z < 8) in++;
            }
            System.out.printf("house, %.0f kg: %d broken out (%d to dust), %d lie inside, %d outside%n", kg, r.size, dust, in, w.lies.size() - in);
            if (kg == 150) assertTrue(w.lies.size() >= r.size / 3, "nothing is left of a broken house");
            c.free();
        }
    }

    /** A charge deep in the ground: near the surface a crater, deeper the ground sinks in with the house on it, deeper still nothing is seen. */
    @Tag("manual")
    @Test
    void aDeepChargeLetsTheGroundSink() {
        double was = -60;
        for (double deep : new double[]{8, 12, 16, 24, 45}) {
            Town t = new Town().house(-5, -5, 11, 11, 5, Stuffs.BRICK, Stuffs.CONCRETE);
            t.set(0, 5, 0, Stuff.AIR);
            Removals r = Opening.contact(t, .5, 0, .5, 0, -1, 0, deep, 2400, 1, new Removals());
            Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
            c.open();
            for (int i = 0; i < r.size; i++) c.remove(r.x[i], r.y[i], r.z[i], r.vx[i], r.vy[i], r.vz[i], r.crushed[i]);
            for (int i = 0; i < r.torn; i++) c.loosen(r.loosened[3 * i], r.loosened[3 * i + 1], r.loosened[3 * i + 2]);
            c.close();
            run("2400 kg, %.0f m deep".formatted(deep), c);
            StringBuilder across = new StringBuilder();
            double middle = 0;
            for (int x = -16; x <= 16; x++) {
                int y = 20;
                while (y > -60 && !c.at(x, y, 0).solid()) y--;
                across.append(y + 1).append(' ');
            }
            // under the ceiling
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                int y = 3;
                while (y > -60 && !c.at(x, y, z).solid()) y--;
                middle += (y + 1) / 49.;
            }
            System.out.printf("deep %.0f: %d taken, %d torn, sunk by %.2f; %s%n", deep, r.size, r.torn, -middle, across);
            assertTrue(middle >= was && (deep > 30 ? middle == 0 : middle < -.3), "surface at " + middle);
            // the first is a crater, open to the sky
            if (deep > 8) was = middle;
            c.free();
        }
    }

    /** The second charge in the same place, while the first fall still runs, finds the ground that has settled, and sinks it again. */
    @Tag("manual")
    @Test
    void aSecondDeepChargeSinksTheGroundAgain() {
        Town t = new Town();
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
        int[] low = new int[2];
        for (int k = 0; k < 2; k++) {
            int top = 5;
            while (!c.at(0, top - 1, 0).solid()) top--;
            Removals r = Opening.contact(c::at, .5, top, .5, 0, -1, 0, 16, 2400, 1, new Removals());
            c.open();
            for (int i = 0; i < r.size; i++) c.remove(r.x[i], r.y[i], r.z[i], r.vx[i], r.vy[i], r.vz[i], r.crushed[i]);
            for (int i = 0; i < r.torn; i++) c.loosen(r.loosened[3 * i], r.loosened[3 * i + 1], r.loosened[3 * i + 2]);
            c.close();
            run("deep charge " + (k + 1), c);
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                int y = 5;
                while (y > -60 && !c.at(x, y, z).solid()) y--;
                low[k] += -1 - y;
            }
            System.out.printf("deep charge %d: %d taken, %d torn, 49 columns sunk by %d in all%n", k + 1, r.size, r.torn, low[k]);
        }
        assertTrue(low[0] > 49, "the ground stands: " + low[0]);
        assertTrue(low[1] > 1.4 * low[0], "the second charge did nothing: " + low[1]);
        c.free();
    }

    /** What others build while a fall runs is there for the next event, and what they dig away holds nothing. */
    @Test
    void theWorldGoesOnWhileAFallRuns() {
        Town t = new Town().house(0, 0, 9, 9, 5, Stuffs.BRICK, Stuffs.CONCRETE);
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
        c.open();
        c.remove(0, 0, 0, 0, 0, 0, false);
        c.close();
        run("one block of a house", c);
        // the world as the fall left it, and a post with a slab beside the house
        Town now = new Town();
        for (int x = -4; x < 30; x++) for (int z = -4; z < 14; z++) for (int y = 0; y < 8; y++) now.set(x, y, z, c.at(x, y, z));
        now.box(16, 0, 4, 16, 3, 4, Stuffs.BRICK).box(14, 4, 2, 18, 4, 6, Stuffs.CONCRETE);
        now.set(0, 0, 0, Stuffs.BRICK);
        c.refresh(now, (x, y, z, b) -> false);
        assertTrue(c.at(0, 0, 0).solid() && c.at(16, 2, 4).solid(), "what was built is not seen");
        c.open();
        for (int y = 0; y < 4; y++) assertTrue(c.remove(16, y, 4, 0, 0, 0, true), "the post is not there");
        c.close();
        run("a slab on a post, built meanwhile", c);
        assertTrue(!c.at(14, 4, 2).solid() && !c.at(18, 4, 6).solid(), "the slab hangs");
        c.free();
    }

    /** A running fall as the game drives it: three steps a tick, the look a job after the event, the world written at once. */
    private static final class Game {
        final Collapse c;
        final java.util.Map<Long, Integer> lies = new java.util.HashMap<>();

        Game(Town t) {
            c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
        }

        void tick(Runnable orders) {
            boolean due = c.due();
            orders.run();
            c.wait = !due && c.due();
            for (int i = 0; i < 3; i++) c.step();
            for (int b : c.left) {
                long k = Town.key(c.cellX(b), c.cellY(b), c.cellZ(b));
                assertTrue(lies.containsKey(k) ? lies.remove(k) == b : out.add(k), "a block left its place twice");
            }
            for (Collapse.Rest r : c.rests) lies.put(Town.key(r.x(), r.y(), r.z()), r.block());
            bits += c.crumbs.size();
            c.taken();
        }

        int bits;
        private final java.util.Set<Long> out = new java.util.HashSet<>();

        /** What the world shows: every third block lies as a slab. */
        Town shows() {
            Town now = new Town();
            for (int x = -40; x < 60; x++) for (int z = -40; z < 50; z++) for (int y = 0; y < 40; y++) {
                Stuff s = c.at(x, y, z);
                Integer b = lies.get(Town.key(x, y, z));
                if (s.solid()) now.set(x, y, z, b != null && b % 3 == 0 ? Stuff.of(ua.zentix.base.api.Material.CONCRETE, .5) : s);
            }
            return now;
        }

        void refresh() {
            c.refresh(shows(), (x, y, z, b) -> b >= 0 && lies.containsKey(Town.key(x, y, z)));
        }
    }

    /** Shells hit a house that is giving way already: no block leaves its place twice, though the look at each comes a job late. */
    @Tag("manual")
    @Test
    void inASalvoEveryBlockFallsOnce() {
        for (int every : new int[]{7, 13}) for (int seed = 0; seed < 4; seed++) {
            Game g = new Game(Buildings.flats());
            var rnd = new java.util.Random(seed);
            for (int t = 0; t < 120; t++) {
                int x = rnd.nextInt(30), y = rnd.nextInt(12), z = rnd.nextInt(9);
                boolean hit = t % every == 0;
                g.tick(() -> {
                    if (!hit) return;
                    g.c.open();
                    box(g.c, x, y, z, x + 3, y + 3, z + 3);
                    g.c.close();
                });
            }
            g.c.free();
        }
    }

    /** A new look at the world while the floor under a heap gives way does not leave the heap in the air. */
    @Tag("manual")
    @Test
    void rubbleFallsOnAfterANewLookAtTheWorld() {
        for (int late = 0; late < 5; late++) {
            Town t = new Town().box(0, 8, 0, 8, 8, 8, Stuffs.CONCRETE).box(2, 12, 2, 6, 13, 6, Stuffs.CONCRETE).box(4, 9, 4, 4, 11, 4, Stuffs.CONCRETE);
            for (int x : new int[]{0, 8}) for (int z : new int[]{0, 8}) t.box(x, 0, z, x, 7, z, Stuffs.CONCRETE);
            Game g = new Game(t);
            g.tick(() -> {
                g.c.open();
                box(g.c, 4, 9, 4, 4, 11, 4);
                g.c.close();
            });
            for (int i = 0; i < 100; i++) g.tick(() -> {});
            g.tick(() -> {
                g.c.open();
                for (int x : new int[]{0, 8}) for (int z : new int[]{0, 8}) box(g.c, x, 0, z, x, 3, z);
                g.c.close();
            });
            for (int i = 0; i < 300; i++) {
                int at = i, when = late;
                g.tick(() -> {
                    if (at == when) g.refresh();
                });
            }
            int up = 0;
            for (long k : g.lies.keySet()) {
                int x = (int) (k >> 40) - 4096, y = (int) (k >> 20 & 0xFFFFF) - 4096, z = (int) (k & 0xFFFFF) - 4096;
                if (y > 0 && !g.c.at(x, y - 1, z).solid() && !g.c.at(x + 1, y, z).solid() && !g.c.at(x - 1, y, z).solid() && !g.c.at(x, y, z + 1).solid() && !g.c.at(x, y, z - 1).solid()) up++;
            }
            System.out.println("a new look " + late + " ticks after the posts went: " + g.lies.size() + " lie, " + up + " in the air");
            assertTrue(!g.c.active() && g.lies.size() > 20 && up == 0, up + " hang");
            g.c.free();
        }
    }

    /** What stands in the cell is known to the fall and to the world alike: rubble over a fence would be nowhere, and the fence would stay in the air when its own floor goes. */
    @Tag("manual")
    @Test
    void rubbleCrushesGrassAndLeavesAFence() {
        Collapse c = new Collapse((x, y, z) -> y < 0 ? Stuffs.SOIL : y >= 14 && y <= 16 && x >= 0 && x < 9 && z >= 0 && z < 9 || x == -1 && z == 4 && y <= 16 ? Stuffs.BRICK
                : y > 0 || x == -1 && z == 4 ? Stuff.AIR : (x + z & 1) == 0 ? Stuffs.FENCE : Stuffs.PLANT, 0, 0, 0, 48, 3000, 1);
        c.open();
        box(c, -1, 1, 4, -1, 13, 4);
        c.close();
        World w = run("a slab on fences and grass", c);
        int crushed = 0;
        for (int x = -40; x < 50; x++) for (int z = -40; z < 50; z++) {
            if (x == -1 && z == 4) continue;
            boolean lies = w.lies.contains(Town.key(x, 0, z));
            // a fence goes only by a blow or a weight it does not bear
            assertTrue(!lies || w.gone.contains(Town.key(x, 0, z)), "rubble in one cell with what stands at " + x + ", " + z);
            if (lies && (x + z & 1) != 0) crushed++;
        }
        assertTrue(crushed > 5, crushed + " on grass");
        c.free();
    }

    /**
     * The chunks at the edge of a fall that fire began leave the memory while it runs: rubble lies there, and all round it is unknown. What comes down on that rubble once
     * climbed out of it through the unknown for ever, and the server could not stop.
     */
    @Test
    void rubbleAtTheEdgeOfWhatIsKnownIsNotClimbedForEver() {
        for (int late = 20; late < 60; late += 4) {
            int when = late;
            int[] n = assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
                Game g = new Game(new Town().house(0, 0, 9, 9, 5, Stuffs.BRICK, Stuffs.CONCRETE).house(0, 0, 9, 9, 10, Stuffs.BRICK, Stuffs.CONCRETE));
                g.tick(() -> {
                    g.c.open();
                    for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) box(g.c, x, 0, z, x, 1, z);
                    g.c.close();
                });
                int before = 0;
                for (int i = 0; i < 400 && g.c.active(); i++) {
                    int at = i;
                    if (i == when) before = g.lies.size();
                    g.tick(() -> {
                        if (at != when) return;
                        Town now = g.shows();
                        g.c.refresh((x, y, z) -> x >= 4 ? Stuff.UNKNOWN : now.at(x, y, z), (x, y, z, b) -> b >= 0 && g.lies.containsKey(Town.key(x, y, z)));
                    });
                }
                assertFalse(g.c.active(), "still running");
                // nothing is lost without a word: it lies, or it was told to be bits
                assertEquals(g.c.count, g.lies.size() + g.bits, "blocks that lie or went to bits");
                g.c.free();
                return new int[]{before, g.lies.size(), g.bits};
            }, "the land closed " + late + " ticks after the walls went");
            System.out.println("the land closes after " + late + " ticks: " + n[0] + " lay, " + n[1] + " lie, " + n[2] + " bits");
        }
    }
}
