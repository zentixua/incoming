package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How the detail renews itself ({@link MatterPicture#life}, {@link MatterPicture#shown}): sooner in a violent flow, and never all at once. */
class MatterLifeTest {
    /** A cloud that only rises keeps its face; what deforms fast is renewed before it is hair. Nothing leaps between: a fire at some limit would flicker. */
    @Test
    void aFlowThatDeformsShortensTheLife() {
        assertEquals(3.2, MatterPicture.life(0, 0)); assertEquals(3.2, MatterPicture.life(8, 0));      // mist alone
        assertEquals(.4, MatterPicture.life(16, 9)); assertEquals(.4, MatterPicture.life(31, 12)); assertEquals(.4, MatterPicture.life(500, 1));
        assertTrue(MatterPicture.life(15, 40) >= 1.1);
        for (double v = 0; v < 40; v += .05) { double a = MatterPicture.life(v, 9), b = MatterPicture.life(v + .05, 9); assertTrue(b <= a && b > .9 * a, "at " + v); }
    }

    /** At any life and any frame rate a half ends with a step, its turn is over by the step before, and no frame turns more than its share of what is left. */
    @Test
    void theTurnIsOverBeforeAPhaseBeginsAgain() {
        for (double by = .003; by <= 1. / 6 + 1e-9; by += .0011) {
            double lives = 0, was = 1;
            for (int step = 0; step < 900; step++) {
                double to = MatterPicture.after(lives, by, by), end = MatterPicture.shown(lives, by, by); boolean ends = Math.floor(2 * to) != Math.floor(2 * lives);
                assertTrue(to > lives && to <= lives + by + 1e-9);
                if (ends) { assertEquals(Math.rint(2 * to), 2 * to); assertEquals(Math.rint(end), MatterPicture.shown(lives, by, 0), 1e-4, "a phase that begins again was seen, by " + by); }
                for (int f = 0; f <= 4; f++) { double s = MatterPicture.shown(lives, by, by * f / 4); assertTrue(s >= 0 && s <= 1 && Math.abs(s - was) <= .5 * by / (1 - 2 * by) + 1e-4, "a leap by " + by); was = s; }
                lives = to;
            }
        }
    }

    /** Parts of a step may be of any length after one another: none makes a phase begin again that is still seen, and the clock always goes on. */
    @Test
    void unequalStepsWaitForTheTurn() {
        java.util.Random r = new java.util.Random(5); double lives = 0, last = .1; int ends = 0;
        for (int step = 0; step < 20000; step++) {
            double by = r.nextInt(3) == 0 ? 1. / 6 : .004 + .1 * r.nextDouble(), to = MatterPicture.after(lives, last, by), was = MatterPicture.shown(lives, last, 0);
            assertTrue(to >= lives && to <= lives + by + 1e-9);
            if (Math.floor(2 * to + 1e-9) != Math.floor(2 * lives + 1e-9)) { ends++; assertEquals(Math.rint(was), was, 1e-4); }
            lives = to; last = by;
        }
        assertTrue(ends > 1000);
    }
}
