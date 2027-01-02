package ua.zentix.destruction.law;

import org.junit.jupiter.api.Test;
import ua.zentix.laws.plain.PlainFacts;
import ua.zentix.laws.seam.Building;
import ua.zentix.laws.seam.Front;
import ua.zentix.laws.seam.Struck;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A wave from far off, of milliseconds or of seconds ({@link Wash}), asked as the engine asks: through {@link Struck}. */
class WashTest {
    private static final Stuff BOARDS = Stuffs.BOARDS.even(), LOG = Stuffs.LOG.even(), BRICK = Stuffs.BRICK.even(), GLASS = Stuffs.GLASS.even();

    /** Two rooms with windows all round, a door, a loft of the same under the roof. */
    private static Town house(Stuff wall) {
        Town t = new Town();
        for (int y = 0; y < 8; y += 4) {
            t.box(0, y, 0, 10, y + 2, 7, wall).box(1, y, 1, 9, y + 2, 6, Stuff.AIR).box(5, y, 1, 5, y + 2, 6, wall).box(5, y, 3, 5, y + 1, 3, Stuff.AIR).box(0, y + 3, 0, 10, y + 3, 7, BOARDS);
            for (int x : new int[]{2, 8}) for (int z : new int[]{0, 7}) t.set(x, y + 1, z, GLASS);
            for (int x : new int[]{0, 10}) for (int z : new int[]{0, 7}) t.box(x, y, z, x, y + 2, z, LOG);
        }
        return t.box(0, 0, 3, 0, 1, 3, Stuff.AIR);
    }
    private static Building of(Town t) {
        List<int[]> l = Trial.blocks(t);
        l.sort(Comparator.<int[]>comparingInt(p -> p[1]).thenComparingInt(p -> p[0]).thenComparingInt(p -> p[2]));
        int[][] at = new int[3][l.size()];
        for (int i = 0; i < l.size(); i++) for (int k = 0; k < 3; k++) at[k][i] = l.get(i)[k];
        return new Building(t, at[0], at[1], at[2]);
    }
    /** A peak at the house, Pa, and a push of one triangle of so many seconds. */
    private static Front.Curve curve(double peak, double seconds) {
        return new Front.Curve() {
            @Override public double peak(double r) { return peak * 1060 / (1000 + r); }
            @Override public double push(double r) { return peak(r) * seconds / 2; }
        };
    }
    private static Set<Integer> lost(Town t, int x, int z, Front.Curve c, double joules) { Set<Integer> s = new TreeSet<>(); for (Struck.Gone g : gone(t, x, z, c, joules)) s.add(g.block()); return s; }
    private static List<Struck.Gone> gone(Town t, int x, int z, Front.Curve c, double joules) {
        Building b = of(t);
        Front.Land land = new Front.Land() {
            @Override public Stuff at(int p, int q, int r) { return t.at(p, q, r); }
            @Override public int top(int p, int r) { int y = 8; while (y >= 0 && t.at(p, y, r) == Stuff.AIR) y--; return y; }
            @Override public int low() { return -4; }
            @Override public int high() { return 9; }
        };
        Front.Field f = Doors.TheFront.run(land, x, 1, z, c, 80);
        Struck.Work w = Doors.with(new PlainFacts()).struck().begin(b, new boolean[b.size()], List.of(new Struck.Burst(0, x, 1, z, joules, 0, joules / 4.6e6, c, f)));
        assertTrue(w.on(100));
        return w.gone();
    }

    /** The nearest house beyond the reach of a charge's gas and all behind it have one law: who knows only the peak and the push gives the blocks of TNT. */
    @Test void aShortPushIsTntsToTheBlock() {
        for (Stuff wall : new Stuff[]{BOARDS, BRICK}) for (double kg : new double[]{180, 900}) {
            Front.Curve tnt = Doors.tnt(kg), same = new Front.Curve() {
                @Override public double peak(double r) { return tnt.peak(r); }
                @Override public double push(double r) { return tnt.push(r); }
            };
            Set<Integer> theirs = lost(house(wall), -45, 3, tnt, kg * 4.6e6);
            assertFalse(theirs.isEmpty());
            assertEquals(theirs, lost(house(wall), -45, 3, same, 0));
        }
    }

