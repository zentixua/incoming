package ua.zentix.destruction.law;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Several lands in one burst: what is alone is answered as if there were no others, and how a craft lies matters little. */
class TogetherTest {
    private static final Stuff BOARDS = Stuffs.BOARDS.even(), GLASS = Stuffs.GLASS.even();

    /** 13 x 8 x 8 with a deck and two doors. */
    private static Town ship(int y, Stuff wall) {
        Town t = new Town();
        if (y == 0) t.ground = Stuff.AIR;
        return t.box(0, y, 0, 12, y + 7, 7, wall).box(1, y + 1, 1, 11, y + 6, 6, Stuff.AIR).box(1, y + 4, 1, 11, y + 4, 6, BOARDS).box(0, y + 1, 3, 0, y + 2, 3, Stuff.AIR).box(12, y + 5, 3, 12, y + 6, 3, Stuff.AIR);
    }
    private static List<int[]> blocks(Town t, int x1, int y1, int z1) {
        List<int[]> l = new ArrayList<>();
        for (int x = 0; x <= x1; x++) for (int y = 0; y <= y1; y++) for (int z = 0; z <= z1; z++) if (t.at(x, y, z) != Stuff.AIR) l.add(new int[]{x, y, z});
        return l;
    }
    private static Together.Craft craft(Stuff wall, Stance pose) { return new Together.Craft(ship(0, wall), 0, 0, 0, 12, 7, 7, pose); }
    private static Stance pose(double turned, double x, double y, double z) { return new Stance(new double[]{6.5, 4, 4}, new double[]{100.5, 44, 100}).turn(turned, x, y, z); }
    private static Together burst(Stuff wall, Stance pose, double x, double y, double z, double kg) {
        double[] w = new double[3];
        pose.world(x, y, z, w);
        Together t = Together.begin(new Town(), List.of(), List.of(craft(wall, pose)), w[0], w[1], w[2], kg);
        assertTrue(t.on(10));
        return t;
    }
    private static Set<String> names(List<Together.Went> l) { Set<String> s = new HashSet<>(); for (Together.Went w : l) s.add(w.x() + " " + w.y() + " " + w.z()); return s; }
    private static int apart(Set<String> a, Set<String> b) { Set<String> c = new HashSet<>(a), d = new HashSet<>(b); c.removeAll(b); d.removeAll(a); return c.size() + d.size(); }

    @Test
    void aHouseAloneIsAnsweredAsByTheLawItself() {
        Town h = new Town().house(0, 0, 9, 9, 4, BOARDS, BOARDS).box(4, 0, 0, 4, 1, 0, Stuff.AIR);
        List<Blown.Gone> law = Blown.burst(h, blocks(h, 8, 4, 8), 3, 1, 3, 1);
        Together t = Together.begin(h, blocks(h, 8, 4, 8), List.of(), 3.5, 1.5, 3.5, 1);
        t.on(10);
        // the law goes on by large cells once the waves have crossed, which air that is shared does not: the same blocks, and of those the push takes all but a few in the same tick (5 of 189, by .2 s at most); what falls goes with the last that bore it, a whole corner by one block
        Map<List<Integer>, Double> when = new HashMap<>();
        for (Together.Went w : t.building()) when.put(List.of(w.x(), w.y(), w.z()), w.when());
        assertEquals(law.stream().map(g -> List.of(g.x(), g.y(), g.z())).collect(java.util.stream.Collectors.toSet()), when.keySet());
        long late = law.stream().filter(g -> !g.fell() && Math.abs(g.when() - when.get(List.of(g.x(), g.y(), g.z()))) > .05).count();
        assertTrue(20 * late <= law.stream().filter(g -> !g.fell()).count(), late + " of " + law.size() + " by more than a tick");
    }

    @Test
    void aCraftLosesWhatItWouldOnOneGridHoweverItLies() {
        Town s = ship(40, BOARDS);
        Blown one = new Blown(s, Blown.stand(s, blocks(s, 12, 47, 7)), new int[]{5, 42, 3}, 1, 1);
        Set<String> grid = new HashSet<>();
        for (int i = 0; i < one.s.n; i++) if (one.broken[i]) grid.add(one.s.x[i] + " " + (one.s.y[i] - 40) + " " + one.s.z[i]);
        assertTrue(grid.size() > 100, "the charge does something: " + grid.size());
        // measured: 5 straight, 4 by quarters, 6 askew, of 159
        for (double[] p : new double[][]{{0, 0, 1, 0, .05}, {90, 0, 1, 0, .05}, {45, .3, .5, 1, .1}})
            assertTrue(apart(grid, names(burst(BOARDS, pose(p[0], p[1], p[2], p[3]), 5.5, 2.5, 3.5, 1).craft(0))) <= p[4] * grid.size(), "turned by " + p[0]);
    }

    @Test
    void itIsPushedAwayAndKeepsItsPanesWhenNothingComesNear() {
        Together near = burst(BOARDS, pose(0, 0, 1, 0), -2.5, 3.5, 3.5, 4);
        assertTrue(near.push(0).push()[0] > 5000, "away from the charge: " + near.push(0).push()[0]);
        for (double speed : new double[]{0, 20}) assertEquals(0, burst(GLASS, pose(30, 0, 1, 0).moves(.8 * speed, 0, .6 * speed), -25, 3.5, 3.5, .02).craft(0).size(), "panes at " + speed + " m/s");
    }

    @Test
    void aHullInAHallTakesPartOfIt() {
        Town h = new Town().box(0, 0, 0, 20, 14, 17, BOARDS).box(1, 0, 1, 19, 13, 16, Stuff.AIR).box(20, 0, 3, 20, 8, 14, Stuff.AIR);
        Stance p = new Stance(new double[]{6.5, 4, 4}, new double[]{9.5, 7, 8}).turn(30, 0, 1, 0);
        double[] w = new double[3];
        p.world(5.5, 2.5, 3.5, w);
        Together t = Together.begin(h, blocks(h, 20, 14, 17), List.of(craft(BOARDS, p)), w[0], w[1], w[2], 2);
        assertTrue(t.on(10));
        assertTrue(t.craft(0).size() > 200 && t.building().size() > 200, t.craft(0).size() + " of the hull, " + t.building().size() + " of the hall");
    }

    /** A fast hull has left the charge's place by the middle of the first tick; its gas stays where it was all the same, and presses the side that flies into it. */
    @Test
    void howFastItFliesMattersLittle() {
        int still = burst(BOARDS, pose(0, 0, 1, 0), 11.5, 2.5, 3.5, 1).craft(0).size(), flies = burst(BOARDS, pose(0, 0, 1, 0).moves(-20, 0, 0), 11.5, 2.5, 3.5, 1).craft(0).size();
        assertTrue(still > 100 && flies > .7 * still, still + " standing, " + flies + " in flight");
        double slow = burst(BOARDS, pose(0, 0, 1, 0), -2.5, 3.5, 3.5, 4).push(0).push()[0], fast = burst(BOARDS, pose(0, 0, 1, 0).moves(-30, 0, 0), -2.5, 3.5, 3.5, 4).push(0).push()[0];
        assertTrue(fast > .8 * slow, slow + " N s standing, " + fast + " into it");
    }
}
