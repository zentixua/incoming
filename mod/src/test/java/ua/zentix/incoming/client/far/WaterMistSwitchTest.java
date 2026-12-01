package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.client.fx.smoke.WaterBlast;
import ua.zentix.incoming.strike.WeaponType;

import java.io.IOException;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The mist a water strike leaves is drawn the same way before and after its jets return (gate: at most 1.5 % of the smoke's
 * pixels pop in a frame). The rig (soft a49f60422)
 * filmed two one-frame twitches at that moment: close-water 18.87 s, a cruise missile 8.8 s after its burst (the mist sheet
 * on the bay changed shape, 30 % of smoke pixels), and day-street 84.17 s (eye 7.8 m over the beach: a grey veil over the
 * whole near view vanished and the beach turned white). The source switched its puffs from spray frames to smoke frames
 * at once ({@code Source.sprayClubs(seconds)}), and with them their merge kind: merged over the budget, the flat mist ring
 * was made round as spray ({@code Draw.round}), a sphere around the eye drawn as the veil, and on the next frame a flat
 * layer again. And each jet group that landed renumbered the ring after it, which took other frames, sizes and offsets.
 * Spray frames belong to the jets (segments) for the whole strike, the ring keeps smoke frames, and every jet and the ring
 * hold their own numbers ({@code WaterBlast.blobs}). Before: 27 % and 53 % of the smoke's pixels popped on one frame.
 */
class WaterMistSwitchTest {
    static final boolean DEBUG = false;
    /**
     * A water strike as {@code FarBlasts.Event} lays it (its spray, without the burst's cloud), only its mist drawn: the jets
     * still reach the sink, so they take their numbers, with no water (the falling jets' own motion is not a twitch).
     */
    record Strike(WaterBlast water, double born) implements SmokeGrid.Source {
        @Override public boolean emit(double seconds, SmokeGrid.Sink out) {
            double t = seconds - born;
            out.slot(1000);
            return t < 0 || water.blobs(t, new SmokeGrid.Sink() {
                @Override public void slot(int id) { out.slot(id); }

                @Override public void look(SmokeGrid.Look look, double frame) { out.look(look, frame); }

                @Override public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot,
                                              double dust, double water, float r, float g, float b, double kelvin, double rise) {
                    boolean jet = ax != 0 || ay != 0 || az != 0;
                    out.segment(x, y, z, ax, ay, az, sh, sv, soot, dust, jet ? 0 : water, r, g, b, kelvin, rise);
                }
            }, 0, 0, 0, 0, 1, 11);
        }

        @Override public double puffGrowth(double seconds) { return 1; }

        @Override public long seed() { return 11; }

        @Override public boolean drawsGlow() { return true; }

