package ua.zentix.incoming.client.matter.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MushroomTest {
    /** A cap of a few cells is a box, one of very many falls apart; at every yield and map scale it is as many of its cells across. */
    @Test
    void capIsAsManyCellsAcrossWhileItGrows() {
        for (double kt : new double[]{.1, 1, 15, 100, 1000}) for (double scale : new double[]{.1, 1}) {
            var cap = Mushroom.cap(kt, 0, true, scale, 1 / scale, 4, 0); var cell = Mushroom.cell(kt, 0, true, scale);
            double young = cap.apply(5 * scale).radius(); assertEquals(young / 10, cell.applyAsDouble(young), 1e-9);
            assertTrue(cell.applyAsDouble(1e6) < young / 2, "the grown cap keeps cells of the ball's size");
        }
    }
}
