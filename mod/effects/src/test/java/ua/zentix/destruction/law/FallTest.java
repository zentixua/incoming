package ua.zentix.destruction.law;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FallTest {
    static Removals box(Town t, int x0, int y0, int z0, int x1, int y1, int z1) {
        Removals r = new Removals();
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) if (t.at(x, y, z).solid()) r.add(x, y, z, 0, 0, 0, false, false);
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

    @Test
    void aHoleOverADoorHolds() {
        Town t = Buildings.cottage();
        assertTrue(go("cottage, wider door", t, box(t, 4, 0, 0, 6, 2, 0)).fell.size() < 6);
    }

    @Test
    void aHoleInOneFlatStaysAHole() {
        Town t = Buildings.flats();
        assertTrue(go("flats, one window wall", t, box(t, 13, 16, 0, 17, 18, 0)).fell.size() < 130, "the wall above it at most, not the house");
    }

    @Test
    void aWiderHoleTakesMore() {
        Town t = Buildings.flats();
        int before = 0;
        for (int w = 1; w <= 9; w += 4) {
            int fell = go("flats, first floor wall gone, " + w, t, box(t, 13, 0, 0, 12 + w, 2, 0)).fell.size();
            assertTrue(fell >= before);
            before = fell;
        }
        assertTrue(before > 100);
    }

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

    @Test
    void aBridgeLosesTheSpansOfItsPier() {
        Town t = Buildings.bridge();
        Fall f = go("bridge, one pier", t, box(t, 35, 0, 1, 36, 10, 5));
        for (int[] b : f.fell) assertTrue(b[0] > 18 && b[0] < 53, "only the spans of the lost pier fall, not x " + b[0]);
    }

    @Test
    void whatFloatedFloats() {
        Town t = new Town().box(0, 20, 0, 8, 20, 8, Stuffs.MASONRY).box(0, 21, 0, 0, 24, 8, Stuffs.MASONRY);
        assertTrue(go("floating island", t, box(t, 7, 20, 7, 8, 20, 8)).fell.size() < 5);
    }

    @Test
    void aCutEdgeHolds() {
        Town t = new Town().box(-200, 12, 0, 200, 12, 3, Stuffs.CONCRETE).box(0, 0, 0, 1, 11, 3, Stuffs.MASONRY);
        Fall f = go("long deck, looked at in part", t, box(t, 0, 5, 0, 1, 6, 3));
        for (int[] b : f.fell) assertTrue(Math.abs(b[0]) <= 48);
    }

    @Test
    void groundIsGroundAndAStoneWallIsAWall() {
        Town t = new Town().box(0, 0, 0, 10, 6, 0, Stuffs.ROCK);
        t.ground = Stuffs.ROCK;
        assertTrue(Frame.ground(t, 5, -1, 5) && Frame.ground(t, 5, 0, 0) && !Frame.ground(t, 5, 3, 0));
        assertTrue(go("wall of plain stone, undercut", t, box(t, 0, 0, 0, 10, 1, 0)).fell.size() > 40);
    }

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
}
