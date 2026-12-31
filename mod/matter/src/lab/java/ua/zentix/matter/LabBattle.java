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
 * A battle that never pauses: small blasts round one place, 100 a minute, the wind on, the eye 60 m off. What the smoke of the minutes before costs the new one: the same last minutes are played twice at the game's pace, after {@code minutes} of battle and in clean air, on one card,
 * whose time is reckoned by the bricks as it was measured in a game ({@code card=.095} ms a brick a step, an RTX 3050 laptop) and answered by the game's own law ({@link MatterCost#next}). The minutes before go in long steps, for at the game's pace half an hour takes most of a day here; the whole takes an hour and a half.
 */
final class LabBattle {
    private LabBattle() {}

    /** Cells of the smoke after the battle, against those of the same minutes in clean air, at most. */
    private static final double WIDER = 1.25;
    /** And of a step's time: where the cells are the widest there are in both ({@link MatterCost#MOST}) their width says nothing. */
    private static final double DEARER = 1.25;

    /** A charge of 19 kg by what the log of a play says of 88 of them and 41 of 8 kg: 450 m² of soot, as much dust. */
    private static final Emitter BLAST = Emitter.steady(Amounts.heat(4e7).plus(Amounts.matter(450, 450, 60, 0)), 0, .4, Shape.ball(0, 2, 0, 3), Dust.EARTH, .5, 1);

    /** What was measured over the last seconds: bricks, those without matter, ms a step, cells times the setting's; and bricks by level. */
    private record Seen(double bricks, double bare, double step, double cells, double[] levels) {}

    /** {@code minutes=29 pace=60 dt=1 blasts=100 wide=100 wind=5.6 frame=28 card=.095 picture=4 tell=10 early=4}, the last the cells of the minutes before, times the setting's; {@code clean=0}: only after the battle; {@code facts=1}: what the bricks hold at the end. False: a law failed. */
    static boolean run(File out, Map<String, String> set) throws Exception {
        Seen after = play(out, set, f(set, "minutes", 29)), clean = f(set, "clean", 1) > 0 ? play(out, set, 0) : after;
        double wider = after.cells / clean.cells, dearer = after.step / clean.step; boolean good = wider <= WIDER && dearer <= DEARER;
        System.out.printf(Locale.ROOT, "battle: in clean air %.0f bricks (%.0f without matter) %s, %.1f ms a step, cells x%.2f; after %.0f minutes %.0f bricks (%.0f) %s, %.1f ms, cells x%.2f, %.2f times wider (%.2f at most) and %.2f times dearer (%.2f): %s%n", clean.bricks, clean.bare, levels(clean.levels), clean.step, clean.cells, f(set, "minutes", 29), after.bricks, after.bare, levels(after.levels), after.step, after.cells, wider, WIDER, dearer, DEARER, good ? "holds" : "FAILS");
        return good;
    }

    private static String levels(double[] n) { StringBuilder s = new StringBuilder("["); for (double v : n) s.append(s.length() > 1 ? ", " : "").append(Math.round(v)); return s.append(']').toString(); }

