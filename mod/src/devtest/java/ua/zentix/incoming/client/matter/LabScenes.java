package ua.zentix.incoming.client.matter;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.matter.source.Amounts;
import ua.zentix.incoming.client.matter.source.Buried;
import ua.zentix.incoming.client.matter.source.Burst;
import ua.zentix.incoming.client.matter.source.Charge;
import ua.zentix.incoming.client.matter.source.Collapse;
import ua.zentix.incoming.client.matter.source.Emitter;
import ua.zentix.incoming.client.matter.source.Fires;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.MatterSource;
import ua.zentix.incoming.client.matter.source.WaterBurst;
import ua.zentix.incoming.nuclear.model.FuelPool;
import ua.zentix.incoming.warhead.BuriedBlast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
        String weapon = set.get("weapon"); float calm = f(set, "calm", 3);
        float kg = f(set, "kg", house ? 50 : 150), dt = f(set, "dt", .05f), end = f(set, "end", 9);
        String[] from = set.getOrDefault("from", house ? "near" : "mid").split(",");
        float[] c = weapon != null && !set.containsKey("from") ? strikeCamera(weapon, 0, f(set, "dist", 0)) : camera(scene, from[0], f(set, "dist", 0)); e.eye(c[0], c[1], c[2]);
        w.ground = Ground.valueOf(set.getOrDefault("ground", "turf").toUpperCase(java.util.Locale.ROOT));
        // dry ground is darker than its fine dust
        if (w.ground != Ground.TURF) { var m = w.ground.matter; lab.turf = new float[]{m.r * .55f, m.g * .5f, m.b * .45f}; }
        // a cruise missile's charge and fuel by default; the lab's ground is y = 0
        MatterSource source = weapon != null ? strike(weapon, w.ground) : Burst.of(new Charge(kg, f(set, "carbon", 0), FuelPool.Fuel.JP10, f(set, "fuel", 0)), w.ground, f(set, "hob", 0), f(set, "fly", 0), 0, 0, (long) f(set, "seed", 5));
        { var t = source.total(); System.out.println(String.format("emitters give soot=%.0f fine=%.0f coarse=%.0f heat=%.0f gas=%.0f grains=%.0f", t.soot(), t.fine(), t.coarse(), t.heat(), t.gas(), t.grains())); if (source.wave() != null) { t = source.wave().total(w.ground); System.out.println(String.format("wave gives fine=%.0f coarse=%.0f out to %.0f m", t.fine(), t.coarse(), source.wave().outer())); } }
        if (source.wave() != null && f(set, "wave", 1) > 0) e.wave(source.wave(), 0, 0, 0, 5);
        if (f(set, "cost", 0) > 0) e.cost = new java.util.TreeMap<>();
        double[] given = new double[6];
        float[] shots = {.5f, 1, 2, 4, 8, 15, 30, 60}; int shot = 0, n = 0; long t0 = System.nanoTime();
        while (e.time() < end + 1e-3) {
            // the first seconds need the short steps
            float step = e.time() < calm ? dt : 2 * dt; List<Release> now = new ArrayList<>();
            for (Emitter m : source.emitters().subList((int) f(set, "e0", 0), (int) Math.min(f(set, "e1", 99), source.emitters().size()))) { Release r = Release.of(m, 0, f(set, "hob", 0), 0, e.time(), e.time() + step); if (r != null) now.add(r); }
            for (Release r : now) { given[0] += r.amounts().soot(); given[1] += r.amounts().fine(); given[2] += r.amounts().coarse(); given[3] += r.amounts().heat(); given[4] += r.amounts().mist(); given[5] += r.amounts().grains(); }
            e.step(step, now); n++;
            if (n % 10 == 0) {
                double[] h = e.held(); var lifted = source.wave() == null ? Amounts.NONE : source.wave().total(w.ground).times(f(set, "wave", 1));
                System.out.printf(Locale.ROOT, "t=%.2f given soot %.0f fine %.0f + wave %.0f coarse %.0f + wave %.0f heat %.0f mist %.0f + wave %.0f grains %.0f; held %.0f %.0f %.0f %.0f %.0f %.0f%n", e.time(), given[0], given[1], lifted.fine(), given[2], lifted.coarse(), given[3], given[4], lifted.mist(), given[5], h[0], h[1], h[2], h[3], h[4], h[5]);
            }
            if (n % 10 == 0 && e.cost != null) { StringBuilder b = new StringBuilder("ms a step:"); e.cost.forEach((k, v) -> b.append(String.format(" %s %.0f", k, v / 10))); System.out.println(b); e.cost.clear(); }
            if (n % 10 == 0) lab.log(String.format("%.0fs", (System.nanoTime() - t0) / 1e9));
            if (shot < shots.length && e.time() >= shots[shot] - 1e-3) {
                String name = weapon == null ? scene : weapon + "-" + w.ground.name().toLowerCase(Locale.ROOT);
                if (f(set, "states", weapon == null ? 1 : 0) > 0) LabState.save(e, scene, new File(out, String.format("%s-%s.state", name, shots[shot])));
                shot++;
                for (String v : from) { c = weapon != null && !set.containsKey("from") ? strikeCamera(weapon, e.time(), f(set, "dist", 0)) : camera(scene, v, f(set, "dist", 0)); lab.shoot(c[0], c[1], c[2], c[3], c[4], c[5], c[6]); }
                lab.save(name, Math.max(3, from.length));
            }
        }
    }

    /** Strikes with the charges, fuel, speeds and angles of the weapons' passports ({@code WeaponSpec}). */
    static MatterSource strike(String weapon, Ground g) {
        double tnt = BlastSource.Explosive.TNT.freeCarbon(), rdx = BlastSource.Explosive.RDX.freeCarbon();
        return switch (weapon) {
            case "grad" -> Burst.of(Charge.bare(6.4, tnt), g, 0, 158, -298, 0, 11);
            case "shahed" -> Burst.of(new Charge(50, tnt, FuelPool.Fuel.PETROL, 30), g, 0, 49, -86, 0, 12);
            case "missile" -> Burst.of(new Charge(150, rdx, FuelPool.Fuel.JP10, 275), g, 0, 177, -177, 0, 13);
            case "buster" -> Buried.of(new BuriedBlast(2423, g == Ground.STONE ? 6 : 10), tnt, g, Math.PI * .16, 14);
            case "water" -> WaterBurst.of(new Charge(150, rdx, FuelPool.Fuel.JP10, 275), 0, 20, 177, 0, 15);
            case "collapse" -> Collapse.of(g, 400, 8, 9, 16);
            case "vent" -> Buried.vented(new BuriedBlast(2423, 40), tnt, g, Math.PI * .16, 17);
            case "entry" -> Burst.thrown(g, ua.zentix.incoming.warhead.BunkerImpact.entryVolume(.8), 1.6, 18);
            case "oil" -> Fires.substation(120, 19);
            default -> throw new IllegalArgumentException(weapon);
        };
    }

    /** A strike seen level from a distance that holds its cloud; from farther once it has grown. */
    private static float[] strikeCamera(String weapon, float age, float dist) {
        float d = dist > 0 ? dist : switch (weapon) { case "grad" -> 45; case "missile", "water" -> 130; case "buster" -> 220; default -> 90; };
        if (age > 6) d *= 2.4f;
        return new float[]{0, 6, -d, 0, d * .33f, 0, 60};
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
