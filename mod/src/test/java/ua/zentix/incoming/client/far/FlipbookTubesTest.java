package ua.zentix.incoming.client.far;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.FxAtlas;

/** The flipbook's tube strips change their look without a step (rig gate: no twitch). */
class FlipbookTubesTest {
    /** Fractional frame shown at time t: frame + mix. */
    private static double shown(long tube, double t) {
        double[] f = new double[2];
        FlipbookTubes.now = t;
        FlipbookTubes.frame(tube, f);
        assertTrue(f[0] >= 0 && f[0] <= FxAtlas.PUFF6_FRAMES - 2 && f[1] >= 0 && f[1] <= 1, "frame " + f[0] + " mix " + f[1]);
        return f[0] + f[1];
    }

    @Test
    void framesMoveContinuouslyThroughTheTurns() {
        for (long tube : new long[]{0, 7, -123456789L}) {
            double last = shown(tube, 0);
            // a 60-frame/s clock over two whole back-and-forth cycles: never more than its rate a frame
            double dt = 1 / 60.0, rate = dt / FlipbookTubes.FRAME_SECONDS;
            for (double t = dt; t < 4 * (FxAtlas.PUFF6_FRAMES - 1) * FlipbookTubes.FRAME_SECONDS; t += dt) {
                double x = shown(tube, t);
                assertTrue(Math.abs(x - last) <= rate + 1e-9, "tube " + tube + " t " + t + ": " + last + " -> " + x);
                last = x;
            }
        }
    }

    @Test
    void budgetWeightIsSmooth() {
        // no threshold: everything drawn
        assertTrue(FlipbookTubes.weight(0.01, 0) == 1);
        double last = FlipbookTubes.weight(0, 0.5);
        for (double r = 0.001; r < 2; r += 0.001) {
            double w = FlipbookTubes.weight(r, 0.5);
            assertTrue(w >= last && w - last < 0.01, "rank " + r);
            last = w;
        }
        assertTrue(FlipbookTubes.weight(0.3, 0.5) == 0 && FlipbookTubes.weight(0.7, 0.5) == 1);
    }

    @Test
    void piecesMeetAtTheirJoint() {
        FarView view = SmokeFillTest.view(new Vec3(0, 100, 0), new Vector3f(0, 0, 1));
        List<double[]> strips = new ArrayList<>();
        SmokePuffs.Out out = new SmokePuffs.Out() {
            @Override
            public void puff6(double dx, double dy, double dz, double halfA, double halfB, FxAtlas.Sprite sprite, float mix, float shade, float r,
                              float g, float b, float a) {}

            @Override
            public void puff6Flat(double dx, double dy, double dz, double halfA, double halfB, double soft, double angle, FxAtlas.Sprite sprite,
                                  float mix, float shade, float r, float g, float b, float a) {}

            @Override
            public void veil(SmokePuffs.Veil veil, int light) {}

            @Override
            public boolean ribbon(double ax, double ay, double az, double halfA, float alphaA, int lightA, double bx, double by, double bz,
                                  double halfB, float alphaB, int lightB, float r, float g, float b, float[] joint) {
                return false;
            }

            @Override
            public void strip(double ax, double ay, double az, double halfA, double bx, double by, double bz, double halfB, float va, float vb,
                              FxAtlas.Sprite sprite, float mix, float shade, float r, float g, float b, float alphaA, float alphaB, float sun, float blur,
                              double soft, int kind, float band, double[] across) {
                strips.add(new double[]{ax, ay, az, halfA, bx, by, bz, halfB, va, vb, alphaA, alphaB, mix, sprite.v0()});
            }
        };
        for (boolean flowing : new boolean[]{false, true}) {
            strips.clear();
            FlipbookTubes.begin(view, 12.34);
            FlipbookTubes.flowing = flowing;
            FlipbookTubes.source = 99;
            // a fire plume rising downwind ahead of the eye: a → b → c, widening and thinning
            FarFlightView.Tube a = new FarFlightView.Tube().set(0, -20, 80, 2, 3, 3, 1.5, 0.6f, 0);
            FarFlightView.Tube b = new FarFlightView.Tube().set(4, -5, 82, 3, 3, 4, 2, 0.5f, 0);
            FarFlightView.Tube c = new FarFlightView.Tube().set(9, 12, 85, 4.5, 2.5, 5, 2.5, 0.35f, 0);
            assertTrue(FlipbookTubes.piece(view, out, a, b, 0.3f, 0.3f, 0.3f, 1, 7));
            assertTrue(FlipbookTubes.piece(view, out, b, c, 0.3f, 0.3f, 0.3f, 1, 7));
            FlipbookTubes.flowing = false;
            FlipbookTubes.flush();
            // the strip that ends at b and the one that starts at b: same place, width, opacity, frame; the texture continues
            double[] end = null, start = null;
            for (double[] q : strips) {
                if (Math.abs(q[4] - 4) < 1e-9 && Math.abs(q[5] + 5) < 1e-9) end = q;
                if (Math.abs(q[0] - 4) < 1e-9 && Math.abs(q[1] + 5) < 1e-9) start = q;
            }
            assertTrue(end != null && start != null, "joint strips " + strips.size());
            assertEquals(end[7], start[3], 1e-9, "half-width");
            assertEquals(end[11], start[10], 1e-6, "opacity");
            assertEquals(end[12], start[12], 1e-9, "frame mix");
            assertEquals(end[13], start[13], 1e-9, "frame");
            double ve = end[9] % 1, vs = start[8] % 1;
            assertTrue(Math.abs(ve - vs) < 1e-6 || Math.abs(Math.abs(ve - vs) - 1) < 1e-6, "v " + end[9] + " / " + start[8]);
        }
    }

