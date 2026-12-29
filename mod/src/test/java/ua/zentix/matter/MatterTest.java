package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatterTest {
    /** A far launch comes in packets of several ticks, each tick's jet lasting one: met two ticks late it must still give all its dust. */
    @Test
    void anEventALittleLateLosesNothing() {
        Emitter tick = Emitter.steady(Amounts.matter(0, 10, 0, 0), 0, .05, Shape.ball(0, 0, 0, 1), Dust.EARTH, 0, 1);
        for (double late : new double[] {-.02, 0, .05, .1, .2, 2})
            assertEquals(10, tick.released(Matter.from(late), late + .05 + 1e-9).fine() + (late < 0 ? 4 : 0), 1e-3, "late by " + late);
    }

    /** What is old has its matter elsewhere by now: only the rest of its release is given. */
    @Test
    void anOldEventGivesOnlyTheRest() {
        assertEquals(30, Matter.from(30));
    }

    /** A joiner sees the height the others see: the rise is computed as theirs, from the step in which the event begins. */
    @Test
    void theRiseOfACloudIsYoung() {
        assertTrue(Matter.young(-Matter.STEP)); assertTrue(Matter.young(0)); assertTrue(Matter.young(89.9));
        assertFalse(Matter.young(90)); assertFalse(Matter.young(-1));
    }

    /** On a slow card fine steps would take longer than the time they catch up: the cloud would never be shown. */
    @Test
    void aSlowCardGivesUpFineStepsOfThePast() {
        assertTrue(Matter.keepsUp(2.9, 0)); assertFalse(Matter.keepsUp(3.1, 6));
        assertTrue(Matter.keepsUp(5, 16)); assertFalse(Matter.keepsUp(11, 1000));
        assertFalse(Matter.letGo(.9, .07, .07, 10, true)); assertFalse(Matter.letGo(.9, .03, .03, 40, true)); assertTrue(Matter.letGo(.4, .07, .07, 40, true)); assertFalse(Matter.letGo(.4, .3, .25, 40, true)); assertTrue(Matter.letGo(1.1, .02, .02, 5, false));
        // with nothing young one long step makes up for it, and a window drawn once a second is always a second late
        assertFalse(Matter.letGo(.9, .07, .07, 40, false)); assertFalse(Matter.letGo(1.05, 1, .25, 40, false));
        assertFalse(Matter.hopeless(29, 0)); assertTrue(Matter.hopeless(31, 31)); assertFalse(Matter.hopeless(40, 400));
    }

    /** A frame of the past stays well under the 250 ms at which the graphics watch would coarsen the matter for the session. */
    @Test
    void aFrameOfThePastTakesTheStepsTheCardManages() {
        // the card's answer comes three frames late
        for (double step : new double[] {5, 13, 33, 66}) {
            int[] steps = {1, 1, 1, 1}; double worst = 0;
            for (int i = 0; i < 200; i++) {
                int next = Matter.steps(steps[3], i < 3 ? 0 : steps[0] * step);
                System.arraycopy(steps, 1, steps, 0, 3); steps[3] = next; worst = Math.max(worst, next * step);
            }
            assertTrue(worst < 200, step + " ms a step: " + worst);
        }
        assertEquals(1, Matter.steps(1, 500)); assertEquals(10, Matter.steps(10, 5));
    }

    /** A player's log tells smoke that is lost from smoke that is not drawn, and does not fill up with it. */
    @Test
    void theLogTellsWhatIsHeldFromWhatIsDrawn() {
        assertEquals("sight=50.0/40.0/10.0% missing=25.0% shut=1.0%", MatterSight.words(new int[]{100, 50000, 40000, 10000, 25, 1}));
        assertEquals("sight=0.0/0.0/0.0% missing=0.0% shut=0.0%", MatterSight.words(new int[6]));
        assertEquals(1, MatterDraw.every(3, false)); assertEquals(10, MatterDraw.every(60, false)); assertEquals(10, MatterDraw.every(Double.POSITIVE_INFINITY, false));
    }

    /** A joiner's past is run again for what it lacks, never for a wall that breaks only now, by the clock of a burst long gone. */
    @Test
    void onlyWhatIsMissingBeginsThePastAgain() {
        java.util.function.DoubleFunction<MatterSource> from = t -> MatterSource.of(Emitter.steady(Amounts.matter(0, 10, 0, 0), t, t + 1, Shape.ball(0, 0, 0, 1), Dust.EARTH, 0, 1));
        assertTrue(Matter.missed(from.apply(0), false, 5)); assertFalse(Matter.missed(from.apply(0), false, 1.9));
        assertFalse(Matter.missed(from.apply(5.2), false, 5), "it has not begun yet"); assertFalse(Matter.missed(from.apply(4), false, 5), "who was there got it as late"); assertTrue(Matter.missed(from.apply(2), false, 5));
        assertTrue(Matter.missed(from.apply(5.2), true, 5), "its emitters' clock is another");
        Front wave = new Front(new double[]{1, 60}, new double[]{0, 2}, new double[]{1, 1}, new double[]{2, 2}, java.util.List.of(Dust.EARTH), new double[][]{{.3, .3}}, new double[][]{{.1, .1}}, new double[][]{{0, 0}}, new double[2], 1);
        assertTrue(Matter.missed(new MatterSource(java.util.List.of(), wave), false, 5));
    }

    /** After the command that clears the air an event goes on from its present age, for a joiner from its age at the command; one that began after it gives everything. */
    @Test
    void whatWasClearedIsNotGivenAgain() {
        assertEquals(0, Matter.cleared(90, Double.POSITIVE_INFINITY), "never cleared"); assertEquals(90, Matter.cleared(90, 0), "cleared now: only what comes from now on");
        assertEquals(60, Matter.cleared(90, 30), "told of it 30 s later: nothing of its first minute"); assertEquals(0, Matter.cleared(29, 30), "it began after"); assertEquals(0, Matter.cleared(30.1, 30), "or in the same moment");
    }

    /** Who has just come sees the cloud at once, as it stands for the others; one that took long to work out does not leap into an empty sky. */
    @Test
    void aQuickPastIsShownAtOnce() { assertTrue(Matter.atOnce(0)); assertTrue(Matter.atOnce(2.5)); assertFalse(Matter.atOnce(3)); assertFalse(Matter.atOnce(18)); }

    /** A burst the player saw begin is no joiner's past, though the game stood still for a second after it: its dust was hidden for as long as that past took. */
    @Test
    void whatWasSeenToBurstIsNotRunUnseen() {
        assertFalse(Matter.past(.9, false)); assertTrue(Matter.past(1.1, false)); assertFalse(Matter.past(1.9, true)); assertTrue(Matter.past(2.1, true));
    }

    /** The first dust of a great burst comes after so many seconds, not frames: a longer frame gives it more, within a limit, and only until it is there. */
    @Test
    void theFirstDustDoesNotWaitForTheFrames() {
        assertEquals(7_000_000, Matter.blind(true, .01)); assertEquals(15_000_000, Matter.blind(true, .045), 10); assertEquals(20_000_000, Matter.blind(true, .3)); assertEquals(7_000_000, Matter.blind(false, .3));
        assertEquals(4, Matter.volumes(5_000_000)); assertEquals(12, Matter.volumes(50_000_000)); assertEquals(100, Matter.volumes(5_000_000_000L));
    }

    /** On a card that takes long the ball had gone out by its own law and the cloud was still computed unseen: an empty sky for half a minute. */
    @Test
    void aLongPastIsShownAsItGoesWhereNothingStandsInForIt() {
        assertFalse(Matter.opens(20, false), "a ball stands there"); assertTrue(Matter.opens(1.1, true)); assertFalse(Matter.opens(.8, true), "it is whole in a moment");
    }

    /** One that begins late among smoke that is seen leaves what stood in for it as long to go as it was late; one that was not late, and one whose past ran unseen, is there at once. */
    @Test
    void aLateCloudComesUpAsLongAsItWasLate() {
        assertEquals(1, Matter.up(0, 0)); assertEquals(0, Matter.up(0, .9)); assertEquals(.5, Matter.up(.45, .9), 1e-12); assertEquals(1, Matter.up(2, .9));
    }

    /** While a cloud rises the air's ground is the one under it, whatever gives last: a wall that falls on a hill took a third of the air out of the stem. */
    @Test
    void aRisingCloudKeepsItsGround() {
        float[] rises = {5, 60, 3, 40}, stands = {0, 0, 0, 40}, both = {5, 60, 3, 40, 5, 20, 3, 30};
        assertEquals(65, Matter.ground(rises, new double[]{65}, 105)); assertEquals(105, Matter.ground(stands, new double[]{65}, 105)); assertEquals(105, Matter.ground(new float[0], new double[0], 105));
        assertEquals(80, Matter.ground(both, new double[]{65, 80}, 105));
        // one the engine does not move has no say
        float[] five = new float[20]; for (int i = 0; i < 5; i++) five[4 * i + 1] = 1; assertEquals(4, Matter.ground(five, new double[]{1, 2, 3, 4, 5}, 105));
    }

    /** A strike's engine shares its start over three frames. One made afresh in an unseen past steps at once, or that past would be judged again and the engine made again, each frame. */
    @Test
    void anEngineMadeAfreshDoesNotWait() {
        Matter.Start s = new Matter.Start();
        assertTrue(s.made(true)); assertFalse(s.sky()); assertTrue(s.waits()); assertTrue(s.sky()); assertFalse(s.waits()); assertFalse(s.sky()); assertFalse(s.waits());
        s.afresh(); assertFalse(s.made(true)); assertFalse(s.waits());
        assertTrue(s.made(true));       // the next strike's shares again
        assertFalse(s.made(false));     // checks and films
    }
}
