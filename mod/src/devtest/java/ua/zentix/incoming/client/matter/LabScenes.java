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

    static LabWorld world(String scene) {
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 32);
        if (scene.equals("house")) {
            w.box(18, 0, -8, 26, 6, 0, 2); w.box(19, 0, -7, 25, 5, -1, 0);                                       // closed house
            w.box(18, 0, 6, 26, 6, 14, 2); w.box(19, 0, 7, 25, 5, 13, 0); w.box(18, 0, 9, 19, 3, 11, 0);         // door toward the strike
            w.box(8, -5, -3, 14, 0, 3, 0);                                                                       // pit
            w.box(-30, 0, -20, -22, 9, 20, 2);
        }
        return w;
    }

    /** Runs a scene; every shot is a picture, and a state to look at again with {@link #view}. */
    static void run(String scene, File out, Map<String, String> set) throws Exception {
        LabWorld w = world(scene); boolean house = scene.equals("house");
        MatterLab lab = new MatterLab(w, (int) f(set, "slots", 384), out); MatterEngine e = lab.engine;
        e.law.windX = f(set, "wind", 3); e.law.windZ = 1; e.law.sweeps = (int) f(set, "sweeps", 5); e.law.angle = f(set, "angle", .011f); e.law.confinement = f(set, "conf", 0);
        float kg = f(set, "kg", house ? 50 : 150), dt = f(set, "dt", .05f), end = f(set, "end", 9);
        String[] from = set.getOrDefault("from", house ? "near" : "mid").split(",");
        float[] c = camera(scene, from[0], f(set, "dist", 0)); e.eye(c[0], c[1], c[2]);
        w.ground = ua.zentix.incoming.client.matter.source.Ground.valueOf(set.getOrDefault("ground", "turf").toUpperCase(java.util.Locale.ROOT));
        // a cruise missile's charge and fuel by default; the lab's ground is y = 0
        MatterSource source = Burst.of(new Charge(kg, f(set, "carbon", 0), FuelPool.Fuel.JP10, f(set, "fuel", 0)), w.ground, f(set, "hob", 0), f(set, "fly", 0), 0, 0, (long) f(set, "seed", 5));
        { var t = source.total(); System.out.println(String.format("emitters give soot=%.0f fine=%.0f coarse=%.0f heat=%.0f gas=%.0f grains=%.0f", t.soot(), t.fine(), t.coarse(), t.heat(), t.gas(), t.grains())); if (source.wave() != null) { t = source.wave().total(w.ground); System.out.println(String.format("wave gives fine=%.0f coarse=%.0f out to %.0f m", t.fine(), t.coarse(), source.wave().outer())); } }
        if (source.wave() != null && f(set, "wave", 1) > 0) e.wave(source.wave(), 0, 0, 0, 5);
        if (f(set, "cost", 0) > 0) e.cost = new java.util.TreeMap<>();
        double[] given = new double[4];
        // a raid: many=300 strikes in over=30 s within radius=250 m, the first in the middle at once
        int many = (int) f(set, "many", 1); float[] places = new float[3 * many]; java.util.Random random = new java.util.Random(9);
        for (int k = 1; k < many; k++) { double r = f(set, "radius", 250) * Math.sqrt(random.nextDouble()), turn = random.nextDouble() * 2 * Math.PI; places[3 * k] = (float) (r * Math.cos(turn)); places[3 * k + 1] = (float) (r * Math.sin(turn)); places[3 * k + 2] = f(set, "over", 30) * k / many; }
        float[] shots = {.5f, 1, 2, 4, 6, 9, 15, 25, 40, 60}; int shot = 0, n = 0; long t0 = System.nanoTime();
        while (e.time() < end + 1e-3) {
            List<Release> now = new ArrayList<>();
            for (int k = 0; k < many; k++) {
                float x = places[3 * k], z = places[3 * k + 1], born = places[3 * k + 2], age = e.time() - born;
                if (age + dt <= 0 || age > source.end()) continue;
                if (k > 0 && age < dt && source.wave() != null && f(set, "wave", 1) > 0) e.wave(source.wave(), x, z, born, 5 + k);
                for (Emitter m : source.emitters().subList((int) f(set, "e0", 0), (int) Math.min(f(set, "e1", 99), source.emitters().size()))) { Release r = Release.of(m, x, f(set, "hob", 0), z, Math.max(age, 0), age + dt); if (r != null) now.add(r); }
            }
            for (Release r : now) { given[0] += r.amounts().soot(); given[1] += r.amounts().fine(); given[2] += r.amounts().coarse(); given[3] += r.amounts().heat(); }
            e.step(dt, now); n++;
            if (n % 5 == 0) System.out.println(String.format("given %.0f %.0f %.0f %.0f have %.0f %.0f %.0f %.0f", given[0], given[1], given[2], given[3], e.totals[0], e.totals[1], e.totals[2], e.totals[3]));
            if (n % 10 == 0 && e.cost != null) { StringBuilder b = new StringBuilder("ms a step:"); e.cost.forEach((k, v) -> b.append(String.format(" %s %.0f", k, v / 10))); System.out.println(b); e.cost.clear(); }
            if (n % 10 == 0) lab.log(String.format("tight=%.2f %.0fs", e.tight(), (System.nanoTime() - t0) / 1e9));
            if (shot < shots.length && e.time() >= shots[shot] - 1e-3) {
                LabState.save(e, scene, new File(out, String.format("%s-%s.state", scene, shots[shot]))); shot++;
                for (String v : from) { c = camera(scene, v, f(set, "dist", 0)); lab.shoot(c[0], c[1], c[2], c[3], c[4], c[5], c[6]); }
                lab.save(scene, Math.max(3, from.length));
            }
        }
    }

    /** Eye, target, field of view. */
    static float[] camera(String scene, String name, float dist) {
        boolean house = scene.equals("house");
        float[] c = switch (name) {
            case "near" -> house ? new float[]{8, 20, -38, 8, 4, 0, 60} : new float[]{14, 2, -21, 0, 12, 0, 70};
            case "mid" -> house ? new float[]{-20, 12, -86, 10, 6, 0, 45} : new float[]{0, 2, -90, 4, 32, 0, 60};
            case "far" -> new float[]{60, 4, -500, 0, 45, 0, 24};
            case "inside" -> house ? new float[]{15, 1.6f, 3, 24, 2.5f, 8, 75} : new float[]{5, 1.6f, -9, 40, 8, 30, 75};
            case "room" -> new float[]{23.5f, 1.6f, 12.2f, 18, 1.8f, 9, 75};
            case "pit" -> new float[]{4, 4, -7, 12, -4, 1, 60};
            case "top" -> new float[]{30, 70, -40, 6, 0, 0, 60};
            default -> throw new IllegalArgumentException(name);
        };
        if (dist > 0) c[2] = -dist;
        return c;
    }

    /** Pictures of saved states: {@code state=a,b view=near,mid light=day,low}, a row for each state and view. */
    static void view(File out, Map<String, String> set) throws Exception {
        String[] states = set.get("state").split(","), views = set.getOrDefault("view", "mid").split(","), lights = set.getOrDefault("light", "day").split(",");
        MatterLab lab = null;
        for (String s : states) {
            LabState.Head h = LabState.head(new File(s));
            if (lab == null) lab = new MatterLab(world(h.scene()), h.slots(), out);
            LabState.load(lab.engine, new File(s)); MatterPicture p = lab.engine.picture;
            lab.frames = (int) f(set, "frames", 8); lab.width = (int) f(set, "width", 960); lab.height = lab.width * 9 / 16; p.detail = f(set, "detail", 1);
            if (set.containsKey("ball")) { String[] b = set.get("ball").split(":"); float[] v = new float[7]; for (int i = 0; i < 7; i++) v[i] = Float.parseFloat(b[i]); lab.ball = new MatterPicture.Ball(v[0], v[1], v[2], v[3], v[4], v[5], v[6]); }
            for (String v : views) for (String l : lights) {
                lab.light = MatterLab.Light.valueOf(l.toUpperCase(java.util.Locale.ROOT)); float[] c = camera(h.scene(), v, 0);
                if (set.containsKey("crop")) c[6] = f(set, "crop", 60);
                long t0 = System.nanoTime(); lab.shoot(c[0], c[1], c[2], c[3], c[4], c[5], c[6]);
                System.out.printf("%s %s %s %.1fs%n", new File(s).getName(), v, l, (System.nanoTime() - t0) / 1e9);
            }
        }
        lab.save(set.getOrDefault("name", "view"), (int) f(set, "across", lights.length));
        int err = org.lwjgl.opengl.GL11C.glGetError(); if (err != 0) System.out.println("GL error " + Integer.toHexString(err));
    }
}