    /**
     * Technique "ribbon": a wide noisy debris strip pushed past the frame's fill budget by nearer, denser strips fades with its tube
     * over the budget's settling time, never on one frame (rig, street 74.93 s: a dark strip a third of the frame vanished on one
     * frame under the puff plan's cut).
     */
    @Test
    void noisyStripOverTheBudgetFadesOverTime() {
        FarView view = SmokeFillTest.view(new Vec3(0, 100, 0), new Vector3f(0, 0, 1));
        float[] shown = new float[1];
        SmokePuffs.Out out = new SmokePuffs.Out() {
            @Override
            public void puff6(double dx, double dy, double dz, double halfA, double halfB, FxAtlas.Sprite sprite, float mix, float shade, float r,
                              float g, float b, float a) {}

            @Override
            public void puff6Flat(double dx, double dy, double dz, double halfA, double halfB, double soft, double angle, FxAtlas.Sprite sprite,
                                  float mix, float shade, float r, float g, float b, float a) {}

            @Override
            public void veil(SmokePuffs.Veil veil, int light) {}

            @Override
            public boolean ribbon(double ax, double ay, double az, double halfA, float alphaA, int lightA, double bx, double by, double bz,
                                  double halfB, float alphaB, int lightB, float r, float g, float b, float[] joint) {
                // the watched strip lies at x = -20
                if (Math.abs(ax + 20) < 1e-9) shown[0] = alphaA;
                return true;
            }

            @Override
            public void strip(double ax, double ay, double az, double halfA, double bx, double by, double bz, double halfB, float va, float vb,
                              FxAtlas.Sprite sprite, float mix, float shade, float r, float g, float b, float alphaA, float alphaB, float sun, float blur,
                              double soft, int kind, float band, double[] across) {}
        };
        float[] joint = new float[3];
        double[] noise = new double[SmokePuffs.NOISE_FIELDS];
        double dt = 1 / 60.0, last = Double.NaN;
        int fading = 0;
        FlipbookTubes.flush();
        for (int f = 0; f < 150; f++) {
            double t = 20 + f * dt;
            shown[0] = 0;
            FlipbookTubes.begin(view, t);
            // the watched strip: a wide, half-opaque piece 40 m ahead
            joint[0] = Float.NaN;
            SmokePuffs.setNoise(noise, 0, 20, 40, 40, 0, 0, 8, 8, 7);
            FlipbookTubes.ribbon(view, out, 1, -20, -10, 40, 4, 0.5f, 0, -20, 10, 40, 4, 0.5f, 0, 0.2f, 0.2f, 0.2f, joint, noise);
            // from the 30th frame, 40 near dense strips of other tubes fill far more than the budget
            for (int k = 0; f >= 30 && k < 40; k++) {
                joint[0] = Float.NaN;
                SmokePuffs.setNoise(noise, 0, 24, 40, 40, 0, 0, 16, 16, 7);
                FlipbookTubes.ribbon(view, out, 100 + k, -8 + 0.4 * k, -12, 12, 8, 0.95f, 0, -8 + 0.4 * k, 12, 12, 8, 0.95f, 0, 0.2f, 0.2f, 0.2f,
                        joint, noise);
            }
            FlipbookTubes.flush();
            if (f < 30) assertEquals(0.5, shown[0], 0.02, "frame " + f + ": within the budget the strip is whole");
            if (!Double.isNaN(last)) {
                assertTrue(last - shown[0] <= 0.12, "frame " + f + ": " + last + " -> " + shown[0]);
                if (last - shown[0] > 1e-4) fading++;
            }
            last = shown[0];
        }
        assertTrue(FlipbookTubes.lastFill > SmokePuffs.FILL_BUDGET * 0.5, "the test fills the budget: " + FlipbookTubes.lastFill);
        assertTrue(last < 0.05, "over the budget the strip gives way: " + last);
        assertTrue(fading >= 8, "fades over frames: " + fading);
        // the budget's threshold settles back for the other tests
        FlipbookTubes.begin(view, 1000);
        FlipbookTubes.flush();
    }

