package ua.zentix.incoming.util;

import org.junit.jupiter.api.Test;
import ua.zentix.base.api.Air;
import ua.zentix.base.api.Stability;
import ua.zentix.base.api.StandardAtmosphere;
import ua.zentix.base.api.Wind;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Air of the world: stability class for sun, wind and cloudiness, humidity for weather, density and sound according to ISO 2533. */
class AirTest {
    /** Noon on a clear day - a day of play with 6000-th tick: the sun is at its zenith. */
    private static final long NOON = 6000;

    @Test
    void stabilityFollowsSunAndCloud() {
        Air day = Air.of(NOON, 1, 0, 0), night = Air.of(NOON + 12_000, -1, 0, 0), rain = Air.of(NOON, 1, 1, 0);
        assertTrue(day.stability() <= Stability.C, "clear noon is unstable: " + day.stability());
        assertTrue(night.stability() >= Stability.D, "clear night is stable: " + night.stability());
        assertTrue(rain.stability() > day.stability(), "cloudiness tends to neutral D");
        assertEquals(0.5, day.humidity(), 1e-12);
        assertEquals(1, rain.humidity(), 1e-12);
        // near the ground (sound): clear - reference 70%, in the rain it is saturated, as at the top
        assertEquals(Air.SURFACE_CLEAR, day.surfaceHumidity(), 1e-12);
        assertEquals(1, rain.surfaceHumidity(), 1e-12);
        assertEquals(ua.zentix.base.api.sound.Air.HUMIDITY / 100, Air.SURFACE_CLEAR, 1e-12, "distant sounds are recorded in this air");
        assertEquals(Air.SURFACE_CLEAR + (1 - Air.SURFACE_CLEAR) / 2, Air.of(NOON, 1, 0.5, 0).surfaceHumidity(), 1e-12);
        assertTrue(night.brunt() >= day.brunt(), "the night is no less stable (neutral in strong winds)");
    }

    @Test
    void windGrowsWithHeight() {
        Air a = Air.of(NOON, 1, 0, 0);
        assertTrue(a.speed(Air.SEA + 100) > a.speed(Air.SEA + 10));
        assertEquals(a.wind().speed(), a.speed(Air.SEA + Wind.REFERENCE), 1e-9);
    }

    @Test
    void standardAtmosphere() {
        assertEquals(1.225, StandardAtmosphere.density(0), 0.001);
        assertEquals(340.3, StandardAtmosphere.soundSpeed(0), 0.1);
        assertEquals(295.1, StandardAtmosphere.soundSpeed(12_000), 0.1);
        assertEquals(0.0105, Stability.STANDARD_N, 0.0002);
    }

    /**
     * The picture and sound look gate ({@code ProbeScenario.air}, client scenario) reads world air by reflection:
     * the probe class is shared with the 3.4.1 worktree, where air is absent. Renaming here would break its comparison
     * of scene air against the reference: this test holds the names stable.
     */
    @Test
    void probeReadsTheAirByTheseNames() throws ReflectiveOperationException {
        Class<?> c = Class.forName("ua.zentix.base.api.Air");
        Object air = c.getMethod("of", long.class, double.class, double.class, double.class).invoke(null, 10_084L, -1.0, 0.0, 0.0);
        Object wind = c.getMethod("wind").invoke(air);
        double speed = (double) c.getMethod("speed", double.class).invoke(air, 73.0);
        double direction = (double) wind.getClass().getMethod("direction").invoke(wind);
        double stability = (double) c.getMethod("stability").invoke(air);
        assertEquals(Air.of(10_084L, -1, 0, 0).speed(73), speed, 1e-12);
        assertEquals(Wind.at(10_084L).direction(), direction, 1e-12);
        assertEquals(Air.of(10_084L, -1, 0, 0).stability(), stability, 1e-12);
    }
}