    /** A longer push takes no less. What has lost its hold by that is another question: which walls are left decides it, and it may be less. */
    @Test void aLongerPushTakesNoLess() {
        for (Stuff wall : new Stuff[]{BOARDS, BRICK}) for (double peak : new double[]{14e3, 35e3}) {
            int most = 0, all = of(house(wall)).size();
            for (double s : new double[]{.02, .1, .4, 1, 3}) {
                int n = (int) gone(house(wall), -60, 3, curve(peak, s), 0).stream().filter(g -> !g.fell()).count();
                assertTrue(n >= most - .02 * all, wall.name() + " " + peak + " Pa " + s + " s: " + n + " after " + most + " of " + all);
                most = Math.max(most, n);
            }
        }
    }

    /** Laid on the rim the wave is in the open what its curve says, peak and push, along the grid and on the slant. */
    @Test void inTheOpenTheAirHasTheWaveAsItWas() {
        for (double slant : new double[]{0, .6}) for (double seconds : new double[]{.1, 1}) {
            double x = Math.cos(slant), z = Math.sin(slant), peak = 30e3, speed = 380, longs = seconds * Math.E / 2;
            Air a = new Air((p, q, r) -> q < 0, 0, -1, 0, 20, 14, 20);
            a.carries = false; a.tau = 5e-5;
            a.from(10, 0, 10);
            a.washed((p, q, r, to) -> { to[0] = (p * x + r * z) / speed; to[1] = peak; to[2] = longs; to[3] = x; to[4] = 0; to[5] = z; }, 0);
            double push = 0, asked = 0, t = 0, comes = (10 * x + 10 * z) / speed;
            for (int k = 0; t < .3; k++) {
                double h = Math.min(.002, a.longest());
                a.on(h);
                t += h;
                push += Math.max(0, a.over(a.at(10, 1, 10))) * h;
                asked += Math.max(0, peak * Air.course((t - comes) / longs)) * h;
            }
            assertEquals(asked, push, .06 * asked, slant + " " + seconds);
        }
    }

    /** What stands and has bent says so, not before the wave was there: for the cracks. */
    @Test void whatIsBentIsTold() {
        Building b = of(house(BRICK));
        Front.Curve c = curve(20e3, 1);
        Struck.Work w = Doors.with(new PlainFacts()).struck().begin(b, new boolean[b.size()], List.of(new Struck.Burst(0, -60, 1, 3, 0, 0, 0, c, null)));
        assertTrue(w.on(100));
        Set<Integer> gone = new TreeSet<>();
        for (Struck.Gone g : w.gone()) gone.add(g.block());
        assertFalse(w.bent().isEmpty());
        for (Struck.Bent q : w.bent()) assertTrue(q.when() > 60 / 400. && q.share() < 1 && !gone.contains(q.block()), q.toString());
    }

    /** A charge over a wide roof comes to the roof first: no later than the front does, and with about its push. */
    @Test void fromOverheadTheRoofHasTheWholeBlow() {
        Town t = new Town().box(0, 0, 0, 30, 4, 30, BRICK).box(1, 0, 1, 29, 4, 29, Stuff.AIR).box(0, 5, 0, 30, 5, 30, BOARDS);
        Building b = of(t);
        Front.Curve c = Doors.tnt(200);
        int roof = 0;
        while (b.x()[roof] != 15 || b.y()[roof] != 5 || b.z()[roof] != 15) roof++;
        int face = 6 * roof + 2;
        double[] had = new double[1];
        Blown.TAP.set((now, step, o, p, gas) -> { if (o == face) had[0] += Math.max(0, p) * step; });
        try { open(b, 15, 45, 15, c); } finally { Blown.TAP.remove(); }
        double r = 39, asked = c.push(r) * Bends.onFace(c.peak(r), 1) / c.peak(r);
        assertTrue(had[0] > .8 * asked && had[0] < 1.2 * asked, had[0] + " of " + asked);
    }

    /** A few kilograms press for some milliseconds: no wall has more of it than that. */
    @Test void aSmallChargeIsNotStretched() {
        for (double[] q : new double[][]{{1, 5}, {2, 6}, {4, 7}}) {
            int n = lost(house(BOARDS), (int) -q[1], 3, Doors.tnt(q[0]), 0).size();
            assertTrue(n <= 8, q[0] + " kg: " + n);
        }
    }

