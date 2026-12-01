package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The eye engulfed by a land strike's cloud (rig day-street 156.9 s: the near-camera veil went from off to fully on in one
 * frame, and off for two frames at 158.5 s). A Shahed-136 cloud lands 5-25 m from an eye 7.8 m over the ground; 60 frames a
 * second through its growth and drift, at the full fill budget and at a quarter of it (a raid uses the budget up at the
 * street camera). The veil eases by identity ({@code Draw.ease}); the cloud hands its dust to the stem and its fuel ball to
 * its middle layer without a step ({@code CloudModel.blobs}).
 * <p>
 * Measured on the screen oracle like the rig's frame check: a pixel pops when its opacity leaves the mean of its neighbours
 * in time by more than 0.1 (24 levels of 255), a frame pops when more than 0.5 % of its pixels do. The mean veil opacity's
 * own step out of its neighbours is at most {@link #VEIL_JERK}: a veil easing over {@code VEIL_EASE} moves a frame's
 * neighbours apart by at most 1/15 and leaves the mean between them; the switches it replaced left it by 0.14 to 0.4. The
 * largest share of smoke pixels popping in a frame is at most {@link #SMOKE_POP}: the switches were 0.25-0.6 of them. The
 * 95th percentile of the frames' popping share is the gate's (0.2). The popping frames are at most {@link #POP_FRAMES},
 * twice the gate's 1.5 %: with the cloud filling the screen from 5-25 m, the regroupings of its own puffs at the merge's
 * reach ({@code SmokePuffs.MERGE}: the cap's top and bottom layers parting from its middle one) pop 2-5 % of the smoke
 * pixels for a frame each, 1.4-2.9 % of frames; a whole raid take has these only at the clouds next to the camera.
 */
class EngulfingCloudVeilTest {
    /** Frames of the fireball's first second, whose pops this screen cannot judge. */
    static final int FIREBALL = 60;
    static final double PIXEL_POP = 0.1, FRAME_POP = 0.005, POP_FRAMES = 0.03, GATE_P95 = 0.2, VEIL_JERK = 0.05, SMOKE_POP = 0.06;

    /** {largest share of smoke pixels popping in a frame, popping frames' share, p95 of the frame popping share, veil jerk}. */
    static double[] across(double sx, double sz, Vector3f look, double budget, double seconds) throws IOException {
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, 3, 1, 0.15, (int) Stability.D, 0.5);
        SmokeGrid.Source s = new SmokeRaidTest.Strike(air, GroundMaterial.DIRT, sx, sz, 0, 1234L);
        float[][][] alpha = WaterSalvoTest.alpha();
        Vec3 eye = new Vec3(0, 7.8, 0);
        FarView view = SmokeFillTest.view(eye, look);
        SmokePuffs.resetBudget();
        FarFlightView.reset();
        SmokePuffs.budget = budget;
        List<float[]> images = new ArrayList<>();
        List<Double> veils = new ArrayList<>();
        try {
            for (int k = 0; k < seconds * 60; k++) {
                double now = k / 60.0;
                WaterSalvoTest.Screen out = new WaterSalvoTest.Screen(view);
                FarFlightView.budget();
                s.emit(now, SmokePuffs.sink(view, out, s, now));
                SmokePuffs.flush();
                images.add(WaterMistSwitchTest.opacity(out, alpha));
                veils.add(meanVeil(out));
            }
        } finally {
            SmokePuffs.budget = SmokePuffs.FILL_BUDGET;
            SmokePuffs.resetBudget();
            FarFlightView.reset();
        }
        double worst = 0, jerk = 0;
        int popping = 0;
        List<Double> shares = new ArrayList<>();
        for (int k = 1; k + 1 < images.size(); k++) {
            float[] a = images.get(k - 1), b = images.get(k), c = images.get(k + 1);
            int pops = 0, smoke = 0;
            for (int i = 0; i < b.length; i++) {
                if (Math.max(a[i], Math.max(b[i], c[i])) > 0.05) smoke++;
                if (Math.abs(b[i] - 0.5 * (a[i] + c[i])) > PIXEL_POP) pops++;
            }
            jerk = Math.max(jerk, Math.abs(veils.get(k) - 0.5 * (veils.get(k - 1) + veils.get(k + 1))));
            // the fireball ({@code FarBlasts}, not on this screen) covers the young cloud through its first second
            if (k <= FIREBALL) continue;
            double frame = pops / (double) b.length;
            if (frame > FRAME_POP) popping++;
            shares.add(frame);
            worst = Math.max(worst, pops / (double) Math.max(smoke, 1));
        }
        shares.sort(null);
        return new double[]{worst, popping / (double) shares.size(), shares.get((int) Math.floor(0.95 * (shares.size() - 1))), jerk};
    }

    static double meanVeil(WaterSalvoTest.Screen out) {
        double sum = 0;
        for (int j = 0; j < 27; j++)
            for (int i = 0; i < 48; i++)
                sum += 1 - out.through(-SmokeFillTest.W + (i + 0.5) * 2 * SmokeFillTest.W / 48, -SmokeFillTest.H + (j + 0.5) * 2 * SmokeFillTest.H / 27);
        return sum / (48 * 27);
    }

    @Test
    void veilFadesAsTheCloudEngulfsTheEye() throws IOException {
        for (double[] p : new double[][]{{-12, -4}, {-20, -6}, {-8, 0}, {-15, 5}, {-25, -8}, {-5, -5}, {6, 6}, {10, -3}, {-3, 10}}) {
            for (double budget : new double[]{SmokePuffs.FILL_BUDGET, 4}) {
                double[] r = across(p[0], p[1], new Vector3f(1, -0.1f, 0.2f), budget, 8);
                String got = String.format(Locale.ROOT, "strike %.0f,%.0f budget %.0f: smoke pixels popping %.4f, frames popping %.4f, p95 %.4f, veil jerk %.3f",
                        p[0], p[1], budget, r[0], r[1], r[2], r[3]);
                System.out.println("ENGULF " + got);
                assertTrue(r[1] <= POP_FRAMES && r[2] <= GATE_P95, got);
                assertTrue(r[3] <= VEIL_JERK, got);
                assertTrue(r[0] <= SMOKE_POP, got);
            }
        }
    }
}
