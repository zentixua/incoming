package ua.zentix.scene.light;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The far air read from a finished picture ({@link FarAir}), on pictures made here: a sky of a known horizon over land that hides it. */
class FarAirTest {
    private static final float[] OWN = {.5f, .6f, .8f};
    private static final double OURS = 4.9e-5;

    /** The world the pictures are of: how high hills hide the horizon, m; how bright its clouds are; and its horizon, for the usual. */
    private double hills = 0;
    private float cloud;
    private double bright = 1;
    /** How thick its air is at the eye, 1/m, how far its land goes, what the land is of, and whether clouds lay shadows on it. */
    private double thick = 0, ends = 6000, low = 90;
    private float[] land = {.16f, .23f, .05f};
    private boolean shadows;
    private boolean rough;
    private double crest = 3000;
    /** How high the eye is over the plain, and the plain over the sea, m; whether the plain is water, which gives back the horizon. */
    private double eye = 60, stands = 10, sea = -63, told = sea;
    private boolean water;
    /** Places whose direction could not be worked out. */
    private int lost;
    /** Of the usual field of view. */
    private double wide = 1;
    /** The air's light over the land where it is not the horizon's. */
    private float[] haze;

    private static double[] horizon(double x, double z) { double sun = Math.max(x / Math.hypot(x, z), 0); return new double[]{.3 + .4 * sun, .4 + .1 * sun, .5 - .1 * sun}; }

    /** A frame of the eye {@link #eye} m up, looking {@code yaw} degrees round from east, {@code up} over the level, 70 by 40 degrees wide. */
    private void frame(FarAir air, double yaw, double up, double seconds) { frame(air, yaw, up, seconds, 1); }

    private void frame(FarAir air, double yaw, double up, double seconds, double open) {
        air.begin(.05, .9987, 0, sea + stands + eye, told);
        for (double v = up - 20 * wide; v < up + 20 * wide; v += .5 * wide) for (double h = yaw - 35 * wide; h < yaw + 35 * wide; h += .7 * wide) {
            double a = Math.toRadians(h), e = Math.toRadians(v), x = Math.cos(e) * Math.cos(a), y = Math.sin(e), z = Math.cos(e) * Math.sin(a); double[] far = horizon(x, z);
            double d = y < -.0005 ? eye / -y : 1e9; if (d > ends) d = 1e9; if (hills > 0 && d > crest && y < (rough ? Math.max(Math.sin(h / 4), -1) : 1) * hills / crest) d = crest;
            if (d < 1e6) {
                double left = water ? 1 - Math.pow(1 - Math.min(-y + .1, 1), 5) : Math.exp(-thick * Math.exp((60 - eye) / low) * d * FarAir.along(y * d / low)), lit = open * (shadows && Math.sin(d / 310 + h / 4) > 0 ? .45 : 1) * (.85 + .3 * Math.abs(Math.sin(h * 31 + v * 17)));
                air.land(x, y, z, d, (float) (land[0] * lit * left + (haze != null ? haze[0] : far[0]) * open * (1 - left)), (float) (land[1] * lit * left + (haze != null ? haze[1] : far[1]) * open * (1 - left)), (float) (land[2] * lit * left + (haze != null ? haze[2] : far[2]) * open * (1 - left)), open); continue;
            }
            double lift = bright * Math.exp(-Math.max(v, 0) / 25); boolean white = cloud > 0 && Math.sin(h * 13 + v * 7) > .8;
            air.add(x, y, z, white ? cloud : (float) (far[0] * lift), white ? 1.5f * cloud : (float) (far[1] * lift), white ? .5f * cloud : (float) (far[2] * lift));
        }
        for (int i = 0; i < lost; i++) { air.add(Double.NaN, Double.NaN, Double.NaN, .5f, .5f, .5f); air.land(Double.NaN, Double.NaN, Double.NaN, 500, .5f, .5f, .5f, open); }
        air.end(open, seconds); air.landed(seconds);
    }

    private static double[] at(FarAir air, int way) {
        float[] mean = new float[3], by = air.light(1, mean); return new double[]{mean[0] + by[3 * way], mean[1] + by[3 * way + 1], mean[2] + by[3 * way + 2]};
    }

    private void look(FarAir air, double yaw, double up, int frames) { for (int i = 0; i < frames; i++) { frame(air, yaw, up, .1); air.go(OWN, 1, .1, OURS); } }

