package ua.zentix.matter;

import ua.zentix.incoming.client.matter.source.Mushroom;
import ua.zentix.incoming.nuclear.model.CloudModel;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Shape;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A detonation's cloud, {@code size} times smaller than life: heat falls by its fourth power, the time and the air's stability stay, so the flow is alike. */
final class LabMushroom {
    private LabMushroom() {}

    private static Release small(Release r, double k) {
        Shape s = r.shape(); Amounts a = r.amounts(); double q = k * k, h = q * q;
        return new Release((float) (r.x() * k), (float) (r.y() * k), (float) (r.z() * k), new Shape(s.kind(), s.x() * k, s.y() * k, s.z() * k, s.ax() * k, s.ay() * k, s.az() * k, s.radius() * k, s.inner() * k, s.height() * k),
                new Amounts(a.soot() * q, a.fine() * q, a.coarse() * q, a.mist() * q, a.grains() * q, a.heat() * h, a.gas() * k * q, a.pushX() * h, a.pushY() * h, a.pushZ() * h, a.outward() * h), r.uneven(), r.seed(), r.dust(), r.roofed());
    }

    static void run(File out, Map<String, String> set) throws Exception {
        float kt = LabScenes.f(set, "kt", 15), size = LabScenes.f(set, "size", .125f), hob = LabScenes.f(set, "hob", 0), dt = LabScenes.f(set, "dt", .1f), end = LabScenes.f(set, "end", 120);
        boolean surface = hob == 0; double r = FireballModel.maxRadius(kt, surface), top = (hob + CloudModel.stabilizedTop(kt)) * size;
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 32); w.ground = Dust.EARTH; w.hills = (x, z) -> 0; MatterLab lab = new MatterLab(w, (int) LabScenes.f(set, "slots", 256), out); MatterEngine e = lab.engine;
        e.law.windX = LabScenes.f(set, "wind", 0); e.law.stable = LabScenes.f(set, "stable", e.law.stable); e.law.angle = LabScenes.f(set, "angle", .011f); e.law.finest = (int) LabScenes.f(set, "finest", 4);
        List<Emitter> lift = Mushroom.lift(kt, hob, surface, e.law.stable, LabScenes.f(set, "core", 1), LabScenes.f(set, "wide", 1), LabScenes.f(set, "heat", 1));
        float far = (float) (top * LabScenes.f(set, "far", 1.6f)); System.out.printf(Locale.ROOT, "ball %.0f m, top wanted %.0f m, lift %.3g m4/s2 at life size%n", r * size, top, lift.stream().mapToDouble(x -> x.total().heat()).sum());
        e.vast = top > 2000; e.eye(0, 2, -far);
        String[] shots = set.getOrDefault("shots", "3,6,12,20,30,45,60,90,120,180,240,300").split(","); int shot = 0, n = 0; long t0 = System.nanoTime();
        double area = 4 * Math.PI * r * r * LabScenes.f(set, "deep", 12), dust = LabScenes.f(set, "dust", 1.5f), reach = LabScenes.f(set, "reach", 6) * r;
        while (e.time() < end) {
            List<Release> now = new ArrayList<>(); float t = e.time();
            if (t < 1 - 1e-3) now.add(small(new Release(0, (float) Math.max(hob, r * .6), 0, Shape.ball(0, 0, 0, r), new Amounts(0, area * .3 * dt, 0, area * dt, 0, 0, 0, 0, 0, 0, 0), .5f, 7, Dust.EARTH, false), size));
            // the wave's dust round zero, what the air drawn in takes up
            if (t < 2 - 1e-3) now.add(small(new Release(0, 0, 0, Shape.disc(0, 0, 0, reach, r * .35), new Amounts(0, Math.PI * reach * reach * dust * dt / 2, 0, 0, 0, 0, 0, 0, 0, 0, 0), .6f, 9, Dust.EARTH, false), size));
            for (Emitter o : lift) { Release l = Release.of(o, 0, 0, 0, t, t + dt); if (l != null) now.add(small(l, size)); }
            e.step(dt, now); n++;
            if (n % 40 == 0) lab.log(String.format(Locale.ROOT, "tight %.2f %.0fs", e.tight(), (System.nanoTime() - t0) / 1e9));
            if (shot < shots.length && e.time() >= Float.parseFloat(shots[shot]) - 1e-3) {
                shot++; profile(e, kt, hob, surface, size, top);
                lab.frames = 4; float law = (float) CloudModel.top(e.time(), hob, kt, surface) * size; lab.shoot(0, 2, -1.7f * law, 0, .5f * law, 0, 50); lab.save("mushroom", 4);
            }
        }
    }

    /** Where the cloud's own water and dust are, beside the law, in metres of life: half-width by height, and the top 2 % of it. */
    private static void profile(MatterEngine e, double kt, double hob, boolean surface, double size, double top) {
        int n = 24; double[] m = new double[n], r = new double[n]; double all = 0, b = 1e6, step = 1.5 * top / n;
        for (int i = 0; i < n; i++) { double[] h = e.held(new double[]{-b, i * step, -b, b, (i + 1) * step - 1e-3, b}); m[i] = h[4]; all += h[4]; r[i] = Math.sqrt(2 * h[13] / Math.max(h[0] + h[1], 1e-9)); }
        double over = 0; int k = n - 1; while (k > 0 && (over += m[k]) < .02 * all) k--;
        MushroomModel.Shape s = MushroomModel.shape(e.time(), kt, hob, surface, 0, null); StringBuilder line = new StringBuilder();
        for (int i = 0; i < n; i++) line.append(String.format(Locale.ROOT, " %.0f:%.0f/%.0f%%", (i + .5) * step / size, r[i] / size, 100 * m[i] / all));
        System.out.printf(Locale.ROOT, "PROFILE t=%.0f top %.0f law %.0f, cap radius law %.0f, bottom law %.0f;%s%n", e.time(), (k + 1) * step / size, s.top(), s.capR(), s.capBottom(), line);
    }
}
