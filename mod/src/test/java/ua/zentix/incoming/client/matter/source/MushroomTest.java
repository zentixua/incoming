package ua.zentix.incoming.client.matter.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.MatterEngine;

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

    /** The engine turns the ring by the speed the law's cloud rises at: from the ball on, up, with the wind, slower as it nears its height, and none once there. */
    @Test
    void ringTurnsAsFastAsItRises() {
        for (double scale : new double[]{.1, 1}) {
            var cap = Mushroom.cap(15, 0, true, scale, 1 / scale, 4, 0); float[] young = new float[4], late = new float[4], still = new float[4];
            MatterEngine.rolls(cap, 15 * scale, young, 0); MatterEngine.rolls(cap, 120 * scale, late, 0); MatterEngine.rolls(cap, 3000 * scale, still, 0);
            assertTrue(young[1] > 60 && young[1] < 200, "at 15 s " + young[1]); assertTrue(late[1] < young[1] && late[1] > 0, "at 120 s " + late[1]); assertEquals(0, still[1], 1e-6);
            assertTrue(young[0] > 0, "drifts " + young[0]); assertEquals(0, young[2], 1e-6); assertTrue(young[3] > .5 * cap.apply(15 * scale).radius() && young[3] <= 1.01 * cap.apply(15 * scale).radius(), "flat " + young[3]);
        }
    }
}