    @Test
    void takesTheHorizonOfThePictureByTheWay() {
        FarAir air = new FarAir(); for (double yaw = 0; yaw < 360; yaw += 45) look(air, yaw, 0, 30);
        double[] sun = at(air, 0), away = at(air, 8); air.go(OWN, 1, .25, OURS);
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
        FarAir air = new FarAir(); air.go(OWN, 1, .016, OURS); double[] last = at(air, 0); double most = 0;
        for (int i = 0; i < 300; i++) {
            cloud = i > 150 ? .09f : 0; frame(air, i < 100 ? 0 : 3 * i, 0, .016); air.go(OWN, 1, .016, OURS); double[] now = at(air, 0);
            for (int k = 0; k < 3; k++) most = Math.max(most, Math.abs(now[k] - last[k])); last = now;
        }
        assertTrue(most < .02, "a frame moves it by " + most);
    }

    @Test
    void nothingKnownIsOurOwnAir() {
        FarAir air = new FarAir(); for (int i = 0; i < 50; i++) { air.begin(0, 1, 0, 60, 0); air.end(1, .1); air.go(OWN, 1, .1, OURS); }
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

    private void step(FarAir air, double yaw, double open) { frame(air, yaw, 0, .1, open); air.go(OWN, open, .1, OURS); }

    /** The sun on the horizon is no air. */
    @Test
    void theSunsDiscIsLeftOut() {
        FarAir air = new FarAir();
        for (int i = 0; i < 40; i++) {
            air.begin(1, 0, 0, 60, 0);
            for (double v = -1; v < 5; v += .5) for (double h = -11; h < 11; h += .5) { double a = Math.toRadians(h), e = Math.toRadians(v), x = Math.cos(e) * Math.cos(a); float l = h * h + v * v < 49 ? 1 : .2f; air.add(x, Math.sin(e), Math.cos(e) * Math.sin(a), l, l, l); }
            air.end(1, .1); air.go(OWN, 1, .1, OURS);
        }
        assertEquals(.2, at(air, 0)[0], .01);
    }

    /** What is left of a dark thing {@code off} m away and {@code up} m over the eye, by what was read; of one on the plain; and by the air as it is, {@link #thick} 60 m over the plain. */
    private double left(FarAir air, double off, double up) {
        float[] a = {(float) OURS, 0, 0, 1 / 1200f}; air.thicken(a, sea + stands + eye, 1); return Math.exp(-off * (a[0] * FarAir.along(up * a[3]) + a[2]));
    }
    private double left(FarAir air, double off) { return left(air, off, -eye); }
    private double left(double off) { return Math.exp(-thick * Math.exp((60 - eye) / low) * off * FarAir.along(-eye / low)); }

    /** What stands beside the land stands in its air: thin and thick, with the clouds' shadows on the land or without, by day and by night. */
    @Test
    void theLandTellsHowThickTheAirIs() {
        for (double is : new double[]{1e-4, 4.8e-4, 1.5e-3}) for (boolean lies : new boolean[]{false, true}) for (double open : new double[]{1, .03}) {
            FarAir air = new FarAir(); thick = is; shadows = lies; bright = open; for (int i = 0; i < 300; i++) step(air, 0, open);
            for (double off : new double[]{1000, 3000}) assertEquals(left(off), left(air, off), .15, is + (lies ? " in shadows" : "") + " by " + open + " at " + off);
        }
    }

    /** Low air is told from air that reaches high by hills: a plain and the crests over it, seen from one place, agree only in the true one. */
    @Test
    void hillsTellHowHighTheAirReaches() {
        for (double is : new double[]{45, 600}) {
            FarAir air = new FarAir(); thick = 3e-4; low = is; hills = 250; rough = true; crest = 1500; for (int i = 0; i < 300; i++) step(air, 0, 1);
            double high = 1 / air.high(); assertTrue(is < 100 ? high < 130 : high > 130, is + " read as " + high);
            double crestLeft = Math.exp(-thick * 1500 * FarAir.along(200 / low)); assertEquals(crestLeft, left(air, 1500, 200), .15, "before a crest");
        }
    }

    /** The sky over hills is blue on an orange evening, and a pack's fog over the land may be unlike its horizon: thick air has the colour that the land goes over to. */
    @Test
    void thickAirHasTheColourOfTheLandInIt() {
        for (float[] fog : new float[][]{{.60f, .38f, .18f}, {.19f, .30f, .42f}}) for (boolean lies : new boolean[]{false, true}) {
            FarAir air = new FarAir(); haze = fog; thick = 6e-4; shadows = lies; look(air, 270, 0, 300); double[] is = at(air, 12);
            for (int c = 0; c < 3; c++) assertEquals(1, is[c] / fog[c], .25, "colour " + c + " of " + fog[0]);
        }
    }

    /** Land of a few hundred metres, or white as the air itself, tells little of the air, and ours stays. */
    @Test
    void landThatTellsNothingLeavesOurs() {
        FarAir air = new FarAir(); ends = 190; shadows = true; look(air, 0, 0, 300); assertEquals(1, left(air, 1000), .1, "near land");
        air = new FarAir(); ends = 6000; land = new float[]{.95f, .95f, .95f}; shadows = false; thick = 0; look(air, 0, 0, 300); assertEquals(1, left(air, 1000), .2, "snow in clear air");
    }

    /** A head that turns to the sky, to other land and back leaves the air where it was: smoke would fade and darken with it. */
    @Test
    void theAirStandsWhileTheEyeTurns() {
        FarAir air = new FarAir(); thick = 4.8e-4; shadows = true; look(air, 0, 0, 300); double was = left(air, 2000), most = 0;
        for (int i = 0; i < 300; i++) { frame(air, 1.2 * i, 30 * Math.sin(i / 20.), .1); air.go(OWN, 1, .1, OURS); most = Math.max(most, Math.abs(left(air, 2000) - was)); }
        assertTrue(most < .12, "goes by " + most);
    }

    /** An eye that rises, at once or in a climb that looks at the sky, leaves the low air on the land: smoke under it was gone for good. */
    @Test
    void lowAirStaysOnTheLandUnderAnEyeThatRises() {
        for (double is : new double[]{12, 25, 45}) for (boolean climbs : new boolean[]{false, true}) {
            FarAir air = new FarAir(); low = is; eye = 20; thick = 8e-4 * Math.exp(-60 / low); shadows = true; look(air, 0, 0, 300);
            if (climbs) for (; eye < 250; eye += .8) look(air, 0, 35, 1); eye = 250;
            for (int i = 0; i < 5; i++) { look(air, 0, -5, i * 20); assertEquals(left(1500), left(air, 1500), .15, is + (climbs ? " climbed, " : " at once, ") + i); }
        }
    }

    /** One reading serves every eye: a camera far over the player sees the same air from its own height. */
    @Test
    void anotherEyeSeesTheSameAirFromItsOwnHeight() {
        FarAir air = new FarAir(); low = 45; eye = 22; thick = 8e-4 * Math.exp(-60 / low); shadows = true; look(air, 0, 0, 300);
        for (double at : new double[]{22, 80, 150, 250, 1000, 3000}) { eye = at; assertEquals(left(500), left(air, 500), .1, "from " + at); }
    }

    /** A client hears where the sea is a moment after it is in the world: what it has read by then stays right. */
    @Test
    void theWordOfTheSeaMovesNoLand() {
        FarAir air = new FarAir(); stands = 128; told = 63; thick = 4.8e-4; low = 45; look(air, 0, 0, 40); told = sea; look(air, 0, 0, 200); assertEquals(left(2000), left(air, 2000), .1);
    }

    /** Water seen flat gives back the horizon, more with distance, as land in haze does: an open sea in clear air is no fog, and a coast in haze beyond it still tells. */
    @Test
    void waterIsNoHaze() {
        for (double at : new double[]{10, 30, 60, 120}) { FarAir air = new FarAir(); water = true; stands = -.1; eye = at; look(air, 0, 0, 300); assertEquals(Math.exp(-OURS * 3000), left(air, 3000), .03, "from " + at); }
    }

    /** Binoculars on a far strike for minutes, while the day goes on: only far land is seen, all of one colour, and the smoke must not come out of its air. */
    @Test
    void binocularsKeepTheAirThatWasKnown() {
        FarAir air = new FarAir(); thick = 4.8e-4; shadows = true; look(air, 0, 0, 300); double was = left(air, 2000);
        wide = .08; for (int i = 0; i < 1500; i++) step(air, 0, 1 - i * 2e-4);
        assertEquals(was, left(air, 2000), .2, "what is not seen again is forgotten in ten minutes, a quarter of them here");
    }

    /** On a card the smoke kept the game's fog colour for good: a few directions that were no numbers had passed for known sky. */
    @Test
    void aDirectionThatIsNoNumberSpoilsNothing() {
        FarAir air = new FarAir(); lost = 5; look(air, 180, 0, 1); lost = 0; look(air, 180, 0, 60); double[] is = at(air, 8);
        assertEquals(.3, is[0], .05); assertEquals(.5, is[2], .05);
    }

    /** What is shown of smoke that is all gone in the air is what is shown of land that is: our picture's shoulder must not darken it. */
    @Test
    void airIsShownAsBrightAsThePackShowsIt() {
        for (double k : new double[]{.3, .6, .75, .9}) {
            double told = Math.pow(Math.pow(k, 2.2) * FarAir.lifted(Math.pow(k, 2.2)), 1 / 2.2), shown = told > .6 ? .6 + .4 * (1 - Math.exp(-(told - .6) / .4)) : told;
            assertEquals(k, shown, .01);
        }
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
