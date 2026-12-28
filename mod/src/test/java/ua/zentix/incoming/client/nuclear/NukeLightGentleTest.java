package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The balls' light on the world for a player who switched the flash off ({@code flash} 0): it rises over half a second and is never white, at night above all. */
class NukeLightGentleTest {
    private static final double DT = 1 / 60.0, NIGHT = 0.05;

    @AfterEach void clean() { NukeLight.reset(); }

    /** About 15 kt at 2 km, noon whites at the eye t s after the burst. */
    private static double light(double t) { return t <= 0 ? 0 : 1000 * Math.min(1, t / 0.13) * Math.exp(-3 * Math.max(0, t - 0.13)); }

    /** Screen level of a white wall at the eye in the balls' light alone t s after the burst. */
    private static double wall(double setting, double ambient, double t) {
        NukeLight.reset();
        NukeLight.update(100, ambient, 0);
        NukeLight.setting = setting;
        for (double at = DT; at <= t + 1e-9; at += DT) NukeLight.update(100 + at, ambient, light(at));
        return Math.pow(light(t) * NukeLight.frameExposure(), 1 / 2.2);
    }

    @Test void aNightRisesOverHalfASecond() {
        assertTrue(wall(1, NIGHT, 0.1) > 1.5, "with the flash on a night is white at once");
        double before = 0;
        for (double t = DT; t < 0.5; t += DT) {
            double now = wall(0, NIGHT, t);
            assertTrue(now <= t / NukeLight.GENTLE_S + 0.04, "at " + t + " s " + now);
            assertTrue(now >= before - 1e-9, "it rises without a dip");
            before = now;
        }
        assertTrue(wall(0, NIGHT, 0.6) > 0.9, "then the light is there");
    }

    /** Two bursts: the second one's light is no jump either. */
    @Test void aSecondBurstIsNoJump() {
        NukeLight.reset();
        NukeLight.update(100, NIGHT, 0);
        NukeLight.setting = 0;
        double before = 0;
        for (double t = DT; t < 5; t += DT) {
            double fire = light(t) + light(t - 3);
            NukeLight.update(100 + t, NIGHT, fire);
            double now = Math.pow(fire * NukeLight.frameExposure(), 1 / 2.2);
            assertTrue(now - before <= DT / NukeLight.GENTLE_S + 1e-6, "a jump of " + (now - before) + " at " + t);
            before = now;
        }
    }

    @Test void theCeilingIsOnlyForAFlashSwitchedOff() {
        for (double k : new double[]{0.05, 0.3, 1}) { NukeLight.setting = k; assertEquals(0, NukeLight.ceiling()); }
        NukeLight.setting = 0;
        assertTrue(NukeLight.ceiling() > 0 && Math.pow(NukeLight.ceiling(), 1 / 2.2) < 0.8, "well under white on screen");
    }
}
