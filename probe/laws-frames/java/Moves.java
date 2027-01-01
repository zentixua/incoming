package ua.zentix.destruction.law;

import java.util.*;

/** F3: a hull in the open that moves while its gas leaves it, on two grids made anew each tick, against the same hull in one grid that moves with it. Args: speed, way (x y z), tilt, kg, cell of the one grid. */
final class Moves {
    static final double[] READ = Boolean.getBoolean("long") ? new double[]{.02, .05, .08, .1, .12, .14, .16, .18, .2, .22, .24, .26, .28, .3} : new double[]{.02, .05, .1, .2, .3};
    static final double TICK = Double.parseDouble(System.getProperty("tick", ".05"));
    public static void main(String[] a) {
        double v = Double.parseDouble(a[0]), tilt = Double.parseDouble(a[2]), kg = Double.parseDouble(a[3]), cell = Double.parseDouble(a[4]);
        int way = "xyz".indexOf(a[1].charAt(a[1].length() - 1));
        double sign = a[1].startsWith("-") ? -1 : 1;
        double[] go = new double[3];
        go[way] = sign * v;
        Town air = new Town(); air.ground = Stuff.AIR;
        Pose p = new Pose(new double[]{4.5, 2.5, 2.5}, new double[]{.5, .5, .5}).turn(tilt, 0, 0, 1);
        // one grid: the sky box goes with the hull
        Land hull = new Land("hull", Gas2.hull(), Gas2.HULL, p, true), box = new Land("sky", air, new int[]{-12, -8, -8, 12, 8, 8}, Pose.still(), false);
        double[] c = new double[3];
        p.world(5.5, 2.5, 2.5, c);
        Gas2.Scene one = new Gas2.Scene("one", box, hull, c, kg);
        Fine f = new Fine(one.space(), cell, 101325, 101325 / (287 * 288.15), c);
        f.wind(one.space(), hull, go[0], go[1], go[2]);
        double[][] ref = one(one, f, kg, cell);
        // what the way through still air presses by itself is the drag, and that is the mod's: taken off both
        boolean drag = kg > 0 && v > 0;
        if (drag) { Fine g = new Fine(one.space(), cell, 101325, 101325 / (287 * 288.15), c); g.wind(one.space(), hull, go[0], go[1], go[2]); double[][] calm = one(one, g, 0, cell); for (int r = 0; r < READ.length; r++) for (int i = 2; i < 5; i++) ref[r][i] -= calm[r][i]; }
        // two: the sky stands, the hull goes; half of its way on either side of the middle
        Pose q = new Pose(new double[]{4.5, 2.5, 2.5}, new double[]{.5 - go[0] * .15, .5 - go[1] * .15, .5 - go[2] * .15}).turn(tilt, 0, 0, 1).moves(go[0], go[1], go[2]);
        Land mov = new Land("hull", Gas2.hull(), Gas2.HULL, q, true), sky = new Land("sky", air, new int[]{-12 - (way == 0 ? 4 : 0), -8 - (way == 1 ? 4 : 0), -8 - (way == 2 ? 4 : 0), 12 + (way == 0 ? 4 : 0), 8 + (way == 1 ? 4 : 0), 8 + (way == 2 ? 4 : 0)}, Pose.still(), false);
        q.world(5.5, 2.5, 2.5, c);
        boolean grids = a.length < 6;
        double[][] two;
        if (grids) two = two(new Gas2.Scene("two", sky, mov, c, kg), kg);
        else {
            // what a grid of a metre is worth by itself
            p.world(5.5, 2.5, 2.5, c);
            Fine g = new Fine(one.space(), 1, 101325, 101325 / (287 * 288.15), c), d = new Fine(one.space(), 1, 101325, 101325 / (287 * 288.15), c);
            g.wind(one.space(), hull, go[0], go[1], go[2]); d.wind(one.space(), hull, go[0], go[1], go[2]);
            two = one(one, g, kg, 1);
            if (drag) { double[][] calm = one(one, d, 0, 1); for (int r = 0; r < READ.length; r++) for (int i = 2; i < 5; i++) two[r][i] -= calm[r][i]; }
            Gas2.note = "ONE grid of 1 m";
        }
        if (grids && drag && !Grids.PASS) { String n = Gas2.note; double[][] calm = two(new Gas2.Scene("two", sky, mov, c, 0), 0); for (int r = 0; r < READ.length; r++) for (int i = 2; i < 5; i++) two[r][i] -= calm[r][i]; Gas2.note = n; }
        String[] name = {"gas in the hull, Pa", "gone out, kg", "push x", "push y", "push z"};
        double[] worst = new double[3];
        StringBuilder b = new StringBuilder();
        for (int r = 0; r < READ.length; r++) for (int i = 0; i < 5; i++) {
            double top = 0;
            for (double[] m : ref) for (int j = i < 2 ? i : 2; j < (i < 2 ? i + 1 : 5); j++) top = Math.max(top, Math.abs(m[j]));
            double e = top == 0 ? 0 : Math.abs(two[r][i] - ref[r][i]) / Math.max(Math.abs(ref[r][i]), .1 * top);
            worst[Math.min(i, 2)] = Math.max(worst[Math.min(i, 2)], e);
            b.append(String.format(Locale.ROOT, "   %3.0f ms %-20s %10.4g one frame %10.4g %6.1f %%%n", READ[r] * 1e3, name[i], two[r][i], ref[r][i], 100 * e));
        }
        System.out.printf(Locale.ROOT, "%s m/s along %s, %s deg, %s kg, against %.2f m: worst gas %.1f %%, gone out %.1f %%, push %.1f %%; %s%n%s", a[0], a[1], a[2], a[3], cell, 100 * worst[0], 100 * worst[1], 100 * worst[2], Gas2.note, Boolean.getBoolean("all") ? b : "");
    }

