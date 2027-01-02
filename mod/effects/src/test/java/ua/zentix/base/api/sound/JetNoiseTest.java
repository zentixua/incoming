package ua.zentix.base.api.sound;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class JetNoiseTest {
    /** A cold nozzle of .1 m² at the speed of sound: some 10⁻⁴ of its own power, as every handbook has it. */
    @Test
    void aColdJetAtTheSpeedOfSound() {
        double w = JetNoise.watts(.1, 343, 1.204), own = .5 * 1.204 * Math.pow(343, 3) * .1;
        assertEquals(2e-4, w / own, .1e-4);
        assertEquals(147, JetNoise.level(w), 1);
    }

    @Test
    void halfTheSpeedIsTwentyDecibelsLessAndOfASlowStreamEighteen() {
        assertEquals(20.3, JetNoise.level(JetNoise.watts(1, 300, .5)) - JetNoise.level(JetNoise.watts(1, 150, .5)), .5);
        assertEquals(18.2, JetNoise.level(JetNoise.watts(1, 20, 1.2)) - JetNoise.level(JetNoise.watts(1, 10, 1.2)), .2);
        assertEquals(0, JetNoise.watts(1, 0, 1));
    }

    @Test
    void whatIsFasterThanSoundDoesNotRunAway() {
        double own = .5 * .25 * Math.pow(900, 3);
        assertTrue(JetNoise.watts(1, 900, .25) <= .005 * own * 1.0001);
    }

    /** At 100 m/s: the mouth of a cave, a window, a slit. */
    @Test
    void aSlitWhistlesWhereACaveRumbles() {
        assertEquals(4, JetNoise.pitch(5, 100), .01);
        assertEquals(20, JetNoise.pitch(1, 100), .01);
        assertEquals(1000, JetNoise.pitch(.02, 100), .01);
        double[] cave = JetNoise.octaves(5, 100), slit = JetNoise.octaves(.02, 100);
        for (int b = 1; b < cave.length; b++) assertTrue(cave[b] < cave[b - 1], "a cave's falls with every octave");
        int top = 0;
        for (int b = 0; b < slit.length; b++) if (slit[b] > slit[top]) top = b;
        assertEquals(4, top, "a slit's is strongest at 1000 Hz");
        // all of it together is no more than the power
        assertTrue(JetNoise.heard(slit) <= 0 && JetNoise.heard(slit) > -1, "a slit is heard whole: " + JetNoise.heard(slit));
        assertTrue(JetNoise.heard(cave) < -8, "most of a cave's is too low to hear: " + JetNoise.heard(cave));
    }
}
