package ua.zentix.incoming.strike;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.sound.Noise;
import ua.zentix.incoming.sound.Propagation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How far each weapon can be heard is derived from its sound spec and the path to the ear, and is not specified. Speeds and altitudes—
 *  of the current flight (spec {@link WeaponSpec.Airframe}), listener on the ground below flight level.
 */
class HearingTest {
    private static final Propagation.Weather NIGHT = Propagation.Weather.NIGHT, NOON = Propagation.Weather.NOON;

    private static double range(WeaponSpec.Airframe a, FlightPhase ph, double speed, double height, Propagation.Weather w) {
        return Hearing.range(a.noise(), ph, age(ph), speed, false, height, w);
    }

    /** Phase age for measurement: during acceleration - tick of the thrust plateau (the Shahed accelerator burns out by 38), otherwise - it’s been going on for a long time. */
    private static int age(FlightPhase ph) {
        return ph == FlightPhase.BOOST ? 10 : 200;
    }

    private static double cruise(WeaponSpec.Airframe a, Propagation.Weather w) {
        return range(a, FlightPhase.CRUISE, a.cruiseSpeed(), a.cruiseHeight(), w);
    }

    @Test
    void shahedIsHeardForKilometresAtNightAndCloserByDay() {
        WeaponSpec.Airframe drone = WeaponSpec.DRONE.airframe();
        double night = cruise(drone, NIGHT), day = cruise(drone, NOON);
        System.out.printf("shahed heard: night %.0f m, day %.0f m%n", night, day);
        // Operational Command "South" (23.10.2022): heard up to 7-8 km; Zvook acoustic sensors detect it at 3-5 km
        assertTrue(night > 4000 && night < 9000, "at night " + night);
        assertTrue(day < night * 0.8, "during the day " + day + ", at night " + night);
        // the sound overtakes Shahed: from the edge of audibility at night it can be heard long before it arrives
        double lead = night * (1 / drone.cruiseSpeed() - 1 / (Noise.SOUND / 20)) / 20;
        assertTrue(lead > 30, "for " + lead + " s before arrival");
    }

    /**
     * The source derived from the measurement, at the site of the measurement itself, sounds as measured: the
     * reference motor glider (its own power, with a silencer, nominal speed) at 300 m above the meadow gives its
     * certified 61.5 dB(A); the Shahed adds only the open exhaust and its smaller power.
     */
    @Test
    void shahedSourceReproducesItsReferenceMeasurement() {
        Noise.Propeller d = (Noise.Propeller) WeaponSpec.DRONE.airframe().noise().engine();
        double lw = d.refA() - WeaponSpec.OPEN_EXHAUST - d.spectrum().aWeighting();
        Propagation.Path ref = new Propagation.Path(WeaponSpec.REF_M, WeaponSpec.REF_M, WeaponSpec.REF_MIC, Propagation.MEADOW, NOON);
        assertEquals(WeaponSpec.REF_DBA, Propagation.level(lw, d.spectrum(), ref, null), 0.05, "reference motor glider at the measurement site");
        // the Shahed at nominal RPM 54 m over a listener (look-gate flyover): the reference with open exhaust and power
        // ratio, carried from 300 m by spherical spreading; the 300 m reference path loses ~1.7 dB more to air and
        // ground than the 54 m one overhead
        Noise noise = WeaponSpec.DRONE.airframe().noise();
        double cruise = noise.power(Noise.Part.ENGINE, FlightPhase.CRUISE, 200, d.speed() / 20, false);
        double l54 = Propagation.level(cruise, d.spectrum(), new Propagation.Path(54, 52, Propagation.EAR, Propagation.MEADOW, NOON), null);
        assertEquals(WeaponSpec.REF_DBA + WeaponSpec.OPEN_EXHAUST + 10 * Math.log10(WeaponSpec.DRONE_PISTON.power() / WeaponSpec.REF_W)
                + 20 * Math.log10(WeaponSpec.REF_M / 54), l54, 2, "54 m below the Shahed");
    }

    /**
     * A cruise missile is heard for kilometres, by its engine: Zvook acoustic sensors detect jet engines at 5-7 km
     * (CEO, Espreso 31.07.2024); the source is an approach measurement with gear and flaps out, an upper bound. The
     * engine is throttled to the speed actually flown, so a game missile is never louder than a real one, and the
     * sound gives seconds of warning, not minutes.
     */
    @Test
    void cruiseMissileIsHeardForSecondsNotMinutes() {
        WeaponSpec.Airframe missile = WeaponSpec.MISSILE.airframe();
        double night = cruise(missile, NIGHT), real = range(missile, FlightPhase.CRUISE, missile.article().real().cruise() / 20, 12, NIGHT);
        assertTrue(night > 4000 && night <= real, "at night " + night + ", at real speed " + real);
        assertTrue(real > 5000 && real < 11_000, "at real speed " + real);
        // what the client plays (engine and airflow layers) is what the server hears: the engine carries the range
        Noise n = missile.noise(), engine = new Noise(n.engine(), null, null, Double.NaN, Double.NaN, Double.NaN);
        assertEquals(night, Hearing.range(engine, FlightPhase.CRUISE, age(FlightPhase.CRUISE), missile.cruiseSpeed(), false, 12, NIGHT), 0.05 * night);
        double lead = night * (1 / missile.cruiseSpeed() - 1 / (Noise.SOUND / 20)) / 20;
        assertTrue(lead > 5 && lead < 30, "for " + lead + " s before arrival");
    }

