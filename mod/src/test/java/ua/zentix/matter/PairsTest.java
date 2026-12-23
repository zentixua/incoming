package ua.zentix.matter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.IntToDoubleFunction;
import org.junit.jupiter.api.Test;

/** The clock of the two solutions the picture lies between ({@link Pairs}): frames as {@code Matter.advance} and {@code MatterDraw.draw} make them. */
class PairsTest {
    /** Most of the picture's share a frame's solution change may move by itself; how late a solution was at worst, s; what one frame took of a step's works at most; when the first was shown, s. All but the last after half a second: a cloud's first solutions are late. */
    private record Seen(double leap, double late, double most, double first) {}

    /** The solver's step is done when the share worked is 1; a frame shows after it worked. */
    private static Seen run(double seconds, IntToDoubleFunction frame, IntToDoubleFunction step) {
        double end = 0, time = 0, from = Double.NaN, to = 0, begun = 0, length = 0, share = 1, leap = 0, late = 0, most = 0, first = -1, pace = frame.applyAsDouble(0); int steps = 0, frames = 0; boolean busy = false;
        for (double t = 0; t < seconds; ) {
            double f = frame.applyAsDouble(frames++), s = step.applyAsDouble(steps); pace += (f - pace) * .1; boolean single = pace < .05;
            if (!single || !busy && time == to) while (Pairs.begins(t, end, s = step.applyAsDouble(steps), single)) { begun = t; end += s; length = s; steps++; busy = true; share = 0; if (single) break; time = end; }
            if (busy) {
                double w = single ? Math.min(Pairs.worked(t, f, begun, end - length), 1) : 1; if (t > .5) most = Math.max(most, w - share); share = w;
                if (share >= 1) { busy = false; time = end; }
            }
            if (!busy && Pairs.due(t, to, time)) {
                // the pair before had come to its later solution, which is the earlier one now
                if (!Double.isNaN(from)) { if (t > .5) late = Math.max(late, t - to); if (t <= to + f) leap = Math.max(leap, 1 - Pairs.share(from, to, t)); }
                if (first < 0) first = t; from = to; to = time;
            }
            t += f;
        }
        return new Seen(leap, late, most, first);
    }

    @Test
    void aSolutionIsThereBeforeItsTime() {
        for (double fps : new double[]{30, 60, 75, 144}) for (double step : new double[]{.05, .1}) {
            Seen s = run(5, i -> 1 / fps, i -> step);
            // the frame that crosses the time takes the next one over: late by less than a frame, and by that only
            assertTrue(s.late < 1 / fps + 1e-6, fps + " fps, step " + step + ": " + s); assertEquals(0, s.leap, 1e-9);
        }
    }

    @Test
    void theFramesShareTheWorks() {
        assertTrue(run(5, i -> 1 / 60., i -> .05).most < .6); assertTrue(run(5, i -> 1 / 144., i -> .05).most < .25);
    }

    /** Sooner than when a solution was shown half a step after its own time. */
    @Test
    void aCloudIsSeenAtOnce() { assertTrue(run(1, i -> 1 / 60., i -> .05).first < .05); }

    @Test
    void stepsOfEveryLengthFollowEachOther() {
        double[] steps = {.05, .025, .025, .1, .05, .1, .025};
        Seen s = run(5, i -> 1 / 60., i -> steps[i % steps.length]); assertEquals(0, s.leap, 1e-9); assertTrue(s.late < .05, s.toString());
    }

    @Test
    void longFramesTakeWholeSteps() {
        for (double fps : new double[]{8, 12, 19}) { Seen s = run(5, i -> 1 / fps, i -> .05); assertEquals(0, s.leap, 1e-9); assertTrue(s.late <= 1 / fps, fps + " fps: " + s); }
    }

    @Test
    void oneLongFrameIsMadeUpFor() {
        Seen s = run(5, i -> i == 100 ? .3 : 1 / 60., i -> .05); assertEquals(0, s.leap, 1e-9);
    }

    @Test
    void theShareGoesFromTheOneToTheOther() {
        assertEquals(1, Pairs.share(Double.NaN, 3, 2)); assertEquals(0, Pairs.share(1, 2, 1)); assertEquals(.5, Pairs.share(1, 2, 1.5), 1e-9); assertEquals(1, Pairs.share(1, 2, 2.3)); assertEquals(1, Pairs.share(2, 2, 2));
        assertTrue(Pairs.due(0, Double.NaN, 0)); assertFalse(Pairs.due(3, 2, 2)); assertFalse(Pairs.due(1.9, 2, 2.05)); assertTrue(Pairs.due(2, 2, 2.05));
    }
}
