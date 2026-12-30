package ua.zentix.destruction.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.destruction.law.Buildings;
import ua.zentix.destruction.law.Split;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Stuffs;
import ua.zentix.destruction.law.Town;

/** A fall of any size runs to its end, and one whose motion meets an error leaves nothing in the air. */
class GreatFallTest {
    @BeforeAll
    static void physics() {
        Physics.load(Path.of(System.getProperty("jolt")));
    }

    /**
     * Fronts forty storeys high that come down whole over rock. By the ball round each of them the physics held 16 440 sections of standing blocks beside 752 pieces,
     * and the fall broke off for want of bodies; what they can touch is some hundred.
     */
    @Tag("manual")
    @Test
    void standingBlocksAreThoseThePiecesCanTouch() {
        Town t = new Town();
        t.ground = Stuffs.ROCK;
        for (int i = -4; i <= 4; i++) t.box(i * 10, 0, 0, i * 10, 159, 14, Stuffs.CONCRETE);
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 9);
        c.open();
        for (int i = -4; i <= 4; i++) for (int y = 0; y < 4; y++) for (int z = 0; z < 10; z++) c.remove(i * 10, y, z, 0, 0, 0, true);
        c.close();
        CollapseTest.World w = CollapseTest.run("nine fronts", c);
        assertTrue(w.gone.size() > 20_000, w.gone.size() + " fell");
        Matcher m = Pattern.compile("standing blocks \\d+, at most (\\d+)").matcher(c.waits());
        assertTrue(m.find(), c.waits());
        assertTrue(Integer.parseInt(m.group(1)) < 1500, c.waits());
        c.free();
    }

    /** How many threads help, and whether they come at all, changes how late a fall is and not where one block of it ends. */
    @Test
    void aFallIsTheSameWithAnyNumberOfThreads() {
        long alone = digest(0);
        ExecutorService threads = Executors.newFixedThreadPool(3);
        try {
            Split.with(threads, 3, 64);
            assertEquals(alone, digest(3));
        } finally {
            Split.with(r -> {}, 0, 0);
            threads.shutdown();
        }
    }

    private static long digest(int help) {
        assertEquals(help, Split.help());
        Town t = Buildings.core(21, 21, 12, 9, 6, 3, false);
        Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 5);
        c.open();
        for (int x = 0; x < 21; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 14; z++) c.remove(x, y, z, 0, 0, 0, false);
        c.close();
        long digest = 1;
        int most = 0;
        for (int k = 0; k < 400 && c.active(); k++) {
            c.step();
            most = Math.max(most, c.pieces.size());
            digest = LookBench.digest(digest, c);
            c.taken();
        }
        c.free();
        assertTrue(most > 600, "too few pieces to share out: " + most);
        return digest;
    }

    /**
     * A house of six brick storeys on a slab, two missiles one after the other: what stays up is a matter of where they burst. The blocks left above the
     * second storey as the laws gave them when one thread worked them out, for one, four and twelve cores.
     */
    @Test
    void aHouseHitTwiceIsLeftTheSameOnAnyMachine() {
        for (int help : new int[]{0, 3, 11}) {
            ExecutorService threads = Executors.newFixedThreadPool(Math.max(1, help));
            try {
                Split.with(threads, help, 64);
                for (int[] s : SHOTS) assertEquals(s[7], left(s), "helpers " + help + ", hits at " + s[1] + " and " + s[4]);
            } finally {
                Split.with(r -> {}, 0, 0);
                threads.shutdown();
            }
        }
    }

    /** Hits {@code x, y, z} and {@code x, y, z}, ticks between them, and what is left. */
    private static final int[][] SHOTS = {{6, 2, 1, 6, 2, 9, 60, 1473}, {6, 6, 0, 5, 12, 2, 90, 147}, {4, 12, 0, 7, 3, 5, 80, 57}, {6, 18, 0, 6, 15, 6, 40, 689}, {6, 21, 2, 9, 22, 6, 5, 1142}};

    private static int left(int[] shot) {
        Collapse c = new Collapse((x, y, z) -> {
            if (y == -1) return x >= -14 && x <= 26 && z >= -14 && z <= 26 ? Stuffs.ROCK : Stuff.AIR;
            if (y < 0 || y >= 24 || x < 0 || z < 0 || x > 12 || z > 12) return Stuff.AIR;
            return x == 0 || z == 0 || x == 12 || z == 12 || y % 4 == 0 || y % 4 == 3 ? Stuffs.BRICK : Stuff.AIR;
        }, 6, 0, 6, 48, 3000, 5);
        for (int k = 0; k < 2400 && (k <= shot[6] || c.active()); k++) {
            if (k == 0) burst(c, shot[0], shot[1], shot[2]);
            if (k == shot[6]) burst(c, shot[3], shot[4], shot[5]);
            for (int i = 0; i < 3; i++) c.step();
            c.taken();
        }
        int left = 0;
        for (int x = 0; x < 13; x++) for (int y = 8; y < 24; y++) for (int z = 0; z < 13; z++) if (c.at(x, y, z).solid()) left++;
        c.free();
        return left;
    }

    private static void burst(Collapse c, int x, int y, int z) {
        c.open();
        for (int i = -7; i <= 7; i++) for (int j = -7; j <= 7; j++) for (int k = -7; k <= 7; k++)
            if (i * i + j * j + k * k <= 49 && c.at(x + i, y + j, z + k).solid()) c.remove(x + i, y + j, z + k, i * 3, 3 + j, k * 3, (i + j + k & 1) == 0);
        c.close();
    }

    /** Nine towers wall to wall, 300,000 blocks, with nothing left of their ground floor: the way to the land was given up after 120,000 blocks, and what has more was taken to stand. */
    @Test
    void towersWallToWallFallWithoutTheirFoot() {
        Town one = Buildings.core(33, 33, 20, 11, 6, 3, false), t = new Town();
        int all = 0;
        for (int x = 0; x < 99; x++) for (int y = 0; y < 80; y++) for (int z = 0; z < 99; z++) {
            Stuff s = one.at(x % 33, y, z % 33);
            if (s.form() == Stuff.Form.VOID) continue;
            t.set(x, y, z, s);
            all++;
        }
        Collapse c = new Collapse(t, 49, 0, 49, 48, 3000, 1);
        c.open();
        for (int x = 0; x < 99; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 99; z++) if (t.at(x, y, z).solid()) c.remove(x, y, z, 0, 0, 0, true);
        c.close();
        for (int i = 0; i < 40 && c.count < all * .9; i++) {
            c.step();
            c.taken();
        }
        assertTrue(c.count >= all * .9, "of " + all + " fell " + c.count);
        c.free();
    }

    /** The physics gives way while a house is let go: the step ends with the error, and the end without motion finds every block that left. */
    @Test
    void aFallWithoutBodiesIsLaidDown() {
        Collapse c = new Collapse(Buildings.flats(), 0, 0, 0, 48, 3000, 1);
        c.open();
        for (int x = 0; x < 37; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 12; z++) c.remove(x, y, z, 0, 0, 0, true);
        c.close();
        c.spoil();
        assertThrows(IllegalStateException.class, () -> {
            for (int k = 0; k < 600; k++) c.step();
        });
        IntOpenHashSet air = new IntOpenHashSet();
        // twice: the step that failed, and the end
        for (int k = 0; k < 2; k++) {
            air.addAll(c.left);
            for (Collapse.Rest r : c.rests) assertTrue(air.remove(r.block()));
            for (Collapse.Crumb b : c.crumbs) assertTrue(air.remove(b.block()));
            if (k == 0) assertTrue(air.size() > 2000, air.size() + " in the air");
            c.taken();
            if (k == 0) c.finish();
        }
        assertEquals(0, air.size(), "blocks nobody has");
        assertFalse(c.active());
        assertStands(c);
        c.free();
    }

    /** The very look at what stood on the foot meets an error: the end looks once more, and the house does not stand on nothing. */
    @Test
    void anErrorInTheLookLeavesNoHouseInTheAir() {
        Town t = Buildings.flats();
        boolean[] fails = new boolean[1];
        Collapse c = new Collapse((x, y, z) -> {
            if (fails[0] && y == 20) throw new IllegalStateException("for a test");
            return t.at(x, y, z);
        }, 0, 0, 0, 48, 3000, 1);
        c.open();
        for (int x = 0; x < 37; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 12; z++) c.remove(x, y, z, 0, 0, 0, true);
        c.close();
        fails[0] = true;
        assertThrows(IllegalStateException.class, c::step);
        fails[0] = false;
        c.taken();
        c.finish();
        assertStands(c);
        c.free();
    }

    private static void assertStands(Collapse c) {
        for (int x = -10; x < 47; x++) for (int z = -10; z < 22; z++) for (int y = 1; y < 36; y++)
            if (c.at(x, y, z).solid()) assertTrue(c.at(x, y - 1, z).solid(), "hangs at " + x + " " + y + " " + z);
    }

    /** Rubble on a floating town of 131,000 blocks and more: what has no way to the land is gone through once, not for every piece that lies on it, which took minutes. */
    @Test
    void aFloatingTownIsSearchedOnce() {
        Town one = Buildings.core(17, 17, 26, 5, 4, 3, false), t = new Town().box(-55, 60, -55, 55, 60, 55, Stuffs.SOIL).box(-25, 58, -25, 25, 64, 25, Stuffs.SOIL);
        t.ground = Stuff.AIR;
        int all = 0;
        for (int x = 0; x < 51; x++) for (int y = 0; y < 104; y++) for (int z = 0; z < 51; z++) if (one.at(x % 17, y, z % 17).form() != Stuff.Form.VOID) {
            t.set(x - 25, 65 + y, z - 25, one.at(x % 17, y, z % 17));
            all++;
        }
        assertTrue(all > 120_000, "too small a town, " + all);
        Collapse c = new Collapse(t, -20, 0, -20, 48, 3000, 1);
        c.open();
        for (int x = -25; x <= -9; x++) for (int y = 65; y < 69; y++) for (int z = -25; z <= -15; z++) if (t.at(x, y, z).solid()) c.remove(x, y, z, 0, 0, 0, true);
        c.close();
        long worst = 0;
        for (int k = 0; k < 6000 && c.active(); k++) {
            long at = System.nanoTime();
            c.step();
            worst = Math.max(worst, System.nanoTime() - at);
            c.taken();
        }
        assertFalse(c.active(), c.waits());
        assertTrue(c.count < all / 2 && worst < 20e9, "fell " + c.count + " of " + all + ", longest step " + worst / 1e9 + " s");
        c.free();
    }
}
