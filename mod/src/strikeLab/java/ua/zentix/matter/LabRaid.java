package ua.zentix.matter;

import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.SiteAir;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.matter.Detonated;
import ua.zentix.incoming.client.matter.Struck;
import ua.zentix.incoming.client.matter.source.Fires;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * An evening of play in one run: a quarter of real houses that strikes break, fires in it, great bursts kilometres off, and leaps of the clock in which strikes go on coming. Fails where the air runs away ({@link Runaway}).
 * {@code every=} s a strike, {@code hearths=} fires, {@code nukes=second:kt:metres,...}, {@code gaps=second:length:strikes,...}, {@code end=}; {@code haze=20}: so many km of old smoke hang down the wind; {@code state=} goes on in the old smoke of {@code run.sh hour … save=}; {@code tell=} m/s from which on a step says where the air is fastest.
 * The ground: {@code side= tall=} a quarter of houses on a plain; {@code relief= city=} hills with houses by their heights alone; {@code caves=} hills of real blocks, hollow for that share. What the bricks know of it: {@code late=1 mixed=} half of them stay guessed for up to
 * so many steps after they are asked for, {@code coarser=} so many a level, {@code chunky=1} by one height a chunk, {@code over=} m too high; {@code apart= last=} when they hear of a change. {@code look=} s: the cells that leak most then, or what every level knows {@code at=x:y:z,...}. {@code most=}: fails past that speed, m/s. {@code middle=1}: every strike in the middle; {@code hole=}: there too, and a crater so deep opens under each, into the caves too.
 * {@code gaze=degrees/times}: the player looks so far aside of the quarter, through such a glass; {@code tally=} s: from then on the mean of bricks, parts and both together, and at the end the reads of a pixel; {@code views=}: pictures at those seconds.
 * With {@code LAB_OPTS="-Dmatter.exact=false -Dlab.hidden=true"} and {@code frame=} s the steps are as long as a slow client's.
 */
final class LabRaid {
    private LabRaid() {}

    private static final List<String> WEAPONS = List.of("shahed", "grad", "grad", "missile", "shahed", "grad", "buster");

