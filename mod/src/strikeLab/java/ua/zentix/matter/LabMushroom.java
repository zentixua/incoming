package ua.zentix.matter;

import ua.zentix.base.api.Wind;
import ua.zentix.incoming.client.matter.Detonated;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.nuclear.model.CloudModel;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;

import net.minecraft.world.phys.Vec3;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A detonation as the game has it. Nothing of it is made here: the events are the game's ({@link Detonated}), and the game's own {@link Matter} steps them ({@link LabPlay}), by the clock the game's detonations age by. The lab gives only what is the
 * world's: the burst, the land, the eye. The log of a game says a burst's words ("in the lab"), and {@code tools/matter_lab/same.sh} holds the two together.
 */
final class LabMushroom {
    private LabMushroom() {}

    /** What the scene understands. Another word is an error: one that is silently without effect was taken for a result. */
    private static final java.util.Set<String> WORDS = java.util.Set.of("kt", "hob", "surface", "size", "x", "z", "base", "wind", "windz", "winddir", "windspeed", "seed", "wave", "visibility", "fires", "earth", "sea", "eyes", "ball",       // the burst
            "relief", "town", "lake", "paved", "strange", "hills", "ridges", "map", "origin", "pit", "read", "view", "storm", "ends", "blind",                                                                                                                // the land, its fires
            "slots", "angle", "rolls", "stable", "hold", "rate", "shape", "like",                                                                                                                                      // settings; trials of a law
            "strikes", "ages", "slice", "second", "burst", "end", "film", "fps", "truth", "state", "states", "where", "since", "cost",
            "lag", "dist", "stand", "azimuth", "far", "shots", "cams", "eye", "crop", "yaw", "light", "haze", "shine", "dim", "run", "per", "past", "count", "define",
            "hearths", "rooms", "tally", "small", "wide", "parts", "quarter", "breaks", "opens", "apart", "last", "tell", "dye", "air", "alone", "afloat", "cap", "plain", "gaze", "take", "fly");                                                                                                                             // a quarter of real blocks in the land
    /** What the scene had before it ran the game's code. */
    private static final java.util.Set<String> GAMES = java.util.Set.of("dt", "calm", "pace", "vast", "finest", "game", "turn", "keep", "fine", "lobed", "hotter", "stirs", "dust", "reach", "warm", "about", "owes", "water");

    /** The clock of a detonation on a client whose server answers every tick: it goes a tick behind the server, and the shown age comes to follow that by two more ({@link ClientNuclear.AgeClock}). */
    private static final class Aged {
        private final ClientNuclear.AgeClock clock = new ClientNuclear.AgeClock(0, true); private long ticks;
        void tick() { if (ticks > 0) clock.anchor(ticks); ticks++; clock.tick(); }
        double at(double part) { return clock.at(part) / 20; }
    }

