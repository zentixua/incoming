package ua.zentix.matter;

import ua.zentix.incoming.nuclear.model.CloudModel;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Shape;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A detonation's cloud by the flow alone, {@code size} times smaller than life: heat falls by its fourth power, the time stays. */
final class LabMushroom {
    private LabMushroom() {}

    static void run(File out, Map<String, String> set) throws Exception {
        float kt = LabScenes.f(set, "kt", 15), size = LabScenes.f(set, "size", .125f), hob = LabScenes.f(set, "hob", 0) * size, dt = LabScenes.f(set, "dt", .1f), end = LabScenes.f(set, "end", 120);
        double r = FireballModel.maxRadius(kt, hob == 0) * size, top = (hob / size + CloudModel.stabilizedTop(kt)) * size, k = LabScenes.f(set, "heat", 1);
        // Morton, Taylor and Turner: a thermal in stable air stops at 2.66 F^1/4 N^-1/2
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 32); w.ground = Dust.EARTH; MatterLab lab = new MatterLab(w, (int) LabScenes.f(set, "slots", 256), out); MatterEngine e = lab.engine;
        e.law.windX = LabScenes.f(set, "wind", 0); e.law.stable = LabScenes.f(set, "stable", e.law.stable); e.law.angle = LabScenes.f(set, "angle", .011f); e.law.finest = (int) LabScenes.f(set, "finest", 4);
        double heat = k * Math.pow(top / 2.66, 4) * e.law.stable; float far = (float) (top * LabScenes.f(set, "far", 1.6f));
        System.out.printf(Locale.ROOT, "ball %.0f m, top wanted %.0f m, heat %.3g m4/s2, middle b %.1f m/s2%n", r, top, heat, heat / (4.19 * r * r * r));
        e.eye(0, 2, -far);
        String[] shots = set.getOrDefault("shots", "3,6,12,20,30,45,60,90,120,180,240,300").split(","); int shot = 0, n = 0; long t0 = System.nanoTime();
        double area = 4 * Math.PI * r * r * LabScenes.f(set, "deep", 12), dust = LabScenes.f(set, "dust", 1.5f), reach = LabScenes.f(set, "reach", 6) * r;
        while (e.time() < end) {
            List<Release> now = new ArrayList<>(); float t = e.time(), warm = LabScenes.f(set, "over", 1);
            if (t < warm - 1e-3) now.add(new Release(0, (float) Math.max(hob, r * .6), 0, Shape.ball(0, 0, 0, r), new Amounts(0, area * .3 * dt / warm, 0, area * dt / warm, 0, heat * dt / warm, 0, 0, 0, 0, 0), .5f, 7, Dust.EARTH, false));
            // the wave's dust round zero, what the air drawn in takes up
            if (t < 2 - 1e-3) now.add(new Release(0, 0, 0, Shape.disc(0, 0, 0, reach, r * .35), new Amounts(0, Math.PI * reach * reach * dust * dt / 2, 0, 0, 0, 0, 0, 0, 0, 0, 0), .6f, 9, Dust.EARTH, false));
            e.step(dt, now); n++;
            if (n % 20 == 0) {
                double[] h = e.held(); double m = Math.max(h[0] + h[1] + h[4], 1e-9), y = h[10] / Math.max(h[0] + h[1], 1e-9);
                lab.log(String.format(Locale.ROOT, "law top %.0f mist %.0f middle %.0f tight %.2f %.0fs", CloudModel.top(e.time(), hob / size, kt, hob == 0) * size, h[4], y, e.tight(), (System.nanoTime() - t0) / 1e9));
            }
            if (shot < shots.length && e.time() >= Float.parseFloat(shots[shot]) - 1e-3) {
                shot++; lab.frames = 6; float up = (float) Math.max(top * .45, 10); lab.shoot(0, 2, -far, 0, up, 0, 50); lab.save("mushroom", 4);
            }
        }
    }
}
