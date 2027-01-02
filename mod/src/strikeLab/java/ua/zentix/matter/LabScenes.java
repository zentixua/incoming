package ua.zentix.matter;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.incoming.client.matter.source.Fires;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.Mushroom;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;

import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL44C;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/** Scenes of the lab. */
final class LabScenes {
    private LabScenes() {}

    static float f(Map<String, String> s, String k, float d) { return s.containsKey(k) ? Float.parseFloat(s.get(k)) : d; }

    /** Words that said what is the game's to say, or that a scene never had: silently without effect they were taken for a result. */
    static void words(Map<String, String> set, String of) {
        java.util.Set<String> all = new java.util.TreeSet<>(LabStrikes.WORDS); all.addAll(List.of(of.split(" "))); all.addAll(List.of("define", "count"));
        for (String k : set.keySet()) if (!all.contains(k)) throw new IllegalArgumentException("no word " + k + "=; steps, seeds and cells are the game's to say (Matter, Struck). There are " + all);
    }

    /** Where in the engine a strike of a game stands, x, z and the ground's height, by the name its state is kept under; null: a scene of the lab's, or a game's state, which says only its zero. */
    private static float @org.jetbrains.annotations.Nullable [] place(String scene) {
        int i = scene.indexOf('@'); if (i < 0 || scene.startsWith("mushroom")) return null;
        String[] p = scene.substring(i + 1).split(":"); return new float[]{Float.parseFloat(p[0]), Float.parseFloat(p[1]), Float.parseFloat(p[2])};
    }

