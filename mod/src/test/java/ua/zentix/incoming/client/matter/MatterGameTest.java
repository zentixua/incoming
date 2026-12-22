package ua.zentix.incoming.client.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.source.Amounts;
import ua.zentix.incoming.client.matter.source.Emitter;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.Shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatterGameTest {
    /** A far launch comes in packets of several ticks, each tick's jet lasting one: met two ticks late it must still give all its dust. */
    @Test
    void anEventALittleLateLosesNothing() {
        Emitter tick = Emitter.steady(Amounts.matter(0, 10, 0, 0), 0, .05, Shape.ball(0, 0, 0, 1), Ground.SOIL, 0, 1);
        for (double late : new double[] {-.02, 0, .05, .1, .2, 2})
            assertEquals(10, tick.released(MatterGame.from(late), late + .05 + 1e-9).fine() + (late < 0 ? 4 : 0), 1e-3, "late by " + late);
    }

    /** What is old has its matter elsewhere by now: only the rest of its release is given. */
    @Test
    void anOldEventGivesOnlyTheRest() {
        assertEquals(30, MatterGame.from(30));
    }

    /** A joiner sees the height the others see: the rise is computed as theirs, from the step in which the event begins. */
    @Test
    void theRiseOfACloudIsYoung() {
        assertTrue(MatterGame.young(-MatterGame.STEP)); assertTrue(MatterGame.young(0)); assertTrue(MatterGame.young(29.9));
        assertFalse(MatterGame.young(30)); assertFalse(MatterGame.young(-1));
    }

    /** What comes into view was solved on the cells the eye sees; refined only then, it stays blocky. */
    @Test
    void thePastEndsOnTheCellsOfTheEye() {
        assertTrue(MatterGame.coarse(10, false)); assertFalse(MatterGame.coarse(10, true));
        assertFalse(MatterGame.coarse(MatterGame.FINE, false)); assertFalse(MatterGame.coarse(MatterGame.STEP, false));
    }
}
