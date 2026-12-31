package ua.zentix.destruction.law;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.SplittableRandom;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** A small cut in a large building is answered by what it changed, and the answer is that of the whole building asked anew. */
class KeptTest {
    private static long key(int x, int y, int z) {
        return (long) x << 40 ^ (long) (z & 0xFFFFF) << 20 ^ y & 0xFFFFF;
    }

    private static Frame look(Town t, int x, int y, int z) {
        return Frame.around(t, new int[]{x}, new int[]{y}, new int[]{z}, 1, 48);
    }

    /** Mines a block here, burns one there, takes a whole corner now and then; after each the kept answers are those from the beginning. */
    private static void compare(String name, Frame f, long seed) {
        SplittableRandom rnd = new SplittableRandom(seed);
        Poise kept = new Poise(f);
        while (kept.next(false) != null) {}
        f.moved.clear();
        f.ways();
        for (int cut = 0; cut < 60; cut++) {
            int i = rnd.nextInt(f.n), r = cut % 10 == 9 ? 3 : 0;
            if (cut % 7 == 3) f.weaken(f.x[i], f.y[i], f.z[i], .3);
            else for (int dx = -r; dx <= r; dx++) for (int dy = -r; dy <= r; dy++) for (int dz = -r; dz <= r; dz++) f.remove(f.x[i] + dx, f.y[i] + dy, f.z[i] + dz);
            kept.lost(f.moved);
            f.moved.clear();
            while (kept.next(false) != null) {}
            Poise anew = new Poise(f);
            while (anew.next(false) != null) {}
            f.ways();
            double[] share = f.share;
            f.shares();
            assertArrayEquals(f.share, share, name + ", shares after cut " + cut);
            Reach ways = new Reach(f, false, share), glassy = new Reach(f, true, share);
            ways.all();
            glassy.all();
            f.share = share;
            assertArrayEquals(ways.way, f.ways.way, name + ", ways after cut " + cut);
            assertArrayEquals(glassy.way, f.glassy.way, name + ", ways over glass after cut " + cut);
            for (int k = 0; k < f.n; k++) {
                Poise.Part a = anew.of[k], b = kept.of[k];
                assertEquals(a == null, b == null, name);
                if (a == null) continue;
                assertEquals(a.nodes.length, b.nodes.length, name + ", part after cut " + cut);
                assertEquals(a.w, b.w, 1e-6 * a.w + 1e-9, name + ", weight after cut " + cut);
                assertEquals(a.x, b.x, 1e-6 * Math.abs(a.x) + 1e-6, name);
                assertEquals(a.top, b.top, name);
                assertEquals(a.hit, b.hit, name);
                assertEquals(a.held, b.held, name);
                assertEquals(a.foot == null ? 0 : a.foot.length, b.foot == null ? 0 : b.foot.length, name + ", foot after cut " + cut);
            }
            int[] none = f.adrift();
            assertArrayEquals(new Footing(f).all(), none, name + ", what hangs on nothing after cut " + cut);
            // as a step of the frame does
            for (int k : none) f.remove(f.x[k], f.y[k], f.z[k]);
        }
    }

    @Tag("manual")
    @Test
    void whatIsKeptIsWhatIsFoundAnew() {
        for (long seed = 1; seed <= 4; seed++) {
            compare("flats", look(Buildings.flats(), 0, 0, 0), seed);
            compare("glazed tower", look(Buildings.lobby(9, Stuffs.BOARDS), 0, 3, 0), seed);
            compare("bridge", look(Buildings.bridge(), 0, 11, 0), seed);
            compare("cottage", look(Buildings.cottage(), 0, 0, 0), seed);
        }
    }

    /**
     * One pane out of a wall in a joined quarter of 88,000 blocks: the ways of a handful of blocks can have changed. Every block of the quarter was asked again after each such cut, a third of all the
     * time its laws took, and nothing came of it.
     */
    @Test
    void aSmallCutAsksFewBlocks() {
        Frame f = look(Buildings.quarter(9, 4, 30), 24, 0, 24);
        assertTrue(f.n > 50_000, "of " + f.n);
        f.ways();
        f.adrift();
        for (int y = 9; y < 100; y += 10) {
            f.remove(30, y, 24);
            f.ways();
            f.adrift();
            assertTrue(f.ways.asked < 2000, f.ways.asked + " blocks asked of " + f.n);
            assertTrue(f.footing.asked < 2000, f.footing.asked + " blocks asked for their footing of " + f.n);
        }
    }

