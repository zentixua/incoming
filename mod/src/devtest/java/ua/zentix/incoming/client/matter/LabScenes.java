package ua.zentix.incoming.client.matter;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Scenes of the lab. The strike here is a rough push at the ground, not a weapon's law. */
final class LabScenes {
    private LabScenes() {}

    static float[] strike(List<MatterSource> to, float x, float z, float t, float dust, float kg) {
        float k = (float) Math.cbrt(kg / 450);
        if (t < .35f) to.add(new MatterSource(x, 4 * k, z, 12 * k, 9, 26 * dust, 10 * dust, 230 / k, 0, 18 * (float) Math.sqrt(k), 0, 62 * (float) Math.sqrt(k), .7f, .85f, x * .37f + z, 9));
        else if (t < 4) to.add(new MatterSource(x, 1, z, 11 * k, .3f * (1 - t / 4), 2.5f * dust * (1 - t / 4), dust * (1 - t / 4), 0, 0, 0, 0, 0, .3f, .6f, 3.1f, 0));
        if (t >= 1.2f * k) return null;
        float r = 8 * k + 60 * k * (float) Math.pow(t / (1.2f * k), .7), a = Math.max(0, 1 - r / (75 * k)), a15 = (float) Math.pow(a, 1.5);
        return new float[]{x, z, r, 7, 9 * dust * a15, 160 * a15, 1.4f, .4f};
    }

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
        MatterLab lab = new MatterLab(world(scene), (int) f(set, "slots", 384), out); MatterEngine e = lab.engine;
        e.law.windX = f(set, "wind", 3); e.law.windZ = 1; e.law.sweeps = (int) f(set, "sweeps", 5); e.law.angle = f(set, "angle", .002f); e.law.confinement = f(set, "conf", .25f);
        float kg = f(set, "kg", scene.equals("house") ? 50 : 450), dt = f(set, "dt", .05f), end = f(set, "end", 9);
        float[] c = camera(scene, set.getOrDefault("from", scene.equals("house") ? "near" : "mid"), f(set, "dist", 0)); e.eye(c[0], c[1], c[2]);
        float[] shots = {.5f, 1, 2, 4, 6, 9, 15, 25, 40, 60}; int shot = 0, n = 0; long t0 = System.nanoTime();
        while (e.time() < end + 1e-3) {
            List<MatterSource> now = new ArrayList<>(); float[] wave = strike(now, 0, 0, e.time(), f(set, "dust", 1), kg);
            e.step(dt, now, wave); n++;
            if (n % 20 == 0) lab.log(String.format("%.0fs", (System.nanoTime() - t0) / 1e9));
            if (shot < shots.length && e.time() >= shots[shot] - 1e-3) {
                LabState.save(e, scene, new File(out, String.format("%s-%s.state", scene, shots[shot]))); shot++;
                lab.shoot(c[0], c[1], c[2], c[3], c[4], c[5], c[6]); lab.save(scene, 3);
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
