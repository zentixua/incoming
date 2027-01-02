package ua.zentix.matter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.DoubleFunction;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.zentix.incoming.client.matter.source.Mushroom;
import ua.zentix.matter.source.Shape;

/** What breaks up a burst's cap: great lobes on the burning ball, eddies in the grown cap ({@code Matter.whole} gives them by {@link Mushroom#grown}). */
class CapLobesTest {
    /** The air's own temperature that a cap still shows fire at in more than its cracks, K. */
    private static final float BURNS = 1700;

    @ParameterizedTest
    @CsvSource({"1, 0", "11, 152", "15, 0", "15, 160", "100, 0", "100, 280", "1000, 0", "1000, 600"})
    void theEddiesTakeOverAsTheFireGoesOut(double kt, double hob) {
        boolean surface = hob == 0; DoubleFunction<Shape> cap = Mushroom.cap(kt, hob, surface, 1, 1, -3.2, -2.3); double out = 0, most = 0, before = 0;
        for (double t = .1; t < 120; t += .1) {
            float[] hot = Mushroom.hot(t, kt, surface, 1, 1, cap); double eddies = Mushroom.grown(t, kt, surface, 1), lobes = MatterEngine.great(cap, t, (float) eddies); most = Math.max(most, lobes);
            if (hot.length > 0) out = t;
            if (hot.length > 0 && hot[4] > BURNS) assertEquals(0, eddies, 1e-6, "they would mix its embers away, at " + t + " s");
            assertTrue(lobes + eddies < 1.01, "they take the place of the great lobes, they do not come on top of them, at " + t + " s");
            assertTrue(Math.abs(eddies - before) < .2, "a smooth handover at " + t + " s"); before = eddies;
        }
        assertTrue(most > .95, "the burning ball has the great ones whole");
        assertTrue(Mushroom.grown(out, kt, surface, 1) > .9, "the eddies have come when the fire is out, at " + out + " s");
        assertEquals(1, before, 1e-6, "and stay");
    }
}
