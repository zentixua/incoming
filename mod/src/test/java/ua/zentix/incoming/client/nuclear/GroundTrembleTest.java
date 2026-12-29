package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GroundTrembleTest {
    /** Peaks at the front, cm/s: 15 kt at 1.5 and 3 km ({@code GroundTremorTest}); CINEMA shows them 2.2 times as strong. */
    @Test
    void roofsGiveDustNearAndNowAndThenFarther() {
        double film = 2.2;
        assertTrue(GroundTremble.freely(film * .0142) > .5);
        assertTrue(GroundTremble.freely(film * .0059) > .1 && GroundTremble.freely(film * .0059) < .3);
        assertEquals(0, GroundTremble.freely(.0059), "in life nothing at 3 km");
        assertEquals(1, GroundTremble.freely(1));
    }

    /** The veil of a ball comes and goes at a mine's mouth, never in one frame; a first frame takes what is there. */
    @Test
    void theVeilComesAndGoes() {
        assertEquals(0, NukeLight.reach(1, false, Double.NaN));
        double share = 1;
        for (int frame = 0; frame < 60; frame++) {
            double next = NukeLight.reach(share, false, 1 / 60.0);
            assertTrue(share - next < .06 && next <= share);
            share = next;
        }
        assertEquals(0, share, 1e-9);
        assertEquals(1, NukeLight.reach(1, true, .01));
        assertEquals(.5, NukeLight.reach(0, true, .15), 1e-9);
    }
}
