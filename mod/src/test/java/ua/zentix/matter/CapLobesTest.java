package ua.zentix.matter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.DoubleFunction;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.source.Mushroom;
import ua.zentix.matter.source.Shape;

/** The lobes that a burst's cap is moved by: great ones on the burning ball, small ones on the grown cap. */
class CapLobesTest {
    private static final DoubleFunction<Shape> CAP = Mushroom.cap(15, 0, true, 1, 1, -3.2, -2.3);

    @Test
    void theSmallTakeOverOnceTheFireIsOut() {
        assertTrue(MatterEngine.lobes(CAP, 5.5) > .95, "the burning ball has the great ones whole");
        for (double t = 0; t <= 8.5; t += .5) assertEquals(0, MatterEngine.small(CAP, t), 1e-6, "no small one on the fire at " + t);
        for (double t = 13; t <= 40; t++) { assertEquals(1, MatterEngine.small(CAP, t), 1e-6, "small ones to the end, at " + t); assertEquals(0, MatterEngine.lobes(CAP, t), 1e-6, "no great one at " + t); }
        for (double t = 5; t < 20; t += .1) assertTrue(Math.abs(MatterEngine.small(CAP, t + .1) - MatterEngine.small(CAP, t)) < .1, "a smooth handover at " + t);
    }
}
