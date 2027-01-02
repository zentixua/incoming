package ua.zentix.destruction.law;

import java.util.*;

/** What a craft of 500 blocks asks of a tick while the air round it is worked: {@link Airs#make}, all of it, with its pose new each tick; and what a step of the air between the lands costs beside the boxes' own. */
final class Cost {
    /** 13 x 8 x 8, a deck inside, two doors: 498 blocks. */
    static Town ship() { Town t = new Town(); t.ground = Stuff.AIR; return t.box(0, 0, 0, 12, 7, 7, Stuffs.BOARDS).box(1, 1, 1, 11, 6, 6, Stuff.AIR).box(1, 4, 1, 11, 4, 6, Stuffs.BOARDS).box(0, 1, 3, 0, 2, 3, Stuff.AIR).box(12, 5, 3, 12, 6, 3, Stuff.AIR); }
    public static void main(String[] args) {
        for (double speed : new double[]{0, 1, 20}) {
            Stance at = new Stance(new double[]{6.5, 4, 4}, new double[]{14, 10, 14}).turn(33, .2, 1, .4).moves(speed * .6, 0, speed * .8);
            at.spin[1] = speed > 0 ? .5 : 0;
            Town sky = new Town();
            Land ship = new Land("ship", ship(), new int[]{0, 0, 0, 12, 7, 7}, at, true), world = new Land("world", sky, new int[]{0, 0, 0, 27, 21, 27}, Stance.still(), false);
            Airs a = new Airs(new Space(ship, world), new int[][]{null, {0, 0, 0, 28, 22, 28}}, new double[]{3, 5, 3}, .05);
            a.give(a.whose(14, 12, 14), a.ownerLand(), 1e6, .2);
            a.tau = .05 * 2e-3;
            long[] t = new long[2];
            double most = 0;
            int ticks = 0, back = 0;
            Stance p = at;
            for (int i = 0; i < 260; i++) {
                a.on(.05);
                // to and fro, so that it stays in the box
                p = p.later(.05);
                if (Math.abs(p.at[0] - 14) > 4 || Math.abs(p.at[2] - 14) > 4) { Stance r = p.later(0); double d = p.at[0] > 14 ? -1 : 1; r.moves(d * speed * .6, 0, d * speed * .8); p = r; }
                long ns = System.nanoTime();
                a.over(new Stance[]{p, Stance.still()});
                a.make(.05);
                ns = System.nanoTime() - ns;
                if (i < 130) continue;
                t[0] += ns; ticks++; most = Math.max(most, ns / 1e6);
            }
            long ns = System.nanoTime(), steps = a.steps;
            for (int i = 0; i < 200; i++) { a.left = .05; a.on(1e-3); }
            ns = System.nanoTime() - ns;
            if (Airs.PROBE) System.out.println(Airs.probe());
            System.out.printf(Locale.ROOT, "%2.0f m/s: %.3f ms a tick in the mean, %.2f at most; %d pieces, %d openings, %d of them doors, %d looks; a step %.3f ms with its boxes; J %.3g, lost %.1e%n", speed, t[0] / 1e6 / ticks, most, a.n, a.k, a.doors, a.looked / 260, ns / 1e6 / (a.steps - steps), a.energy(), a.lost);
        }
    }
}
