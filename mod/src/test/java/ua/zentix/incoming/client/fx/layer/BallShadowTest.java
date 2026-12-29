package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** One ray a texel in turn, the rest from the last frames ({@code fx_nuke_shadow}). */
class BallShadowTest {
    @Test
    void aStillBallIsAveragedLongAndAGrowingOneShortly() {
        assertEquals(16, BallShadow.frames(0, 1 / 100.), "all stands still");
        assertEquals(6, BallShadow.frames(0, 1 / 30.), 1e-3, "no longer than a fifth of a second");
        assertEquals(4, BallShadow.frames(0, 1), "but all the places of the disc");
        assertEquals(1, BallShadow.frames(.5, 1 / 100.), "another ball: its past is of no use");
        float before = 16;
        for (double by = 0; by < .2; by += .001) {
            float n = BallShadow.frames(by, 1 / 100.);
            assertTrue(n >= 1 && n <= before, "the faster it changes the shorter");
            before = n;
        }
    }

    /** Every second square rests only while its mean, of half as many answers, still holds all four places of the disc and lasts no longer than it did. */
    @Test
    void squaresRestOnlyWhereTheMeanStaysWhole() {
        assertTrue(BallShadow.rests(0, 1 / 60.) && BallShadow.rests(.005, 1 / 100.), "fast frames, a ball that rises slowly");
        assertFalse(BallShadow.rests(0, 1 / 30.), "slow frames: a broken house would shade on");
        assertFalse(BallShadow.rests(.02, 1 / 100.), "a ball that grows fast");
        for (double dt = .001; dt < .1; dt += .001) for (double by = 0; by < .05; by += .001) if (BallShadow.rests(by, dt)) assertTrue(BallShadow.frames(2 * by, 2 * dt) >= 3.999, by + " " + dt);
        for (int first = 0; first < 2; first++) {
            int asked = 0;
            for (int i = first; i < 8; i += 2) asked |= 1 << BallShadow.RAY[i];
            assertEquals(15, asked, "a square's own frames ask all four");
        }
    }
}