    /** What is left of a house may be the land listed with it alone; and a box of air past all sense is not worked. */
    @Test void landAloneAndThinGiantsAreAnswered() {
        Town soil = new Town().box(0, 0, 0, 8, 3, 8, Stuffs.SOIL.even());
        assertTrue(lost(soil, -60, 4, curve(20e3, 1), 0).size() <= of(soil).size());
        Town giant = new Town().box(0, 0, 0, 149, 2, 0, BRICK).box(0, 0, 0, 0, 2, 149, BRICK).box(0, 0, 0, 0, 79, 0, BRICK);
        Building b = of(giant);
        // its front is given, as the engine gives it: that is not what is timed here
        Front.Curve c = curve(20e3, 1);
        Front.Field f = new Front.Field() {
            @Override public void breaks(Front.Each each) {}
            @Override public Front.Brings brings(int x, int y, int z, int k) { return even(c, -40, 1, 60, x, y, z, k); }
        };
        org.junit.jupiter.api.Assertions.assertTimeout(java.time.Duration.ofSeconds(5), () -> Doors.with(new PlainFacts()).struck().begin(b, new boolean[b.size()], List.of(new Struck.Burst(0, -40, 1, 60, 0, 0, 0, c, f))).on(100));
    }

    /** Walls with no opening shut it out: a room that cannot fill is pressed for all of the push, one with a door only until it is full. */
    @Test void aRoomThatFillsIsSparedWhatAShutOneBears() {
        Town open = new Town().box(0, 0, 0, 8, 3, 8, BRICK).box(1, 0, 1, 7, 2, 7, Stuff.AIR), shut = new Town().box(0, 0, 0, 8, 3, 8, BRICK).box(1, 0, 1, 7, 2, 7, Stuff.AIR);
        open.box(0, 0, 4, 0, 1, 4, Stuff.AIR);
        List<Integer> n = new ArrayList<>();
        for (Town t : new Town[]{open, shut}) n.add(lost(t, -60, 4, curve(40e3, 2), 0).size());
        assertTrue(2 * n.get(0) < n.get(1), n.toString());
    }

    /** A house turned or mirrored loses the same blocks, when the front says the same. */
    @Test void aHouseThatLiesTheOtherWayLosesTheSame() {
        Town t = house(BOARDS), u = new Town();
        for (int[] p : Trial.blocks(t)) u.set(p[2], p[1], p[0], t.at(p[0], p[1], p[2]));
        Building a = of(t), b = of(u);
        Set<List<Integer>> one = new java.util.HashSet<>(), two = new java.util.HashSet<>();
        Front.Curve c = curve(20e3, 1);
        for (Blown.Gone g : open(a, -60, 3, c)) one.add(List.of(g.x(), g.y(), g.z()));
        for (Blown.Gone g : open(b, 3, -60, c)) two.add(List.of(g.z(), g.y(), g.x()));
        assertFalse(one.isEmpty());
        assertEquals(one, two);
    }
    /** With a front that nothing has weakened. */
    private static List<Blown.Gone> open(Building b, int x, int z, Front.Curve c) { return open(b, x, 1, z, c); }
    private static List<Blown.Gone> open(Building b, int x, int y, int z, Front.Curve c) {
        Wash w = new Wash(new int[]{x, y, z}, c, (i, k) -> even(c, x, y, z, b.x()[i], b.y()[i], b.z()[i], k));
        return new Blown(b.found(), new Stand(b.found(), b.x().clone(), b.y().clone(), b.z().clone()), w, 1, true).answer();
    }
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private static Front.Brings even(Front.Curve c, int x, int y, int z, int px, int py, int pz, int k) {
        double dx = px + D[k][0] - x, dy = py + D[k][1] - y, dz = pz + D[k][2] - z, r = Math.sqrt(dx * dx + dz * dz + dy * dy), p = c.peak(r), cos = Math.max(0, -(dx * D[k][0] + dz * D[k][2] + dy * D[k][1]) / r);
        return new Front.Brings(Math.rint(Bends.onFace(p, cos)), c.push(r), Math.E * c.push(r) / p, r / 380, 1);
    }
}
