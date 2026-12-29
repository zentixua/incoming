package ua.zentix.incoming.strike;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Exact pre-cleanup entity values; trajectory coverage lives in the scenario sweep. */
class FlightProfileRegressionTest {
    @Test
    void loiterKeepsItsOrbitAndDiveSettings() {
        assertEquals(new WeaponSpec.Loiter(1.2, 0.25, 0.58, 140, 25, 20, 0.8, 0.4, 30, 15, 40, 30, 15, 40),
                WeaponSpec.LOITER.airframe().handling().loiter());
    }

    @Test
    void rocketKeepsMotorTimingAndTrajectoryLimits() {
        assertEquals(new WeaponSpec.RocketFlight(40, 3, 50, 100, 0.05, 64, 200, 64),
                WeaponSpec.ROCKET.airframe().ballistic().rocket());
    }

    @Test
    void bomberKeepsItsLevelChangeReleaseAndDeparture() {
        assertEquals(new WeaponSpec.Bombing(20, 400, 1.2, 0.3, 200, 20, 40), WeaponSpec.BUNKER.airframe().handling().bombing());
        // Level changes and the departure climb at the old 6°, now through the shared altitude and pitch laws.
        assertEquals(6, WeaponSpec.BUNKER.airframe().handling().climbAngle());
        assertEquals(6, WeaponSpec.BUNKER.airframe().handling().descentAngle());
    }
}
