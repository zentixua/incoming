package ua.zentix.incoming.client.fx.smoke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The flipbook's debris trails (DebrisSmoke) and burning-piece chains (Puffs.chain): matter and life of the old look, no steps. */
class DebrisSmokeTest {
    private static final CloudModel.Air CALM = new CloudModel.Air(.01, 0, 0, 0, 3, .5);

    /** Tube pieces a source lays: per piece ends' extinction per metre (soot + dust parts) and length. */
    private static List<double[]> pieces(SmokeGrid.Source s, double seconds) {
        List<double[]> out = new ArrayList<>();
        s.emit(seconds, new SmokeGrid.Sink() {
            @Override
            public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                double water, float r, float g, float b, double kelvin, double rise) {}

            @Override
            public void tube(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                             double shb, double svb, double sootB, double dustB, float r, float g, float b, double kelvin, double rise, double sigma0) {
                double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
                out.add(new double[]{sootA, dustA, sootB, dustB, len, sha, shb});
            }
        });
        return out;
    }

    @Test
    void trailFadesToNothingOverItsLifeAndEnds() {
        DebrisSmoke s = new DebrisSmoke(CALM, 1);
        DebrisSmoke.Style style = new DebrisSmoke.Style(0.3, 1.2, 2.5, 0.55, 0.3, 0.3, 0.6f);
        int k = s.line(style);
        for (int i = 0; i < 20; i++) s.point(k, i, 70, 0, i * 0.05, 1);
        s.close();
        double before = Double.POSITIVE_INFINITY;
        for (double t = 1; t < 3.6; t += 0.05) {
            // opacity across the trail at its densest point: an ageing trail only thins (its matter per metre follows its
            // width at that opacity, the particles' look)
            double tau = 0;
            for (double[] p : pieces(s, t)) {
                double ka = CloudModel.SOOT_K * p[0] + SmokeGrid.dustK(0.6f, 0.6f, 0.6f) * p[1];
                tau = Math.max(tau, ka / (Math.sqrt(2 * Math.PI) * p[5]));
            }
            assertTrue(tau <= before + 1e-9, "t " + t);
            before = tau;
        }
        assertEquals(0, before, 1e-12);
        assertFalse(s.emit(4, new SmokeGrid.Sink() {
            @Override
            public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                double water, float r, float g, float b, double kelvin, double rise) {}
        }));
        assertTrue(s.ended());
    }

    @Test
    void opacityAcrossTheTrailIsTheParticlesOpacity() {
        DebrisSmoke.Style style = new DebrisSmoke.Style(0.3, 1.2, 2.5, 0.55, 0.3, 0.3, 0.6f);
        double sigma = DebrisSmoke.sigma(style, 0), e = DebrisSmoke.extinction(style, 0, 1, sigma);
        // across the axis: optical depth e/(√(2π)σ), opacity 1 − e^(−τ) = the particle's 0.55
        assertEquals(0.55, 1 - Math.exp(-e / (Math.sqrt(2 * Math.PI) * sigma)), 1e-9);
    }

    @Test
    void quietTrailCloses() {
        DebrisSmoke s = new DebrisSmoke(CALM, 2);
        int k = s.line(new DebrisSmoke.Style(0.2, 0.8, 2, 0.35, 0.3, 0, 0.55f));
        s.point(k, 0, 70, 0, 0, 1);
        s.point(k, 1, 70, 0, 0.05, 1);
        // the piece stopped feeding (left tracking): its trail closes by itself and the source ends after the trail's life
        assertTrue(s.emit(0.5, new SmokeGrid.Sink() {
            @Override
            public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                double water, float r, float g, float b, double kelvin, double rise) {}
        }));
        assertFalse(s.emit(3.2, new SmokeGrid.Sink() {
            @Override
            public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                double water, float r, float g, float b, double kelvin, double rise) {}
        }));
    }

    @Test
    void puffChainKeepsThePuffsMatter() {
        Puffs p = new Puffs(CALM, 0.2f, 0.19f, 0.18f, 3).chain();
        double soot = 0;
        for (int i = 0; i < 10; i++) {
            p.add(i * 0.5, 70, 0, i * 0.1, 2e5, 900, 0.5, 1e-3, 0, 0, Double.NaN);
            soot += 1e-3;
        }
        double laid = 0;
        // matter along the chain: per metre at both ends over each piece (trapezoid) — the puffs' soot within a fifth
        // (end puffs lie half on their own piece)
        for (double[] q : pieces(p, 1.0)) laid += 0.5 * (q[0] + q[2]) * q[4];
        assertTrue(laid > 0.6 * soot && laid < 1.2 * soot, "laid " + laid + " of " + soot);
    }
}
