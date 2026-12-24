package ua.zentix.matter;

import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.Mushroom;
import ua.zentix.incoming.client.matter.source.NuclearHaze;
import ua.zentix.incoming.client.nuclear.PallField;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.CloudModel;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Shape;

import net.minecraft.world.phys.Vec3;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A detonation's cloud, {@code size} times smaller than life: heat falls by its fourth power, the time and the air's stability stay, so the flow is alike. */
final class LabMushroom {
    private LabMushroom() {}

    /** Seconds of life in a second of the scene. */
    private static float pace = 1;

    static void run(File out, Map<String, String> set) throws Exception {
        float kt = LabScenes.f(set, "kt", 15), size = LabScenes.f(set, "size", .125f), hob = LabScenes.f(set, "hob", 0), dt = LabScenes.f(set, "dt", .1f), end = LabScenes.f(set, "end", 120);
        pace = LabScenes.f(set, "pace", 1); boolean surface = hob == 0; double r = FireballModel.maxRadius(kt, surface), top = (hob + CloudModel.stabilizedTop(kt)) * size;
        float X = LabScenes.f(set, "x", 0), Z = LabScenes.f(set, "z", 0); int base = (int) LabScenes.f(set, "base", 0); LabWorld w = new LabWorld((int) X - 64, (int) Z - 64, 128, 128, base - 16, base + 32); Ground earth = LabScenes.f(set, "water", 0) > 0 ? Ground.WATER : Ground.TURF; w.ground = earth.dust; w.hills = (x, z) -> base; MatterLab lab = new MatterLab(w, (int) LabScenes.f(set, "slots", 256), out); MatterEngine e = lab.engine; e.law.ground = base;
        e.law.windX = LabScenes.f(set, "wind", 0); e.law.stable = LabScenes.f(set, "stable", e.law.stable); e.law.angle = LabScenes.f(set, "angle", .011f); e.law.finest = (int) LabScenes.f(set, "finest", 4);
        List<Emitter> all = new ArrayList<>(Mushroom.of(kt, hob, surface, size, pace, e.law.windX, 0, earth).emitters());
        var body = Mushroom.cap(kt, hob, surface, size, pace, e.law.windX, 0);
        // as the game has it: its wave and the smoke of its fires
        if (LabScenes.f(set, "game", 0) > 0) {
            Detonation d = new Detonation(1, new Vec3(0, hob * size, 0), 0, kt, surface, 0, 0, e.law.windX, 20_000, 0, size, true, 1, 6000, true);
            e.wave(NuclearHaze.wave(d).wave(), X, Z, 0, 5); all.addAll(NuclearHaze.fires(PallField.parcels(d), size).emitters());
        }
        float far = (float) (top * LabScenes.f(set, "far", 1.6f)); System.out.printf(Locale.ROOT, "ball %.0f m, top wanted %.0f m, lift %.3g m4/s2%n", r * size, top, all.stream().mapToDouble(x -> x.total().heat()).sum());
        e.vast = LabScenes.f(set, "vast", top > 2000 ? 1 : 0) > 0; e.eye(X, base + 30, Z - far);
        String[] shots = set.getOrDefault("shots", "3,6,12,20,30,45,60,90,120,180,240,300").split(","); int shot = 0, n = 0; long t0 = System.nanoTime();
        double dust = LabScenes.f(set, "dust", 1.5f), reach = LabScenes.f(set, "reach", 6) * r * size;
        while (e.time() < end) {
            List<Release> now = new ArrayList<>(); float t = e.time();
            // the wave's dust round zero, what the air drawn in takes up
            if (t < 2 - 1e-3) now.add(new Release(X, base, Z, Shape.disc(0, 0, 0, reach, r * size * .35), new Amounts(0, Math.PI * reach * reach * dust * dt / 2, 0, 0, 0, 0, 0, 0, 0, 0, 0), .6f, 9, Dust.EARTH, false));
            for (Emitter o : all) { Release l = Release.of(o, X, base, Z, t, t + dt); if (l != null) now.add(l); }
            Shape cap = body.apply(t); e.whole = LabScenes.f(set, "keep", 1) > 0 ? new float[]{X + (float) cap.x(), base + (float) cap.y(), Z + (float) cap.z(), (float) cap.radius(), LabScenes.f(set, "cells", 1) * (float) Mushroom.cell(kt, hob, surface, size)} : new float[0]; e.step(dt, now); n++;
            if (n % 5 == 0) lab.log(String.format(Locale.ROOT, "tight %.2f %.0fs", e.tight(), (System.nanoTime() - t0) / 1e9));
            if (shot < shots.length && e.time() >= Float.parseFloat(shots[shot]) - 1e-3) {
                shot++; profile(e, kt, hob, surface, size, top, all.stream().filter(o -> o.total().heat() > 0 && o.keys().size() > 9).limit(8).mapToDouble(o -> o.shape(e.time()).x()).average().orElse(0));
                lab.frames = 4; float law = (float) CloudModel.top(e.time() * pace, hob, kt, surface) * size; if (set.containsKey("eye")) lab.shoot(X, base + 30, Z - far, X, base + LabScenes.f(set, "eye", 130), Z, LabScenes.f(set, "crop", 50)); else lab.shoot(0, 2, -1.7f * law, 0, .5f * law, 0, 50); lab.save("mushroom", 4);
            }
        }
    }