    static void run(File out, Map<String, String> set) throws Exception {
        LabScenes.words(set, "every hearths nukes gaps end state tell slots seed side tall apart last wind from watts frame states angle breaks haze relief city near kg look at late coarser moves caves over cx cz chunky windz mixed most hole middle tally views fly cut film");
        float side = LabScenes.f(set, "side", 192), end = LabScenes.f(set, "end", 20), every = LabScenes.f(set, "every", 1), tell = LabScenes.f(set, "tell", 250), frame = LabScenes.f(set, "frame", 0); boolean exact = Boolean.getBoolean("matter.exact"), breaks = LabScenes.f(set, "breaks", 1) > 0;
        LabWorld land = new LabWorld(-64, -64, 128, 128, -16, 32); land.game = true; land.hills = (x, z) -> 0; Random r = new Random((long) LabScenes.f(set, "seed", 5));
        float relief = LabScenes.f(set, "relief", 0), city = LabScenes.f(set, "city", 0); LabWorld w = land;
        if (LabScenes.f(set, "caves", 0) > 0) w = caves((int) side, relief, city, LabScenes.f(set, "caves", 0));
        else if (relief > 0) { w = new LabWorld(-64, -64, 128, 128, -100, 32); w.game = true; w.hills = (x, z) -> LabMushroom.land(x, z, 80, relief, city); w.far = ua.zentix.matter.blocks.LabCells.ground(w.hills); }
        else w = LabMushroom.quarter(land, String.format(Locale.ROOT, "%d:%d:%d:%d:5", (int) -side / 2, (int) -side / 2, (int) side, (int) LabScenes.f(set, "tall", 24)), 0, 0, 0);
        float near = LabScenes.f(set, "near", side / 2 + 20);
        int apart = (int) LabScenes.f(set, "apart", 6), last = (int) LabScenes.f(set, "last", 3); Random late = new Random(5); if (apart + last > 0) w.hears = b -> last * Math.max(b.get(0) - 2, 0) + late.nextInt(apart + 1);
        w.late = (int) LabScenes.f(set, "late", 0); w.coarser = (int) LabScenes.f(set, "coarser", 0); w.over = (int) LabScenes.f(set, "over", 0); w.mixed = (int) LabScenes.f(set, "mixed", 0); w.chunky = LabScenes.f(set, "chunky", 0) > 0; float cx = LabScenes.f(set, "cx", 0), cz = LabScenes.f(set, "cz", 0);
        MatterLab lab = new MatterLab(w, (int) LabScenes.f(set, "slots", MatterSettings.MEDIUM.bricks()), out); MatterEngine e = lab.engine; if (set.containsKey("state")) LabState.load(e, new File(set.get("state")));
        LabPlay play = new LabPlay(lab, new Vec3(cx, w.height(cx, cz - near) + 15, cz - near)); play.air.windX = LabScenes.f(set, "wind", 4); play.air.windZ = LabScenes.f(set, "windz", 1); MatterSettings had = play.air.settings; play.air.settings = new MatterSettings(had.bricks(), had.few(), LabScenes.f(set, "angle", had.angle()), had.budget()); Matter m = play.matter; double from = LabScenes.f(set, "from", 0);
        for (int k = 0; k < (int) LabScenes.f(set, "hearths", 8); k++) {
            double hx = cx + (r.nextDouble() - .5) * side * .8, hz = cz + (r.nextDouble() - .5) * side * .8, hy = relief > 0 ? w.height((float) hx, (float) hz) : 0; Vec3 at = new Vec3(hx, hy + 1, hz); double watts = LabScenes.f(set, "watts", 4e6f) * (1 + 2 * r.nextDouble());
            for (int t = 0; t < end; t++) { double s = t; play.at(s, () -> m.add(Fires.burning(watts, Fires.OIL_SOOT, 1.6, 1, 7), at, hy, s, 7).steady()); }
        }
        // the smoke and dust of the hours before, drifted down the wind, as an evening's log had it ({@link LabHour})
        int across = (int) LabScenes.f(set, "haze", 0); for (int k = 0; k < across * across / 2; k++) {
            int i = k; Vec3 at = new Vec3(-500 - 1000 * (k / (across / 2)), 250, 1000 * (k % (across / 2) - across / 4)); double area = across * across / 2.; play.at(.1 * (k / 8), () -> m.add(MatterSource.of(Emitter.steady(Amounts.matter(3.3e6 / area, 5.7e6 / area, 0, 0), 0, .2, Shape.disc(0, 0, 0, 700, 250), Dust.GREY, .6, i)), at, 0, .1 * (i / 8), i).steady().wide());
        }
        int[] n = {0}; double kg = LabScenes.f(set, "kg", 0); for (double t = from + .5; every > 0 && t < end; t += every) { if (LabScenes.f(set, "middle", 0) > 0 || set.containsKey("hole")) r = new Random(5) { @Override public double nextDouble() { return .5; } }; strike(play, w, t, r, side, breaks && relief <= 0, kg, n); int dug = (int) LabScenes.f(set, "hole", 0); if (dug > 0) great(play, w, t, (int) ((r.nextDouble() - .5) * side), dug); }
        double[][] gaps = Arrays.stream(set.getOrDefault("gaps", "").split(",")).filter(s -> !s.isEmpty()).map(s -> Arrays.stream(s.split(":")).mapToDouble(Double::parseDouble).toArray()).toArray(double[][]::new);
        for (double[] g : gaps) for (int k = 0; k < g[2]; k++) strike(play, w, g[0] + g[1] * r.nextDouble(), r, side, breaks && relief <= 0, kg, n);
        for (String s : set.getOrDefault("nukes", "").split(",")) if (!s.isEmpty()) {
            double[] v = Arrays.stream(s.split(":")).mapToDouble(Double::parseDouble).toArray(); Detonated of = LabMushroom.burst(new HashMap<>(Map.of("kt", "" + v[1], "base", "0", "x", "0", "z", "" + v[2], "seed", "" + (long) (5 + v[0]))));
            play.at(v[0], () -> { System.out.println("BURST at " + play.air.now); play.air.stirred = ago -> Detonated.stirred(of.d(), play.air.now - v[0] - ago); of.give((q, at, ground, seed, kept) -> m.add(q, at, ground, v[0], seed).wide().clock(() -> play.air.now - v[0]), () -> 1, a -> a, of::sea); });
        }
        double flown = LabScenes.f(set, "fly", 0), film = LabScenes.f(set, "film", 0); float[] last_ = null; int shots_ = 0;
        play.begin(0, 0, set.containsKey("state") ? e.time() : 0); int faults = 0, gap = 0, seen = 0; double[] tally = {0, 0, 0, 0, Double.NaN, 0}; String[] views = set.getOrDefault("views", "").isEmpty() ? new String[0] : set.get("views").split(":"); double most = 0, passed = 0; long t0 = System.nanoTime(); String[] states = set.getOrDefault("states", "").isEmpty() ? new String[0] : set.get("states").split(":"); int state = 0;
        while (play.time() < end - 1e-3) {
            double was = play.time(); int steps = e.steps;
            if (flown > 0) { double way2 = Math.hypot(cx - play.eye.x, cz - play.eye.z), on = Math.min(flown * .05, Math.max(way2 - 150, 0)); play.eye = play.eye.add((cx - play.eye.x) * on / way2, 0, (cz - play.eye.z) * on / way2); }
            if (set.containsKey("cut") && play.air.now >= Double.parseDouble(set.get("cut").split(":")[0])) { play.eye = new Vec3(cx, play.eye.y, cz - Double.parseDouble(set.remove("cut").split(":")[1])); }
            if (gap < gaps.length && play.air.now >= gaps[gap][0]) { double[] g = gaps[gap++]; play.to(play.air.now + g[1]); System.out.printf(Locale.ROOT, "GAP of %.1f s in %d steps, %d events%n", g[1], e.steps - steps, m.events().size()); }
            else if (exact) { if (play.step() == 0) break; }
            else { play.to(play.air.now + frame); if (m.due()) lab.shine(List.of()); m.show(); if (e.steps == steps) continue; }
            double t = play.time(); most = Math.max(most, e.topSpeed);
            if (t >= LabScenes.f(set, "tally", 1e9f)) { int parts = Math.max(e.inParts, 1); tally[0] += e.bricksInUse(); tally[1] += parts; tally[2] += parts * e.bricksInUse(); tally[3]++; if (Double.isNaN(tally[4])) tally[4] = was; tally[5] = t; }
            if (film > 0 && Math.floor((t + 1e-3) * film) > Math.floor((was + 1e-3) * film)) {
                float[] c = camera(play.eye, side); c[6] = (float) Math.toDegrees(2 * Math.atan(75 / Math.hypot(play.eye.x - cx, play.eye.z - cz))); c[4] = 45; lab.relight = true; play.lit(1); e.picture.since(0); BufferedImage i = null; for (int k = 0; k < 4; k++) i = lab.frame(c, k > 0 ? c : last_, shots_++, k == 0 ? (float) (1 / film) : 0, k == 3); last_ = c;
                javax.imageio.ImageIO.write(i, "png", new File(out, String.format(Locale.ROOT, "near-%06.2f.png", t))); System.out.printf(Locale.ROOT, "FILM %.2f step %.2f from %.0f m, %d bricks%n", t, t - was, Math.hypot(play.eye.x - cx, play.eye.z - cz), e.bricksInUse()); }
            if (seen < views.length && t >= Double.parseDouble(views[seen]) - 1e-3) { play.lit(1); lab.screen().forget(); BufferedImage i = null; for (int k = 0; k < 8; k++) i = lab.frame(camera(play.eye, side), k == 0 ? null : camera(play.eye, side), k, 0, k == 7); javax.imageio.ImageIO.write(i, "png", new File(out, "raid-" + views[seen++] + ".png")); }
            if (e.topSpeed > tell || t >= passed + 1) { passed = t; System.out.printf(Locale.ROOT, "%.2f step %.2f speed %.0f of matter %.0f, leak %.1f, broken %d, bricks %d %s tight %.2f events %d missing %.2f%% %.0fs%s%n", t, t - was, e.topSpeed, e.race, e.worstDivergence, e.broken, e.bricksInUse(), Arrays.toString(e.bricksByLevel()), e.tight(), m.events().size(), 100 * e.missing(0), (System.nanoTime() - t0) / 1e9, e.topSpeed > tell ? " " + e.where(0, 0, true) : ""); }
            if (set.containsKey("look") && t >= LabScenes.f(set, "look", 0)) { set.remove("look"); if (set.containsKey("at")) look(e, set.get("at")); else leaks(e, 8); }
            if (e.fault != null) { faults++; System.out.println(e.fault + "; " + e.where(0, 0, true)); e.fault = null; }
            if (state < states.length && t >= Double.parseDouble(states[state])) LabState.save(e, "mushroom@0:0:0", new File(out, "raid-" + states[state++] + ".state"));
        }
        if (tally[3] > 0) {
            float[] c = camera(play.eye, side); play.lit(1); lab.screen().forget(); lab.frame(c, null, 0, 0, false); e.picture.counted(); lab.relight = false; lab.frame(c, c, 1, 0, false); int[] got = e.picture.counted();
            System.out.printf(Locale.ROOT, "TALLY %.0f bricks, %.2f parts a step, %.1f steps a second, %.0f bricks solved a second; %.1f reads a pixel, %.0f in matter (%.1f %%)%n", tally[0] / tally[3], tally[1] / tally[3], tally[3] / (tally[5] - tally[4]), tally[2] / (tally[5] - tally[4]), got[3] / (double) Math.max(got[2], 1), got[5] / (double) Math.max(got[4], 1), 100. * got[4] / Math.max(got[2], 1));
        }
        boolean good = faults == 0 && most <= LabScenes.f(set, "most", Float.POSITIVE_INFINITY); System.out.printf(Locale.ROOT, "raid: %s: told %d times, fastest %.0f m/s, %d strikes, %d steps, %.0f s%n", good ? "holds" : "FAILS, the air runs away", faults, most, n[0], e.steps, (System.nanoTime() - t0) / 1e9); if (!good) System.exit(1);
    }

