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
 * A long play: clouds of hot smoke and dust one after another over some hundred metres, fires between them, the wind on, then quiet, then one blast near the eye. What was old has to be gone: the matter in the air comes down
 * in the quiet and the store is no longer short, the account of the matter closes, and the late blast has the cells it has in clean air. In long steps and cells of 4 m and up, for at the game's pace an hour takes a day here: it says what holds the bricks, nothing
 * of a cloud's shape.
 */
final class LabHour {
    private LabHour() {}

    /** What is left of the matter in the air after ten quiet minutes, at most: the wind has taken what came last a third of the way to where nothing is seen any more, and what came before that is gone (est.; .43 measured). */
    private static final double STAYS = .6;
    /** How short of bricks the store may still be then: the cells are so many times wider than the setting's (est.; 1.7 measured, 64 where nothing leaves). Not how many bricks are held: what is free goes to finer cells of what is left. */
    private static final double SHORT = 2;
    /** How much wider the cells of the late blast may be than in clean air, and the share of what was given that the account may miss. */
    private static final double WIDER = 1.25, LOST = .01;

    private static final Emitter LATE = Emitter.steady(Amounts.heat(1.3e7).plus(Amounts.matter(1200, 3000, 400, 0)), 0, .5, Shape.ball(0, 4, 0, 4), Dust.GREY, .9, 3);

    /** {@code minutes=60 quiet=10 gap=30 dt=2 finest=3 wind=5.4 tell=60 save=<file>}; {@code haze=20}: the smoke of the hours before is there within its first steps, drifted so many km off and half as wide, as an evening's log had it; {@code rays=1}: what the eye sees. False: a law failed. */
    static boolean run(File out, Map<String, String> set) throws Exception {
        MatterLab lab = lab(out, set); double clean = late(lab.engine, new ArrayList<>()); lab.engine.close(); lab = lab(out, set); MatterEngine e = lab.engine;
        double minutes = f(set, "minutes", 60), quiet = f(set, "quiet", 10), gap = f(set, "gap", 30); float dt = (float) f(set, "dt", 2); Random r = new Random(5); List<double[]> at = new ArrayList<>();
        // by the log of an evening's play: 40 000 m² of soot and 70 000 of dust a minute
        Emitter cloud = Emitter.steady(Amounts.heat(1.3e8).plus(Amounts.matter(12000 * gap / 30, 30000 * gap / 30, 4000 * gap / 30, 0)), 0, 4, Shape.ball(0, 14, 0, 14), Dust.GREY, .9, 3), fire = Emitter.steady(Amounts.heat(2e8).plus(Amounts.matter(8000 * gap / 30, 2000 * gap / 30, 0, 0)), 4, 240, Shape.ball(0, 5, 0, 6), Dust.GREY, .5, 1);
        long t0 = System.nanoTime(); double told = 0, most = 0, haze = f(set, "haze", 0), tell = f(set, "tell", 60), high = 0, play = 60 * minutes; int hazed = 0; List<String> fails = new ArrayList<>();
        while (e.time() < play + 60 * quiet) {
            double t = e.time(); if (t < 60 * minutes && t >= at.size() * gap) at.add(new double[]{t, 600 * (r.nextDouble() - .5), 600 * (r.nextDouble() - .5)});
            List<Release> now = new ArrayList<>();
            for (double[] a : at) for (Emitter o : List.of(cloud, fire)) { Release q = t - a[0] > 250 ? null : Release.of(o, a[1], 0, a[2], t - a[0], t - a[0] + dt); if (q != null) now.add(o == fire ? q.aged() : q.aged((float) (t - a[0]))); }
            for (int k = 0; k < 8 && hazed < haze * haze / 2; k++, hazed++) { play = Math.max(play, t + dt); now.add(new Release(-500 - 1000 * (hazed / (int) (haze / 2)), 250, 1000 * (hazed % (int) (haze / 2) - (int) (haze / 4)), Shape.disc(0, 0, 0, 700, 250), Amounts.matter(3.3e6 / (haze * haze / 2), 5.7e6 / (haze * haze / 2), 0, 0), .6f, hazed, Dust.GREY, true).aged()); }
            e.step(dt, now); if (!now.isEmpty()) e.gave(false); most = Math.max(most, e.tight()); high = Math.max(high, e.totals[0] + e.totals[1]);
            if (e.time() < told + tell) continue;
            told = e.time(); tell(e, most, t0); if (set.containsKey("rays")) System.out.println("  " + LabSight.of(e)); most = 0;
        }
        double left = (e.totals[0] + e.totals[1]) / high, held = (double) e.bricksInUse() / e.grid.slots, tight = e.shortage(); if (set.containsKey("save")) LabState.save(e, "mushroom@0:0:" + e.time(), new File(set.get("save")));
        double miss = Math.max(Math.abs(e.missing(0)), Math.abs(e.missing(1))), now = late(e, new ArrayList<>());
        System.out.printf(Locale.ROOT, "hour: after %.0f quiet minutes %.3f of the most matter there was is in the air (%.2f at most), %.2f of the store is held in cells %.2f times wider than the setting's (%.2f), %.4f of all is not in the account (%.2f); a late blast has cells of %.2f m, %.2f in clean air (%.2f times at most)%n", quiet, left, STAYS, held, tight, SHORT, miss, LOST, now, clean, WIDER);
        if (left > STAYS) fails.add("the old does not leave the air"); if (tight > SHORT) fails.add("the old does not leave the store"); if (!(miss <= LOST)) fails.add("the account does not close"); if (!(now > 0 && now <= WIDER * clean)) fails.add("the late blast has coarse cells");
        System.out.println("hour: " + (fails.isEmpty() ? "holds" : "FAILS: " + String.join(", ", fails))); e.close(); return fails.isEmpty();
    }