    static LabWorld world(String scene) {
        float[] of = place(scene); if (of != null) { LabWorld w = field(of[0], of[1], (int) of[2]); w.ground = Ground.TURF.dust; w.walls = Ground.BRICK.dust; return w; }
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 32); w.ground = Ground.TURF.dust; w.walls = Ground.BRICK.dust; w.game = true;
        if (scene.equals("house")) {
            w.box(18, 0, -8, 26, 6, 0, 2); w.box(19, 0, -7, 25, 5, -1, 0);                                       // closed house
            w.box(18, 0, 6, 26, 6, 14, 2); w.box(19, 0, 7, 25, 5, 13, 0); w.box(18, 0, 9, 19, 3, 11, 0);         // door toward the strike
            w.box(8, -5, -3, 14, 0, 3, 0);                                                                       // pit
            w.box(-30, 0, -20, -22, 9, 20, 2);
        }
        if (scene.equals("cell")) { w.box(-6, 0, -6, 7, 12, 7, 2); w.box(-4, 0, -4, 5, 4, 5, 0); }           // the strike goes off inside: a closed room under 8 m of stone, as the sandbox's "sealed"
        if (scene.equals("door")) { w.box(-5, 0, -5, 6, 5, 6, 2); w.box(-4, 0, -4, 5, 4, 5, 0); w.box(5, 0, 0, 6, 2, 1, 0); }      // the same in a house that still stands, its door open
        if (scene.equals("vent")) { w.box(-4, -10, -4, 5, -5, 5, 0); w.box(0, -5, 0, 2, 0, 2, 0); }               // a charge went off under the ground and a hole two wide was dug down to it: a small thick stream comes out of it
        if (scene.equals("shut")) { w.box(10, 0, -6, 22, 7, 3, 2); w.box(11, 2, -5, 21, 6, 2, 0); }             // sealed, over the side of a brick of every level; the room is the most air of the cells of 4 m under its roof
        return w;
    }

    /**
     * A joiner against a client that saw the strike, both as {@link Matter} has them: {@code age=30,300}, {@code weapon}, {@code only=0} the client, {@code 1} the joiner, who is told of the strike at that age and runs through its past.
     */
    static void late(File out, Map<String, String> set) throws Exception {
        words(set, "age only slots wind dist"); String weapon = set.getOrDefault("weapon", "shahed"); set.put("weapon", weapon); String[] ages = set.getOrDefault("age", "30").split(","); float dist = f(set, "dist", 90); List<BufferedImage> before = new ArrayList<>(); LabPlay play = null;
        for (int kind = 0; kind < 2; kind++) {
            if (set.containsKey("only") && f(set, "only", 0) != kind) continue;
            MatterLab lab = null; before.clear();
            for (int i = 0; i < ages.length; i++) {
                double age = Double.parseDouble(ages[i]);
                if (lab == null || kind == 1) {
                    if (lab != null) { before.addAll(lab.sheet); play.matter.reset(); }
                    lab = new MatterLab(world("strike"), (int) f(set, "slots", MatterSettings.MEDIUM.bricks()), out); lab.world.ground = LabStrikes.land(set).dust;
                    play = play == null ? new LabPlay(lab, new Vec3(0, 6, -dist)) : new LabPlay(lab, play.eye, play.matter, play.air); play.air.windX = f(set, "wind", 3); play.air.windZ = 1; new LabStrikes(set, lab.world, false).give(play, 0, 0);
                    if (kind == 1) play.join(age); else play.begin(0, 0, 0);
                }
                MatterEngine e = lab.engine; long t0 = System.nanoTime(); while (play.time() < age - 1e-3 && play.step() > 0) {}
                double[] h = e.held(); double w = Math.max(h[0] + h[1], 1e-9), y = h[10] / w, x = h[11] / w, z = h[12] / w;
                System.out.printf(Locale.ROOT, "%s at %s s: soot %.0f fine %.0f coarse %.1f; middle %.1f m high, %.1f/%.1f m off; spread up %.1f across %.1f m; heat %.0f; bricks %d; %.0f s%n", kind == 0 ? "live" : "joiner", ages[i], h[0], h[1], h[2],
                        y, x, z, Math.sqrt(Math.max(h[14] / w - y * y, 0)), Math.sqrt(Math.max(h[13] / w - x * x - z * z, 0)), h[3], e.bricksInUse(), (System.nanoTime() - t0) / 1e9);
                float d = Math.max(90, (float) y * 2.5f); lab.frames = 8; lab.shoot(0, 6, -d, (float) x, (float) y * .8f, 0, 60);
            }
            lab.sheet.addAll(0, before); lab.save("late-" + weapon + (kind == 0 ? "-live" : "-joiner"), ages.length); play.matter.reset();
        }
    }

    /**
     * Fires that go on and the cloud of a burst, seen on after a gap of {@code gaps=5,30} s in the clock that no step was taken in, against an engine that ran through it: soot and dust left, middle, width, and the steps it took. Fails where it took more than 60 (30, the first ones in two parts where the air is still fast in fine cells), or matter is off by .02 or the rest by .12 of what it is there.
     * {@code only=0} the one that ran, {@code 1} the one that crossed; {@code from}: the clock before the gap, s; {@code kt=15}: a small burst instead.
     */
    static void gap(File out, Map<String, String> set) throws Exception {
        String[] gaps = set.getOrDefault("gaps", "10").split(","); double[][] ran = new double[gaps.length][]; boolean good = true; float from = f(set, "from", 4), wind = f(set, "wind", 4), dist = f(set, "dist", 90); LabPlay play = null; int hearths = (int) f(set, "hearths", 3);
        for (int kind = 0; kind < 2; kind++) {
            if (set.containsKey("only") && f(set, "only", 0) != kind) continue; MatterLab lab = null;
            for (int i = 0; i < gaps.length; i++) {
                double until = from + Double.parseDouble(gaps[i]);
                if (lab == null || kind == 1) {
                    List<BufferedImage> before = lab == null ? List.of() : lab.sheet; if (lab != null) play.matter.reset();
                    if (set.containsKey("kt")) { play = LabMushroom.play(set, play, out); lab = play.lab; } else {
                    lab = new MatterLab(world("strike"), (int) f(set, "slots", 192), out); play = play == null ? new LabPlay(lab, new Vec3(0, 6, -dist)) : new LabPlay(lab, play.eye, play.matter, play.air); play.air.windX = wind; play.air.windZ = wind / 4; play.air.settings = new MatterSettings(play.air.settings.bricks(), 1, f(set, "angle", .04f), play.air.settings.budget()); Matter m = play.matter;
                    for (int k = 0; k < hearths; k++) m.add(LabExamples.oil(1e4, 7 + k), new Vec3(20 * k - 20, 0, 12 * (k % 2)), 0, 0, 7 + k).steady();
                    m.add(MatterSource.of(Emitter.steady(new Amounts(900, 900, 200, 0, 0, 15000, 0, 0, 0, 0, 0), 0, .4, Shape.ball(0, 5, 0, 5), Dust.EARTH, .4, 3)), new Vec3(-10, 0, 40), 0, 0, 3);
                    }
                    lab.sheet.addAll(before); play.begin(0, 0, 0);
                    if (Boolean.getBoolean("lab.hidden")) play.hide(from, 0); else while (play.time() < from - 1e-3) play.step();
                }
                MatterEngine e = lab.engine; int steps = e.steps, born = e.grid.births; long t0 = System.nanoTime(); if (kind == 0) while (play.time() < until - 1e-3) play.step(); else if (System.getProperty("lab.leap") != null) { List<BufferedImage> shots = new ArrayList<>(); float[] eye = {0, 6, -dist, 30, 25, 0, 70}; for (int k = 1; k < 8; k++) play.frame(from + k * .05, eye, 1); shots.add(play.frame(from + .4, eye, 1)); int[] l = play.leap(until, .08, System.getProperty("lab.leap").equals("held"), eye, shots); for (int k = 0; k < shots.size(); k++) ImageIO.write(shots.get(k), "png", new File(out, String.format("leap-%02d.png", k))); System.out.printf(Locale.ROOT, "a leap of %s s: at most %d parts of steps in a frame, crossed in %d frames, the picture went on in %d of them before the end%n", gaps[i], l[0], l[1], l[2]); }
                else if (Boolean.getBoolean("lab.hidden")) { double[] late = play.hide(until, .5); System.out.printf(Locale.ROOT, "the first frame after %s s hidden: the solver %.2f s late, %.0f steps begun in the half second after%n", gaps[i], late[0], late[1]); }
                else { play.to(until); while (play.time() < until - .01) play.step(); }
                double took = (System.nanoTime() - t0) / 1e9; double[] h = e.held(); double w = Math.max(h[0] + h[1], 1e-9), y = h[10] / w, x = h[11] / w, z = h[12] / w;
                System.out.printf(Locale.ROOT, "%s after %s s, at %.2f: soot %.0f fine %.0f coarse %.1f; middle %.1f m high, %.1f/%.1f m off; spread up %.1f across %.1f m; heat %.0f; speed %.1f; bricks %d %s; %d steps, %d born, %.0f s%n", kind == 0 ? "ran" : "crossed", gaps[i], play.time(), h[0], h[1], h[2],
                        y, x, z, Math.sqrt(Math.max(h[14] / w - y * y, 0)), Math.sqrt(Math.max(h[13] / w - x * x - z * z, 0)), h[3], e.topSpeed, e.bricksInUse(), Arrays.toString(e.bricksByLevel()), e.steps - steps, e.grid.births - born, took);
                lab.frames = 8; lab.relight = true; lab.shoot(0, 6, -dist, 30, 25, 0, 70);
                double[] is = {h[0], h[1], y, Math.hypot(x, z), Math.sqrt(Math.max(h[13] / w - x * x - z * z, 0))}; if (kind == 0) { ran[i] = is; continue; } if (Boolean.getBoolean("lab.hidden")) continue;
                boolean few = e.steps - steps <= 60, near = true; double[] off = {.02, .02, .12, .12, .12}; if (ran[i] != null) for (int k = 0; k < off.length; k++) near &= Math.abs(is[k] / ran[i][k] - 1) < off[k];
                good &= few && near; System.out.printf(Locale.ROOT, "%s: a gap of %s s in %d steps%s%n", few && near ? "gap" : "FAILED gap", gaps[i], e.steps - steps, ran[i] == null ? "" : String.format(Locale.ROOT, "; of the one that ran through: soot %.3f, dust %.3f, height %.2f, way %.2f, width %.2f", is[0] / ran[i][0], is[1] / ran[i][1], is[2] / ran[i][2], is[3] / ran[i][3], is[4] / ran[i][4]));
            }
            lab.save("gap-" + (kind == 0 ? "ran" : "crossed"), gaps.length); play.matter.reset();
        }
        if (!good) System.exit(1);
    }

    /**
     * Every kind of matter, a ball of each, falls and drifts for {@code end} s high over the ground, across the edges of levels and with an eye that comes
     * near and leaves: none may be lost or made. Fails where more than {@code off} of one is.
     */
    static void fall(File out, Map<String, String> set) throws Exception {
        MatterLab lab = new MatterLab(world("strike"), (int) f(set, "slots", 256), out); MatterEngine e = lab.engine; e.law.windX = f(set, "wind", 3); e.law.windZ = 1;
        String[] kind = {"soot", "fine dust", "coarse dust", "", "mist", "thrown grains"}; double given = 1000, off = f(set, "off", .01f), worst = 0; int steps = Math.round(f(set, "end", 2) / .05f);
        for (int k = 0; k < steps; k++) {
            List<Release> now = new ArrayList<>(); float far = Math.abs(2f * k / steps - 1) * 120; e.eye(0, 90, -15 - far);
            // as a burst throws it: hard, with heat, and all at once
            if (k == 0) now.add(new Release(0, 90, 0, ua.zentix.matter.source.Shape.ball(0, 0, 0, 4), new ua.zentix.matter.source.Amounts(given, given, given, given, given, 4000, 0, 0, 0, 0, 3000), 0, 7, Ground.TURF.dust, false));
            e.step(.05f, now);
            if (k % 5 < 4 && k < steps - 1) continue;
            double[] h = e.held(); StringBuilder b = new StringBuilder();
            for (int i = 0; i < 6; i++) if (i != 3) { b.append(String.format(Locale.ROOT, " %s %.4f", kind[i], h[i] / given)); worst = Math.max(worst, Math.abs(h[i] / given - 1)); }
            System.out.printf(Locale.ROOT, "fall t=%.2f bricks %d %s held of given:%s%n", e.time(), e.bricksInUse(), java.util.Arrays.toString(e.bricksByLevel()), b);
        }
        System.out.printf(Locale.ROOT, "fall: %s, at most %.4f of a kind lost or made%n", worst <= off ? "holds" : "FAILS", worst);
        if (!(worst <= off)) System.exit(1);
    }

    /** Blocks as the game gives them: asked, guessed from the surface until they are read {@code lag} steps later, forgotten when let go of. */
    private record LateBlocks(LabWorld w, int lag, Map<List<Integer>, Integer> asked, int[] step) implements MatterBlocks {
        @Override public float height(float x, float z) { return w.height(x, z); }
        @Override public Dust kind(float x, float z) { return w.kind(x, z); }
        @Override public boolean full(int x, int y, int z) { return w.full(x, y, z); }
        @Override public boolean solid(int l, int x, int y, int z) { return w.solid(l, x, y, z); }
        @Override public void release(int l, int x, int y, int z) { asked.remove(List.of(l, x, y, z)); }
        @Override public boolean fill(int l, int x, int y, int z, java.nio.ByteBuffer out) {
            if (asked.computeIfAbsent(List.of(l, x, y, z), k -> step[0]) + lag <= step[0]) return w.fill(l, x, y, z, out);
            GameBlocks.estimate(l, x, y, z, (a, b) -> (int) w.height(a + .5f, b + .5f), null, out); return false;
        }
        @Override public void reread(Place to, java.util.function.BooleanSupplier enough) {
            step[0]++; for (var k : List.copyOf(asked.keySet())) if (asked.get(k) + lag == step[0]) to.brick(k.get(0), k.get(1), k.get(2), k.get(3));
        }
    }

    /** What the card holds for each slot ({@code of} these, null: all): the matter's two halves, then what the blocks let through. */
    private static byte[][] slots(MatterEngine e, boolean @org.jetbrains.annotations.Nullable [] of) {
        int PAD = MatterEngine.PAD, ax = e.ax, ay = e.ay, x = ax * PAD, y = ay * PAD; byte[][] all = new byte[3 * e.grid.slots][]; java.nio.ByteBuffer b = org.lwjgl.system.MemoryUtil.memAlloc(x * y * e.az * PAD * 8);
        for (int t = 0; t < 3; t++) {
            int size = t < 2 ? 8 : 4; org.lwjgl.opengl.GL11C.glBindTexture(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, t == 0 ? e.m : t == 1 ? e.n : e.a);
            org.lwjgl.opengl.GL11C.glGetTexImage(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, 0, org.lwjgl.opengl.GL11C.GL_RGBA, t < 2 ? org.lwjgl.opengl.GL30C.GL_HALF_FLOAT : org.lwjgl.opengl.GL11C.GL_UNSIGNED_BYTE, b);
            for (int s = 0; s < e.grid.slots; s++) {
                if (of != null && !of[s]) continue;
                byte[] to = all[t * e.grid.slots + s] = new byte[PAD * PAD * PAD * size]; int at = s % ax * PAD + x * (s / ax % ay * PAD + y * (s / (ax * ay) * PAD));
                for (int k = 0; k < PAD * PAD; k++) b.get((at + x * (k % PAD + y * (k / PAD))) * size, to, k * PAD * size, PAD * size);
            }
        }
        org.lwjgl.system.MemoryUtil.memFree(b); return all;
    }

    private static byte[][] only(byte[][] all, boolean[] of) { byte[][] r = all.clone(); for (int i = 0; i < r.length; i++) if (!of[i % of.length]) r[i] = null; return r; }

    /** Smoke in the air when an event kilometres high begins is seen in every frame while its step gets the coarsest levels piece by piece. */
    static void vast() throws Exception {
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 32); MatterLab lab = new MatterLab(w, 128, new File(".")); MatterEngine e = lab.engine; e.eye(0, 8, -40); lab.width = 160; lab.height = 90;
        for (int k = 0; k < 10; k++) e.step(.05f, List.of(new Release(0, 6, 0, Shape.ball(0, 0, 0, 3), new Amounts(300, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, 7, Ground.TURF.dust, false)));
        double before = cover(lab), least = 1; int frames = 0; e.vast = true; e.begin(.05f, List.of()); e.slice = 1; boolean between = false;
        for (double share = 0; e.busy(); share += .1, frames++) { e.work(share); between |= e.grid.deep > MatterGrid.SHALLOW && e.grid.changed; least = Math.min(least, cover(lab)); }
        boolean good = before > .02 && between && least > .8 * before && e.bricksByLevel().length == MatterGrid.LEVELS && e.bricksByLevel()[MatterGrid.LEVELS - 1] > 0;
        System.out.printf(Locale.ROOT, "%s: cover %.4f before, at least %.4f in %d frames, bricks %s%n", good ? "vast" : "FAILED vast", before, least, frames, Arrays.toString(e.bricksByLevel())); if (!good) System.exit(1);
    }

    /**
     * A great burst comes while smoke of a launch hangs in the air: known of beforehand ({@link MatterEngine#soon}), it finds the bricks of its first half second there; one that is withdrawn, or whose place is told anew
     * again and again, leaves no fine ones behind (the coarsest levels stay while there is smoke). Fails where its first steps make more than {@code left} of the bricks they make for a burst nobody knew of, or bricks stay. {@code smoke=0}: in clear air.
     */
    static void foretold(Map<String, String> set) throws Exception {
        float dt = .05f, far = f(set, "dist", 1800); double kt = f(set, "nuke", 15), hob = f(set, "hob", 0), size = f(set, "size", 1); int before = (int) f(set, "before", 40), smoke = (int) f(set, "smoke", 300), slots = (int) f(set, "slots", 448); boolean surface = hob == 0; float[] none = {}; int[] born = new int[2], stay = new int[2], most = new int[2];
        MatterSource source = Mushroom.of(kt, hob, surface, size, 1 / size, 3, 0, Ground.TURF); var cap = Mushroom.cap(kt, hob, surface, size, 1 / size, 3, 0); var front = ua.zentix.incoming.client.matter.source.NuclearHaze.wave(kt, hob, surface, 20000, 60).wave();
        java.util.function.BiFunction<Float, float[], List<Release>> of = (x, ages) -> { List<Release> all = new ArrayList<>(); for (Emitter m : source.emitters()) for (float a : ages) { Release r = Release.of(m, x, 0, far, a, a + dt); if (r != null) all.add(r); } return all; };
        java.util.function.BiFunction<Float, Double, float[]> whole = (x, age) -> { Shape c = cap.apply(age); return c.radius() <= 0 ? new float[0] : new float[]{x + (float) c.x(), (float) c.y(), far + (float) c.z(), (float) c.radius(), (float) Mushroom.cell(kt, hob, surface, size).applyAsDouble(c.radius())}; };
        for (int known = 0; known < 2; known++) for (int gone = 0; gone < 2; gone++) {      // gone: it never comes
            LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 64); w.hills = (x, z) -> 0; w.far = ua.zentix.matter.blocks.LabCells.ground(w.hills); MatterLab lab = new MatterLab(w, slots, new File(".")); MatterEngine e = lab.engine; e.law.windX = 3; e.law.angle = f(set, "angle", .011f); e.eye(0, 20, 0);
            for (int k = 0; k < before + 40; k++) {
                int at = k - before; if (known == 1 && (gone == 0 && k == 0 || gone == 1 && k < before && k % 8 == 0)) { float x = gone * 150f * (k / 8); e.soon(List.of(new MatterEngine.Moment(0, .1f, of.apply(x, new float[]{0}), whole.apply(x, .1), none), new MatterEngine.Moment(.1f, .25f, of.apply(x, new float[]{.1f}), whole.apply(x, .25), none), new MatterEngine.Moment(.25f, .5f, of.apply(x, new float[]{.25f, .45f}), whole.apply(x, .5), none)), v -> v.expect(front, x, far, 7), true); }
                if (at == 0) e.soon(List.of(), v -> {}, false);
                boolean burst = at >= 0 && gone == 0; e.vast = burst; e.whole = burst ? whole.apply(0f, (double) at * dt) : new float[0]; List<Release> now = burst ? of.apply(0f, new float[]{at * dt}) : new ArrayList<>(); if (burst && at == 0) e.wave(front, 0, far, 0, 7);
                if (smoke > 0 && k < before && k % 2 == 0) now.add(new Release(20 + k % 11, 4 + k % 7 * 3, 60 - k % 13, Shape.ball(0, 0, 0, 5), new Amounts(smoke, smoke, 0, 0, 0, 0, 0, 6000, 0, 0, 0), 0, 7 + k, w.ground, false));
                int was = e.grid.births, refused = e.grid.refused; if (smoke > 0 || at >= 0) e.step(dt, now); else if (known == 1) e.ahead(); int more = e.grid.births - was; if (burst && at < 10) born[known] += more; if (gone == 1 && k == before + 39) stay[known] = e.bricksInUse(); most[known] = Math.max(most[known], e.bricksInUse());
                if (at > -3 && at < 14 || k % 8 == 0) System.out.printf(Locale.ROOT, "foretold known=%d gone=%d t=%.2f: %d born, %d ahead, in use %d %s, cells %.2f times coarser, refused %d, prepared in %.1f ms%n", known, gone, at * dt, more, e.grid.ahead(), e.bricksInUse(), Arrays.toString(e.bricksByLevel()), e.tight(), e.grid.refused - refused, e.prepared() / 1e6);
            }
            e.close();
        }
        boolean good = born[0] > 50 && born[1] < f(set, "left", .35f) * born[0] && stay[1] <= stay[0] + 100; System.out.printf(Locale.ROOT, "%s: %d bricks born in the first half second, %d for a burst nobody knew of; %d stay after one that never came, %d without it%n", good ? "foretold" : "FAILED foretold", born[1], born[0], stay[1], stay[0]); if (!good) System.exit(1);
    }

    /**
     * Matter in fast air, after a step cut into short parts, goes through a whole one: the blocks it comes to are awake by the length of the step it goes in, not of the one its speed was found in.
     * Fails where more than {@code off} of it is lost or made.
     */
    static void leap(Map<String, String> set) throws Exception {
        MatterLab lab = new MatterLab(world("strike"), (int) f(set, "slots", 200), new File(".")); MatterEngine e = lab.engine; double worst = 0, fast = 0, r = f(set, "wide", 40), v = f(set, "push", 160) * 4 / 3. * Math.PI * r * r * r / 4;
        e.law.finest = 1; e.law.angle = .03f; e.law.windX = 0; e.law.windZ = 0; e.eye(0, 60, -30); for (double[] a : e.gusts.a) Arrays.fill(a, 0);
        e.step(.05f, List.of(new Release(0, 60, 0, Shape.ball(0, 0, 0, 5), new Amounts(50, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, 7, Ground.TOWN.dust, false))); double given = e.held(null)[0];
        for (int n = 0; n < 7; n++) {
            boolean push = n < 4; e.step(push ? .0125f : .05f, push ? List.of(new Release(0, 60, 0, Shape.ball(0, 0, 0, r), new Amounts(0, 0, 0, 0, 0, 0, 0, v, 0, 0, 0), 0, 7, Ground.TOWN.dust, false)) : List.of());
            double held = e.held(null)[0] / given; worst = Math.max(worst, Math.abs(held - 1)); fast = Math.max(fast, e.race); System.out.printf(Locale.ROOT, "leap t=%.3f %.4f of the matter there, it goes %.0f m/s %s%n", e.time(), held, e.race, Arrays.toString(e.bricksByLevel()));
        }
        boolean good = fast > f(set, "least", 90) && worst < f(set, "off", .005f); System.out.printf(Locale.ROOT, "%s: %.4f of the matter lost or made at %.0f m/s%n", good ? "leap" : "FAILED leap", worst, fast); if (!good) System.exit(1);
    }

    /**
     * One push moves the air on all sides of finer cells alike: what a level ends with on its high sides (east, up, south) moves on as what it begins with.
     * Measured along x; all three high sides go one way in restrict.csh. Fails where the two are more than {@code off} of each other apart.
     */
    static void sides(Map<String, String> set) throws Exception {
        MatterLab lab = new MatterLab(world("strike"), (int) f(set, "slots", 160), new File(".")); MatterEngine e = lab.engine; float dt = .1f; double worst = -1;
        e.law.finest = (int) f(set, "finest", 1); e.law.angle = f(set, "angle", .03f); e.law.windX = 0; e.law.windZ = 0; e.eye(0, 40, -40); for (double[] a : e.gusts.a) Arrays.fill(a, 0);
        for (int n = 0; n < 6; n++) {
            List<Release> now = new ArrayList<>(); if (n == 0) now.add(new Release(0, 40, 0, Shape.ball(0, 0, 0, 6), new Amounts(50, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, 7, Ground.TOWN.dust, false));
            double v = f(set, "push", 20) * 4 / 3. * Math.PI * Math.pow(60, 3) / 4; if (n > 1) now.add(new Release(0, 40, 0, Shape.ball(0, 0, 0, 60), new Amounts(0, 0, 0, 0, 0, 0, 0, v, 0, 0, 0), 0, 7, Ground.TOWN.dust, false));
            e.step(dt, now); if (n < 2) continue;
            double[][] all = LabMushroom.sides(e); StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "sides t=%.1f", e.time()));
            for (int l = 1; l < all.length; l++) if (all[l] != null) { b.append(String.format(Locale.ROOT, " L%d %.2f %.2f", l, all[l][0], all[l][1])); if (l < 4 && all[l][0] > 1) worst = Math.max(worst, Math.abs(all[l][1] / all[l][0] - 1)); }
            System.out.println(b);
        }
        boolean good = worst >= 0 && worst < f(set, "off", .06f); System.out.printf(Locale.ROOT, "%s: at most %.3f apart%n", good ? "sides" : "FAILED sides", worst); if (!good) System.exit(1);
    }

    /**
     * A steady wind over flat ground, whose surface parts the coarse cells, its lowest air mixed higher and higher, stays as it should be across every edge of every level while the eye comes near and leaves and bricks are born and go.
     * Fails where the air of one is more than {@code off} of the wind away from it.
     */
    static void even(Map<String, String> set) throws Exception {
        LabWorld w = new LabWorld(-64, -64, 128, 128, 40, 90); int base = (int) f(set, "base", 65); w.hills = (x, z) -> base; w.far = ua.zentix.matter.blocks.LabCells.ground(w.hills);
        MatterLab lab = new MatterLab(w, (int) f(set, "slots", 256), new File(".")); MatterEngine e = lab.engine; float dt = f(set, "dt", .05f), end = f(set, "end", 3); double worst = 0; int steps = Math.round(end / dt);
        e.law.ground = base; e.law.windX = f(set, "wind", 12); e.law.windZ = f(set, "windz", -7); e.law.finest = (int) f(set, "finest", 1); e.vast = f(set, "vast", 1) > 0; for (double[] a : e.gusts.a) Arrays.fill(a, 0);
        for (int k = 0; k < steps; k++) {
            List<Release> now = new ArrayList<>(); float far = Math.abs(2f * k / steps - 1) * f(set, "far", 300); e.law.stirred = f(set, "stirred", 250f * k / steps); e.eye(0, base + 15, -20 - far);
            if (k == 0) now.add(new Release(0, base, 0, Shape.disc(0, 0, 0, 30, 12), new Amounts(50, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, 7, Ground.TOWN.dust, false));
            e.step(dt, now); if (k % 5 < 4 && k < steps - 1) continue;
            String[] at = new String[e.grid.deep]; double[] most = LabMushroom.uneven(e, at); StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "even t=%.2f %s", e.time(), Arrays.toString(e.bricksByLevel())));
            for (int l = 0; l < most.length; l++) { worst = Math.max(worst, most[l]); if (at[l] != null) b.append(String.format(Locale.ROOT, "%n   L%d %.3f %s", l, most[l], at[l])); }
            System.out.println(b);
        }
        boolean good = worst > 0 && worst < f(set, "off", .02f); System.out.printf(Locale.ROOT, "%s: at most %.3f of the wind%n", good ? "even" : "FAILED even", worst); if (!good) System.exit(1);
    }

    /**
     * A great cloud in air at rest: its lumps smooth by the law, by the size of its finest cells, however short the steps are. Fails where these are more than {@code off} from it: a step takes less
     * off than a half float tells apart.
     */
    static void calm(Map<String, String> set) throws Exception {
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 64); w.hills = (x, z) -> 0; w.far = ua.zentix.matter.blocks.LabCells.ground(w.hills); MatterLab lab = new MatterLab(w, (int) f(set, "slots", 200), new File(".")); MatterEngine e = lab.engine;
        float dt = f(set, "dt", .05f), end = f(set, "end", 10); double worst = -1, given = 0; int steps = Math.round(end / dt); e.vast = true; e.law.angle = f(set, "angle", .04f); for (double[] a : e.gusts.a) Arrays.fill(a, 0); e.eye(0, 100, -f(set, "far", 4000));
        for (int k = 0; k < steps; k++) {
            e.step(dt, k > 0 ? List.of() : List.of(new Release(0, 2000, 0, Shape.ball(0, 0, 0, 800), new Amounts(1e7, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, 7, Dust.GREY, false)));
            if (k == 0) given = e.held(null)[0]; if (k % 100 != 99 && k < steps - 1) continue;
            if (set.containsKey("log")) LabMushroom.billows(e); double[] is = LabMushroom.broken(e); StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "calm t=%.2f %s", e.time(), Arrays.toString(e.bricksByLevel())));
            for (int l = 0; l < is.length; l++) if (Double.isFinite(is[l])) { double law = Math.exp(-dt * k / (e.picture.calm * Math.pow(Math.max(MatterGrid.ACROSS[l], 1), .667))); b.append(String.format(Locale.ROOT, " L%d %.3f law %.3f", l, is[l], law)); if (k == steps - 1 && worst < 0) worst = Math.abs(is[l] - law); }
            System.out.println(b);
        }
        double held = e.held(null)[0] / given; boolean good = worst >= 0 && worst < f(set, "off", .005f) && Math.abs(held - 1) < .01; System.out.printf(Locale.ROOT, "%s: %.4f off, %.4f of the matter there%n", good ? "calm" : "FAILED calm", worst, held); if (!good) System.exit(1);
    }

    /**
     * Roofs on posts with a small fire under each, while 900 m off a great ball of gas swells and pushes all the air there. What stands under a roof only goes with that air. Fails where more
     * than {@code off} 1/s of air comes out of a cell or goes in for nothing: giving way to the height of the pressure itself, not to its height over the air round it, every roof drew air out of nowhere.
     */
    static void eaves(Map<String, String> set) throws Exception {
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 64); MatterLab lab = new MatterLab(w, (int) f(set, "slots", 200), new File(".")); MatterEngine e = lab.engine; float dt = f(set, "dt", .1f); double worst = 0, leak = 0; int steps = Math.round(f(set, "end", 2) / dt); List<Release> fires = new ArrayList<>();
        for (int i = 0; i < 4; i++) { int x = 14 * i - 28, high = 3 + i; w.box(x, high, -4, x + 9, high + 1, 5, 2); for (int k = 0; k < 4; k++) w.box(x + 8 * (k & 1), 0, -4 + 8 * (k >> 1), x + 1 + 8 * (k & 1), high, -3 + 8 * (k >> 1), 2); if (i > 1) w.box(x, 0, 4, x + 9, high, 5, 2);
            fires.add(new Release(x + 4.5f, .3f, .5f, Shape.column(0, 0, 0, 0, 1, 0, .6), Amounts.heat(1e5 * dt).plus(Amounts.matter(2 * dt, 0, 0, 0)), .5f, 7 + i, Dust.GREY, false)); }
        e.eye(0, 6, -16); e.vast = true;
        for (int k = 0; k < steps; k++) {
            List<Release> now = new ArrayList<>(fires); now.add(new Release(0, 200, 900, Shape.ball(0, 0, 0, 300), Amounts.gas(4.5e7 * dt), 0, 3, Dust.GREY, false)); e.step(dt, now); worst = Math.max(worst, e.topSpeed); leak = Math.max(leak, e.worstDivergence); System.out.printf(Locale.ROOT, "eaves t=%.2f %.1f m/s, leak %.2f 1/s %s%n", e.time(), e.topSpeed, e.worstDivergence, Arrays.toString(e.bricksByLevel()));
        }
        boolean good = worst > 0 && e.broken == 0 && leak < f(set, "off", 5); System.out.printf(Locale.ROOT, "%s: at most %.1f m/s, leak %.2f 1/s%n", good ? "eaves" : "FAILED eaves", worst, leak); if (!good) System.exit(1);
    }

    /**
     * A dense ball of cloud under a sun in the zenith, seen from the side: the sun is on all of its upper half, on the walls that stand in it too, whichever way they face. Fails where, a little over its
     * middle, less than {@code off} of the light that its top has over its shaded underside is seen (light taken towards the viewer: .28; how much of the sky a great cloud's shade takes moves a sound one between .79 and .86). Without lumps, whose creases are dark by intent.
     */
    static void sunny(File out, Map<String, String> set) throws Exception {
        MatterPicture.defines = java.util.stream.Stream.concat(Arrays.stream(MatterPicture.defines), java.util.stream.Stream.of("PLAIN")).toArray(String[]::new);
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 64); w.hills = (x, z) -> 0; w.far = ua.zentix.matter.blocks.LabCells.ground(w.hills); MatterLab lab = new MatterLab(w, (int) f(set, "slots", 300), out); MatterEngine e = lab.engine;
        float r = 800, far = 5000, wide = 24; double worst = 1; e.vast = true; e.law.angle = f(set, "angle", .011f); for (double[] a : e.gusts.a) Arrays.fill(a, 0); e.eye(0, 2000, -far); lab.width = 480; lab.height = 480; lab.light = MatterLab.Light.of("noon");
        for (int k = 0; k < 4; k++) e.step(.05f, k > 0 ? List.of() : List.of(new Release(0, 2000, 0, Shape.ball(0, 0, 0, r), new Amounts(0, f(set, "dust", 1e8f), 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, 7, Dust.GREY, false)));
        for (int turn : new int[]{0, 30, 45}) {
            double a = Math.toRadians(turn); float[] c = {far * (float) Math.sin(a), 2000, -far * (float) Math.cos(a), 0, 2000, 0, wide}; BufferedImage i = null; e.eye(c[0], c[1], c[2]); lab.screen().forget();
            for (int k = 0; k < 16; k++) i = lab.frame(c, k == 0 ? null : c, k, 0, k == 15);
            ImageIO.write(i, "png", new File(out, "sunny" + turn + ".png")); double metre = lab.height / 2. / (far * Math.tan(Math.toRadians(wide / 2)));
            double top = light(i, 0, .6 * r, .1 * r, metre), under = light(i, 0, -.6 * r, .1 * r, metre);
            for (double side = -.6; side < .7; side += .3) { double is = (light(i, side * r, .2 * r, .12 * r, metre) - under) / (top - under); System.out.printf(Locale.ROOT, "sunny from %d, %+.1f aside: %.3f%n", turn, side, is); worst = Math.min(worst, is); }
        }
        boolean good = worst > f(set, "off", .7f); System.out.printf(Locale.ROOT, "%s: at least %.3f of the light of the top%n", good ? "sunny" : "FAILED sunny", worst); if (!good) System.exit(1);
    }

    /**
     * The eye in dense dust and in a white cloud that is not the engine's (a fireball), then so many metres before its face: what of the dust stands before the face is one even veil, and no lone ray may tell another. Fails where a pixel
     * is over {@code off} of 255 from the middle one of its frame, or four times that where the face is some steps of a ray away and each tells another share of the way to it.
     */
    static void within(File out, Map<String, String> set) throws Exception {
        LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 64); w.hills = (x, z) -> 0; w.far = ua.zentix.matter.blocks.LabCells.ground(w.hills); MatterLab lab = new MatterLab(w, (int) f(set, "slots", 300), out); MatterEngine e = lab.engine;
        e.vast = f(set, "vast", 1) > 0; e.law.finest = (int) f(set, "finest", 5); for (double[] a : e.gusts.a) Arrays.fill(a, 0); e.eye(0, 2000, 0); lab.width = 640; lab.height = 360; lab.light = MatterLab.Light.of("noon"); float r = 100; boolean bad = false;
        for (int k = 0; k < 4; k++) e.step(.05f, k > 0 ? List.of() : List.of(new Release(0, 2000, 0, Shape.ball(0, 0, 0, 800), new Amounts(0, f(set, "dust", 1e8f), 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, 7, Dust.GREY, false)));
        lab.among = MatterLab.picture(GL30C.GL_RGBA16F, 1, 1); GL44C.glClearTexImage(lab.among, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, new float[]{1, 1, 1, 0});
        for (float before : new float[]{0, .1f, 1, 5}) {
            // PLACES in face.glsl: the ball's middle straight ahead of the eye, or round it
            lab.places = new float[32]; lab.places[1] = before == 0 ? 0 : -r - before; lab.places[2] = lab.places[3] = r; lab.places[4] = -r;
            float[] c = {0, 2000, 0, 0, 2000, -100, 20}; lab.screen().forget(); int worst = 0, dots = 0, middle = 0;
            for (int k = 0; k < 16; k++) {
                lab.frame(c, k == 0 ? null : c, k, 1 / 60f, true); float[] light = new float[lab.width * lab.height]; GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, lab.screen().others); GL11C.glGetTexImage(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_GREEN, GL11C.GL_FLOAT, light);
                BufferedImage i = new BufferedImage(lab.width, lab.height, BufferedImage.TYPE_INT_RGB); int[] v = new int[light.length]; for (int j = 0; j < v.length; j++) { v[j] = Math.round(255 * Math.clamp(light[j], 0, 1)); i.setRGB(j % lab.width, lab.height - 1 - j / lab.width, v[j] * 0x10101); }
                int[] by = v.clone(); Arrays.sort(by); middle = by[by.length / 2]; for (int o : v) { worst = Math.max(worst, Math.abs(o - middle)); if (Math.abs(o - middle) > 8) dots++; } if (k == 15) ImageIO.write(i, "png", new File(out, "within" + before + ".png"));
            }
            boolean fails = worst > f(set, "off", 8) * (before > 2 ? 4 : 1); bad |= fails; System.out.printf(Locale.ROOT, "%s, the face %.1f m off: middle %d, at most %d from it, %.3f %% of the pixels over 8%n", fails ? "FAILED within" : "within", before, middle, worst, 100. * dots / 16 / lab.width / lab.height);
        }
        if (bad) System.exit(1);
    }

    /**
     * Smoke before the edge of the drawn land, whose ground has the sky's colour there: the world's distance leaps along a level row, and nothing of that may be seen in the smoke. The picture is held against that of the same matter told
     * of no world: from row to row it may step at the edge by no more than {@code off} of 255 otherwise. From under, at and over the smoke's middle, near and far.
     */
    static void brink(File out, Map<String, String> set) throws Exception {
        words(set, "soot dust off cut"); LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 64); w.hills = (x, z) -> 0; w.far = ua.zentix.matter.blocks.LabCells.ground(w.hills); MatterLab lab = new MatterLab(w, 300, out); MatterEngine e = lab.engine;
        for (double[] a : e.gusts.a) Arrays.fill(a, 0); e.eye(0, 20, 150); lab.width = 640; lab.height = 360; double worst = 0;
        for (int k = 0; k < 6; k++) e.step(.05f, k > 0 ? List.of() : List.of(new Release(0, 14, 0, Shape.ball(0, 0, 0, 22), new Amounts(f(set, "soot", 1000), f(set, "dust", 0), 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, 7, Dust.GREY, false)));
        for (float[] v : new float[][]{{20, 150, 187}, {8, 150, 187}, {32, 150, 187}, {20, 110, 187}, {20, 150, 200}}) {
            float up = v[0], off = v[1]; lab.ends = v[2]; float[] c = {0, up, off, 0, 14, 0, 20}; BufferedImage[] two = new BufferedImage[2];
            for (int b = 0; b < 2; b++) { lab.blind = b == 1; lab.screen().forget(); for (int k = 0; k < 24; k++) two[b] = lab.frame(c, k == 0 ? null : c, k, 0, k == 23); ImageIO.write(two[b], "png", new File(out, String.format("brink-%.0f-%.0f-%.0f%s.png", up, off, v[2], b == 1 ? "-blind" : ""))); }
            // the edge lies `ends` m along the level: its row, by the view's slope
            double scale = lab.height / 2. / Math.tan(Math.toRadians(c[6] / 2)), slope = Math.atan2(up - 14, off); int row = (int) Math.round(lab.height / 2. + scale * Math.tan(Math.atan2(up, v[2]) - slope)); double step = 0;
            for (int y = row - 4; y < row + 4; y++) { double sum = 0; int half = 70; for (int x = lab.width / 2 - half; x < lab.width / 2 + half; x++) sum += Math.abs(grey(two[0], x, y + 1) - grey(two[0], x, y) - grey(two[1], x, y + 1) + grey(two[1], x, y)); step = Math.max(step, sum / 2 / half); }
            System.out.printf(Locale.ROOT, "brink from %.0f m up, %.0f m off, land to %.0f m: row %d, a step of %.2f%n", up, off, v[2], row, step); worst = Math.max(worst, step);
        }
        // smoke that stands on the last of the land is not cut off where the fog has hidden that: no step between the rows right over the land and those of which the fog leaves a twentieth of it
        lab = new MatterLab(w, 300, out); e = lab.engine; for (double[] a : e.gusts.a) Arrays.fill(a, 0); e.eye(0, 20, 150); lab.width = 640; lab.height = 360; lab.ends = 146;
        for (int k = 0; k < 6; k++) e.step(.05f, k > 0 ? List.of() : List.of(new Release(0, 3, 0, Shape.ball(0, 0, 0, 22), new Amounts(f(set, "soot", 1000), f(set, "dust", 0), 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, 7, Dust.GREY, false)));
        double cut = 0;
        for (float up : new float[]{12, 30}) {
            lab.screen().forget(); float[] c = {0, up, 150, 0, 6, 0, 20}; BufferedImage p = null; for (int k = 0; k < 24; k++) p = lab.frame(c, k == 0 ? null : c, k, 0, k == 23); ImageIO.write(p, "png", new File(out, String.format("brink-foot-%.0f.png", up)));
            double scale = lab.height / 2. / Math.tan(Math.toRadians(c[6] / 2)), slope = Math.atan2(up - 6, 150); int top = (int) Math.floor(lab.height / 2. + scale * Math.tan(Math.atan2(up, lab.ends) - slope)), low = (int) Math.floor(lab.height / 2. + scale * Math.tan(Math.atan2(up, .987 * lab.ends) - slope)); double step = 0;
            for (int y = top - 2; y < low; y++) step = Math.max(step, Math.abs(row(p, y + 1) - row(p, y)));
            System.out.printf(Locale.ROOT, "brink, smoke on the edge, from %.0f m up: rows %d to %d, a step of %.2f%n", up, top, low, step); cut = Math.max(cut, step);
        }
        if (cut > f(set, "cut", 3)) { System.out.printf(Locale.ROOT, "FAILED brink: smoke cut by %.1f of 255 where the fog has hidden the land%n", cut); System.exit(1); }
        boolean good = worst < f(set, "off", .8f); System.out.printf(Locale.ROOT, "%s: steps by at most %.2f of 255 at the land's edge%n", good ? "brink" : "FAILED brink", worst); if (!good) System.exit(1);
    }

    /** Mean of a row before the middle of the view. */
    private static double row(BufferedImage p, int y) { double sum = 0; for (int x = p.getWidth() / 2 - 40; x < p.getWidth() / 2 + 40; x++) sum += grey(p, x, y); return sum / 80; }

    /**
     * The outline of a smooth dense cloud that rises before the sky by {@code pace=} pixels of the half picture a frame, and by its gas only half as fast, as a young mushroom's cap: its past is always behind. The outline may be
     * no stairs: of each row (and column over the top) the place where the cloud covers half, against a parabola through the six on both sides. Fails when more than {@code off=} % of them lie over half a pixel from it.
     */
    static void rim(File out, Map<String, String> set) throws Exception {
        words(set, "soot detail pace frames off"); LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 128); w.hills = (x, z) -> 0; w.far = ua.zentix.matter.blocks.LabCells.ground(w.hills); MatterLab lab = new MatterLab(w, 300, out); MatterEngine e = lab.engine;
        for (double[] a : e.gusts.a) Arrays.fill(a, 0); float up = 70, far = 400; e.eye(0, up, 40);      // cells far under a pixel: the cloud itself has no steps
         lab.width = 640; lab.height = 360; e.picture.detail = f(set, "detail", 0);
        for (int k = 0; k < 6; k++) e.step(.05f, k > 0 ? List.of() : List.of(new Release(0, up, 0, Shape.ball(0, 0, 0, 16), new Amounts(f(set, "soot", 400000), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, 7, Dust.GREY, false)));
        // the eye sinks and looks along the level: that lifts the cloud before a sky that stands. Of the way since the frame before only half is told
        int frames = (int) f(set, "frames", 32), rough = 0, all = 0; double sinks = f(set, "pace", 2) * 2 * Math.tan(Math.toRadians(10)) / (lab.height / 2.) * far; lab.screen();
        for (int k = 0; k < frames; k++) {
            float y = (float) (up - 6 + sinks * (frames - 1 - k)), before = (float) (y + sinks / 2); BufferedImage i = lab.frame(new float[]{0, y, far, 0, y + 6, 0, 20}, k == 0 ? null : new float[]{0, before, far, 0, before + 6, 0, 20}, k, 0, k >= frames - 16); if (k < frames - 16) continue;
            if (k == frames - 1) ImageIO.write(i, "png", new File(out, "rim.png"));
            float[] left = new float[4 * lab.width * lab.height]; org.lwjgl.opengl.GL11C.glBindTexture(org.lwjgl.opengl.GL11C.GL_TEXTURE_2D, lab.screen.picture); org.lwjgl.opengl.GL11C.glGetTexImage(org.lwjgl.opengl.GL11C.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11C.GL_RGBA, org.lwjgl.opengl.GL11C.GL_FLOAT, left);
            for (int side = 0; side < 3; side++) { int[] n = stairs(left, lab.width, lab.height, side); rough += n[0]; all += n[1]; }
        }
        double share = 100. * rough / Math.max(all, 1); boolean good = all > 500 && share < f(set, "off", 22); System.out.printf(Locale.ROOT, "%s: %.1f %% of %d places of the outline are over half a pixel off a smooth line%n", good ? "rim" : "FAILED rim", share, all); if (!good) System.exit(1);
    }

    /** Seen from the left, the right or above: places of a cloud's outline over half a pixel from a parabola through those round them, and all that were asked, only where the outline is no flatter than 1 in 1.6. */
    private static int[] stairs(float[] left, int w, int h, int side) {
        int lines = side < 2 ? h : w, deep = side < 2 ? w : h, by = 6, rough = 0, all = 0; double[] at = new double[lines];
        for (int l = 0; l < lines; l++) {
            at[l] = Double.NaN; double was = 0;
            for (int d = 0; d < deep * 2 / 3; d++) { double cover = 1 - left[4 * ((side == 0 ? d : side == 1 ? w - 1 - d : l) + w * (side < 2 ? l : h - 1 - d)) + 3]; if (cover > .5) { if (d > 0) at[l] = d - (cover - .5) / (cover - was); break; } was = cover; }
        }
        for (int l = by; l < lines - by; l++) {
            // least squares of a parabola over 2 by + 1 even places: its value in the middle
            double sum = 0, squares = 0, n = 2 * by + 1, s2 = 0, s4 = 0; for (int k = -by; k <= by; k++) { sum += at[l + k]; squares += k * k * at[l + k]; s2 += k * k; s4 += Math.pow(k, 4); }
            double off = at[l] - (s4 * sum - s2 * squares) / (n * s4 - s2 * s2); if (Double.isNaN(off) || Math.abs(at[l + by] - at[l - by]) > 1.6 * 2 * by) continue; all++; if (Math.abs(off) > .5) rough++;
        }
        return new int[]{rough, all};
    }

    private static double grey(BufferedImage i, int x, int y) { int c = i.getRGB(x, y); return ((c >> 16 & 255) + (c >> 8 & 255) + (c & 255)) / 3.; }

    /** Mean light of the picture's square {@code half} m round a place beside and over its middle. */
    private static double light(BufferedImage i, double x, double y, double half, double metre) {
        double sum = 0; int n = 0, h = (int) Math.max(half * metre, 2), at = (int) (i.getWidth() / 2 + x * metre), down = (int) (i.getHeight() / 2 - y * metre);
        for (int v = down - h; v <= down + h; v++) for (int u = at - h; u <= at + h; u++) { int c = i.getRGB(u, v); sum += Math.pow((.2126 * (c >> 16 & 255) + .7152 * (c >> 8 & 255) + .0722 * (c & 255)) / 255, 2.2); n++; }
        return sum / n;
    }

    /**
     * A town in the wind with a warm cloud in it, and the same seen in a mirror along x or z: the air must do the same. Fails where the two differ by more than {@code off} of the fastest air of
     * their level, or have other cells. {@code push=}: m/s given to the cloud; its lumps are not mirrored, so the finest cells differ then.
     */
    static void mirror(Map<String, String> set) throws Exception {
        double worst = 0; boolean alone = false; Map<List<Integer>, float[]> first = null;
        for (int side = 0; side < 3; side++) {
            int sx = side == 1 ? -1 : 1, sz = side == 2 ? -1 : 1; float X = f(set, "x", 9), Z = f(set, "z", 21); int town = (int) f(set, "town", 16);
            LabWorld w = new LabWorld(-128, -128, 256, 256, -16, 64); w.hills = (x, z) -> { int a = sx > 0 ? x : -1 - x, b = sz > 0 ? z : -1 - z; return Math.floorMod(a, 64) >= 32 && Math.floorMod(b, 128) < 64 && Math.abs(a) < 192 && Math.abs(b) < 192 ? town : 0; };
            MatterLab lab = new MatterLab(w, (int) f(set, "slots", 256), new File(".")); MatterEngine e = lab.engine; float dt = f(set, "dt", .05f); e.vast = f(set, "vast", 0) > 0;
            e.law.windX = sx * f(set, "wind", 6); e.law.windZ = sz * f(set, "windz", 3); e.law.finest = (int) f(set, "finest", 1); e.law.angle = f(set, "angle", .03f); e.law.sweeps = (int) f(set, "sweeps", e.law.sweeps); e.eye(0, 40, 0); for (double[] a : e.gusts.a) Arrays.fill(a, 0);
            for (int n = 0; n < (int) f(set, "steps", 12); n++) {
                List<Release> now = new ArrayList<>(); double v = f(set, "push", 0) * 4 / 3. * Math.PI * Math.pow(12, 3);
                if (n < 4) now.add(new Release(sx * X, 14, sz * Z, Shape.ball(0, 0, 0, 12), new Amounts(n == 0 ? 50 : 0, 0, 0, 0, 0, 3000, 0, sx * v, v / 2, sz * -v / 2, 0), 0, 7, Ground.TOWN.dust, false));
                e.step(dt, now);
                if (set.containsKey("cell")) for (String q : set.get("cell").split(",")) { int[] k = Arrays.stream(q.split(":")).mapToInt(Integer::parseInt).toArray(); System.out.printf(Locale.ROOT, "side %d step %d %s: %s %s%n", side, n, q, Arrays.toString(LabMushroom.speeds(e, sx, sz).get(List.of(k[0], k[1], k[2], k[3]))), LabMushroom.round(e, sx * (2 * k[1] + 1), k[2], sz * (2 * k[3] + 1), k[0])); }
            }
            Map<List<Integer>, float[]> is = LabMushroom.speeds(e, sx, sz); e.close(); if (side == 0) { first = is; continue; }
            String[] at = new String[MatterGrid.LEVELS]; float[][] all = LabMushroom.apart(first, is, at); System.out.printf(Locale.ROOT, "mirror %s:%n", side == 1 ? "x" : "z");
            for (int l = 0; l < all.length; l++) if (all[l][1] > 0) { System.out.printf(Locale.ROOT, "   L%d %.3f of %.1f m/s (%.0f cells, %.0f alone, open %.3f apart) %s%n", l, all[l][0], all[l][1], all[l][2], all[l][3], all[l][4], at[l]); worst = Math.max(worst, all[l][0] / all[l][1]); alone |= all[l][3] > 0; }
        }
        boolean good = !alone && worst > 0 && worst < f(set, "off", .1f); System.out.printf(Locale.ROOT, "%s: at most %.3f of the fastest air apart%n", good ? "mirror" : "FAILED mirror", worst); if (!good) System.exit(1);
    }

    /** A burning quarter of close houses in the coarse cells of a detonation: the draughts between them blow for as long as it burns, and no faster with time. {@code town=} height of the houses, m. */
    static void draught(Map<String, String> set) throws Exception {
        double town = f(set, "town", 35), side = f(set, "side", 200); int fires = (int) f(set, "fires", 60); float end = f(set, "end", 90), dt = f(set, "dt", .2f), mw = f(set, "mw", 20);
        LabWorld w = new LabWorld(-64, -64, 128, 128, 48, 112); w.hills = (x, z) -> 64 + LabMushroom.houses(x, z, town); w.far = ua.zentix.matter.blocks.LabCells.ground(w.hills);
        MatterLab lab = new MatterLab(w, (int) f(set, "slots", 128), new File(".")); MatterEngine e = lab.engine; e.vast = true; int fine = e.law.finest = (int) f(set, "finest", 6); e.law.windX = f(set, "wind", -3); e.law.ground = 64; e.eye(0, 90, 0);
        java.util.Random r = new java.util.Random(5); float[] x = new float[fires], z = new float[fires]; for (int i = 0; i < fires; i++) { x[i] = (float) (side * (2 * r.nextDouble() - 1)); z[i] = (float) (side * (2 * r.nextDouble() - 1)); }
        double heat = mw * 1e6 * Amounts.G / (Amounts.RHO * Amounts.CP * Amounts.T); int n = 0;
        while (e.time() < end) {
            List<Release> now = new ArrayList<>(); for (int i = 0; i < fires; i++) now.add(new Release(x[i], w.hills.applyAsInt((int) x[i], (int) z[i]), z[i], Shape.disc(0, 0, 0, 7, 5), new Amounts(3 * dt, 0, 0, 0, 0, heat * dt, 0, 0, 0, 0, 0), 0, 7 + i + n * fires, Ground.TOWN.dust, false));
            e.step(dt, now); if (++n % Math.round(10 / dt) == 0) { lab.log("draught"); if (f(set, "where", 0) > 0) LabMushroom.lowest(e, true); }
        }
        float[] top = LabMushroom.lowest(e, false); float most = 0; for (int q = 2 * fine; q < 2 * fine + 4; q++) most = Math.max(most, top[q]);
        boolean good = most > 1 && most < 7; System.out.printf(Locale.ROOT, "%s: %.1f m/s between houses after %.0f s%n", good ? "draught" : "FAILED draught", most, e.time()); if (!good) System.exit(1);
    }

    /** By the time since the front came to a place, from {@code far} m away and {@code turn} radians off the axis: speed ahead and up of its dust, how high its middle and its top tenth are, how fast it whirls across and upright. */
    private static double[][] ages(MatterEngine e, double far, double turn, double v, double now) { return ages(e, -far * Math.sin(turn), -far * Math.cos(turn), turn, 0, v, now); }

    /** The same of a burst at {@code bx}, {@code bz} over ground {@code base} high, along the way that {@code turn} tells. */
    static double[][] ages(MatterEngine e, double bx, double bz, double turn, double base, double v, double now) {
        var u = LabMushroom.volume(e.u); var m = LabMushroom.volume(e.m); int W = e.ax * MatterEngine.PAD, H = e.ay * MatterEngine.PAD, N = 18; double[] ends = {-.1, 0, .05, .1, .15, .2, .3, .4, .5, .6, .7, .8, 1, 1.3, 1.6, 2, 2.5, 3.2, 4}; double[][] a = new double[N][8]; List<List<double[]>> all = new ArrayList<>(); for (int i = 0; i < N; i++) all.add(new ArrayList<>());
        for (Brick b : e.grid.at) if (b != null) { float g = MatterGrid.ACROSS[b.level], h = MatterGrid.UP[b.level]; if (g > 8) continue;
            for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                if (b.level > 0 && e.grid.get(b.level - 1, 2 * b.x + x / 8, MatterGrid.UP[b.level] / MatterGrid.UP[b.level - 1] > 1.5 ? 2 * b.y + y / 8 : b.y, 2 * b.z + z / 8) != null) continue;
                double X = (b.x * 16 + x + .5) * g - bx, Y = (b.y * 16 + y + .5) * h - base, Z = (b.z * 16 + z + .5) * g - bz, r = Math.hypot(X, Z), s = now - r / v; if (Math.abs(X * Math.cos(turn) - Z * Math.sin(turn)) > 120) continue; int n = -1; for (int i = 0; i < N; i++) if (s >= ends[i] && s < ends[i + 1]) n = i; if (n < 0) continue;
                int i = 4 * (((b.slot / (e.ax * e.ay) * MatterEngine.PAD + z + 1) * H + b.slot / e.ax % e.ay * MatterEngine.PAD + y + 1) * W + b.slot % e.ax * MatterEngine.PAD + x + 1); double d = m.get(i + 1) * g * g * h; if (!(d > 0)) continue;
                a[n][0] += d; a[n][1] += d * (u.get(i) * X + u.get(i + 2) * Z) / r; a[n][2] += d * u.get(i + 1); a[n][3] += d * Y; a[n][6] += d * u.get(i + 1) * u.get(i + 1); double c = (u.get(i) * Z - u.get(i + 2) * X) / r; a[n][7] += d * c * c; all.get(n).add(new double[]{Y, d, (u.get(i) * X + u.get(i + 2) * Z) / r, u.get(i + 1)}); } }
        for (int n = 0; n < N; n++) if (a[n][0] > 0) { var l = all.get(n); l.sort((o, q) -> Double.compare(q[0], o[0])); double sum = 0, top = 0, crest = 0, over = 0, lifts = 0, much = 0; for (double[] o : l) { sum += o[1]; if (sum < .15 * a[n][0]) { over += o[1] * o[2]; lifts += o[1] * o[3]; much += o[1]; } if (crest == 0 && sum > .02 * a[n][0]) crest = o[0]; if (top == 0 && sum > .1 * a[n][0]) top = o[0]; }
            a[n][4] = top; a[n][5] = crest; for (int k = 1; k < 4; k++) a[n][k] /= a[n][0]; System.out.printf(Locale.ROOT, "  age %4.2f ahead %5.1f up %5.1f height %5.1f top %5.1f crest %5.1f, up or down %4.1f, across %4.1f; its top layer ahead %.1f up %.1f%n", .5 * (ends[n] + ends[n + 1]), a[n][1], a[n][2], a[n][3], top, crest, Math.sqrt(a[n][6] / a[n][0]), Math.sqrt(a[n][7] / a[n][0]), over / Math.max(much, 1e-9), lifts / Math.max(much, 1e-9)); }
        return a;
    }

    /**
     * A great front passes over even ground whose air has cells of two levels, the wide ones over the fine: the dust of a column has one height whatever cells hold it. By each cell's own width the wide ones had the top of a heap that the fine
     * ones under them knew nothing of, and it hung in clean air ({@code footing}, waves.glsl). Fails where any matter comes away from any, or where the front gives another amount than its ground has.
     */
    static void column(File out, Map<String, String> set) throws Exception {
        LabWorld w = new LabWorld(-32, -32, 64, 64, -16, 32); w.ground = Ground.TURF.dust; w.hills = (x, z) -> 0; w.far = ua.zentix.matter.blocks.LabCells.ground(w.hills); MatterLab lab = new MatterLab(w, 448, out); MatterEngine e = lab.engine; e.vast = true; e.law.angle = f(set, "angle", .04f); e.law.finest = 5; e.law.windX = 3;
        int n = 40; float from = f(set, "from", 1300), to = f(set, "to", 2300), v = 800, dt = .05f; double[] r = new double[n], at = new double[n], lasts = new double[n], top = new double[n], none = new double[n], fine = new double[n], throwing = new double[n];
        for (int i = 0; i < n; i++) { r[i] = from + i * (to - from) / (n - 1.); at[i] = (r[i] - from) / v + .1; lasts[i] = 1.2; top[i] = 55; fine[i] = i == n - 1 ? 0 : 8; throwing[i] = 60; }
        float far = f(set, "dist", 3300); e.eye(0, 2, 0); e.wave(new ua.zentix.matter.source.Front(r, at, lasts, top, List.of(w.ground), new double[][]{fine}, new double[][]{none}, new double[][]{none}, none, 60).thrown(throwing, throwing).of(List.of(Dust.of("turned soil", .26, .19, .12))), 0, -far, 0, 5);
        LabAfloat afloat = new LabAfloat(e, 0, -far, 0); long t0 = System.nanoTime();
        while (e.time() < (to - from) / v + 2.4) { e.step(dt, List.of()); afloat.step(0, 0); if (f(set, "log", 0) > 0) lab.log(String.format(Locale.ROOT, "tight %.2f raised %.0f %.0fs", e.tight(), e.raised, (System.nanoTime() - t0) / 1e9)); }
        if (set.containsKey("keep")) LabState.save(e, "column@0:0:0", new File(out, "column.state"));
        double given = 0; for (int i = 1; i < n; i++) given += Math.PI * (r[i] * r[i] - r[i - 1] * r[i - 1]) * (fine[i] + fine[i - 1]) / 2; System.out.printf(Locale.ROOT, "column: %.4f of the front's dust is raised, bricks %s%n", e.raised / given, Arrays.toString(e.bricksByLevel()));
        System.exit(afloat.end() ? 0 : 1);
    }

    /** Whether a front's dust runs down a slope by its own weight: the land rises by {@code tilt} to the east, across the front's way, so what goes west is no push of the front's. By the time since the front, over 120 to 420 m from the eye. */
    private static void runs(MatterEngine e, float tilt, float far, float v, float from, float dt, float seconds) {
        double next = from - 1.2; while (e.time() < from + seconds) {
            e.step(dt, List.of()); if (e.time() < next) continue; next += .5; var u = LabMushroom.volume(e.u); var m = LabMushroom.volume(e.m); int W = e.ax * MatterEngine.PAD, H = e.ay * MatterEngine.PAD; double[] low = new double[5], high = new double[5];
            for (Brick b : e.grid.at) if (b != null) { float g = MatterGrid.ACROSS[b.level], h = MatterGrid.UP[b.level]; for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                if (b.child[(x >> 3) + 2 * (y * (b.level == 0 ? 1 : MatterGrid.ratioUp(b.level - 1)) >> 4) + 4 * (z >> 3)] != null) continue; double X = (b.x * 16 + x + .5) * g, Z = (b.z * 16 + z + .5) * g, Y = (b.y * 16 + y + .5) * h - 40 - tilt * X; if (Math.abs(X) > 200 || Z > -200 || Z < -420) continue;
                int i = 4 * (((b.slot / (e.ax * e.ay) * MatterEngine.PAD + z + 1) * H + b.slot / e.ax % e.ay * MatterEngine.PAD + y + 1) * W + b.slot % e.ax * MatterEngine.PAD + x + 1); double d = m.get(i + 1) * g * g * h; if (!(d > 0)) continue; double[] to = Y < 12 ? low : high; to[0] += d; to[1] += d * u.get(i); to[2] += d * Y; to[3] += d * u.get(i + 2); to[4] += d * u.get(i + 1); } }
            System.out.printf(Locale.ROOT, "runs: tilt %.2f, %.1f s after the front was here: the lowest 12 m go down the slope with %.1f m/s, what is over them with %.1f (%.0f %% of the dust, %.0f m high in the middle); ahead %.1f, up %.1f%n", tilt, e.time() - from + 310 / v, -low[1] / Math.max(low[0], 1e-9), -high[1] / Math.max(high[0], 1e-9), 100 * high[0] / Math.max(low[0] + high[0], 1e-9), high[2] / Math.max(high[0], 1e-9), low[3] / Math.max(low[0], 1e-9), high[4] / Math.max(high[0], 1e-9));
        }
        System.exit(0);
    }

    /** Hills and valleys {@code tall} m from the lowest to the highest, some 130 to 300 m wide, level within {@code level} m of the eye: nothing the lab draws hides the foot of what comes over them. */
    static double rolling(double x, double z, double tall, double level) {
        double q = Math.clamp((Math.hypot(x, z) - level) / 90, 0, 1), one = Math.sin(x / 47 + 1.3) * Math.cos(z / 41), two = Math.sin(x / 23 - .7 + z / 60) * Math.sin(z / 27 + x / 90);
        return tall * q * q * (3 - 2 * q) * Math.clamp(.5 + .4 * one + .22 * two, 0, 1);
    }

    /**
     * How a great front stands on uneven ground, frame after frame of its run, by the distance each ray of the picture sees its dust at: whoever tells of that dust, the cells or what the picture draws, it is asked at each place how high the crest stands, over what
     * ground, and how far over that the foot begins. Dust is heavier than air: its top is nearly even over hill and valley, the low ground (the lowest quarter in sight) is full of it, and a hill may stand out. What all places do at once from one frame to the
     * next is a jump of the whole wall; {@code stands}: the most of that, of a crest; {@code bald}: how many % of the places may lie bare, under a third of a crest of dust; {@code even}: m between the high and the low tenth of the top, in the middle of all frames.
     */
    private static void stands(MatterLab lab, Map<String, String> set, float eye, float far, float v, float from, float dt, File out) throws Exception {
        MatterEngine e = lab.engine; lab.bare = f(set, "bare", 1) > 0; float start = f(set, "start", 1000), fps = f(set, "fps", 20), tall = f(set, "hills", 0); double begin = from - (far - start) / v; while (e.time() < begin - 1e-3) e.step(dt, List.of());
        LabBench.Clock clock = new LabBench.Clock(lab, t -> List.of()); float[] c = {0, eye, 0, 0, eye - f(set, "down", 1), -100, f(set, "crop", 17)}, was = null; int frames = Math.round(f(set, "seconds", 2.1f) * fps), wide = 12, ways = 34;
        org.joml.Matrix4f rays = new org.joml.Matrix4f().perspective((float) Math.toRadians(c[6]), 16 / 9f, .1f, 40000).mul(new org.joml.Matrix4f().lookAlong(0, c[4] - eye, -100, 0, 1, 0)).invert();
        double[] before = null; double jump = 0; int hangs = 0, sinks = 0, asked = 0, bare = 0; List<Double> uneven = new ArrayList<>(), deep = new ArrayList<>(); StringBuilder told = new StringBuilder();
        for (int k = 0; k < frames; k++) {
            double now = begin + k / (double) fps; clock.frame(now, 1 / fps, dt); var picture = lab.frame(c, was, k, 1 / fps, true); was = c; if (f(set, "look", 0) > 0 && k % (int) f(set, "look", 0) == 0) javax.imageio.ImageIO.write(picture, "png", new File(out, String.format("stands%03d.png", k)));
            int W = lab.width / 2, H = lab.height / 2; float[] at = new float[4 * W * H], kept = new float[4 * W * H]; org.lwjgl.opengl.GL11C.glBindTexture(org.lwjgl.opengl.GL11C.GL_TEXTURE_2D, lab.screen().aux); org.lwjgl.opengl.GL11C.glGetTexImage(org.lwjgl.opengl.GL11C.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11C.GL_RGBA, org.lwjgl.opengl.GL11C.GL_FLOAT, at);
            org.lwjgl.opengl.GL11C.glBindTexture(org.lwjgl.opengl.GL11C.GL_TEXTURE_2D, lab.screen().now); org.lwjgl.opengl.GL11C.glGetTexImage(org.lwjgl.opengl.GL11C.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11C.GL_RGBA, org.lwjgl.opengl.GL11C.GL_FLOAT, kept);
            double edge = far - (from - now) * v, crest = f(set, "top", 25) * Math.pow(far / Math.max(edge, 900), .87); List<List<double[]>> over = new ArrayList<>(); for (int i = 0; i < ways; i++) over.add(new ArrayList<>());
            for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
                int p = 4 * (x + y * W); if (kept[p + 3] > .3) continue; org.joml.Vector3f d = rays.transformProject(new org.joml.Vector3f((x + .5f) / W * 2 - 1, (y + .5f) / H * 2 - 1, 1)).normalize(); double X = d.x * at[p], Y = eye + d.y * at[p], Z = d.z * at[p], behind = edge - Math.hypot(X, Z + far);
                int way = (int) Math.floor(X / wide) + ways / 2; if (way >= 0 && way < ways && behind > -20 && behind < 70) over.get(way).add(new double[]{Y, rolling(X, Z, tall, 370)});
            }
            double[] top = new double[ways], land = new double[ways]; List<Double> moved = new ArrayList<>(), level = new ArrayList<>(), lands = new ArrayList<>(); for (int i = 0; i < ways; i++) {
                List<double[]> o = over.get(i); top[i] = Double.NaN; if (o.size() < 12) { bare++; continue; } o.sort(java.util.Comparator.comparingDouble(q -> q[0])); double[] high = o.get(o.size() * 49 / 50), low = o.get(o.size() / 50); top[i] = high[0]; land[i] = high[1]; level.add(top[i]); lands.add(land[i]); asked++; if (top[i] - land[i] < .3 * crest) bare++;
                if (low[0] - low[1] > f(set, "foot", .5f) * crest) hangs++; if (before != null && !Double.isNaN(before[i])) moved.add((top[i] - before[i]) / crest); }
            level.sort(null); lands.sort(null); if (level.size() > ways / 4) { uneven.add(level.get(level.size() * 9 / 10) - level.get(level.size() / 10)); double under = lands.get(lands.size() / 4); for (int i = 0; i < ways; i++) if (!Double.isNaN(top[i]) && land[i] <= under) { deep.add((top[i] - land[i]) / crest); if (top[i] - land[i] < f(set, "low", .5f) * crest) sinks++; } }
            if (moved.size() > ways / 4) { moved.sort(null); double all = moved.get(moved.size() / 2); jump = Math.max(jump, Math.abs(all)); if (f(set, "tell", 0) > 0) told.append(String.format(Locale.ROOT, "%d edge %.0f crest %.0f: all at once %+.2f, tops %s over land %s%n", k, edge, crest, all, Arrays.toString(Arrays.stream(top).mapToLong(Math::round).toArray()), Arrays.toString(Arrays.stream(land).mapToLong(Math::round).toArray()))); }
            before = top;
        }
        System.out.print(told); double hang = 100. * hangs / Math.max(asked, 1), sink = 100. * sinks / Math.max(deep.size(), 1), even = uneven.stream().mapToDouble(q -> q).average().orElse(99), fills = deep.stream().mapToDouble(q -> q).average().orElse(0); boolean good = asked > frames * ways / 4 && jump <= f(set, "stands", .12f) && hang <= f(set, "most", 5) && sink <= f(set, "most", 5) && even <= f(set, "even", 15) && 100. * bare / (frames * ways) <= f(set, "bald", 100);
        System.out.printf(Locale.ROOT, "%s: over hills of %.0f m the whole wall moves by at most %.2f of its crest from frame to frame; its top is uneven by %.0f m; the low ground is %.2f of a crest deep in dust, %.0f %% of it under half; %.0f %% of all hangs in the air, %.0f %% lies bare; %d places%n", good ? "stands" : "FAILED stands", tall, jump, even, fills, sink, hang, 100. * bare / (frames * ways), asked); System.exit(good ? 0 : 1);
    }

    /** A great burst's front as a camera 28 m high sees it come over a wood: throws of {@code ahead} and {@code up} m/s. */
    static void surge(File out, Map<String, String> set) throws Exception {
        int half = 160, tall = (int) f(set, "tall", 1); LabWorld w = new LabWorld(-half, -2 * half, 2 * half, 2 * half + 32, -16, Math.max(34 + 14 * tall, 20 + (int) f(set, "tower", 0))); w.ground = Ground.TURF.dust; java.util.Random z = new java.util.Random(3);
        for (int i = 0; i < f(set, "trees", 90); i++) { int x = z.nextInt(2 * half - 12) - half + 6, y = -z.nextInt(2 * half - 40) - 34, h = 11 + z.nextInt(6); w.box(x, 0, y, x + 1, h - 6, y + 1, 2); w.box(x - 3, h - 7, y - 3, x + 4, h, y + 4, 1); }
        // uneven ground, slopes up to a third of {@code rough}
        double rough = f(set, "rough", 0); if (rough > 0) for (int x = -half; x < half; x++) for (int y = -2 * half; y < 32; y++) w.box(x, 0, y, x + 1, (int) Math.round(rough * (1 + Math.sin(x / 7.) * Math.cos(y / 9.))), y + 1, 1);
        // streets of houses with windows, some without a roof, some of their yards a slit wide
        if (f(set, "town", 0) > 0) for (int hx = -half + 4; hx < half - 20; hx += 15) for (int hz = -2 * half + 8; hz < -30; hz += 13) {
            int wx = 9 + z.nextInt(5), wz = 8 + z.nextInt(4), h = tall * (5 + z.nextInt(9)); boolean roof = z.nextInt(3) > 0;
            w.box(hx, 0, hz, hx + wx, h, hz + wz, 1); w.box(hx + 1, 0, hz + 1, hx + wx - 1, h, hz + wz - 1, 0); if (roof) w.box(hx, h, hz, hx + wx, h + 1, hz + wz, 1);
            for (int q = 2; q < wx - 2; q += 3) w.box(hx + q, 1, hz, hx + q + 1, 3, hz + wz, 0); w.box(hx, 1, hz + 3, hx + wx, 3, hz + 4, 0);
        }
        // a tower between the eye and the burst
        int tower = (int) f(set, "tower", 0); if (tower > 0) { w.box(-24, 0, -250, 24, 8, -190, 0); w.box(-12, 0, -240, 12, tower, -216, 1); }
        if (set.containsKey("tilt")) { w.hills = (x, y) -> (int) Math.round(40 + f(set, "tilt", 0) * Math.clamp(x, -400, 400) * Math.clamp((-y - 60) / 120., 0, 1)); w.far = ua.zentix.matter.blocks.LabCells.ground(w.hills); }
        if (f(set, "hills", 0) > 0) { w.hills = (x, y) -> (int) Math.round(rolling(x, y, f(set, "hills", 0), 370)); w.far = ua.zentix.matter.blocks.LabCells.ground(w.hills); }
        MatterLab lab = new MatterLab(w, (int) f(set, "slots", 448), out); MatterEngine e = lab.engine; lab.width = (int) f(set, "w", 960); lab.height = lab.width * 9 / 16; e.vast = f(set, "vast", 0) > 0; e.law.angle = f(set, "angle", .011f); e.law.finest = (int) f(set, "finest", 1); e.law.windX = f(set, "wind", 2);
        float far = f(set, "dist", 1500), v = f(set, "v", 200), eye = f(set, "stand", 28), dt = f(set, "dt", .05f), from = f(set, "from", 2.5f); int n = 40; double[] r = new double[n], at = new double[n], one = new double[n], top = new double[n], none = new double[n], fine = new double[n], ahead = new double[n], up = new double[n];
        for (int i = 0; i < n; i++) { r[i] = 50 + i * (far + f(set, "beyond", 600)) / n; at[i] = r[i] / v; one[i] = f(set, "lasts", .86f); top[i] = f(set, "top", 25); fine[i] = i == n - 1 ? 0 : f(set, "dust", 8); ahead[i] = f(set, "ahead", 50); up[i] = f(set, "up", 50); }
        // as a detonation's front: from 700 m on, weaker and slower with the distance
        if (f(set, "law", 0) > 0) for (int i = 0; i < n; i++) { r[i] = 700 + i * 1900. / n; at[i] = (r[i] - 700) / v + 3; double q = far / Math.max(r[i], 900); top[i] *= Math.pow(q, .87); ahead[i] *= Math.pow(q, 1.3); up[i] *= Math.pow(q, 1.3); one[i] *= Math.pow(q, -.4); }
        e.eye(0, eye, 0); lab.light = MatterLab.Light.make("fire", -.45f, f(set, "sun", .2f), -1, new float[]{2.6f, 1.15f, .3f}, new float[]{.13f, .115f, .1f}, new float[]{.45f, .33f, .2f}, f(set, "bright", 1)); if (set.containsKey("light")) lab.light = MatterLab.Light.of(set.get("light"));
        double comes = f(set, "law", 0) > 0 ? (far - 700) / v + 3 : far / v, turn = Math.toRadians(f(set, "turn", 0));      // degrees between its way and the world's axis
        // the front comes over the smoke of a launch that began the engine long before it: {@code smoke} steps of it and {@code rests} without, by whose end no great burst is known
        float late = 0; if (f(set, "smoke", 0) > 0) {
            boolean vast = e.vast; int spread = (int) f(set, "spread", 0); double first = e.time(); e.vast = false;
            for (int k = 0; k < f(set, "smoke", 0) + f(set, "rests", 0); k++) e.step(.1f, k >= f(set, "smoke", 0) ? List.of() : List.of(new Release(20 + spread * (k * 37 % 11 - 5), 4 + spread * (k * 5 % 3), -60 - spread * (k * 29 % 7), Shape.ball(0, 0, 0, 5), new Amounts(300, 400, 0, 0, 0, 0, 0, 6000, 0, 0, 0), 0, 7 + k, w.ground, false)));
            e.vast = vast; late = (float) (e.time() - first);
        }
        e.wave(new ua.zentix.matter.source.Front(r, at, one, top, List.of(w.ground), new double[][]{fine}, new double[][]{none}, new double[][]{none}, none, 60).thrown(ahead, up).of(List.of(Dust.of("turned soil", .26, .19, .12))), -far * (float) Math.sin(turn), -far * (float) Math.cos(turn), comes - from, 5);
        from += late;
        if (f(set, "crowd", 0) > 0) {      // a first step that comes late meets most of a near front at once: every place it asks for must have its brick
            // and so must a step made ready a piece a frame, whose time may be up in the very source for which no place was left
            e.slice = 100_000; e.begin(dt, List.of(new Release(0, eye, 0, Shape.disc(0, 0, 0, 150, 10), Amounts.matter(5, 10, 2, 0), .5f, 7, w.ground, false))); int frames = 0; while (e.preparing() && frames++ < 20000) e.work(1); boolean ready = !e.preparing(); e.slice = 0; if (ready) e.work(1);
            boolean good = ready && e.bricksInUse() < .9 * e.grid.slots; System.out.printf(Locale.ROOT, "%s: %d bricks of %d in %d frames, cells %.1f times coarser%n", good ? "crowd" : "FAILED crowd", e.bricksInUse(), e.grid.slots, frames, e.tight()); System.exit(good ? 0 : 1);
        }
        // far dust over ground seen at a slant, frame after frame: no pixel of its foot may light up or go dark for one frame alone. blinks= so many a frame, of 960 x 540; sides=, under=: not judged, so much of the picture's width on either side and of its height from the top
        if (set.containsKey("blinks")) {
            while (e.time() < from - 1.5) e.step(dt, List.of()); double begin = e.time(); LabBench.Clock clock = new LabBench.Clock(lab, t -> List.of()); float[] c = {0, eye, 0, 0, eye, -100, 64}, was = null; int[][] seen = new int[3][]; long lone = 0; int judged = 0; float sides = f(set, "sides", 0) * lab.width, under = f(set, "under", 0) * lab.height;
            for (int k = 0; k < 20; k++) {
                clock.frame(begin + k / 60., 1 / 60f, dt); int[] now = lab.frame(c, was, k, 1 / 60f, true).getRGB(0, 0, lab.width, lab.height, null, 0, lab.width); was = c; seen[0] = seen[1]; seen[1] = seen[2]; seen[2] = now; if (k < 9) continue; judged++;
                for (int p = 0; p < now.length; p++) { int px = p % lab.width; if (px < sides || px >= lab.width - sides || p / lab.width < under) continue; int b = seen[1][p] >> 8 & 255, o = b - (seen[0][p] >> 8 & 255), q = b - (seen[2][p] >> 8 & 255); if (o * q > 0 && Math.min(Math.abs(o), Math.abs(q)) > 12) lone++; }
            }
            double each = (double) lone / judged; boolean good = each <= f(set, "blinks", 20); System.out.printf(Locale.ROOT, "%s: %.0f pixels a frame light up or go dark for one frame alone%n", good ? "foot" : "FAILED foot", each); System.exit(good ? 0 : 1);
        }
        if (set.containsKey("tilt")) { runs(lab.engine, f(set, "tilt", 0), far, v, from, dt, f(set, "seconds", 6)); return; }
        if (set.containsKey("stands")) { stands(lab, set, eye, far, v, from, dt, out); return; }
        if (set.containsKey("film")) {     // from the saved state on, so many seconds as the game draws them, frame after frame with its past
            e.picture.sparse = (int) f(set, "sparse", e.picture.sparse); e.picture.keep = (int) f(set, "past", e.picture.keep);
            LabState.load(e, new File(set.get("film"))); float fps = f(set, "fps", 30), crop = f(set, "crop", 50); double begin = e.time(); LabBench.Clock clock = new LabBench.Clock(lab, t -> List.of()); float[] c = {0, eye, 0, f(set, "yaw", 0), eye - f(set, "down", 12), -100, crop}, was = null;
            for (int k = 0; k < f(set, "seconds", .5f) * fps; k++) { clock.frame(begin + k / (double) fps, 1 / fps, dt); if (set.containsKey("count")) e.picture.counted(); var i = lab.frame(c, was, k, 1 / fps, true); was = c; if (set.containsKey("count")) { int[] m = e.picture.counted(); System.out.printf(Locale.ROOT, "%d march %.1f reads a ray, samples %.1f (back %.1f, bare %.1f, clear %.1f), eighths %.1f%n", k, m[3] / (double) m[2], m[6] / (double) m[2], m[8] / (double) m[2], m[9] / (double) m[2], m[10] / (double) m[2], m[7] / (double) m[2]); } javax.imageio.ImageIO.write(i, "png", new File(out, String.format("f%03d.png", k))); }
            System.exit(0);
        }
        String[] shots = set.getOrDefault("shots", "-1,-.7,-.5,-.3,-.1,.1,.3,.6").split(","); int shot = 0; lab.frames = (int) f(set, "frames", 3); long t0 = System.nanoTime();
        if (set.containsKey("state")) { for (String t : set.get("state").split(",")) { LabState.load(e, new File(t)); lab.shoot(0, eye, 0, f(set, "yaw", 0), eye - f(set, "down", 12), -100, f(set, "crop", 50)); lab.save("surge", 2); } System.exit(0); }
        if (set.containsKey("town") && f(set, "check", 0) > 0) {      // what the front swells in a yard must not leave it as a jet: on open ground its air is at 240 m/s
            double most = 0; while (e.time() < from + .25) { e.step(dt, List.of()); most = Math.max(most, e.topSpeed); } boolean good = most > 150 && most < 320; System.out.printf(Locale.ROOT, "%s: the fastest air among the houses %.0f m/s%n", good ? "town" : "FAILED town", most); System.exit(good ? 0 : 1);
        }
        if (f(set, "check", 0) > 0) {     // the roll (docs/design/nuclear-wave.md): its dust goes ahead at the edge and stands at about a crest a quarter of a second later, for it is given its height and not thrown up to it; it runs on ever slower and has all but stopped a second after the edge (what stops at once stands in round pillars, what does not runs away), and keeps its height, no more later on; the times are those of the table in ages()
            while (e.time() < from + .4) e.step(dt, List.of()); double[][] a = ages(e, far, turn, v, comes + .4); double swift = Math.max(a[2][1], a[3][1]), born = a[5][5], goes = a[7][1], rests = a[12][1], stands = a[11][5], later = a[13][5];
            boolean good = swift > 25 && born > 14 && born < 40 && goes < .85 * swift && rests < .2 * swift && stands > 18 && stands < 40 && later > 18 && later < 40; System.out.printf(Locale.ROOT, "%s: ahead %.0f m/s at the edge, %.0f m high after .25 s, ahead %.0f after .45 s and %.0f after 1.15 s, stands %.0f m high, then %.0f%n", good ? "surge" : "FAILED surge", swift, born, goes, rests, stands, later); System.exit(good ? 0 : 1);
        }
        while (shot < shots.length) { e.step(dt, List.of()); if (f(set, "tell", 0) > 0) System.out.printf(Locale.ROOT, "%.2f speed %.0f, bricks %d %s, tight %.2f, refused %d%n", e.time() - from, e.topSpeed, e.bricksInUse(), Arrays.toString(e.bricksByLevel()), e.tight(), e.grid.refused); if (f(set, "tell", 0) > 0 && e.topSpeed > 230) System.out.println(e.where(0, 0, true)); double now = e.time() - from; if (now < Float.parseFloat(shots[shot]) - 1e-3) continue; shot++;
            if (set.containsKey("keep")) LabState.save(e, "surge", new File(out, "surge" + shots[shot - 1] + ".state"));
            lab.log(String.format(Locale.ROOT, "surge %.2f %.0fs", now, (System.nanoTime() - t0) / 1e9)); ages(e, far, turn, v, e.time() - from + comes); if (f(set, "look", 1) > 0) lab.shoot(0, eye, 0, f(set, "yaw", 0), eye - f(set, "down", 12), -100, f(set, "crop", 50)); if (f(set, "look", 1) > 0) lab.save("surge", 2); }
        System.exit(0);
    }

    /**
     * Walls that fall while gas is given, which the coarse bricks hear of {@code late} steps after the fine ones, as the game reads them: the gas of the rooms they open is not taken for that of the cracks the coarse cells still know. The
     * air stays about as fast as with all told at once. log=1 step by step.
     */
    static void unheard(Map<String, String> set) throws Exception {
        words(set, "late off log finest"); double[] most = new double[2], leak = new double[2]; int finest = (int) f(set, "finest", 2);
        for (int k = 0; k < 2; k++) {
            LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 48); MatterLab lab = new MatterLab(w, 128, new File(".")); MatterEngine e = lab.engine; e.law.finest = finest; e.eye(0, 12, -60); int late = k == 0 ? 0 : (int) f(set, "late", 6); w.hears = b -> b.get(0) > finest ? late : 0;
            // a block of houses, solid but for flues a block wide
            w.box(-24, 0, -24, 24, 16, 24, 1); for (int x = -22; x < 24; x += 8) for (int z = -22; z < 24; z += 8) w.box(x, 1, z, x + 1, 17, z + 1, 0);
            for (int n = 0; n < 12; n++) {
                if (n == 3) { for (int x = -24; x < 24; x += 16) for (int z = -24; z < 24; z += 16) { w.box(x + 1, 0, z + 1, x + 15, 16, z + 15, 0); } w.changed(0); }
                e.step(.05f, List.of(new Release(0, 8, 0, Shape.disc(0, 0, 0, 24, 14), new Amounts(20, 0, 0, 0, 0, 0, n < 3 ? 0 : 1500, 0, 0, 0, 0), 0, 7, Dust.GREY, false)));
                most[k] = Math.max(most[k], e.topSpeed); leak[k] = Math.max(leak[k], e.worstDivergence); if (f(set, "log", 0) > 0) System.out.printf(Locale.ROOT, "%d late: %.2f s %.0f m/s, leak %.1f 1/s, bricks %s%n", late, e.time(), e.topSpeed, e.worstDivergence, Arrays.toString(e.bricksByLevel()));
            }
        }
        boolean good = most[0] < 320 && most[1] < f(set, "off", 1.5f) * most[0]; System.out.printf(Locale.ROOT, "%s: %.0f m/s, leak %.1f 1/s; with all told at once %.0f and %.1f%n", good ? "unheard" : "FAILED unheard", most[1], leak[1], most[0], leak[0]); if (!good) System.exit(1);
    }

    /** Wind over hills in coarse cells, whose faces are open to cells that hold hardly any air or none: as much comes out of each as goes in. */
    static void hills() throws Exception {
        LabWorld w = new LabWorld(636, -64, 128, 128, -71, 97); w.hills = (x, z) -> 65 + (int) Math.round(60 * (Math.sin(x / 170.) * Math.cos(z / 130.) + .3 * Math.sin(x / 23. + z / 31.)));
        MatterLab lab = new MatterLab(w, 256, new File(".")); MatterEngine e = lab.engine; e.vast = true; e.law.finest = 7; e.law.windX = 8; e.law.ground = 65; e.eye(700, 95, -3000);
        for (int k = 0; k < 60; k++) e.step(.2f, List.of(new Release(700, 65, 0, Shape.disc(0, 0, 0, 2100, 15), new Amounts(3e6, 0, 0, 0, 0, 3e6, 0, 0, 0, 0, 0), 0, 7 + k, Ground.TURF.dust, false)));
        float leak = LabMushroom.leak(e); boolean good = leak < .2 && e.worstDivergence < .1;
        System.out.printf(Locale.ROOT, "%s: leak %.2f m/s, divergence %.3f 1/s, speed %.0f m/s, bricks %s%n", good ? "hills" : "FAILED hills", leak, e.worstDivergence, e.topSpeed, Arrays.toString(e.bricksByLevel())); if (!good) System.exit(1);
    }

    private static double cover(MatterLab lab) {
        lab.screen().forget(); lab.frame(new float[]{0, 8, -40, 0, 8, 0, 60}, null, 0, 0, false); return covered(lab);
    }

    /** Share of the last frame that its matter hides, 0 to 1. */
    static double covered(MatterLab lab) {
        float[] p = pixels(lab.screen().picture, lab.width, lab.height); double a = 0; for (int i = 3; i < p.length; i += 4) a += 1 - p[i]; return a * 4 / p.length;
    }

    /** A step prepared a piece a frame gives the same matter as one prepared at once, and until it is whole the matter seen stays as it was. */
    static void pieces() {
        MatterEngine[] e = new MatterEngine[2]; int most = 0;
        for (int i = 0; i < 2; i++) {
            LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 32); w.box(4, 0, -20, 40, 20, 20, 2); w.box(4, 0, -16, 40, 16, 16, 0);
            e[i] = new MatterEngine(64, new LateBlocks(w, 1, new HashMap<>(), new int[1])); e[i].wait = true; e[i].law.windX = 8; e[i].eye(0, 8, -40);
        }
        e[1].slice = 1;
        for (int k = 0; k < 12; k++) {
            List<Release> in = k % 6 > 1 ? List.of() : List.of(new Release(-7 + k, 4, k, Shape.ball(0, 0, 0, 3), new Amounts(500, 100, 0, 0, 0, 0, 0, 3000, 0, 0, 0), 0, 7 + k, Ground.TURF.dust, false));
            e[0].step(.05f, in); int frames = 0; byte[][] before = slots(e[1], null); boolean[] of = new boolean[e[1].grid.slots]; for (int i = 0; i < of.length; i++) of[i] = e[1].grid.at[i] != null; e[1].begin(.05f, in);
            for (double share = 0; e[1].busy(); share += .1, frames++) {
                e[1].work(share);
                if (e[1].preparing() && e[1].grid.changed && !Arrays.deepEquals(only(before, of), slots(e[1], of))) { System.out.println("FAILED: matter changed while step " + k + " was prepared"); System.exit(1); }
            }
            most = Math.max(most, frames); double[] whole = e[0].held(), parts = e[1].held();
            if (!Arrays.equals(whole, parts) || !Arrays.equals(e[0].bricksByLevel(), e[1].bricksByLevel())) { System.out.printf("FAILED at step %d: %s, in pieces %s%n", k, Arrays.toString(whole), Arrays.toString(parts)); System.exit(1); }
        }
        System.out.printf(Locale.ROOT, "pieces: the same matter to the last bit; at most %d frames a step, bricks %s, refused %d%n", most, Arrays.toString(e[1].bricksByLevel()), e[1].grid.refused);
        for (MatterEngine x : e) x.close();
    }

    /** A far rocket's smoke, given beside a corner of the coarse cells round its bricks: it stays where it was given. */
    static void corner() {
        for (float[] at : new float[][]{{-15.2f, 65.8f, -128.4f, 500}, {-11.1f, 1, 489.7f, 0}, {-746.3f, 1, -535, 0}}) {
            LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 32); MatterEngine e = new MatterEngine(256, w); e.wait = true; e.law.windX = 0; e.law.angle = .011f; e.eye(0, 67, at[3]);
            for (int k = 0; k < 3; k++) e.step(.05f, k > 0 ? List.of() : List.of(new Release(at[0], at[1], at[2], Shape.ball(0, 0, 0, 1.8), new Amounts(355, 0, 0, 0, 0, 230, 28, 0, 0, 0, 0), 0, 7, Ground.TURF.dust, false)));
            double all = e.held()[0], near = e.held(new double[]{at[0] - 24, at[1] - 24, at[2] - 24, at[0] + 24, at[1] + 24, at[2] + 24})[0];
            System.out.printf(Locale.ROOT, "corner at %.0f %.0f %.0f: soot %.0f of 355, %.0f of it within 24 m; bricks %s%n", at[0], at[1], at[2], all, near, Arrays.toString(e.bricksByLevel()));
            if (Math.abs(all - 355) > 4 || near < 350) { System.out.println("FAILED"); System.exit(1); }
            e.close();
        }
    }

    /** Smoke blown into a tunnel whose blocks are read late (0, 1 and 3 steps): it goes in, the later the less, and none of it is lost. */
    static void tunnel() {
        for (int lag : new int[]{0, 1, 3}) {
            LabWorld w = new LabWorld(-64, -64, 128, 128, -16, 32); w.box(0, 0, -20, 40, 20, 20, 2); w.box(0, 0, -16, 40, 16, 16, 0);
            MatterEngine e = new MatterEngine(192, new LateBlocks(w, lag, new HashMap<>(), new int[1])); e.wait = true; e.law.windX = 8; e.law.finest = 1; e.eye(0, 8, -40);
            for (int k = 0; k < 32; k++) e.step(.05f, k > 0 ? List.of() : List.of(new Release(-7, 8, 0, Shape.ball(0, 0, 0, 5), new Amounts(1000, 0, 0, 0, 0, 0, 0, 5000, 0, 0, 0), 0, 7, Ground.TURF.dust, false)));
            double all = e.held()[0], in = e.held(new double[]{0, 0, -16, 40, 16, 16})[0];
            System.out.printf(Locale.ROOT, "tunnel, blocks read after %d steps: soot %.0f of 1000, %.0f of it inside; bricks %s%n", lag, all, in, Arrays.toString(e.bricksByLevel()));
            if (Math.abs(all - 1000) > 10 || in < 200) { System.out.println("FAILED"); System.exit(1); }
            e.close();
        }
    }

    /** The land round a strike of a game, told by its words: flat, at the height it stood on, its middle at the engine's {@code x}, {@code z}. */
    private static LabWorld field(float x, float z, int base) {
        LabWorld w = new LabWorld((int) x - 64, (int) z - 64, 128, 128, base - 16, base + 32); w.game = true; w.hills = (a, b) -> base; w.far = ua.zentix.matter.blocks.LabCells.ground(w.hills); return w;
    }

    /**
     * A strike as the game has it ({@link LabPlay}), in the open or among the scene's walls; every shot is a picture, and a state to look at again with {@link #view}. With the words of a strike in a game ({@link ua.zentix.incoming.client.matter.Struck#words})
     * it stands where that one stood, on flat land.
     */
    static void run(String scene, File out, Map<String, String> set) throws Exception {
        words(set, "slots few angle wind windz winddir windspeed end from dist shots states cost bench log breaks x z base eyes sweeps load cooling clean inside stable conf pace");
        boolean house = scene.equals("house") || scene.equals("shut"), game = set.containsKey("eyes"); if (!game && (set.containsKey("x") || set.containsKey("z") || set.containsKey("base"))) throw new IllegalArgumentException("x=, z= and base= are places of a game's world: they need its eyes=; in the lab's own at=x:z"); String weapon = set.get("weapon"); String[] from = set.getOrDefault("from", house ? "near" : "mid").split(","); float[] at = LabStrikes.at(set);
        float[] c = weapon != null && !set.containsKey("from") ? strikeCamera(weapon, 0, f(set, "dist", 0)) : camera(scene, from[0], f(set, "dist", 0)); Vec3 eye = new Vec3(at[0] + c[0], c[1], at[1] + c[2]); int ox = 0, oz = 0, base = 0;
        if (game) {
            String[] p = set.get("eyes").split(":"); eye = new Vec3(Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2])); ox = Matter.origin(eye.x); oz = Matter.origin(eye.z);
            at = new float[]{(float) (Double.parseDouble(set.get("x")) - ox), (float) (Double.parseDouble(set.get("z")) - oz)}; base = Math.round(f(set, "base", 65));
        }
        LabWorld w = game ? field(at[0], at[1], base) : world(scene); MatterLab lab = new MatterLab(w, (int) f(set, "slots", MatterSettings.MEDIUM.bricks()), out); MatterEngine e = lab.engine;
        e.law.sweeps = (int) f(set, "sweeps", e.law.sweeps); e.law.confinement = f(set, "conf", e.law.confinement); e.law.load = f(set, "load", e.law.load); e.law.cooling = f(set, "cooling", e.law.cooling); e.law.calmClean = f(set, "clean", e.law.calmClean); e.law.calmMatter = f(set, "inside", e.law.calmMatter); e.law.stable = f(set, "stable", e.law.stable);
        for (String t : "sweeps conf load cooling clean inside stable".split(" ")) if (set.containsKey(t)) System.out.println("NOT THE GAME'S: " + t + "=" + set.get(t));
        Ground ground = LabStrikes.land(set); w.ground = ground.dust; float end = f(set, "end", 9);
        // dry ground is darker than its fine dust
        if (ground != Ground.TURF) { var m = ground.matter; lab.turf = new float[]{m.r * .55f, m.g * .5f, m.b * .45f}; }
        LabPlay play = new LabPlay(lab, eye); MatterSettings m = play.air.settings; play.air.settings = new MatterSettings(m.bricks(), (int) f(set, "few", m.few()), f(set, "angle", m.angle()), m.budget());
        // the player's settings go together: what is of none of them is a trial
        if (Stream.of(MatterSettings.LOW, MatterSettings.MEDIUM, MatterSettings.HIGH).noneMatch(o -> o.few() == play.air.settings.few() && o.angle() == play.air.settings.angle())) System.out.println("NOT THE GAME'S: few=" + play.air.settings.few() + " angle=" + play.air.settings.angle());
        if (set.containsKey("windspeed")) play.air.wind(new ua.zentix.base.api.Wind(Double.parseDouble(set.getOrDefault("winddir", "0")), Double.parseDouble(set.get("windspeed")))); else { play.air.windX = f(set, "wind", 3); play.air.windZ = f(set, "windz", 1); }
        LabStrikes strikes = new LabStrikes(set, w, house, at[0], base, at[1]); MatterSource source = strikes.source; strikes.give(play, ox, oz);
        if (strikes.struck != null && (game || scene.equals("strike"))) System.out.println("[matter] in the lab: " + strikes.struck.words(new Vec3(ox + (double) at[0], base, oz + (double) at[1]), base, ground, LabMushroom.low(play.air.windX, play.air.windZ), eye));
        { var t = source.total(); System.out.println(String.format("emitters give soot=%.0f fine=%.0f coarse=%.0f heat=%.0f gas=%.0f grains=%.0f", t.soot(), t.fine(), t.coarse(), t.heat(), t.gas(), t.grains())); if (source.wave() != null) { t = source.wave().total(w.ground); System.out.println(String.format("wave gives fine=%.0f coarse=%.0f out to %.0f m", t.fine(), t.coarse(), source.wave().outer())); } }
        if (scene.equals("door") && set.containsKey("breaks")) play.at(f(set, "breaks", 0), () -> { w.box(5, 0, -4, 6, 4, 5, 0); w.box(0, 4, -4, 6, 5, 5, 0); w.changed(1); lab.upload(); });     // its wall and a part of the roof are blown out
        // the player leaves and comes back: the house goes to coarse cells and to fine ones, and another strike asks for them
        if (scene.equals("shut")) { Vec3 here = eye; play.at(.4, () -> play.eye = here.add(0, 0, -400)); play.at(3.8, () -> { play.eye = here; play.matter.add(source, Vec3.ZERO, 0, 3.8, 7).sudden(); }); }
        play.begin(ox, oz, 0); if (f(set, "cost", 0) > 0) MatterGl.watch = new MatterGl.Watch();
        boolean bench = f(set, "bench", 0) > 0; double[] spent = new double[5]; if (bench) { lab.width = 2560; lab.height = 1440; }
        float[] shots = weapon != null ? new float[]{.5f, 1, 2, 4, 8, 15, 30, 60} : new float[]{.5f, 1, 2, 4, 6, 9, 15, 25, 40, 60}; if (set.containsKey("shots")) { String[] g = set.get("shots").split("[:,]"); shots = new float[g.length]; for (int i = 0; i < g.length; i++) shots[i] = Float.parseFloat(g[i]); } int shot = 0, n = 0; long t0 = System.nanoTime();
        String keep = set.getOrDefault("states", weapon == null ? "shots" : ""); boolean each = keep.equals("shots"); List<String> states = new ArrayList<>(); if (!each) for (String t : keep.split(":")) if (!t.isEmpty()) states.add(t);
        String land = game ? scene + "@" + at[0] + ":" + at[1] + ":" + base : scene;
        while (play.time() < end - 1e-3) {
            if (bench) org.lwjgl.opengl.GL11C.glFinish();
            long b0 = System.nanoTime(); float dt = play.step(); if (dt == 0) break; double now = play.time(); n++;
            if (bench) {
                // what a frame of the game pays on this GPU: the step, and light and picture at the screen's size
                org.lwjgl.opengl.GL11C.glFinish(); long b1 = System.nanoTime(); lab.frame(c, null, n, 0, false); org.lwjgl.opengl.GL11C.glFinish(); long b2 = System.nanoTime();
                lab.frame(c, c, n, 0, false); org.lwjgl.opengl.GL11C.glFinish(); long b3 = System.nanoTime();
                spent[0] += b1 - b0; spent[1] = Math.max(spent[1], b1 - b0); spent[2] += b3 - b2; spent[3] = Math.max(spent[3], b3 - b2); spent[4] += b2 - b1 - (b3 - b2);
                int every = Math.round(1 / dt);
                if (n % every == 0) { System.out.printf(Locale.ROOT, "bench t=%.0f bricks=%d step %.2f ms (worst %.2f) picture %.2f ms (worst %.2f) light %.2f ms%n", now, e.bricksInUse(), spent[0] / 1e6 / every, spent[1] / 1e6, spent[2] / 1e6 / every, spent[3] / 1e6, spent[4] / 1e6 / every); java.util.Arrays.fill(spent, 0); }
            }
            if (scene.equals("shut") && n % 5 == 0) {
                // cells of 4 m at the walls may keep the street's air: while there are any, the inner box tells
                double[] h = e.held(new double[]{11, 2, -5, 21, 6, 2}), k = e.held(new double[]{12, 0, -4, 20, 8, 0});
                System.out.printf(Locale.ROOT, "in the shut house at %.2f s: fine %.3g coarse %.3g soot %.3g grains %.3g, cells to level %.0f; its middle: fine %.3g coarse %.3g, level %.0f%n", now, h[1], h[2], h[0], h[5], h[8], k[1], k[2], k[8]);
            }
            if (scene.equals("cell") && n % 4 == 0) {
                double[] h = e.held(new double[]{-4, 0, -4, 5, 4, 5}), k = e.held(); Amounts g = source.total();
                System.out.printf(Locale.ROOT, "in the room at %.2f s: soot %.4g of %.4g, given %.4g; fine %.4g of %.4g; heat %.4g of %.4g; coarse %.4g of %.4g, in all %.4g; grains %.4g of %.4g, in all %.4g; its cells to level %.0f%n", now, h[0], k[0], e.given, h[1], k[1], h[3], k[3], h[2], k[2], g.coarse(), h[5], k[5], g.grains(), h[8]);
            }
            if (!bench && strikes.many == 1 && n % 10 == 0) {
                double[] h = e.held(); System.out.printf(Locale.ROOT, "t=%.2f given soot %.0f fine %.0f, raised by the wave %.0f; held soot %.0f fine %.0f coarse %.0f heat %.0f mist %.0f grains %.0f%n", now, e.given, e.dust, e.raised, h[0], h[1], h[2], h[3], h[4], h[5]);
            }
            if (set.containsKey("pace") && Math.floor(now / f(set, "pace", 1) + 1e-3) > Math.floor((now - dt) / f(set, "pace", 1) + 1e-3)) System.out.println(LabPace.of(e, now, at[0], base, at[1]));
            if (n % 10 == 0 && MatterGl.watch != null) System.out.println(LabBench.line("ms a step:", MatterGl.watch.sum(), 10));
            if (n % (int) f(set, "log", 10) == 0) lab.log(String.format("tight=%.2f %.0fs", e.tight(), (System.nanoTime() - t0) / 1e9));
            for (String s : states) if (Math.abs(now - Double.parseDouble(s)) < dt / 2) LabState.save(e, land, new File(out, String.format("%s-%s.state", scene, s)));
            if (!bench && shot < shots.length && now >= shots[shot] - 1e-3) {
                String name = weapon == null ? scene : weapon + "-" + ground.name().toLowerCase(Locale.ROOT);
                if (each) LabState.save(e, land, new File(out, String.format("%s-%s.state", name, shots[shot])));
                shot++; play.lit(1);
                for (String v : from) { c = weapon != null && !set.containsKey("from") ? strikeCamera(weapon, (float) now, f(set, "dist", 0)) : camera(scene, v, f(set, "dist", 0)); lab.shoot(at[0] + c[0], base + c[1], at[1] + c[2], at[0] + c[3], base + c[4], at[1] + c[5], c[6]); }
                lab.save(name, Math.max(3, from.length));
            }
        }
    }

    /** A strike seen level from a distance that holds its cloud; from farther once it has grown. */
    private static float[] strikeCamera(String weapon, float age, float dist) {
        float d = dist > 0 ? dist : switch (weapon) { case "grad", "rocket" -> 45; case "missile", "water" -> 130; case "buster", "bunker" -> 220; default -> 90; };
        if (age > 6) d *= 2.4f;
        return new float[]{0, 6, -d, 0, d * .33f, 0, 60};
    }

    /** One more step of a loaded state with what the scene's strike still gives; its wave has passed. */
    private static void on(MatterEngine e, String scene, float dt) { e.step(dt, given(scene, e.time(), dt)); }

    private static List<Release> given(String scene, double t, float dt) {
        List<Release> now = new ArrayList<>();
        for (Emitter m : new LabStrikes(new HashMap<>(), world(scene), scene.equals("house")).source.emitters()) { Release r = Release.of(m, 0, 0, 0, t, t + dt); if (r != null) now.add(r); }
        return now;
    }

    /** Eye, target, field of view. */
    static float[] camera(String scene, String name, float dist) {
        boolean house = scene.equals("house") || scene.equals("shut");
        float[] c = switch (name) {
            case "near" -> house ? new float[]{8, 20, -38, 8, 4, 0, 60} : new float[]{14, 2, -21, 0, 12, 0, 70};
            case "mid" -> house ? new float[]{-20, 12, -86, 10, 6, 0, 45} : new float[]{0, 2, -90, 4, 32, 0, 60};
            case "axis" -> new float[]{.5f, 14, -90, .5f, 25, 0, 60};      // the middle column looks exactly along an axis
            case "hill" -> new float[]{0, 60, -2500, 0, 60, 0, 70};
            case "field" -> new float[]{0, 2, -1200, 0, 60, 0, 70};
            case "far" -> new float[]{60, 4, -500, 0, 45, 0, 24};
            case "inside" -> scene.equals("shut") ? new float[]{20.5f, 3.6f, 1.2f, 11, 4, -2, 80} : house ? new float[]{15, 1.6f, 3, 24, 2.5f, 8, 75} : new float[]{5, 1.6f, -9, 40, 8, 30, 75};
            case "room" -> new float[]{23.5f, 1.6f, 12.2f, 18, 1.8f, 9, 75};
            case "pit" -> new float[]{4, 4, -7, 12, -4, 1, 60};
            case "vent" -> new float[]{6, 2, -9, 2, 3.5f, 1, 60};
            case "top" -> new float[]{30, 70, -40, 6, 0, 0, 60};
            default -> throw new IllegalArgumentException(name);
        };
        if (dist > 0) c[2] = -dist;
        float[] of = place(scene); if (of != null) for (int i = 0; i < 6; i++) c[i] += of[new int[]{0, 2, 1}[i % 3]];
        return c;
    }

    /** Pictures of saved states: {@code state=a,b view=near,mid light=day,low}, a row for each state and view;
     * {@code on=1.5} lets the matter go on for as many seconds first, {@code save} keeps what came of it. */
    static void view(File out, Map<String, String> set) throws Exception {
        String[] states = set.get("state").split(","), views = set.getOrDefault("view", "mid").split(","), lights = set.getOrDefault("light", "day").split(",");
        MatterLab lab = null;
        for (String s : states) {
            LabState.Head h = LabState.head(new File(s));
            if (lab == null) lab = new MatterLab(world(h.scene()), h.slots(), out);
            LabState.load(lab.engine, new File(s)); MatterPicture p = lab.engine.picture;
            lab.engine.law.windX = 3; lab.engine.law.windZ = 1;
            float[] from = camera(h.scene(), views[0], 0); lab.engine.eye(from[0], from[1], from[2]);
            lab.engine.vast |= f(set, "vast", 0) > 0;       // as beside a great cloud: with on=.05 the light is that one's (light.csh, DARK)
            for (int n = Math.round(f(set, "on", 0) / .05f); n > 0; n--) on(lab.engine, h.scene(), .05f);
            if (set.containsKey("save")) LabState.save(lab.engine, h.scene(), new File(set.get("save")));
            lab.frames = (int) f(set, "frames", 8); lab.width = (int) f(set, "width", 960); lab.height = lab.width * 9 / 16; p.detail = f(set, "detail", 1); p.sparse = (int) f(set, "sparse", p.sparse); p.keep = (int) f(set, "keep", 24);
            if (set.containsKey("ball")) { List<MatterPicture.Ball> all = new ArrayList<>(); for (String one : set.get("ball").split(",")) { String[] b = one.split(":"); float[] v = new float[9]; for (int i = 0; i < b.length; i++) v[i] = Float.parseFloat(b[i]); all.add(new MatterPicture.Ball(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8])); } lab.lamps = all; }
            for (String v : views) for (String l : lights) {
                lab.light = MatterLab.Light.of(l); float[] c = camera(h.scene(), v, 0);
                if (set.containsKey("eye")) { String[] g = set.get("eye").split(":"); for (int i = 0; i < 7; i++) c[i] = Float.parseFloat(g[i]); }
                if (set.containsKey("crop")) c[6] = f(set, "crop", 60);
                long t0 = System.nanoTime(); lab.shoot(c[0], c[1], c[2], c[3], c[4], c[5], c[6]);
                System.out.printf("%s %s %s %.1fs%n", new File(s).getName(), v, l, (System.nanoTime() - t0) / 1e9);
            }
        }
        lab.save(set.getOrDefault("name", "view"), (int) f(set, "across", lights.length));
        int err = org.lwjgl.opengl.GL11C.glGetError(); if (err != 0) System.out.println("GL error " + Integer.toHexString(err));
    }

    /**
     * A camera in motion past a saved state, 60 frames a second: {@code move=still|turn|walk|pan}, {@code live=1} lets the matter go on as the game does ({@link LabPlay}).
     * Turn: half a turn away and back in 0.2 s, then still. Pan: {@code degrees=120} a second. {@code eye=x:y:z:tx:ty:tz:fov}; {@code stroll=} m/s: the camera stands, but the viewer whom the levels follow walks up to it, so all that changes in the picture is the matter; {@code ends=187}: the land ends so many m off, {@code blind=1} and the matter knows of no land ({@link MatterLab#ends}); {@code truth=N}: the last instant of a live film again, N frames of full rays. Prints how far each picture is from one gathered over 64 frames.
     */
    static void film(File out, Map<String, String> set) throws Exception {
        words(set, "state width light view frames live move degrees eye crop sparse stroll truth ends blind"); LabState.Head h = LabState.head(new File(set.get("state"))); MatterLab lab = new MatterLab(world(h.scene()), h.slots(), out); LabState.load(lab.engine, new File(set.get("state")));
        lab.width = (int) f(set, "width", 960); lab.height = lab.width * 9 / 16; lab.light = MatterLab.Light.of(set.getOrDefault("light", "day")); lab.world.ground = LabStrikes.land(set).dust; lab.ends = f(set, "ends", 0); lab.blind = f(set, "blind", 0) > 0;
        MatterEngine e = lab.engine; float[] c = camera(h.scene(), set.getOrDefault("view", "mid"), 0), was = null; int frames = (int) f(set, "frames", 24); boolean live = f(set, "live", 0) > 0; String move = set.getOrDefault("move", "still");
        if (set.containsKey("eye")) { String[] g = set.get("eye").split(":"); for (int i = 0; i < 7; i++) c[i] = Float.parseFloat(g[i]); }
        if (set.containsKey("crop")) c[6] = f(set, "crop", 60);
        java.awt.image.BufferedImage truth = null, last = null; LabPlay play = null; double from = e.time();
        if (live) { play = new LabPlay(lab, new Vec3(c[0], c[1], c[2])); play.air.windX = 3; play.air.windZ = 1; float[] of = place(h.scene()); if (of == null) of = new float[3]; new LabStrikes(set, lab.world, h.scene().equals("house"), of[0], of[2], of[1]).give(play, 0, 0); play.begin(0, 0, 0); lab.shine(play.matter.lights(1)); }
        else { e.eye(c[0], c[1], c[2]); lab.frames = 64; e.picture.keep = 64; int sparse = (int) f(set, "sparse", e.picture.sparse); e.picture.sparse = 1; truth = lab.shoot(c[0], c[1], c[2], c[3], c[4], c[5], c[6]); e.picture.keep = 24; e.picture.sparse = sparse; javax.imageio.ImageIO.write(truth, "png", new File(out, "truth.png")); }
        for (int n = 0; n < frames; n++) {
            float left = (frames - 1 - n) / 60f; float[] k = c.clone();
            if (move.equals("turn")) { double a = n < 12 ? Math.PI * Math.min(1, (12 - n) / 6.) : 0, dx = c[3] - c[0], dz = c[5] - c[2]; k[3] = (float) (c[0] + dx * Math.cos(a) - dz * Math.sin(a)); k[5] = (float) (c[2] + dx * Math.sin(a) + dz * Math.cos(a)); }
            if (move.equals("pan")) { double a = Math.toRadians(f(set, "degrees", 120)) * left, dx = c[3] - c[0], dz = c[5] - c[2]; k[3] = (float) (c[0] + dx * Math.cos(a) - dz * Math.sin(a)); k[5] = (float) (c[2] + dx * Math.sin(a) + dz * Math.cos(a)); }
            if (move.equals("walk")) { k[0] -= 6 * left; k[3] -= 6 * left; }
            if (live) { float away = f(set, "stroll", 0) * left / (float) Math.max(1e-3, Math.hypot(c[3] - c[0], c[5] - c[2])); play.eye = new Vec3(c[0] - (c[3] - c[0]) * away, c[1], c[2] - (c[5] - c[2]) * away); }
            var i = live ? play.frame(from + n / 60., k, 1) : lab.frame(k, was, n, 0, true); was = k; javax.imageio.ImageIO.write(i, "png", new File(out, String.format("f%03d.png", n)));
            if (truth != null) System.out.printf("%d %.2f%n", n, apart(i, truth)); else if (last != null) System.out.printf("%d%s %.2f from the frame before%n", n, play.came ? " (step)" : "", apart(i, last));
            last = i;
        }
        // the last instant again with rays enough: what the frames should have shown
        if (live && f(set, "truth", 0) > 0) { lab.relight = false; lab.frames = (int) f(set, "truth", 0); e.picture.keep = 64; e.picture.sparse = 1; javax.imageio.ImageIO.write(lab.shoot(c[0], c[1], c[2], c[3], c[4], c[5], c[6]), "png", new File(out, "truth.png")); }
    }

    /**
     * A film of a steady fire at 30 frames a second, {@code seconds} from the age {@code from} on, as the game has it ({@link LabPlay}): {@code fire=oil} a burning pool, {@code campfire}; {@code weapon=} a
     * strike instead, {@code state=} a saved one.
     * Its pattern may not change all at once: {@code tools/matter_lab/jumps.py} compares neighbouring frames.
     */
    static void fire(File out, Map<String, String> set) throws Exception {
        words(set, "heat fire state scene slots width sparse from seconds view fps ends blind flows coarse states");
        boolean camp = set.getOrDefault("fire", "oil").equals("campfire"), strike = set.containsKey("weapon"); LabState.Head h = set.containsKey("state") ? LabState.head(new File(set.get("state"))) : null; String scene = h != null ? h.scene() : set.getOrDefault("scene", "turf");
        boolean vent = scene.equals("vent"); LabWorld w = h != null || strike || vent ? world(scene) : new LabWorld(-64, -64, 128, 128, -8, 24); w.game = true; MatterLab lab = new MatterLab(w, h != null ? h.slots() : (int) f(set, "slots", MatterSettings.MEDIUM.bricks()), out); lab.ends = f(set, "ends", 0); lab.blind = f(set, "blind", 0) > 0;
        lab.width = (int) f(set, "width", 480); lab.height = lab.width * 9 / 16; MatterEngine e = lab.engine; if (h != null) LabState.load(e, new File(set.get("state"))); e.picture.sparse = (int) f(set, "sparse", e.picture.sparse);
        double from = h != null ? e.time() : f(set, "from", 3), all = from + f(set, "seconds", 6); int fps = (int) f(set, "fps", 30);
        float[] c = strike || vent ? camera(scene, set.getOrDefault("view", vent ? "vent" : "mid"), 0) : camp ? new float[]{3, 1.7f, -13, 2, 5, 0, 65} : new float[]{0, 1.6f, -25, 1.5f, 5, 0, 40};
        LabPlay play = new LabPlay(lab, new Vec3(c[0], c[1], c[2])); if (set.containsKey("coarse")) play.air.settings = new MatterSettings(play.air.settings.bricks(), 1, play.air.settings.angle() * f(set, "coarse", 1), play.air.settings.budget()); play.air.windX = camp ? 1.2f : 3; play.air.windZ = camp ? .3f : 1;
        if (strike) { w.ground = LabStrikes.land(set).dust; new LabStrikes(set, w, scene.equals("house")).give(play, 0, 0); } else play.at(0, () -> play.matter.add(camp ? LabExamples.campfire(all + 1, 3) : vent ? stream(f(set, "heat", 1), all + 1) : LabExamples.oil(all + 1, 7), vent ? new Vec3(1, -6, 1) : Vec3.ZERO, vent ? -10 : 0, 0, 0).steady());
        play.begin(0, 0, 0); while (play.time() < from - 1e-3) play.unseen();
        if (set.containsKey("states")) LabState.save(e, scene, new File(out, "fire.state"));
        if (set.containsKey("flows")) {
            LabFlows flows = new LabFlows(e); while (play.time() < all) { play.unseen(); flows.look(); }
            double other = flows.told(); if (other > f(set, "flows", 1)) throw new IllegalStateException("lumps are exchanged: " + other); return;
        }
        // a pool's smoke needs some seconds to the left edge: until then nothing touches the ground and the sky there, so nothing may change
        boolean bare = !camp && !strike && !vent && h == null; java.awt.image.BufferedImage first = null; double start = play.time(); int n = 0;
        for (; start + n / (double) fps < all; n++) {
            var i = play.frame(start + n / (double) fps, c, 1); if (play.came) System.out.println("frame " + n + " bricks " + java.util.Arrays.toString(e.bricksByLevel()));
            if (bare && first == null) first = i; else if (bare && e.time() < 3) for (int y = 0; y < lab.height; y++) for (int x = 0; x < lab.width / 16; x++) if (i.getRGB(x, y) != first.getRGB(x, y)) throw new IllegalStateException("frame " + n + ": untouched ground or sky changes at " + x + ", " + y);
            javax.imageio.ImageIO.write(i, "png", new File(out, String.format("f%03d.png", n)));
        }
        double[] is = e.held(); System.out.printf(Locale.ROOT, "soot %.0f of %.0f given; fine dust %.0f of %.0f given and %.0f raised (the reading of %.2f s)%n", is[0], e.given, is[1], e.dust, e.raised, e.read);
        double g = Math.max(is[0] + is[1], 1e-9), y = is[10] / g, x = is[11] / g; System.out.printf(Locale.ROOT, "its middle %.2f m high, %.2f m off, spread up %.2f m; heat %.0f%n", y, x, Math.sqrt(Math.max(is[14] / g - y * y, 0)), is[3]);
        System.out.printf("%d frames; fastest gas %.1f m/s, matter %.1f%n", n, e.topSpeed, e.race);
    }

    /** The pool's soot with so much of its heat: a stream as thick, and slower. */
    private static MatterSource stream(float heat, double seconds) {
        var a = Amounts.matter(2.4e6 / 43e6 * .04 * LabExamples.SOOT, 0, 0, 0).plus(Amounts.heat(2.4e6 * .7 * heat)); return MatterSource.of(Emitter.steady(a.times(seconds), 0, seconds, Shape.column(0, 0, 0, 0, 2.7, 0, 1.26), Dust.GREY, .4, 7));
    }

    /**
     * A town that burns under a crowded sky: {@code hearths=} fires, given piece by piece as the game's are, and {@code strikes=} blasts of {@code kg=} among them, one {@code every=} s. {@code coarse=64}: the cells are so many times wider than the setting's, as where bricks run
     * short; {@code coarse=1 slots=128}: they really do. A film from {@code from=} on, 30 frames a second; {@code states=1} keeps the matter there, {@code state=} goes on from it with the same words.
     * No part of the smoke may go or come at once: {@code tools/matter_lab/jumps.py patch=.25}.
     */
    static void town(File out, Map<String, String> set) throws Exception {
        words(set, "slots width coarse from seconds hearths strikes every spread watts eye state states");
        LabWorld w = world("turf"); w.game = true; MatterLab lab = new MatterLab(w, (int) f(set, "slots", MatterSettings.MEDIUM.bricks()), out); lab.width = (int) f(set, "width", 480); lab.height = lab.width * 9 / 16; MatterEngine e = lab.engine; if (set.containsKey("state")) LabState.load(e, new File(set.get("state")));
        float[] c = {0, 3, -45, 0, 14, 0, 60}; if (set.containsKey("eye")) { String[] g = set.get("eye").split(":"); for (int i = 0; i < 7; i++) c[i] = Float.parseFloat(g[i]); }
        LabPlay play = new LabPlay(lab, new Vec3(c[0], c[1], c[2])); play.air.windX = 3; play.air.windZ = 1; float coarse = f(set, "coarse", 64); MatterSettings m = play.air.settings;
        // with few bricks in use the engine would ask for finer cells again
        play.air.settings = new MatterSettings(m.bricks(), coarse > 1 ? 1 : m.few(), m.angle() * coarse, m.budget());
        double from = f(set, "from", 18), all = from + f(set, "seconds", 6.6f), watts = f(set, "watts", 4e6f); float spread = f(set, "spread", 60); java.util.Random r = new java.util.Random(4);
        for (int h = 0; h < (int) f(set, "hearths", 8); h++) {
            Vec3 at = h == 0 ? new Vec3(0, 1, 0) : new Vec3((r.nextDouble() - .5) * 2 * spread, 1, (r.nextDouble() - .3) * 2 * spread);
            for (int k = 0; k < all; k++) { double t = k; play.at(t, () -> play.matter.add(Fires.burning(watts, Fires.OIL_SOOT, 1.6, 1, 7), at, 0, t, 7).steady()); }
        }
        for (int k = 0; k < (int) f(set, "strikes", 5); k++) {
            Map<String, String> one = new HashMap<>(Map.of("kg", set.getOrDefault("kg", "50"), "seed", String.valueOf(5 + k))); double t = 1 + k * f(set, "every", 3); Vec3 at = new Vec3((r.nextFloat() - .5f) * 2 * spread, 0, (r.nextFloat() - .2f) * 2 * spread);
            var struck = LabStrikes.struck(one, 50, w, (float) at.x, 0, (float) at.z); play.at(t, () -> struck.give((s, where, over, seed, kept) -> play.matter.add(s, where, over, t, seed), at, 0, new ua.zentix.incoming.client.fx.smoke.CloudModel(struck.source(), ua.zentix.base.api.SiteAir.STANDARD)));
        }
        play.begin(0, 0, 0); while (play.time() < from - 1e-3) play.unseen();
        if (set.containsKey("states")) LabState.save(e, "turf", new File(out, "town.state"));
        double start = play.time(); int n = 0;
        for (; start + n / 30. < all; n++) javax.imageio.ImageIO.write(play.frame(start + n / 30., c, 1), "png", new File(out, String.format("f%03d.png", n)));
        double[] is = e.held(); System.out.printf(Locale.ROOT, "%d frames, bricks %s, cells %.1f times coarser; soot %.0f of %.0f given%n", n, java.util.Arrays.toString(e.bricksByLevel()), e.tight() * coarse, is[0], e.given);
    }

    /**
     * The same moment as the end of one pair of solutions and as the beginning of the next: what the picture leaps by when a solution comes, what of it the bricks do that come and
     * go with it, and what it moves in a 60th of a second; in levels of 255 over the whole picture. {@code weapon=} a strike, else a burning pool; {@code save=1} both pictures of each step.
     */
    static void seam(File out, Map<String, String> set) throws Exception {
        LabState.Head h = set.containsKey("state") ? LabState.head(new File(set.get("state"))) : null; String sc = h != null ? h.scene() : set.getOrDefault("scene", "turf"); boolean strike = h != null || set.containsKey("weapon"); MatterLab lab = new MatterLab(strike ? world(sc) : new LabWorld(-64, -64, 128, 128, -8, 24), h != null ? h.slots() : (int) f(set, "slots", 384), out);
        lab.width = (int) f(set, "width", 480); lab.height = lab.width * 9 / 16; MatterEngine e = lab.engine; e.picture.sparse = 1; e.picture.keep = 1; int rays = (int) f(set, "rays", 8);
        float step = f(set, "step", .05f); if (h != null) LabState.load(e, new File(set.get("state"))); double from = h != null ? e.time() + step : f(set, "from", 3), all = from + f(set, "seconds", 1);
        MatterSource source = LabExamples.oil(all + 1, 7); LabStrikes strikes = strike ? new LabStrikes(set, lab.world, sc.equals("house")) : null; if (strike) strikes.begin(e); if (h == null) e.picture.rest(e.time());
        e.law.windX = 3; e.law.windZ = 1; float[] c = strike ? camera(sc, set.getOrDefault("view", "mid"), 0) : new float[]{0, 1.6f, -25, 1.5f, 5, 0, 40}; e.eye(c[0], c[1], c[2]);
        String[] names = {"all", "no detail"}; double[][] sum = new double[2][5]; int n = 0; float[][] was = new float[2][], near = new float[2][], bricks = new float[2][];
        while (e.end() < all) {
            List<Release> now = strike ? strikes.now(e, e.end(), step) : new ArrayList<>();
            if (!strike) for (Emitter m : source.emitters()) { Release r = Release.of(m, 0, 0, 0, e.end(), e.end() + step); if (r != null) now.add(r); }
            boolean look = e.end() >= from; if (look) for (int v = 0; v < 2; v++) { near[v] = seen(lab, c, v, -1 / 60f, rays); was[v] = seen(lab, c, v, 0, rays); }
            if (look && set.containsKey("even")) even(lab, c, step, rays, e.time());
            e.begin(step, now); e.work(1); if (look) for (int v = 0; v < 2; v++) bricks[v] = seen(lab, c, v, 0, rays);
            e.picture.shine(lab.light.to()[0], lab.light.to()[1], lab.light.to()[2], List.of()); if (!look) continue;
            for (int v = 0; v < 2; v++) {
                float[] is = seen(lab, c, v, -step, rays); double jump = 0, move = 0, whole = 0, table = 0; int k = 0;
                for (int i = 0; i < is.length; i++) { double a = Math.abs(is[i] - was[v][i]); jump += a; whole += is[i] - was[v][i]; move += Math.abs(was[v][i] - near[v][i]); table += Math.abs(bricks[v][i] - was[v][i]); if (a > 8) k++; }
                sum[v][0] += jump / is.length; sum[v][1] += move / is.length; sum[v][2] += whole / is.length; sum[v][3] += 100. * k / is.length; sum[v][4] += table / is.length;
                if (v == 0 && set.containsKey("save")) { save(lab, was[v], new File(out, String.format("s%03da.png", n))); save(lab, is, new File(out, String.format("s%03db.png", n))); }
                System.out.printf(Locale.ROOT, "%.2f %-10s leap %.3f (bricks %.3f), all one way %.3f, move %.3f, over 8: %.2f %%, %d bricks%n", e.time(), names[v], jump / is.length, table / is.length, whole / is.length, move / is.length, 100. * k / is.length, e.bricksInUse());
            }
            n++;
        }
        for (int v = 0; v < 2; v++) System.out.printf(Locale.ROOT, "MEAN %-10s leap %.3f (bricks %.3f), all one way %.3f, move %.3f, over 8: %.2f %%%n", names[v], sum[v][0] / n, sum[v][4] / n, sum[v][2] / n, sum[v][1] / n, sum[v][3] / n);
    }

    /** The way of the picture through a pair in 60ths of a second, without a past: how much each part of it changes, and how sharp it is there. */
    private static void even(MatterLab lab, float[] c, float step, int rays, float at) {
        int n = Math.round(step * 60); float[] last = null, front = null; StringBuilder s = new StringBuilder();
        for (int k = 0; k <= n; k++) {
            float[] g = seen(lab, c, 0, -step + k / 60f, rays); double d = 0, sharp = 0, fine = 0; int w = lab.width;
            for (int i = 0; i < g.length; i++) { if (last != null) d += Math.abs(g[i] - last[i]); if (i % w < w - 4 && i / w < lab.height - 4) { fine += Math.abs(g[i] - g[i + 1]) + Math.abs(g[i] - g[i + w]); sharp += Math.abs(g[i] - g[i + 4]) + Math.abs(g[i] - g[i + 4 * w]); } }
            s.append(String.format(Locale.ROOT, "  %d/%d: change %.3f, steps over 1 and 4 px %.3f %.3f", k, n, d / g.length, fine / g.length, sharp / g.length)); last = g;
            float[] f = front(lab); if (front != null) { double m = 0; float most = 0; for (int i = 0; i < f.length; i++) { float a = Math.abs(f[i] - front[i]); m += a; most = Math.max(most, a); } s.append(String.format(Locale.ROOT, ", front %.5f at most %.3f", m / f.length, most)); } front = f;
        }
        System.out.printf(Locale.ROOT, "%.2f even%s%n", at, s);
    }

    /** The volume of {@code front.glsl}: light and the share of the scene seen, 0..1. */
    private static float[] front(MatterLab lab) {
        float[] v = new float[lab.screen().frontW() * lab.screen().frontH() * 37 * 4]; org.lwjgl.opengl.GL11C.glBindTexture(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, lab.screen().front());
        org.lwjgl.opengl.GL11C.glGetTexImage(org.lwjgl.opengl.GL12C.GL_TEXTURE_3D, 0, org.lwjgl.opengl.GL11C.GL_RGBA, org.lwjgl.opengl.GL11C.GL_FLOAT, v); return v;
    }

    private static void save(MatterLab lab, float[] g, File to) throws Exception {
        var i = new java.awt.image.BufferedImage(lab.width, lab.height, java.awt.image.BufferedImage.TYPE_BYTE_GRAY); for (int k = 0; k < g.length; k++) i.getRaster().setSample(k % lab.width, k / lab.width, 0, Math.round(g[k])); javax.imageio.ImageIO.write(i, "png", to);
    }

    private static float[] seen(MatterLab lab, float[] c, int v, float since, int rays) {
        MatterPicture p = lab.engine.picture; p.detail = 1 - v; p.since(since); float[] g = new float[lab.width * lab.height]; lab.relight = false;
        for (int k = 0; k < rays; k++) { lab.screen().forget(); var i = lab.frame(c, c, 1 + k, 0, true); for (int y = 0; y < lab.height; y++) for (int x = 0; x < lab.width; x++) g[x + y * lab.width] += (i.getRGB(x, y) >> 8 & 255) / (float) rays; }
        p.detail = 1; return g;
    }

    /** Mean difference of two pictures, levels of 255. */
    static double apart(java.awt.image.BufferedImage a, java.awt.image.BufferedImage b) {
        long s = 0; for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) s += Math.abs((a.getRGB(x, y) >> 8 & 255) - (b.getRGB(x, y) >> 8 & 255));
        return (double) s / a.getWidth() / a.getHeight();
    }

    /**
     * Numbers of saved states: texture reads (with {@code count=1}), how well the volume of {@code front.glsl} agrees with rays that end at a
     * depth, and the optical depth of the picture with and without the detail (the detail may not add or lose matter).
     */
    static void check(Map<String, String> set) throws Exception {
        MatterLab lab = null;
        for (String st : set.get("state").split(",")) {
            LabState.Head h = LabState.head(new File(st)); if (lab == null) lab = new MatterLab(world(h.scene()), h.slots(), new File(".")); LabState.load(lab.engine, new File(st));
            MatterPicture p = lab.engine.picture; lab.width = (int) f(set, "width", 640); lab.height = lab.width * 9 / 16; p.keep = 8; int w = lab.width, ht = lab.height;
            for (String v : set.getOrDefault("view", "mid,near").split(",")) {
                float[] c = camera(h.scene(), v, 0); String line = new File(st).getName() + " " + v;
                if (set.containsKey("count")) for (int half = 0; half < 2; half++) {        // where the earlier solution's time is, and in the middle of the two
                    if (v.equals(set.getOrDefault("view", "mid,near").split(",")[0]) && half == 0) { LabBench.Clock k = new LabBench.Clock(lab, dt -> List.of()); k.unseen(.05f); k.unseen(.05f); }
                    p.at(p.to() - (2 - half) * .025); int[] n = p.counted(); lab.flat = 0; lab.screen().forget(); lab.frame(c, null, 0, 0, false); n = p.counted();
                    System.out.printf("%s, %s: bricks %d, light %.0f reads a node (%.1f a cell), march %.1f a pixel of %d, %.0f in matter (%.0f %% of pixels), samples %.1f (taken back %.1f, bare %.1f, in clear air %.1f), eighths %.1f, tiles rays pass %.2f, are drawn %.2f, covered over a hundredth %.3f%n", line, half == 0 ? "one" : "between two", lab.engine.bricksInUse(), n[1] / (double) n[0], n[1] / (double) n[0] * 1000 / 4096, n[3] / (double) n[2], n[2], n[5] / (double) Math.max(n[4], 1), 100. * n[4] / n[2], n[6] / (double) n[2], n[8] / (double) n[2], n[9] / (double) n[2], n[10] / (double) n[2], n[7] / (double) n[2], tiled(lab.screen(), 1), tiled(lab.screen(), 8), covered(lab, w, ht)); deep(line, n);
                }
                if (set.containsKey("count")) continue;
                float[][] t = new float[2][];
                for (int k = 0; k < 2; k++) { p.detail = 1 - k; lab.flat = 1000; lab.screen().forget(); for (int n = 0; n < 8; n++) lab.frame(c, n == 0 ? null : c, n, 0, false); t[k] = pixels(lab.screen().picture, w, ht); }
                double a = 0, b = 0; for (int i = 3; i < t[0].length; i += 4) { a += 1 - t[0][i]; b += 1 - t[1][i]; }
                System.out.printf("%s: covered with detail %.4f, without %.4f%n", line, a * 4 / t[0].length, b * 4 / t[0].length); p.detail = 0;
                float at = (float) Math.sqrt(Math.pow(c[0], 2) + Math.pow(c[1], 2) + Math.pow(c[2], 2));
                for (float d : new float[]{.9f * at, at, 1.1f * at}) {
                    lab.flat = d; lab.screen().forget(); for (int n = 0; n < 8; n++) lab.frame(c, n == 0 ? null : c, n, 0, false);
                    float[] x = pixels(lab.screen().picture, w, ht); double e = 0, big = 0; int fw = lab.screen().frontW(), fh = lab.screen().frontH(), all = 0;
                    float[] vol = front(lab);
                    double z = Math.log(d + 1) / Math.log(2) * 31 / 12; int z0 = (int) z; double zf = z - z0;
                    for (int y = 0; y < fh; y++) for (int i = 0; i < fw; i++) { int px = (int) ((i + .5) * w / fw), py = (int) ((y + .5) * ht / fh); double q = vol[(z0 * fw * fh + y * fw + i) * 4 + 3] * (1 - zf) + vol[((z0 + 1) * fw * fh + y * fw + i) * 4 + 3] * zf, g = Math.abs(q - x[(py * w + px) * 4 + 3]); e += g; big = Math.max(big, g); all++; }
                    System.out.printf("  front at %.0f m: transmittance off by %.3f, at most %.2f%n", d, e / all, big);
                }
                lab.flat = 0;
            }
        }
    }

    /** How deep in the matter a view's reads are made, by the share of the scene still seen there: what sharing light among rays could save at most. */
    static void deep(String line, int[] n) {
        String[] to = {"1", ".7", ".5", ".35", ".2", ".1"}; double all = n[3] & 0xffffffffL; StringBuilder b = new StringBuilder("DEEP " + line);
        for (int k = 0; k < 6; k++) b.append(String.format(Locale.ROOT, " | under %s: reads %.1f %%, of light %.1f %%, samples %d, lit %d", to[k], 100 * n[12 + k] / all, 100 * n[18 + k] / all, n[24 + k], n[30 + k]));
        System.out.println(b + String.format(Locale.ROOT, " | a ray %.1f reads, in matter %.1f", all / n[2], (n[5] & 0xffffffffL) / (double) Math.max(n[4], 1)));
    }

    /** Share of the tiles of a view with that bit of {@code tile.glsl}. */
    private static float tiled(MatterPicture.Screen s, int bit) {
        int[] t = new int[s.tiled[0]]; org.lwjgl.opengl.GL15C.glBindBuffer(org.lwjgl.opengl.GL43C.GL_SHADER_STORAGE_BUFFER, s.tiles); org.lwjgl.opengl.GL15C.glGetBufferSubData(org.lwjgl.opengl.GL43C.GL_SHADER_STORAGE_BUFFER, 0, t);
        return (float) java.util.Arrays.stream(t).filter(x -> (x & bit) != 0).count() / t.length;
    }

    private static double covered(MatterLab lab, int w, int h) { float[] x = pixels(lab.screen().picture, w, h); int n = 0; for (int i = 3; i < x.length; i += 4) if (x[i] < .99) n++; return n * 4. / x.length; }
    private static float[] pixels(int t, int w, int h) { float[] p = new float[w * h * 4]; org.lwjgl.opengl.GL11C.glBindTexture(org.lwjgl.opengl.GL11C.GL_TEXTURE_2D, t); org.lwjgl.opengl.GL11C.glGetTexImage(org.lwjgl.opengl.GL11C.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11C.GL_RGBA, org.lwjgl.opengl.GL11C.GL_FLOAT, p); return p; }
}
