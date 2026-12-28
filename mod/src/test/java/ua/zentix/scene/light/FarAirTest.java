package ua.zentix.scene.light;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The far air read from a finished picture ({@link FarAir}), on pictures made here: a sky of a known horizon over land that gives way to it at a known rate. */
class FarAirTest {
    private static final float[] OWN = {.5f, .6f, .8f};
    private static final double DEPTH = 1e-4;

    /** The world the pictures are of: how thick its air is for ours, how high hills hide the horizon, m; the light of the sky by the way. */
    private double thick = 3, hills = 0;
    private float cloud;

    private static double[] horizon(double x, double z) { double sun = Math.max(x / Math.hypot(x, z), 0); return new double[]{.3 + .4 * sun, .4 + .1 * sun, .5 - .1 * sun}; }

    /** A frame of the eye 60 m up, looking {@code yaw} degrees round from east, {@code up} over the level, 70 by 40 degrees wide. */
    private void frame(FarAir air, double yaw, double up, double seconds) {
        air.begin(.05, .9987, 0);
        for (double v = up - 20; v < up + 20; v += .5) for (double h = yaw - 35; h < yaw + 35; h += .7) {
            double a = Math.toRadians(h), e = Math.toRadians(v), x = Math.cos(e) * Math.cos(a), y = Math.sin(e), z = Math.cos(e) * Math.sin(a); double[] far = horizon(x, z);
            double d = y < -.0005 ? 60 / -y : 1e9; if (d > 6000) d = 1e9; if (hills > 0 && d > 3000 && y < hills / 3000) d = 3000;
            double left = d > 1e6 ? 0 : Math.exp(-d * DEPTH * thick), lift = d > 1e6 ? Math.exp(-Math.max(v, 0) / 25) : 1;
            double land = .5 + .4 * Math.sin(h * 37 + v * 91); if (d > 1e6 && cloud > 0 && Math.sin(h * 13 + v * 7) > .8) { left = 1; land = cloud * 10; }
            air.add(x, y, z, d, (float) (far[0] * lift * (1 - left) + .10 * land * left), (float) (far[1] * lift * (1 - left) + .15 * land * left), (float) (far[2] * lift * (1 - left) + .05 * land * left), d > 1e6 ? 0 : d * DEPTH);
        }
        air.end(1, seconds);
    }

    private static double[] at(FarAir air, int way) {
        float[] mean = new float[3], by = air.light(1, mean); return new double[]{mean[0] + by[3 * way], mean[1] + by[3 * way + 1], mean[2] + by[3 * way + 2]};
    }

    private void look(FarAir air, double yaw, double up, int frames) { for (int i = 0; i < frames; i++) { frame(air, yaw, up, .1); air.go(OWN, 1, .1); } }

    @Test
    void takesTheHorizonOfThePictureByTheWay() {
        FarAir air = new FarAir(); for (double yaw = 0; yaw < 360; yaw += 45) look(air, yaw, 0, 30);
        double[] sun = at(air, 0), away = at(air, 8); air.go(OWN, 1, .25);
        assertEquals(.7, sun[0], .06); assertEquals(.3, away[0], .04); assertEquals(.5, away[2], .04);
    }

    @Test
    void turningTheEyeOrAHillBeforeTheHorizonLeavesIt() {
        FarAir air = new FarAir(); look(air, 0, 0, 60); double[] was = at(air, 0);
        look(air, 180, 0, 60); double[] turned = at(air, 0); look(air, 0, 60, 60); double[] up = at(air, 0);
        hills = 1200; look(air, 0, 0, 60); double[] hidden = at(air, 0);
        for (int k = 0; k < 3; k++) { assertEquals(was[k], turned[k], .012); assertEquals(was[k], up[k], .012); assertEquals(was[k], hidden[k], .012); }
    }

