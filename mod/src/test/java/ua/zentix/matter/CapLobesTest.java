package ua.zentix.matter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.DoubleFunction;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.zentix.incoming.client.matter.source.Mushroom;
import ua.zentix.matter.source.Shape;

/** The lobes that a burst's cap is moved by: great ones on the burning ball, small ones on the grown cap. */
class CapLobesTest {
    /** The air's own temperature that a cap still shows fire at in more than its cracks, K. */
    private static final float BURNS = 1700;

    @ParameterizedTest
    @CsvSource({"1, 0", "11, 152", "15, 0", "15, 160", "100, 0", "100, 280", "1000, 0", "1000, 600"})
    void theSmallTakeOverAsTheFireGoesOut(double kt, double hob) {
        boolean surface = hob == 0; DoubleFunction<Shape> cap = Mushroom.cap(kt, hob, surface, 1, 1, -3.2, -2.3); double out = 0, most = 0;
        for (double t = .1; t < 120; t += .1) {
            float[] hot = Mushroom.hot(t, kt, surface, 1, 1, cap); double small = Mushroom.grown(t, kt, surface, 1); most = Math.max(most, MatterEngine.lobes(cap, t));
            if (hot.length > 0) out = t;
            if (hot.length > 0 && hot[4] > BURNS) assertEquals(0, small, 1e-6, "no small one on the fire at " + t + " s");
            assertTrue(MatterEngine.great(cap, t, (float) small) + small < 1.01, "the small ones take the place of the great, they do not come on top of them, at " + t + " s");
            assertTrue(Math.abs(small - Mushroom.grown(t - .1, kt, surface, 1)) < .2, "a smooth handover at " + t + " s");
        }
        assertTrue(most > .95, "the burning ball has the great ones whole");
        assertTrue(Mushroom.grown(out, kt, surface, 1) > .9, "the small ones have come when the fire is out, at " + out + " s");
        assertEquals(1, Mushroom.grown(120, kt, surface, 1), 1e-6, "and stay");
    }
}
