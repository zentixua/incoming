package ua.zentix.fire.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** Flames go on in every frame by just the time that has passed, however even the frames and however old the world. */
class PaceTest {
    private static final long[] AGES = {0, 24_000, 5_000_000, 20_842_100, 2_000_000_000};

    private static void film(long age, double[] frames) {
        Pace pace = new Pace();
        pace.go(Pace.at(age, 0));
        for (int k = 0; k < 2; k++) pace.step();
        double t = 0, was = pace.before() + pace.since();
        for (double frame : frames) {
            t += frame * 20;
            int steps = pace.go(Pace.at(age + (long) t, (float) (t - (long) t)));
            for (; steps > 0; steps--) pace.step();
            double shown = pace.before() + pace.since();
            assertEquals(frame, shown - was, 2e-4, "a world of " + age + " ticks, " + t / 20 + " s on");
            assertTrue(pace.since() >= 0 && pace.since() < Pace.STEP, "carried on by less than a step");
            was = shown;
        }
    }

    private static double[] even(int fps) {
        double[] f = new double[fps * 5];
        java.util.Arrays.fill(f, 1. / fps);
        return f;
    }

    @Test
    void movesInEveryFrame() {
        for (long age : AGES) for (int fps : new int[] {30, 60, 144, 240}) film(age, even(fps));
    }

    @Test
    void movesAlikeAtUnevenFrames() {
        Random r = new Random(7);
        for (long age : AGES) film(age, r.doubles(600, .003, Pace.STEP).toArray());
    }

    @Test
    void letsGoOfWhatALongFrameCannotCatchUpWith() {
        Pace pace = new Pace();
        pace.go(1);
        while (pace.since() > Pace.STEP - 1e-4) pace.step();
        assertEquals(2, pace.go(6));
    }
}
