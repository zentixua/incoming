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
 * second through its growth and drift. Each veil Gaussian's amount moves by at most its span per {@code VEIL_EASE}
 * ({@code Draw.ease}). Before: the mean veil opacity stepped by up to 0.28 a frame (strike at (-5, -5)); now under 0.1.
 * Remaining: over a tight budget quads still pop (printed, not asserted).
 */
class EngulfingCloudVeilTest {
    static final boolean DEBUG = false;
    static int TRACE_FROM = 1 << 30, TRACE_TO = -1;
    static double maxFill;

    static double[] across(double sx, double sz, Vector3f look, double budget, double seconds) throws IOException {
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, 3, 1, 0.15, (int) Stability.D, 0.5);
        SmokeGrid.Source s = new SmokeRaidTest.Strike(air, GroundMaterial.DIRT, sx, sz, 0, 1234L);
        float[][][] alpha = WaterSalvoTest.alpha();
        Vec3 eye = new Vec3(0, 7.8, 0);
        FarView view = SmokeFillTest.view(eye, look);
        SmokePuffs.resetBudget();
        FarFlightView.reset();
        SmokePuffs.budget = budget;
        double worst = 0, veil = 0, veilStep = 0, lastVeil = 0;
        List<float[]> images = new ArrayList<>();
        List<Double> veils = new ArrayList<>();
        try {
            for (int k = 0; k < seconds * 60; k++) {
                double now = k / 60.0;
                WaterSalvoTest.Screen out = new WaterSalvoTest.Screen(view);
                FarFlightView.budget();
                SmokeGrid.Sink real = SmokePuffs.sink(view, out, s, now);
                final int kk = k;
                s.emit(now, !(DEBUG && k >= TRACE_FROM && k <= TRACE_TO) ? real : new SmokeGrid.Sink() {
                    int slot;
                    @Override public void slot(int id) { slot = id; real.slot(id); }
                    @Override public void look(SmokeGrid.Look look, double frame) { real.look(look, frame); }
                    @Override public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, float r, float g, float b,
                                               double kelvin, double rise) {
                        if (Math.abs(x - 11.7) < 3 && Math.abs(y - 16.9) < 4 && Math.abs(z - 7.9) < 3)
                            System.out.printf(Locale.ROOT, "EMIT %d slot %d at %.2f %.2f %.2f s %.2f %.2f soot %.4f dust %.4f%n", kk, slot, x, y, z, sh, sv, soot, dust);
                        real.blob(x, y, z, sh, sv, soot, dust, water, r, g, b, kelvin, rise);
                    }
                    @Override public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                                  double water, float r, float g, float b, double kelvin, double rise) {
                        if (Math.abs(x - 11.7) < 3 && Math.abs(y - 16.9) < 4 && Math.abs(z - 7.9) < 3)
                            System.out.printf(Locale.ROOT, "EMIT %d seg slot %d at %.2f %.2f %.2f s %.2f %.2f soot %.4f dust %.4f%n", kk, slot, x, y, z, sh, sv, soot, dust);
                        real.segment(x, y, z, ax, ay, az, sh, sv, soot, dust, water, r, g, b, kelvin, rise);
                    }
                    @Override public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double taper, double soot,
                                                  double dust, double water, float r, float g, float b, double kelvin, double rise) {
                        if (Math.abs(x - 11.7) < 3 && Math.abs(y - 16.9) < 4 && Math.abs(z - 7.9) < 3)
                            System.out.printf(Locale.ROOT, "EMIT %d segt slot %d at %.2f %.2f %.2f s %.2f %.2f soot %.4f dust %.4f%n", kk, slot, x, y, z, sh, sv, soot, dust);
                        real.segment(x, y, z, ax, ay, az, sh, sv, taper, soot, dust, water, r, g, b, kelvin, rise);
                    }
                    @Override public void tube(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                                               double shb, double svb, double sootB, double dustB, float r, float g, float b, double kelvin, double rise, double sigma0) {
                        real.tube(ax, ay, az, sha, sva, sootA, dustA, bx, by, bz, shb, svb, sootB, dustB, r, g, b, kelvin, rise, sigma0);
                    }
                });
                SmokePuffs.flush();
                images.add(WaterMistSwitchTest.opacity(out, alpha));
                double v = meanVeil(out);
                if (DEBUG && k >= TRACE_FROM && k <= TRACE_TO) System.out.printf(Locale.ROOT, "FR snapped %d made %d leaving %d | %d veil mean %.3f max %.3f quads %d level %d fill %.2f floor %.2f fit in %d wait %d out %d forced %d veils %s%n", SmokePuffs.LAST_COUNTS.snapped, SmokePuffs.LAST_COUNTS.made, SmokePuffs.LAST_COUNTS.leaving, k, v, out.veiled(), out.quads.size(),
                        SmokePuffs.lastLevel(), SmokePuffs.lastFill(), SmokePuffs.lastFloor(), SmokePuffs.LAST_COUNTS.fitIn, SmokePuffs.LAST_COUNTS.fitWaiting, SmokePuffs.LAST_COUNTS.fitOut, SmokePuffs.LAST_COUNTS.fitForced, SmokePuffs.lastVeilGaussians());
                veils.add(v);
                if (k > 60) maxFill = Math.max(maxFill, SmokePuffs.lastFill());
                veil = Math.max(veil, v);
                veilStep = Math.max(veilStep, Math.abs(v - lastVeil));
                lastVeil = v;
            }
        } finally {
            SmokePuffs.budget = SmokePuffs.FILL_BUDGET;
            SmokePuffs.resetBudget();
            FarFlightView.reset();
        }
        for (int k = 1; k + 1 < images.size(); k++) {
            float[] a = images.get(k - 1), b = images.get(k), c = images.get(k + 1);
            int pops = 0, smoke = 0;
            for (int i = 0; i < b.length; i++) {
                if (Math.max(a[i], Math.max(b[i], c[i])) > 0.05) smoke++;
                if (Math.abs(b[i] - 0.5 * (a[i] + c[i])) > 0.1) pops++;
            }
            double share = pops / (double) Math.max(smoke, 1);
            if (DEBUG && share > 0.015 && k > 60)
                System.out.printf(Locale.ROOT, "DBG frame %d at %.3f s: pops %.4f veil %.3f -> %.3f -> %.3f%n", k, k / 60.0, share, veils.get(k - 1),
                        veils.get(k), veils.get(k + 1));
            if (k > 60) worst = Math.max(worst, share);
        }
        return new double[]{worst, veil, veilStep};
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
                maxFill = 0;
                double[] r = across(p[0], p[1], new Vector3f(1, -0.1f, 0.2f), budget, 8);
                System.out.printf(Locale.ROOT, "ENGULF strike %.0f,%.0f budget %.1f: pops %.4f veil %.3f step %.3f fill %.2f%n", p[0], p[1], budget, r[0], r[1], r[2], maxFill);
                if (budget == SmokePuffs.FILL_BUDGET) assertTrue(r[2] < 0.1, String.format(Locale.ROOT, "mean veil stepped by %.3f in one frame", r[2]));
            }
        }
    }
}
