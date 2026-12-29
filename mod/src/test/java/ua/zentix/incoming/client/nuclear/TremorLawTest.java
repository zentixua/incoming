package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.model.GroundTremor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What is heard of the ground: quiet, then the hit in the open; growth to the end in a mine; the straight push the weaker of the two. */
class TremorLawTest {
    /** 15 kt at 1.5 km, 100 kt at 5.5 km, by the game's own arrivals. */
    private static final GroundTremor NEAR = GroundTremor.of(15, 0, 1500, 3.6, 0, false, 5.27, 390, 1), FAR = GroundTremor.of(100, 0, 5500, 1.5, 0, false, 24.39, 350, 1);

    private static double body(GroundTremor g, double t, double open) {
        return TremorLaw.volume(TremorLaw.heard(g, t, open), open) * TremorLaw.breath(g.frontAt() - t, open, TremorLaw.BREATH_BODY);
    }

    @Test
    void nothingBeforeTheGroundMoves() {
        for (GroundTremor g : new GroundTremor[]{NEAR, FAR}) {
            assertEquals(0, TremorLaw.heard(g, g.firstAt() - .01, 1));
            assertTrue(TremorLaw.heard(g, g.firstAt() + .2, 1) > 0);
        }
    }

    @Test
    void theHeightIsJustBeforeTheBreath() {
        for (GroundTremor g : new GroundTremor[]{NEAR, FAR}) {
            double height = body(g, g.frontAt() - TremorLaw.AHEAD, 1), last = 0;
            // it grows to there from the lull after the first push, without a bump
            for (double t = g.frontAt() - 2.5; t <= g.frontAt() - TremorLaw.AHEAD; t += .05) {
                assertTrue(body(g, t, 1) >= last, g + " at " + t + ": " + last + " then " + body(g, t, 1));
                last = body(g, t, 1);
            }
            last = height;
            for (double t = g.frontAt() - TremorLaw.AHEAD; t < g.frontAt(); t += .05) {
                assertTrue(body(g, t, 1) <= last + 1e-9);
                last = body(g, t, 1);
            }
            assertTrue(20 * Math.log10(last / height) < -20, "the body holds its breath");
            // the lowest is still felt
            assertEquals(-TremorLaw.BREATH_LOW, 20 * Math.log10(TremorLaw.breath(.1, 1, TremorLaw.BREATH_LOW)), 1e-9);
        }
    }

    @Test
    void aMineHearsItGrowToTheEndAndRingOn() {
        double last = 0;
        for (double t = NEAR.frontAt() - 2.5; t < NEAR.frontAt(); t += .05) {
            assertTrue(body(NEAR, t, 0) >= last);
            last = body(NEAR, t, 0);
        }
        assertTrue(TremorLaw.heard(NEAR, NEAR.frontAt() + .1, 0) > 0);
        assertEquals(0, TremorLaw.heard(NEAR, NEAR.frontAt() + .1, 1), "in the open the blow is over it");
        assertTrue(TremorLaw.rings(1, 1, 0) > 100 * TremorLaw.rings(1, 1, 1));
    }

    @Test
    void theSecondPushIsTheStronger() {
        GroundTremor deep = GroundTremor.of(15, 0, 1500, 3.6, 20, true, 5.27, 390, 1).shown(2.2);
        assertTrue(deep.frontMps() > deep.firstMps());
        assertTrue(TremorLaw.over(deep.frontMps(), 0) > 1.8 * TremorLaw.push(deep.firstMps()));
        assertEquals(0, TremorLaw.over(deep.frontMps(), 1), "in the open the blow is all that is heard");
        assertTrue(TremorLaw.volume(NEAR.shown(.5).frontMps(), 1) < .3 * TremorLaw.volume(NEAR.shown(2.2).frontMps(), 1), "gentle is softer");
        assertEquals(0, TremorLaw.volume(NEAR.shown(0).frontMps(), 1));
    }

    @Test
    void aMomentIsPassedOnce() {
        assertTrue(TremorLaw.passes(.7, .75, .75));
        assertTrue(TremorLaw.passes(Double.NaN, .8, .75));
        assertFalse(TremorLaw.passes(.75, .8, .75));
        assertFalse(TremorLaw.passes(.7, 1.2, .75), "a show joined in its middle");
        assertFalse(TremorLaw.passes(Double.NaN, .7, .75));
    }
}
