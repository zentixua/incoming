package ua.zentix.incoming.strike;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.sound.Noise;
import ua.zentix.base.api.sound.Propagation;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Prints the audible-range table of every weapon and flight phase at the speeds the game flies (GAME preset) and at
 * real speeds (REAL preset), night and noon, flat meadow, listener on the ground: the table in
 * {@code docs/design/speeds-and-hearing.md} comes from this print. Warning = how long before arrival the sound of a
 * projectile flying straight at the listener is first heard: R·(1/v − 1/c).
 */
class HearingTableTest {
    private static final Propagation.Weather NIGHT = Propagation.Weather.NIGHT, NOON = Propagation.Weather.NOON;

    private static void row(String name, WeaponSpec.Airframe a, FlightPhase ph, double speed, double height, boolean drilling) {
        int age = ph == FlightPhase.BOOST ? 10 : 200;
        double night = Hearing.range(a.noise(), ph, age, speed, drilling, height, NIGHT);
        double day = Hearing.range(a.noise(), ph, age, speed, drilling, height, NOON);
        double v = speed * 20;
        String warn = v > 0 && v < Noise.SOUND && ph != FlightPhase.BOOST ? String.format(Locale.ROOT, "%.0f / %.0f", night * (1 / v - 1 / Noise.SOUND), day * (1 / v - 1 / Noise.SOUND)) : "-";
        System.out.printf(Locale.ROOT, "| %s | %s | %.0f | %.0f | %.1f / %.1f | %s |%n", name, ph, v, height, night / 1000, day / 1000, warn);
        assertTrue(night >= day, name + " " + ph);
    }

    @Test
    void printRangeTable() {
        WeaponSpec.Airframe drone = WeaponSpec.DRONE.airframe(), missile = WeaponSpec.MISSILE.airframe(), loiter = WeaponSpec.LOITER.airframe();
        WeaponSpec.Airframe bomber = WeaponSpec.BUNKER.airframe(), bomb = WeaponSpec.BUNKER.payload(), grad = WeaponSpec.ROCKET.airframe(), icbm = WeaponSpec.NUKE.airframe();
        WeaponSpec.Airframe jet = WeaponSpec.SHAHED_238.airframe(), kh = WeaponSpec.KH_101.airframe();
        System.out.println("| weapon | phase | speed m/s | height m | heard night / noon km | warning night / noon s |");
        System.out.println("|---|---|---|---|---|---|");
        for (double x : new double[] {0, 1}) {
            String s = x == 0 ? " (game)" : " (real)";
            row("Shahed-136" + s, drone, FlightPhase.CRUISE, drone.cruiseSpeed(x), drone.cruiseHeight(0), false);
            row("Shahed-136" + s + " at 200 m", drone, FlightPhase.CRUISE, drone.cruiseSpeed(x), 200, false);
            row("Shahed-136" + s + " at 2 km", drone, FlightPhase.CRUISE, drone.cruiseSpeed(x), 2000, false);
            row("Shahed-136" + s, drone, FlightPhase.TERMINAL, drone.diveSpeed(x), 20, false);
            row("Cruise missile" + s, missile, FlightPhase.CRUISE, missile.cruiseSpeed(x), missile.cruiseHeight(0), false);
            row("Cruise missile" + s + " at 50 m", missile, FlightPhase.CRUISE, missile.cruiseSpeed(x), 50, false);
            row("Cruise missile" + s, missile, FlightPhase.TERMINAL, missile.diveSpeed(x), 20, false);
            row("Shahed-238" + s, jet, FlightPhase.CRUISE, jet.cruiseSpeed(x), jet.cruiseHeight(0), false);
            row("Shahed-238" + s, jet, FlightPhase.TERMINAL, jet.diveSpeed(x), 20, false);
            row("Kh-101" + s, kh, FlightPhase.CRUISE, kh.cruiseSpeed(x), kh.cruiseHeight(0), false);
            row("Kh-101" + s, kh, FlightPhase.TERMINAL, kh.diveSpeed(x), 20, false);
            row("Lancet" + s, loiter, FlightPhase.CRUISE, loiter.cruiseSpeed(x), loiter.cruiseHeight(0), false);
            row("Lancet" + s, loiter, FlightPhase.TERMINAL, loiter.diveSpeed(x), 20, false);
            row("B-2" + s, bomber, FlightPhase.CRUISE, bomber.cruiseSpeed(x), bomber.cruiseHeight(0), false);
            row("GBU-57 fall" + s, bomb, FlightPhase.TERMINAL, bomb.diveSpeed(x), 100, false);
            row("Grad in flight" + s, grad, FlightPhase.CRUISE, grad.cruiseSpeed(x), 100, false);
        }
        // the cruise missile engine alone, against the whole craft above: how much of the range is the engine
        Noise n = missile.noise(), engine = new Noise(n.engine(), n.motor(), null, n.drill(), n.catapult(), n.separation());
        for (double v : new double[] {80, 160, 200, 250}) {
            double night = Hearing.range(engine, FlightPhase.CRUISE, 200, v / 20, false, 12, NIGHT), day = Hearing.range(engine, FlightPhase.CRUISE, 200, v / 20, false, 12, NOON);
            System.out.printf(Locale.ROOT, "| Cruise missile, engine only | CRUISE | %.0f | 12 | %.1f / %.1f | %.0f / %.0f |%n", v, night / 1000, day / 1000,
                    night * (1 / v - 1 / Noise.SOUND), day * (1 / v - 1 / Noise.SOUND));
        }
        // Grad speed follows its fire solution ({@code ROCKET_FLIGHT}): 4 blocks/tick from 600 blocks, 7.7 from 2 km
        row("Grad in flight from 2 km", grad, FlightPhase.CRUISE, 7.7, 100, false);
        row("Shahed-136 launch", drone, FlightPhase.BOOST, 1, 5, false);
        row("Cruise missile launch", missile, FlightPhase.BOOST, 2, 5, false);
        row("Grad launch", grad, FlightPhase.BOOST, 2, 5, false);
        row("ICBM launch", icbm, FlightPhase.BOOST, 5, 50, false);
        row("GBU-57 drilling", bomb, FlightPhase.DRILL, 1, 0, true);
    }
}