    @Test
    void lancetIsGoneBeyondAFewHundredMetres() {
        WeaponSpec.Airframe loiter = WeaponSpec.LOITER.airframe();
        double night = range(loiter, FlightPhase.LOITER, loiter.cruiseSpeed(), 45, NIGHT);
        assertTrue(night > 150 && night < 1000, "at night " + night);
        // at the peak the air and the propeller are louder
        assertTrue(range(loiter, FlightPhase.TERMINAL, loiter.diveSpeed(), 20, NIGHT) > night);
    }

    @Test
    void rangesKeepTheOrderOfTheOldCutoffsWhereTheyWereRight() {
        // previous cuts: “Lancet” 200 < Shahed motor 300; accelerator 600 > motor; launch rail exit of the MLRS projectile 900 > its howl 500;
        // ICBM stage is the farthest. The hum of a rocket turbine (1500) is no longer further than Shahed: a two-stroke engine without a muffler can be heard
        //  further than 10 km, and a low-level turbofan rocket engine can be heard several kilometers away
        double lancet = range(WeaponSpec.LOITER.airframe(), FlightPhase.LOITER, WeaponSpec.LOITER.airframe().cruiseSpeed(), 45, NIGHT);
        double shahed = cruise(WeaponSpec.DRONE.airframe(), NIGHT);
        double missile = cruise(WeaponSpec.MISSILE.airframe(), NIGHT);
        double bomber = cruise(WeaponSpec.BUNKER.airframe(), NIGHT);
        double booster = range(WeaponSpec.DRONE.airframe(), FlightPhase.BOOST, 1, 5, NIGHT);
        double gradLaunch = range(WeaponSpec.ROCKET.airframe(), FlightPhase.BOOST, 2, 5, NIGHT);
        double gradAir = range(WeaponSpec.ROCKET.airframe(), FlightPhase.CRUISE, 4, 100, NIGHT);
        double icbm = range(WeaponSpec.NUKE.airframe(), FlightPhase.BOOST, 5, 50, NIGHT);
        assertTrue(lancet < shahed && lancet < missile, lancet + " < " + shahed + ", " + missile);
        assertTrue(shahed < bomber, "B-2 " + bomber);
        assertTrue(booster > shahed, "accelerator " + booster);
        assertTrue(gradLaunch > gradAir, "launch rail exit " + gradLaunch + ", howl " + gradAir);
        // rocket engines can be heard further than the client remembers the path (Hearing.RANGE): their order is by margin above the background
        //  at the same distance
        double boosterAt = margin(WeaponSpec.DRONE.airframe(), FlightPhase.BOOST, 1), gradAt = margin(WeaponSpec.ROCKET.airframe(), FlightPhase.BOOST, 2);
        double icbmAt = margin(WeaponSpec.NUKE.airframe(), FlightPhase.BOOST, 5), missileAt = margin(WeaponSpec.MISSILE.airframe(), FlightPhase.CRUISE, 4);
        assertTrue(icbmAt > gradAt && icbmAt > boosterAt && icbmAt > missileAt, "ICBM " + icbmAt + ", \"grad\" " + gradAt + ", accelerator " + boosterAt);
        assertTrue(icbm >= gradLaunch && icbm >= booster && icbm >= missile);
        // range is where the sound drowns in the background, and not the limit of the path memory: for motors on the route it is less than the limit
        for (double r : new double[] {lancet, shahed, gradAir}) assertTrue(r < Hearing.RANGE, "range " + r);
    }

    /** How much louder is the noise than the background at night in 15 km, dB. */
    private static double margin(WeaponSpec.Airframe a, FlightPhase ph, double speed) {
        return a.noise().margin(ph, age(ph), speed, false, Propagation.Path.over(15_000, 50, NIGHT));
    }

    @Test
    void silentPartsAreSilent() {
        // the rocket turbine does not work on the launcher loitering without an accelerator
        Noise missile = WeaponSpec.MISSILE.airframe().noise();
        assertTrue(missile.power(Noise.Part.ENGINE, FlightPhase.BOOST, 10, 2, false) == Noise.SILENT);
        assertTrue(missile.power(Noise.Part.MOTOR, FlightPhase.CRUISE, 10, 4, false) == Noise.SILENT);
        assertTrue(WeaponSpec.LOITER.airframe().noise().power(Noise.Part.MOTOR, FlightPhase.BOOST, 10, 1, false) == Noise.SILENT);
        // the bomb is still drilling - only drilling
        Noise bomb = WeaponSpec.BUNKER.payload().noise();
        assertTrue(bomb.power(Noise.Part.BODY, FlightPhase.DRILL, 10, 1, true) == Noise.SILENT);
        assertTrue(bomb.power(Noise.Part.DRILL, FlightPhase.DRILL, 10, 1, true) > Noise.SILENT);
    }
}