    /** The usual view at the quarter from the eye, as high as its smoke. */
    private static float[] camera(Vec3 eye, float side) { return new float[]{(float) eye.x, (float) eye.y, (float) eye.z, 0, side / 4, 0, 70}; }

    /** Hills of real blocks {@code side} m across with houses on them and, under them and out to their slopes, caves: a share {@code hollow} of the ground. */
    private static LabWorld caves(int side, float relief, float city, float hollow) {
        java.util.function.IntBinaryOperator bare = (x, z) -> LabMushroom.land(x, z, 80, relief, 0); int half = side / 2; LabWorld w = new LabWorld(-half, -half, side, side, 0, 176); w.game = true; w.hills = bare; w.box(-half, 0, -half, half, 176, half, 0);
        for (int z = -half; z < half; z++) for (int x = -half; x < half; x++) { int top = bare.applyAsInt(x, z); for (int y = 0; y < top; y++) if (y < 8 || noise(x / 14., y / 8., z / 14.) > hollow) w.box(x, y, z, x + 1, y + 1, z + 1, 1); }
        for (int z = -half; z + 24 <= half; z += 24) for (int x = -half; x + 24 <= half; x += 24) {
            int y = bare.applyAsInt(x + 8, z + 7), high = LabMushroom.land(x, z, 80, relief, city) - LabMushroom.land(x, z, 80, relief, 0); if (high < 5) continue;
            for (int f = -1; f * 5 < high; f++) { w.box(x, y + 5 * f, z, x + 16, y + 5 * f + 5, z + 14, 2); w.box(x + 1, y + 5 * f, z + 1, x + 15, y + 5 * f + 4, z + 13, 0); for (int i = 2; i < 14; i += 4) if ((x + i + f) % 3 != 0) w.box(x + i, y + 5 * f + 1, z, x + i + 2, y + 5 * f + 3, z + 1, 0); w.box(x + 7, y + 5 * f + 4, z + 6, x + 9, y + 5 * f + 5, z + 8, 0); }
        }
        w.quarter(); return w;
    }

