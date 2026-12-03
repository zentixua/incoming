package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * hero.glsl heroMarch with few samples, its transmittance loop over a Gaussian crossing (a capsule of optical depth T across,
 * its box at 3σ), averaged over the pixel jitter: the adaptive march (a jittered step in, steps of optical depth 0.5) drew a
 * 0.67-τ capsule at 0.50 and a 3-τ one at 1.7 with three samples; stratified over the whole crossing, the law's opacity.
 */
class HeroMarchTest {
    static final int JITTERS = 4096;

    static double rho(double t, double peak) {
        return peak * Math.exp(-t * t / 2);
    }

    /** Transmittance of hero.glsl's adaptive march (σ = 1, box ±reach). */
    static double adaptive(double tau, int steps, double jitter) {
        double peak = tau / Math.sqrt(2 * Math.PI), ta = -3, tb = 3, base = (tb - ta) / Math.min(40, 0.65 * steps), t = ta + jitter * base, tr = 1;
        for (int samples = 0; samples < steps && t < tb && tr >= 0.01; samples++) {
            double r = rho(t, peak), ds = r > 1e-6 ? Math.clamp(0.5 / r, 0.2 * base, base) : 0.5 * base;
            ds = Math.min(ds, tb - t);
            tr *= Math.exp(-r * ds);
            t += ds;
        }
        return tr;
    }

    /** Transmittance of hero.glsl's stratified march: what is left in equal cells, one sample at the jitter in each. */
    static double stratified(double tau, int steps, double jitter) {
        double peak = tau / Math.sqrt(2 * Math.PI), ta = -3, tb = 3, t = ta, tr = 1;
        for (int samples = 0; samples < steps && t < tb && tr >= 0.01; samples++) {
            double cell = (tb - t) / (steps - samples);
            tr *= Math.exp(-rho(t + jitter * cell, peak) * cell);
            t += cell;
        }
        return tr;
    }

    static double opacity(boolean strat, double tau, int steps) {
        double sum = 0;
        for (int i = 0; i < JITTERS; i++) {
            double j = (i + 0.5) / JITTERS;
            sum += strat ? stratified(tau, steps, j) : adaptive(tau, steps, j);
        }
        return 1 - sum / JITTERS;
    }

    @Test
    void fewSamplesDrawTheCrossingsOpacity() {
        for (double tau : new double[]{0.3, 0.67, 1.5, 3}) {
            double law = 1 - Math.exp(-tau);
            for (int steps : new int[]{2, 3}) {
                double old = opacity(false, tau, steps), now = opacity(true, tau, steps);
                System.out.printf(Locale.ROOT, "tau %.2f, %d samples: law %.3f adaptive %.3f stratified %.3f%n", tau, steps, law, old, now);
                assertEquals(law, now, 0.03 * law + 0.005, "stratified, tau " + tau + ", " + steps + " samples");
            }
        }
        // the adaptive march's loss with three samples (the shader comment's numbers)
        assertTrue(opacity(false, 0.67, 3) < 0.41, "adaptive 0.67");
        assertTrue(opacity(false, 3, 3) < 0.83, "adaptive 3");
    }
}
