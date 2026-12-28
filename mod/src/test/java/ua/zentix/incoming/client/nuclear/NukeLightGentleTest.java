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

    /** Land {@code near} times brighter lit than the eye's place, on screen, in the balls' light alone: {@code ballGentle}'s law. */
    private static double land(double fire, double near) {
        double l = fire * near * NukeLight.frameExposure(), c = NukeLight.ceiling();
        return Math.pow(c > 0 ? l / Math.sqrt(1 + l * l / (c * c)) : l, 1 / 2.2);
    }

    /** One frame; {@code seen}: share of the light that reaches the eye. */
    private static void frame(double t, double ambient, double fire, double seen) {
        NukeLight.unhidden = fire;
        NukeLight.update(100 + t, ambient, fire * seen);
    }

    private static void start(double setting, double ambient) {
        NukeLight.reset();
        NukeLight.update(100, ambient, 0);
        NukeLight.setting = setting;
    }

    /** At the eye's place and beside the ball, seen or from a dark room, by night and by day. */
    @Test void itRisesOverHalfASecondAndIsNeverWhite() {
        start(1, NIGHT);
        frame(0.1, NIGHT, light(0.1), 1);
        assertTrue(land(light(0.1), 1) > 1.5, "with the flash on a night is white at once");
        for (double ambient : new double[]{NIGHT, 1}) for (double near : new double[]{1, 100}) for (double seen : new double[]{1, 0.001, 0}) {
            start(0, ambient);
            double before = 0;
            for (double t = DT; t < 1; t += DT) {
                frame(t, ambient, light(t), seen);
                double now = land(light(t), near);
                assertTrue(now <= t / NukeLight.GENTLE_S + 0.04 && now < 0.8, "at " + t + " s " + now + ", near " + near + ", seen " + seen);
                if (t < 0.5) assertTrue(now >= before - 0.01, "it rises without a dip at " + t + " s: " + before + " to " + now);
                before = now;
            }
            assertTrue(before > 0.55, "then the light is there: " + before);
        }
    }

    /** A trunk or a door frame passes before the ball: the land does not blink. */
    @Test void aBallHiddenForAMomentIsNoBlink() {
        for (double ambient : new double[]{NIGHT, 1}) for (double seen : new double[]{0.05, 0}) {
            start(0, ambient);
            double before = 0;
            for (int i = 1; i < 90; i++) {
                double t = i * DT;
                frame(t, ambient, 100, i >= 60 && i < 63 ? seen : 1);
                double now = land(100, 20);
                if (i > 40) assertEquals(before, now, 0.03, "at " + t);
                before = now;
            }
        }
    }

    /** A second burst beside a first that still shines lights the land further: no dark, no white. */
    @Test void aSecondBurstIsNoFlash() {
        start(0, NIGHT);
        double before = 0;
        for (double t = DT; t < 5; t += DT) {
            double fire = 20 + light(t - 3);
            frame(t, NIGHT, fire, 1);
            double now = land(fire, 1);
            assertTrue(now >= before - 0.01 && now < 0.8, "from " + before + " to " + now + " at " + t);
            before = now;
        }
    }

    @Test void theCeilingIsOnlyForAFlashSwitchedOff() {
        for (double k : new double[]{0.05, 0.3, 1}) { NukeLight.setting = k; assertEquals(0, NukeLight.ceiling()); }
        start(0, NIGHT);
        for (double t = DT; t < 1; t += DT) frame(t, NIGHT, 100, 1);
        assertTrue(NukeLight.ceiling() > 0.4 && Math.pow(NukeLight.ceiling(), 1 / 2.2) < 0.8, "well under white on screen");
    }
}
