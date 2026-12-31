package ua.zentix.destruction.law;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

class FallTest {
    static Removals box(Town t, int x0, int y0, int z0, int x1, int y1, int z1) {
        return box(t, x0, y0, z0, x1, y1, z1, false);
    }

    private static Removals box(Town t, int x0, int y0, int z0, int x1, int y1, int z1, boolean loose) {
        Removals r = new Removals();
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) if (t.at(x, y, z).solid() || loose && t.at(x, y, z).form() == Stuff.Form.LOOSE) r.add(x, y, z, 0, 0, 0, false, false);
        return r;
    }

    static Fall go(String name, Town t, Removals r) {
        long at = System.nanoTime();
        Frame f = Frame.around(t, r.x, r.y, r.z, r.size, 48);
        long built = System.nanoTime();
        Fall fall = Fall.after(t, r, 48);
        System.out.printf("%-34s of %5d blocks %4d gone, %5d fall, %5d lie; look %.0f ms, all %.0f ms%n", name, f.n, r.size, fall.fell.size(), fall.lies.size(),
                (built - at) / 1e6, (System.nanoTime() - built) / 1e6);
        Set<Long> taken = new HashSet<>();
        for (int[] l : fall.lies) assertTrue(taken.add(Town.key(l[0], l[1], l[2])), "two in one place");
        return fall;
    }

    @Tag("manual")
    @Test
    void untouchedStands() {
        for (Town t : new Town[]{Buildings.flats(), Buildings.tower(), Buildings.cottage(), Buildings.bridge()}) {
            Frame f = Frame.around(t, new int[]{0}, new int[]{0}, new int[]{0}, 1, 48);
            assertTrue(f.n > 100 && !f.step(.1) && f.loose.isEmpty());
            // a scratch wakes the whole of it
            Removals r = new Removals();
            r.add(0, 3, 0, 0, 0, 0, false, false);
            assertTrue(go("one block of it", t, r).fell.size() < 5);
        }
    }

    /** Nodes let go until the frame is still, the load worked out in portions of {@code rounds}; {@code late}: also taken away between two portions. */
    private static Set<Integer> letGo(Town t, Removals r, int rounds, Removals late, double push) {
        Frame f = Frame.around(t, r.x, r.y, r.z, r.size, 48);
        for (int i = 0; i < r.size; i++) f.remove(r.x[i], r.y[i], r.z[i]);
        Set<Integer> fell = new HashSet<>();
        int k = 0;
        for (; k < 200_000 && !f.quiet(); k++) {
            if (rounds == 0) f.step(.05);
            else f.step(.05, (long) rounds * f.n);
            // in the middle of the first load, or before it when it comes whole
            if (k == 0) {
                for (int i = 0; i < late.size; i++) f.remove(late.x[i], late.y[i], late.z[i]);
                if (push > 0) for (int i = 0; i < f.n; i++) if (f.y[i] == 6) f.press(i, push);
            }
            for (Frame.Loose l : f.loose) for (int i : l.nodes()) fell.add(i);
            f.loose.clear();
            fell.addAll(f.crushed);
            f.crushed.clear();
        }
        assertTrue(k < 200_000, "still at last");
        return fell;
    }

    @Tag("manual")
    @Test
    void aLoadInPortionsIsTheSameLoad() {
        Town t = Buildings.flats();
        Removals hole = box(t, 0, 0, 0, 12, 3, 4), more = box(t, 0, 0, 5, 12, 3, 6), none = new Removals();
        int whole = letGo(t, hole, 0, none, 0).size(), parts = letGo(t, hole, 8, none, 0).size();
        assertTrue(whole > 100 && Math.abs(parts - whole) <= whole * .1, whole + " fall at once, " + parts + " in portions");
        int both = letGo(t, hole, 0, more, 0).size(), between = letGo(t, hole, 8, more, 0).size();
        assertTrue(Math.abs(between - both) <= both * .1, both + " fall with more gone, " + between + " when it went between two portions");
        // a blow that comes while the load is worked out is felt
        assertTrue(letGo(t, none(t), 8, none, 0).isEmpty() && !letGo(t, none(t), 8, none, 3000).isEmpty());
    }

    /**
     * A house bears one moment at a time, however long its load takes to be worked out: a weight that went over a roof a row a step was laid on every row at once, and a house beside
     * a falling tower lost three times what the tower's pieces took from it. The same rows struck together do bring it down.
     */
    @Test
    void whatStrikesOneAfterAnotherIsNotBorneAtOnce() {
        int whole = struck(false, 100), parts = struck(false, 1), once = struck(true, 1);
        System.out.printf("a weight goes over a roof: %d fall with the load worked out in a step, %d in many; laid on all of it together: %d%n", whole, parts, once);
        assertEquals(whole, parts);
        assertTrue(once > 300, once + " fall");
    }

    /** A wide roof on four posts. */
    private static Frame roof() {
        Town t = new Town().box(0, 6, 0, 12, 7, 12, Stuffs.CONCRETE);
        for (int x : new int[]{1, 11}) for (int z : new int[]{1, 11}) t.box(x, 0, z, x, 5, z, Stuffs.CONCRETE);
        return Frame.around(t, new int[]{0}, new int[]{7}, new int[]{0}, 1, 48);
    }

    /** Blocks it loses as its rows are struck one a step, or all in one; {@code eights}: of the load's rounds, so many times eight are done in a step. */
    private static int struck(boolean together, int eights) {
        Frame f = roof();
        int fell = 0;
        for (int k = 0; k < 4000 && (k < 13 || !f.quiet()); k++) {
            for (int x = 0; x < 13; x++) if (together ? k == 0 : x == k) for (int z = 0; z < 13; z++) if (f.at(x, 7, z) >= 0) f.press(f.at(x, 7, z), 25);
            f.step(.05, 8L * eights * f.n);
            for (Frame.Loose l : f.loose) fell += l.nodes().length;
            fell += f.crushed.size();
            f.loose.clear();
            f.crushed.clear();
        }
        return fell;
    }

    /** A blow that breaks the block it strikes does so though another moment, while the load was worked out, was the harder one. */
    @Test
    void aBlowBesideAHarderMomentIsFelt() {
        Frame f = roof();
        int struck = f.at(6, 7, 6), k = 0;
        for (int x = 0; x < 13; x++) f.press(f.at(x, 7, 12), 15);
        f.step(.05, 1);
        assertTrue(f.solving(), "the load takes more than a step");
        f.press(struck, 150);
        f.step(.05, 1);
        for (int x = 0; x < 13; x++) f.press(f.at(x, 7, 0), 15);
        for (; k < 4000 && !f.quiet(); k++) f.step(.05, 1);
        assertFalse(f.stands(struck));
        assertTrue(f.stands(f.at(12, 7, 0)) && f.loose.stream().mapToInt(l -> l.nodes().length).sum() < 20, "the roof stands");
    }

    /** Nor are those borne at once that have all waited too long: a weight goes over the roof again and again while each load takes some twelve steps. */
    @Test
    void whatHasWaitedIsNotBorneAtOnceEither() {
        for (int push : new int[]{12, 15, 20}) {
            Frame f = roof();
            for (int k = 0; k < 4000 && (k < 40 || !f.quiet()); k++) {
                for (int z = 0; k < 40 && z < 13; z++) if (f.at(k % 13, 7, z) >= 0) f.press(f.at(k % 13, 7, z), push);
                if (k % 6 == 5) f.step(.05, 1);
                else f.moment();
            }
            assertTrue(f.quiet() && f.loose.stream().mapToInt(l -> l.nodes().length).sum() < 20, "the roof stands under " + push);
        }
    }

    /** Harder moments that keep coming, as a tower's rubble does, only put it off. */
    @Test
    void aBlowIsFeltUnderAHailOfHarderMoments() {
        Frame f = roof();
        int struck = f.at(6, 7, 6), k = 0;
        int[] rows = {0, 12, 1, 11, 2, 10};
        for (; k < 60 && f.stands(struck); k++) {
            if (k == 6) f.press(struck, 150);
            for (int z = 0; k != 6 && z < 13; z++) f.press(f.at(rows[k % 6], 7, z), 15);
            f.step(.05, 1);
        }
        assertTrue(k > 6 && k < 45, "gone after " + k + " steps");
        assertTrue(f.loose.stream().mapToInt(l -> l.nodes().length).sum() < 20, "the roof stands");
    }

    /**
     * Bonds are judged by a load that is worked out: of one joined quarter 25 times the whole load was still missing when the count was cut short, and a house that nothing
     * had touched lost half of itself by it.
     */
    @Tag("manual")
    @Test
    void noBondIsJudgedByHalfALoad() {
        Town t = Buildings.quarter(9, 4, 30);
        Removals r = box(t, 26, -6, 26, 34, -1, 35);
        for (int rounds : new int[]{0, 8}) {
            Frame f = Frame.around(t, r.x, r.y, r.z, r.size, 48);
            for (int i = 0; i < r.size; i++) f.remove(r.x[i], r.y[i], r.z[i]);
            for (int looks = 0; looks < 3; ) {
                if (rounds == 0) f.step(.05);
                else f.step(.05, (long) rounds * f.n);
                if (f.solving()) continue;
                looks++;
                assertTrue(f.unknown() <= 1e-4, "of the load of " + f.n + " blocks still missing: " + f.unknown());
            }
        }
    }

    /** A server that stops in the middle of a load leaves nothing overloaded standing. */
    @Tag("manual")
    @Test
    void aFallEndedBetweenPortionsIsEnded() {
        Town t = Buildings.flats();
        Removals r = box(t, 0, 0, 0, 12, 3, 4);
        Frame f = Frame.around(t, r.x, r.y, r.z, r.size, 48);
        for (int i = 0; i < r.size; i++) f.remove(r.x[i], r.y[i], r.z[i]);
        f.step(.05, 8L * f.n);
        assertTrue(!f.quiet() && f.loose.isEmpty());
        int whole = go("ended at once", t, r).fell.size(), late = Fall.finish(t, f).fell.size();
        assertTrue(f.quiet() && Math.abs(late - whole) <= whole * .1, whole + " fall, " + late + " of one ended between portions");
    }

    /** After an answer that took a great building many steps its next load waits as many, or what is in the air would wait for one after another. What hangs on nothing goes at once, and a house does not wait. */
    @Test
    void aGreatBuildingRestsBetweenTwoAnswers() {
        Town t = Buildings.flats().box(18, 36, 6, 18, 44, 6, Stuffs.CONCRETE);
        Removals r = box(t, 0, 0, 0, 3, 2, 3);
        for (boolean great : new boolean[]{true, false}) {
            Frame f = Frame.around(t, r.x, r.y, r.z, r.size, 48);
            for (int i = 0; i < r.size; i++) f.remove(r.x[i], r.y[i], r.z[i]);
            long work = great ? 2L * f.n : 1000L * f.n;
            do f.step(.05, work);
            while (f.solving());
            f.loose.clear();
            f.remove(18, 40, 6);
            f.step(.05, work);
            assertEquals(4, f.loose.stream().mapToInt(l -> l.nodes().length).sum(), "of the mast let go at once");
            f.loose.clear();
            int waits = 0;
            for (; waits < 40 && great && !f.solving(); waits++) f.step(.05, work);
            assertEquals(great, waits >= 5, "steps till the next load: " + waits);
            // one that has come to rest does not
            for (int k = 0; k < 4000 && !f.quiet(); k++) f.step(.05, work);
            f.rested();
            f.remove(18, 39, 6);
            f.nsLoad = 0;
            f.step(.05, work);
            assertTrue(f.nsLoad > 0, "a building at rest waits before its load is worked out");
        }
    }

    /** A building that something is taken from all the time gets its answer too. */
    @Tag("manual")
    @Test
    void aBuildingThatLosesBlocksAllTheTimeStillFalls() {
        Town t = Buildings.flats();
        Removals r = box(t, 0, 0, 0, 12, 3, 4), top = box(t, 0, 20, 0, 23, 24, 11);
        Frame f = Frame.around(t, r.x, r.y, r.z, r.size, 48);
        for (int i = 0; i < r.size; i++) f.remove(r.x[i], r.y[i], r.z[i]);
        int fell = 0;
        for (int k = 0; k < 80; k++) {
            f.remove(top.x[top.size - 1 - k], top.y[top.size - 1 - k], top.z[top.size - 1 - k]);
            f.step(.05, 8L * f.n);
            fell += f.loose.stream().mapToInt(l -> l.nodes().length).sum() + f.crushed.size();
            f.loose.clear();
            f.crushed.clear();
        }
        assertTrue(fell > 50, fell + " let go in four seconds");
    }

    /** A scratch: something to wake the building with. */
    private static Removals none(Town t) {
        return box(t, 0, 3, 0, 0, 3, 0);
    }

    @Test
    void aHoleOverADoorHolds() {
        Town t = Buildings.cottage();
        assertTrue(go("cottage, wider door", t, box(t, 4, 0, 0, 6, 2, 0)).fell.size() < 6);
    }

    @Tag("manual")
    @Test
    void aHoleInOneFlatStaysAHole() {
        Town t = Buildings.flats();
        assertTrue(go("flats, one window wall", t, box(t, 13, 16, 0, 17, 18, 0)).fell.size() < 130, "the wall above it at most, not the house");
    }

    /**
     * A blast at the foot of a tower breaks its panes and a few blocks of the floor over it: the storeys together hold the front that ends over the broken glass, and the load
     * goes round the hole. Without what does bear it, it comes down whole.
     */
    @Tag("manual")
    @Test
    void aTowerThatLosesTheGlassOfItsFootStands() {
        Town t = Buildings.lobby(38, Stuffs.CONCRETE);
        Removals glass = new Removals();
        for (int x = 0; x < 27; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 37; z++) if (t.at(x, y, z) == Stuffs.GLASS) glass.add(x, y, z, 0, 0, 0, false, false);
        assertTrue(go("tower, panes of its foot", t, glass).fell.size() < 5);
        for (int x = 12; x < 15; x++) for (int z = 29; z < 32; z++) glass.add(x, 3, z, 0, 0, 0, false, false);
        assertTrue(go("tower, panes and a hole over a charge", t, glass).fell.size() < 60);
        Fall foot = go("tower, its foot", t, box(t, 0, 0, 0, 26, 2, 36));
        assertTrue(foot.fell.size() > 38 * 27 * 37);
        assertTrue(go("tower, half its foot", t, box(t, 0, 0, 0, 26, 2, 18)).fell.size() > 38 * 27 * 37);
    }

    /** A wave from afar breaks the panes of one front and nothing else: a pane over the edge of a floor made it no deeper a beam, so without it the floor reaches as far. */
    @Test
    void aTowerThatLosesTheGlassOfAFrontStands() {
        for (Stuff of : new Stuff[]{Stuffs.CONCRETE, Stuffs.MASONRY, Stuffs.BRICK}) {
            Town t = Buildings.lobby(16, of);
            Removals glass = new Removals();
            for (int y = 16; y < 32; y++) for (int x = 6; x < 20; x++) if (t.at(x, y, 36) == Stuffs.GLASS) glass.add(x, y, 36, 0, 0, 0, false, false);
            assertTrue(glass.size > 100 && go("tower of " + of.name() + ", panes of a front", t, glass).fell.size() < 5);
        }
    }

    /** A post on a carpet: the hall stood by its walls, however wide, and stands without the carpet; without a post that did bear it, it does not. */
    @Test
    void aCarpetHoldsNothingUp() {
        for (Stuff under : new Stuff[]{Stuffs.TRIFLE, Stuffs.MASONRY}) {
            Town t = new Town().box(0, 0, 0, 16, 5, 16, Stuffs.MASONRY).box(1, 0, 1, 15, 4, 15, Stuff.AIR).box(8, 0, 8, 8, 4, 8, Stuffs.MASONRY).set(8, 0, 8, under);
            int fell = go("hall, " + under.name() + " under its post", t, box(t, 7, 0, 7, 9, 0, 9, true)).fell.size();
            assertTrue(under == Stuffs.TRIFLE ? fell < 6 : fell > 50, under.name() + ": " + fell);
        }
    }

    /** A shelf before a window hangs on the long floor it is joined to, not on the glass, and without it takes nobody along; with its far wall the floor comes down as one. */
    @Test
    void aShelfAtAWindowTakesNoFloorAlong() {
        Town t = new Town().box(0, 0, 0, 0, 8, 8, Stuffs.MASONRY).box(1, 4, 0, 16, 4, 8, Stuffs.MASONRY).box(17, 4, 4, 19, 4, 4, Stuffs.MASONRY).box(17, 0, 4, 19, 3, 4, Stuffs.GLASS);
        int shelf = go("shelf on a window", t, box(t, 17, 0, 4, 19, 3, 4)).fell.size();
        assertTrue(shelf < 5, "fell " + shelf);
        t = new Town().box(0, 0, 0, 0, 8, 8, Stuffs.MASONRY).box(1, 4, 0, 16, 4, 8, Stuffs.MASONRY).box(17, 0, 0, 17, 8, 8, Stuffs.MASONRY);
        int floor = go("floor without its far wall", t, box(t, 17, 0, 0, 17, 3, 8)).fell.size();
        assertTrue(floor > 16 * 9, "fell " + floor);
    }

    /** One post out of a tower of nothing but posts and floors costs the bays round it, not the tower. */
    @Tag("manual")
    @Test
    void aLostPostTakesItsBaysAlone() {
        for (Stuff of : new Stuff[]{Stuffs.CONCRETE, Stuffs.MASONRY}) for (int storeys : new int[]{10, 20}) {
            int bay = storeys == 10 ? 6 : 7, end = 5 * bay;
            Town t = new Town();
            for (int s = 0; s < storeys; s++) {
                for (int x = 0; x <= end; x += bay) for (int z = 0; z <= end; z += bay) t.box(x, 4 * s, z, x, 4 * s + 2, z, of);
                t.box(0, 4 * s + 3, 0, end, 4 * s + 3, end, of);
            }
            for (int[] at : new int[][]{{0, 0}, {2, 0}, {2, 2}}) {
                int fell = go("posts of " + of.name() + ", " + storeys + " storeys, without " + at[0] + " " + at[1], t, box(t, at[0] * bay, 0, at[1] * bay, at[0] * bay, 2, at[1] * bay)).fell.size();
                assertTrue(fell < 4 * bay * bay * storeys * 1.2, "fell " + fell);
            }
        }
    }

    /** Glass walls did hold a wide roof, whatever single post stands beside: with all of them gone it comes down. */
    @Test
    void aWideRoofOnGlassGoesWithItsGlass() {
        for (Stuff of : new Stuff[]{Stuffs.BRICK, Stuffs.BOARDS}) {
            Town t = new Town().box(0, 0, 0, 30, 4, 30, Stuffs.GLASS).box(1, 0, 1, 29, 4, 29, Stuff.AIR).box(0, 5, 0, 30, 5, 30, of).box(0, 0, 0, 0, 4, 0, of);
            Removals glass = new Removals();
            for (int x = 0; x < 31; x++) for (int y = 0; y < 5; y++) for (int z = 0; z < 31; z++) if (t.at(x, y, z) == Stuffs.GLASS) glass.add(x, y, z, 0, 0, 0, false, false);
            assertTrue(go("roof of " + of.name() + " on glass and a post", t, glass).fell.size() > 900);
        }
    }

    /** A damaged house at rest is looked at again, as when a second blast comes or a fall beside it ends: nothing was taken, nothing falls. */
    @Tag("manual")
    @Test
    void aHouseAtRestStaysAtRestWhenAskedAgain() {
        Town t = Buildings.lobby(16, Stuffs.MASONRY);
        java.util.Random r = new java.util.Random(7);
        for (int k = 0; k < 10; k++) {
            int cx = r.nextInt(27), cz = r.nextInt(37), cy = r.nextInt(k % 2 == 0 ? 5 : 63);
            double wide = 2 + r.nextInt(5);
            Removals hole = new Removals();
            for (int x = 0; x < 27; x++) for (int y = 0; y < 64; y++) for (int z = 0; z < 37; z++)
                if (Math.hypot(Math.hypot(x - cx, y - cy), z - cz) < wide && t.at(x, y, z).solid() && r.nextInt(5) > 0) hole.add(x, y, z, 0, 0, 0, false, false);
            Frame f = Frame.around(t, hole.x, hole.y, hole.z, hole.size, 48);
            for (int i = 0; i < hole.size; i++) f.remove(hole.x[i], hole.y[i], hole.z[i]);
            Set<Long> gone = new HashSet<>();
            for (int i = 0; i < hole.size; i++) gone.add(Town.key(hole.x[i], hole.y[i], hole.z[i]));
            rest(f, gone);
            int[] x = new int[f.n], y = new int[f.n], z = new int[f.n];
            int s = 0;
            for (int i = 0; i < f.n; i++) if (f.touched(i)) {
                x[s] = f.x[i];
                y[s] = f.y[i];
                z[s++] = f.z[i];
            }
            Set<Long> before = Set.copyOf(gone);
            Frame again = Frame.around((px, py, pz) -> before.contains(Town.key(px, py, pz)) ? Stuff.AIR : t.at(px, py, pz), x, y, z, s, 48);
            again.inherit(f);
            again.stood();
            rest(again, gone);
            assertEquals(before.size(), gone.size(), "fell of itself, hole " + k);
        }
    }

    /** Between two looks something else took the walls under one end: that is no load worked out twice, the end comes down. */
    @Test
    void whatWasTakenBetweenTwoLooksIsNotForgiven() {
        Town t = Buildings.flats();
        Frame f = Frame.around(t, new int[]{20}, new int[]{3}, new int[]{4}, 1, 48);
        f.remove(20, 3, 4);
        Set<Long> gone = new HashSet<>(Set.of(Town.key(20, 3, 4)));
        rest(f, gone);
        for (int x = 0; x <= 12; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 5; z++) if (t.at(x, y, z).solid()) gone.add(Town.key(x, y, z));
        Set<Long> before = Set.copyOf(gone);
        Frame again = Frame.around((x, y, z) -> before.contains(Town.key(x, y, z)) ? Stuff.AIR : t.at(x, y, z), f.x, f.y, f.z, f.n, 48);
        again.inherit(f);
        again.stood();
        rest(again, gone);
        assertTrue(gone.size() - before.size() > 500, "fell " + (gone.size() - before.size()));
    }

    /** Steps the frame until it is still. */
    private static void rest(Frame f, Set<Long> gone) {
        for (int k = 0; k < 4000 && !f.quiet(); k++) {
            f.step(.05);
            for (int i : f.crushed) gone.add(Town.key(f.x[i], f.y[i], f.z[i]));
            for (Frame.Loose l : f.loose) for (int i : l.nodes()) gone.add(Town.key(f.x[i], f.y[i], f.z[i]));
            f.crushed.clear();
            f.loose.clear();
        }
        assertTrue(f.quiet(), "still at last");
    }

    @Tag("manual")
    @Test
    void aWiderHoleTakesMore() {
        Town t = Buildings.flats();
        int before = 0;
        for (int w = 1; w <= 9; w += 4) {
            int fell = go("flats, first floor walls gone to the middle one, " + w, t, box(t, 13, 0, 0, 12 + w, 2, 6)).fell.size();
            assertTrue(fell >= before);
            before = fell;
        }
        assertTrue(before > 100);
    }

    @Tag("manual")
    @Test
    void theLostCornerOfABlockComesDown() {
        Town t = Buildings.flats();
        Fall f = go("flats, end of two lower storeys", t, box(t, 0, 0, 0, 11, 7, 11));
        assertTrue(f.fell.size() > 700);
        int other = 0;
        for (int[] b : f.fell) if (b[0] > 30) other++;
        assertEquals(0, other, "the far end was not touched");
    }

    @Test
    void theTowerFallsOver() {
        Town t = Buildings.tower();
        Fall f = go("tower, foot cut on one side", t, box(t, 0, 1, 0, 6, 5, 3));
        assertTrue(f.fell.size() > 700);
        int far = 0;
        for (int[] l : f.lies) if (l[2] < -8) far++;
        assertTrue(far > 50, "lies toward the cut side: " + far);
    }

    /** Neither land that is not in memory nor a claim stops the count: the tower comes down over the edge of what is seen, and over the top. */
    @Test
    void aFallOverTheEdgeOfSightEnds() {
        Town t = Buildings.tower();
        Cells seen = (x, y, z) -> z < -4 || y > 60 ? Stuff.UNKNOWN : t.at(x, y, z);
        Fall f = org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(20), () -> Fall.after(seen, box(t, 0, 1, 0, 6, 5, 3), 48));
        assertTrue(f.fell.size() > 300 && !f.lies.isEmpty());
        for (int[] l : f.lies) assertTrue(l[2] >= -4 && l[1] <= 60, "lies where nobody sees");
    }

    @Test
    void aBridgeLosesTheSpansOfItsPier() {
        Town t = Buildings.bridge();
        Fall f = go("bridge, one pier", t, box(t, 35, 0, 1, 36, 10, 5));
        for (int[] b : f.fell) assertTrue(b[0] >= 18 && b[0] <= 53, "only the spans of the lost pier fall, not x " + b[0]);
    }

    @Test
    void whatFloatedFloats() {
        Town t = new Town().box(0, 20, 0, 8, 20, 8, Stuffs.MASONRY).box(0, 21, 0, 0, 24, 8, Stuffs.MASONRY);
        assertTrue(go("floating island", t, box(t, 7, 20, 7, 8, 20, 8)).fell.size() < 5);
    }

    @Test
    void aCutEdgeHolds() {
        // it goes on to piers of its own; on the one pier alone it would fall to its last block (JoinedTest)
        Town t = new Town().box(-200, 12, 0, 200, 12, 3, Stuffs.CONCRETE).box(0, 0, 0, 1, 11, 3, Stuffs.MASONRY).box(-199, 0, 0, -198, 11, 3, Stuffs.MASONRY).box(198, 0, 0, 199, 11, 3, Stuffs.MASONRY);
        Fall f = go("long deck, looked at in part", t, box(t, 0, 5, 0, 1, 6, 3));
        for (int[] b : f.fell) assertTrue(Math.abs(b[0]) <= 48);
    }

    @Test
    void groundIsGroundAndAStoneWallIsAWall() {
        Town t = new Town().box(0, 0, 0, 10, 6, 0, Stuffs.ROCK);
        t.ground = Stuffs.ROCK;
        Frame.Ground g = new Frame.Ground(t);
        assertTrue(g.is(5, -1, 5) && g.is(5, 0, 0) && !g.is(5, 3, 0));
        assertTrue(go("wall of plain stone, undercut", t, box(t, 0, 0, 0, 10, 1, 0)).fell.size() > 40);
    }

    @Tag("manual")
    @Test
    void sameEventSameEnd() {
        Town t = Buildings.flats();
        Removals r = box(t, 0, 0, 0, 5, 7, 11);
        Fall one = Fall.after(t, r, 48), two = Fall.after(t, r, 48);
        assertEquals(one.fell.size(), two.fell.size());
        for (int i = 0; i < one.lies.size(); i++) org.junit.jupiter.api.Assertions.assertArrayEquals(one.lies.get(i), two.lies.get(i));
    }

    @Test
    void scorchedPillarsGiveWay() {
        Town t = new Town().box(0, 6, 0, 8, 6, 8, Stuffs.BOARDS);
        for (int x : new int[]{0, 8}) for (int z : new int[]{0, 8}) t.box(x, 0, z, x, 5, z, Stuffs.LOG);
        for (double left : new double[]{.9, .7, .5, .3, .1}) {
            Frame f = Frame.around(t, new int[]{0}, new int[]{6}, new int[]{0}, 1, 48);
            for (int x : new int[]{0, 8}) for (int z : new int[]{0, 8}) for (int y = 0; y < 6; y++) f.weaken(x, y, z, left);
            int fell = Fall.finish(t, f).fell.size();
            System.out.printf("four posts at %.1f of their strength: %d fall%n", left, fell);
            if (left > .8) assertEquals(0, fell);
            if (left < .2) assertTrue(fell > 40);
        }
    }

    @Test
    void hillsAndWoodsStayWhenACraterIsDug() {
        Town t = Buildings.hills();
        for (int[] at : new int[][]{{0, 0}, {14, 9}, {-20, 15}, {25, -25}, {8, -30}}) {
            int top = Buildings.height(at[0], at[1]) + 1;
            Removals r = Opening.contact(t, at[0] + .5, top, at[1] + .5, 0, -1, 0, 0, 450, 1, new Removals());
            Fall f = go("hills, 450 kg at " + at[0] + " " + at[1], t, r);
            int soil = 0;
            for (int[] b : f.fell) if (t.at(b[0], b[1], b[2]).natural()) soil++;
            assertTrue(soil < 40, "ground that fell in: " + soil);
            for (int[] b : f.fell) if (t.at(b[0], b[1], b[2]) == Stuffs.LOG) assertTrue(Math.hypot(b[0] - at[0], b[2] - at[1]) < 10, "only trees by the hole");
        }
    }

    @Test
    void aFelledTreeFallsAlone() {
        Town t = Buildings.hills();
        int x = 0, z = 0, y = 0;
        search:
        for (x = 14; x < 30; x++) for (z = -8; z < 8; z++) if (t.at(x, y = Buildings.height(x, z) + 1, z) == Stuffs.LOG) break search;
        Fall f = go("one trunk cut", t, box(t, x, y, z, x, y + 1, z));
        assertTrue(f.fell.size() > 20 && f.fell.size() < 90, "one tree");
    }

    @Test
    void aHouseOnASlopeLosesItsWallAndNotTheHill() {
        Town t = new Town();
        for (int x = -20; x < 30; x++) for (int z = -20; z < 30; z++) t.box(x, 0, z, x, Math.max(0, 6 + x / 3), z, Stuffs.SOIL);
        t.box(0, 6, 0, 9, 13, 8, Stuff.AIR);
        for (int x = 0; x < 10; x++) for (int z = 0; z < 9; z++) if (x == 0 || z == 0 || x == 9 || z == 8) t.box(x, Math.min(6, 7 + x / 3), z, x, 11, z, Stuffs.BRICK);
        t.box(0, 12, 0, 9, 12, 8, Stuffs.CONCRETE);
        Fall f = go("house in a slope, two walls", t, box(t, 0, 6, 0, 9, 10, 0));
        for (int[] b : f.fell) assertTrue(!t.at(b[0], b[1], b[2]).natural() || b[1] > 5, "hill fell");
    }

    /** A brick house whose walls are gone but for {@code foot} blocks from each corner, its roof with a hole of {@code hole} blocks. */
    private static int roofLeft(Stuff top, int wide, int foot, int hole) {
        int e = wide - 1, from = (wide - hole) / 2;
        Town t = new Town().box(0, 0, 0, e, 4, e, Stuffs.BRICK).box(1, 0, 1, e - 1, 4, e - 1, Stuff.AIR).box(0, 5, 0, e, 5, e, top);
        Removals r = box(t, from, 5, from, from + hole - 1, 5, from + hole - 1);
        for (int x = 0; x < wide; x++) for (int z = 0; z < wide; z++) for (int y = 0; y < 5; y++)
            if (t.at(x, y, z).solid() && (Math.min(x, e - x) >= foot || Math.min(z, e - z) >= foot)) r.add(x, y, z, 0, 0, 0, false, false);
        return go(top.name() + " roof " + wide + ", corners " + foot + ", hole " + hole, t, r).fell.size();
    }

    @Test
    void aWideRoofDoesNotStandOnFourPosts() {
        for (Stuff top : new Stuff[]{Stuffs.BOARDS, Stuffs.CONCRETE, Stuffs.MASONRY}) {
            for (int hole : new int[]{0, 3, 5}) assertTrue(roofLeft(top, 9, 1, hole) >= 81 - 4 - hole * hole, "9 wide, hole " + hole);
            assertEquals(0, roofLeft(top, 5, 1, 0), "a shed's roof is held by four posts");
            assertEquals(0, roofLeft(top, 7, 2, 0), "corners of a wall hold a small roof");
        }
    }

    /** Two storeys of brick, 14 x 10, floors of boards, a flat roof of boards over a rim of wall: how much falls when only {@code foot} blocks of wall to each side of the corners are left under {@code from}. */
    private static int storeysLose(int foot, int from, Stuff on) {
        Town t = new Town().box(0, 0, 0, 13, 8, 9, Stuffs.BRICK).box(1, 1, 1, 12, 3, 8, Stuff.AIR).box(1, 4, 1, 12, 4, 8, Stuffs.BOARDS).box(1, 5, 1, 12, 8, 8, Stuff.AIR).box(-1, 9, -1, 14, 9, 10, Stuffs.BOARDS).box(-1, 10, -1, 14, 10, 10, on);
        Removals r = new Removals();
        for (int x = 0; x < 14; x++) for (int z = 0; z < 10; z++) for (int y = 1; y < from; y++)
            if (t.at(x, y, z).solid() && (Math.min(x, 13 - x) >= foot || Math.min(z, 9 - z) >= foot)) r.add(x, y, z, 0, 0, 0, false, false);
        return go("two storeys, corners " + foot + ", walls gone under " + from + ", on it " + on.name(), t, r).fell.size();
    }

    /** Light boards are little load for a post, but they do not reach from one corner of a house to the next. */
    @Tag("manual")
    @Test
    void aRoofComesDownWithTheWallsOfItsHouse() {
        for (int from = 6; from <= 9; from++) {
            assertTrue(storeysLose(1, from, Stuff.AIR) > 200, "nothing but posts");
            assertTrue(storeysLose(2, from, Stuff.AIR) > 100, "two blocks of wall at each corner");
            if (from > 6) assertTrue(storeysLose(3, from, Stuff.AIR) > 100, "three");
        }
        // what lies on a roof does not carry it
        for (Stuff on : new Stuff[]{Stuffs.TRIFLE, Stuffs.PLANT, Stuffs.LEAVES, Stuffs.FENCE}) assertTrue(storeysLose(2, 9, on) > 100, on.name());
    }

    /** A hothouse with a broken pane is a hothouse. */
    @Tag("manual")
    @Test
    void aGlassDomeLosesItsPaneAlone() {
        Town t = new Town();
        for (int x = -9; x <= 9; x++) for (int y = 0; y <= 9; y++) for (int z = -9; z <= 9; z++) if (Math.abs(Math.sqrt(x * x + y * y + z * z) - 8) < .6) t.set(x, y, z, Stuffs.GLASS);
        for (int x = -9; x <= 9; x++) for (int y = 0; y <= 9; y++) for (int z = -9; z <= 9; z++) if (t.at(x, y, z) == Stuffs.GLASS) {
            Frame f = Frame.around(t, new int[]{x}, new int[]{y}, new int[]{z}, 1, 48);
            f.remove(x, y, z);
            assertTrue(Fall.finish(t, f).fell.size() < 5, "without " + x + " " + y + " " + z);
        }
    }

    /** What a cruise missile on the ground floor left of that roof in the game: a rim of one block, twelve long between two posts, six out from a third. */
    @Test
    void aRimOfARoofDoesNotStandOnItsPosts() {
        Town t = new Town().box(0, 0, 0, 13, 8, 9, Stuffs.BRICK).box(1, 1, 1, 12, 8, 8, Stuff.AIR).box(-1, 9, -1, 14, 9, 10, Stuffs.BOARDS);
        Removals r = new Removals();
        for (int x = -1; x <= 14; x++) for (int z = -1; z <= 10; z++) {
            boolean rim = z == -1 && (x == 0 || x == 1) || z == 0 && x <= 6 || z > 0 && z < 9 && x == 0 || z == 9 && x >= 0 || z == 10 && x >= 11 && x <= 13;
            boolean post = x == 0 && (z == 0 || z == 9) || x == 13 && z == 9;
            if (!rim) r.add(x, 9, z, 0, 0, 0, false, false);
            if (!post) for (int y = 1; y < 9; y++) if (t.at(x, y, z).solid()) r.add(x, y, z, 0, 0, 0, false, false);
        }
        assertTrue(go("rim of a roof on three posts", t, r).fell.size() > 25);
    }

    /** Players build what no engineer would: a house beside its own foot, on a stalk. It stood, so a block mined off it does not fell it; half its foot does. */
    @Test
    void whatStoodAskewStands() {
        Town t = new Town().box(0, 0, 0, 2, 5, 2, Stuffs.LOG).box(0, 6, 0, 13, 6, 6, Stuffs.BOARDS).box(1, 7, 0, 13, 12, 0, Stuffs.BOARDS).box(1, 7, 6, 13, 12, 6, Stuffs.BOARDS);
        for (int[] b : new int[][]{{0, 3, 0}, {2, 1, 2}, {5, 9, 0}, {13, 6, 3}})
            assertTrue(go("house beside its foot, one block", t, box(t, b[0], b[1], b[2], b[0], b[1], b[2])).fell.size() < 5);
        assertTrue(go("house beside its foot, the foot", t, box(t, 1, 1, 0, 2, 3, 2)).fell.size() > 150);
        Town pole = new Town().box(0, 0, 0, 0, 19, 0, Stuffs.LOG);
        assertTrue(go("pole, its top", pole, box(pole, 0, 19, 0, 0, 19, 0)).fell.isEmpty());
    }

    /** A slab of plain stone on a stalk is a roof and not the ground. */
    @Test
    void aStoneRoofIsNotTheGround() {
        Town t = new Town().box(3, 0, 3, 4, 6, 4, Stuffs.LOG).box(0, 7, 0, 7, 9, 7, Stuffs.ROCK);
        assertTrue(go("stone roof on a stalk", t, box(t, 3, 2, 3, 4, 3, 4)).fell.size() > 150);
    }

    /** Stone in a wall is no land for the pillar of stone beside it: neither over cobbles nor over an opening. The roof of a cave is, and so is a pillar down to the soil. */
    @Test
    void stoneBesideAPillarOfStoneIsNoGround() {
        // a plinth of masonry three thick, a pillar of rock through it down to the soil, rock on top all along
        Town t = new Town().box(0, 0, 0, 12, 9, 2, Stuffs.MASONRY).box(5, 0, 0, 7, 9, 2, Stuffs.ROCK).box(1, 10, 0, 11, 12, 2, Stuffs.ROCK).box(9, 6, 0, 10, 9, 2, Stuff.AIR);
        Frame.Ground g = new Frame.Ground(t);
        assertTrue(g.is(6, 11, 1), "over the pillar");
        for (int x : new int[]{2, 3, 9, 10}) for (int y = 11; y <= 12; y++) assertFalse(g.is(x, y, 1), "beside it at " + x + " " + y);
        // however high such a wall is
        Town wall = new Town().box(0, 0, 0, 16, 2, 2, Stuffs.MASONRY).box(0, 0, 0, 0, 2, 2, Stuffs.ROCK).box(0, 3, 0, 16, 20, 2, Stuffs.ROCK);
        assertFalse(new Frame.Ground(wall).is(12, 6, 1), "a high wall beside a pillar");
        Town cave = new Town().box(-20, -9, -20, 20, -4, 20, Stuff.AIR);
        Frame.Ground land = new Frame.Ground(cave);
        assertTrue(land.is(0, -1, 0) && land.is(0, -2, 0), "the roof of a cave");
    }

    /** Leaves laid corner to corner go with their trunk. */
    @Test
    void leavesOverEdgesFollowTheTrunk() {
        Town t = new Town().box(0, 0, 0, 0, 8, 0, Stuffs.LOG);
        for (int k = 1; k <= 4; k++) t.box(k, 8 + k, 0, k, 8 + k, 0, Stuffs.LEAVES).box(-k, 8 + k, 0, -k, 8 + k, 0, Stuffs.LEAVES);
        assertEquals(5 + 8, go("tree of corners", t, box(t, 0, 2, 0, 0, 3, 0)).fell.size(), "the trunk above the cut and all its leaves");
    }

    /** Skyblock: an island is its own ground, however thin and wide, and a big floor in the air does not come down for one block. */
    @Tag("manual")
    @Test
    void thinIslandsStay() {
        for (Stuff of : new Stuff[]{Stuffs.SOIL, Stuffs.ROCK, Stuffs.MASONRY}) for (int wide : new int[]{17, 31}) {
            Town t = new Town().box(0, 40, 0, wide - 1, 42, wide - 1, of);
            t.ground = Stuff.AIR;
            for (int k = 0; k < 6; k++) {
                int x = k * 5 % wide, z = k * 7 % wide;
                assertTrue(go(of.name() + " island " + wide, t, box(t, x, 42, z, x, 42, z)).fell.size() < 5);
            }
        }
        Town home = new Town().box(0, 40, 0, 8, 42, 8, Stuffs.SOIL).box(2, 43, 2, 6, 46, 6, Stuffs.BOARDS).box(3, 43, 3, 5, 45, 5, Stuff.AIR);
        home.ground = Stuff.AIR;
        for (int[] b : go("house on an island, a crater beside it", home, box(home, 0, 41, 0, 1, 42, 1)).fell) assertTrue(!home.at(b[0], b[1], b[2]).natural(), "the island falls");
        Town stone = new Town().box(0, 40, 0, 14, 42, 14, Stuffs.SOIL).box(6, 43, 6, 7, 48, 7, Stuffs.LOG).box(3, 49, 3, 10, 50, 10, Stuffs.ROCK);
        stone.ground = Stuff.AIR;
        assertTrue(go("stone roof on an island", stone, box(stone, 6, 44, 6, 7, 45, 7)).fell.size() > 120);
    }

    /** The crust over a cave or a cellar goes on into deep ground: a house over it loses what it would lose elsewhere. */
    @Tag("manual")
    @Test
    void groundOverACaveIsGround() {
        int plain = go("flats, end", Buildings.flats(), box(Buildings.flats(), 0, 0, 0, 11, 7, 11)).fell.size();
        for (int[] cave : new int[][]{{14, 20, 4}, {12, 21, 3}, {10, 25, 2}, {25, 32, 3}}) {
            Town t = Buildings.flats().box(cave[0], -cave[2] - 6, -4, cave[1], -cave[2] - 1, 16, Stuff.AIR);
            Fall f = go("flats over a cave " + cave[2] + " deep", t, box(t, 0, 0, 0, 11, 7, 11));
            int soil = 0;
            for (int[] b : f.fell) if (b[1] < 0) soil++;
            assertTrue(soil == 0 && Math.abs(f.fell.size() - plain) < 50, "ground fell: " + soil);
        }
    }

    /** Land full of caves is still ground, not a building of a hundred thousand blocks to be reckoned through. */
    @Test
    void cavesAreNotReckonedThrough() {
        Town t = new Town();
        for (int x = -48; x < 72; x += 12) for (int z = -48; z < 60; z += 12) for (int y = -40; y < -4; y += 9) t.box(x, y, z, x + 7, y + 4, z + 7, Stuff.AIR);
        t.box(0, 0, 0, 8, 5, 8, Stuffs.BRICK).box(1, 0, 1, 7, 4, 7, Stuff.AIR);
        for (int y : new int[]{0, -4}) {
            Removals r = box(t, 0, y, 0, 1, y, 1);
            Frame f = Frame.around(t, r.x, r.y, r.z, r.size, 48);
            go("house over caves, " + y, t, r);
            assertTrue(f.n < 3000, "looks at " + f.n);
        }
    }

    /** What stands on ground that sinks over a deep charge goes down with it, and the ground beside stays. */
    @Test
    void aHouseSinksWithItsGround() {
        Town t = new Town().house(-2, -2, 5, 5, 4, Stuffs.BRICK, Stuffs.CONCRETE);
        Removals r = Opening.contact(t, 8.5, 0, .5, 0, -1, 0, 14, 2400, 1, new Removals());
        assertTrue(r.torn > 200);
        assertEquals(0, go("house beside the hollow", t, r).fell.stream().filter(b -> b[1] >= 0).count());
        r = Opening.contact(t.set(0, 0, 0, Stuffs.BRICK), .5, 1, .5, 0, -1, 0, 15, 2400, 1, new Removals());
        Fall f = go("house over the hollow", t, r);
        int house = 0, soil = 0;
        for (int[] b : f.fell) if (b[1] >= 0) house++;
        else soil++;
        assertTrue(house > 60 && soil >= r.torn * .95, house + " of the house, " + soil + " of the ground, torn " + r.torn);
    }

    /** A deck between piers, cut across the middle of a span: each half was held from both ends and is held by one now. Past its reach it comes down; a short one stays, and so does one that was built to reach out so. */
    @Test
    void halfOfASpanDoesNotReachOutAsTheSpanDid() {
        for (Stuff of : new Stuff[]{Stuffs.CONCRETE, Stuffs.MASONRY}) for (int span : new int[]{8, 30}) {
            Town t = new Town().box(0, 14, 0, 3 * span, 14, 4, of).box(0, 13, 0, 3 * span, 15, 0, of).box(0, 13, 4, 3 * span, 15, 4, of);
            for (int x = 0; x <= 3 * span; x += span) t.box(x, 0, 0, x, 13, 4, of);
            int mid = span + span / 2, half = 0;
            for (int[] b : go("deck of " + of.name() + ", span " + span + " cut in the middle", t, box(t, mid, 13, 0, mid + 1, 15, 4)).fell) if (b[0] > span && b[0] < mid) half++;
            int all = (span / 2 - 1) * 9;
            assertTrue(span == 8 ? half == 0 : half > all * .9, of.name() + ", span " + span + ": " + half + " of " + all);
        }
        // on piers narrower than the deck its edges go on past them: the next span is no hold for the half of this one
        Town narrow = new Town().box(0, 14, 0, 90, 14, 6, Stuffs.CONCRETE).box(0, 13, 0, 90, 15, 0, Stuffs.CONCRETE).box(0, 13, 6, 90, 15, 6, Stuffs.CONCRETE);
        for (int x = 0; x <= 90; x += 30) narrow.box(x, 0, 1, x, 13, 5, Stuffs.CONCRETE);
        assertTrue(go("deck on narrow piers, cut in the middle", narrow, box(narrow, 45, 13, 0, 46, 15, 6)).fell.size() > 250);
        Town built = new Town().box(0, 0, 0, 3, 13, 4, Stuffs.CONCRETE).box(-14, 14, 0, 17, 14, 4, Stuffs.CONCRETE);
        assertTrue(go("deck built to reach out, one block of it", built, box(built, 17, 14, 0, 17, 14, 0)).fell.isEmpty());
    }

    /** A building looked at again while a blow on it waits for its answer: the blow is not lost, and the block it struck feels the next. */
    @Test
    void aBlowIsFeltAcrossASecondLook() {
        Town t = new Town().house(0, 0, 9, 9, 4, Stuffs.BRICK, Stuffs.BOARDS);
        for (int blow : new int[]{3, 150}) {
            int[] x = {0}, y = {3}, z = {0};
            Frame old = Frame.around(t, x, y, z, 1, 48);
            old.press(old.at(4, 4, 4), blow);
            old.step(.05, 1);
            Frame f = Frame.around(t, x, y, z, 1, 48);
            f.suffered(old);
            int i = f.at(4, 4, 4);
            for (int k = 0; k < 200; k++) {
                if (blow == 3) f.press(i, 150);
                f.step(.05);
            }
            assertTrue(!f.stands(i), "a floor struck by " + blow + " and more stands as if nothing had struck it");
        }
    }

    /** A platform on posts far apart, wider than a look, loses the block that is mined and no more: its other half is no span that has lost an end. */
    @Test
    void oneMinedBlockFellsNoWideDeck() {
        for (int thick : new int[]{3, 4}) {
            Town t = new Town().box(-120, 20, -120, 120, 21, 120, Stuffs.CONCRETE);
            int from = -thick / 2;
            for (int x = -120; x <= 120; x += 60) for (int z = -120; z <= 120; z += 60) t.box(x + from, 0, z + from, x + from + thick - 1, 19, z + from + thick - 1, Stuffs.CONCRETE);
            Cells seen = (x, y, z) -> Math.abs(x) > 96 || Math.abs(z) > 96 ? Stuff.UNKNOWN : t.at(x, y, z);
            for (int[] at : new int[][]{{-6, 20, -6}, {-1, 14, -1}, {8, 20, 2}}) {
                int fell = Fall.after(seen, box(t, at[0], at[1], at[2], at[0], at[1], at[2]), 48).fell.size();
                assertTrue(fell < 100, "posts of " + thick + ", mined at " + at[0] + " " + at[1] + ": " + fell);
            }
        }
    }

    /** A plank walk between two platforms, a footbridge between two towers: each stood by itself, and whoever cuts the way between them takes no more than that. */
    @Test
    void whatIsJoinedByAFootbridgeStandsWithoutIt() {
        Town decks = new Town().box(-8, 12, -8, 8, 12, 8, Stuffs.CONCRETE).box(-1, 0, -1, 1, 11, 1, Stuffs.CONCRETE).box(13, 12, -8, 29, 12, 8, Stuffs.CONCRETE).box(20, 0, -1, 22, 11, 1, Stuffs.CONCRETE).box(9, 12, 0, 12, 12, 0, Stuffs.BOARDS);
        assertTrue(go("two platforms, one plank between them", decks, box(decks, 10, 12, 0, 10, 12, 0)).fell.size() < 5);
        Town tower = Buildings.core(23, 23, 10, 7, 40, 0, false), towers = new Town();
        for (int x = 0; x < 23; x++) for (int y = 0; y < 40; y++) for (int z = 0; z < 23; z++) for (int k = 0; k < 2; k++) if (tower.at(x, y, z).form() != Stuff.Form.VOID) towers.set(x + 29 * k, y, z, tower.at(x, y, z));
        towers.box(23, 19, 10, 28, 19, 12, Stuffs.CONCRETE);
        assertTrue(go("two towers, the footbridge between them", towers, box(towers, 25, 19, 10, 25, 19, 12)).fell.size() < 25);
    }

    /** On piers narrower than the deck both halves of a cut span go: which of two equally short ways is found first must not tell them apart. */
    @Test
    void bothHalvesOfASpanAreAlike() {
        for (int[] is : new int[][]{{3, 1}, {7, 1}, {7, 3}, {9, 3}, {9, 5}}) {
            int wide = is[0], pier = is[1], span = 24, mid = span + span / 2, half = (span / 2 - 1) * wide, left = 0, right = 0;
            Town t = new Town().box(0, 14, 0, 3 * span, 14, wide - 1, Stuffs.CONCRETE);
            for (int x = 0; x <= 3 * span; x += span) t.box(x, 0, (wide - pier) / 2, x, 13, (wide + pier) / 2 - 1, Stuffs.CONCRETE);
            for (int[] b : go("deck " + wide + " on piers of " + pier, t, box(t, mid, 14, 0, mid, 14, wide - 1)).fell) {
                if (b[0] < mid) left++;
                else right++;
            }
            assertTrue(left >= half * .9 && right >= half * .9, "deck " + wide + " on piers of " + pier + ": " + left + " and " + right + " of " + half);
        }
    }

    /**
     * A deck of planks between two beams, over a solid arch from pier to pier, its middle blown out: planks lean on the beams beside them, so by the shortest ways the beams alone led from pier to pier, the
     * bridge was no span, and strips of twice what concrete reaches stayed at the piers. Half a reach is left of it, no more.
     */
    @Test
    void aBridgeOfPlanksAndBeamsLeavesNoStrip() {
        Town t = new Town().box(0, 0, 0, 2, 19, 4, Stuffs.MASONRY).box(69, 0, 0, 71, 19, 4, Stuffs.MASONRY).box(-14, 0, 0, -12, 20, 4, Stuffs.MASONRY).box(83, 0, 0, 85, 20, 4, Stuffs.MASONRY);
        t.box(-12, 20, 0, 83, 20, 4, Stuffs.BOARDS).box(-12, 20, 0, 83, 20, 0, Stuffs.CONCRETE).box(-12, 20, 4, 83, 20, 4, Stuffs.CONCRETE);
        for (int x = 3; x < 69; x++) {
            double q = (x - 35.5) / 33.5;
            int y = (int) Math.round(8 + 9 * (1 - q * q));
            t.box(x, y - 1, 0, x, y, 4, Stuffs.MASONRY);
            if ((x - 3) % 4 == 0) t.box(x, y + 1, 2, x, 19, 2, Stuffs.MASONRY);
        }
        // the arch is gone but for its ends, and of the deck the middle: twelve blocks are left at each pier
        Removals gone = new Removals();
        for (int x = 3; x < 69; x++) for (int z = 0; z < 5; z++) for (int y = 0; y < 21; y++) if (t.at(x, y, z).solid() && (y < 20 || x >= 15 && x < 57)) gone.add(x, y, z, 0, 0, 0, false, false);
        Set<Long> fell = new HashSet<>();
        for (int[] b : go("bridge of planks and beams", t, gone).fell) fell.add(Town.key(b[0], b[1], b[2]));
        int out = 0;
        for (int x = 3; x < 69; x++) for (int z = 0; z < 5; z++) if ((x < 15 || x >= 57) && !fell.contains(Town.key(x, 20, z))) out = Math.max(out, x < 36 ? x - 2 : 69 - x);
        assertTrue(out <= 3, "the deck sticks out " + out);
    }

    /** A canopy on a wall and one post, balconies over a column: within its reach from the wall it stands without the post, it was no half of a span. */
    @Test
    void aCanopyThatLosesItsPostStands() {
        for (int deep : new int[]{4, 5, 6}) for (int storeys : new int[]{1, 3}) {
            Town t = new Town().box(-4, 0, 0, 0, 4 * storeys + 2, 6, Stuffs.CONCRETE);
            for (int s = 0; s < storeys; s++) t.box(1, 4 * s + 3, 0, deep, 4 * s + 3, 6, Stuffs.CONCRETE).box(deep, 4 * s, 3, deep, 4 * s + 2, 3, Stuffs.CONCRETE);
            assertTrue(go("canopy " + deep + " deep, storeys " + storeys, t, box(t, deep, 1, 3, deep, 1, 3)).fell.size() < 4);
        }
    }

    /** How far a deck of columns between x0 and x1 sticks out past x0 after a fall. */
    private static int out(Town t, Removals gone, Fall f, int x0, int x1, int wide) {
        Set<Long> went = new HashSet<>();
        for (int i = 0; i < gone.size; i++) went.add(Town.key(gone.x[i], gone.y[i], gone.z[i]));
        for (int[] b : f.fell) went.add(Town.key(b[0], b[1], b[2]));
        int out = 0;
        for (int x = x0 + 1; x <= x1; x++) for (int y = 14; y <= 15; y++) for (int z = 0; z < wide; z++) if (t.at(x, y, z).solid() && !went.contains(Town.key(x, y, z))) out = x - x0;
        return out;
    }

    /**
     * A wide deck over a pier, the span beyond it gone but for a strip four rows wide and five long: the rest of a span is no cantilever, it bears half a reach (3 blocks in one course of concrete, 2 in two of
     * masonry, 4 in two of concrete). Five blocks of the same deck that were built to stick out stand.
     */
    @Test
    void theRestOfASpanIsNoCantilever() {
        for (Stuff of : new Stuff[]{Stuffs.CONCRETE, Stuffs.MASONRY}) for (int thick : new int[]{1, 2}) {
            Town t = new Town().box(0, 15 - thick + 1, 0, 96, 15, 8, of);
            for (int x = 0; x <= 96; x += 32) t.box(x, 0, 0, x, 15 - thick, 8, Stuffs.MASONRY);
            Removals r = box(t, 33, 14, 0, 63, 15, 8);
            Removals cut = new Removals();
            for (int i = 0; i < r.size; i++) if (r.x[i] > 37 || r.z[i] < 3 || r.z[i] > 6) cut.add(r.x[i], r.y[i], r.z[i], 0, 0, 0, false, false);
            int out = out(t, cut, go("strip of " + of.name() + ", courses " + thick, t, cut), 32, 63, 9);
            double half = Frame.course(of) * Math.sqrt(thick) / 2;
            assertTrue(out <= half, of.name() + ", courses " + thick + ": sticks out " + out + ", half a reach is " + half);
        }
        Town built = new Town().box(-32, 15, 0, 5, 15, 8, Stuffs.CONCRETE).box(0, 0, 0, 0, 14, 8, Stuffs.MASONRY).box(-32, 0, 0, -32, 14, 8, Stuffs.MASONRY);
        assertTrue(go("deck built to reach out five", built, box(built, 5, 15, 0, 5, 15, 2)).fell.isEmpty());
    }

    /**
     * A deck wider than its piers, a span of it cut: its edges go on past the pier to the next span, which is no hold for the half that is left. On a pier askew to the deck all the shortest ways end at one
     * corner, and the deck is as much a span as over a straight one. Only the cut span goes.
     */
    @Test
    void aCutSpanDoesNotHangOnTheNextOne() {
        for (int[] is : new int[][]{{0, 9, 5}, {0, 13, 7}, {20, 9, 9}, {10, 13, 7}}) {
            double c = Math.cos(Math.toRadians(is[0])), s = Math.sin(Math.toRadians(is[0]));
            int span = 24, half = 0, left = 0, beside = 0;
            Town t = new Town();
            Removals r = new Removals();
            for (int x = -10; x < 3 * span + 10; x++) for (int z = -10; z < 3 * span + 10; z++) {
                double u = x * c + z * s, v = Math.abs(z * c - x * s);
                if (u < -.7 || u > 3 * span + .7 || v > is[1] / 2.) continue;
                t.set(x, 14, z, Stuffs.MASONRY);
                if (Math.abs(u - Math.round(u / span) * span) < .8 && v <= is[2] / 2.) t.box(x, 0, z, x, 13, z, Stuffs.MASONRY);
                if (Math.abs(u - 1.5 * span) < 2) r.add(x, 14, z, 0, 0, 0, false, false);
                else if (u > span + 4 && u < 2 * span - 4) half++;
            }
            for (int[] b : go("deck " + is[1] + " on piers of " + is[2] + ", " + is[0] + " degrees", t, r).fell) {
                double u = b[0] * c + b[2] * s;
                if (u > span + 4 && u < 2 * span - 4) left++;
                else if (u < span - 1 || u > 2 * span + 1) beside++;
            }
            assertEquals(half, left, "of the cut span fell, deck " + is[1] + " on piers of " + is[2] + " at " + is[0]);
            assertTrue(beside < 30, "of the spans beside it fell " + beside);
        }
    }

    /** Two platforms on posts of their own, a gangway of nine between their sides of thirteen: whoever cuts it takes nothing from them. */
    @Test
    void platformsJoinedByAGangwayStandWithoutIt() {
        Town t = new Town().box(-6, 12, -6, 6, 12, 6, Stuffs.CONCRETE).box(-1, 0, -1, 1, 11, 1, Stuffs.CONCRETE).box(17, 12, -6, 29, 12, 6, Stuffs.CONCRETE).box(22, 0, -1, 24, 11, 1, Stuffs.CONCRETE).box(7, 12, -4, 16, 12, 4, Stuffs.CONCRETE);
        assertTrue(go("two platforms, the gangway cut", t, box(t, 7, 12, -4, 16, 12, 4)).fell.isEmpty());
    }

    /** A deck on posts that goes on past the outer ones, a hole in it: its free edges and corners hang on their own posts as before, whichever place was struck. */
    @Test
    void theEdgesOfADeckOnPostsStand() {
        for (int[] is : new int[][]{{14, 5}, {16, 5}, {16, 6}, {20, 6}}) {
            int bay = is[0], over = is[1], wide = 2 * bay + 2 * over + 3, mid = over + bay + bay / 2;
            Town t = new Town().box(0, 5, 0, wide - 1, 5, wide - 1, Stuffs.CONCRETE);
            for (int i = 0; i < 3; i++) for (int k = 0; k < 3; k++) t.box(over + i * bay, 0, over + k * bay, over + i * bay + 2, 4, over + k * bay + 2, Stuffs.CONCRETE);
            assertTrue(go("deck on posts " + bay + " apart, one block mined", t, box(t, mid, 5, mid, mid, 5, mid)).fell.isEmpty());
            if (bay == 14) assertTrue(go("deck on posts, a hole near its edge", t, box(t, 3, 5, 21, 5, 5, 23)).fell.isEmpty());
            if (over == 6 && bay == 16) assertTrue(go("deck on posts, a hole by a corner", t, box(t, 40, 5, 18, 42, 5, 20)).fell.isEmpty());
        }
    }
}