    /**
     * Noisy strips held under the flipbook budget leave {@code flush} as ribbons with their own round caps and noise: the strip
     * path's free-end rounding and path-length profile ({@code fx.fsh} {@code tubeProfile}) never fade them a second time.
     */
    @Test
    void heldRibbonsKeepTheirOwnEnds() {
        FarView view = SmokeFillTest.view(new Vec3(0, 100, 0), new Vector3f(0, 0, 1));
        List<float[]> ribbons = new ArrayList<>();
        int[] strips = new int[1];
        SmokePuffs.Out out = new SmokePuffs.Out() {
            @Override
            public void puff6(double dx, double dy, double dz, double halfA, double halfB, FxAtlas.Sprite sprite, float mix, float shade, float r,
                              float g, float b, float a) {}

            @Override
            public void puff6Flat(double dx, double dy, double dz, double halfA, double halfB, double soft, double angle, FxAtlas.Sprite sprite,
                                  float mix, float shade, float r, float g, float b, float a) {}

            @Override
            public void veil(SmokePuffs.Veil veil, int light) {}

            @Override
            public boolean ribbon(double ax, double ay, double az, double halfA, float alphaA, int lightA, double bx, double by, double bz,
                                  double halfB, float alphaB, int lightB, float r, float g, float b, float[] joint) {
                ribbons.add(new float[] {alphaA, alphaB});
                return true;
            }

            @Override
            public void strip(double ax, double ay, double az, double halfA, double bx, double by, double bz, double halfB, float va, float vb,
                              FxAtlas.Sprite sprite, float mix, float shade, float r, float g, float b, float alphaA, float alphaB, float sun, float blur,
                              double soft, int kind, float band, double[] across) {
                strips[0]++;
            }
        };
        FlipbookTubes.begin(view, 2000);
        FlipbookTubes.flush();
        FlipbookTubes.begin(view, 2001);
        float[] joint = {Float.NaN, 0, 0};
        double[] noise = new double[SmokePuffs.NOISE_FIELDS];
        // one tube of three joined pieces, 40 m ahead
        for (int k = 0; k < 3; k++) {
            SmokePuffs.setNoise(noise, 6 * k, 6 * k + 6, 40, 40, 0, 0, 2, 2, 7);
            FlipbookTubes.ribbon(view, out, 1, -9 + 6 * k, 0, 40, 1, 0.5f, 0, -3 + 6 * k, 0, 40, 1, 0.5f, 0, 0.2f, 0.2f, 0.2f, joint, noise);
        }
        FlipbookTubes.flush();
        assertEquals(0, strips[0], "no ribbon piece is drawn as a flipbook strip");
        assertEquals(3, ribbons.size(), "every piece is one ribbon");
        for (float[] a : ribbons) {
            assertEquals(0.5, a[0], 1e-6, "opacity at a: the ribbon's own, its free end not rounded again");
            assertEquals(0.5, a[1], 1e-6, "opacity at b");
        }
        FlipbookTubes.begin(view, 3000);
        FlipbookTubes.flush();
    }
}
