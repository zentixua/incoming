package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.WaterBlast;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * fullvol matter rows of a 50 kg water strike seen from a beach eye 7.8 m up inside its mist ring (the rig's street camera): the
 * jets land while the ring gathers, and the capsules must move with that matter frame to frame. Binned by whole clumps, the ring
 * regrouped with the landing jets: a ray's transmittance stepped 0.61 in one frame, back and forth (the rig's street twitch).
 */
class WaterMatterSwitchTest {
    static final double[][] RAYS = {{-1, -0.08, 0}, {-0.7, -0.1, 0.7}, {0, -0.1, 1}, {0.7, -0.12, 0.7}, {1, -0.15, 0}, {-1, 0.05, 0.2}};

    /** Optical depth along a ray from eye e in unit direction d through capsules (12 doubles each, {@link MatterRows#bin}). */
    static double tau(double[] caps, int count, double[] e, double[] d) {
        double sum = 0, ds = 0.25;
        for (double s = 0; s < 250; s += ds) {
            double px = e[0] + d[0] * s, py = e[1] + d[1] * s, pz = e[2] + d[2] * s;
            for (int j = 0; j < count; j++) {
                int o = j * 12;
                double ext = caps[o + 7];
                if (!(ext > 0)) continue;
                double sg = caps[o + 6], ax = caps[o + 3], ay = caps[o + 4], az = caps[o + 5], a = Math.sqrt(ax * ax + ay * ay + az * az);
                double peak = ext / (2 * Math.PI * sg * sg * 2 * a + Math.pow(2 * Math.PI, 1.5) * sg * sg * sg);
                double rx = px - caps[o], ry = py - caps[o + 1], rz = pz - caps[o + 2];
                double u = a > 1e-9 ? Math.clamp((rx * ax + ry * ay + rz * az) / (a * a), -1, 1) : 0;
                double qx = rx - u * ax, qy = ry - u * ay, qz = rz - u * az;
                sum += peak * Math.exp(-(qx * qx + qy * qy + qz * qz) / (2 * sg * sg)) * ds;
            }
        }
        return sum;
    }

    @Test
    void ringAndLandingJetsMoveSmoothly() {
        WaterBlast w = new WaterBlast(50, 0, Double.POSITIVE_INFINITY, CloudModel.Air.STANDARD);
        MatterRows.Capture c = new MatterRows.Capture(MatterRowsTest.source(0));
        double[] bins = new double[10 * 12], eye = {25, 7.8, 0}, prev = new double[RAYS.length];
        double worst = 0, at = 0, lawWorst = 0;
        double[] prevLaw = new double[RAYS.length];
        // 1-12 s at 60 frames/s: the ring forms at ~2.6 s, the last jets land at ~7.4 s
        for (int f = 60; f < 60 * 12; f++) {
            double t = f / 60.0;
            c.begin();
            w.blobs(t, c, 0, 0, 0);
            int nb = MatterRows.ROWS_PER_SOURCE * MatterRows.PER_ROW;
            MatterRows.bin(c, nb, bins, 0);
            for (int r = 0; r < RAYS.length; r++) {
                double[] d = RAYS[r];
                double l = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
                double now = tau(bins, nb, eye, new double[]{d[0] / l, d[1] / l, d[2] / l});
                // the step in transmittance (what the frame shows): |e^-τ1 − e^-τ0|
                double step = Math.abs(Math.exp(-now) - Math.exp(-prev[r]));
                if (f > 60 && step > worst) {
                    worst = step;
                    at = t;
                }
                double law = tau(c.c, c.n, eye, new double[]{d[0] / l, d[1] / l, d[2] / l});
                if (f > 60) lawWorst = Math.max(lawWorst, Math.abs(Math.exp(-law) - Math.exp(-prevLaw[r])));
                prevLaw[r] = law;
                prev[r] = now;
            }
        }
        System.out.printf(Locale.ROOT, "water matter: worst one-frame transmittance step %.4f at %.2f s (the law's own clumps %.4f)%n", worst, at, lawWorst);
        // whole-clump bins stepped a ray's transmittance 0.61 in one frame (5.2 s, jets and ring regrouping); the capsules may
        // step only about as fast as the law's own clumps do when the last jets land (0.14 in a frame at 7.2 s)
        assertTrue(worst < 2 * lawWorst, String.format(Locale.ROOT, "one-frame transmittance step %.3f at %.2f s, the law's %.3f", worst, at, lawWorst));
    }
}
