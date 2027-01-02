package ua.zentix.destruction.law;

import java.util.*;

/** F6, its gas: two cabins that were one craft go on as two while one of them is still full of gas. kg, J and the pressure in it before and after the hand-over, and after both have gone their ways, against the craft that stayed whole. */
final class Apart {
    static double cabin(Grids g, String land, int to) {
        double p = 0; int n = 0;
        for (int l = 0; l < g.s.of.length; l++) { Land a = g.s.of[l]; if (a.name.equals(land)) for (int c = 0; c < a.holds.length; c++) if (a.holds[c] && !a.wall(c) && a.x(c) >= 1 && a.x(c) <= to) { p += g.air.over(g.piece[g.s.base[l] + c]); n++; } }
        return p / n;
    }
    static double kg(Grids g) { return g.air.total(g.air.mass) + g.air.outMass - g.air.newMass; }
    static double joules(Grids g) { return g.air.total(g.air.energy) + g.air.total(g.air.motion) + g.air.outEnergy + g.air.work - g.air.newEnergy; }
    public static void main(String[] args) {
        for (double tilt : new double[]{0, 30}) {
            Town t = InTwo.twin();
            t.box(6, 0, 1, 10, 0, 3, Stuff.AIR);
            Town sky = new Town(); sky.ground = Stuff.AIR;
            Stance p = new Stance(new double[]{8.5, 2.5, 2.5}, new double[]{.5, .5, .5}).turn(tilt, .3, .5, 1);
            Land one = new Land("one", t, InTwo.BOX, p, true), s = new Land("sky", sky, new int[]{-13, -11, -11, 13, 11, 11}, Stance.still(), false);
            double[] c = new double[3];
            p.world(3.5, 2.5, 2.5, c);
            Grids whole = new Grids(new Space(one, s), 101325, 101325 / (287 * 288.15), c), g = new Grids(new Space(one, s), 101325, 101325 / (287 * 288.15), c);
            for (Grids q : List.of(whole, g)) { q.give(c[0], c[1], c[2], 4.6e6, 1); for (int i = 0; i < 100; i++) q.air.on(5e-4, 1); }
            double m0 = kg(g), e0 = joules(g), before = cabin(g, "one", 4);
            // now they are two, and go apart at 10 m/s in all
            Stance a = p.later(0), b = p.later(0);
            double[] v = p.out(-5, 0, 0);
            a.moves(v[0], v[1], v[2]); b.moves(-v[0], -v[1], -v[2]);
            Land left = new Land("left", t, new int[]{0, 0, 0, 5, 4, 4}, a, true), right = new Land("right", t, new int[]{11, 0, 0, 16, 4, 4}, b, true);
            Grids two = g.over(new Space(left, right, s));
            double m1 = kg(two), e1 = joules(two), after = cabin(two, "left", 4);
            StringBuilder r = new StringBuilder();
            double now = 0;
            for (int i = 0; i < 4; i++) {
                two.make(.05);
                for (int k = 0; k < 100; k++) two.air.on(5e-4, .05 - 5e-4 * k);
                for (int k = 0; k < 100; k++) whole.air.on(5e-4, 1);
                two.after();
                now += .05;
                r.append(String.format(Locale.ROOT, " %.0f ms %.0f (%.0f)", 1e3 * now, cabin(two, "left", 4), cabin(whole, "one", 4)));
            }
            System.out.printf(Locale.ROOT, "turned by %.0f: cabin at %.0f Pa before the hand-over, %.0f after; kg %.0e, J %.0e of what was there; then, in brackets the craft that stayed one:%s Pa; kg at the end %.0e, J %.0e%n", tilt, before, after, (m1 - m0) / m0, (e1 - e0) / 4.6e6, r, (kg(two) - m0) / m0, (joules(two) - e0) / 4.6e6);
        }
    }
}
