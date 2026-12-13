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
}
