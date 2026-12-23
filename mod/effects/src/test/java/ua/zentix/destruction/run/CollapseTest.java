package ua.zentix.destruction.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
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
        final Set<Long> gone = new HashSet<>(), lies = new HashSet<>();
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
    }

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
        c.free();
    }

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
        c.refresh(now, (x, y, z) -> false);
        assertTrue(c.at(0, 0, 0).solid() && c.at(16, 2, 4).solid(), "what was built is not seen");
        c.open();
        for (int y = 0; y < 4; y++) assertTrue(c.remove(16, y, 4, 0, 0, 0, true), "the post is not there");
        c.close();
        run("a slab on a post, built meanwhile", c);
        assertTrue(!c.at(14, 4, 2).solid() && !c.at(18, 4, 6).solid(), "the slab hangs");
        c.free();
    }
}
