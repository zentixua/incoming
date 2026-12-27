package ua.zentix.base.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The wave in air against published values for 1 kg of TNT (Kinney and Graham, free air). */
class ShockTest {
    @Test
    void peakFollowsKinneyAndGraham() {
        // side-on peak over ambient at Z = 1, 2, 5, 10 m/kg^(1/3): about 9.5, 2.0, 0.3, 0.1
        double[][] table = {{1, 9.5}, {2, 2.0}, {5, .29}, {10, .1}};
        for (double[] row : table) assertEquals(row[1], Shock.peak(row[0], 1) / Shock.P0, row[1] * .15, "at " + row[0] + " m");
    }

    @Test
    void sameScaledDistanceSamePeakLongerPush() {
        assertEquals(Shock.peak(2, 1), Shock.peak(20, 1000), 1);
        assertEquals(10, Shock.impulse(20, 1000) / Shock.impulse(2, 1), 1e-6);
        assertEquals(10, Shock.phase(20, 1000) / Shock.phase(2, 1), 1e-6);
    }

    @Test
    void wallDoublesWeakWaveAndMoreThanDoublesStrong() {
        assertEquals(2, Shock.reflected(100) / 100, .01);
        assertTrue(Shock.reflected(10 * Shock.P0) > 5 * 10 * Shock.P0 && Shock.reflected(1e9) < 8.01e9);
    }

    @Test
    void frontIsAheadOfSoundAndSlowsToIt() {
        float[] t = Shock.arrival(100, 1);
        for (int i = 1; i < t.length; i++) assertTrue(t[i] > t[i - 1] && t[i] <= i / Shock.SOUND + 1e-3, "at " + i);
        assertEquals(1 / Shock.SOUND, t[100] - t[99], 1e-4);
    }
}
