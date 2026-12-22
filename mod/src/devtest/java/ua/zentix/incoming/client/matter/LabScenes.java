package ua.zentix.incoming.client.matter;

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
        e.law.windX = f(set, "wind", 3); e.law.windZ = 1; e.law.sweeps = (int) f(set, "sweeps", 5); e.law.angle = f(set, "angle", .002f); e.law.confinement = f(set, "conf", .25f);
        float kg = f(set, "kg", scene.equals("house") ? 50 : 450), dist = f(set, "dist", 90), dt = f(set, "dt", .05f), end = f(set, "end", 9);
        float ex = f(set, "ex", 0), ey = f(set, "ey", 2), ez = -dist, up = f(set, "up", scene.equals("house") ? 4 : 32);
        if (scene.equals("house")) { ex = f(set, "ex", 8); ey = f(set, "ey", 20); ez = -f(set, "dist", 38); }
        e.eye(ex, ey, ez);
        float[] shots = {.5f, 1, 2, 4, 6, 9, 15, 25, 40, 60}; int shot = 0, n = 0; long t0 = System.nanoTime();
        while (e.time() < end + 1e-3) {
            List<MatterSource> now = new ArrayList<>(); float[] wave = RoughStrike.at(now, 0, 0, 0, e.time(), f(set, "dust", 1), kg);
            e.step(dt, now, wave); n++;
            if (n % 10 == 0) lab.log(String.format("%.0fs", (System.nanoTime() - t0) / 1e9));
            if (shot < shots.length && e.time() >= shots[shot] - 1e-3) { shot++; lab.shoot(ex, ey, ez, 4, up, 0, f(set, "fov", 60)); lab.save(scene, 3); }
        }
    }
}
