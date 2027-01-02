package ua.zentix.incoming.entity;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.guidance.Route;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TimeToImpactTest {
    /** The time to impact a player is shown only falls while the booster burns, and as it goes over into cruise. */
    @Test
    void theBoosterDoesNotSendTheClockBack() {
        int over = 0;
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.SHAHED_238, WeaponType.MISSILE}) {
            WeaponSpec.Airframe air = w.spec().airframe();
            WeaponSpec.LaunchProfile lp = air.launchProfile();
            double cruise = air.cruiseSpeed(), path = 3000, speed = 0, last = Double.MAX_VALUE;
            for (int t = 0; t < lp.boostTicks() + 1; t++) {
                boolean boost = t < lp.boostTicks();
                if (boost) speed += lp.boostAccel() * Math.min(1, (t + 1) / 6.0);
                path -= speed;
                double eta = path / Route.pace(boost ? FlightPhase.BOOST : FlightPhase.CLIMB, cruise, speed) + Math.max(0, lp.boostTicks() - t);
                assertTrue(eta < last, w + " at tick " + t + ": " + eta + " after " + last);
                // never faster than twice the time: it moves while its wait on the booster is still counted
                if (last < Double.MAX_VALUE) assertTrue(last - eta < 3, w + " at tick " + t + ": falls by " + (last - eta) + " ticks in one");
                last = eta;
            }
            if (speed > cruise) over++;
        }
        assertTrue(over > 0, "a booster that gives more than cruise is among them");
        assertEquals(3.5, Route.pace(FlightPhase.TERMINAL, 2.5, 3.5), "a dive is faster, and stays so");
    }
}
