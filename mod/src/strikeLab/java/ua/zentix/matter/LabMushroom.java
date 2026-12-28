package ua.zentix.matter;

import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.Mushroom;
import ua.zentix.incoming.client.matter.source.NuclearHaze;
import ua.zentix.incoming.client.nuclear.PallField;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.nuclear.model.CloudModel;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Shape;

import net.minecraft.world.phys.Vec3;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A detonation's cloud, {@code size} times smaller than life: heat falls by its fourth power, the time and the air's stability stay, so the flow is alike.
 * {@code game=1}: as the game has it, in its haze and fires, life size, steps, cells and wind; a fault of long steps or few fine cells hides itself elsewhere. */
final class LabMushroom {
    private LabMushroom() {}

    /** Seconds of life in a second of the scene. */
    private static float pace = 1;

    /** Engine's time at the burst. */
    private static float begun;

    static void run(File out, Map<String, String> set) throws Exception {
        boolean game = LabScenes.f(set, "game", 0) > 0; float kt = LabScenes.f(set, "kt", 15), size = LabScenes.f(set, "size", game ? 1 : .125f), hob = LabScenes.f(set, "hob", 0), dt = LabScenes.f(set, "dt", game ? .05f : .1f), end = LabScenes.f(set, "end", 120);
        pace = LabScenes.f(set, "pace", 1); boolean surface = LabScenes.f(set, "surface", hob < FireballModel.maxRadius(kt, true) ? 1 : 0) > 0; // as NuclearWarhead.geometry
        double r = FireballModel.maxRadius(kt, surface), top = (hob + CloudModel.stabilizedTop(kt)) * size;
        float X = LabScenes.f(set, "x", 0), Z = LabScenes.f(set, "z", 0); int base = (int) LabScenes.f(set, "base", 65); LabWorld w = new LabWorld((int) X - 64, (int) Z - 64, 128, 128, base - 16 - (int) (2 * LabScenes.f(set, "relief", 0)), base + 32); Ground earth = LabScenes.f(set, "water", 0) > 0 ? Ground.WATER : Ground.valueOf(set.getOrDefault("earth", "turf").toUpperCase()); w.ground = earth.dust; double relief = LabScenes.f(set, "relief", 0); if (set.containsKey("map")) { var world = map(set.get("map")); int off = (int) LabScenes.f(set, "origin", 0); java.util.function.IntBinaryOperator bare = (x, z) -> world.applyAsInt(x + off, z + off); double town = LabScenes.f(set, "town", 0); w.hills = town > 0 ? (x, z) -> bare.applyAsInt(x, z) + houses(x + off, z + off, town) : bare; } else w.hills = relief > 0 ? (x, z) -> land(x, z, base, relief, LabScenes.f(set, "town", 0)) : (x, z) -> base;
        // over the crater of an earlier burst of the same yield: its floor is zero
        if (LabScenes.f(set, "pit", 0) > 0) { double wide = CraterModel.radius(kt, CraterModel.Soil.DRY) * size, deep = CraterModel.depth(kt, CraterModel.Soil.DRY) * size; w.hills = (x, z) -> { double d = Math.hypot(x - X, z - Z); return base + (int) Math.round(deep - CraterModel.bowl(d, wide, deep) + CraterModel.rim(d, wide, deep)); }; } if (LabScenes.f(set, "read", 0) > 0) w.far = ua.zentix.matter.blocks.LabCells.ground(w.hills); MatterLab lab = new MatterLab(w, (int) LabScenes.f(set, "slots", game ? 448 : 256), out); MatterEngine e = lab.engine; e.law.ground = base;
        e.law.windX = LabScenes.f(set, "wind", game ? -3.1f : 0); e.law.windZ = LabScenes.f(set, "windz", 0); e.law.ground = base; e.law.stable = LabScenes.f(set, "stable", e.law.stable); e.law.angle = LabScenes.f(set, "angle", .011f); e.law.finest = (int) LabScenes.f(set, "finest", game ? 0 : 4);
        List<Emitter> all = new ArrayList<>(Mushroom.of(kt, hob, surface, size, pace, e.law.windX, e.law.windZ, earth).emitters());
        var body = Mushroom.cap(kt, hob, surface, size, pace, e.law.windX, e.law.windZ);
        // as the game has it: its wave and the smoke of its fires
        ua.zentix.matter.source.Front wave = null;
        if (game) {
            Detonation d = new Detonation(1, new Vec3(0, hob * size, 0), 0, kt, surface, 0, 0, e.law.windX, 20_000, 0, size, true, 1, 6000, true);
            wave = NuclearHaze.wave(d, false).wave(); all.addAll(NuclearHaze.fires(PallField.parcels(d), size).emitters());
        }
        LabStorm storm = LabScenes.f(set, "storm", 0) > 0 ? new LabStorm(new Detonation(1, new Vec3(X, hob * size, Z), 0, kt, surface, 0, 0, e.law.windX, 20_000, 0, size, true, 1, 6000, true)) : null;
        // from which side it is seen, as the sandbox's `cam` has it: 0 the south, 90 the west
        double side = Math.toRadians(LabScenes.f(set, "azimuth", 180)); float east = (float) -Math.sin(side), south = (float) Math.cos(side);
        float far = LabScenes.f(set, "dist", (float) (top * LabScenes.f(set, "far", 1.6f))); System.out.printf(Locale.ROOT, "ball %.0f m, top wanted %.0f m, lift %.3g m4/s2%n", r * size, top, all.stream().mapToDouble(x -> x.total().heat()).sum());
        e.vast = LabScenes.f(set, "vast", top > 2000 ? 1 : 0) > 0; if (set.containsKey("eyes")) { String[] at = set.get("eyes").split(":"); e.eye(Float.parseFloat(at[0]), Float.parseFloat(at[1]), Float.parseFloat(at[2])); } else e.eye(X + far * east, base + LabScenes.f(set, "stand", 30), Z + far * south);
        if (set.containsKey("light")) lab.light = MatterLab.Light.of(set.get("light"));
        lab.haze = LabScenes.f(set, "haze", lab.haze); String[] shots = set.getOrDefault("shots", "3,6,12,20,30,45,60,90,120,180,240,300").split(","); int shot = 0, n = 0; long t0 = System.nanoTime();
        double dust = LabScenes.f(set, "dust", game ? 0 : 1.5f), reach = LabScenes.f(set, "reach", 6) * r * size;
        // goes on from a state saved before, whatever its cells
        if (set.containsKey("state")) { LabState.load(e, new File(set.get("state"))); while (shot < shots.length && Float.parseFloat(shots[shot]) <= (e.time() - begun)) shot++; }
        // over the smoke that fires of an earlier burst left in the air, so many seconds old
        float warm = LabScenes.f(set, "warm", 0); for (int k = 0; warm > 0 && e.time() < warm; k++) {
            List<Release> old = new ArrayList<>(); if (e.time() < 2) for (int f = 0; f < 24; f++) { double turn = f * 2.4, away = LabScenes.f(set, "about", 900) * Math.sqrt((f + .5) / 24); old.add(new Release(X + (float) (away * Math.cos(turn)), base, Z + (float) (away * Math.sin(turn)), Shape.ball(0, 12, 0, 16), new Amounts(4 * dt / .1, 0, 0, 0, 0, 2e4 * dt / .1, 0, 0, 0, 0, 0), .5f, f, Dust.EARTH, false)); }
            e.step(dt, old); begun = e.time(); if (k % 20 == 0) lab.log("warm");
        }
        // the burst is heard of so late: its first step gives what it owes
        begun -= LabScenes.f(set, "owes", 0);
        if (wave != null) e.wave(wave, X, Z, 0, 5);
        final float first = dt;
        int run = (int) LabScenes.f(set, "run", 0), drawn = 0;
        while ((e.time() - begun) < end) {
            List<Release> now = new ArrayList<>(); float t = (e.time() - begun);
            // calm=: when the long steps begin, unless its gas is still fast
            if (set.containsKey("calm")) dt = t > (e.violent(2 * first) ? Matter.GREAT : LabScenes.f(set, "calm", 4)) - 1e-3 ? 2 * first : first;
            // the wave's dust round zero, what the air drawn in takes up
            if (t < 2 - 1e-3) now.add(new Release(X, base, Z, Shape.disc(0, 0, 0, reach, r * size * .35), new Amounts(0, Math.PI * reach * reach * dust * dt / 2, 0, 0, 0, 0, 0, 0, 0, 0, 0), .6f, 9, Dust.EARTH, false));
            for (Emitter o : all) { Release l = Release.of(o, X, base, Z, n == 0 ? 0 : t, t + dt); if (l != null) now.add(l); }
            if (storm != null) for (Emitter o : storm.give(t, dt, 7 + n)) { Release l = Release.of(o, X, base, Z, 0, dt); if (l != null) now.add(l); }
            e.law.stirred = (float) Mushroom.stirred(kt, hob, surface, size, pace, t) * LabScenes.f(set, "stirs", 1);
            Shape cap = body.apply(t); e.whole = LabScenes.f(set, "keep", 1) > 0 ? new float[]{X + (float) cap.x(), base + (float) cap.y(), Z + (float) cap.z(), (float) cap.radius(), (float) Mushroom.cell(kt, hob, surface, size).applyAsDouble(cap.radius())} : new float[0]; e.rolls = new float[4]; if (e.whole.length > 0) MatterEngine.rolls(body, t, e.rolls, 0);
            Shape bell = Mushroom.bell(kt, hob, surface, pace, body).apply(t); if (e.whole.length > 0 && bell.radius() > 0 && LabScenes.f(set, "bell", 1) > 0) {
                e.whole = java.util.Arrays.copyOf(e.whole, 10); e.whole[5] = X + (float) bell.x(); e.whole[6] = base + (float) bell.y(); e.whole[7] = Z + (float) bell.z(); e.whole[8] = (float) bell.radius(); e.whole[9] = (float) Mushroom.cell(kt, hob, surface, size).applyAsDouble(bell.radius());
                e.rolls = java.util.Arrays.copyOf(e.rolls, 8); MatterEngine.rolls(Mushroom.bell(kt, hob, surface, pace, body), t, e.rolls, 4); }
            System.arraycopy(Mushroom.skin(MushroomModel.shape(Math.max(t * pace, .05), kt, hob, surface), kt, surface, cap, false), 0, e.skin, 0, 8); e.skin[0] += X; e.skin[1] += base; e.skin[2] += Z;
            float[] hot = Mushroom.hot(t + dt, kt, surface, size, pace, body, Mushroom.bell(kt, hob, surface, pace, body)); java.util.Arrays.fill(e.hot, 0); System.arraycopy(hot, 0, e.hot, 0, hot.length);
            for (int i = 0; i < hot.length; i += 7) { e.hot[i] += X; e.hot[i + 1] += base; e.hot[i + 2] += Z; e.hot[i + 4] *= LabScenes.f(set, "hotter", 1); }
            float[] fine = Mushroom.fine(kt, hob, surface, size, cap, bell); for (int i = 0; i < fine.length; i += 6) { fine[i] += X; fine[i + 1] += Z; fine[i + 2] += base; fine[i + 3] += base; } e.thin = LabScenes.f(set, "fine", 1) > 0 ? fine : new float[0];
            float lobed = LabScenes.f(set, "lobed", 1); e.lobes = new float[]{lobed * MatterEngine.lobes(body, t), lobed * MatterEngine.lobes(Mushroom.bell(kt, hob, surface, pace, body), t)};
            e.turns = new float[]{LabScenes.f(set, "turn", 1.3f), LabScenes.f(set, "turn", 4)};
            e.law.rolls = LabScenes.f(set, "rolls", e.law.rolls); e.step(dt, now); n++;
            if (LabScenes.f(set, "cost", 0) > 0) { if (MatterGl.watch == null) MatterGl.watch = new MatterGl.Watch(); else if (n % 10 == 1) System.out.println(LabBench.line("COST of a step", MatterGl.watch.sum(), 10)); }
            if (n % 5 == 0) lab.log(String.format(Locale.ROOT, "tight %.2f %.0fs", e.tight(), (System.nanoTime() - t0) / 1e9));
            if (LabScenes.f(set, "where", 0) > 0 && n % 20 == 0 && (e.time() - begun) >= LabScenes.f(set, "since", 0)) { fastest(e); lowest(e, true); billows(e); }
            for (String at : set.getOrDefault("states", "").split(":")) if (!at.isEmpty() && Math.abs((e.time() - begun) - Float.parseFloat(at)) < dt / 2) LabState.save(e, "mushroom", new File(out, "mushroom-" + at + ".state"));
            // run=: so many steps before a shot are drawn, per= frames each, on the past of the frames before, as the game draws; what the shot then shows standing still is what it should look like
            if (run > 0 && set.containsKey("cams") && shot < shots.length && (e.time() - begun) > Float.parseFloat(shots[shot]) - (run - .5) * dt) {
                String[] c = set.get("cams").split(",")[shot].split("/"); float[] eye = {X + far * east, base + LabScenes.f(set, "stand", 30), Z + far * south, X, base + Float.parseFloat(c[0]), Z, Float.parseFloat(c[1])}; boolean last = (e.time() - begun) >= Float.parseFloat(shots[shot]) - 1e-3;
                if (drawn == 0) lab.screen().forget(); int per = (int) LabScenes.f(set, "per", 1), keep = e.picture.keep; e.picture.keep = (int) LabScenes.f(set, "past", keep); BufferedImage seen = null;
                for (int k = 1; k <= per; k++) { lab.relight = k == 1; e.picture.since(k == 1 ? dt / per : dt * (k - per) / per); seen = lab.frame(eye, drawn == 0 ? null : eye, drawn, dt / per, last && k == per); drawn++; } e.picture.keep = keep; if (last) { lab.sheet.add(seen); drawn = 0; }
            }
            if (shot < shots.length && (e.time() - begun) >= Float.parseFloat(shots[shot]) - 1e-3) {
                // shine=: how bright the eye sees the ball, which in the game goes by its adaptation (NukeLight.frameExposure)
                float shine = LabScenes.f(set, "shine", 1); if (shine > 0) { var m = MushroomModel.shape((e.time() - begun) * pace, kt, hob, surface); Shape at = body.apply((e.time() - begun));
                    lab.relight = true; List<MatterPicture.Ball> lamps = new ArrayList<>(); double[] c = new double[8];
                    { Mushroom.shine(m, kt, surface, at, size, c); if (c[3] > 0) lamps.add(new MatterPicture.Ball(X + (float) c[0], base + (float) c[1], Z + (float) c[2], (float) c[3], (float) c[4] * shine, (float) c[5] * shine, (float) c[6] * shine, (float) c[7])); }
                    lab.lamps = lamps; }
                shot++; profile(e, kt, hob, surface, size, top, all.stream().filter(o -> o.total().heat() > 0 && o.keys().size() > 9).limit(8).mapToDouble(o -> o.shape((e.time() - begun)).x()).average().orElse(0));
                lab.frames = 4; float law = (float) CloudModel.top((e.time() - begun) * pace, hob, kt, surface) * size; if (set.containsKey("cams")) { String[] c = set.get("cams").split(",")[shot - 1].split("/"); lab.shoot(X + far * east, base + LabScenes.f(set, "stand", 30), Z + far * south, X, base + Float.parseFloat(c[0]), Z, Float.parseFloat(c[1])); }
                else if (set.containsKey("eye")) lab.shoot(X, base + LabScenes.f(set, "stand", 30), Z - far, X, base + LabScenes.f(set, "eye", 130), Z, LabScenes.f(set, "crop", 50)); else if (set.containsKey("yaw")) { for (String y : set.get("yaw").split(":")) { double turn = Math.toRadians(Float.parseFloat(y)); lab.shoot(X + 6000 * (float) Math.sin(turn), base + 185, Z - 6000 * (float) Math.cos(turn), X, base + 1650, Z, 19); } } else { lab.shoot(X, base + 2, Z - 1.7f * law, X, base + .5f * law, Z, 50); lab.shoot(X - 1.7f * law, base + 2, Z, X, base + .5f * law, Z, 50); } lab.save("mushroom", 4);
            }
        }
    }

