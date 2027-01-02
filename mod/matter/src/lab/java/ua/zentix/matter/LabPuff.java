package ua.zentix.matter;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Shape;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One cloud in the wind over open land: how wide it grows and how long it can be seen, beside the spread of plumes as measured (Briggs 1973, neutral air over a town and over open land). */
final class LabPuff {
    private LabPuff() {}

    /** {@code minutes=10 dt=1 finest=2 wind=5.4 heat=0 up=40 tell=60}. */
    static boolean run(File out, Map<String, String> set) throws Exception {
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 32); w.game = true; w.hills = (x, z) -> 0; MatterSettings m = MatterSettings.MEDIUM; MatterLab lab = new MatterLab(w, m.bricks(), out); MatterEngine e = lab.engine;
        e.law.few = m.few(); e.law.angle = m.angle(); e.law.finest = (int) f(set, "finest", 2); e.law.windX = -(float) f(set, "wind", 5.4); e.law.windZ = 0; e.eye(0, 6, 200); e.air[0] = (float) f(set, "air", 4.9e-5); lab.upload();
        Emitter o = Emitter.steady(Amounts.heat(f(set, "heat", 0)).plus(Amounts.matter(12000, 30000, 0, 0)), 0, 2, Shape.ball(0, f(set, "up", 40), 0, 14), Dust.GREY, .3, 3); float dt = (float) f(set, "dt", 1); double told = 0, tell = f(set, "tell", 60); long t0 = System.nanoTime();
        while (e.time() < 60 * f(set, "minutes", 10)) {
            Release r = Release.of(o, 0, 0, 0, e.time(), e.time() + dt); e.step(dt, r == null ? List.of() : List.of(r)); if (r != null) e.gave(false); if (e.time() < told + tell) continue; told = e.time();
            double[] h = LabReads.held(e, null); double all = h[0] + h[1], x = h[11] / all, y = h[10] / all, z = h[12] / all, wide = Math.sqrt(Math.max(h[13] / all - x * x - z * z, 0) / 2), tall = Math.sqrt(Math.max(h[14] / all - y * y, 0)), way = Math.hypot(x, z);
            System.out.printf(Locale.ROOT, "PUFF %.0f s bricks %d %s at %.0f m, %.0f up; spread %.0f across, %.0f up; Briggs town %.0f/%.0f, open %.0f/%.0f; in the air %.3f settled %.3f dispersed %.3f missing %.4f; %s; %.0f s%n", told, e.bricksInUse(), Arrays.toString(e.bricksByLevel()), way, y, wide, tall,
                    .16 * way / Math.sqrt(1 + .0004 * way), .14 * way / Math.sqrt(1 + .0003 * way), .08 * way / Math.sqrt(1 + .0001 * way), .06 * way / Math.sqrt(1 + .0015 * way), all / (e.givenThen + e.dustThen), (e.settled[0] + e.settled[1]) / (e.givenThen + e.dustThen), (e.dispersed(0) + e.dispersed(1)) / (e.givenThen + e.dustThen), e.missing(1), LabSight.of(e), (System.nanoTime() - t0) / 1e9);
        }
        e.close(); return true;
    }

    private static double f(Map<String, String> set, String key, double or) { return set.containsKey(key) ? Double.parseDouble(set.get(key)) : or; }
}