    static void run(File out, Map<String, String> set) throws Exception {
        for (String k : set.keySet()) if (GAMES.contains(k)) throw new IllegalArgumentException(k + "= is the game's to say (Matter, Detonated): leave it out; what it should be is changed there"); else if (!WORDS.contains(k)) throw new IllegalArgumentException("no word " + k + "=; there are " + new java.util.TreeSet<>(WORDS));
        float end = LabScenes.f(set, "end", 120); Detonated of = burst(set); Detonation d = of.d(); Ground earth = of.earth(); double kt = d.yieldKt(), hob = d.hobMetres(), r = FireballModel.maxRadius(kt, d.surface()); float size = d.scale(); boolean surface = d.surface();
        double top = (hob + CloudModel.stabilizedTop(kt)) * size, x = d.burst().x, z = d.burst().z; int base = (int) Math.round(d.groundY());
        // from which side it is seen, as the sandbox's `cam` has it: 0 the south, 90 the west
        double side = Math.toRadians(LabScenes.f(set, "azimuth", 180)); float east = (float) -Math.sin(side), south = (float) Math.cos(side), far = LabScenes.f(set, "dist", (float) (top * LabScenes.f(set, "far", 1.6f)));
        Vec3 eye = new Vec3(x + far * east, base + LabScenes.f(set, "stand", 30), z + far * south);
        if (set.containsKey("eyes")) { String[] at = set.get("eyes").split(":"); eye = new Vec3(Double.parseDouble(at[0]), Double.parseDouble(at[1]), Double.parseDouble(at[2])); }
        // a state keeps the origin it was made with, as the game does while there is matter, and the engine's time of its burst
        // lag=: a game saves its smoke at the age of its burst, and its engine began so much later than the burst; the strikes then come at their seconds of the burst
        int ox = Matter.origin(eye.x), oz = Matter.origin(eye.z); double burst = 0;
        if (set.containsKey("state")) { String[] kept = LabState.head(new File(set.get("state"))).scene().split("@"); if (kept.length < 2) throw new IllegalArgumentException("this state is of the lab before it ran the game's code: make it anew"); kept = kept[1].split(":"); ox = Integer.parseInt(kept[0]); oz = Integer.parseInt(kept[1]); burst = Double.parseDouble(kept[2]); burst += LabScenes.f(set, "lag", 0); }
        float X = (float) (x - ox), Z = (float) (z - oz);

        for (String k : new String[]{"opens", "breaks", "apart", "last"}) if (set.containsKey(k) && !set.containsKey("quarter")) throw new IllegalArgumentException(k + "= is of a quarter=");
        LabWorld world = land(set, X, Z, ox, oz, base, kt, size, earth); if (set.containsKey("quarter")) world = quarter(world, set.get("quarter"), ox, oz, base); byte[] open = world.block.clone();
        // strange=1: beyond the chunks round the eye nobody knows the ground, and it is taken for turf
        world.plain = base; world.strange = LabScenes.f(set, "strange", 0) > 0; if (world.strange) world.ground = Ground.TURF.dust;
        // lake=x0:z0:x1:z1: water there, in the world's blocks; paved=1: the ground of a quarter= is a town's
        if (set.containsKey("lake") || LabScenes.f(set, "paved", 0) > 0) {
            String[] l = set.getOrDefault("lake", "0:0:0:0").split(":"); LabWorld w = world; for (int i = 0; i < 4; i++) w.lake[i] = Integer.parseInt(l[i]) - (i % 2 == 0 ? ox : oz); boolean paved = LabScenes.f(set, "paved", 0) > 0;
            w.kinds = (a, b) -> a >= w.lake[0] && a < w.lake[2] && b >= w.lake[1] && b < w.lake[3] ? Ground.WATER.dust : paved && a >= w.x0 && a < w.x0 + w.nx && b >= w.z0 && b < w.z0 + w.nz ? Ground.TOWN.dust : earth == Ground.WATER ? Ground.TURF.dust : earth.dust;
        } if (set.containsKey("opens")) { world.solid(); world.quarter(); }
        int apart = (int) LabScenes.f(set, "apart", 0), each = (int) LabScenes.f(set, "last", 0); if (apart + each > 0) { java.util.Random late = new java.util.Random(5); world.hears = b -> each * Math.max(b.get(0) - 2, 0) + late.nextInt(apart + 1); }
        MatterLab lab = new MatterLab(world, (int) LabScenes.f(set, "slots", MatterSettings.MEDIUM.bricks()), out); MatterEngine e = lab.engine; lab.ends = LabScenes.f(set, "ends", 0); lab.blind = LabScenes.f(set, "blind", 0) > 0;
        e.law.stable = LabScenes.f(set, "stable", e.law.stable); e.law.rolls = LabScenes.f(set, "rolls", e.law.rolls); for (String k : new String[]{"stable", "rolls", "angle", "hold"}) if (set.containsKey(k)) System.out.println("NOT THE GAME'S: " + k + "=" + set.get(k));
        if (set.containsKey("state")) LabState.load(e, new File(set.get("state")));
        LabPlay play = new LabPlay(lab, eye); LabPlay.Air air = play.air; Matter matter = play.matter; MatterSettings m = air.settings; air.settings = new MatterSettings(m.bricks(), m.few(), LabScenes.f(set, "angle", m.angle()), m.budget());
        Aged aged = new Aged(); play.ticks = aged::tick; java.util.function.DoubleSupplier age = () -> aged.at(play.part()); air.stirred = ago -> Detonated.stirred(d, age.getAsDouble() - ago); air.wind(new Wind(d.windDir(), d.windSpeed()));
        matter.held = LabScenes.f(set, "hold", 0); if (LabScenes.f(set, "rate", 0) > 0) { if (Boolean.getBoolean("matter.exact")) throw new IllegalArgumentException("rate= wants LAB_OPTS=\"-Dmatter.exact=false -Dlab.hidden=true\": where every step is waited for its length does not go by the frames"); if (matter.held > 0) throw new IllegalArgumentException("rate= or hold=, not both"); matter.load.free = true; play.every = 1 / (double) LabScenes.f(set, "rate", 0); matter.wall = e.wall = () -> 1; } else if (matter.held > 0) play.every = Math.min(matter.held, .05); String[] shapes = set.getOrDefault("shape", "").split(":"); int shaped = 0; boolean unlike = false;
        // the burst is at 0 of the clock
        String[] dye = set.containsKey("dye") ? set.get("dye").split("/") : null; Detonated.Given given = of.give((s, at, ground, seed, kept) -> matter.add(dye == null ? s : LabAir.dyed(s, dye), at, ground, 0, seed).wide().clock(age), () -> 1, a -> a, () -> of.sea()); if (LabScenes.f(set, "burst", 1) <= 0) { given.wave().stop(); given.cloud().stop(); if (given.fires() != null) given.fires().stop(); } if (LabScenes.f(set, "alone", 0) > 0) { given.cloud().stop(); if (given.fires() != null) given.fires().stop(); } play.begin(ox, oz, burst);
        // second=when/dx/dz: the same burst once more, so many seconds later and so far from the first
        if (set.containsKey("second")) {
            String[] w = set.get("second").split("/"); double when = Double.parseDouble(w[0]); Vec3 off = new Vec3(Double.parseDouble(w[1]), 0, Double.parseDouble(w[2]));
            play.at(when, () -> { System.out.println("SECOND BURST at " + air.now); of.give((s, at, ground, seed, kept) -> matter.add(s, at.add(off), ground, 0, seed + 1).wide().clock(() -> age.getAsDouble() - when), () -> 1, a -> a, () -> of.sea()); });
        }
        // strikes=second/weapon/dx/dz,...: they come that far from the burst, and the pictures look at the last of them from the eye
        float[] struckAt = null;
        for (String one : set.getOrDefault("strikes", "").split(",")) if (!one.isEmpty()) {
            String[] w = one.split("/"); double when = Double.parseDouble(w[0]); float sx = X + Float.parseFloat(w[2]), sz = Z + Float.parseFloat(w[3]); Vec3 there = new Vec3(ox + (double) sx, base, oz + (double) sz); struckAt = new float[]{sx, sz};
            var struck = LabStrikes.struck(new java.util.HashMap<>(Map.of("weapon", w[1], "ground", "turf")), 150, lab.world, sx, base, sz); var fire = new ua.zentix.incoming.client.fx.smoke.CloudModel(struck.source(), ua.zentix.base.api.SiteAir.STANDARD, false, struck.high());
            play.at(when, () -> { System.out.println("STRIKE " + w[1] + " at " + air.now); struck.give((q, where, over, seed, kept) -> matter.add(q, where, over, when, seed), there, base, fire); });
        }
        // hearths=n: so many of the houses nearest to the eye burn inside from the flash on, a fire on each storey, told of as the game's are (Hearths); rooms=0: as if nothing were under a roof
        matter.rooms.none = LabScenes.f(set, "rooms", 1) <= 0; List<Vec3> hearths = hearths(eye, (int) LabScenes.f(set, "hearths", 0)); double[] tally = set.containsKey("tally") ? java.util.Arrays.stream(set.get("tally").split(":")).mapToDouble(Double::parseDouble).toArray() : null; double burnt = .5, sums[] = new double[MatterGrid.LEVELS + 3];
        System.out.println("[matter] in the lab: " + of.words(eye)); System.out.printf(Locale.ROOT, "ball %.0f m, top wanted %.0f m; the engine's zero at %d %d%n", r * size, top, ox, oz);
        LabStorm storm = LabScenes.f(set, "storm", 0) > 0 ? new LabStorm(d) : null; double fed = air.now;

        if (set.containsKey("light")) lab.light = MatterLab.Light.of(set.get("light"));
        lab.haze = LabScenes.f(set, "haze", lab.haze); String[] shots = set.getOrDefault("shots", "3,6,12,20,30,45,60,90,120,180,240,300").split(","); int shot = 0, n = 0, run = (int) LabScenes.f(set, "run", 0), drawn = 0; double started = air.now; long t0 = System.nanoTime();
        while (shot < shots.length && Float.parseFloat(shots[shot]) <= air.now) shot++;
        // film=: so many seconds from a state on, fps= a second, frame after frame with its past, as the game draws them; cams= its first word
        if (set.containsKey("film")) {
            String[] c = set.getOrDefault("cams", "700/50").split(",")[0].split("/"); float[] from = {X + far * east, base + LabScenes.f(set, "stand", 30), Z + far * south, X, base + Float.parseFloat(c[0]), Z, Float.parseFloat(c[1])}; double began = air.now; float fps = LabScenes.f(set, "fps", 60);
            for (int k = 0; k < LabScenes.f(set, "film", 1) * fps; k++) javax.imageio.ImageIO.write(play.frame(began + k / fps, from, LabScenes.f(set, "shine", 1)), "png", new File(out, String.format("f%03d.png", k)));
            // truth=: the last instant again, so many frames of full rays: what it should have shown
            int truth = (int) LabScenes.f(set, "truth", 0); if (truth > 0) { lab.relight = false; lab.screen().forget(); e.picture.keep = 64; e.picture.sparse = 1; BufferedImage i = null; for (int k = 0; k < truth; k++) i = lab.frame(from, from, k, 0, k == truth - 1); javax.imageio.ImageIO.write(i, "png", new File(out, "truth.png")); }
            return;
        }
        List<Emitter> all = given.cloud().source().emitters(); float up = base + LabScenes.f(set, "stand", 30);
        LabAfloat afloat = LabScenes.f(set, "afloat", 0) > 0 ? new LabAfloat(e, X, Z, base) : null;
        float[][] took = new float[2][]; int filmed = 0; float tookAt = (float) air.now;
        for (float t = (float) air.now; t < end - 1e-3; ) {
            // the burning land gives every other second, as FireStorms does
            if (storm != null && air.now >= fed) { long seed = d.seed() + (long) (fed * 20); List<Emitter> fires = storm.give(fed, 2, seed); if (!fires.isEmpty()) matter.add(MatterSource.of(fires), of.at(), base, fed, seed).wide().vast().piece(); fed += 2; }
            if (!hearths.isEmpty() && air.now >= burnt) { long seed = Math.round(burnt * 20); for (Vec3 h : hearths) matter.add(ua.zentix.incoming.client.matter.source.Fires.burning(1.6e6, 1.4e-9, 1.2, .5, seed), h, Math.floor(h.y), burnt, seed).piece(); burnt += .5; }
            if (set.containsKey("opens") && LabScenes.f(set, "opens", 0) <= air.now + 1e-4) { System.arraycopy(open, 0, world.block, 0, open.length); world.changed(0); set.remove("opens"); }
            if (set.containsKey("breaks")) falls(world, X, Z, base, (float) air.now, LabScenes.f(set, "breaks", 0), kt);
            // gaze=second/degrees/times,...: from then on the player looks so many degrees aside of the burst, through a glass that makes it so many times larger; the pictures are taken as ever
            if (set.containsKey("gaze")) { double[] at = null; for (String g : set.get("gaze").split(",")) { double[] v = java.util.Arrays.stream(g.split("/")).mapToDouble(Double::parseDouble).toArray(); if (v[0] <= air.now + 1e-6) at = v; }
                if (at != null) { double turn = Math.atan2(X - (eye.x - ox), Z - (eye.z - oz)) + Math.toRadians(at[1]), rise = e.whole.length > 0 ? Math.atan2(e.whole[1] - eye.y, Math.hypot(X - (eye.x - ox), Z - (eye.z - oz))) : 0; float half = .7002f / (float) at[2]; e.view((float) (Math.sin(turn) * Math.cos(rise)), (float) Math.sin(rise), (float) (Math.cos(turn) * Math.cos(rise)), half, half * 2.04f); } }
            // fly=m/s: the player flies straight at the burst, no nearer than 1.5 km
            if (set.containsKey("fly") && e.whole.length > 0) { double wx = X - (eye.x - ox), wz = Z - (eye.z - oz), gone = Math.min(LabScenes.f(set, "fly", 0) * (air.now - started), Math.hypot(wx, wz) - 1500), span = Math.hypot(wx, wz); play.eye = new Vec3(eye.x + wx * gone / span, eye.y, eye.z + wz * gone / span); }
            float dt = play.step(); if (dt == 0) break; t = (float) (e.time() - burst); n++;
            if (LabScenes.f(set, "cost", 0) > 0) { if (MatterGl.watch == null) MatterGl.watch = new MatterGl.Watch(); else if (n % 10 == 1) System.out.println(LabBench.line("COST of a step", MatterGl.watch.sum(), 10)); }
            if (tally != null && t > tally[0] && t <= tally[1]) { int[] by = e.bricksByLevel(); for (int l = 0; l < by.length; l++) sums[l] += by[l]; sums[MatterGrid.LEVELS] += e.tight(); sums[MatterGrid.LEVELS + 1]++; sums[MatterGrid.LEVELS + 2] += e.inParts; }
            if (afloat != null && t >= LabScenes.f(set, "afloat", 0)) afloat.step(ox, oz);
            if (LabScenes.f(set, "tell", 0) > 0) System.out.printf(Locale.ROOT, "%.2f speed %.0f, leak %.1f, bricks %d %s, tight %.2f %.0fs%s%n", t, e.topSpeed, e.worstDivergence, e.bricksInUse(), java.util.Arrays.toString(e.bricksByLevel()), e.tight(), (System.nanoTime() - t0) / 1e9, e.topSpeed > LabScenes.f(set, "tell", 0) ? " " + e.where(ox, oz, true) : "");
            if (LabScenes.f(set, "where", 0) > 1 && n % 5 == 0) bricks(e, X, Z, base);
            // the dust by its age since the front, on the way to the eye: the front's place and pace there are the wave's own
            // slice=metres: the dust cut open along the wave's way, so far beside the eye: 500 m behind the front, 80 m high, white where a metre has half a depth and more
            if (set.containsKey("slice") && n % 5 == 0 && play.matter.engine.running() instanceof double[] f) slice(e, X, Z, east, south, base, f[0], LabScenes.f(set, "slice", 0), new File(out, String.format(Locale.ROOT, "slice-%.2f.png", t)));
            // what stands round the eye, by height: extinction, 1/m
            if (LabScenes.f(set, "ages", 0) > 0 && n % 5 == 0) round(e, base);
            if (LabScenes.f(set, "ages", 0) > 0 && n % 5 == 0 && play.matter.engine.running() instanceof double[] f) { System.out.printf(Locale.ROOT, "front %.0f m out at %.2f s, %.0f m/s%n", f[0], t, f[1]); LabScenes.ages(e, X, Z, Math.atan2(east, south), base, f[1], f[0] / f[1]); relief(e, X, Z, east, south, base, f[0]); }
            if (n % 5 == 0) lab.log(String.format(Locale.ROOT, "tight %.2f, %.0fs", e.tight(), (System.nanoTime() - t0) / 1e9));
            if (LabScenes.f(set, "where", 0) > 0 && n % 20 == 0 && t >= LabScenes.f(set, "since", 0)) { fastest(e); lowest(e, true); billows(e); }
            // air=: so many seconds apart the air and the dust round the eye go to a file (LabAir), told apart by dye=
            if (set.containsKey("air") && Math.floor((t + 1e-3) / LabScenes.f(set, "air", 1)) > Math.floor((t - dt + 1e-3) / LabScenes.f(set, "air", 1))) LabAir.write(e, t, (float) (eye.x - ox), base, (float) (eye.z - oz), new File(out, "air.bin"));
            if (matter.held > 0 || play.every > 0) System.out.printf(Locale.ROOT, "CLOCK %.3f s: the matter at %.3f, %.3f on, behind %.3f%n", air.now, matter.start + e.time(), dt, matter.behind);
            if (shaped < shapes.length && !shapes[shaped].isEmpty() && matter.start + e.time() >= Float.parseFloat(shapes[shaped]) - 1e-3) { String name = "shape-" + shapes[shaped++] + ".bin"; LabShape now = LabShape.of(e, matter.start + e.time(), X, Z, base); now.write(new File(out, name)); if (set.containsKey("like") && !now.like(LabShape.read(new File(set.get("like"), name)))) unlike = true; }
            // cap=: so many seconds apart the lobes of its cap, in its matter (LabCap)
            if (set.containsKey("cap") && e.whole.length > 0 && Math.floor((t + 1e-3) / LabScenes.f(set, "cap", 1)) > Math.floor((t - dt + 1e-3) / LabScenes.f(set, "cap", 1))) { LabCap.of(e, t); if (e.swirls.length > 0 && e.swirls[0] > 0) LabEddies.of(e, t); }
            for (String at : set.getOrDefault("states", "").split(":")) if (!at.isEmpty() && Math.abs(t - Float.parseFloat(at)) < dt / 2) LabState.save(e, "mushroom@" + ox + ":" + oz + ":" + burst, new File(out, "mushroom-" + at + ".state"));
            // run=: so many steps before a shot are drawn, per= frames each, on the past of the frames before, as the game draws; what the shot then shows standing still is what it should look like
            if (run > 0 && set.containsKey("cams") && shot < shots.length && t > Float.parseFloat(shots[shot]) - (run - .5) * dt) {
                String[] c = set.get("cams").split(",")[shot].split("/"); float[] at = aim(c, X, Z, far * east, far * south), from = {X + far * east, up, Z + far * south, at[0], base + Float.parseFloat(c[0]), at[1], Float.parseFloat(c[1])}; boolean last = t >= Float.parseFloat(shots[shot]) - 1e-3;
                if (drawn == 0) lab.screen().forget(); int per = (int) LabScenes.f(set, "per", 1), keep = e.picture.keep; e.picture.keep = (int) LabScenes.f(set, "past", keep); boolean film = LabScenes.f(set, "film", 0) > 0; BufferedImage seen = null;
                if (film) play.lit(LabScenes.f(set, "shine", 1)); for (int k = 1; k <= per; k++) { lab.relight = k == 1; e.picture.since(k == 1 ? dt / per : dt * (k - per) / per); seen = lab.frame(from, drawn == 0 ? null : from, drawn, dt / per, film || last && k == per); if (film) javax.imageio.ImageIO.write(seen, "png", new File(out, String.format("f%03d.png", drawn))); drawn++; } e.picture.keep = keep; if (last) { lab.sheet.add(seen); drawn = 0; }
            }
            // count=1 with take=: what the march reads a pixel where the cap is half of the frame's width, a sixth, a twentieth, and with the back turned to it, from this eye; the steps' bricks beside it
            if (set.containsKey("count") && set.containsKey("take") && e.whole.length > 0 && e.whole[3] > 0 && n % 4 == 0) {
                float ex = X + far * east, ez = Z + far * south, dx = e.whole[0] - ex, dy = e.whole[1] - up, dz = e.whole[2] - ez, away = (float) Math.sqrt(dx * dx + dy * dy + dz * dz); double[] shares = {.5, 1 / 6., .05, -.5}; play.lit(1); StringBuilder line = new StringBuilder();
                for (double share : shares) { float fov = (float) Math.toDegrees(2 * Math.atan(e.whole[3] / away / Math.abs(share) * 9 / 16)), k = share < 0 ? -1 : 1; float[] c = {ex, up, ez, ex + k * dx, up + k * dy, ez + k * dz, fov}; lab.screen().forget(); lab.relight = share == .5; lab.frame(c, null, 0, 0, false); e.picture.counted(); lab.relight = false; lab.frame(c, c, 1, 0, false); int[] got = e.picture.counted(); line.append(String.format(Locale.ROOT, "; %.3f of the width: %.1f a pixel, %.0f in matter (%.0f %%)", share, got[3] / (double) Math.max(got[2], 1), got[5] / (double) Math.max(got[4], 1), 100. * got[4] / Math.max(got[2], 1))); }
                System.out.printf(Locale.ROOT, "READS %.2f s, %.0f m off, %d bricks %s%s%n", t, away, e.bricksInUse(), java.util.Arrays.toString(e.bricksByLevel()), line);
            }
            // take=: an unbroken film of the cap, so many frames a second of the matter's time from the flash on, each on the past of those before: near-*.png, where the cap fills the frame, and far-*.png, where it is a sixteenth of its width. The camera goes by the cloud's law, so two engines are seen by the same one
            if (set.containsKey("take") && e.whole.length > 0 && e.whole[3] > 0 && Math.floor((t + 1e-3) * LabScenes.f(set, "take", 10)) > Math.floor((t - dt + 1e-3) * LabScenes.f(set, "take", 10))) {
                float ex = X + far * east, ez = Z + far * south, away = (float) Math.sqrt((e.whole[0] - ex) * (e.whole[0] - ex) + (e.whole[1] - up) * (e.whole[1] - up) + (e.whole[2] - ez) * (e.whole[2] - ez)); play.lit(LabScenes.f(set, "shine", 1));
                for (int v = 0; v < 2; v++) {
                    float high = e.whole[3] / away * (v == 0 ? 1.25f : 9), now[] = {ex, up, ez, e.whole[0], e.whole[1] - (v == 0 ? .15f * e.whole[3] : 0), e.whole[2], (float) Math.toDegrees(2 * Math.atan(high))}; if (v == 1) lab.turn(); lab.relight = v == 0; e.picture.since(0);
                    BufferedImage shownNow = lab.frame(now, took[v], filmed, t - tookAt, true); if (v == 1) lab.turn(); took[v] = now; javax.imageio.ImageIO.write(shownNow, "png", new File(out, String.format(Locale.ROOT, "%s-%06.2f.png", v == 0 ? "near" : "far", t)));
                }
                filmed++; tookAt = t; lab.relight = false;
            }
            if (shot >= shots.length || t < Float.parseFloat(shots[shot]) - 1e-3) continue;
            // shine=: how bright the eye sees the ball; eye: by its adaptation, as in the game (LabEye)
            double[] eyed = !"eye".equals(set.get("shine")) ? null : LabEye.exposure(t / size, kt, hob, surface, far / size, d.visibility(), ambient(set.getOrDefault("light", "noon")));
            float shine = eyed != null ? (float) eyed[0] : LabScenes.f(set, "shine", 1); if (eyed != null && LabScenes.f(set, "dim", 1) > 0) lab.light = MatterLab.Light.of(set.getOrDefault("light", "noon")).dimmed((float) eyed[1]);
            if (shine > 0) { System.out.printf(Locale.ROOT, "SHINE %.3f, the day %.3f%n", shine, eyed == null ? 1 : eyed[1]); play.lit(shine); }
            shot++; final float now = t; profile(e, t, kt, hob, surface, size, top, all.stream().filter(o -> o.total().heat() > 0 && o.keys().size() > 9).limit(8).mapToDouble(o -> o.shape(now).x()).average().orElse(0));
            lab.frames = 4; float law = (float) CloudModel.top(t / size, hob, kt, surface) * size;
            if (struckAt != null) System.out.println(LabOutline.of(e, struckAt[0], base, struckAt[1]));
            if (struckAt != null) lab.shoot((float) (eye.x - ox), (float) eye.y, (float) (eye.z - oz), struckAt[0], base + 14, struckAt[1], 50);
            else if (set.containsKey("cams")) { String[] c = set.get("cams").split(",")[shot - 1].split("/"); float[] at = aim(c, X, Z, far * east, far * south); lab.shoot(X + far * east, up, Z + far * south, at[0], base + Float.parseFloat(c[0]), at[1], Float.parseFloat(c[1]));
                // plain=1: each shot again without the drawn detail, to see what of the form is in the matter
                if (LabScenes.f(set, "plain", 0) > 0) { e.picture.detail = 0; lab.screen().forget(); lab.shoot(X + far * east, up, Z + far * south, at[0], base + Float.parseFloat(c[0]), at[1], Float.parseFloat(c[1])); e.picture.detail = 1; lab.screen().forget(); } }
            else if (set.containsKey("eye")) lab.shoot(X, up, Z - far, X, base + LabScenes.f(set, "eye", 130), Z, LabScenes.f(set, "crop", 50));
            else if (set.containsKey("yaw")) { for (String y : set.get("yaw").split(":")) { double turn = Math.toRadians(Float.parseFloat(y)); lab.shoot(X + 6000 * (float) Math.sin(turn), base + 185, Z - 6000 * (float) Math.cos(turn), X, base + 1650, Z, 19); } }
            else { lab.shoot(X, base + 2, Z - 1.7f * law, X, base + .5f * law, Z, 50); lab.shoot(X - 1.7f * law, base + 2, Z, X, base + .5f * law, Z, 50); }
            lab.save("mushroom", 4); if (lab.ends > 0) javax.imageio.ImageIO.write(lab.sheet.get(lab.sheet.size() - 1), "png", new File(out, "edge.png"));
        }
        if (tally != null) {
            double k = sums[MatterGrid.LEVELS + 1], span = tally[1] - tally[0], small = (sums[0] + sums[1] + sums[2]) / k, wide = sums[MatterGrid.LEVELS] / k; StringBuilder by = new StringBuilder(); for (int l = 0; l < MatterGrid.LEVELS; l++) by.append(String.format(Locale.ROOT, " %.1f", sums[l] / k));
            boolean good = small <= LabScenes.f(set, "small", Float.POSITIVE_INFINITY) && wide >= LabScenes.f(set, "wide", 0) && sums[MatterGrid.LEVELS + 2] / span <= LabScenes.f(set, "parts", Float.POSITIVE_INFINITY);
            System.out.printf(Locale.ROOT, "TALLY %.1f to %.1f s: bricks by level%s; of cells up to 2 m %.1f; tight %.2f; %.1f steps a second in %.1f parts%s%n", tally[0], tally[1], by, small, wide, k / span, sums[MatterGrid.LEVELS + 2] / span, good ? "" : ": FAILS"); if (!good) System.exit(1);
        }
        if (afloat != null && !afloat.end() || unlike) System.exit(1);
    }

