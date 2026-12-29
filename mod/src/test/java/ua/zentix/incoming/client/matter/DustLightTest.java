package ua.zentix.incoming.client.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.source.Mushroom;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Far dust and the land beside it stand in one light of the ball. */
class DustLightTest {
    /** By night at 4.5 s of 15 kt the dust had an eightieth of the land's light, dark blue over orange land. And no step from the ball's light to the cloud's own as the fire goes out, to an eye that follows it. */
    @Test
    void farDustIsLitLikeTheLandAndWithoutAStep() {
        double away = 1500, night = 1 / 1200.;
        for (double kt : new double[]{1, 15, 100, 1000}) for (boolean surface : new boolean[]{true, false}) {
            double hob = surface ? 0 : 240 * Math.cbrt(kt);
            var cap = Mushroom.cap(kt, hob, surface, 1, 1, 0, 0);
            double[] light = new double[9], far = new double[9], world = new double[4];
            double before = Double.NaN, end = Math.max(14, 1.5 * MushroomModel.rollUpSeconds(kt, surface));
            for (double t = .5; t < end; t += 1 / 24.) {
                var s = MushroomModel.shape(t, kt, hob, surface);
                Mushroom.shine(s, kt, surface, cap.apply(t), 1, light);
                System.arraycopy(light, 0, far, 0, 9); Detonated.beyond(s, kt, surface, 1, far);
                FlashLight.world(s, kt, surface, world);
                double near = FlashLight.dilution(s.capR(), away), dust = (light[4] * (1 - light[7]) + far[4] * (1 - far[7])) * Math.pow(light[3] / away, 2), land = world[0] * near;
                String at = kt + " kt at " + t + " s: dust " + dust + ", land " + land;
                assertTrue(light[7] >= 0 && light[7] <= 1, at + ", kept in " + light[7]);
                assertTrue(dust >= .99 * land, at);
                double seen = Math.pow(dust / (night + world[3] * near), 1 / 2.2);
                assertTrue(Double.isNaN(before) || Math.abs(seen - before) < .06, at + ": on screen " + before + " to " + seen);
                before = seen;
            }
        }
    }

    /** The cloud's own smoke has nothing of that light: with one light for both the cap turned white at 4 s of 15 kt and went dark within a third of a second at 7. What the engine makes of the two numbers is read from its shader. */
    @Test
    void theCloudItselfIsLitByItsOwnFireAlone() throws IOException {
        double[] far = new double[9];
        for (double t = .5; t < 12; t += .5) {
            var s = MushroomModel.shape(t, 15, 0, true);
            Mushroom.shine(s, 15, true, Mushroom.cap(15, 0, true, 1, 1, 0, 0).apply(t), 1, far); Detonated.beyond(s, 15, true, 1, far);
            assertTrue(far[7] >= .5 && far[7] < 1, "a wall near the ball only while less than half is kept in: " + far[7]);
            assertTrue(far[8] == 2, "a core gone out: neither the ball it was nor the core shines");
        }
        String light = Files.readString(Path.of("matter/src/main/resources/assets/matter/shaders/light.csh"));
        assertTrue(light.contains("wall = great_ * max(off, 1. - smoothstep(0., .5, kept))"));
        assertTrue(light.contains("near = core * min(2. - dies, 1.)") && light.contains("was = 1. - core;") && light.contains("through * was * was * was * was; beyond += ball[i].c.rgb * u * u * left * wall"));
    }

    /** For a player who switched the flash off nothing the ball lights is white: by the engine's own two laws of a great ball's light, at every distance and brightness of the frame. */
    @Test
    void withTheFlashOffNoSmokeIsWhite() {
        double[] own = new double[9], far = new double[9];
        double most = .5;
        for (double by : new double[]{.01, 1, 1000}) for (double kt : new double[]{1, 15, 1000}) for (double t = .3; t < 14; t += .1) {
            var s = MushroomModel.shape(t, kt, 0, true);
            Mushroom.shine(s, kt, true, Mushroom.cap(kt, 0, true, 1, 1, 0, 0).apply(t), 1, own);
            Detonated.held(own, by, 1, most);
            System.arraycopy(own, 0, far, 0, 9); Detonated.beyond(s, kt, true, 1, far); Detonated.held(far, by, (1 - Detonated.KEPT) * Detonated.NEAREST, most);
            for (double r = 1; r < 20; r *= 1.03) {
                double off = MushroomModel.smooth(1.5, 3, r), near = 1 - MushroomModel.smooth(0, .5, own[7]), u = 1 / r;
                for (int c = 4; c < 7; c++) {
                    double falls = by * u * u * (own[c] * (1 - own[7]) * Math.max(off, near) + far[c] * (1 - far[7]) * off);
                    // with what comes from the lit ground and air round it (ROUND_), of dust that gives back .7
                    assertTrue(falls * 1.8 * .7 < .85, kt + " kt at " + t + " s, " + r + " radii: " + falls);
                }
            }
        }
        System.arraycopy(own, 0, far, 0, 9); Detonated.held(far, 1000, 1, 0);
        assertTrue(java.util.Arrays.equals(own, far), "any other setting changes nothing");
    }
}