    /** The fires of a burning town after a detonation: {@code from} s after the burst (default: to the middle of the first whirl), by night and by day. */
    static void storm(File out, Map<String, String> set) throws Exception {
        float size = LabScenes.f(set, "size", .1f), dt = LabScenes.f(set, "dt", .1f), end = LabScenes.f(set, "end", 30), x = LabScenes.f(set, "x", 700.5f); int base = 65; double relief = LabScenes.f(set, "relief", 0);
        LabWorld w = new LabWorld((int) x - 64, -64, 128, 128, base - 16 - (int) (2 * relief), base + 32); w.ground = Ground.TOWN.dust; w.hills = (a, b) -> base + (int) Math.round(relief * (Math.sin(a / 170.) * Math.cos(b / 130.) + .3 * Math.sin(a / 23. + b / 31.))); MatterLab lab = new MatterLab(w, (int) LabScenes.f(set, "slots", 448), out); MatterEngine e = lab.engine;
        e.law.ground = base; e.law.windX = LabScenes.f(set, "wind", 5); e.law.finest = (int) LabScenes.f(set, "finest", 2); e.vast = true; float far = LabScenes.f(set, "dist", 350); e.eye(x, base + 30, -far);
        Detonation d = new Detonation(1, new Vec3(x, base, 0), base, LabScenes.f(set, "kt", 15), true, 0, 0, e.law.windX, 20_000, 0, size, true, 1, 6000, true);
        List<Float> states = new ArrayList<>(); for (String i : set.getOrDefault("states", "").split(":")) if (!i.isEmpty()) states.add(Float.parseFloat(i));
        if (set.containsKey("state")) LabState.load(e, new File(set.get("state")));
        LabStorm s = new LabStorm(d); double from = LabScenes.f(set, "from", (float) s.whirl() - end); int n = 0;
        while (e.time() < end) {
            List<Release> now = new ArrayList<>(); for (Emitter o : s.give(from + e.time(), dt, 7 + n)) { Release l = Release.of(o, x, base, 0, 0, dt); if (l != null) now.add(l); }
            e.step(dt, now); if (++n % 20 == 0) { double heat = 0; for (Release r : now) heat += r.amounts().heat(); lab.log(String.format(Locale.ROOT, "storm %.0f GW, %d fires,", heat / dt * Amounts.RHO * Amounts.CP * Amounts.T / Amounts.G / 1e9, now.size())); if (LabScenes.f(set, "where", 0) > 0) fastest(e); }
            if (states.contains(Math.round(e.time() * 10) / 10f)) LabState.save(e, "storm", new File(out, "storm-" + Math.round(e.time()) + ".state"));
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

    /** A height map: a square of big-endian shorts, 16 m apart, its middle at 0 0; sea bed beyond it. */
    private static java.util.function.IntBinaryOperator map(String file) throws java.io.IOException {
        java.nio.ShortBuffer h = java.nio.ByteBuffer.wrap(java.nio.file.Files.readAllBytes(java.nio.file.Path.of(file))).asShortBuffer(); int n = (int) Math.sqrt(h.remaining());
        return (x, z) -> { int i = Math.floorDiv(x, 16) + n / 2, k = Math.floorDiv(z, 16) + n / 2; return i < 0 || k < 0 || i >= n || k >= n ? 63 : h.get(k * n + i); };
    }

    /** Houses up to {@code town} m high on a third of the land round the middle, 12 m wide. */
    static int houses(int x, int z, double town) {
        int a = Math.floorDiv(x, 12), b = Math.floorDiv(z, 12); long q = (a * 73856093L ^ b * 19349663L) * 0x9E3779B97F4A7C15L >>> 40;
        return Math.hypot(x, z) < 2700 && q % 3 == 0 ? (int) (town * (.2 + .8 * (q >> 4 & 255) / 255.)) : 0;
    }

    /** An island of hills up to {@code relief} m high in a sea at the world's height 62, with houses up to {@code town} m high round its middle. */
    private static int land(int x, int z, int base, double relief, double town) {
        double h = relief * (Math.sin(x / 170.) * Math.cos(z / 130.) + .3 * Math.sin(x / 23. + z / 31.)), r = Math.hypot(x, z); int g = base + (int) Math.round(h);
        int a = Math.floorDiv(x, 24), b = Math.floorDiv(z, 24); long q = (a * 73856093L ^ b * 19349663L) * 0x9E3779B97F4A7C15L >>> 40;
        if (r < 1200 && Math.floorMod(x, 24) < 16 && Math.floorMod(z, 24) < 14 && q % 3 > 0) g += (int) (town * (.2 + .8 * (q >> 4 & 255) / 255.));
        return Math.max(g, 62);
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

    /** Where the air is fastest, by level: its cell's place, velocity, openness of its low faces and of itself, heat. */
    static void fastest(MatterEngine e) {
        java.nio.FloatBuffer u = volume(e.u), a = volume(e.a), m = volume(e.m), p = volume(e.p); org.lwjgl.opengl.GL11C.glBindTexture(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, e.u);
        int w = org.lwjgl.opengl.GL11C.glGetTexLevelParameteri(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, 0, org.lwjgl.opengl.GL11C.GL_TEXTURE_WIDTH), h = org.lwjgl.opengl.GL11C.glGetTexLevelParameteri(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, 0, org.lwjgl.opengl.GL11C.GL_TEXTURE_HEIGHT), pad = MatterEngine.PAD;
        float[] top = new float[MatterGrid.LEVELS]; int[] at = new int[top.length]; Brick[] of = new Brick[top.length];
        for (Brick b : e.grid.at) if (b != null) { int bx = b.slot % e.ax * pad, by = b.slot / e.ax % e.ay * pad, bz = b.slot / (e.ax * e.ay) * pad;
            for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) { int i = 4 * (((bz + z + 1) * h + by + y + 1) * w + bx + x + 1); float v = (float) Math.sqrt(u.get(i) * u.get(i) + u.get(i + 1) * u.get(i + 1) + u.get(i + 2) * u.get(i + 2)); if (v > top[b.level]) { top[b.level] = v; at[b.level] = i; of[b.level] = b; } } }
        for (int l = 0; l < top.length; l++) if (of[l] != null) { int i = at[l], t = i / 4, x = t % w % pad - 1, y = t / w % h % pad - 1, z = t / w / h % pad - 1; Brick b = of[l]; float c = MatterGrid.ACROSS[l], up = MatterGrid.UP[l];
            System.out.printf(Locale.ROOT, "  L%d %.0f m/s (%.0f %.0f %.0f) at %.0f %.0f %.0f, cell %d %d %d, open %.3f %.3f %.3f in %.3f, heat %.3f soot %.2g%n", l, top[l], u.get(i), u.get(i + 1), u.get(i + 2), (b.x * 16 + x + .5) * c, (b.y * 16 + y + .5) * up, (b.z * 16 + z + .5) * c, x, y, z, a.get(i), a.get(i + 1), a.get(i + 2), a.get(i + 3), m.get(i + 3), m.get(i)); 
            for (int c0 = -1; c0 < 2; c0++) for (int k = 1; k >= -2; k--) { int j = i + 4 * w * k + 4 * c0; if (k == 1) System.out.println("   x" + c0); System.out.printf(Locale.ROOT, "     y%+d open %.3f %.3f %.3f in %.3f, high x %.3f z %.3f, p %.3f, u %.1f %.1f %.1f src %.2g, high %.1f %.1f, heat %.3f%n", k, a.get(j), a.get(j + 1), a.get(j + 2), a.get(j + 3), a.get(j + 4), a.get(j + 4 * w * h + 2), p.get(j), u.get(j), u.get(j + 1), u.get(j + 2), u.get(j + 3), u.get(j + 4), u.get(j + 4 * w * h + 2), m.get(j + 3)); } }
    }

    /** The fastest air beside the ground, by level: over faces only partly open and over open faces of cells with a shut or partly open one. */
    static float[] lowest(MatterEngine e, boolean tell) {
        java.nio.FloatBuffer u = volume(e.u), a = volume(e.a), m = volume(e.m); int w = e.ax * MatterEngine.PAD, h = e.ay * MatterEngine.PAD; int[] on = {4, 4 * w, 4 * w * h}; float[] top = new float[2 * MatterGrid.LEVELS]; String[] at = new String[top.length];
        for (Brick b : e.grid.at) if (b != null) for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int i = 4 * (((b.slot / (e.ax * e.ay) * MatterEngine.PAD + z + 1) * h + b.slot / e.ax % e.ay * MatterEngine.PAD + y + 1) * w + b.slot % e.ax * MatterEngine.PAD + x + 1); boolean walls = false;
            for (int k = 0; k < 3; k++) walls |= a.get(i + k) < 1 || a.get(i + on[k] + k) < 1; if (!walls) continue;
            for (int k = 0; k < 3; k++) { float o = a.get(i + k), v = Math.abs(u.get(i + k)); if (o <= 0) continue; int q = 2 * b.level + (o < 1 ? 1 : 0); if (v <= top[q]) continue; top[q] = v; float c = MatterGrid.ACROSS[b.level], up = MatterGrid.UP[b.level];
                at[q] = String.format(Locale.ROOT, "%.1f m/s by %d at %.0f %.0f %.0f, open %.3f %.3f %.3f/%.3f %.3f %.3f in %.3f, u %.1f %.1f %.1f/%.1f %.1f %.1f, heat %.3f, child %b", u.get(i + k), k, (b.x * 16 + x + .5) * c, (b.y * 16 + y + .5) * up, (b.z * 16 + z + .5) * c, a.get(i), a.get(i + 1), a.get(i + 2), a.get(i + on[0]), a.get(i + on[1] + 1), a.get(i + on[2] + 2), a.get(i + 3),
                    u.get(i), u.get(i + 1), u.get(i + 2), u.get(i + on[0]), u.get(i + on[1] + 1), u.get(i + on[2] + 2), m.get(i + 3), b.kids > 0); }
        }
        for (int q = 0; q < top.length; q++) if (tell && at[q] != null) System.out.println("  low L" + q / 2 + (q % 2 > 0 ? " slit " : " open ") + at[q]);
        return top;
    }

    /** By level and height (the engine's, in bands of 250 m, the last takes all above): how much dust and smoke there is, how broken it is, and by how much the gas turns there, 1/s. */
    static void billows(MatterEngine e) {
        java.nio.FloatBuffer u = volume(e.u), m = volume(e.m), n = volume(e.n), c = volume(e.picture.carried[2]); int P = MatterEngine.PAD, w = e.ax * P, h = e.ay * P, W = e.ax * 10, H = e.ay * 10; int[] on = {4, 4 * w, 4 * w * h}; double[][][] sum = new double[MatterGrid.LEVELS][24][5];
        for (Brick b : e.grid.at) if (b != null && b.kids < 8) for (int z = 0; z < 16; z += 2) for (int y = 0; y < 16; y += 2) for (int x = 0; x < 16; x += 2) {
            int sx = b.slot % e.ax, sy = b.slot / e.ax % e.ay, sz = b.slot / (e.ax * e.ay), i = 4 * (((sz * P + z + 1) * h + sy * P + y + 1) * w + sx * P + x + 1), j = 4 * (((sz * 10 + z / 2 + 1) * H + sy * 10 + y / 2 + 1) * W + sx * 10 + x / 2 + 1);
            float across = MatterGrid.ACROSS[b.level], up = MatterGrid.UP[b.level]; double load = m.get(i) + m.get(i + 1) + m.get(i + 2) + n.get(i) + n.get(i + 1), t = 0; if (load < 1e-4) continue; float[] cell = {across, up, across};
            for (int a = 0; a < 3; a++) for (int k = 0; k < 3; k++) if (a != k) { double d = (u.get(i + on[k] + a) - u.get(i - on[k] + a)) / (2 * cell[k]); t += d * d; }
            int band = (int) ((b.y * 16 + y) * up / 250); if (band < 0) continue; double[] q = sum[b.level][Math.min(band, 23)]; q[0] += load; q[1] += load * c.get(j + 3); q[2] += load * Math.sqrt(t); q[3] += load * u.get(i + 1); q[4]++;
        }
        for (int l = 0; l < sum.length; l++) for (int k = 0; k < 24; k++) { double[] q = sum[l][k]; if (q[4] > 0) System.out.printf(Locale.ROOT, "  billows L%d %4d m: %5.0f nodes, matter %.3f 1/m, broken %.2f, shear %.3f 1/s, up %.0f m/s%n", l, k * 250, q[4], q[0] / q[4], q[1] / q[0], q[2] / q[0], q[3] / q[0]); }
    }

    /** How broken the matter of each level is, the mean by its amount; NaN: a level without any; 1e9: a number there is none. */
    static double[] broken(MatterEngine e) {
        java.nio.FloatBuffer m = volume(e.m), c = volume(e.picture.carried[2]); int P = MatterEngine.PAD, w = e.ax * P, h = e.ay * P, W = e.ax * 10, H = e.ay * 10; double[] sum = new double[MatterGrid.LEVELS], all = new double[MatterGrid.LEVELS];
        for (Brick b : e.grid.at) if (b != null && b.kids < 8) for (int z = 0; z < 16; z += 2) for (int y = 0; y < 16; y += 2) for (int x = 0; x < 16; x += 2) {
            int sx = b.slot % e.ax, sy = b.slot / e.ax % e.ay, sz = b.slot / (e.ax * e.ay), i = 4 * (((sz * P + z + 1) * h + sy * P + y + 1) * w + sx * P + x + 1), j = 4 * (((sz * 10 + z / 2 + 1) * H + sy * 10 + y / 2 + 1) * W + sx * 10 + x / 2 + 1);
            double load = m.get(i) + m.get(i + 1) + m.get(i + 2); sum[b.level] += load * c.get(j + 3); all[b.level] += load;
        }
        for (int l = 0; l < sum.length; l++) sum[l] = all[l] == 0 ? Double.NaN : Double.isFinite(sum[l] / all[l]) ? sum[l] / all[l] : 1e9; return sum;
    }

    /** Most air that goes into a cell of hardly any and does not come out, m/s of an open face. */
    static float leak(MatterEngine e) {
        java.nio.FloatBuffer u = volume(e.u), a = volume(e.a); int w = e.ax * MatterEngine.PAD, h = e.ay * MatterEngine.PAD; float most = 0; int[] on = {4, 4 * w, 4 * w * h};
        for (Brick b : e.grid.at) if (b != null) for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int i = 4 * (((b.slot / (e.ax * e.ay) * MatterEngine.PAD + z + 1) * h + b.slot / e.ax % e.ay * MatterEngine.PAD + y + 1) * w + b.slot % e.ax * MatterEngine.PAD + x + 1); if (a.get(i + 3) > .01f) continue;
            float net = 0; for (int k = 0; k < 3; k++) net += (a.get(i + on[k] + k) * u.get(i + on[k] + k) - a.get(i + k) * u.get(i + k)) * (k == 1 ? 1 : MatterGrid.UP[b.level] / MatterGrid.ACROSS[b.level]);
            most = Math.max(most, Math.abs(net));
        }
        return most;
    }

