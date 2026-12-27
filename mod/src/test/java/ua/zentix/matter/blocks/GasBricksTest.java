package ua.zentix.matter.blocks;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The provider against a made-up client world: what it reads, in which order, and that changes reach every brick they touch. */
class GasBricksTest {
    /** Ground at y = 8, single changed blocks over it; world of sections −4 to 7. */
    private static final class World implements BlockSource {
        final Map<Long, Short> set = new HashMap<>();
        final Set<Long> absent = new HashSet<>();
        final List<String> read = new ArrayList<>();
        final Set<Long> touched = new HashSet<>();
        int ground = 8, grounds, mixed;
        boolean failing;

        short at(int x, int y, int z) {
            if (y < -64) return ShapeTable.CLOSED;
            Short s = set.get(GasBricks.key(x, y, z));
            return s != null ? s : y < 8 ? ShapeTable.CLOSED : ShapeTable.OPEN;
        }

        /** What a client sees: absent chunks by their ground. */
        short seen(int x, int y, int z) {
            if (absent.contains(GasBricks.key(x >> 4, 0, z >> 4))) return y < ground ? ShapeTable.CLOSED : ShapeTable.OPEN;
            return at(x, y, z);
        }

        @Override public int minSection() { return -4; }
        @Override public int maxSection() { return 8; }

        @Override
        public Column column(int cx, int cz) {
            if (absent.contains(GasBricks.key(cx, 0, cz))) return null;
            return sy -> {
                read.add(cx + " " + sy + " " + cz);
                if (!touched.contains(GasBricks.key(cx, 0, cz))) return sy < 0 ? SectionBlocks.CLOSED : sy > 0 ? SectionBlocks.OPEN : (table, out) -> SectionBlocks.ground(0, flat()).shapes(table, out);
                short[] copy = new short[4096];
                boolean open = true, closed = true;
                for (int i = 0; i < 4096; i++) {
                    copy[i] = at(cx * 16 + (i & 15), sy * 16 + (i >> 8), cz * 16 + (i >> 4 & 15));
                    open &= copy[i] == ShapeTable.OPEN;
                    closed &= copy[i] == ShapeTable.CLOSED;
                }
                if (!open && !closed) mixed++;
                if (failing) return (table, out) -> { throw new StackOverflowError("a mod's shape"); };
                return open ? SectionBlocks.OPEN : closed ? SectionBlocks.CLOSED : (table, out) -> System.arraycopy(copy, 0, out, 0, 4096);
            };
        }

        private static int[] flat() {
            int[] g = new int[16];
            java.util.Arrays.fill(g, 8);
            return g;
        }

        void put(int x, int y, int z, short shape) {
            touched.add(GasBricks.key(x >> 4, 0, z >> 4));
            set.put(GasBricks.key(x, y, z), shape);
        }

        @Override
        public int[] ground(int cx, int cz) {
            grounds++;
            int[] g = new int[16];
            java.util.Arrays.fill(g, ground);
            return g;
        }
    }

    private final World world = new World();
    private final ArrayDeque<Runnable> queue = new ArrayDeque<>();
    /** One unit per look at the clock: a budget is a number of columns. */
    private long time;
    private final GasBricks bricks = new GasBricks(world, queue::add, () -> time++);
    private final List<GasBricks.Brick> changed = new ArrayList<>();

    /** The world computed anew; dropped with every change. */
    private BlockWorld fresh;

    private void frame(long budget) {
        bricks.take(changed::add);
        bricks.read(0, 10, 0, budget);
    }

    private void work() {
        while (!queue.isEmpty()) queue.poll().run();
    }

    private void settle() {
        fresh = null;
        for (int i = 0; i < 100_000; i++) {
            frame(1000);
            work();
            if (bricks.pending() == 0 && queue.isEmpty()) return;
        }
        throw new AssertionError("never settles: " + bricks.pending());
    }

