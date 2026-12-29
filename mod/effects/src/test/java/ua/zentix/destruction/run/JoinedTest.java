package ua.zentix.destruction.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Frame;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Stuffs;
import ua.zentix.destruction.law.Town;

/** Buildings that touch each other or go on beyond a look: what lost its hold falls, and nothing else. */
class JoinedTest {
    @BeforeAll
    static void physics() {
        Physics.load(Path.of(System.getProperty("jolt")));
    }

    /** An arch over water, held at its two ends alone: {@code long} blocks, the deck five wide on ribs, as the one that hung in the air; {@code rock}: blocks of plain stone built into it. */
    private static Town bridge(int length, boolean rock) {
        Town t = new Town();
        t.box(-12, 0, -6, -1, 12, 10, Stuffs.ROCK).box(length, 0, -6, length + 11, 12, 10, Stuffs.ROCK);
        for (int x = 0; x < length; x++) {
            double u = 2. * x / (length - 1) - 1;
            int y = 12 + (int) Math.round(10 * (1 - u * u));
            t.box(x, y, 0, x, y, 4, Stuffs.CONCRETE).box(x, y - 1, 0, x, y - 1, 4, Stuffs.MASONRY);
            t.set(x, y + 1, 0, Stuffs.FENCE).set(x, y + 1, 4, Stuffs.FENCE);
            if (rock && (x % 17 == 5 || x % 17 == 6)) t.box(x, y, 1, x, y, 3, Stuffs.ROCK);
        }
        return t;
    }

    private static void cut(Collapse c, int from, int to) {
        c.open();
        for (int x = from; x <= to; x++) for (int y = 1; y < 40; y++) for (int z = 0; z < 5; z++) c.remove(x, y, z, 0, 1, 0, false);
        c.close();
    }

    private static void steps(Collapse c, float seconds) {
        for (float until = c.time + seconds; c.time < until; ) {
            c.step();
            c.taken();
        }
    }

    /** Blocks of the deck still in their places. */
    private static int hangs(Collapse c, Town t, int from, int to) {
        int n = 0;
        for (int x = from; x <= to; x++) for (int y = 9; y < 40; y++) for (int z = 0; z < 5; z++) if (t.at(x, y, z).solid() && c.at(x, y, z).solid()) n++;
        return n;
    }

    /** Cut near both its ends, whenever, the middle comes down: a second look wider than the first must not find it held where the first one ended. */
    @Test
    void theMiddleOfABridgeCutAtBothEndsFalls() {
        for (int length : new int[]{107, 170}) for (boolean rock : new boolean[]{false, true}) for (float between : new float[]{0, .05f, 1, 20}) {
            Town t = bridge(length, rock);
            Collapse c = new Collapse(t, 0, 0, 0, 48, 3000, 1);
            cut(c, 15, 22);
            if (between > 0) steps(c, between);
            cut(c, length - 23, length - 16);
            for (int k = 0; k < 60 * 60 && c.active(); k++) steps(c, .05f);
            assertEquals(0, hangs(c, t, 23, length - 24), "in the air, of a bridge of " + length + (rock ? " with rock in it" : "") + ", cut twice within " + between + " s");
            c.free();
        }
    }

    /** The same by two falls that know nothing of each other: the later one finds what the first has left. */
    @Test
    void whatABridgeLostLongAgoDoesNotHoldIt() {
        Town t = bridge(170, true).box(15, 1, 0, 22, 40, 4, Stuff.AIR);
        Collapse c = new Collapse(t, 160, 0, 0, 48, 3000, 1);
        cut(c, 147, 154);
        for (int k = 0; k < 60 * 60 && c.active(); k++) steps(c, .05f);
        assertEquals(0, hangs(c, t, 23, 146), "in the air");
        c.free();
    }

    /** Land in the air is its own ground whatever is cut off it, a platform too, unless it hung on what went. */
    @Test
    void whatFloatedFloatsOn() {
        Town t = new Town().box(0, 30, 0, 70, 33, 30, Stuffs.SOIL).box(71, 33, 10, 130, 33, 14, Stuffs.CONCRETE);
        t.ground = Stuff.AIR;
        Collapse c = new Collapse(t, 70, 30, 10, 48, 3000, 1);
        cut(c, 0, 0);
        c.open();
        for (int z = 10; z < 15; z++) for (int x = 72; x < 75; x++) c.remove(x, 33, z, 0, 1, 0, false);
        c.close();
        for (int k = 0; k < 60 * 60 && c.active(); k++) steps(c, .05f);
        for (int x = 1; x <= 70; x++) for (int z = 0; z <= 30; z++) assertTrue(c.at(x, 32, z).solid(), "the island at " + x + " " + z);
        for (int x = 75; x <= 130; x++) for (int z = 10; z < 15; z++) assertTrue(!c.at(x, 33, z).solid(), "what stuck out of it at " + x + " " + z);
        c.free();
    }