    static double[][] one(Gas2.Scene s, Fine f, double kg, double h) {
        if (kg > 0) f.give(s.space(), s.charge(), kg * Gas2.HEAT, kg);
        Gas2.Meter m = new Gas2.Meter(s, 1e-3);
        int[][] near = Gas2.near(f, s, m, h);
        double[][] out = new double[READ.length][];
        double now = 0, all = f.air.total(f.air.smoke);
        Space sp = s.space();
        for (int r = 0; r < READ.length; ) {
            double k = Math.min(Blown.step(now, 1) * h, READ[r] - now);
            if (now < .09 && kg > 0) f.air.burn(kg * Gas2.AFTER * Math.min(k, .09 - now) / .09);
            for (int g = 0; g < 12; g++) for (int i = 0; i < near[g].length; i++) if (near[g][i] >= 0) { int d = (int) m.faces[g][i][3]; m.net[d / 2] += (d % 2 == 0 ? -1 : 1) * f.air.over(near[g][i]) / 4 * k; }
            f.air.on(k, 1);
            now += k;
            if (now < READ[r] - 1e-9) continue;
            double p = 0, v = 0, in = 0;
            for (int c = 0; c < f.piece.length; c++) if (f.piece[c] >= 0 && sp.of[sp.land(f.who[c])] == s.craft()) { p += f.air.over(f.piece[c]); v++; in += f.air.smoke[f.piece[c]]; }
            out[r++] = new double[]{p / v, all - in, m.net[0], m.net[1], m.net[2]};
        }
        return out;
    }
    static double[][] two(Gas2.Scene s, double kg) {
        Grids g = new Grids(s.space(), 101325, 101325 / (287 * 288.15), s.charge());
        if (kg > 0) g.give(s.charge()[0], s.charge()[1], s.charge()[2], kg * Gas2.HEAT, kg);
        double had = g.air.total(g.air.energy), kg0 = g.air.total(g.air.mass), given = kg * Gas2.HEAT, all = g.air.total(g.air.smoke);
        Gas2.Meter m = new Gas2.Meter(s, 1e-3);
        double[][] out = new double[READ.length][];
        double now = 0, tick = 0, t0 = 0;
        int ticks = 0;
        long ns = 0;
        int[] who = new int[64]; double[] sh = new double[64];
        for (int r = 0; r < READ.length; ) {
            if (now >= tick - 1e-9) { if (ticks > 0) g.after(); g.make(TICK); ns += g.ns; tick += TICK; ticks++; }
            double k = Math.min(Math.min(Blown.step(now, 1), READ[r] - now), tick - now);
            if (now < .09 && kg > 0) g.air.burn(kg * Gas2.AFTER * Math.min(k, .09 - now) / .09);
            Land h = s.craft();
            int l = Arrays.asList(g.s.of).indexOf(h);
            for (int c = 0; c < h.holds.length; c++) if (h.wall(c)) for (int d = 0; d < 6; d++) { int n = g.pressing(l, c, d, 2, who, sh); double p = 0; for (int i = 0; i < n; i++) p += sh[i] * g.air.over(who[i]); double[] w = h.pose.out(Grids.D[d][0], Grids.D[d][1], Grids.D[d][2]); for (int i = 0; i < 3; i++) m.net[i] -= w[i] * p * k; }
            g.air.on(k, tick - now);
            now += k;
            if (now < READ[r] - 1e-9) continue;
            g.after(0);
            double[] q = Gas2.sums(g, s);
            // the measure is in the hull's axes in the one grid too
            double[] n = h.pose.in(m.net[0], m.net[1], m.net[2]);
            out[r++] = new double[]{q[0], all - q[2], n[0], n[1], n[2]};
        }
        Gas2.note = String.format(Locale.ROOT, "%d openings, %d between; made anew in %.2f ms; J missing %.0e of %s, kg %.0e; work on the hull's way %.0f J", g.links, g.between, ns / 1e6 / ticks, (g.air.total(g.air.energy) + g.air.total(g.air.motion) + g.air.outEnergy + g.air.work - g.air.newEnergy - had - g.air.burnt - (kg > 0 ? 0 : 0)) / Math.max(1e6, given), kg > 0 ? "what was given" : "1 MJ", (g.air.total(g.air.mass) + g.air.outMass - g.air.newMass - kg0) / kg0, g.air.work);
        return out;
    }
}
