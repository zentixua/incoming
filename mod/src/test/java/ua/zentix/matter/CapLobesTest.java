package ua.zentix.matter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.DoubleFunction;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.zentix.incoming.client.matter.source.Mushroom;
import ua.zentix.matter.source.Shape;

/** What breaks up a burst's cap: great lobes on the burning ball, eddies in the grown cap. */
class CapLobesTest {
    /** The air's own temperature that a cap still shows fire at in more than its cracks, K. */
    private static final float BURNS = 1700;

    @ParameterizedTest
    @CsvSource({"1, 0", "11, 152", "15, 0", "15, 160", "100, 0", "100, 280", "1000, 0", "1000, 600"})
    void aCapIsNeverLeftSmooth(double kt, double hob) {
        DoubleFunction<Shape> cap = Mushroom.cap(kt, hob, hob == 0, 1, 1, -3.2, -2.3); double most = 0, before = 0;
        for (double t = .1; t < 120; t += .1) {
            double risen = MatterEngine.risen(cap, t), lobes = MatterEngine.lobes(cap, t), swirl = MatterEngine.swirl(risen); most = Math.max(most, lobes);
            if (risen > 1) assertTrue(lobes + swirl > .35, "with neither it draws itself round: " + lobes + " and " + swirl + " at " + t + " s");
            assertTrue(lobes + swirl < 1.2, "the eddies take the place of the great lobes, they do not come on top of them, at " + t + " s");
            assertTrue(swirl >= before && swirl - before < .2, "they come smoothly and stay, at " + t + " s"); before = swirl;
        }
        assertTrue(most > .95, "the burning ball has the great ones whole"); assertEquals(1, before, 1e-6, "the eddies are whole at the end");
    }

    @ParameterizedTest
    @CsvSource({"1, 0", "11, 152", "15, 0", "15, 160", "100, 0", "100, 280", "1000, 0", "1000, 600"})
    void theFireIsOutBeforeTheEddiesComeAndTheStemIsDrawnOut(double kt, double hob) {
        boolean surface = hob == 0; DoubleFunction<Shape> cap = Mushroom.cap(kt, hob, surface, 1, 1, -3.2, -2.3); double out = 0;
        for (double t = .1; t < 120; t += .1) {
            float[] hot = Mushroom.hot(t, kt, surface, 1, 1, cap); if (hot.length > 0) out = t;
            if (hot.length > 0 && hot[4] > BURNS) assertEquals(0, Mushroom.grown(t, kt, surface, 1), 1e-6, "it is not out at " + t + " s");
            if (hot.length > 0 && hot[4] > BURNS) assertEquals(0, MatterEngine.swirl(MatterEngine.risen(cap, t)), .05, "eddies would mix its embers away, at " + t + " s");
        }
        assertTrue(Mushroom.grown(out, kt, surface, 1) > .9, "it is out at " + out + " s"); assertEquals(1, Mushroom.grown(120, kt, surface, 1), 1e-6, "and stays so");
    }
}
