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
        assertTrue(MatterGame.young(-MatterGame.STEP)); assertTrue(MatterGame.young(0)); assertTrue(MatterGame.young(89.9));
        assertFalse(MatterGame.young(90)); assertFalse(MatterGame.young(-1));
    }

    /** On a slow card fine steps would take longer than the time they catch up: the cloud would never be shown. */
    @Test
    void aSlowCardGivesUpFineStepsOfThePast() {
        assertTrue(MatterGame.keepsUp(2.9, 0)); assertFalse(MatterGame.keepsUp(3.1, 6));
        assertTrue(MatterGame.keepsUp(5, 16)); assertFalse(MatterGame.keepsUp(11, 1000));
        assertFalse(MatterGame.hopeless(29, 0)); assertTrue(MatterGame.hopeless(31, 31)); assertFalse(MatterGame.hopeless(40, 400));
    }

    /** A frame of the past stays well under the 250 ms at which the graphics watch would coarsen the matter for the session. */
    @Test
    void aFrameOfThePastTakesTheStepsTheCardManages() {
        // the card's answer comes three frames late
        for (double step : new double[] {5, 13, 33, 66}) {
            int[] steps = {1, 1, 1, 1}; double worst = 0;
            for (int i = 0; i < 200; i++) {
                int next = MatterGame.steps(steps[3], i < 3 ? 0 : steps[0] * step);
                System.arraycopy(steps, 1, steps, 0, 3); steps[3] = next; worst = Math.max(worst, next * step);
            }
            assertTrue(worst < 200, step + " ms a step: " + worst);
        }
        assertEquals(1, MatterGame.steps(1, 500)); assertEquals(10, MatterGame.steps(10, 5));
    }

    /** A player's log tells smoke that is lost from smoke that is not drawn, and does not fill up with it. */
    @Test
    void theLogTellsWhatIsHeldFromWhatIsDrawn() {
        assertEquals("sight=50.0/40.0/10.0% missing=25.0% shut=1.0%", MatterSight.words(new int[]{100, 50000, 40000, 10000, 25, 1}));
        assertEquals("sight=0.0/0.0/0.0% missing=0.0% shut=0.0%", MatterSight.words(new int[6]));
        assertEquals(1, MatterPass.every(3)); assertEquals(10, MatterPass.every(60)); assertEquals(10, MatterPass.every(Double.POSITIVE_INFINITY));
    }
}