    private void matches(GasBricks.Brick b) {
        // past the changed middle (sections -5 to 4) every column is the same
        if (fresh == null) fresh = new BlockWorld(world::seen, (x, y, z) -> new int[]{far(x), Math.clamp(y, -5, 8), far(z)});
        assertArrayEquals(fresh.brick(b.level(), b.x(), b.y(), b.z()), b.cells(), "brick " + b.level() + ": " + b.x() + " " + b.y() + " " + b.z());
    }

    private static int far(int section) {
        return section < -5 || section > 4 ? 5 : section;
    }

    private void set(int x, int y, int z, int shape) {
        fresh = null;
        world.put(x, y, z, (short) shape);
        bricks.blockChanged(x, y, z);
    }

    @Test
    void keysKeepTheirSigns() {
        for (int x : new int[]{0, 1, -1, 1_875_000, -1_875_000})
            for (int y : new int[]{0, 5, -4, -128, 127}) {
                long k = GasBricks.key(x, y, -x);
                assertEquals(x, GasBricks.x(k));
                assertEquals(y, GasBricks.y(k));
                assertEquals(-x, GasBricks.z(k));
            }
    }

    @Tag("manual")
    @Test
    void everyLevelReadsTheWorldAndFollowsChanges() {
        SplittableRandom r = new SplittableRandom(5);
        for (int i = 0; i < 3000; i++) set(r.nextInt(-40, 40), r.nextInt(-20, 40), r.nextInt(-40, 40), r.nextInt(2));
        world.absent.add(GasBricks.key(1, 0, -1));
        world.absent.add(GasBricks.key(-3, 0, 0));
        world.ground = 21;
        List<GasBricks.Brick> all = new ArrayList<>();
        for (int l = 0; l < GasBricks.LEVELS; l++)
            // the coarsest reach over a thousand blocks: two of each will do
            for (int i = 0; i < (l < 6 ? 8 : 2); i++) all.add(bricks.ask(l, (i & 1) - 1, l == 0 ? 1 + (i >> 1 & 1) : (i >> 1 & 1) - (l == 1 ? 0 : 1), (i >> 2) - 1));
        settle();
        for (var b : all) matches(b);
        SplittableRandom pick = new SplittableRandom(9);
        // single changes on section and brick borders, some between the frames of others
        for (int round = 0; round < 14; round++) {
            for (int k = 0; k <= round % 4; k++) {
                set(r.nextInt(-3, 3) * 16 + r.nextInt(-1, 1), r.nextInt(-1, 2) * 16 + r.nextInt(-1, 1), r.nextInt(-3, 3) * 16 + r.nextInt(-1, 1), r.nextInt(2));
                frame(3);
                if (r.nextInt(3) == 0 && !queue.isEmpty()) queue.poll().run();
            }
            settle();
            // every brick of the fine levels, and a changing choice of the coarse ones
            for (var b : all) if (b.level() < 5 || pick.nextInt(4) == 0) matches(b);
        }
        for (var b : all) matches(b);
        // the absent chunks arrive
        world.absent.clear();
        bricks.chunkArrived(1, -1);
        bricks.chunkArrived(-3, 0);
        settle();
        for (var b : all) matches(b);
    }

    @Test
    void aChangeServesTheOldBytesThenComesAheadOfNewBricks() {
        GasBricks.Brick near = bricks.ask(1, 0, 0, 0);
        settle();
        byte[] before = near.cells();
        assertEquals(1, near.version());
        for (int i = 0; i < 40; i++) bricks.ask(1, 0, 1 + i % 3, i);
        changed.clear();
        set(3, 7, 3, ShapeTable.OPEN);
        assertSame(before, near.cells());
        // smallest budget: one frame reads it and hands it over, the next publishes
        frame(0);
        work();
        frame(0);
        assertEquals(2, near.version());
        assertTrue(changed.contains(near));
        matches(near);
    }

    @Test
    void aChangeThatLooksTheSameIsNotPublished() {
        GasBricks.Brick b = bricks.ask(2, 0, 0, 0);
        settle();
        bricks.blockChanged(3, 9, 3);
        settle();
        assertEquals(1, b.version());
    }

