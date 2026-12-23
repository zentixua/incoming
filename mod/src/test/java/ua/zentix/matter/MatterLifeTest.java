package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How the detail renews itself ({@link MatterPicture#life}, {@link MatterPicture#turned}): sooner in a violent flow, and never all at once. */
class MatterLifeTest {
    /** A cloud that only rises keeps its face; what deforms fast is renewed before it is hair. Nothing leaps between: a fire at some limit would flicker. */
    @Test
    void aFlowThatDeformsShortensTheLife() {
        assertEquals(3.2, MatterPicture.life(0, 0)); assertEquals(3.2, MatterPicture.life(8, 0));      // mist alone
        assertEquals(.4, MatterPicture.life(16, 9)); assertEquals(.4, MatterPicture.life(31, 12)); assertEquals(.4, MatterPicture.life(500, 1));
        assertTrue(MatterPicture.life(15, 40) >= 1.1);
        for (double v = 0; v < 40; v += .05) { double a = MatterPicture.life(v, 9), b = MatterPicture.life(v + .05, 9); assertTrue(b <= a && b > .9 * a, "at " + v); }
    }

    /** Between two solutions the share goes on with the clock, down and up, and stops where the next half begins: that one needs new coordinates. */
    @Test
    void theTurnGoesOnBetweenSolutions() {
        assertEquals(-.2, MatterPicture.turned(3, .1), 1e-9); assertEquals(.2, MatterPicture.turned(3.5, .1), 1e-9);
        assertEquals(-.1, MatterPicture.turned(7.45, .3), 1e-9); assertEquals(.1, MatterPicture.turned(7.95, .3), 1e-9);
        for (double n = 0; n < 2; n += .01) { double late = Math.abs(2 * (n % 1) - 1) + MatterPicture.turned(n, .07); assertTrue(late > -1e-9 && late < 1 + 1e-9, "at " + n); }
    }
}
