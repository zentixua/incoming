package ua.zentix.incoming.client.matter;

import ua.zentix.incoming.client.matter.source.Burst;
import ua.zentix.incoming.client.matter.source.Charge;
import ua.zentix.incoming.client.matter.source.Emitter;
import ua.zentix.incoming.client.matter.source.MatterSource;
import ua.zentix.incoming.nuclear.model.FuelPool;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Scenes of the lab. */
final class LabScenes {
    private LabScenes() {}

    static float f(Map<String, String> s, String k, float d) { return s.containsKey(k) ? Float.parseFloat(s.get(k)) : d; }

    static void run(String scene, File out, Map<String, String> set) throws Exception {
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 32);
        if (scene.equals("house")) {
            w.box(18, 0, -8, 26, 6, 0, 2); w.box(19, 0, -7, 25, 5, -1, 0);                                       // closed house
            w.box(18, 0, 6, 26, 6, 14, 2); w.box(19, 0, 7, 25, 5, 13, 0); w.box(18, 0, 9, 19, 3, 11, 0);         // door toward the strike
            w.box(8, -5, -3, 14, 0, 3, 0);                                                                       // pit
            w.box(-30, 0, -20, -22, 9, 20, 2);
        }
        MatterLab lab = new MatterLab(w, (int) f(set, "slots", 384), out); MatterEngine e = lab.engine;
        e.law.windX = f(set, "wind", 3); e.law.windZ = 1; e.law.sweeps = (int) f(set, "sweeps", 5); e.law.angle = f(set, "angle", .011f); e.law.confinement = f(set, "conf", .25f);
        float kg = f(set, "kg", scene.equals("house") ? 50 : 150), dist = f(set, "dist", 90), dt = f(set, "dt", .05f), end = f(set, "end", 9);
        float ex = f(set, "ex", 0), ey = f(set, "ey", 2), ez = -dist, up = f(set, "up", scene.equals("house") ? 4 : 32);
        if (scene.equals("house")) { ex = f(set, "ex", 8); ey = f(set, "ey", 20); ez = -f(set, "dist", 38); }
        e.eye(ex, ey, ez);
        w.ground = ua.zentix.incoming.client.matter.source.Ground.valueOf(set.getOrDefault("ground", "turf").toUpperCase(java.util.Locale.ROOT));
        // a cruise missile's charge and fuel by default; the lab's ground is y = 0
        MatterSource source = Burst.of(new Charge(kg, f(set, "carbon", 0), FuelPool.Fuel.JP10, f(set, "fuel", 0)), w.ground, f(set, "hob", 0), f(set, "fly", 0), 0, 0, (long) f(set, "seed", 5));
        { var t = source.total(); System.out.println(String.format("emitters give soot=%.0f fine=%.0f coarse=%.0f heat=%.0f gas=%.0f grains=%.0f", t.soot(), t.fine(), t.coarse(), t.heat(), t.gas(), t.grains())); if (source.wave() != null) { t = source.wave().total(w.ground); System.out.println(String.format("wave gives fine=%.0f coarse=%.0f out to %.0f m", t.fine(), t.coarse(), source.wave().outer())); } }
        if (source.wave() != null && f(set, "wave", 1) > 0) e.wave(source.wave(), 0, 0, 0, 5);
        if (f(set, "cost", 0) > 0) e.cost = new java.util.TreeMap<>();
        double[] given = new double[4];
        float[] shots = {.5f, 1, 2, 4, 6, 9, 15, 25, 40, 60}; int shot = 0, n = 0; long t0 = System.nanoTime();
        while (e.time() < end + 1e-3) {
            List<Release> now = new ArrayList<>();
            for (Emitter m : source.emitters().subList((int) f(set, "e0", 0), (int) Math.min(f(set, "e1", 99), source.emitters().size()))) { Release r = Release.of(m, 0, f(set, "hob", 0), 0, e.time(), e.time() + dt); if (r != null) now.add(r); }
            for (Release r : now) { given[0] += r.amounts().soot(); given[1] += r.amounts().fine(); given[2] += r.amounts().coarse(); given[3] += r.amounts().heat(); }
            e.step(dt, now); n++;
            if (n % 5 == 0) System.out.println(String.format("given %.0f %.0f %.0f %.0f have %.0f %.0f %.0f %.0f", given[0], given[1], given[2], given[3], e.totals[0], e.totals[1], e.totals[2], e.totals[3]));
            if (n % 10 == 0 && e.cost != null) { StringBuilder b = new StringBuilder("ms a step:"); e.cost.forEach((k, v) -> b.append(String.format(" %s %.0f", k, v / 10))); System.out.println(b); e.cost.clear(); }
            if (n % 10 == 0) lab.log(String.format("%.0fs", (System.nanoTime() - t0) / 1e9));
            if (shot < shots.length && e.time() >= shots[shot] - 1e-3) { shot++; lab.shoot(ex, ey, ez, 4, up, 0, f(set, "fov", 60)); lab.save(scene, 3); }
        }
    }
}