    /** A solid that turned into blocks waits for this: the bytes are behind from the change until they are assembled anew, and only of the bricks near it. */
    @Test
    void aBrickIsBehindUntilItsChangeIsAssembled() {
        GasBricks.Brick b = bricks.ask(1, 0, 0, 0), far = bricks.ask(1, 4, 0, 4); settle(); assertFalse(bricks.behind(b));
        set(3, 9, 3, ShapeTable.CLOSED); int was = b.version(); assertTrue(bricks.behind(b)); assertFalse(bricks.behind(far));
        for (int i = 0; b.version() == was; i++) { assertTrue(bricks.behind(b), "step " + i); assertTrue(i < 1000); frame(1000); work(); }
        settle(); assertFalse(bricks.behind(b)); matches(b);
    }

    @Test
    void nearestFirst() {
        for (int x : new int[]{9, 2, 5, 0, 7}) bricks.ask(1, x, 0, 0);
        for (int i = 0; i < 200; i++) {
            frame(0);
            work();
        }
        assertEquals(List.of(0, 2, 5, 7, 9), changed.stream().map(GasBricks.Brick::x).toList());
    }

    @Test
    void theWorkersQueueStaysShort() {
        for (int x = -8; x < 8; x++)
            for (int z = -8; z < 8; z++) {
                bricks.ask(1, x, 0, z);
                set(x * 16 + 1, 9, z * 16 + 1, ShapeTable.CLOSED);
            }
        for (int i = 0; i < 50; i++) frame(1_000_000);
        assertTrue(world.mixed <= GasBricks.BACKLOG + 24, "read while the worker stood: " + world.mixed);
        settle();
        for (int x = -8; x < 8; x++) assertNotNull(bricks.get(1, x, 0, 3).cells());
    }

    @Test
    void absentChunksStandOnTheKnownGround() {
        for (int x = -2; x < 3; x++) for (int z = -2; z < 3; z++) world.absent.add(GasBricks.key(x, 0, z));
        world.ground = 13;
        GasBricks.Brick b = bricks.ask(1, 0, 0, 0);
        settle();
        assertEquals(List.of(), world.read, "no block of an absent chunk is touched");
        matches(b);
        assertEquals(0, BlockWorld.at(b.cells(), 1, 0, 13, 0), "floor at the ground");
        // the ground becomes known better
        world.ground = 10;
        bricks.groundChanged(-100, -100, -60, 100);
        settle();
        assertEquals(1, b.version(), "elsewhere");
        bricks.groundChanged(4, 4, 5, 5);
        bricks.groundChanged(-16, -16, 31, 31);
        bricks.groundChanged(-16, 0, 0, 20);
        bricks.groundChanged(0, -16, 0, -16);
        settle();
        matches(b);
    }

    @Tag("manual")
    @Test
    void releasedBricksFreeOnlyWhatNobodyNeeds() {
        GasBricks.Brick a = bricks.ask(5, 0, 0, 0), b = bricks.ask(6, 0, 0, 0);
        set(3, 9, 3, ShapeTable.CLOSED);
        settle();
        bricks.release(6, 0, 0, 0);
        assertNull(bricks.get(6, 0, 0, 0));
        settle();
        for (int i = 0; i < 2000; i++) frame(1000);
        work();
        set(15, 9, 15, ShapeTable.CLOSED);
        settle();
        matches(a);
        assertSame(a, bricks.ask(5, 0, 0, 0));
        // asked again: read again where it was freed
        world.read.clear();
        GasBricks.Brick again = bricks.ask(6, 0, 0, 0);
        settle();
        matches(again);
        assertEquals(2, bricks.asked());
        assertFalse(world.read.isEmpty(), "what only it needed had been freed");
        assertEquals(1, b.version(), "a released brick is not rebuilt");
    }

