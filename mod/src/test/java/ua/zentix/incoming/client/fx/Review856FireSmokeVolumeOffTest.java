package ua.zentix.incoming.client.fx;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.fx.smoke.PlumeShape;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.util.Stability;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Review of A2: with the volume off (its programs failed, the GPU watchdog) fire smoke was drawn nowhere (FireSmoke was no
 * puff source, its rows only with the volume on: Review856FireSmokeVolumeOffProbe). It is a puff source again that emits its
 * knots as strip pieces only with the volume off, as the clouds fall back to their puffs; with the volume on its plume row.
 */
class Review856FireSmokeVolumeOffTest {
    @Test
    void fireSmokeHasAPathWithTheVolumeOff() throws Exception {
        assertTrue(SmokeGrid.Source.class.isAssignableFrom(FireSmoke.class), "a puff source");
        String src = Files.readString(Path.of("src/main/java/ua/zentix/incoming/client/fx/FireSmoke.java"));
        assertTrue(src.contains("if (ua.zentix.incoming.client.fx.smoke.SmokeFrame.volumeOn) return true;"), "emits only with the volume off");
        assertTrue(src.contains("SmokeGrid.add(f);"), "registered with the grid");
    }

    /** The fallback's strips carry the law's soot per metre of path (ṁ/u), as the plume row does. */
    @Test
    void fallbackTubesCarryTheLawsSoot() {
        FireSmoke.Fuel fuel = new FireSmoke.Fuel(2.2e6, Math.PI * 4, 0.04 / 43.4e6);
        double u = 3, far = 300;
        int n = PlumeShape.KNOTS;
        double[] rise = new double[n], sy = new double[n], sz = new double[n], lambda = new double[n];
        assertTrue(FireSmoke.knots(fuel, u, Stability.D, far, 1, p -> 1, p -> 1, rise, sy, sz, lambda));
        double[] soot = {0};
        FireSmoke.tubes(0, 0, 0, 1, 0, far, rise, sy, sz, lambda, 0, far, u, far / u, new SmokeGrid.Sink() {
            @Override
            public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double s, double dust, double water,
                                float dustR, float dustG, float dustB, double kelvin, double rise) {}

            @Override
            public void strip(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                              double shb, double svb, double sootB, double dustB, float albedoR, float albedoG, float albedoB, double kelvin, double rise,
                              double alongA, double alongB, double ageA, double ageB) {
                soot[0] += 0.5 * (sootA + sootB) * Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
            }
        });
        double law = new FirePlume(fuel.watts(), Math.sqrt(fuel.area() / Math.PI), fuel.sootPerJoule(), u, Stability.D).sootPerMetre() * far;
        assertEquals(law, soot[0], 0.01 * law, "soot along the strips: ṁ/u × path");
        assertEquals(CloudModel.SOOT_K * law / far, lambda[n - 1], 1e-9, "the knots' extinction per metre of path");
    }
}
