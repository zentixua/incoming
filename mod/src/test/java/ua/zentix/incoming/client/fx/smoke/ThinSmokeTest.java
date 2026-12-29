package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.model.DustModel;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ThinSmokeTest {
    private static ThinSmoke.Source source(boolean draws, boolean ended) {
        return new ThinSmoke.Source() {
            @Override public boolean lines(double seconds, ThinSmoke.Lines out) { return draws; }
            @Override public boolean ended() { return ended; }
            @Override public long seed() { return 0; }
        };
    }

    @Test
    void exhaustedSourcesLeave() {
        ThinSmoke.reset();
        try {
            ThinSmoke.add(source(false, false)); ThinSmoke.add(source(true, true)); ThinSmoke.add(source(true, false));
            ThinSmoke.each(s -> s.lines(0, null));
            assertEquals(2, ThinSmoke.sources());
            ThinSmoke.tick();
            assertEquals(1, ThinSmoke.sources(), "without frames too");
        } finally {
            ThinSmoke.reset();
        }
    }

    /** Dust weakening after delta-Eddington: white (ω = 1) K_MIX·(1 − f), black K_MIX, f = 0.36. */
    @Test
    void dustExtinctionIsDeltaScaled() {
        double k = DustModel.K_MIX;
        assertEquals(k * 0.64, SmokeOptics.dustK(1, 1, 1), 1e-5 * k);
        assertEquals(k, SmokeOptics.dustK(0, 0, 0), 1e-9 * k);
        float w = (float) (0.64 * 0.9 / (1 - 0.36 * 0.9));
        assertEquals(k * (1 - 0.9 * 0.36), SmokeOptics.dustK(w, w, w), 1e-5 * k);
    }
}
