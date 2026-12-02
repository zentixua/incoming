package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Cloud sources: an exhausted source leaves; dust extinction after delta-Eddington. */
class SmokeGridTest {
    /** A source whose emit reports it exhausted leaves the list; a living one stays. */
    @Test
    void exhaustedSourcesLeave() {
        SmokeGrid.reset();
        try {
            SmokeGrid.add((t, out) -> false);
            SmokeGrid.add((t, out) -> true);
            SmokeGrid.quads(s -> s.emit(0, (x, y, z, ax, ay, az, sh, sv, soot, dust, water, r, g, b, k, rise) -> {}));
            assertEquals(1, SmokeGrid.sources());
        } finally {
            SmokeGrid.reset();
        }
    }

    /** Dust weakening after delta Eddington: white (ω = 1) - K_MIX (1 − f), black - K_MIX. */
    @Test
    void dustExtinctionIsDeltaScaled() {
        double k = ua.zentix.incoming.nuclear.model.DustModel.K_MIX;
        assertEquals(k * (1 - SmokeGrid.DUST_F), SmokeGrid.dustK(1, 1, 1), 1e-9 * k);
        assertEquals(k, SmokeGrid.dustK(0, 0, 0), 1e-9 * k);
        // reversing ω' → ω: ω = 0,9 gives ω' = 0,64·0,9/(1 − 0,324)
        float wp = (float) (0.64 * 0.9 / (1 - 0.36 * 0.9));
        assertEquals(k * (1 - 0.9 * 0.36), SmokeGrid.dustK(wp, wp, wp), 1e-5 * k);
    }
}