    @Test
    void aSectionChangedJustBeforeItsReleaseIsNotServedOld() {
        set(3, 20, 3, ShapeTable.CLOSED);
        bricks.ask(1, 0, 1, 0);
        settle();
        set(3, 20, 3, ShapeTable.OPEN);
        // the change is known, but the worker's queue is full of others when the brick goes
        bricks.release(1, 0, 1, 0);
        frame(0);
        work();
        GasBricks.Brick b = bricks.ask(1, 0, 1, 0);
        settle();
        matches(b);
        assertSame(BrickCells.OPEN, b.cells());
    }

    @Tag("manual")
    @Test
    void aChangeWhileAReleasedBrickIsStillHeldIsNotLost() {
        bricks.ask(1, 0, 1, 0);
        bricks.ask(6, 0, 0, 0);
        settle();
        bricks.release(1, 0, 1, 0);
        bricks.release(6, 0, 0, 0);
        assertEquals(0, bricks.asked());
        set(3, 20, 3, ShapeTable.CLOSED);
        GasBricks.Brick b = bricks.ask(1, 0, 1, 0);
        settle();
        matches(b);
        // and while they are being freed
        bricks.release(1, 0, 1, 0);
        frame(0);
        set(3, 20, 3, ShapeTable.OPEN);
        frame(0);
        b = bricks.ask(1, 0, 1, 0);
        settle();
        matches(b);
    }

    @Test
    void aChunkThatLeftKeepsItsBlocks() {
        set(3, 20, 3, ShapeTable.CLOSED);
        set(4, 21, 4, ShapeTable.CLOSED);
        GasBricks.Brick real = bricks.ask(1, 0, 1, 0);
        settle();
        byte[] house = real.cells();
        // changed, but gone before it is read again
        set(3, 20, 3, ShapeTable.OPEN);
        for (int x = -2; x < 3; x++) for (int z = -2; z < 3; z++) world.absent.add(GasBricks.key(x, 0, z));
        GasBricks.Brick ground = bricks.ask(2, 0, 0, 0);
        settle();
        assertArrayEquals(house, real.cells(), "the last blocks known");
        matches(ground);
        // better ground reaches only what stands on it
        world.ground = 11;
        bricks.groundChanged(0, 0, 15, 15);
        bricks.groundChanged(-100, -100, 100, 100);
        settle();
        assertArrayEquals(house, real.cells());
        matches(ground);
        // back again: read anew
        world.absent.clear();
        for (int x = -2; x < 3; x++) for (int z = -2; z < 3; z++) bricks.chunkArrived(x, z);
        settle();
        matches(real);
        matches(ground);
    }

    @Test
    void changedGroundIsSpreadOverFrames() {
        for (int x = -6; x < 6; x++) for (int z = -6; z < 6; z++) world.absent.add(GasBricks.key(x, 0, z));
        for (int x = -4; x < 4; x++) for (int z = -4; z < 4; z++) bricks.ask(1, x, 0, z);
        settle();
        world.ground = 5;
        world.grounds = 0;
        for (int i = 0; i < 1000; i++) bricks.groundChanged(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);
        assertEquals(0, world.grounds, "only noted");
        for (int i = 1; i < 10; i++) {
            frame(0);
            assertEquals(i, world.grounds, "one column a frame at the smallest budget");
        }
        settle();
        for (int x = -4; x < 4; x++) matches(bricks.get(1, x, 0, 2));
    }

    @Tag("manual")
    @Test
    void aFailingSectionStopsNothing() {
        world.failing = true;
        set(3, 9, 3, ShapeTable.CLOSED);
        for (int x = 0; x < GasBricks.BACKLOG + 10; x++) set(x * 16, 9, 0, ShapeTable.CLOSED);
        for (int x = 0; x < GasBricks.BACKLOG + 10; x++) bricks.ask(1, x, 0, 0);
        settle();
        assertEquals(1, bricks.get(1, GasBricks.BACKLOG, 0, 0).version());
    }

    @Test
    void rereadsEverythingWhenTagsChange() {
        GasBricks.Brick b = bricks.ask(3, 0, 0, 0);
        settle();
        world.put(5, 20, 5, ShapeTable.CLOSED);
        bricks.reread();
        settle();
        matches(b);
        assertEquals(2, b.version());
    }
}
