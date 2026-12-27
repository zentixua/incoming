package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatterIdleTest {
    private static final long SECOND = 1_000_000_000L;

    /** A machine up for days must not free the rehearsal's volumes on the tick after they are made. */
    @Test
    void theClockStartsWhenSomethingIsHeld() {
        Matter.Idle idle = new Matter.Idle(); long up = 5 * 86_400 * SECOND;
        assertFalse(idle.over(false, false, up));
        assertFalse(idle.over(false, true, up + SECOND));
        assertFalse(idle.over(false, true, up + 170 * SECOND));
        assertTrue(idle.over(false, true, up + 181 * SECOND));
    }

    @Test
    void anEventInTheAirHoldsIt() {
        Matter.Idle idle = new Matter.Idle();
        for (int s = 0; s < 1000; s += 100) assertFalse(idle.over(true, true, s * SECOND));
        assertFalse(idle.over(false, true, 1000 * SECOND));
        assertTrue(idle.over(false, true, 1100 * SECOND));
    }

    /** The sources of a blast are over within seconds; its smoke must not stand still in the air then. */
    @Test
    void smokeMovesOnAfterTheLastSource() {
        assertFalse(Matter.rests(true, true, false));
        assertTrue(Matter.rests(true, true, true));
        assertTrue(Matter.rests(true, false, true));
        assertFalse(Matter.rests(false, false, true));
    }

    /** Far from its origin a float has steps of centimetres and the smoke goes in blocks; within the reach of the largest cloud nothing is dropped. */
    @Test
    void aLeapAcrossTheWorldBeginsAnew() {
        assertTrue(Matter.far(1e6, 0) && Matter.far(0, -1e6));
        assertFalse(Matter.far(20_000, -20_000));
        assertTrue(Math.ulp(65536f) < .01f);
    }
}
