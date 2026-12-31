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

/**
 * The account of matter where little of it is in the air and where the eye goes away: {@code only=chimney}, a small fire in the wind for minutes, the eye still; {@code only=leap}, clouds, then the eye 8 km off and home; {@code only=risen}, the land under a cloud turns out {@code ground=80} m high, as where it was only guessed. Fails where the account misses over {@code lost=.01}
 * of the soot or of the fine dust, from a third of the time on: under a square metre in the air the account's own rounding is as much. The chimney fails too where its soot and dust, born together, drift apart. {@code balance=1}: which pass and which brick it was.
 */
final class LabAccount {
    private LabAccount() {}

    /** {@code minutes=3 dt=.1 finest=1 slots=200 wind=5.6 angle=.011 far=8000 after=40 rate=1 tell=10}; {@code rate=.02}: so weak a fire that its smoke is as thin after a minute as a player's fires' after ten. */
    static boolean run(File out, Map<String, String> set) throws Exception {
        boolean good = true; for (String s : set.getOrDefault("only", "chimney,leap,risen").split(",")) good &= one(out, set, s); return good;
    }

    private static boolean one(File out, Map<String, String> set, String only) throws Exception {
        boolean leap = !only.equals("chimney"), risen = only.equals("risen"), raised = false;
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 96); w.game = true;  MatterSettings m = MatterSettings.MEDIUM; MatterLab lab = new MatterLab(w, (int) f(set, "slots", 200), out); MatterEngine e = lab.engine;
        double wind = f(set, "wind", 5.6), tell = f(set, "tell", 10), end = leap ? f(set, "minutes", 1) * 60 : f(set, "minutes", 3) * 60, stop = leap ? end + f(set, "after", 40) : end, told = 0, worst = 0; float dt = (float) f(set, "dt", .1);
        e.law.few = m.few(); e.law.angle = (float) f(set, "angle", m.angle()); e.law.finest = (int) f(set, "finest", 1); e.law.windX = -(float) (wind * .7); e.law.windZ = (float) (wind * .7); e.eye(60, 6, 0); lab.upload();
        // what a player's log says of a few small fires: 6.6 m² of soot a second and 1.5 of fine dust
        Emitter fire = Emitter.steady(Amounts.heat(3e5 * 600).plus(Amounts.matter(6.6 * 600 * f(set, "rate", 1), 1.5 * 600 * f(set, "rate", 1), 0, 0)), 0, 600, Shape.ball(0, 1, 0, 1), Dust.GREY, .5, 1), cloud = Emitter.steady(Amounts.heat(4e7).plus(Amounts.matter(4500, 4500, 600, 0)), 0, .4, Shape.ball(0, 3, 0, 4), Dust.EARTH, .5, 2);
        Balance balance = set.containsKey("balance") ? new Balance(e) : null; long t0 = System.nanoTime();
        while (e.time() < stop - 1e-3) {
            double t = e.time(); if (risen) { if (t >= end && !raised) { raised = true; w.box(-64, 0, -64, 64, (int) f(set, "ground", 80), 64, 1); w.changed(0); } } else if (leap && t >= end) e.eye(t < (end + stop) / 2 ? (float) f(set, "far", 8000) : 60, 6, 0);
            List<Release> now = new ArrayList<>(); if (!leap) now.add(Release.of(fire, 0, 0, 0, t, t + dt)); else for (int k = 0; k < 6; k++) { Release r = Release.of(cloud, 20 * (k % 3) - 20, 0, 12 * (k / 3), t - 10 * k, t - 10 * k + dt); if (r != null && t < end) now.add(r); }
            now.removeIf(java.util.Objects::isNull); e.step(dt, now); if (!now.isEmpty()) e.gave(false); if (e.time() > stop / 3) worst = Math.max(worst, Math.max(Math.abs(e.missing(0)), Math.abs(e.missing(1))));
            if (e.time() < told + tell) continue; told = e.time();
            System.out.printf(Locale.ROOT, "ACCOUNT %s %.0f s bricks %d %s; soot %.2f of %.2f settled %.2f dispersed %.2f strayed %.2f missing %.2f%%, dust %.2f of %.2f settled %.2f dispersed %.2f strayed %.2f missing %.2f%%, %.0f s%n", only, e.time(), e.bricksInUse(), Arrays.toString(e.bricksByLevel()),
                    e.totals[0], e.gave[0], e.settled[0], e.dispersed[0], e.dispersed(0) - e.dispersed[0], 100 * e.missing(0), e.totals[1], e.gave[1], e.settled[1], e.dispersed[1], e.dispersed(1) - e.dispersed[1], 100 * e.missing(1), (System.nanoTime() - t0) / 1e9);
            if (balance != null) balance.print(String.format(Locale.ROOT, "%.0f s", e.time()), 6);
        }
        double lost = f(set, "lost", .01), apart = only.equals("chimney") ? apart(e) : 0, most = f(set, "apart", .02); boolean good = worst <= lost && apart <= most && e.broken == 0;
        System.out.printf(Locale.ROOT, "account %s: %.4f of the matter is not in it at worst (%.2f at most), soot and dust of one fire are %.3f of their way apart (%.2f): %s%n", only, worst, lost, apart, most, good ? "holds" : "FAILS");
        if (balance != null) balance.close(); e.close(); return good;
    }

    /** How far the middles of the soot and of the fine dust in the air are from each other, by their way from the fire: one air carries both. */
    private static double apart(MatterEngine e) {
        double[] x = new double[2], z = new double[2], all = new double[2];
        for (Brick b : e.grid.at) if (b != null) { double s = MatterGrid.ACROSS[b.level] * 16; double[] m = {b.soot, b.dust}; for (int k = 0; k < 2; k++) { all[k] += m[k]; x[k] += m[k] * (b.x + .5) * s; z[k] += m[k] * (b.z + .5) * s; } }
        for (int k = 0; k < 2; k++) { x[k] /= all[k]; z[k] /= all[k]; } return Math.hypot(x[0] - x[1], z[0] - z[1]) / Math.hypot(x[0], z[0]);
    }

    private static double f(Map<String, String> set, String key, double or) { return set.containsKey(key) ? Double.parseDouble(set.get(key)) : or; }
}