    /** A smooth noise, 0 to 1. */
    private static double noise(double x, double y, double z) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y), k = (int) Math.floor(z); double sum = 0;
        for (int n = 0; n < 8; n++) { int a = n & 1, b = n >> 1 & 1, c = n >> 2; double u = x - i, v = y - j, t = z - k; u = u * u * (3 - 2 * u); v = v * v * (3 - 2 * v); t = t * t * (3 - 2 * t); long q = ((i + a) * 73856093L ^ (j + b) * 19349663L ^ (k + c) * 83492791L) * 0x9E3779B97F4A7C15L; sum += (a == 0 ? 1 - u : u) * (b == 0 ? 1 - v : v) * (c == 0 ? 1 - t : t) * ((q >>> 40) / (double) (1 << 24)); }
        return sum;
    }

    /** What every level knows of the places x:y:z in {@code at} (engine places, comma between them): its bricks there, how open the cell is, its air's speed and pressure. */
    private static void look(MatterEngine e, String at) {
        int P = MatterEngine.PAD, n = P * P * P; java.nio.FloatBuffer v = org.lwjgl.BufferUtils.createFloatBuffer(4 * n), q = org.lwjgl.BufferUtils.createFloatBuffer(n); java.nio.ByteBuffer o = org.lwjgl.BufferUtils.createByteBuffer(4 * n);
        for (String one : at.split(",")) for (int l = 0; l < e.grid.deep; l++) {
            double[] p = Arrays.stream(one.split(":")).mapToDouble(Double::parseDouble).toArray(); double h = MatterGrid.ACROSS[l], u = MatterGrid.UP[l]; int x = (int) Math.floor(p[0] / h), y = (int) Math.floor(p[1] / u), z = (int) Math.floor(p[2] / h); Brick b = e.grid.get(l, x >> 4, y >> 4, z >> 4); if (b == null) { System.out.printf("LOOK %s cells of %.1f: no brick%n", one, h); continue; }
            int sx = b.slot % e.ax * P, sy = b.slot / e.ax % e.ay * P, sz = b.slot / (e.ax * e.ay) * P, c = (x & 15) + 1 + P * ((y & 15) + 1 + P * ((z & 15) + 1));
            org.lwjgl.opengl.GL45C.glGetTextureSubImage(e.u, 0, sx, sy, sz, P, P, P, org.lwjgl.opengl.GL11C.GL_RGBA, org.lwjgl.opengl.GL11C.GL_FLOAT, v); org.lwjgl.opengl.GL45C.glGetTextureSubImage(e.p, 0, sx, sy, sz, P, P, P, org.lwjgl.opengl.GL11C.GL_RED, org.lwjgl.opengl.GL11C.GL_FLOAT, q); org.lwjgl.opengl.GL45C.glGetTextureSubImage(e.a, 0, sx, sy, sz, P, P, P, org.lwjgl.opengl.GL11C.GL_RGBA, org.lwjgl.opengl.GL11C.GL_UNSIGNED_BYTE, o);
            System.out.printf(Locale.ROOT, "LOOK %s cells of %.1f: brick %d %d %d slot %d kids %d opened %s cell %d %d %d; air %.1f %.1f %.1f gas %.2f, pressure %.1f, open %d %d %d of %d%n", one, h, b.x, b.y, b.z, b.slot, b.kids, b.opened, x & 15, y & 15, z & 15, v.get(4 * c), v.get(4 * c + 1), v.get(4 * c + 2), v.get(4 * c + 3), q.get(c), o.get(4 * c) & 255, o.get(4 * c + 1) & 255, o.get(4 * c + 2) & 255, o.get(4 * c + 3) & 255);
        }
    }

    /** The cells that take or give most air of their own, those with finer ones left out: how open their six faces are, the air at them, and what every level knows of the places beside. */
    private static void leaks(MatterEngine e, int most) {
        int P = MatterEngine.PAD, n = P * P * P; java.nio.FloatBuffer v = org.lwjgl.BufferUtils.createFloatBuffer(4 * n); java.nio.ByteBuffer o = org.lwjgl.BufferUtils.createByteBuffer(4 * n); int[] on = {1, P, P * P}; record Leak(double much, String text) {} java.util.List<Leak> all = new java.util.ArrayList<>();
        for (Brick b : e.grid.at) {
            if (b == null) continue; int sx = b.slot % e.ax * P, sy = b.slot / e.ax % e.ay * P, sz = b.slot / (e.ax * e.ay) * P, up = b.level == 0 ? 1 : MatterGrid.ratioUp(b.level - 1); double h = MatterGrid.ACROSS[b.level], u = MatterGrid.UP[b.level];
            org.lwjgl.opengl.GL45C.glGetTextureSubImage(e.u, 0, sx, sy, sz, P, P, P, org.lwjgl.opengl.GL11C.GL_RGBA, org.lwjgl.opengl.GL11C.GL_FLOAT, v); org.lwjgl.opengl.GL45C.glGetTextureSubImage(e.a, 0, sx, sy, sz, P, P, P, org.lwjgl.opengl.GL11C.GL_RGBA, org.lwjgl.opengl.GL11C.GL_UNSIGNED_BYTE, o); Leak worst = null;
            for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                if (b.child[(x >> 3) + 2 * (y * up >> 4) + 4 * (z >> 3)] != null) continue; int c = x + 1 + P * (y + 1 + P * (z + 1)); double d = -v.get(4 * c + 3) * (o.get(4 * c + 3) & 255) / 255.; StringBuilder t = new StringBuilder();
                for (int a = 0; a < 3; a++) for (int s = 0; s < 2; s++) { int q = c + s * on[a]; double open = (o.get(4 * q + a) & 255) / 255., air = v.get(4 * q + a); d += (2 * s - 1) * open * air / (a == 1 ? u : h); t.append(String.format(Locale.ROOT, " %s%s %.2f at %.1f", s == 0 ? "-" : "+", "xyz".charAt(a), open, air)); }
                if (worst == null || Math.abs(d) > worst.much) worst = new Leak(Math.abs(d), String.format(Locale.ROOT, "LEAK %.2f 1/s cells of %.1f at %.1f %.1f %.1f (cell %d %d %d, kids %d) air %d:%s", d, h, (b.x * 16 + x + .5) * h, (b.y * 16 + y + .5) * u, (b.z * 16 + z + .5) * h, x, y, z, b.kids, o.get(4 * c + 3) & 255, t));
            }
            if (worst != null) all.add(worst);
        }
        all.sort(java.util.Comparator.comparingDouble(l -> -l.much)); for (Leak l : all.subList(0, Math.min(most, all.size()))) System.out.println(l.text);
    }

    /** One strike on the quarter in its tick; what it breaks goes some ticks later. */
    private static void strike(LabPlay play, LabWorld w, double t, Random r, float side, boolean breaks, double kg, int[] n) {
        String weapon = WEAPONS.get(n[0]++ % WEAPONS.size()); int x = (int) ((r.nextDouble() - .5) * side * .9), z = (int) ((r.nextDouble() - .5) * side * .9); long seed = 100 + n[0]; double hole = weapon.equals("missile") || weapon.equals("buster") ? 9 : weapon.equals("shahed") ? 5 : 3;
        play.at(t, () -> {
            float y = w.height(x + .5f, z + .5f); Vec3 at = new Vec3(x + .5, y, z + .5); Struck s = LabStrikes.struck(new HashMap<>(kg > 0 ? Map.of("kg", "" + kg, "ground", "town", "seed", "" + seed) : Map.of("weapon", weapon, "ground", y > 0 ? "town" : "turf", "seed", "" + seed)), 50, w, x, y, z);
            Struck one = new Struck(s.source(), s.under(), s.ground(), s.high(), s.way(), Struck.few(play.matter, t, at, play.eye), s.open(), s.depth(), s.water(), s.soaked(), s.seed());
            one.give((q, where, over, k, kept) -> play.matter.add(q, where, over, t, k), at, y, new CloudModel(s.source(), SiteAir.STANDARD, false, s.high()));
            if (breaks) play.at(t + .1, () -> { hole(w, x, (int) y, z, hole); w.changed(0); });
        });
    }

    /** The crater of a great charge in the middle: shell by shell over a second and a half, as the front of a blast hands its blocks over. */
    private static void great(LabPlay play, LabWorld w, double t, int at, int dug) {
        int[] top = {Integer.MIN_VALUE};
        for (int s = 1; s <= 10; s++) { int k = s; play.at(t + .05 + .15 * s, () -> { if (top[0] == Integer.MIN_VALUE) top[0] = (int) w.height(at + .5f, at + .5f); hole(w, at, top[0], at, dug * k / 10.); w.changed(0); }); }
    }

    private static void hole(LabWorld w, int x, int y, int z, double r) {
        int n = (int) r; for (int k = -n; k <= n; k++) for (int j = -n; j <= n; j++) for (int i = -n; i <= n; i++) if (i * i + j * j * 1.5 + k * k <= r * r && y + j > -8) w.box(x + i, y + j, z + k, x + i + 1, y + j + 1, z + k + 1, 0);
    }
}