    /** By level: the mean speed east through the faces where finer cells begin, and where they end; null: no such faces. */
    static double[][] sides(MatterEngine e) {
        java.nio.FloatBuffer u = volume(e.u); int w = e.ax * MatterEngine.PAD, h = e.ay * MatterEngine.PAD; double[][] all = new double[e.grid.deep][];
        for (int l = 1; l < e.grid.deep; l++) {
            double[] sum = new double[2]; int[] n = new int[2]; int up = MatterGrid.ratioUp(l - 1);
            for (Brick b : e.grid.at) if (b != null && b.level == l && b.kids > 0) for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x : new int[]{0, 8}) {
                int o = 2 * (y * up >> 4) + 4 * (z >> 3); boolean here = b.child[(x >> 3) + o] != null, west;
                if (x == 8) west = b.child[o] != null; else { Brick q = null; for (Brick k : e.grid.at) if (k != null && k.level == l && k.x == b.x - 1 && k.y == b.y && k.z == b.z) q = k; west = q != null && q.child[1 + o] != null; }
                if (here == west) continue; int s = here ? 0 : 1; n[s]++; sum[s] += u.get(4 * (((b.slot / (e.ax * e.ay) * MatterEngine.PAD + z + 1) * h + b.slot / e.ax % e.ay * MatterEngine.PAD + y + 1) * w + b.slot % e.ax * MatterEngine.PAD + x + 1));
            }
            if (n[0] > 0 && n[1] > 0) all[l] = new double[]{sum[0] / n[0], sum[1] / n[1]};
        }
        return all;
    }

    /** Whether finer bricks hold cell x, y, z of the brick. */
    private static boolean held(Brick b, int x, int y, int z) { return b.kids > 0 && b.child[(x >> 3) + 2 * (y * MatterGrid.ratioUp(b.level - 1) >> 4) + 4 * (z >> 3)] != null; }

    /** By level: how far the air of an open face is from the world's wind at most, of the wind 10 m up; {@code where}: which. */
    static double[] uneven(MatterEngine e, String[] where) {
        java.nio.FloatBuffer u = volume(e.u), a = volume(e.a); int w = e.ax * MatterEngine.PAD, h = e.ay * MatterEngine.PAD; double[] most = new double[e.grid.deep]; double all = Math.hypot(e.law.windX, e.law.windZ);
        for (Brick b : e.grid.at) if (b != null) for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            if (held(b, x, y, z)) continue; int i = 4 * (((b.slot / (e.ax * e.ay) * MatterEngine.PAD + z + 1) * h + b.slot / e.ax % e.ay * MatterEngine.PAD + y + 1) * w + b.slot % e.ax * MatterEngine.PAD + x + 1);
            double up = MatterGrid.UP[b.level], low = (b.y * 16 + y) * up - e.law.ground, hi = Math.max(low + up, .5); low = Math.clamp(low, 0, hi - .1);
            double is = ua.zentix.matter.source.WindProfile.mean(low, hi, e.law.stirred);
            for (int k = 0; k < 3; k++) if (a.get(i + k) > 0) { double d = Math.abs(u.get(i + k) - (k == 0 ? e.law.windX * is : k == 1 ? 0 : e.law.windZ * is)) / all; if (!Double.isFinite(d)) d = 1e9; if (d > most[b.level]) { most[b.level] = d; where[b.level] = String.format(Locale.ROOT, "along %d %.2f, wind %.2f, brick %d %d %d cell %d %d %d, open %.3f", k, u.get(i + k), k == 0 ? e.law.windX * is : k == 1 ? 0 : e.law.windZ * is, b.x, b.y, b.z, x, y, z, a.get(i + k)); } }
        }
        return most;
    }

    /** The speeds through the faces of each cell no finer one holds and how open they are, by its place seen in a mirror ({@code sx}, {@code sz}: -1). */
    static Map<List<Integer>, float[]> speeds(MatterEngine e, int sx, int sz) {
        java.nio.FloatBuffer u = volume(e.u), a = volume(e.a); int w = e.ax * MatterEngine.PAD, h = e.ay * MatterEngine.PAD; Map<List<Integer>, float[]> all = new java.util.HashMap<>();
        for (Brick b : e.grid.at) if (b != null) for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            if (held(b, x, y, z)) continue; int i = 4 * (((b.slot / (e.ax * e.ay) * MatterEngine.PAD + z + 1) * h + b.slot / e.ax % e.ay * MatterEngine.PAD + y + 1) * w + b.slot % e.ax * MatterEngine.PAD + x + 1);
            int cx = b.x * 16 + x, cz = b.z * 16 + z; if (sx < 0) cx = -1 - cx; if (sz < 0) cz = -1 - cz; int lo = i + (sx < 0 ? 4 : 0), hi = i + (sx < 0 ? 0 : 4), up = i + 4 * w, l = i + (sz < 0 ? 4 * w * h : 0), m = i + (sz < 0 ? 0 : 4 * w * h);
            all.put(List.of(b.level, cx, b.y * 16 + y, cz), new float[]{sx * u.get(lo), sx * u.get(hi), u.get(i + 1), u.get(up + 1), sz * u.get(l + 2), sz * u.get(m + 2), a.get(lo), a.get(hi), a.get(i + 1), a.get(up + 1), a.get(l + 2), a.get(m + 2)});
        }
        return all;
    }

    /** Which of the bricks round a cell's own are there, with their children's number. */
    static String round(MatterEngine e, int x2, int y, int z2, int l) {
        int x = (x2 - 1) / 2 - (x2 < 0 && x2 % 2 == 0 ? 1 : 0), bx = Math.floorDiv(x2, 32), by = y >> 4, bz = Math.floorDiv(z2, 32); StringBuilder s = new StringBuilder();
        for (int[] d : new int[][]{{0, 0, 0}, {-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}}) { Brick b = e.grid.get(l, bx + d[0], by + d[1], bz + d[2]); s.append(b == null ? " -" : " " + b.kids); }
        return s.toString();
    }

    /** By level: how far two such are apart at most, the fastest air, cells of both, cells only one has, how far their openness is; {@code where}: which is the farthest. */
    static float[][] apart(Map<List<Integer>, float[]> one, Map<List<Integer>, float[]> two, String[] where) {
        float[][] all = new float[MatterGrid.LEVELS][5];
        for (var i : one.entrySet()) {
            int l = i.getKey().get(0); float[] r = all[l], a = i.getValue(), b = two.get(i.getKey()); if (b == null) { r[3]++; continue; } r[2]++;
            for (int k = 0; k < 6; k++) {
                float d = Math.abs(a[k] - b[k]); if (!Float.isFinite(d)) { d = 1e9f; a[k] = 1; } r[1] = Math.max(r[1], Math.abs(a[k])); r[4] = Math.max(r[4], Math.abs(a[k + 6] - b[k + 6]));
                if (d > r[0]) { r[0] = d; where[l] = String.format(Locale.ROOT, "side %d %.2f %.2f open %.3f %.3f cell %s", k, a[k], b[k], a[k + 6], b[k + 6], i.getKey()); }
            }
        }
        return all;
    }

    static java.nio.FloatBuffer volume(int t) {
        org.lwjgl.opengl.GL11C.glBindTexture(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, t); int n = 4; for (int q : new int[]{org.lwjgl.opengl.GL11C.GL_TEXTURE_WIDTH, org.lwjgl.opengl.GL11C.GL_TEXTURE_HEIGHT, org.lwjgl.opengl.GL12C.GL_TEXTURE_DEPTH}) n *= org.lwjgl.opengl.GL11C.glGetTexLevelParameteri(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, 0, q);
        java.nio.FloatBuffer to = org.lwjgl.BufferUtils.createFloatBuffer(n); org.lwjgl.opengl.GL11C.glGetTexImage(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, 0, org.lwjgl.opengl.GL11C.GL_RGBA, org.lwjgl.opengl.GL11C.GL_FLOAT, to); return to;
    }
}