    /** What every bond of a large building bears, to the last bit, whoever has worked it out: one thread goes over the bonds, several over the blocks. */
    @Test
    void aLoadIsTheSameWithAnyNumberOfThreads() {
        Town t = Buildings.quarter(9, 4, 30);
        Frame alone = look(t, 24, 0, 24);
        ExecutorService threads = Executors.newFixedThreadPool(3);
        try {
            Split.with(threads, 3, 64);
            Frame helped = look(t, 24, 0, 24);
            for (Frame f : new Frame[]{alone, helped}) {
                for (int y = 0; y < 3; y++) for (int z = 24; z < 31; z++) f.remove(24, y, z);
                for (int k = 0; k < 6; k++) f.step(.05);
            }
            assertArrayEquals(alone.bears, helped.bears);
            assertArrayEquals(alone.u, helped.u);
        } finally {
            Split.with(r -> {}, 0, 0);
            threads.shutdown();
        }
    }

    /** What a load is worked out with is let go while a building is at rest: what its bonds bear and give afterwards is the same to the last bit. */
    @Test
    void aBuildingThatRestedAnswersAsOneThatDidNot() {
        Town t = Buildings.quarter(9, 4, 30);
        Frame rested = look(t, 24, 0, 24), kept = look(t, 24, 0, 24);
        for (Frame f : new Frame[]{rested, kept}) for (int cut = 0; cut < 5; cut++) {
            // blocks of a foot one after another, and a blow: bonds give and break, parts fall
            for (int z = 24; z < 27; z++) for (int y = 0; y < 3; y++) f.remove(24 + cut, y, z);
            f.press(Math.max(0, f.at(30, 13, 30)), 40);
            for (int k = 0; k < 4; k++) f.step(.05);
            if (f == rested) f.idle();
        }
        assertTrue(kept.loose.size() + kept.crushed.size() > 0, "nothing fell");
        assertEquals(kept.loose.size(), rested.loose.size());
        assertEquals(kept.crushed, rested.crushed);
        assertArrayEquals(kept.bears, rested.bears);
        // nought of either sign
        for (int i = 0; i < kept.n; i++) assertEquals(kept.u[i] + 0.0, rested.u[i] + 0.0, 0, "block " + i);
    }

    /**
     * Whether rock over caves goes on far enough to be land is known from the block beside it: a look at a mountainside after a pile of charges begins at thousands of its blocks, and every one of them went over
     * hundreds of others for that, two thirds of all the time its laws took.
     */
    @Test
    void aMountainOverCavesIsGoneOverOnce() {
        Town t = Buildings.mountain();
        Frame.Ground ground = new Frame.Ground(t);
        int asked = 0, land = 0;
        for (int x = 50; x < 110; x++) for (int z = 50; z < 110; z++) for (int y = 40; y < 70; y++) if (t.at(x, y, z).natural()) {
            asked++;
            if (ground.is(x, y, z)) land++;
        }
        assertTrue(land > asked / 2, land + " of " + asked + " are land");
        assertTrue(ground.walked < 4L * asked, ground.walked + " blocks gone over for " + asked);
    }

    /**
     * A block out of a cave's wall is no matter to roofs far off, each block of which hangs under its own rock: a look along them went over 120,000 blocks for it, half a second, and found that all stands. Where it ends the
     * roof is held by what it goes on to.
     */
    @Test
    void aLookIntoACaveEndsNearTheHole() {
        Town t = Buildings.caves();
        int looks = 0;
        for (int x = 50; x < 110; x += 7) for (int z = 50; z < 110; z += 9) for (int y = 20; y < 50; y += 5) {
            if (!t.at(x, y, z).solid() || t.at(x, y - 1, z).solid()) continue;
            looks++;
            Frame f = look(t, x, y, z);
            assertTrue(f.n < 15_000, f.n + " blocks looked at for one at " + x + " " + y + " " + z);
            f.remove(x, y, z);
            for (int k = 0; k < 40 && f.step(.05); k++) {}
            assertEquals(0, f.loose.size() + f.crushed.size(), "fell for one at " + x + " " + y + " " + z);
        }
        assertTrue(looks > 20, looks + " looks");
    }