    /** The sky's light in the game at the hour a light of the lab is of (WorldLight.ambient): a clear midnight, the sunset of 12700 ticks, else day. */
    private static double ambient(String light) { return switch (light) { case "dark" -> .17; case "dusk", "side" -> .39; default -> 1; }; }

    /** Where a camera at {@code dx}, {@code dz} from the burst looks: at it, or turned right by the third number of {@code cams=}, degrees. */
    private static float[] aim(String[] cam, float X, float Z, float dx, float dz) {
        double turn = cam.length > 2 ? Math.toRadians(Float.parseFloat(cam[2])) : 0, c = Math.cos(turn), s = Math.sin(turn);
        return new float[]{(float) (X + dx - dx * c + dz * s), (float) (Z + dz - dz * c - dx * s)};
    }

    private static void slice(MatterEngine e, float X, float Z, float east, float south, int base, double front, float beside, File to) throws java.io.IOException {
        var m = volume(e.m); int W = e.ax * MatterEngine.PAD, H = e.ay * MatterEngine.PAD; BufferedImage i = new BufferedImage(1100, 160, BufferedImage.TYPE_INT_RGB);
        for (int a = 0; a < 1100; a++) for (int c = 0; c < 160; c++) { double r = front + 50 - .5 * a, y = 80 - .5 * c, x = X + r * east + beside * south, z = Z + r * south - beside * east;
            for (int l = 0; l < e.grid.deep; l++) { double g = MatterGrid.ACROSS[l], h = MatterGrid.UP[l]; int bx = (int) Math.floor(x / g / 16), by = (int) Math.floor((y + base) / h / 16), bz = (int) Math.floor(z / g / 16); Brick b = e.grid.get(l, bx, by, bz); if (b == null) continue;
                int q = 4 * (((b.slot / (e.ax * e.ay) * MatterEngine.PAD + (int) Math.floor(z / g) - 16 * bz + 1) * H + b.slot / e.ax % e.ay * MatterEngine.PAD + (int) Math.floor((y + base) / h) - 16 * by + 1) * W + b.slot % e.ax * MatterEngine.PAD + (int) Math.floor(x / g) - 16 * bx + 1);
                int v = (int) Math.min(510 * (m.get(q + 1) + m.get(q + 2)), 255); i.setRGB(a, c, v << 16 | v << 8 | (l % 2 == 0 ? v : v / 2)); break; } }
        System.out.printf(Locale.ROOT, "SLICE front %.0f", front);
        for (int l = 0; l < e.grid.deep; l++) for (int k = 0; k < 40; k++) { double r = front + 50 - 2 * k, x = X + r * east + beside * south, z = Z + r * south - beside * east, y = 1.; double g = MatterGrid.ACROSS[l], h = MatterGrid.UP[l]; int bx = (int) Math.floor(x / g / 16), by = (int) Math.floor((y + base) / h / 16), bz = (int) Math.floor(z / g / 16); Brick b = e.grid.get(l, bx, by, bz);
            if (k == 0) System.out.printf("%n L%d:", l); if (b == null) { System.out.print(" -"); continue; }
            int q = 4 * (((b.slot / (e.ax * e.ay) * MatterEngine.PAD + (int) Math.floor(z / g) - 16 * bz + 1) * H + b.slot / e.ax % e.ay * MatterEngine.PAD + (int) Math.floor((y + base) / h) - 16 * by + 1) * W + b.slot % e.ax * MatterEngine.PAD + (int) Math.floor(x / g) - 16 * bx + 1);
            System.out.printf(Locale.ROOT, " %.2f", m.get(q + 1) + m.get(q + 2)); }
        System.out.println(); javax.imageio.ImageIO.write(i, "png", to);
    }

