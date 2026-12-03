package ua.zentix.incoming.client.fx;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.SmokeFrame;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.util.Stability;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Review of A2 at a56114e83 (fix round), held as a test: with the volume off FireSmoke.emit rebuilds its knots through knots(seconds), whose
 * per-frame build counter (knotBuilds, at most KNOT_BUILDS = 8) is reset only in FireSmoke.rows, which runs only with the
 * volume on. With the volume off, after 8 rebuilds in the session no plume ever rebuilds again: its front stops growing, a
 * put-out or re-lit source and a wind change no longer show. This probe burns one crater-fuel plume in wind 3 m/s with the
 * volume off, emits it every 1/60 s for 10 s and reads the drawn front (the last strip piece's far end). Expected: the front at
 * 10 s is near u·10 s = 30 m (or its visible reach); it froze near u·2 s while the build count reset only with the volume on.
 */
class Review856FallbackFreezeTest {
    @Test
    void fallbackPlumeKeepsGrowing() throws Exception {
        SmokeFrame.volumeOn = false;
        FireSmoke.Fuel fuel = new FireSmoke.Fuel(2.2e6, Math.PI * 4, 0.04 / 43.4e6);
        Constructor<FireSmoke> c = FireSmoke.class.getDeclaredConstructor(FireSmoke.Fuel.class, double.class, double.class, double.class, double.class,
                double.class);
        c.setAccessible(true);
        FireSmoke f = c.newInstance(fuel, 0, 64, 0, 1, 0);
        Method record = FireSmoke.class.getDeclaredMethod("record", double.class, double.class, double.class);
        record.setAccessible(true);
        record.invoke(f, 0.0, 1.0, 1.0);
        double u = 3;
        f.plume = fuel.plume(1, u, Stability.D);
        f.wx = 1;
        f.wz = 0;
        f.visible = 500;
        Field strongest = FireSmoke.class.getDeclaredField("strongest");
        strongest.setAccessible(true);
        double[] front = {0};
        SmokeGrid.Sink sink = new SmokeGrid.Sink() {
            @Override
            public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double s, double dust, double water,
                                float dustR, float dustG, float dustB, double kelvin, double rise) {}

            @Override
            public void strip(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                              double shb, double svb, double sootB, double dustB, float albedoR, float albedoG, float albedoB, double kelvin, double rise,
                              double alongA, double alongB, double ageA, double ageB) {
                if (sootB > 0) front[0] = Math.max(front[0], bx);
            }
        };
        for (int i = 1; i <= 600; i++) {
            front[0] = 0;
            f.emit(i / 60.0, sink);
        }
        System.out.printf(Locale.ROOT, "volume off, wind %.0f m/s: drawn front at 10 s %.1f m (smoke has travelled %.0f m)%n", u, front[0], u * 10);
        assertTrue(front[0] > 0.8 * u * 10, String.format(Locale.ROOT, "plume froze: front %.1f m at 10 s", front[0]));
    }
}