    /** The fires of a burning town after a detonation: {@code from} s after the burst (default: to the middle of the first whirl), by night and by day. */
    static void storm(File out, Map<String, String> set) throws Exception {
        float size = LabScenes.f(set, "size", .1f), dt = LabScenes.f(set, "dt", .1f), end = LabScenes.f(set, "end", 30), x = LabScenes.f(set, "x", 700.5f); int base = 65;
        LabWorld w = new LabWorld((int) x - 64, -64, 128, 128, base - 16, base + 32); w.ground = Ground.TOWN.dust; w.hills = (a, b) -> base; MatterLab lab = new MatterLab(w, (int) LabScenes.f(set, "slots", 448), out); MatterEngine e = lab.engine;
        e.law.ground = base; e.law.windX = LabScenes.f(set, "wind", 5); e.law.finest = (int) LabScenes.f(set, "finest", 2); e.vast = true; float far = LabScenes.f(set, "dist", 350); e.eye(x, base + 30, -far);
        Detonation d = new Detonation(1, new Vec3(x, base, 0), base, LabScenes.f(set, "kt", 15), true, 0, 0, e.law.windX, 20_000, 0, size, true, 1, 6000, true);
        LabStorm s = new LabStorm(d); double from = LabScenes.f(set, "from", (float) s.whirl() - end); int n = 0;
        while (e.time() < end) {
            List<Release> now = new ArrayList<>(); for (Emitter o : s.give(from + e.time(), dt, 7 + n)) { Release l = Release.of(o, x, base, 0, 0, dt); if (l != null) now.add(l); }
            e.step(dt, now); if (++n % 20 == 0) lab.log("storm");
        }
        List<MatterPicture.Ball> fires = new ArrayList<>(); s.shine(from + end, (a, b, c, r, red, green, blue) -> fires.add(new MatterPicture.Ball((float) a, (float) b, (float) c, (float) r, (float) red, (float) green, (float) blue)));
        lab.frames = 8;
        for (String l : set.getOrDefault("lights", "noon,dark").split(",")) {
            lab.light = MatterLab.Light.of(l); boolean dark = l.equals("dark");
            for (int near = 0; near < 2; near++) {
                float ex = near > 0 ? x + 60 : x, ey = base + (near > 0 ? 3 : 30), ez = near > 0 ? -.4f * far : -far;
                // the eye adapts to the fires as in the game (Sight.exposure)
                double at = 0; for (MatterPicture.Ball f : fires) { double d2 = (f.x() - ex) * (f.x() - ex) + (f.y() - ey) * (f.y() - ey) + (f.z() - ez) * (f.z() - ez); at += (.2126 * f.r() + .7152 * f.g()) * f.radius() * f.radius() / Math.max(d2, f.radius() * f.radius()); }
                float shown = (float) (1 / ((dark ? 1 / 1200. : 1) + at)); System.out.printf(Locale.ROOT, "storm eye %.4f exposure %.1f%n", at, shown);
                lab.lamps = fires.stream().map(f -> new MatterPicture.Ball(f.x(), f.y(), f.z(), f.radius(), f.r() * shown, f.g() * shown, f.b() * shown)).toList(); lab.relight = true;
                if (near > 0) lab.shoot(ex, ey, ez, x, base + 40, 0, 70); else lab.shoot(ex, ey, ez, x, base + 60, 0, 60);
            }
        }
        lab.save("storm", 2);
    }

    /** Where the cloud's own water and dust are, beside the law, in metres of life: half-width by height, the top 2 % of it, and how far the wind has it there, blocks, beside where its lift is given. */
    private static void profile(MatterEngine e, double kt, double hob, boolean surface, double size, double top, double given) {
        int n = 24; double[] m = new double[n], r = new double[n], x = new double[n]; double all = 0, b = 1e6, step = 1.5 * top / n;
        for (int i = 0; i < n; i++) { double[] h = e.held(new double[]{-b, i * step, -b, b, (i + 1) * step - 1e-3, b}); m[i] = h[4]; all += h[4]; x[i] = h[11] / Math.max(h[0] + h[1], 1e-9); r[i] = Math.sqrt(2 * h[13] / Math.max(h[0] + h[1], 1e-9)); }
        double over = 0; int k = n - 1; while (k > 0 && (over += m[k]) < .02 * all) k--;
        MushroomModel.Shape s = MushroomModel.shape(e.time() * pace, kt, hob, surface); StringBuilder line = new StringBuilder();
        for (int i = 0; i < n; i++) line.append(String.format(Locale.ROOT, " %.0f:%.0f/%.0f%%>%.0f", (i + .5) * step / size, r[i] / size, 100 * m[i] / all, x[i]));
        System.out.printf(Locale.ROOT, "PROFILE t=%.0f top %.0f law %.0f, cap radius law %.0f, bottom law %.0f, lift at %.0f;%s%n", e.time(), (k + 1) * step / size, s.top(), s.capR(), s.capBottom(), given, line);
    }
}