        @Override public boolean sprayClubs() { return true; }
    }

    /** Largest share of the smoke's pixels that pop in one frame (the rig's measure), and the largest veil. */
    static double[] across(Vec3 eye, Vector3f look, double budget) throws IOException {
        CloudModel.Air air = new CloudModel.Air(0.012, 0, -4, 0.14, 2, 0.6);
        WaterBlast w = new WaterBlast(WeaponType.MISSILE.spec().charge(), 0, 1e9, air);
        Strike s = new Strike(w, 0);
        float[][][] alpha = WaterSalvoTest.alpha();
        FarView view = SmokeFillTest.view(eye, look);
        SmokePuffs.resetBudget();
        FarFlightView.reset();
        SmokePuffs.budget = budget;
        // from before the outer jets land (2·rise·cos θ) to after the vertical one returns (2·rise)
        double worst = 0, veil = 0, last = 2 * w.rise, from = -2 * w.rise * (1 - Math.cos(w.cone)) - 0.5, to = 0.5;
        java.util.List<float[]> images = new java.util.ArrayList<>();
        try {
            for (int k = -60; k < (to - from) * 60; k++) {
                double now = last + from + k / 60.0;
                WaterSalvoTest.Screen out = new WaterSalvoTest.Screen(view);
                FarFlightView.budget();
                s.emit(now, SmokePuffs.sink(view, out, s, now));
                SmokePuffs.flush();
                if (k < 0) continue;
                images.add(opacity(out, alpha));
                veil = Math.max(veil, out.veiled());
            }
        } finally {
            SmokePuffs.budget = SmokePuffs.FILL_BUDGET;
            SmokePuffs.resetBudget();
            FarFlightView.reset();
        }
        // as the rig's smoke-only pops (tools/raid_jitter.py): a pixel pops when it leaves the mean of its neighbouring frames
        // by more than 0.1 of opacity, counted among the smoke's pixels (any of the three over 0.05); a step held afterwards
        // pops on its frame and the next (half the step each), motion does not
        for (int k = 1; k + 1 < images.size(); k++) {
            float[] a = images.get(k - 1), b = images.get(k), c = images.get(k + 1);
            int pops = 0, smoke = 0;
            for (int i = 0; i < b.length; i++) {
                if (Math.max(a[i], Math.max(b[i], c[i])) > 0.05) smoke++;
                if (Math.abs(b[i] - 0.5 * (a[i] + c[i])) > 0.1) pops++;
            }
            double share = pops / (double) Math.max(smoke, 1);
            if (DEBUG && share > 0.003) System.out.printf(Locale.ROOT, "DBG frame %d at %.3f s from the return: pops %.4f%n", k, from + k / 60.0, share);
            worst = Math.max(worst, share);
        }
        return new double[]{worst, veil};
    }

    /** Smoke opacity on a 160 × 90 grid: the quads with their frames' alpha, and the veil. */
    static float[] opacity(WaterSalvoTest.Screen s, float[][][] alpha) {
        int w = 160, h = 90;
        float[] out = new float[w * h];
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                double u = -SmokeFillTest.W + (i + 0.5) * 2 * SmokeFillTest.W / w, v = SmokeFillTest.H - (j + 0.5) * 2 * SmokeFillTest.H / h, clear = s.through(u, v);
                for (double[] q : s.quads) {
                    if (q[5] < 0) continue;
                    double a = (u - q[0]) / q[2], b = (v - q[1]) / q[3];
                    if (Math.abs(a) >= 1 || Math.abs(b) >= 1) continue;
                    if (q[7] > 0.5) a = -a;
                    // bilinear, as the layer samples its frames: the nearest texel of a moving quad stepped 0.5-1 % of the
                    // smoke pixels of a near cloud every frame by more than 0.1
                    float[] t = alpha[(int) q[6]][(int) q[5]];
                    double fx = Math.clamp((a + 1) / 2 * 128 - 0.5, 0, 127), fy = Math.clamp((1 - b) / 2 * 128 - 0.5, 0, 127);
                    int x0 = (int) fx, y0 = (int) fy, x1 = Math.min(127, x0 + 1), y1 = Math.min(127, y0 + 1);
                    double wx = fx - x0, wy = fy - y0;
                    double texel = (1 - wy) * ((1 - wx) * t[y0 * 128 + x0] + wx * t[y0 * 128 + x1]) + wy * ((1 - wx) * t[y1 * 128 + x0] + wx * t[y1 * 128 + x1]);
                    clear *= 1 - q[4] * texel;
                }
                out[j * w + i] = (float) (1 - clear);
            }
        }
        return out;
    }

    /** close-water: the bay seen from the beach, 150 m away and 15 m up; the last jet returns at 8.8 s. */
    @Test
    void mistSheetKeepsItsShapeWhenTheLastJetReturns() throws IOException {
        double[] r = across(new Vec3(0, 15, 150), new Vector3f(0, -15, -150), SmokePuffs.FILL_BUDGET);
        String got = String.format(Locale.ROOT, "largest share of smoke pixels popping in one frame %.4f", r[0]);
        System.out.println("MIST close-water " + got);
        assertTrue(r[0] < 0.015, got);
    }

    /**
     * day-street: the eye 9 m over the water inside the mist ring's reach, the frame over its budget (merge levels: before the
     * fix the merged ring turned round as spray, and flat again when the last jet returned). The veil here is the budget's own
     * (its fit), steady through the return.
     */
    @Test
    void eyeOverTheMistSeesNoTwitchOverTheBudget() throws IOException {
        double[] r = across(new Vec3(45, 9, 0), new Vector3f(-1, -0.15f, 0.3f), 0.3);
        String got = String.format(Locale.ROOT, "largest share of smoke pixels popping in one frame %.4f, veil up to %.3f", r[0], r[1]);
        System.out.println("MIST street " + got);
        assertTrue(r[0] < 0.015, got);
    }
}