    /** Blocks of flats of {@code storeys} on one slab over one cellar, 14 wide every 24 blocks: their walls go down to its floor, posts bear the slab between them. */
    private static Town quarter(int storeys, int n) {
        Town t = new Town();
        int far = 24 * n;
        t.box(-6, -7, -6, far, -7, far, Stuffs.CONCRETE).box(-6, -6, -6, far, -2, far, Stuff.AIR).box(-6, -1, -6, far, -1, far, Stuffs.CONCRETE);
        for (int x = -6; x <= far; x += 5) for (int z = -6; z <= far; z += 5) t.box(x, -6, z, x, -2, z, Stuffs.CONCRETE);
        for (int i = 0; i < n; i++) for (int k = 0; k < n; k++) for (int s = 0; s < storeys; s++) {
            int x = 24 * i, z = 24 * k, y = 4 * s;
            t.box(x, y, z, x + 13, y + 2, z + 13, Stuffs.BRICK).box(x + 1, y, z + 1, x + 6, y + 2, z + 12, Stuff.AIR).box(x + 8, y, z + 1, x + 12, y + 2, z + 12, Stuff.AIR);
            t.box(x, y + 3, z, x + 13, y + 3, z + 13, Stuffs.CONCRETE);
            // every third block of a cellar's wall is a way through
            if (s == 0) for (int u = 0; u < 14; u++) for (int v = 0; v < 14; v++) if ((u % 13 == 0 || v % 13 == 0 || u == 7) && (u + v) % 3 != 1) t.box(x + u, -6, z + v, x + u, -2, z + v, Stuffs.CONCRETE);
        }
        return t;
    }

    /** A house undermined on a slab it shares with a quarter falls alone: no bond is judged by a load that is not worked out yet, however large what is joined. */
    @Test
    void aHouseOnACommonCellarFallsAlone() {
        Town t = quarter(9, 4);
        int x0 = 24, z0 = 24;
        Set<Integer> cut = new HashSet<>();
        int[] sx = new int[14 * 14 * 5], sy = sx.clone(), sz = sx.clone();
        int n = 0;
        for (int x = x0; x < x0 + 14; x++) for (int z = z0; z < z0 + 14; z++) for (int y = -6; y < -1; y++) if (t.at(x, y, z).solid()) {
            sx[n] = x;
            sy[n] = y;
            sz[n++] = z;
        }
        Frame f = Frame.around(t, sx, sy, sz, n, 48);
        for (int i = 0; i < n; i++) f.remove(sx[i], sy[i], sz[i]);
        int own = 0, others = 0;
        for (int k = 0; k < 2000 && f.step(.05); k++) {
            for (Frame.Loose l : f.loose) for (int i : l.nodes()) cut.add(i);
            cut.addAll(f.crushed);
            f.loose.clear();
            f.crushed.clear();
        }
        for (int i : cut) if (f.y[i] >= 0) if (f.x[i] >= x0 && f.x[i] < x0 + 14 && f.z[i] >= z0 && f.z[i] < z0 + 14) own++;
        else others++;
        System.out.printf("a house on a common cellar, %d blocks looked at: %d of it fall, %d of its neighbours%n", f.n, own, others);
        assertTrue(own > 2500, own + " of the house fall");
        assertEquals(0, others, "blocks of neighbours that nothing touched");
    }