    /** What falls through a hole in a cave's roof lands on its floor: that is looked at though the way to it along the roof is long, and though grass grows on it. */
    @Test
    void theFloorUnderAHoleInACaveIsLookedAt() {
        for (Stuff on : new Stuff[]{Stuff.AIR, Stuffs.PLANT}) {
            Town t = new Town();
            t.ground = Stuffs.ROCK;
            // two caves one over the other, 100 wide, a floor two thick between them
            t.box(0, 0, 0, 99, 9, 99, Stuff.AIR).box(0, 10, 0, 99, 11, 99, Stuffs.ROCK).box(0, 12, 0, 99, 19, 99, Stuff.AIR).box(-9, 20, -9, 108, 26, 108, Stuffs.ROCK);
            t.box(-9, 0, -9, -1, 19, 108, Stuffs.ROCK).box(100, 0, -9, 108, 19, 108, Stuffs.ROCK).box(0, 0, -9, 99, 19, -1, Stuffs.ROCK).box(0, 0, 100, 99, 19, 108, Stuffs.ROCK);
            t.set(50, 12, 50, on);
            Frame f = look(t, 50, 20, 50);
            assertTrue(f.at(50, 11, 50) >= 0, "the floor under " + on.name());
        }
    }

    /** What notes are written into goes from one question to the next: it must come back empty. */
    @Test
    void notesOfOneQuestionAreNoneOfTheNext() {
        Town caves = Buildings.caves(), paved = Buildings.paved();
        Frame.Ground fresh = new Frame.Ground(paved);
        Scratch room = new Scratch();
        for (Town t : new Town[]{caves, paved}) {
            Frame.Ground ground = new Frame.Ground(t).in(room);
            for (int x = 60; x < 90; x++) for (int z = 60; z < 90; z++) for (int y = 0; y < 20; y++) {
                byte is = ground.what(x, y, z);
                boolean roof = ground.roof(x, y, z);
                if (t != paved) continue;
                assertEquals(fresh.what(x, y, z), is, "at " + x + " " + y + " " + z);
                assertEquals(fresh.roof(x, y, z), roof, "at " + x + " " + y + " " + z);
            }
            ground.done();
        }
        assertTrue(!room.pages.isEmpty(), "no page came back");
    }

    /** Every new look has in it what went before it: a long fall asks beside each place once, for asked again it answers nothing new, in the same order. */
    @Test
    void aPlaceAskedAgainAnswersNothingNew() {
        Town t = Buildings.quarter(9, 4, 30);
        IntArrayList once = new IntArrayList();
        LongOpenHashSet went = new LongOpenHashSet();
        for (int x = -8; x < 40; x++) for (int z = -8; z < 40; z++) for (int y = 3; y < 5; y++) if (t.at(x, y, z).solid()) {
            once.add(x);
            once.add(y);
            once.add(z);
            went.add(key(x, y, z));
        }
        Cells now = (x, y, z) -> went.contains(key(x, y, z)) ? Stuff.AIR : t.at(x, y, z);
        IntArrayList again = new IntArrayList(once);
        for (int k = 0; k < 3; k++) again.addAll(once);
        Frame.Kept[] loose = {(x, y, z) -> false, (x, y, z) -> y == 5 && x % 3 == 0};
        for (Frame.Kept rubble : loose) {
            long[] first = Frame.beside(now, t, (x, y, z) -> true, rubble, once.toIntArray(), null).toLongArray();
            assertTrue(first.length > 1000, first.length + " blocks without a hold");
            assertArrayEquals(first, Frame.beside(now, t, (x, y, z) -> true, rubble, again.toIntArray(), null).toLongArray());
        }
        Frame f = look(t, once.getInt(0), once.getInt(1), once.getInt(2));
        for (int k = 0; k < once.size(); k += 3) f.remove(once.getInt(k), once.getInt(k + 1), once.getInt(k + 2));
        LongLinkedOpenHashSet gone = new LongLinkedOpenHashSet();
        long[] alone = f.hangs(now, t, (x, y, z) -> true, loose[0], gone, null).toLongArray();
        f.gone(gone);
        int places = gone.size();
        f.gone(gone);
        assertEquals(places, gone.size());
        assertTrue(places > 1000 && alone.length > 1000, places + " places gone, " + alone.length + " blocks without a hold");
        assertArrayEquals(alone, f.hangs(now, t, (x, y, z) -> true, loose[0], gone, null).toLongArray());
    }
}
