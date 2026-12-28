package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where no smoke is drawn the ball has nothing to give way to: its orange light lay on the land for six more seconds with nothing there that shone. */
class BallAloneTest {
    @Test
    void theBallIsSeenAsLongAsItLightsTheWorld() {
        for (double kt : new double[] {1, 15, 300}) for (boolean surface : new boolean[] {false, true}) {
            double roll = MushroomModel.rollUpSeconds(kt, surface), was = 1;
            for (double t = 0; t <= 1.2 * roll; t += .01 * roll) {
                double left = NukeBall.alone(t, kt, surface);
                assertTrue(left <= was + 1e-9, "it comes back at " + t);
                was = left;
                double[] light = new double[4];
                var s = MushroomModel.shape(t, kt, 0, surface);
                if (s == null) continue;
                FlashLight.source(s, kt, surface, light);
                // as bright as a white wall at noon: such a light on the land needs a body that is seen
                if (light[3] > 1) assertTrue(left > .1, kt + " kt, " + t / roll + " of the roll-up: light " + light[3] + ", ball " + left);
            }
            assertEquals(0, NukeBall.alone(1.01 * roll, kt, surface), 1e-9, "a ball that never goes out");
            // the hand-over to the engine's smoke is over long before
            assertEquals(0, NukeBall.stands(.3 * roll, kt, surface), 1e-9);
        }
    }
}