    /** A tower higher than any look over a city paved from house to house comes down whole. */
    @Test
    void aTowerOverPavedStreetsFallsToItsTop() {
        int high = 200;
        Cells city = (x, y, z) -> {
            if (y < -2) return Stuffs.SOIL;
            boolean tower = x >= 0 && x < 15 && z >= 0 && z < 15;
            // streets of a slab over a hollow
            if (y < 0) return y == -1 || tower || Math.floorMod(x, 4) == 0 && Math.floorMod(z, 4) == 0 ? Stuffs.CONCRETE : Stuff.AIR;
            if (!tower) {
                int hx = Math.floorMod(x, 24), hz = Math.floorMod(z, 24);
                boolean house = hx < 14 && hz < 14 && (Math.floorDiv(x, 24) != 0 || Math.floorDiv(z, 24) != 0);
                return y < 32 && house && (hx == 0 || hz == 0 || hx == 13 || hz == 13 || y % 4 == 3) ? Stuffs.BRICK : Stuff.AIR;
            }
            return y < high && (x == 0 || z == 0 || x == 14 || z == 14 || x == 7 || y % 4 == 3) ? Stuffs.CONCRETE : Stuff.AIR;
        };
        int[] x = new int[15 * 15 * 4], y = x.clone(), z = x.clone();
        int n = 0;
        for (int i = 0; i < 15; i++) for (int k = 0; k < 15; k++) for (int j = 0; j < 4; j++) if (city.at(i, j, k).solid()) {
            x[n] = i;
            y[n] = j;
            z[n++] = k;
        }
        Frame f = Frame.around(city, x, y, z, n, 48);
        for (int i = 0; i < n; i++) f.remove(x[i], y[i], z[i]);
        f.step(.05);
        int top = 0;
        for (Frame.Loose l : f.loose) for (int i : l.nodes()) top = Math.max(top, f.y[i]);
        System.out.println("a city looked at: " + f.n + " blocks, the tower falls up to " + top);
        assertEquals(high - 1, top);
    }

    /** A house of seven storeys, 45 x 57, windows all round: floors of one layer over a cellar with two rows of pillars, as the one that fell 57 blocks from a tunnel. */
    private static Town wide() {
        Town t = new Town();
        t.box(0, -5, 0, 44, -1, 56, Stuff.AIR);
        for (int x = -1; x <= 45; x++) for (int z = -1; z <= 57; z++) for (int y = -5; y < 0; y++) if (x < 0 || z < 0 || x > 44 || z > 56) t.set(x, y, z, Stuffs.BRICK);
        for (int z = 6; z < 57; z += 9) t.box(18, -5, z, 18, -1, z, Stuffs.BRICK).box(28, -5, z, 28, -1, z, Stuffs.BRICK);
        for (int s = 0; s < 7; s++) {
            int y = 5 * s;
            t.box(-1, y, -1, 45, y, 57, Stuffs.MASONRY);
            for (int x = -1; x <= 45; x++) for (int z = -1; z <= 57; z++) for (int k = 1; k < 5; k++) {
                boolean out = x < 0 || z < 0 || x > 44 || z > 56, across = x == 18 || x == 28 || z % 19 == 9;
                boolean way = (x + z) % 9 == 4 && k < 3;
                if (out) t.set(x, y + k, z, k > 1 && (x + z & 3) != 0 ? Stuffs.GLASS : Stuffs.BRICK);
                else if (across && !way) t.set(x, y + k, z, Stuffs.BRICK);
            }
        }
        return t.box(-1, 35, -1, 45, 35, 57, Stuffs.MASONRY);
    }

    /** Broken windows are broken windows: the house behind them stood without them. */
    @Test
    void aHouseThatLosesItsWindowsStands() {
        Town t = wide();
        for (int every : new int[]{0, 700, 70, 1}) {
            int[] x = new int[8000], y = x.clone(), z = x.clone();
            int n = 0, k = 0;
            for (int i = -1; i <= 45; i++) for (int j = 0; j < 35; j++) for (int l = -1; l <= 57; l++) if (t.at(i, j, l) == Stuffs.GLASS && every > 0 && k++ % every == 0) {
                x[n] = i;
                y[n] = j;
                z[n++] = l;
            }
            // nothing gone: only looked at, and a trifle taken
            if (n == 0) z[n++] = -1;
            Frame f = Frame.around(t, x, y, z, n, 48);
            for (int i = 0; i < n; i++) if (every > 0) f.remove(x[i], y[i], z[i]);
            else f.press(f.at(0, 0, -1), 1);
            int fell = 0;
            // as a running fall asks it
            for (int i = 0; i < 4000 && f.step(.05, 700_000); i++) {
                for (Frame.Loose l : f.loose) for (int v : l.nodes()) if (f.stuff[v] != Stuffs.GLASS) fell++;
                fell += f.crushed.size();
                f.loose.clear();
                f.crushed.clear();
            }
            System.out.printf("a wide house looked at, %d blocks: %d panes gone, %d blocks fall%n", f.n, every == 0 ? 0 : n, fell);
            assertEquals(0, fell, "blocks of the house, with " + n + " panes gone");
        }
    }
}
