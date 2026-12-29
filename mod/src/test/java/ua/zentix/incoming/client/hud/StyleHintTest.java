package ua.zentix.incoming.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

/** The one line about the style waits for a quiet moment. */
class StyleHintTest {
    /** Ticks from the flash until it is said: the scene lasts {@code scene} ticks, a screen is open until {@code covered}. */
    private static int said(int scene, int covered) {
        var w = new StyleHint.Wait();
        for (int t = 0; t < 10_000; t++) if (w.tick(t < scene, t < scene, t >= covered)) return t;
        return -1;
    }

    @Test
    void aMinuteAfterTheFlashAndTheWaveLongGone() {
        assertEquals(1200, said(300, 0));
        assertEquals(1800 + StyleHint.Wait.QUIET - 1, said(1800, 0), "a late wave first goes by");
        assertEquals(5000, said(300, 5000), "not over a screen");
    }

    @Test
    void aFlashNobodySawSaysNothing() {
        var w = new StyleHint.Wait();
        for (int t = 0; t < 5000; t++) assertFalse(w.tick(t < 300, false, true));
        assertFalse(w.begun());
    }
}
