package ua.zentix.scene.light;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The far air read from a finished picture ({@link FarAir}), on pictures made here: a sky of a known horizon over land that hides it. */
class FarAirTest {
    private static final float[] OWN = {.5f, .6f, .8f};

    /** The world the pictures are of: how high hills hide the horizon, m; how bright its clouds are; and its horizon, for the usual. */
    private double hills = 0;
    private float cloud;
    private double bright = 1;

    private static double[] horizon(double x, double z) { double sun = Math.max(x / Math.hypot(x, z), 0); return new double[]{.3 + .4 * sun, .4 + .1 * sun, .5 - .1 * sun}; }

    /** A frame of the eye 60 m up, looking {@code yaw} degrees round from east, {@code up} over the level, 70 by 40 degrees wide. */
    private void frame(FarAir air, double yaw, double up, double seconds) { frame(air, yaw, up, seconds, 1); }

    private void frame(FarAir air, double yaw, double up, double seconds, double open) {
        air.begin(.05, .9987, 0);
        for (double v = up - 20; v < up + 20; v += .5) for (double h = yaw - 35; h < yaw + 35; h += .7) {
            double a = Math.toRadians(h), e = Math.toRadians(v), x = Math.cos(e) * Math.cos(a), y = Math.sin(e), z = Math.cos(e) * Math.sin(a); double[] far = horizon(x, z);
            double d = y < -.0005 ? 60 / -y : 1e9; if (d > 6000) d = 1e9; if (hills > 0 && d > 3000 && y < hills / 3000) d = 3000;
            if (d < 1e6) continue;
            double lift = bright * Math.exp(-Math.max(v, 0) / 25); boolean white = cloud > 0 && Math.sin(h * 13 + v * 7) > .8;
            air.add(x, y, z, white ? cloud : (float) (far[0] * lift), white ? 1.5f * cloud : (float) (far[1] * lift), white ? .5f * cloud : (float) (far[2] * lift));
        }
        air.end(open, seconds);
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
    }

    /** Seen all round at sunrise, then only the east as the day comes: once the west, not looked at since, had its dawn share of the day's light, five times over the truth. */
    @Test
    void aHorizonOfTheDawnIsNoShareOfTheDay() {
        FarAir air = new FarAir(); double open = .1; bright = .5; for (double yaw = 0; yaw < 360; yaw += 45) for (int i = 0; i < 20; i++) step(air, yaw, open);
        for (int i = 0; i < 650; i++) { double t = i / 650.; bright = .5 + .5 * t; open = .1 * Math.pow(10, t); step(air, 0, open); }
        float[] mean = new float[3], by = air.light(open, mean); double most = 0; for (int w = 0; w < 16; w++) most = Math.max(most, mean[0] + by[3 * w]);
        assertTrue(most < .85, "no way is brighter than the brightest there is, .7: " + most);
    }

    private void step(FarAir air, double yaw, double open) { frame(air, yaw, 0, .1, open); air.go(OWN, open, .1); }

    /** The sun on the horizon is no air. */
    @Test
    void theSunsDiscIsLeftOut() {
        FarAir air = new FarAir();
        for (int i = 0; i < 40; i++) {
            air.begin(1, 0, 0);
            for (double v = -1; v < 5; v += .5) for (double h = -11; h < 11; h += .5) { double a = Math.toRadians(h), e = Math.toRadians(v), x = Math.cos(e) * Math.cos(a); float l = h * h + v * v < 49 ? 1 : .2f; air.add(x, Math.sin(e), Math.cos(e) * Math.sin(a), l, l, l); }
            air.end(1, .1); air.go(OWN, 1, .1);
        }
        assertEquals(.2, at(air, 0)[0], .01);
    }

    /** On a card smoke kept the game's fog colour for good: a few directions that were no numbers had passed for known sky. */
    @Test
    void aDirectionThatIsNoNumberSpoilsNothing() {
        FarAir air = new FarAir(); air.begin(.05, .9987, 0); for (int i = 0; i < 5; i++) air.add(Double.NaN, Double.NaN, Double.NaN, .5f, .5f, .5f); air.end(1, .1); air.go(OWN, 1, .1);
        look(air, 180, 0, 60); double[] is = at(air, 8);
        assertEquals(.3, is[0], .05); assertEquals(.5, is[2], .05);
    }

    /** With the far plane of an LOD mod, and with the sway of a walk in the picture's matrix, every place is seen the way it is. */
    @Test
    void aFarPlaneAndASwayLeaveTheWays() {
        for (float far : new float[]{768, 1e6f, 3e7f}) for (float sway : new float[]{0, .07f}) {
            var rays = new org.joml.Matrix4f().perspective((float) Math.toRadians(70), 16 / 9f, .05f, far).translate(.5f * sway, -sway, 0).invert(); double high = Math.tan(Math.toRadians(35));
            for (float x = -.9f; x < 1; x += .3f) for (float y = -.9f; y < 1; y += .3f) {
                var is = FarAir.way(rays, x, y, new org.joml.Vector3f()); var want = new org.joml.Vector3f((float) (x * high * 16 / 9), (float) (y * high), -1).normalize();
                assertEquals(1, is.dot(want), 1e-5, far + " " + sway + " at " + x + " " + y);
            }
        }
    }
}
