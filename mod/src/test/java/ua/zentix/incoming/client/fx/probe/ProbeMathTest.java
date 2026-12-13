package ua.zentix.incoming.client.fx.probe;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProbeMathTest {
    @Test
    void erfMatchesKnownValues() {
        assertEquals(0.5204998778, ProbeMath.erf(0.5), 2e-7);
        assertEquals(0.9953222650, ProbeMath.erf(2), 2e-7);
        assertEquals(-ProbeMath.erf(1.3), ProbeMath.erf(-1.3), 1e-15);
    }

    @Test
    void cellMeansHoldTheWholePuff() {
        double m = 50, sum = 0, w = 2;
        for (int i = -10; i < 10; i++)
            for (int j = -10; j < 10; j++)
                for (int k = -10; k < 10; k++)
                    sum += ProbeMath.cellMean(m, 0.3, 1.1, -0.7, 3, 2, i * w, j * w, k * w, w) * w * w * w;
        assertEquals(m, sum, 1e-5 * m);
    }

    /** Per-slice optical depths along a ray add up to the whole, and each equals a fine numeric integral. */
    @Test
    void sliceIntegralsAreExact() {
        double e = 900, ox = -200, oy = 70, oz = 5, dx = 0.97, dy = 0.05, dz = 0.2;
        double n = Math.sqrt(dx * dx + dy * dy + dz * dz);
        dx /= n; dy /= n; dz /= n;
        double cx = 10, cy = 80, cz = 40, sh = 12, sv = 6;
        double whole = ProbeMath.rayTau(e, ox, oy, oz, dx, dy, dz, cx, cy, cz, sh, sv, 0, 2000), sum = 0;
        double[] edges = {0, 1, 50, 150, 190, 205, 230, 260, 400, 2000};
        for (int s = 0; s + 1 < edges.length; s++) {
            double tau = ProbeMath.rayTau(e, ox, oy, oz, dx, dy, dz, cx, cy, cz, sh, sv, edges[s], edges[s + 1]);
            double num = 0, h = (edges[s + 1] - edges[s]) / 20000;
            for (int i = 0; i < 20000; i++) {
                double t = edges[s] + (i + 0.5) * h;
                num += ProbeMath.density(e, ox + t * dx, oy + t * dy, oz + t * dz, cx, cy, cz, sh, sv) * h;
            }
            assertEquals(num, tau, 1e-5 * Math.max(whole, 1e-9), "slice " + s);
            sum += tau;
        }
        assertEquals(whole, sum, 1e-9 * whole);
    }

    @Test
    void groundImageDoublesAPuffOnTheFloor() {
        double a = ProbeMath.rayTauGround(100, -100, 64, 0, 1, 0, 0, 0, 64, 0, 5, 3, 64, 0, 300);
        double b = ProbeMath.rayTau(100, -100, 64, 0, 1, 0, 0, 0, 64, 0, 5, 3, 0, 300);
        assertEquals(2 * b, a, 1e-12);
    }

    /**
     * A puff's billows (probeBillow: the profile eroded by the noise at u / 4 plus its phase, divided by the keep) carry its
     * extinction at any phase: the integral over the ball stays the Gaussian's within 3 %.
     */
    /**
     * The cap kernel is the young cloud's (HeroShape.BALL_SIGMAS, EDGE, LOBES): its ball plateau at CAP_R sigmas holds a
     * Gaussian's second moment per axis, the unit ball's volume is 4/3 pi less the edge band, and the edge shift's mean keep
     * stays near 1 (a shift, not a thinning) for the ball and the rolled-up ring.
     */
    @Test
    void capKernelHoldsTheGaussiansSecondMoment() {
        double m2 = 0, m0 = 0, dr = 1e-4;
        for (double d = dr / 2; d < 1; d += dr) {
            double w = ProbeMath.capProfile(d) * d * d * dr;
            m0 += w;
            m2 += w * d * d / 3;
        }
        assertEquals(1, ProbeMath.CAP_R * ProbeMath.CAP_R * m2 / m0, 0.01, "<x^2> / sigma^2");
        assertEquals(4 * Math.PI * m0, ProbeMath.capVolume(0), 0.02 * 4 * Math.PI * m0);
        byte[] noise = ProbeMath.noise();
        for (double torus : new double[] {0, 0.8}) {
            double keep = ProbeMath.capKeep(noise, torus);
            assertTrue(keep > 0.95 && keep < 1.1, "keep at torus " + torus + ": " + keep);
        }
    }

    @Test
    void erodedPuffsKeepTheirExtinction() {
        byte[] noise = ProbeMath.noise();
        double keep = ProbeMath.keepBall(noise);
        assertTrue(keep > 0.2 && keep < 0.6, "keep " + keep);
        assertTrue(ProbeMath.keepDisc(noise) > keep, "a disc keeps more than a ball (its edge is a smaller share)");
        double h = 0.25, sumG = 0;
        double[] phases = {0, 0.3, 0.61, 0.97};
        double[] sums = new double[phases.length];
        for (double x = -4.5; x < 4.5; x += h)
            for (double y = -4.5; y < 4.5; y += h)
                for (double z = -4.5; z < 4.5; z += h) {
                    double g = Math.exp(-0.5 * (x * x + y * y + z * z));
                    sumG += g;
                    for (int k = 0; k < phases.length; k++) {
                        double ph = phases[k];
                        double n = sample(noise, x * 0.25 + ph * 7.31, y * 0.25 + ph * 3.17, z * 0.25 + ph * 5.71);
                        sums[k] += ProbeMath.erode(g, n, ProbeMath.ERODE) / keep;
                    }
                }
        for (int k = 0; k < phases.length; k++) assertEquals(1, sums[k] / sumG, 0.03, "phase " + phases[k]);
    }

    /** GL_REPEAT, GL_LINEAR read of the R8 noise at texture coordinates (x, y, z). */
    private static double sample(byte[] t, double x, double y, double z) {
        int n = ProbeMath.NOISE_N;
        x = x * n - 0.5;
        y = y * n - 0.5;
        z = z * n - 0.5;
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        double fx = x - ix, fy = y - iy, fz = z - iz, v = 0;
        for (int c = 0; c < 8; c++) {
            int dx = c & 1, dy = (c >> 1) & 1, dz = (c >> 2) & 1;
            double w = (dx == 0 ? 1 - fx : fx) * (dy == 0 ? 1 - fy : fy) * (dz == 0 ? 1 - fz : fz);
            v += w * (t[(Math.floorMod(iz + dz, n) * n + Math.floorMod(iy + dy, n)) * n + Math.floorMod(ix + dx, n)] & 0xFF) / 255.0;
        }
        return v;
    }
}