    /** Over a hill, or with the eye turned up, stands a darker sky that is no horizon. */
    @Test
    void aSkyOverAHillIsNoHorizon() {
        for (double high : new double[]{2, 4, 6, 8, 10}) {
            FarAir air = new FarAir(); hills = 0; look(air, 0, 0, 60); double[] was = at(air, 0); hills = 3000 * Math.sin(Math.toRadians(high)); look(air, 0, 0, 60); double[] is = at(air, 0);
            for (int k = 0; k < 3; k++) assertEquals(1, is[k] / was[k], .02, high + " degrees");
        }
        for (double up : new double[]{20, 22, 24, 26, 28}) {
            FarAir air = new FarAir(); hills = 0; look(air, 0, 0, 60); double[] was = at(air, 0); look(air, 0, up, 60); double[] is = at(air, 0);
            for (int k = 0; k < 3; k++) assertEquals(1, is[k] / was[k], .02, "looking " + up + " degrees up");
        }
    }

    @Test
    void goesOverWithoutAJump() {
        FarAir air = new FarAir(); air.go(OWN, 1, .016); double[] last = at(air, 0); double most = 0;
        for (int i = 0; i < 300; i++) {
            cloud = i > 150 ? .09f : 0; frame(air, i < 100 ? 0 : 3 * i, 0, .016); air.go(OWN, 1, .016); double[] now = at(air, 0);
            for (int k = 0; k < 3; k++) most = Math.max(most, Math.abs(now[k] - last[k])); last = now;
        }
        assertTrue(most < .02, "a frame moves it by " + most);
    }

    @Test
    void nothingKnownIsOurOwnAir() {
        FarAir air = new FarAir(); for (int i = 0; i < 50; i++) { air.begin(0, 1, 0); air.end(1, .1); air.go(OWN, 1, .1); }
        for (int k = 0; k < 3; k++) assertEquals(OWN[k], at(air, 5)[k], 1e-6);
        assertEquals(1, air.thick(), 1e-9);
    }

    @Test
    void tellsHowThickTheAirIs() {
        for (double t : new double[]{1, 2, 3, 8}) {      // no more is believed than three times
            thick = t; FarAir air = new FarAir(); look(air, 90, -5, 300);
            assertEquals(1, air.thick() / Math.min(t, FarAir.THICK), .35, t + " times: " + air.describe());
        }
    }

    /** The sun on the horizon is no air. */
    @Test
    void theSunsDiscIsLeftOut() {
        FarAir air = new FarAir();
        for (int i = 0; i < 40; i++) {
            air.begin(1, 0, 0);
            for (double v = -1; v < 5; v += .5) for (double h = -11; h < 11; h += .5) { double a = Math.toRadians(h), e = Math.toRadians(v), x = Math.cos(e) * Math.cos(a); float l = h * h + v * v < 49 ? 1 : .2f; air.add(x, Math.sin(e), Math.cos(e) * Math.sin(a), 1e9, l, l, l, 0); }
            air.end(1, .1); air.go(OWN, 1, .1);
        }
        assertEquals(.2, at(air, 0)[0], .01);
    }

    /** What is more than our air lies low: the land's foot is hidden, a cap far over it much less; and our own air stays as it was. */
    @Test
    void thickerAirLiesLow() {
        float[] own = {3e-5f, 1e-5f, 0, 1 / 1200f}, same = own.clone(), more = own.clone(); PackAir.thicken(same, 1, 0); PackAir.thicken(more, 10, 0);
        org.junit.jupiter.api.Assertions.assertArrayEquals(own, same, 1e-9f);
        double ground = depth(more, 4000, 0), high = depth(more, 4000, 2000);
        assertEquals(10, ground / depth(own, 4000, 0), 1e-3); assertTrue(high < .35 * ground && high > depth(own, 4000, 2000), high + " of " + ground);
    }

    /** From a height the land is as deep in the air as it was read, no more: once the low air was taken for as thick at the eye. */
    @Test
    void fromAHeightTheLandIsAsDeepAsRead() {
        for (double up : new double[]{0, 60, 500, 1000, 2000}) for (double times : new double[]{1, 4, 12}) {
            float[] own = {3e-5f, 1e-5f, 0, 1 / 1200f}, more = own.clone(); PackAir.thicken(more, times, up);
            assertEquals(times, depth(more, 4000, -up) / depth(own, 4000, -up), 1e-3 * times, times + " times from " + up);
        }
    }

    private static double depth(float[] air, double d, double rise) { return d * (air[0] * Sight.along(rise * air[3]) + air[1] + air[2]); }
}
