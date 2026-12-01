package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertTrue;
import ua.zentix.incoming.client.fx.FireSmoke;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.client.fx.smoke.SmokePreparation;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A mature raid over the fill budget, frame to frame (Artem 30.11: in the volcano-town raid clips, after ~30 s the drawn
 * puffs twitched every fraction of a second; the flipbook variant, which never runs over the budget, did not). 150
 * strikes, the last 130 s before the run, each with its crater fuel fire's plume ({@link FireSmoke#lay}), a still camera
 * at the field's edge, 60 frames/s through the game's preparation ({@link SmokePreparation}) and plan: over the budget the
 * frame merges puffs of different sources ({@code Draw.mergeLevel}). A merged puff draws with its look identity
 * ({@link SmokePuffs.Out#identity}: frame, mirror, tint, offsets); one that appears or vanishes between frames is a pop.
 * Merges in cells fixed in the world (84fc24139) re-laid ~4 merged puffs a frame as drifting and growing puffs crossed
 * cell edges and size octaves: 99 frames of 120 had a pop. Dev probe {@code INCOMING_FLICKER=1} ({@code _UNBOUNDED}: no merging):
 * rendered frames ({@code tools/raid_jitter.py}'s numbers on a ray-traced proxy), plan state per frame, plan time.
 */
class MatureRaidJitterTest {
    /** One drawn quad: opacity, shade, sun share, half-size (px). */
    record Quad(double a, double shade, double sun, double half, int child) {}

    /** The frame's quads by identity (a repeated identity numbered on), and a gray proxy frame when rendering. */
    static final class Frame extends SmokeFillTest.Screen {
        final FarView view;
        final boolean render;
        final Map<Long, Quad> quads = new HashMap<>();
        final List<Double> lum = new ArrayList<>();
        private long key;

        Frame(FarView view, boolean render) {
            super(view);
            this.view = view;
            this.render = render;
        }

        private int child;

        @Override public void identity(long key, long seed, int id, int child) { this.key = key; this.child = child; }

        private void add(double dx, double dy, double dz, double halfA, double halfB, float shade, float a, float sun, boolean flat) {
            Vector3f f = view.forward();
            double depth = dx * f.x + dy * f.y + dz * f.z;
            if (depth <= 0.3 || a < 0.002f) return;
            long k = key * 2 + (flat ? 1 : 0);
            while (quads.containsKey(k)) k = k * 31 + 7;
            quads.put(k, new Quad(a, shade, sun, Math.max(halfA, halfB) / depth / SmokeFillTest.PIXEL, child));
        }

        private void lum(float a, float r, float g, float b, float sun) {
            if (render && a >= 0.002f) lum.add(255 * (0.3 * r + 0.59 * g + 0.11 * b) * (0.45 + 0.55 * sun));
        }

        @Override public void puff6(double dx, double dy, double dz, double halfA, double halfB, FxAtlas.Sprite sprite, float mix, float shade, float r,
                                    float g, float b, float a) {
            puff6(dx, dy, dz, halfA, halfB, sprite, mix, shade, r, g, b, a, 1, 0);
        }

        @Override public void puff6(double dx, double dy, double dz, double halfA, double halfB, FxAtlas.Sprite sprite, float mix, float shade, float r,
                                    float g, float b, float a, float sun, float blur) {
            add(dx, dy, dz, halfA, halfB, shade, a, sun, false);
            if (!render) return;
            super.puff6(dx, dy, dz, halfA, halfB, sprite, mix, shade, r, g, b, a);
            lum(a, r, g, b, sun);
        }

        @Override public void puff6Flat(double dx, double dy, double dz, double halfA, double halfB, double soft, double angle, FxAtlas.Sprite sprite,
                                        float mix, float shade, float r, float g, float b, float a) {
            puff6Flat(dx, dy, dz, halfA, halfB, soft, angle, sprite, mix, shade, r, g, b, a, 1, 0);
        }

        @Override public void puff6Flat(double dx, double dy, double dz, double halfA, double halfB, double soft, double angle, FxAtlas.Sprite sprite,
                                        float mix, float shade, float r, float g, float b, float a, float sun, float blur) {
            add(dx, dy, dz, halfA, halfB, shade, a, sun, true);
            if (!render) return;
            super.puff6Flat(dx, dy, dz, halfA, halfB, soft, angle, sprite, mix, shade, r, g, b, a);
            lum(a, r, g, b, sun);
        }

        /** Gray proxy frame (0-255): smoke over a sky of 0.72, each puff's luminance mixed by its share of the ray's opacity. */
        float[] gray() throws java.io.IOException {
            float[] img = new float[W * H];
            Vector3f f = view.forward(), l = view.left(), up = view.up();
            for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
                double u = -SmokeFillTest.W + (x + 0.5) * 2 * SmokeFillTest.W / W, v = SmokeFillTest.H - (y + 0.5) * 2 * SmokeFillTest.H / H;
                img[y * W + x] = (float) shadedRay(f.x + u * l.x + v * up.x, f.y + u * l.y + v * up.y, f.z + u * l.z + v * up.z, lum, 0.72 * 255);
            }
            return img;
        }
    }

    static final int W = 160, H = 90;
    /** Crater fuel of a Shahed-136 (as {@code PlumeContinuityTest.POOL}). */
    static final FireSmoke.Fuel POOL = new FireSmoke.Fuel(2.2e6, Math.PI * 4, 0.04 / 43.4e6);

    /** A crater fuel fire's plume as {@link FireSmoke} lays it: unbounded, budgeted, wind 3 m/s along (wx, wz). */
    static final class Fire implements SmokeGrid.Source {
        final double x, z, start, wx, wz, visible;
        final FirePlume plume;

        Fire(double x, double z, double start, double wx, double wz) {
            this.x = x;
            this.z = z;
            this.start = start;
            this.wx = wx;
            this.wz = wz;
            plume = new FirePlume(POOL.watts(), Math.sqrt(POOL.area() / Math.PI), POOL.sootPerJoule(), 3, 3);
            visible = plume.visible(FireSmoke.REACH);
        }

        @Override public boolean emit(double seconds, SmokeGrid.Sink out) {
            double far = Math.min(visible, 3 * (seconds - start));
            if (far > 0) FireSmoke.lay(POOL, x, 0, z, wx, wz, 3, 3, far, plume.size, p -> 1, p -> 1, out);
            return true;
        }

        @Override public boolean budgeted() { return true; }

        @Override public long seed() { return Double.doubleToLongBits(start) * 31 + Double.doubleToLongBits(x) * 17 + Double.doubleToLongBits(z); }
    }

    /**
     * count strikes (Shahed-136, dirt and stone) over a disc of 150 m, 0.8 s apart, the last lastAgo s before now, each with its
     * fuel fire; plumes blow along (wx, wz) (the clouds' air drifts along (3, 1)).
     */
    static List<SmokeGrid.Source> raid(int count, double now, double lastAgo, double wx, double wz) {
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, 3, 1, 0.15, (int) Stability.D, 0.5);
        List<SmokeGrid.Source> out = new ArrayList<>();
        double golden = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < count; i++) {
            double r = 150 * Math.sqrt((i + 0.5) / count), a = i * golden, born = now - lastAgo - 0.8 * (count - 1 - i);
            out.add(new SmokeJitterTest.Live(new SmokeRaidTest.Strike(air, i % 3 == 2 ? GroundMaterial.STONE : GroundMaterial.DIRT, r * Math.cos(a),
                    r * Math.sin(a), born, 1000L + i)));
            out.add(new Fire(r * Math.cos(a), r * Math.sin(a), born, wx, wz));
        }
        return out;
    }

    /** One run: identity pops (in and out, opacity > 0.02, wider than a pixel), frames with one, plan time; proxy flicker. */
    record Run(int pops, int popFrames, int frames, double flushMillis, double flicker, int flickerFrames, double shareStep, String log) {
        String describe() {
            return String.format(Locale.ROOT, "pops %d (%.2f a frame), frames with a pop %d of %d, plan %.2f ms a frame, largest share step %.3f%s", pops,
                    pops / (double) frames, popFrames, frames, flushMillis, shareStep, Double.isNaN(flicker) ? "" : String.format(Locale.ROOT,
                            ", proxy flicker %.3f, frames over 24 levels on 0.5 %% of pixels %d of %d", flicker, flickerFrames, frames - 2));
        }
    }

    static Run run(int count, double distance, double wx, double wz, int frames, boolean render, boolean verbose) throws java.io.IOException {
        return run(count, distance, 130, wx, wz, frames, render, verbose);
    }

    /** lastAgo: seconds since the last strike (negative: the raid goes on, strikes still landing during the run). */
    static Run run(int count, double distance, double lastAgo, double wx, double wz, int frames, boolean render, boolean verbose) throws java.io.IOException {
        return run(count, distance, lastAgo, wx, wz, frames, render, verbose, null);
    }

    /** budgetAt: the fill budget of frame k (null: the game's), as a scene whose fill rises and falls against it. */
    static Run run(int count, double distance, double lastAgo, double wx, double wz, int frames, boolean render, boolean verbose,
                   java.util.function.IntToDoubleFunction budgetAt) throws java.io.IOException {
        double now = 1000;
        List<SmokeGrid.Source> sources = raid(count, now, lastAgo, wx, wz);
        SmokePreparation prep = new SmokePreparation();
        SmokePuffs.resetBudget();
        String unbounded = SmokeJitterTest.env("INCOMING_FLICKER_UNBOUNDED");
        // reference without merges (the flipbook variant never runs over the budget)
        if (unbounded != null) SmokePuffs.budget = 1e9;
        FarFlightView.reset();
        Vec3 eye = new Vec3(-distance, 30, 0);
        FarView view = SmokeFillTest.view(eye, new Vector3f((float) distance, 15, 0));
        Map<Long, Quad> before = null;
        List<float[]> grays = new ArrayList<>();
        int pops = 0, popFrames = 0;
        double shareStep = 0, shareWas = 1;
        long nanos = 0;
        StringBuilder log = new StringBuilder();
        try {
            for (int k = -30; k < frames; k++) {
                double seconds = now + k / 60.0;
                Frame out = new Frame(view, render && k >= 0);
                FarFlightView.budget();
                if (budgetAt != null) SmokePuffs.budget = budgetAt.applyAsDouble(Math.max(0, k));
                // a strike enters the frame's sources when it lands, as in the game
                // (raid() lays each strike and its fire as a pair, born together)
                List<SmokeGrid.Source> landed = new ArrayList<>();
                for (int i = 0; i + 1 < sources.size(); i += 2) {
                    if (((Fire) sources.get(i + 1)).start > seconds) continue;
                    landed.add(sources.get(i));
                    landed.add(sources.get(i + 1));
                }
                ua.zentix.incoming.client.fx.smoke.PreparationAccess.draw(prep, landed, seconds, eye.x, eye.y, eye.z, b -> true,
                        (s, at) -> SmokePuffs.sink(view, out, s, at), () -> SmokeJitterTest.CLOCK[0]);
                long t0 = System.nanoTime();
                SmokePuffs.flush();
                // every per-place array grows with the others (rig: the merge's scratch place grew two of them alone, and
                // the next held place ran past the rest, AIOOBE 2048)
                for (int[] c : SmokePuffs.placeCapacities())
                    for (int x : c) if (x != c[0]) throw new AssertionError("per-place capacities differ: " + java.util.Arrays.toString(c));
                if (k < 0) {
                    before = out.quads;
                    continue;
                }
                nanos += System.nanoTime() - t0;
                if (k > 0) shareStep = Math.max(shareStep, Math.abs(SmokePuffs.lastShare() - shareWas));
                if (budgetAt != null && SmokePuffs.lastFill() > SmokePuffs.budget + 1e-6)
                    throw new AssertionError("frame " + k + " fill " + SmokePuffs.lastFill() + " over the budget " + SmokePuffs.budget);
                shareWas = SmokePuffs.lastShare();
                int popped = 0;
                for (var e : out.quads.entrySet()) if (!before.containsKey(e.getKey()) && e.getValue().a() > 0.02 && e.getValue().half() > 1) {
                    popped++;
                    if (verbose) log.append(String.format(Locale.ROOT, "POP frame %d in %s%n", k, e.getValue()));
                }
                for (var e : before.entrySet()) if (!out.quads.containsKey(e.getKey()) && e.getValue().a() > 0.02 && e.getValue().half() > 1) {
                    popped++;
                    if (verbose) log.append(String.format(Locale.ROOT, "POP frame %d out %s%n", k, e.getValue()));
                }
                pops += popped;
                if (popped > 0) popFrames++;
                if (verbose) log.append(String.format(Locale.ROOT, "FLICKER frame %d level %d share %.3f fill %.3f floor %.3f raw %.3f quads %d pops %d%n", k,
                        SmokePuffs.lastLevel(), SmokePuffs.lastShare(), SmokePuffs.lastFill(), SmokePuffs.lastFloor(), SmokePuffs.lastRaw(), out.quads.size(), popped));
                if (render) grays.add(out.gray());
                before = out.quads;
            }
        } finally {
            SmokePuffs.budget = SmokePuffs.FILL_BUDGET;
            SmokePuffs.resetBudget();
            FarFlightView.reset();
        }
        // tools/raid_jitter.py: per pixel |f(t) − (f(t − 1) + f(t + 1))/2|; a frame flips when over 0.5 % of its pixels move by 24
        double sum = 0;
        long n = 0;
        int flips = 0;
        for (int k = 1; k + 1 < grays.size(); k++) {
            float[] a = grays.get(k - 1), b = grays.get(k), c = grays.get(k + 1);
            int over = 0;
            for (int i = 0; i < b.length; i++) {
                double d = Math.abs(b[i] - 0.5 * (a[i] + c[i]));
                sum += d;
                n++;
                if (d > 24) over++;
            }
            if (over > 0.005 * b.length) flips++;
            if (verbose) {
                double f = 0;
                for (int i = 0; i < b.length; i++) f += Math.abs(b[i] - 0.5 * (a[i] + c[i]));
                log.append(String.format(Locale.ROOT, "FLICKER frame %d proxy %.3f over %d%n", k, f / b.length, over));
            }
        }
        return new Run(pops, popFrames, frames, nanos / 1e6 / frames, render ? sum / Math.max(1, n) : Double.NaN, flips, shareStep, log.toString());
    }

    /**
     * The reproducing case: over the budget (raw fill 43 screens, merge level 3), merged puffs keep their identity frame to frame.
     * Cells fixed in the world without history: 163 pops in 60 frames, 47 frames with one; snapped held merges: 20 and 16;
     * merges and fit crossfading: 3 and 3 (no merging at all: 6 and 3).
     */
    @Test
    void mergedPuffsKeepTheirLookFrameToFrame() throws java.io.IOException {
        Run r = run(150, 150, 0, 1, 60, false, false);
        System.out.println("MATURE " + r.describe());
        assertTrue(r.pops() <= 6 && r.popFrames() <= 6, r.describe());
    }

    /**
     * The rig's cause (00b346d0b, budget on: 6.3 % pop frames; 1.4 % with the share held at 1): the cluster share, re-picked
     * by bisection whenever the fill left its band, jumped, and every cluster's children appeared or vanished on one frame.
     * A raid far enough away to draw clusters (fill 10 screens at share 1, 9.4 at share 0), the budget falling from 16 to 9.8
     * screens and back over 8 s of smoke time as a growing raid's fill would press against it: every frame holds the budget,
     * and the frames pop no more than the same scene without a budget (7 pops on 7 frames: sources' own events). On
     * 00b346d0b: 53 pops on 9 frames, a share step of 1.
     */
    @Test
    void shareFollowsTheFillWithoutJumps() throws java.io.IOException {
        int frames = 480;
        Run r = run(150, 650, 130, 0, 1, frames, false, false, k -> 16 - 6.2 * Math.sin(Math.PI * k / frames));
        Run free = run(150, 650, 130, 0, 1, frames, false, false, k -> 1e9);
        System.out.println("SHARE without a budget " + free.describe());
        System.out.println("SHARE " + r.describe());
        assertTrue(r.pops() <= free.pops() + 1 && r.popFrames() <= free.popFrames() + 1, r.describe() + "; without a budget " + free.describe());
    }

    @Test
    void probe() throws java.io.IOException {
        Assumptions.assumeTrue(SmokeJitterTest.env("INCOMING_FLICKER") != null);
        String d = SmokeJitterTest.env("INCOMING_FLICKER_D"), f = SmokeJitterTest.env("INCOMING_FLICKER_FRAMES"), n = SmokeJitterTest.env("INCOMING_FLICKER_N");
        boolean along = SmokeJitterTest.env("INCOMING_FLICKER_ALONG") != null;
        // the rig's switches (SmokeSwitches), e.g. INCOMING_FLICKER_OFF=fit
        String off = SmokeJitterTest.env("INCOMING_FLICKER_OFF");
        if (off != null) System.setProperty(SmokeSwitches.PROPERTY, off);
        String ago = SmokeJitterTest.env("INCOMING_FLICKER_AGO");
        Run r = run(n == null ? 150 : Integer.parseInt(n), d == null ? 150 : Double.parseDouble(d), ago == null ? 130 : Double.parseDouble(ago),
                along ? 3 / Math.sqrt(10) : 0, along ? 1 / Math.sqrt(10) : 1,
                f == null ? 120 : Integer.parseInt(f), SmokeJitterTest.env("INCOMING_FLICKER_RENDER") != null, true);
        System.clearProperty(SmokeSwitches.PROPERTY);
        System.out.print(r.log());
        System.out.println("FLICKER " + r.describe());
    }
}
