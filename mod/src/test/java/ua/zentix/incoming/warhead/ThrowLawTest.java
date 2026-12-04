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

    /**
     * A wall the wave threw at 5 m/s keeps being pushed by the room's gases: held, they add their work (300 kPa on brick:
     * √(25 + 300) ≈ 18 m/s); venting fast, their impulse (1 ms: 5 + 0.39 m/s).
     */
    @Test
    void gasesPushAWallTheWaveThrew() {
        assertEquals(Math.sqrt(25 + 300), ThrowLaw.pushed(5, 300, Double.POSITIVE_INFINITY, 2000, 0.38), 1e-9);
        assertEquals(5 + 300_000 * 0.001 / 760, ThrowLaw.pushed(5, 300, 0.001, 2000, 0.38), 1e-9);
        assertEquals(ThrowLaw.gasSpeed(300, 0.05, 2000, 0.38), ThrowLaw.pushed(0, 300, 0.05, 2000, 0.38), 1e-9);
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
        double x = range(17.3, 0, 2000, 0.38);
        assertTrue(x > 10 && x < 11.2, "landed at " + x);
    }

    /**
     * A board piece meets 7/3 times the air per kilogram of a 0.2 m block of the same wood. Thrown by a close wave at
     * 150 m/s, it lands about 70 m out on a flat path and about 200 m out when thrown 30 degrees up (the guide's "up to
     * a couple of hundred blocks"); drag-free, it would carry over 2 km.
     */
    @Test
    void boardPiecesAreHeldByTheAir() {
        assertEquals(7.0 / 3, ThrowLaw.drag(600, 0.04) / ThrowLaw.drag(600, 0.38), 0.01);
        double flat = range(150, 0, 600, 0.04), up = range(150 * Math.cos(Math.PI / 6), 150 * Math.sin(Math.PI / 6), 600, 0.04);
        System.out.printf(java.util.Locale.ROOT, "board at 150 m/s: flat %.1f m, 30 degrees %.1f m%n", flat, up);
        assertTrue(flat > 50 && flat < 100 && up > 150 && up < 250, "flat " + flat + ", 30 degrees " + up);
    }

    /** Where a piece launched from 2 m up at {@code vx, vy} lands, m. */
    private static double range(double vx, double vy, double density, double thickness) {
        ThrowLaw.Flight f = new ThrowLaw.Flight(0, 2, 0, vx, vy, 0, density, thickness);
        while (f.y > 0) f.step(0.05, 0.01);
        return f.x;
    }
}
