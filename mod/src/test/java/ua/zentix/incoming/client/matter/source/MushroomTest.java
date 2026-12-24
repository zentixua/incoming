package ua.zentix.incoming.client.matter.source;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MushroomTest {
    /** A cap of a few cells is a box, one of very many falls apart: a tenth of the ball, a fifth of the grown cap, at every yield and map scale. */
    @Test
    void capIsAsManyCellsAcrossWhileItGrows() {
        for (double kt : new double[]{.1, 1, 15, 100, 1000}) for (double scale : new double[]{.1, 1}) {
            var cap = Mushroom.cap(kt, 0, true, scale, 1 / scale, 4, 0); var cell = Mushroom.cell(kt, 0, true, scale);
            double young = cap.apply(scale).radius(), grown = cap.apply(60 * scale).radius(); assertEquals(young / 10, cell.applyAsDouble(young), 1e-9);
            assertEquals(grown / 5, cell.applyAsDouble(grown), 1e-9);
        }
    }
}
