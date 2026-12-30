package ua.zentix.incoming.client.map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** When the ground under the sight is read, and how long its source is waited for. */
class SightRestTest {
    @Test
    void aSightLedByHandRestsAndASweepDoesNot() {
        SightRest r = new SightRest();
        for (int t = 0; t < 10; t++) r.tick(true, t * 100, 0, 0, false);
        assertFalse(r.resting(), "a sweep");
        // to and fro over the border of two tiles
        for (int t = 0; t < 10; t++) {
            r.tick(true, 64 + (t & 1) * 4 - 2, 0, 0, false);
            if (t > SightRest.RESTS) assertTrue(r.resting(), "tick " + t);
        }
        r.tick(false, 0, 0, 0, false);
        assertFalse(r.resting(), "down");
    }

    /** The source is given up as a whole: where the sight goes meanwhile does not begin the wait anew, or a moving sight would never have its zone. */
    @Test
    void aSilentSourceIsNotWaitedForUntilItAnswers() {
        SightRest r = new SightRest();
        for (int t = 0; t < 500; t++) r.tick(true, t, 0, 0, false);
        assertFalse(r.silent(), "nobody asked it");
        for (int t = 0; t <= SightRest.PATIENCE; t++) r.tick(true, t * 2, 0, 4, false);
        for (int t = 0; t < 500; t++) {
            assertTrue(r.silent());
            r.tick(true, t * 3, 0, 4, t % 80 == 79);
        }
        r.tick(true, 0, 0, 0, true);
        assertFalse(r.silent());
    }
}