    private static MatterLab lab(File out, Map<String, String> set) throws Exception {
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 32); w.game = true; w.hills = (x, z) -> 0;
        MatterSettings m = MatterSettings.MEDIUM; MatterLab lab = new MatterLab(w, (int) f(set, "slots", m.bricks()), out); MatterEngine e = lab.engine; e.law.few = m.few(); e.law.angle = m.angle(); e.law.finest = (int) f(set, "finest", 3);
        e.law.windX = -(float) f(set, "wind", 5.4); e.law.windZ = 1; e.eye(0, 6, 200); lab.upload(); return lab;
    }

    /** A blast 60 m before the eye, in the cells of the setting: the width of the cells its matter is in after a second, by what each holds, m. */
    private static double late(MatterEngine e, List<Release> now) {
        e.law.finest = 0; e.eye(0, 6, 60); double begun = e.time();
        while (e.time() < begun + 1) { now.clear(); double t = e.time() - begun; Release r = Release.of(LATE, 0, 0, 0, t, t + .1); if (r != null) now.add(r.aged((float) t)); e.step(.1f, now); if (!now.isEmpty()) e.gave(false); }
        double sum = 0, wide = 0; for (Brick b : e.grid.at) if (b != null && b.kids < 8) { double h = MatterGrid.ACROSS[b.level], x = (b.x + .5) * 16 * h, z = (b.z + .5) * 16 * h; if (Math.max(Math.abs(x), Math.abs(z)) > 24 + 8 * h) continue; double m = b.soot + b.dust; sum += m; wide += m * h; }
        return wide / Math.max(sum, 1e-9);
    }

    private static void tell(MatterEngine e, double most, long t0) {
        System.out.printf(Locale.ROOT, "HOUR %.1f min bricks %d %s tight %.2f most %.2f refused %d; soot %.0f of %.0f settled %.0f dispersed %.0f strayed %.0f missing %.2f%%; dust %.0f of %.0f settled %.0f dispersed %.0f strayed %.0f missing %.2f%%; height %.0f m, %.0f s%n", e.time() / 60, e.bricksInUse(), Arrays.toString(e.bricksByLevel()), e.tight(), most, e.grid.refused,
                e.totals[0], e.gave[0], e.settled[0], e.dispersed(0), e.strayed[0], 100 * e.missing(0), e.totals[1], e.gave[1], e.settled[1], e.dispersed(1), e.strayed[1], 100 * e.missing(1), e.height, (System.nanoTime() - t0) / 1e9);
    }

    private static double f(Map<String, String> set, String key, double or) { return set.containsKey(key) ? Double.parseDouble(set.get(key)) : or; }
}
