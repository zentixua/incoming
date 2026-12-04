package ua.zentix.incoming.warhead;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Launch and flight of a broken wall's pieces ({@link ThrowLaw}). */
class ThrowLawTest {
    /** Rankine–Hugoniot: a weak wave reflects at twice its pressure, a strong one approaches eight times. */
    @Test
    void reflectionRatioSpansTwoToEight() {
        assertEquals(2, ThrowLaw.reflection(0.01), 0.01);
        assertEquals(2.74, ThrowLaw.reflection(100), 0.01);
        assertTrue(ThrowLaw.reflection(1e6) > 7.9);
    }

    /** Room gases at 300 kPa push brick out at about 17 m/s and boards at about 32 m/s; a fast vent holds them back. */
    @Test
    void gasesThrowLightBoardsFarther() {
        assertEquals(17.3, ThrowLaw.gasSpeed(300, Double.POSITIVE_INFINITY, 2000, 0.38), 0.1);
        assertEquals(31.6, ThrowLaw.gasSpeed(300, Double.POSITIVE_INFINITY, 600, 0.04), 0.1);
        assertEquals(300_000 * 0.001 / 760, ThrowLaw.gasSpeed(300, 0.001, 2000, 0.38), 1e-9);
    }

    /** Impulse over areal mass, reflected: 300 Pa·s of a 100 kPa wave on a 0.38 m brick wall throws it at about 1 m/s. */
    @Test
    void waveSpeedIsReflectedImpulseOverArealMass() {
        assertEquals(300 * 2.74 / 760, ThrowLaw.waveSpeed(100, 300, 2000, 0.38), 0.01);
        assertEquals(0, ThrowLaw.waveSpeed(100, 0, 2000, 0.38));
    }

    /** A brick at 17 m/s from 2 m lands about 11 m out; drag on a 0.2 m brick piece is small over that path. */
    @Test
    void brickFlightIsNearlyBallistic() {
        ThrowLaw.Flight f = new ThrowLaw.Flight(0, 2, 0, 17.3, 0, 0, 2000);
        while (f.y > 0) f.step(0.05, 0.01);
        assertTrue(f.x > 10 && f.x < 11.2, "landed at " + f.x);
    }
}
