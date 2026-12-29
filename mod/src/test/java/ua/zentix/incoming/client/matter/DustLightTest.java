package ua.zentix.incoming.client.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.source.Mushroom;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Far dust and the land beside it stand in one light of the ball. */
class DustLightTest {
    /** By night at 4.5 s of 15 kt the dust had an eightieth of the land's light, dark blue over orange land. And no step from the ball's light to the cloud's own as the fire goes out, to an eye that follows it. */
    @Test
    void farDustIsLitLikeTheLandAndWithoutAStep() {
        double away = 1500, night = 1 / 1200.;
        for (double kt : new double[]{1, 15, 100}) for (boolean surface : new boolean[]{true, false}) {
            double hob = surface ? 0 : 240 * Math.cbrt(kt);
            var cap = Mushroom.cap(kt, hob, surface, 1, 1, 0, 0);
            double[] light = new double[9], world = new double[4];
            double before = Double.NaN;
            for (double t = .5; t < 14; t += 1 / 24.) {
                var s = MushroomModel.shape(t, kt, hob, surface);
                Detonated.light(s, kt, surface, cap.apply(t), 1, light);
                FlashLight.world(s, kt, surface, world);
                double near = FlashLight.dilution(s.capR(), away), dust = light[4] * (1 - light[7]) * Math.pow(light[3] / away, 2), land = world[0] * near;
                String at = kt + " kt at " + t + " s: dust " + dust + ", land " + land;
                assertTrue(light[7] >= 0 && light[7] <= 1, at + ", kept in " + light[7]);
                assertTrue(dust >= .99 * land, at);
                double seen = Math.pow(dust / (night + world[3] * near), 1 / 2.2);
                assertTrue(Double.isNaN(before) || Math.abs(seen - before) < .06, at + ": on screen " + before + " to " + seen);
                before = seen;
            }
        }
    }
}