    private static Map<Long, double[]> before = Map.of();
    /** The front's in the default world, m/s. */
    private static final double SPEED = 206;

    /** How uneven the top of the dust is behind the front, on the way to the eye: columns 8 m wide, the height with half a depth of dust over it, by how far behind the front. */
    private static void relief(MatterEngine e, float X, float Z, float east, float south, int base, double front) {
        var m = volume(e.m); int W = e.ax * MatterEngine.PAD, H = e.ay * MatterEngine.PAD; Map<Long, java.util.TreeMap<Double, Double>> columns = new java.util.HashMap<>();
        for (Brick b : e.grid.at) if (b != null) { float g = MatterGrid.ACROSS[b.level], h = MatterGrid.UP[b.level]; if (g > 8) continue;
            for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                if (b.level > 0 && e.grid.get(b.level - 1, 2 * b.x + x / 8, 2 * b.y + y / 8, 2 * b.z + z / 8) != null) continue;
                double px = (b.x * 16 + x + .5) * g, pz = (b.z * 16 + z + .5) * g, Y = (b.y * 16 + y + .5) * h - base, r = Math.hypot(px - X, pz - Z); if (Y < 0 || Y > 80 || r > front || r < front - 400 || Math.abs((px - X) * south - (pz - Z) * east) > 200) continue;
                int i = 4 * (((b.slot / (e.ax * e.ay) * MatterEngine.PAD + z + 1) * H + b.slot / e.ax % e.ay * MatterEngine.PAD + y + 1) * W + b.slot % e.ax * MatterEngine.PAD + x + 1); double d = (m.get(i + 1) + m.get(i + 2)) * g * g * h / 64;
                if (d > 0) columns.computeIfAbsent(((long) Math.floor(px / 8) << 32) ^ ((long) Math.floor(pz / 8) & 0xffffffffL), k -> new java.util.TreeMap<>(java.util.Comparator.reverseOrder())).merge(Y, d, Double::sum); } }
        List<List<Double>> tops = new ArrayList<>(); for (int i = 0; i < 8; i++) tops.add(new ArrayList<>()); double depth = 0; int n = 0; Map<Long, double[]> now = new java.util.HashMap<>();
        for (var c : columns.entrySet()) { double px = ((int) (c.getKey() >> 32) + .5) * 8, pz = (c.getKey().intValue() + .5) * 8, sum = 0, top = 0, last = 0, over = 0;
            // between the cells the depth goes evenly
            for (var y : c.getValue().entrySet()) { over = sum; sum += y.getValue(); if (top == 0 && sum > .5) { top = y.getKey() + (last > 0 ? (last - y.getKey()) * (.5 - (.5 - over) / y.getValue()) : 0); } last = y.getKey(); }
            depth += sum; n++; now.put(c.getKey(), new double[]{top, front - Math.hypot(px - X, pz - Z)}); tops.get(Math.clamp((int) ((front - Math.hypot(px - X, pz - Z)) / 50), 0, 7)).add(top); }
        StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "relief, m (P10 P50 P90), depth %.1f:", depth / Math.max(n, 1))); for (int i = 0; i < 8; i++) { var l = tops.get(i); if (l.size() < 9) continue; l.sort(null); s.append(String.format(Locale.ROOT, " %d m %.0f %.0f %.0f |", i * 50 + 25, l.get(l.size() / 10), l.get(l.size() / 2), l.get(l.size() * 9 / 10))); } System.out.println(s);
        // the mass .3 to 1.6 s behind the front, as the reference's was measured: how many places rose and sank by over 1 m since the last time, a quarter of a second ago, and how deep the hollows are within 20 m
        double rose = 0, sank = 0; List<Double> hollows = new ArrayList<>(); int seen = 0;
        for (var c : now.entrySet()) { double[] v = c.getValue(), old = before.get(c.getKey()); if (v[1] < .3 * SPEED || v[1] > 1.6 * SPEED) continue;
            if (old != null && old[1] > 0) { seen++; if (v[0] - old[0] > 1) rose++; if (v[0] - old[0] < -1) sank++; }
            double low = v[0], high = v[0]; int round = 0; for (int i = -1; i < 2; i++) for (int j = -1; j < 2; j++) { double[] o = now.get(((c.getKey() >> 32) + i << 32) ^ ((long) (c.getKey().intValue() + j) & 0xffffffffL)); if (o != null) { round++; low = Math.min(low, o[0]); high = Math.max(high, o[0]); } } if (round == 9) hollows.add(high - low); }
        hollows.sort(null); if (seen > 20 && hollows.size() > 20) System.out.printf(Locale.ROOT, "ALIVE .3 to 1.6 s behind: rose %.0f %%, sank %.0f %%, crest to hollow within 20 m %.1f m (half of places), %.1f (a tenth), of %d places%n", 100 * rose / seen, 100 * sank / seen, hollows.get(hollows.size() / 2), hollows.get(hollows.size() * 9 / 10), seen);
        before = now;
    }

    /** The dust within 25 m of the eye by height over the ground: its mean extinction, 1/m, and the share of places with next to none. */
    private static void round(MatterEngine e, int base) {
        var m = volume(e.m); int W = e.ax * MatterEngine.PAD, H = e.ay * MatterEngine.PAD; float[] eye = new float[3]; e.eyeAt(eye); double[] ends = {0, 1, 2, 4, 8, 12, 16, 20, 25, 30, 40}, d = new double[10], v = new double[10], none = new double[10];
        for (Brick b : e.grid.at) if (b != null) { float g = MatterGrid.ACROSS[b.level], h = MatterGrid.UP[b.level]; if (g > 8) continue;
            for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                if (b.level > 0 && e.grid.get(b.level - 1, 2 * b.x + x / 8, 2 * b.y + y / 8, 2 * b.z + z / 8) != null) continue;
                double Y = (b.y * 16 + y + .5) * h - base; if (Math.hypot((b.x * 16 + x + .5) * g - eye[0], (b.z * 16 + z + .5) * g - eye[2]) > 25 || Y < 0) continue; int k = 0; while (k < 10 && Y >= ends[k + 1]) if (++k == 10) break; if (k == 10) continue;
                int i = 4 * (((b.slot / (e.ax * e.ay) * MatterEngine.PAD + z + 1) * H + b.slot / e.ax % e.ay * MatterEngine.PAD + y + 1) * W + b.slot % e.ax * MatterEngine.PAD + x + 1); double a = m.get(i + 1) + m.get(i + 2), w = g * g * h; d[k] += a * w; v[k] += w; if (a < .02) none[k] += w; } }
        StringBuilder s = new StringBuilder("round the eye, 1/m (clear, %):"); for (int k = 0; k < 10; k++) s.append(String.format(Locale.ROOT, " %.0f m %.2f (%.0f)", ends[k], d[k] / Math.max(v[k], 1e-9), 100 * none[k] / Math.max(v[k], 1e-9))); System.out.println(s);
    }

    /** Where the bricks are: by level, how far from the burst and from the eye, how high. */
    private static void bricks(MatterEngine e, float X, float Z, int base) {
        java.util.TreeMap<String, Integer> many = new java.util.TreeMap<>(); float[] eye = new float[3]; e.eyeAt(eye);
        for (Brick b : e.grid.at) if (b != null) {
            float s = MatterGrid.ACROSS[b.level] * 16, t = MatterGrid.UP[b.level] * 16, x = (b.x + .5f) * s - X, z = (b.z + .5f) * s - Z, y = b.y * t - base; double r = Math.hypot(x, z), d = Math.hypot(x + X - eye[0], z + Z - eye[2]);
            many.merge(String.format(Locale.ROOT, "cells %3.0f m, %s, %4.0f m out, %4.0f m off%s", MatterGrid.ACROSS[b.level], y > 100 ? "aloft" : "low  ", Math.floor(r / 500) * 500, Math.floor(d / 500) * 500, b.empty ? ", empty" : ""), 1, Integer::sum);
        }
        many.forEach((k, v) -> { if (v > 3) System.out.println("  " + v + ": " + k); });
    }

    /** Fires on the floors of the houses nearest to the eye. */
    private static List<Vec3> hearths(Vec3 eye, int houses) {
        return HOUSES.stream().sorted(java.util.Comparator.comparingDouble(h -> Math.hypot(h[0] + h[3] / 2. - eye.x, h[2] + h[4] / 2. - eye.z))).limit(houses).flatMap(h -> java.util.stream.IntStream.range(0, h[5]).mapToObj(f -> new Vec3(h[0] + h[3] / 4. + .5, h[1] + 5 * f + 1.5, h[2] + h[4] / 2. + .5))).toList();
    }

    /** The houses of the last {@link #quarter}: the world's low corner, width and depth, storeys. */
    private static final List<int[]> HOUSES = new ArrayList<>();

    /** A quarter of a city of real blocks in the land: {@code x:z:side:tall:seed}, its low corner at the world's x and z, houses with rooms, windows, doors, holes in their roofs, yards. */
    static LabWorld quarter(LabWorld land, String words, int ox, int oz, int base) {
        HOUSES.clear(); String[] q = words.split(":"); int x0 = Integer.parseInt(q[0]) - ox, z0 = Integer.parseInt(q[1]) - oz, side = Integer.parseInt(q[2]), tall = Integer.parseInt(q[3]); java.util.Random r = new java.util.Random(Long.parseLong(q[4]));
        LabWorld w = new LabWorld(x0, z0, side, side, base - 16, base + tall + 8); w.ground = land.ground; w.game = true; w.view = land.view; w.hills = land.hills; w.box(x0, base - 16, z0, x0 + side, base, z0 + side, 1); w.box(x0, base, z0, x0 + side, base + tall + 8, z0 + side, 0);
        for (int x = x0 + 3; x < x0 + side - 24; x += 22 + r.nextInt(5)) for (int z = z0 + 3 + r.nextInt(4); z < z0 + side - 22; z += 19 + r.nextInt(5)) {
            int wx = 12 + r.nextInt(8), wz = 10 + r.nextInt(8), floors = 1 + r.nextInt(tall / 5);
            HOUSES.add(new int[]{x + ox, base, z + oz, wx, wz, floors});
            for (int f = 0; f < floors; f++) {
                int y = base + 5 * f; w.box(x, y, z, x + wx, y + 5, z + wz, 2); w.box(x + 1, y + (f == 0 ? 0 : 1), z + 1, x + wx - 1, y + 5, z + wz - 1, 0); w.box(x + wx / 2, y, z + 1, x + wx / 2 + 1, y + 5, z + wz - 1, 2); w.box(x + wx / 2, y + 1, z + 3, x + wx / 2 + 1, y + 3, z + 4, 0);
                for (int i = 2; i < wx - 2; i += 3) if (r.nextInt(4) > 0) w.box(x + i, y + 2, z, x + i + 1, y + 4, z + (r.nextBoolean() ? wz : 1), 0); w.box(x + 2, y, z + 2, x + 3, y + 1, z + 4, 0);
            }
            int roof = r.nextInt(3); if (roof > 0) { w.box(x, base + 5 * floors, z, x + wx, base + 5 * floors + 1, z + wz, 2); if (roof == 1) w.box(x + 3, base + 5 * floors, z + 3, x + 4, base + 5 * floors + 1, z + 4, 0); }
        }
        w.quarter(); return w;
    }

    private static final java.util.Random FALLS = new java.util.Random(11);

    /** What the wave breaks as it passes ({@code many} pieces a step): holes in walls and roofs, houses down to rubble. */
    private static void falls(LabWorld w, float x, float z, int base, float t, float many, double kt) {
        double front = 0; while (ua.zentix.incoming.nuclear.model.HobBlast.arrivalSeconds(front + 10, 0, kt) < t - .05 && front < 5000) front += 10; boolean any = false; if (front < 10) return;
        for (int i = 0; i < many; i++) {
            int a = w.x0 + FALLS.nextInt(w.nx), b = w.z0 + FALLS.nextInt(w.nz), wx = 2 + FALLS.nextInt(18), wz = 2 + FALLS.nextInt(18), y = base + FALLS.nextInt(w.ny - 16); if (Math.hypot(a - x, b - z) > front) continue; any = true;
            w.box(a, y, b, a + wx, base + w.ny, b + wz, 0); if (FALLS.nextInt(3) == 0) w.box(a, base, b, a + wx, base + 1 + FALLS.nextInt(4), b + wz, 2);
        }
        if (any) w.changed(0);
    }

    /** The burst that the words tell of ({@link Detonated#words}); what they leave out is a plain day's. */
    static Detonated burst(Map<String, String> set) {
        double kt = number(set, "kt", 15), hob = number(set, "hob", 0), base = number(set, "base", 65); float size = LabScenes.f(set, "size", 1);
        boolean surface = LabScenes.f(set, "surface", hob < FireballModel.maxRadius(kt, true) ? 1 : 0) > 0; // as NuclearWarhead.geometry
        Ground earth = Ground.valueOf(set.getOrDefault("earth", "turf").toUpperCase(Locale.ROOT)); boolean sea = LabScenes.f(set, "sea", earth == Ground.WATER ? 1 : 0) > 0;
        Wind wind = set.containsKey("windspeed") ? new Wind(number(set, "winddir", 0), number(set, "windspeed", 0)) : low(LabScenes.f(set, "wind", -3.1f), LabScenes.f(set, "windz", 0));
        Detonation d = new Detonation(1, new Vec3(number(set, "x", 0), base + hob * size, number(set, "z", 0)), base, kt, surface, 0, (float) wind.direction(), (float) wind.speed(), LabScenes.f(set, "visibility", 20_000), Long.parseLong(set.getOrDefault("seed", "5")), size, true,
                LabScenes.f(set, "wave", .6f), 6000, LabScenes.f(set, "fires", 1) > 0);
        return new Detonated(d, sea, earth, Detonated.cap(d));
    }

    private static double number(Map<String, String> set, String k, double d) { return set.containsKey(k) ? Double.parseDouble(set.get(k)) : d; }

    /** The world's wind whose low air goes by so many m/s to the east and the south. */
    static Wind low(double x, double z) { return new Wind(Math.atan2(z, x), Math.hypot(x, z) / new Wind(0, 1).low().speed()); }

    private static final int[] RIDGES = {63, 61, 63, 64, 67, 60, 67, 59, 66, 63, 63, 66, 66, 66, 63, 65, 63, 68, 71, 77, 70, 70, 68, 62, 63, 71, 62, 65, 62, 63, 64, 63, 62, 65, 59, 62, 62, 63, 66, 69, 64, 68, 63, 62, 62, 63, 71, 79, 71, 66, 65, 69, 79, 85, 75, 65, 62, 62, 74, 119, 146, 137, 76, 79, 71, 68, 67, 64, 62, 63, 71, 104, 124, 109, 86, 79, 70, 67, 62, 69, 65, 79, 68, 62, 63, 71};
    /** Over the ground of the burst, m, so many times 50 m from it. */
    private static double ridge(double at) { at = Math.clamp(Math.abs(at), 0, RIDGES.length - 1.001); int i = (int) at; double f = at - i; f = f * f * (3 - 2 * f); return RIDGES[i] + f * (RIDGES[i + 1] - RIDGES[i]) - RIDGES[0]; }

    /** The land under the burst at the engine's {@code X}, {@code Z}: flat, or {@code relief=}, {@code town=}, {@code map=}, {@code pit=}, by the world's places. */
    private static LabWorld land(Map<String, String> set, float X, float Z, int ox, int oz, int base, double kt, float size, Ground earth) throws java.io.IOException {
        double relief = LabScenes.f(set, "relief", 0), town = LabScenes.f(set, "town", 0); LabWorld w = new LabWorld((int) X - 64, (int) Z - 64, 128, 128, base - 16 - (int) (2 * relief), base + 32); w.ground = earth.dust; w.game = true; w.view = (int) LabScenes.f(set, "view", w.view); java.util.function.IntBinaryOperator land;
        if (set.containsKey("map")) { var world = map(set.get("map")); int off = (int) LabScenes.f(set, "origin", 0); land = (x, z) -> world.applyAsInt(x + off, z + off) + (town > 0 ? houses(x + off, z + off, town) : 0); }
        // hills=: hills and valleys that high all over, some 130 to 300 m wide; ridges=1: low land with single ridges of 40 to 80 m, as it was measured in a world from a burst to an eye 4290 m south of it. stand= is over the burst's ground
        else if (LabScenes.f(set, "hills", 0) > 0) { double tall = LabScenes.f(set, "hills", 0), o = LabScenes.rolling(0, 0, tall, -1000); land = (x, z) -> base + (int) Math.round(LabScenes.rolling(x, z, tall, -1000) - o); }
        else if (LabScenes.f(set, "ridges", 0) > 0) land = (x, z) -> base + (int) Math.round(ridge((z + 90 * Math.sin(x / 310.) + 40 * Math.sin(x / 97.)) / 50));
        else land = relief > 0 ? (x, z) -> land(x, z, base, relief, town) : (x, z) -> base;
        // over the crater of an earlier burst of the same yield: its floor is zero
        if (LabScenes.f(set, "pit", 0) > 0) { double wide = CraterModel.radius(kt, CraterModel.Soil.DRY) * size, deep = CraterModel.depth(kt, CraterModel.Soil.DRY) * size; w.hills = (x, z) -> { double d = Math.hypot(x - X, z - Z); return base + (int) Math.round(deep - CraterModel.bowl(d, wide, deep) + CraterModel.rim(d, wide, deep)); }; }
        else if (set.containsKey("lake")) {      // its water lies as low as the lowest land
            int[] l = java.util.Arrays.stream(set.get("lake").split(":")).mapToInt(Integer::parseInt).toArray(); int low = base - (int) Math.round(LabScenes.f(set, "hills", 0) > 0 ? LabScenes.rolling(0, 0, LabScenes.f(set, "hills", 0), -1000) : 2); w.hills = (x, z) -> x + ox >= l[0] && x + ox < l[2] && z + oz >= l[1] && z + oz < l[3] ? low : land.applyAsInt(x + ox, z + oz); }
        else w.hills = (x, z) -> land.applyAsInt(x + ox, z + oz);
        if (LabScenes.f(set, "read", 1) > 0) w.far = ua.zentix.matter.blocks.LabCells.ground(w.hills);
        return w;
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

    /**
     * A burst's cloud rises over its own ground whatever else gives its matter meanwhile at another height, a wall that falls or a charge: the air drawn into its stem is the same, step by step, as with nothing beside it.
     * What is beside it is next to nothing, 300 m off, over ground {@code high=} m from the burst's, from second {@code from=} on.
     */
    static void grounds(Map<String, String> set) throws Exception {
        LabPlay play = null; List<double[]> alone = new ArrayList<>(); boolean good = true; float from = LabScenes.f(set, "from", .8f), end = LabScenes.f(set, "end", 1.2f); set.putIfAbsent("size", ".1"); set.putIfAbsent("kt", "15"); set.putIfAbsent("seed", "5");
        for (float high : new float[]{0, LabScenes.f(set, "high", 40)}) {
            Detonated of = burst(set); Detonation d = of.d(); int base = (int) d.groundY(); MatterLab lab = new MatterLab(land(set, 0, 0, 0, 0, base, d.yieldKt(), d.scale(), of.earth()), (int) LabScenes.f(set, "slots", 192), new File(".")); Vec3 eye = new Vec3(0, base + 30, -400);
            play = play == null ? new LabPlay(lab, eye) : new LabPlay(lab, eye, play.matter, play.air); LabPlay now = play; now.air.wind(new Wind(d.windDir(), d.windSpeed()));
            of.give((s, at, ground, seed, kept) -> now.matter.add(s, at, ground, 0, seed), () -> 1, a -> a, () -> false);
            if (high != 0) now.at(from, () -> now.matter.add(MatterSource.of(List.of(Emitter.steady(Amounts.matter(0, 1e-3, 0, 0), 0, 60, ua.zentix.matter.source.Shape.ball(0, 0, 0, 2), Dust.EARTH, 0, 1))), new Vec3(300, base + 5, 0), base + high, from, 7));
            now.begin(0, 0, 0); double most = 0, off = 0; int k = 0;
            for (float t = 0; t < end - 1e-3; k++) {
                t += now.step(); ua.zentix.matter.source.Shape c = of.cap().apply(t); double r = c.radius() * .5, up = rises(lab.engine, c.x(), base, base + c.y() - .5 * c.height(), c.z(), r);
                if (high == 0) alone.add(new double[]{t, up}); else { double was = alone.get(k)[1]; most = Math.max(most, Math.abs(was)); if (Math.abs(up - was) > Math.abs(off)) off = up - was; }
                if (LabScenes.f(set, "log", 0) > 0) System.out.printf(Locale.ROOT, "%.2f s, beside it %+.0f m: the stem's air rises at %.2f m/s, ground %.0f%n", t, high, up, lab.engine.law.ground);
            }
            if (high != 0) { boolean fine = Math.abs(off) < .02 * most; good &= fine; System.out.printf(Locale.ROOT, "%s: beside it something over ground %+.0f m, the air under the cloud %+.2f m/s off at most, of %.2f%n", fine ? "grounds" : "FAILED grounds", high, off, most); }
            now.matter.reset();
        }
        if (!good) System.exit(1);
    }

    /**
     * A player who joins {@code late=} s after a small burst: its cloud is there whole in the frame after its past is done, and a wall that the wave breaks only then does not begin that past again (that makes a new engine, which the lab has no blocks for: it ends in an error).
     * {@code ball=1}: something stands in for it that long, and it fades in over that instead.
     */
    static void joined(Map<String, String> set) throws Exception {
        float late = LabScenes.f(set, "late", 4); set.putIfAbsent("size", ".1"); Detonated of = burst(set); Detonation d = of.d(); int base = (int) d.groundY();
        MatterLab lab = new MatterLab(land(set, 0, 0, 0, 0, base, d.yieldKt(), d.scale(), of.earth()), (int) LabScenes.f(set, "slots", 64), new File(".")); LabPlay play = new LabPlay(lab, new Vec3(0, base + 30, -400)); Matter matter = play.matter; play.air.wind(new Wind(d.windDir(), d.windSpeed()));
        boolean ball = LabScenes.f(set, "ball", 0) > 0; Matter.Event cloud = of.give((s, at, ground, seed, kept) -> matter.add(s, at, ground, 0, seed), () -> 1, a -> a, () -> false).cloud().relieves(() -> ball); play.join(late);
        boolean unseen = cloud.seen() == 0; play.to(late + .025); unseen &= matter.past() && matter.shown == 0 && cloud.seen() == 0;
        matter.add(MatterSource.of(List.of(Emitter.steady(Amounts.matter(0, 1, 0, 0), late + .1, late + 1, ua.zentix.matter.source.Shape.ball(0, 0, 0, 2), Dust.EARTH, 0, 1))), new Vec3(300, base + 5, 0), base, 0, 7);
        play.to(late + .075); boolean good = unseen && matter.engine == lab.engine && !matter.past() && cloud.seen() == matter.shown && (ball ? matter.shown > 0 && matter.shown < .1 : matter.shown == 1);
        System.out.printf(Locale.ROOT, "%s: %.2f s after the join %.0f %% of the cloud is shown, the engine is %.2f s old, %s%n", good ? "joined" : "FAILED joined", .075, 100 * matter.shown, lab.engine.time(), matter.engine == lab.engine ? "its past was run once" : "its past began again"); if (!good) System.exit(1);
    }

    /** A burst of {@code kt=15 size=.1} (as {@link #joined}) and its waves, begun at the clock's 0, for the scene {@code gap}; {@code was}: the play before it, null: none. */
    static LabPlay play(Map<String, String> set, @org.jetbrains.annotations.Nullable LabPlay was, File out) throws Exception {
        set.putIfAbsent("size", ".1"); set.putIfAbsent("seed", "5"); Detonated of = burst(set); Detonation d = of.d(); int base = (int) d.groundY(); MatterLab lab = new MatterLab(land(set, 0, 0, 0, 0, base, d.yieldKt(), d.scale(), of.earth()), (int) LabScenes.f(set, "slots", 192), out); Vec3 eye = new Vec3(0, base + 30, -400);
        LabPlay play = was == null ? new LabPlay(lab, eye) : new LabPlay(lab, eye, was.matter, was.air); play.air.wind(new Wind(d.windDir(), d.windSpeed())); of.give((s, at, ground, seed, kept) -> play.matter.add(s, at, ground, 0, seed), () -> 1, a -> a, () -> false); return play;
    }

    /**
     * The air's clock goes on by {@code leap=} s at once when a burst is {@code at=} s old, and its own clock does not: a client that stood still, whose server then says how long. The burst goes on as if nothing had been, pixel by pixel; {@code catches=1}: its own clock then runs
     * three times as fast until it has the same time, and its fire never stands higher than {@code over=} times that of the burst with one clock, at the same age.
     */
    static void clocks(File out, Map<String, String> set) throws Exception {
        double at = LabScenes.f(set, "at", .5f), leap = LabScenes.f(set, "leap", 3), end = LabScenes.f(set, "end", 1.5f); boolean catches = LabScenes.f(set, "catches", 0) > 0; double most = 0; int off = 0; List<double[]> alone = new ArrayList<>(); List<int[]> seen = new ArrayList<>(); LabPlay play = null;
        set.putIfAbsent("size", ".1"); set.putIfAbsent("seed", "5"); Detonated of = burst(set); Detonation d = of.d(); int base = (int) d.groundY();
        for (int k = 0; k < 2; k++) {
            if (play != null) { for (Matter.Event e : List.copyOf(play.matter.events())) e.stop(); play.matter.again(); }
            MatterLab lab = new MatterLab(land(set, 0, 0, 0, 0, base, d.yieldKt(), d.scale(), of.earth()), (int) LabScenes.f(set, "slots", 192), out); Vec3 eye = new Vec3(0, base + 30, -400); play = play == null ? new LabPlay(lab, eye) : new LabPlay(lab, eye, play.matter, play.air); play.air.wind(new Wind(d.windDir(), d.windSpeed()));
            LabPlay now = play; double[] behind = {0}; of.give((s, where, ground, seed, kept) -> now.matter.add(s, where, ground, 0, seed).clock(() -> now.air.now - behind[0]), () -> 1, a -> a, () -> false); play.begin(0, 0, 0); float[] camera = {0, base + 30, -400, 0, base + 40, 0, 60};
            for (int n = 1; n / 20. - (k == 1 && catches ? behind[0] : 0) <= end + 1e-6 && n < 400; n++) {
                double t = n / 20.; if (k == 1 && n == Math.round(at * 20)) behind[0] = leap; else if (k == 1 && catches) behind[0] = Math.max(behind[0] - .1, 0);
                BufferedImage i = play.frame(t + (k == 1 && t >= at - 1e-6 ? leap : 0), camera, 1); double age = play.air.now - behind[0]; if (age > end + 1e-6) break; double top = fire(lab.engine, base); int[] p = i.getRGB(0, 0, i.getWidth(), i.getHeight(), null, 0, i.getWidth()); if (n % 5 == 0) lab.sheet.add(i);
                if (k == 0) { alone.add(new double[]{age, top}); seen.add(p); continue; }
                double by = 0; for (double[] a : alone) if (a[0] <= age + 1e-6) by = Math.max(by, a[1]); most = Math.max(most, top / Math.max(by, 1)); if (!catches) for (int q = 0; q < p.length; q++) if (p[q] != seen.get(n - 1)[q]) off++;
            }
            lab.save("clocks-" + (k == 0 ? "one" : "two"), 3);
        }
        boolean good = off == 0 && most <= LabScenes.f(set, "over", 1.15f); System.out.printf(Locale.ROOT, "%s: the air's clock %.1f s ahead of a burst of %.2f s, its fire stands at most %.2f times as high as with one clock%s%n", good ? "clocks" : "FAILED clocks", leap, at, most, catches ? "" : ", " + off + " pixels differ"); if (!good) System.exit(1);
    }

    /** How high over the ground the hot gas reaches, m. */
    private static double fire(MatterEngine e, double base) {
        java.nio.FloatBuffer m = volume(e.m); int w = e.ax * MatterEngine.PAD, h = e.ay * MatterEngine.PAD; double top = 0, most = 0; for (int pass = 0; pass < 2; pass++) for (Brick b : e.grid.at) if (b != null) for (int k = 0; k < 16; k++) for (int j = 0; j < 16; j++) for (int i = 0; i < 16; i++) {
            float heat = m.get(4 * (((b.slot / (e.ax * e.ay) * MatterEngine.PAD + k + 1) * h + b.slot / e.ax % e.ay * MatterEngine.PAD + j + 1) * w + b.slot % e.ax * MatterEngine.PAD + i + 1) + 3); if (pass == 0) most = Math.max(most, heat); else if (heat > .2 * most) top = Math.max(top, (b.y * 16 + j + 1) * MatterGrid.UP[b.level] - base);
        }
        return top;
    }

    /** The mean speed up of the air in an upright column, m/s, over the cells no finer one holds. */
    private static double rises(MatterEngine e, double x, double low, double high, double z, double r) {
        java.nio.FloatBuffer u = volume(e.u); int w = e.ax * MatterEngine.PAD, h = e.ay * MatterEngine.PAD; double sum = 0, all = 0;
        for (Brick b : e.grid.at) if (b != null) for (int k = 0; k < 16; k++) for (int j = 0; j < 16; j++) for (int i = 0; i < 16; i++) {
            double c = MatterGrid.ACROSS[b.level], up = MatterGrid.UP[b.level], y = (b.y * 16 + j) * up; if (y < low || y > high || Math.hypot((b.x * 16 + i + .5) * c - x, (b.z * 16 + k + .5) * c - z) > r || held(b, i, j, k)) continue;
            sum += c * c * up * u.get(4 * (((b.slot / (e.ax * e.ay) * MatterEngine.PAD + k + 1) * h + b.slot / e.ax % e.ay * MatterEngine.PAD + j + 1) * w + b.slot % e.ax * MatterEngine.PAD + i + 1) + 1); all += c * c * up;
        }
        return all == 0 ? 0 : sum / all;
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
    static int land(int x, int z, int base, double relief, double town) {
        double h = relief * (Math.sin(x / 170.) * Math.cos(z / 130.) + .3 * Math.sin(x / 23. + z / 31.)), r = Math.hypot(x, z); int g = base + (int) Math.round(h);
        int a = Math.floorDiv(x, 24), b = Math.floorDiv(z, 24); long q = (a * 73856093L ^ b * 19349663L) * 0x9E3779B97F4A7C15L >>> 40;
        if (r < 1200 && Math.floorMod(x, 24) < 16 && Math.floorMod(z, 24) < 14 && q % 3 > 0) g += (int) (town * (.2 + .8 * (q >> 4 & 255) / 255.));
        return Math.max(g, 62);
    }

    /** Where the cloud's own water and dust are, beside the law, in metres of life: half-width by height, the top 2 % of it, and how far the wind has it there, blocks, beside where its lift is given. */
    private static void profile(MatterEngine e, double t, double kt, double hob, boolean surface, double size, double top, double given) {
        int n = 24; double[] m = new double[n], r = new double[n], x = new double[n]; double all = 0, b = 1e6, step = 1.5 * top / n;
        for (int i = 0; i < n; i++) { double[] h = e.held(new double[]{-b, i * step, -b, b, (i + 1) * step - 1e-3, b}); m[i] = h[4]; all += h[4]; x[i] = h[11] / Math.max(h[0] + h[1], 1e-9); r[i] = Math.sqrt(2 * h[13] / Math.max(h[0] + h[1], 1e-9)); }
        double over = 0; int k = n - 1; while (k > 0 && (over += m[k]) < .02 * all) k--;
        MushroomModel.Shape s = MushroomModel.shape(t / size, kt, hob, surface); StringBuilder line = new StringBuilder();
        for (int i = 0; i < n; i++) line.append(String.format(Locale.ROOT, " %.0f:%.0f/%.0f%%>%.0f", (i + .5) * step / size, r[i] / size, 100 * m[i] / all, x[i]));
        System.out.printf(Locale.ROOT, "PROFILE t=%.0f top %.0f law %.0f, cap radius law %.0f, bottom law %.0f, lift at %.0f;%s%n", t, (k + 1) * step / size, s.top(), s.capR(), s.capBottom(), given, line);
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
