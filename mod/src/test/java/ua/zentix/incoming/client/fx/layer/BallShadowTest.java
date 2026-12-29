package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
}
