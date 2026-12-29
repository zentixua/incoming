package ua.zentix.matter;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Shape;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * A long play: clouds of hot smoke and dust one after another over some hundred metres, fires between them, the wind on, then quiet. The store of bricks must not fill with old haze: the coarsest cells there are take it, and new smoke has
 * cells of its own at any hour. In long steps and cells of 4 m and up, for at the game's pace an hour takes a day here: it says what holds the bricks, nothing of a cloud's shape.
 */
final class LabHour {
    private LabHour() {}

    /** {@code minutes=60 quiet=10 gap=30 dt=2 finest=3 wind=5.4 tell=60 save=<file>}; {@code haze=20}: the smoke of the hours before is there within its first steps, drifted so many km off and half as wide, as an evening's log had it. False: the store stayed full. */
    static boolean run(File out, Map<String, String> set) throws Exception {
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 32); w.game = true; w.hills = (x, z) -> 0;
        MatterSettings m = MatterSettings.MEDIUM; MatterLab lab = new MatterLab(w, (int) f(set, "slots", m.bricks()), out); MatterEngine e = lab.engine; e.law.few = m.few(); e.law.angle = m.angle(); e.law.finest = (int) f(set, "finest", 3);
        e.law.windX = -(float) f(set, "wind", 5.4); e.law.windZ = 1; e.eye(0, 6, 200); lab.upload(); e.air[0] = (float) f(set, "air", 1.2e-4);
        double minutes = f(set, "minutes", 60), quiet = f(set, "quiet", 10), gap = f(set, "gap", 30); float dt = (float) f(set, "dt", 2); Random r = new Random(5); List<double[]> at = new ArrayList<>();
        // by the log of an evening's play: 40 000 m² of soot and 70 000 of dust a minute
        Emitter cloud = Emitter.steady(Amounts.heat(1.3e8).plus(Amounts.matter(12000 * gap / 30, 30000 * gap / 30, 4000 * gap / 30, 0)), 0, 4, Shape.ball(0, 14, 0, 14), Dust.GREY, .9, 3), fire = Emitter.steady(Amounts.heat(2e8).plus(Amounts.matter(8000 * gap / 30, 2000 * gap / 30, 0, 0)), 4, 240, Shape.ball(0, 5, 0, 6), Dust.GREY, .5, 1);
        long t0 = System.nanoTime(); double told = 0, most = 0; int full = 0, hazed = 0; double haze = f(set, "haze", 0), tell = f(set, "tell", 60);
        while (e.time() < 60 * (minutes + quiet)) {
            double t = e.time(); if (t < 60 * minutes && t >= at.size() * gap) at.add(new double[]{t, 600 * (r.nextDouble() - .5), 600 * (r.nextDouble() - .5)});
            List<Release> now = new ArrayList<>();
            for (double[] a : at) for (Emitter o : List.of(cloud, fire)) { Release q = t - a[0] > 250 ? null : Release.of(o, a[1], 0, a[2], t - a[0], t - a[0] + dt); if (q != null) now.add(o == fire ? q.aged() : q.aged((float) (t - a[0]))); }
            for (int k = 0; k < 8 && hazed < haze * haze / 2; k++, hazed++) now.add(new Release(-500 - 1000 * (hazed / (int) (haze / 2)), 250, 1000 * (hazed % (int) (haze / 2) - (int) (haze / 4)), Shape.disc(0, 0, 0, 700, 250), Amounts.matter(3.3e6 / (haze * haze / 2), 5.7e6 / (haze * haze / 2), 0, 0), .6f, hazed, Dust.GREY, true).aged());
            e.step(dt, now); if (e.tight() > 16) full++; most = Math.max(most, e.tight());
            if (e.time() < told + tell) continue;
            told = e.time(); System.out.printf(Locale.ROOT, "HOUR %.1f min bricks %d %s tight %.2f most %.2f refused %d; soot %.0f of %.0f settled %.0f dispersed %.0f strayed %.0f missing %.2f%%; dust %.0f of %.0f settled %.0f dispersed %.0f strayed %.0f missing %.2f%%; height %.0f m, %.0f s%n", told / 60, e.bricksInUse(), Arrays.toString(e.bricksByLevel()), e.tight(), most, e.grid.refused,
                    e.totals[0], e.givenThen, e.settled[0], e.dispersed(0), e.strayed[0], 100 * e.missing(0), e.totals[1], e.dustThen, e.settled[1], e.dispersed(1), e.strayed[1], 100 * e.missing(1), e.height, (System.nanoTime() - t0) / 1e9); if (set.containsKey("rays")) System.out.println("  " + LabSight.of(e)); most = 0;
        }
        if (set.containsKey("save")) LabState.save(e, "mushroom@0:0:" + e.time(), new File(set.get("save")));
        System.out.printf(Locale.ROOT, "hour: %s%n", full == 0 ? "holds" : "FAILS, cells over sixteen times coarser in " + full + " steps"); e.close(); return full == 0;
    }

    private static double f(Map<String, String> set, String key, double or) { return set.containsKey(key) ? Double.parseDouble(set.get(key)) : or; }
}
