package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertTrue;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.SmokeBounds;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.client.fx.smoke.SmokePreparation;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Smoke squares frame to frame while time runs (60 frames/s): every square is matched with the same puff of the previous
 * frame by its identity ({@link SmokePuffs#probeKey}), and its step in pixels, size, frame and opacity is compared with
 * what a still camera over a continuously moving cloud allows. A square without a predecessor (or one that vanished) is
 * a pop. Real cloud models ({@link SmokeRaidTest.Strike}), the production preparation ({@link SmokePreparation}: snapshot
 * refreshes) and the production plan (merges, budget, clusters). Dev probe: {@code INCOMING_JITTER=1}.
 */
class SmokeJitterTest {
    /** Probe settings: environment, or {@code build/jitter.properties} (the Gradle daemon keeps its own environment). */
    static String env(String key) {
        String v = System.getenv(key);
        if (v != null) return v;
        java.io.File f = new java.io.File("build/jitter.properties");
        if (!f.isFile()) return null;
        java.util.Properties p = new java.util.Properties();
        try (var in = new java.io.FileInputStream(f)) { p.load(in); } catch (java.io.IOException e) { return null; }
        return p.getProperty(key);
    }

    static final double FPS = 60;
    /** Preparation clock of prepared runs: each emit costs {@link #EMIT_NANOS} (est. game cost of a cloud's model). */
    static final long[] CLOCK = {0};
    static final long EMIT_NANOS = 40_000;
    static final String TRACE = env("INCOMING_JITTER_TRACE");
    static final boolean DUMP = env("INCOMING_JITTER_DUMP") != null;
    static final int FRAMES = 360;
    /** 1080p frame: pixels per unit of tangent. */
    static final double PX = 1 / SmokeFillTest.PIXEL;

    /** One square of a frame: centre on screen, px; half-size, px; frame; mirror; opacity; flat angle; flat. */
    record Quad(double u, double v, double half, double frame, boolean mirror, double alpha, double angle, boolean flat, long seed, int id, int child) {}

    static final class Frames implements SmokePuffs.Out {
        final FarView view;
        final Map<Long, Quad> quads = new HashMap<>();
        int duplicates;

        Frames(FarView view) { this.view = view; }

        private void add(double dx, double dy, double dz, double halfA, double halfB, FxAtlas.Sprite sprite, float mix, float a, double angle,
                         boolean flat) {
            if (a < 0.002f) return;
            Vector3f f = view.forward(), l = view.left(), up = view.up();
            double depth = dx * f.x + dy * f.y + dz * f.z;
            if (depth <= 0.3) return;
            double u = (dx * l.x + dy * l.y + dz * l.z) / depth * PX, v = (dx * up.x + dy * up.y + dz * up.z) / depth * PX;
            double half = Math.max(halfA, halfB) / depth * PX;
            int frame = frameOf(sprite);
            Quad q = new Quad(u, v, half, frame + mix, sprite.u0() > sprite.u1(), Math.min(1, a), angle, flat, SmokePuffs.probeSeed, SmokePuffs.probeId,
                    SmokePuffs.probeChild);
            long key = SmokePuffs.probeKey * 2 + (flat ? 1 : 0);
            if (quads.put(key, q) != null) duplicates++;
            if (TRACE != null && SmokePuffs.probeId == Integer.parseInt(TRACE)) System.out.printf(Locale.ROOT, "JTRACE id %d child %d u %.1f v %.1f half %.1f frame %.2f alpha %.4f flat %b%n",
                    SmokePuffs.probeId, SmokePuffs.probeChild, u, v, half, frame + mix, a, flat);
        }

        @Override
        public void puff6(double dx, double dy, double dz, double halfA, double halfB, FxAtlas.Sprite sprite, float mix, float shade, float r,
                          float g, float b, float a) {
            add(dx, dy, dz, halfA, halfB, sprite, mix, a, 0, false);
        }

        @Override
        public void puff6Flat(double dx, double dy, double dz, double halfA, double halfB, double soft, double angle, FxAtlas.Sprite sprite,
                              float mix, float shade, float r, float g, float b, float a) {
            add(dx, dy, dz, halfA, halfB, sprite, mix, a, angle, true);
        }

        @Override
        public void veil(SmokePuffs.Veil veil, int light) {}

        @Override
        public boolean ribbon(double ax, double ay, double az, double halfA, float alphaA, int lightA, double bx, double by, double bz,
                              double halfB, float alphaB, int lightB, float r, float g, float b, float[] joint) {
            return true;
        }
    }

    private static final Map<FxAtlas.Sprite, Integer> FRAMES_OF = new HashMap<>();

    /** Frame of any baked look (smoke, curtain, crush, airburst, spray). */
    static int frameOf(FxAtlas.Sprite sprite) {
        if (FRAMES_OF.isEmpty()) for (int f = 0; f < FxAtlas.PUFF6_FRAMES; f++) for (boolean m : new boolean[]{false, true}) {
            for (SmokeGrid.Look l : SmokeGrid.Look.values()) FRAMES_OF.put(FxAtlas.club(l, f, m), f);
            FRAMES_OF.put(FxAtlas.spray6(f, m), f);
        }
        return FRAMES_OF.getOrDefault(sprite, -1);
    }

    /** {@link SmokeRaidTest.Strike} with the game's bounds (preparation selects and refreshes by them) and settling. */
    static final class Live implements SmokeGrid.Source {
        final SmokeRaidTest.Strike s;
        int emits;

        Live(SmokeRaidTest.Strike s) { this.s = s; }

        String signature = "";

        @Override public boolean emit(double seconds, SmokeGrid.Sink out) {
            emits++;
            CLOCK[0] += EMIT_NANOS;
            if (!DUMP) return s.emit(seconds, out);
            StringBuilder sig = new StringBuilder();
            SmokeGrid.Look[] look = {SmokeGrid.Look.SMOKE};
            int[] n = {0, 0};
            Runnable cut = () -> { if (n[0] + n[1] > 0) sig.append(look[0]).append(':').append(n[0]).append('b').append(n[1]).append("t "); n[0] = n[1] = 0; };
            SmokeGrid.Sink counting = new SmokeGrid.Sink() {
                @Override public void slot(int id) { out.slot(id); }
                @Override public void look(SmokeGrid.Look l, double frame) { if (l != look[0]) { cut.run(); look[0] = l; } out.look(l, frame); }
                @Override public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                              double water, float dr, float dg, float db, double kelvin, double rise) {
                    n[0]++; out.segment(x, y, z, ax, ay, az, sh, sv, soot, dust, water, dr, dg, db, kelvin, rise);
                }
                @Override public void tube(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                                           double shb, double svb, double sootB, double dustB, float dr, float dg, float db, double kelvin, double rise, double sigma0) {
                    n[1]++; out.tube(ax, ay, az, sha, sva, sootA, dustA, bx, by, bz, shb, svb, sootB, dustB, dr, dg, db, kelvin, rise, sigma0);
                }
            };
            boolean alive = s.emit(seconds, counting);
            cut.run();
            String now = sig.toString();
            if (!now.equals(signature)) System.out.printf(Locale.ROOT, "JSIG seed %d age %.3f %s%n", s.seed, seconds - s.born, now);
            signature = now;
            return alive;
        }
        @Override public double puffGrowth(double seconds) { return s.puffGrowth(seconds); }
        @Override public long seed() { return s.seed; }
        @Override public boolean drawsGlow() { return true; }
        @Override public double settled(double seconds) { return SmokePuffs.settled(seconds - s.born, s.model.topSeconds); }
        @Override public double age(double seconds) { return seconds - s.born; }
        @Override public boolean budgeted() { return true; }
        @Override public void maintain(double seconds) { s.model.maintain(seconds - s.born); }

        @Override
        public boolean bounds(double seconds, SmokeBounds out) {
            double t = seconds - s.born;
            s.model.bounds(t, -64, 320, out);
            s.model.condensationBounds(t, out);
            if (s.curtain != null) s.curtain.bounds(t, out);
            out.move(s.x, 0, s.z);
            return true;
        }
    }

    enum Camera { STILL, SLOW, INSIDE, CLOSE }

    /** Per-run counts: matched pairs, and those that jumped by each measure; pops; per-frame jump counts. */
    static final class Stats {
        long pairs, triples, stutter, moved, resized, reframed, flipped, faded, turned, popsIn, popsOut, popsChild, popsIdentity;
        double popAlpha, maxMove, maxPopAlpha, moveSum, pxSum, pxMax, veils, items, held, blobs, levels, fill, lost;
        final List<Integer> perFrame = new ArrayList<>();
        final List<Double> moveShare = new ArrayList<>();
        int frames;

        String describe() {
            double f = Math.max(1, frames);
            return String.format(Locale.ROOT,
                    "squares/frame %.0f; jumps per frame: place jerk>0.1 half %.2f (max %.2f half), size jerk>5%% %.2f, frame jerk>0.3 %.2f, mirror flips %.2f, "
                            + "opacity jerk>0.03 %.2f, flat turns %.2f; pops in %.2f out %.2f /frame (opacity sum %.2f/frame, max %.2f); jumpy frames %d of %d",
                    pairs / f, moved / f, maxMove, resized / f, reframed / f, flipped / f, faded / f, turned / f, popsIn / f, popsOut / f,
                    popAlpha / f, maxPopAlpha, perFrame.stream().filter(n -> n > 0).count(), frames)
                    + String.format(Locale.ROOT, "; px jerk mean %.3f, >1 px %.2f/frame (max %.1f px)", pxSum / Math.max(1, triples), stutter / f, pxMax)
                    + String.format(Locale.ROOT, "; pops by cluster count %.2f, by puff identity %.2f /frame; puffs %.0f, after thin %.0f, merge level %.2f, fill %.1f screens, cap faded %.1f%% of what puffs show, veil Gaussians %.0f, kept items %.0f",
                    popsChild / f, popsIdentity / f, held / f, blobs / f, levels / f, fill / f, 100 * lost / f, veils / f, items / f);
        }
    }

    static List<SmokeGrid.Source> strikes(int count, double now) {
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, 3, 1, 0.15, (int) Stability.D, 0.5);
        List<SmokeGrid.Source> out = new ArrayList<>();
        double golden = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < count; i++) {
            double r = count == 1 ? 0 : 120 * Math.sqrt((i + 0.5) / count), a = i * golden;
            // a salvo: the last strike 3 s before the run, then every 1.5 s back
            double born = count == 1 ? now - 0.5 : now - 3 - 1.5 * (count - 1 - i);
            out.add(new Live(new SmokeRaidTest.Strike(air, i % 3 == 2 ? GroundMaterial.STONE : GroundMaterial.DIRT, r * Math.cos(a),
                    r * Math.sin(a), born, 1000L + i)));
        }
        return out;
    }

    static FarView view(Camera camera, int frame) {
        double t = frame / FPS;
        Vec3 eye = new Vec3(-260, 25, 0);
        Vector3f fwd = new Vector3f(1, -0.02f, 0);
        if (camera == Camera.CLOSE) return SmokeFillTest.view(new Vec3(-75, 12, 10), new Vector3f(75, 2, -10));
        if (camera == Camera.INSIDE) return SmokeFillTest.view(new Vec3(0, 4, 0), new Vector3f(1, 0.08f, 0.3f));
        if (camera == Camera.SLOW) {
            // walking 1.4 m/s sideways and turning 2°/s
            eye = eye.add(0, 0, 1.4 * t);
            double yaw = Math.toRadians(2 * t);
            fwd = new Vector3f((float) Math.cos(yaw), -0.02f, (float) Math.sin(yaw));
        }
        return SmokeFillTest.view(eye, fwd);
    }

    /**
     * One run: frames at 60/s from {@code now}; {@code prepared} — through {@link SmokePreparation} as the game (snapshot
     * refreshes), otherwise every source emits every frame.
     */
    static Stats run(int count, Camera camera, boolean prepared, double budget) {
        return run(count, camera, prepared, budget, FRAMES);
    }

    static Stats run(int count, Camera camera, boolean prepared, double budget, int frames) {
        double now = 100;
        List<SmokeGrid.Source> sources = strikes(count, now);
        SmokePreparation prep = new SmokePreparation();
        double was = SmokePuffs.budget;
        SmokePuffs.budget = budget;
        SmokePuffs.resetBudget();
        FarFlightView.reset();
        Stats st = new Stats();
        Map<Long, Quad> previous = null, before = null;
        try {
            for (int k = -30; k < frames; k++) {
                double seconds = now + k / FPS;
                FarView view = view(camera, Math.max(k, 0));
                Frames out = new Frames(view);
                FarFlightView.budget();
                if (prepared) {
                    Vec3 e = view.camera();
                    // the game's preparation cost (est. 40 µs a cloud, 2 ms frame budget: the 16-refresh count binds, as on a fast
                    // machine), not this test machine's
                    ua.zentix.incoming.client.fx.smoke.PreparationAccess.draw(prep, new ArrayList<>(sources), seconds, e.x, e.y, e.z, b -> true,
                            (s, at) -> SmokePuffs.sink(view, out, s, at), () -> CLOCK[0]);
                } else for (SmokeGrid.Source s : sources) s.emit(seconds, SmokePuffs.sink(view, out, s, seconds));
                SmokePuffs.flush();
                if (k >= 0) { st.held += SmokePuffs.probeHeld; st.blobs += SmokePuffs.lastBlobs(); st.levels += SmokePuffs.lastLevel(); st.fill += SmokePuffs.lastFill(); st.veils += SmokePuffs.lastVeils(); st.items += SmokePuffs.lastItems(); st.lost += SmokePuffs.probeHeld > SmokePuffs.probeBlobs ? SmokePuffs.probeLost : 0; }
                if (k >= 0 && previous != null) compare(before, previous, out.quads, st);
                before = previous;
                previous = out.quads;
            }
        } finally {
            SmokePuffs.budget = was;
            SmokePuffs.resetBudget();
            FarFlightView.reset();
        }
        return st;
    }

    /**
     * Frames a0, a, b in a row. A step is continuous motion when it continues the previous one: the second difference of
     * place, size, frame and opacity is what a jump adds (a fast young curtain moves far each frame, but evenly).
     */
    static void compare(Map<Long, Quad> a0, Map<Long, Quad> a, Map<Long, Quad> b, Stats st) {
        int jumps = 0;
        st.frames++;
        Set<Long> idsA = new java.util.HashSet<>(), idsB = new java.util.HashSet<>();
        for (Quad q : a.values()) idsA.add(q.seed * 1_000_003L + q.id);
        for (Quad q : b.values()) idsB.add(q.seed * 1_000_003L + q.id);
        for (var e : b.entrySet()) {
            Quad q = e.getValue(), p = a.get(e.getKey());
            if (p == null) {
                if (q.alpha > 0.02 && q.half > 1) {
                    st.popsIn++; st.popAlpha += q.alpha; st.maxPopAlpha = Math.max(st.maxPopAlpha, q.alpha); jumps++;
                    if (idsA.contains(q.seed * 1_000_003L + q.id)) st.popsChild++; else st.popsIdentity++;
                    if (DUMP) System.out.printf(Locale.ROOT, "JDUMP f%d seed %d id %d child %d IN alpha %.3f half %.1f%n", st.frames, q.seed, q.id, q.child, q.alpha, q.half);
                }
                continue;
            }
            st.pairs++;
            Quad o = a0 == null ? null : a0.get(e.getKey());
            if (o == null) continue;
            st.triples++;
            double half = Math.max(1, (o.half + p.half + q.half) / 3);
            double move = Math.hypot(q.u - 2 * p.u + o.u, q.v - 2 * p.v + o.v) / half;
            double size = Math.abs(q.half / p.half - p.half / o.half);
            double frame = Math.abs(q.frame - 2 * p.frame + o.frame);
            double alpha = Math.abs(q.alpha - 2 * p.alpha + o.alpha);
            st.maxMove = Math.max(st.maxMove, move);
            st.moveSum += move;
            double px = Math.hypot(q.u - 2 * p.u + o.u, q.v - 2 * p.v + o.v), grow = Math.abs(q.half - 2 * p.half + o.half);
            st.pxSum += px;
            if (px > 1 || grow > 1) st.stutter++;
            st.pxMax = Math.max(st.pxMax, Math.max(px, grow));
            boolean j = false;
            if (move > 0.1) { st.moved++; j = true; }
            if (size > 0.05) { st.resized++; j = true; }
            if (frame > 0.3) { st.reframed++; j = true; }
            if (q.mirror != p.mirror) { st.flipped++; j = true; }
            if (alpha > 0.03) { st.faded++; j = true; }
            if (q.flat && Math.abs(q.angle - p.angle) > 0.05) { st.turned++; j = true; }
            if (j) jumps++;
            if (j && DUMP) System.out.printf(Locale.ROOT, "JDUMP f%d seed %d id %d child %d jerk %.2f size %.3f frame %.2f>%.2f>%.2f alpha %.3f>%.3f>%.3f half %.1f%n",
                    st.frames, q.seed, q.id, q.child, move, size, o.frame, p.frame, q.frame, o.alpha, p.alpha, q.alpha, q.half);
        }
        for (var e : a.entrySet()) if (!b.containsKey(e.getKey()) && e.getValue().alpha > 0.02 && e.getValue().half > 1) {
            st.popsOut++;
            Quad q = e.getValue();
            if (idsB.contains(q.seed * 1_000_003L + q.id)) st.popsChild++; else st.popsIdentity++;
            if (DUMP) System.out.printf(Locale.ROOT, "JDUMP f%d seed %d id %d child %d OUT alpha %.3f half %.1f%n", st.frames, q.seed, q.id, q.child, q.alpha, q.half);
            st.popAlpha += q.alpha;
            st.maxPopAlpha = Math.max(st.maxPopAlpha, q.alpha);
            jumps++;
        }
        st.perFrame.add(jumps);
    }

    @Test
    void squaresMoveContinuously() {
        Assumptions.assumeTrue(env("INCOMING_JITTER") != null);
        String only = env("INCOMING_JITTER_ONLY");
        for (int count : env("INCOMING_JITTER_N") != null ? new int[]{Integer.parseInt(env("INCOMING_JITTER_N"))} : new int[]{1, 16, 100}) for (Camera c : env("INCOMING_JITTER_CAM") != null ? new Camera[]{Camera.valueOf(env("INCOMING_JITTER_CAM"))} : Camera.values()) for (String mode : new String[]{"order", "order-prepared", "base", "prepared", "nomerge", "nobudget", "neither", "nothin", "nothin-prepared", "grid", "grid-prepared", "held-prepared", "nolevels"}) {
            if (only != null && !mode.matches(only)) continue;
            double reach = SmokePuffs.probeMergeReach;
            if (mode.equals("nomerge") || mode.equals("neither")) SmokePuffs.probeMergeReach = 0;
            SmokePuffs.probeSlots = !mode.startsWith("order");
            SmokePuffs.probeFractionalRow = !mode.startsWith("order");
            if (mode.startsWith("nothin")) SmokePuffs.probeBlobs = Integer.MAX_VALUE;
            if (mode.equals("nolevels")) SmokePuffs.probeLevels = 0;
            SmokePuffs.probeSoftThin = !mode.startsWith("grid") && !mode.startsWith("order");
            ua.zentix.incoming.client.fx.smoke.PreparationAccess.extrapolate(!mode.startsWith("held") && !mode.startsWith("order") && !mode.startsWith("grid"));
            Stats st;
            try {
                st = run(count, c, mode.endsWith("prepared"), mode.equals("nobudget") || mode.equals("neither") ? Double.POSITIVE_INFINITY : SmokePuffs.FILL_BUDGET);
            } finally {
                SmokePuffs.probeMergeReach = reach;
                SmokePuffs.probeSlots = true;
                SmokePuffs.probeBlobs = SmokePuffs.BLOBS;
                SmokePuffs.probeSoftThin = true;
                SmokePuffs.probeLevels = SmokePuffs.LEVELS;
                ua.zentix.incoming.client.fx.smoke.PreparationAccess.extrapolate(true);
            }
            System.out.println("JITTER " + count + " strikes " + c + " " + mode + ": " + st.describe());
            StringBuilder b = new StringBuilder("JITTER   per frame:");
            for (int i = 0; i < Math.min(120, st.perFrame.size()); i++) b.append(' ').append(st.perFrame.get(i));
            System.out.println(b);
        }
    }

    /** The stand raid's regional transmittance against its matter ({@link SmokeRaidTest}) with and without cross-source merge levels. */
    @Test
    void mergeLevelsAgainstMatter() throws java.io.IOException {
        Assumptions.assumeTrue(env("INCOMING_JITTER") != null && env("INCOMING_JITTER_LEVELS") != null);
        double now = 1000;
        List<SmokeGrid.Source> raid = SmokeRaidTest.raid(now);
        double[][] prof = PlumeContinuityTest.profiles();
        try {
            for (int c = 0; c < 3; c++) {
                FarView v = SmokeRaidTest.view(c);
                double[] real = SmokeRaidTest.truth(raid, now, v);
                SmokeFillTest.Screen free = SmokeRaidTest.frame(raid, now, v, Double.POSITIVE_INFINITY);
                double worstFree = SmokeFillTest.worstBlock(free, real, prof);
                for (int levels : new int[]{SmokePuffs.LEVELS, 0}) {
                    SmokePuffs.probeLevels = levels;
                    SmokeFillTest.Screen b = SmokeRaidTest.frame(raid, now, v, SmokePuffs.FILL_BUDGET);
                    System.out.printf(Locale.ROOT, "JLEVELS %s levels %d: worst part against matter %.3f (full frame %.3f), level %d, veil %d, fill %.1f, floor %.1f, items %d%n",
                            SmokeRaidTest.NAMES[c], levels, SmokeFillTest.worstBlock(b, real, prof), worstFree, SmokePuffs.lastLevel(), SmokePuffs.lastVeils(),
                            b.fill(), SmokePuffs.lastFloor(), SmokePuffs.lastItems());
                }
            }
        } finally {
            SmokePuffs.probeLevels = SmokePuffs.LEVELS;
            SmokePuffs.resetBudget();
            FarFlightView.reset();
        }
    }

    /** Every fix of this probe on or off (off: as main draws). */
    static void fixes(boolean on) {
        SmokePuffs.probeSlots = on;
        SmokePuffs.probeFractionalRow = on;
        SmokePuffs.probeSoftThin = on;
        ua.zentix.incoming.client.fx.smoke.PreparationAccess.extrapolate(on);
    }

    /**
     * Frame sequences for the eye: the planned squares ray-traced with their baked alpha ({@code SmokeFillTest.Screen}), smoke
     * grey over a sky colour, main (left) beside the fixes (right), through the game's preparation. PNGs into
     * {@code INCOMING_JITTER_FRAMES}/scene/.
     */
    @Test
    void frames() throws java.io.IOException {
        String dir = env("INCOMING_JITTER_FRAMES");
        Assumptions.assumeTrue(env("INCOMING_JITTER") != null && dir != null);
        int w = Integer.parseInt(java.util.Objects.requireNonNullElse(env("INCOMING_JITTER_W"), "320")), h = w * 9 / 16;

        record Scene(String name, int count, Vec3 eye, Vec3 aim, double start) {}
        List<Scene> scenes = List.of(new Scene("single", 1, new Vec3(-75, 12, 10), new Vec3(0, 14, 0), 0.6),
                new Scene("raid", 100, new Vec3(-260, 25, 0), new Vec3(0, 20, 0), 0));
        String only = env("INCOMING_JITTER_SCENE");
        try {
            for (Scene sc : scenes) {
                if (only != null && !sc.name.equals(only)) continue;
                int frames = sc.count == 1 ? 180 : 60;
                java.io.File out = new java.io.File(dir, sc.name);
                out.mkdirs();
                double now = 100;
                Vector3f fwd = new Vector3f((float) (sc.aim.x - sc.eye.x), (float) (sc.aim.y - sc.eye.y), (float) (sc.aim.z - sc.eye.z));
                FarView view = SmokeFillTest.view(sc.eye, fwd);
                java.awt.image.BufferedImage[][] img = new java.awt.image.BufferedImage[2][frames];
                for (int variant = 0; variant < 2; variant++) {
                    fixes(variant == 1);
                    List<SmokeGrid.Source> sources = strikes(sc.count, now);
                    if (sc.count == 1) sources = strikes(1, now - sc.start + 0.5);
                    SmokePreparation prep = new SmokePreparation();
                    SmokePuffs.resetBudget();
                    FarFlightView.reset();
                    for (int k = -30; k < frames; k++) {
                        double seconds = now + k / FPS;
                        SmokeFillTest.Screen screen = new SmokeFillTest.Screen(view);
                        FarFlightView.budget();
                        Vec3 e = view.camera();
                        ua.zentix.incoming.client.fx.smoke.PreparationAccess.draw(prep, new ArrayList<>(sources), seconds, e.x, e.y, e.z, b -> true,
                                (s, at) -> SmokePuffs.sink(view, screen, s, at), () -> CLOCK[0]);
                        SmokePuffs.flush();
                        if (k < 0) continue;
                        java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
                        Vector3f f = view.forward(), l = view.left(), up = view.up();
                        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                            double u = -SmokeFillTest.W + (x + 0.5) * 2 * SmokeFillTest.W / w, v = SmokeFillTest.H - (y + 0.5) * 2 * SmokeFillTest.H / h;
                            double t = screen.texturedTransmittanceRay(f.x + u * l.x + v * up.x, f.y + u * l.y + v * up.y, f.z + u * l.z + v * up.z);
                            int r = (int) (255 * (0.60 * t + 0.42 * (1 - t))), g = (int) (255 * (0.72 * t + 0.39 * (1 - t))), b = (int) (255 * (0.88 * t + 0.35 * (1 - t)));
                            im.setRGB(x, y, r << 16 | g << 8 | b);
                        }
                        img[variant][k] = im;
                    }
                }
                for (int k = 0; k < frames; k++) {
                    java.awt.image.BufferedImage both = new java.awt.image.BufferedImage(2 * w + 4, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
                    java.awt.Graphics2D g = both.createGraphics();
                    g.setColor(java.awt.Color.WHITE);
                    g.fillRect(0, 0, both.getWidth(), h);
                    g.drawImage(img[0][k], 0, 0, null);
                    g.drawImage(img[1][k], w + 4, 0, null);
                    g.setColor(java.awt.Color.BLACK);
                    g.drawString("main", 4, 12);
                    g.drawString("fixed", w + 8, 12);
                    g.drawString(String.format(Locale.ROOT, "%.3f s", k / FPS), 4, h - 4);
                    g.dispose();
                    javax.imageio.ImageIO.write(both, "png", new java.io.File(out, String.format(Locale.ROOT, "f%03d.png", k)));
                }
            }
        } finally {
            fixes(true);
            SmokePuffs.resetBudget();
            FarFlightView.reset();
        }
    }

    /** One strike's drawn matter by group over its life: Σ opacity × half² (px²) of its squares every half second. */
    @Test
    void dustTimeline() {
        Assumptions.assumeTrue(env("INCOMING_JITTER") != null && env("INCOMING_JITTER_LIFE") != null);
        if (env("INCOMING_JITTER_NOMERGE") != null) SmokePuffs.probeMergeReach = 0;
        double now = 0;
        List<SmokeGrid.Source> one = strikes(1, 0.5);
        FarView view = SmokeFillTest.view(new Vec3(-120, 6, 0), new Vector3f(1, 0.02f, 0));
        SmokePuffs.resetBudget();
        FarFlightView.reset();
        double[] prev = null;
        for (int k = 1; k <= Integer.parseInt(env("INCOMING_JITTER_LIFE")) * 2; k++) {
            double seconds = k * 0.5;
            Frames out = new Frames(view);
            FarFlightView.budget();
            for (SmokeGrid.Source s : one) s.emit(seconds, SmokePuffs.sink(view, out, s, seconds));
            SmokePuffs.flush();
            double[] g = new double[5];
            int[] n = new int[5];
            for (Quad q : out.quads.values()) {
                int slot = q.seed() < 0 ? 8 : q.id() / SmokePuffs.SEGMENT_CLUBS;
                int group = slot < 8 ? 0 : slot < 16 ? 1 : slot < 56 ? 2 : slot < 96 ? 3 : 4;
                g[group] += q.alpha() * q.half() * q.half();
                n[group]++;
            }
            if (env("INCOMING_JITTER_GROUND") != null && (seconds == 0.5 || seconds == 4)) for (Quad q : out.quads.values()) {
                int slot = q.seed() < 0 ? 8 : q.id() / SmokePuffs.SEGMENT_CLUBS;
                if (slot >= 16 && slot < 56) System.out.printf(Locale.ROOT, "JGROUND t %.1f slot %d child %d alpha %.3f half %.1f flat %b%n", seconds, slot, q.child(), q.alpha(), q.half(), q.flat());
            }
            if (k % 4 == 0 || seconds < 6) System.out.printf(Locale.ROOT, "JLIFE t %.1f cap %.0f (%d) stem %.0f (%d) ground %.0f (%d) crushed %.0f (%d) curtain %.0f (%d)%n",
                    seconds, g[0], n[0], g[1], n[1], g[2], n[2], g[3], n[3], g[4], n[4]);
        }
        SmokePuffs.probeMergeReach = SmokePuffs.MERGE;
        SmokePuffs.resetBudget();
        FarFlightView.reset();
    }

    /**
     * Artem's sandbox (29.11): puffs re-placed, re-tilted and re-framed every ~100 ms. Measured causes, each held here with
     * the fixes off as the failing control: emission-order identity (a young Shahed-136 renumbered its puffs ~20 times in
     * 4 s, squares jumping up to 18 half-sizes), the 2000-puff cap's world-cell merge (100 strikes: 11.6 puffs a frame
     * changed identity), the snapshot round (a cloud stood still for ~6 frames and stepped) and the whole-count segment row.
     */
    @Test
    void puffsKeepTheirPlaceFrameToFrame() {
        try {
            fixes(false);
            Stats oneMain = run(1, Camera.STILL, false, SmokePuffs.FILL_BUDGET, 240);
            Stats raidMain = run(100, Camera.STILL, true, SmokePuffs.FILL_BUDGET, 90);
            fixes(true);
            Stats one = run(1, Camera.STILL, false, SmokePuffs.FILL_BUDGET, 240);
            Stats raid = run(100, Camera.STILL, true, SmokePuffs.FILL_BUDGET, 90);
            String got = "one strike, main: " + oneMain.describe() + "\n fixed: " + one.describe() + "\nraid, main: " + raidMain.describe()
                    + "\n fixed: " + raid.describe();
            System.out.println("JITTER " + got);
            // the controls: the measure sees the defect
            assertTrue(oneMain.popsIdentity / (double) oneMain.frames > 2 && oneMain.maxMove > 5, got);
            assertTrue(raidMain.popsIdentity / (double) raidMain.frames > 5 && raidMain.stutter / (double) raidMain.frames > 10, got);
            // fixed: a puff keeps its identity, and steps continue the previous step
            assertTrue(one.popsIdentity / (double) one.frames < 0.6 && one.maxMove < 0.5, got);
            assertTrue(raid.popsIdentity / (double) raid.frames < 0.5 && raid.stutter / (double) raid.frames < 2 && raid.maxMove < 1, got);
        } finally {
            fixes(true);
        }
    }
}