    private static Seen play(File out, Map<String, String> set, double minutes) throws Exception {
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 32); w.game = true; w.hills = (x, z) -> 0; MatterSettings m = MatterSettings.MEDIUM; MatterLab lab = new MatterLab(w, (int) f(set, "slots", m.bricks()), out); MatterEngine e = lab.engine;
        double wind = f(set, "wind", 5.6), gap = 60 / f(set, "blasts", 100), wide = f(set, "wide", 100), pace = f(set, "pace", 60), long_ = f(set, "dt", 1), frame = f(set, "frame", 28), card = f(set, "card", .095), picture = f(set, "picture", 4), tell = f(set, "tell", 10), told = 0;
        e.law.few = m.few(); e.law.windX = -(float) (wind * .7); e.law.windZ = (float) (wind * .7); e.eye(60, 6, 0); lab.upload();
        Random r = new Random(5); List<double[]> at = new ArrayList<>(); double coarser = minutes > 0 ? f(set, "early", MatterCost.MOST) : 1, aside = 1, sum = 0, end = 60 * minutes + pace, half = end - pace / 2; int n = 0; double bricks = 0, bare = 0, cells = 0; double[] by = new double[MatterGrid.LEVELS]; long t0 = System.nanoTime();
        for (double weighed = 0; e.time() < end - 1e-3; ) {
            double t = e.time(); boolean early = t < 60 * minutes - 1e-3; float dt = early ? (float) Math.min(long_, 60 * minutes - t) : .1f; e.law.finest = early ? 3 : 1; e.law.angle = (float) (m.angle() * coarser); e.cells = (float) coarser; e.dear = (float) aside;
            while (at.size() * gap < t + dt) at.add(new double[]{at.size() * gap, wide * r.nextGaussian() / 2, wide * r.nextGaussian() / 2});
            List<Release> now = new ArrayList<>(); for (int i = at.size() - 1; i >= 0 && t - at.get(i)[0] < 2; i--) { double[] a = at.get(i); Release q = Release.of(BLAST, a[1], 0, a[2], t - a[0], t - a[0] + dt); if (q != null) now.add(q.aged((float) Math.max(t - a[0], 0))); }
            e.step(dt, now); if (!now.isEmpty()) e.gave(false); if (e.handed() && !early) coarser = 1;
            if (!early && e.time() > weighed + .85) { double a = frame / 100 * card * e.bricksInUse(); double[] to = MatterCost.next(coarser, aside, e.asides(), e.spare(), a + picture, a, frame, m.budget()); coarser = to[0]; aside = to[1]; weighed = e.time(); }
            if (e.time() > half) { n++; bricks += e.bricksInUse(); for (Brick b : e.grid.at) if (b != null && b.empty) bare++; cells += coarser * Math.max(e.tight(), 1); sum += card * e.bricksInUse(); int[] l = e.bricksByLevel(); for (int i = 0; i < l.length; i++) by[i] += l[i]; }
            if (e.time() < told + (early ? 6 * tell : tell)) continue; told = e.time();
            System.out.printf(Locale.ROOT, "BATTLE %.1f min bricks %d (made %d) %s cells x%.2f tight %.2f aside %s, %.2f of the matter past 3 km; soot %.0f of %.0f missing %.2f%%, dust %.0f of %.0f missing %.2f%%, %.0f s%n", e.time() / 60, e.bricksInUse(), e.grid.births, Arrays.toString(e.bricksByLevel()), coarser, e.tight(), e.giving(), past(e, 3000), e.totals[0], e.gave[0], 100 * e.missing(0), e.totals[1], e.gave[1], 100 * e.missing(1), (System.nanoTime() - t0) / 1e9);
        }
        if (set.containsKey("facts")) facts(e); for (int i = 0; i < by.length; i++) by[i] /= n; e.close(); return new Seen(bricks / n, bare / n, sum / n, cells / n, by);
    }

    /** Share of the soot and fine dust in bricks whose middle is farther than {@code m} from the eye. */
    private static double past(MatterEngine e, double m) {
        double all = 0, far = 0; for (Brick b : e.grid.at) if (b != null) { double s = MatterGrid.ACROSS[b.level] * 16, held = b.soot + b.dust; all += held; if (Math.hypot((b.x + .5) * s - eye(e, 0), (b.z + .5) * s - eye(e, 2)) > m) far += held; } return far / Math.max(all, 1e-9);
    }

    /** By level: bricks, those wholly covered by finer ones, those without matter; soot and dust in their own cells; by the distance from the eye of their near side. */
    private static void facts(MatterEngine e) {
        double all = 0; for (Brick b : e.grid.at) if (b != null) all += b.soot + b.dust;
        for (int l = 0; l < e.grid.deep; l++) {
            int n = 0, over = 0, none = 0, parents = 0, claimed = 0, idle = 0, even = 0; double held = 0; int[] far = new int[6];
            for (Brick b : e.grid.levels.get(l)) {
                n++; int up = l == 0 ? 1 : MatterGrid.ratioUp(l - 1); if (b.kids == (up == 2 ? 8 : 4)) over++; else if (b.kids > 0) parents++; if (b.empty && b.kids == 0) none++; if (b.claimed) claimed++; if (b.idle > 0) idle++; if (b.smooth > 0) even++; held += b.soot + b.dust;
                float s = MatterGrid.ACROSS[l] * 16, dx = Math.max(Math.max(b.x * s - eye(e, 0), eye(e, 0) - b.x * s - s), 0), dz = Math.max(Math.max(b.z * s - eye(e, 2), eye(e, 2) - b.z * s - s), 0); double d = Math.hypot(dx, dz); far[d < 1 ? 0 : d < 200 ? 1 : d < 800 ? 2 : d < 3000 ? 3 : d < 6000 ? 4 : 5]++;
            }
            System.out.printf(Locale.ROOT, "facts level %d: bricks %d, covered %d, partly %d, leaves without matter %d, claimed %d, idle %d, even %d; holds %.3f of all; over the eye %d, to 200 m %d, 800 m %d, 3 km %d, 6 km %d, past %d%n", l, n, over, parents, none, claimed, idle, even, held / all, far[0], far[1], far[2], far[3], far[4], far[5]);
        }
    }

    private static float eye(MatterEngine e, int k) { float[] at = new float[3]; e.eyeAt(at); return at[k]; }

    private static double f(Map<String, String> set, String key, double or) { return set.containsKey(key) ? Double.parseDouble(set.get(key)) : or; }
}
