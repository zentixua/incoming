package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The balls' light on the world for a player who switched the flash off ({@code flash} 0): each rises over its first half second and none is white, at night above all. */
class NukeLightGentleTest {
    private static final double DT = 1 / 60.0, NIGHT = 0.05;

    @AfterEach void clean() { NukeLight.reset(); }

    /** About 15 kt at 2 km, noon whites at the eye t s after the burst. */
    private static double light(double t) { return t <= 0 ? 0 : 1000 * Math.min(1, t / 0.13) * Math.exp(-3 * Math.max(0, t - 0.13)); }

    /** A light in linear whites under a ceiling: {@code ballGentle} by the shader's own {@code ballHeld}. */
    private static double held(double light, double ceiling) {
        try {
            String glsl = Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/ball_light.glsl")).replaceAll("//[^\\n]*", "");
            return ceiling <= 0 ? light : light * GlslFunction.parse(glsl.intern(), "ballHeld").call(Map.of("most", light, "ceiling", ceiling));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void start(double setting, double ambient) {
        NukeLight.reset();
        NukeLight.update(100, ambient, 0);
        NukeLight.setting = setting;
    }

    /** At the eye's place and beside the ball, seen or from a dark room, by night and by day; on screen. */
    @Test void itRisesOverHalfASecondAndIsNeverWhite() {
        for (double ambient : new double[]{NIGHT, 1}) for (double near : new double[]{1, 100}) for (double seen : new double[]{1, 0.001, 0}) {
            start(0, ambient);
            double before = 0;
            for (double t = DT; t < 1; t += DT) {
                NukeLight.update(100 + t, ambient, light(t) * seen);
                double now = Math.pow(held(light(t) * near * NukeLight.frameExposure(), NukeLight.ceiling(t)), 1 / 2.2);
                assertTrue(now <= t / NukeLight.GENTLE_S && now < 0.75, "at " + t + " s " + now + ", near " + near + ", seen " + seen);
                if (t < 0.4) assertTrue(now >= before - 0.01, "it rises without a dip at " + t + " s: " + before + " to " + now);
                before = now;
            }
            assertTrue(before > 0.5, "then the light is there: " + before);
        }
    }

    /** A wall turned away from a steady ball swells to its light once and stays: it swelled pale at a third of a second and sank again. */
    @Test void aShadedWallDoesNotSwellAndSink() {
        start(0, NIGHT);
        double before = 0;
        for (double t = DT; t < 1.5; t += DT) {
            NukeLight.update(100 + t, NIGHT, 300);
            double now = Math.pow(held(300 * 0.05 * NukeLight.frameExposure(), NukeLight.ceiling(t)), 1 / 2.2);
            assertTrue(now >= before - 1e-3, "at " + t + " s " + before + " to " + now);
            before = now;
        }
    }

    /** A trunk before the ball, or a far hill read late: the frame goes over to it, on screen by less than a tenth a frame, and gets there within a second. */
    @Test void whatHidesTheBallIsNoBlink() {
        for (double[] way : new double[][]{{1, 0}, {0.05, 1}, {0, 1}}) {
            double shown = Math.max(way[0], NukeLight.LEAST);
            for (int i = 0; i < 60; i++) {
                double next = NukeLight.ease(shown, way[1], DT);
                assertTrue(Math.abs(Math.log(next / shown)) / 2.2 < 0.1, shown + " to " + next);
                shown = next;
            }
            assertEquals(Math.max(way[1], NukeLight.LEAST), shown, 1e-9);
        }
        assertEquals(0.3, NukeLight.ease(0.3, 1, 0), 1e-12, "a paused moment stands");
    }

    /** An eye in a sealed shelter takes no light at all, from the burst on and after a door has closed; one that sees the ball takes it whole. */
    @Test void aSealedShelterStaysDark() {
        assertEquals(0, NukeLight.taken(NukeLight.LEAST));
        double shown = 1;
        for (int i = 0; i < 90; i++) shown = NukeLight.ease(shown, 0, DT);
        assertEquals(0, NukeLight.taken(shown), 1e-15);
        assertEquals(1, NukeLight.taken(1), 1e-12);
    }

    /** By day the sky and the sunlit land darken under a ball exactly as with the flash on (#895), while its own light stays the gentle one; at night nothing changes. */
    @Test void theDayDarkensWhateverTheSetting() {
        for (double lasts : new double[]{3, 0}) {
            double[][] daylight = new double[3][120], ball = new double[3][120];
            for (int k = 0; k < 3; k++) {
                start(new double[]{1, 0.4, 0}[k], 1);
                for (int i = 0; i < 120; i++) {
                    double t = (i + 1) * DT;
                    NukeLight.update(100 + t, 1, light(t) * Math.exp(lasts * Math.max(0, t - 0.13)));
                    daylight[k][i] = NukeLight.daylight();
                    ball[k][i] = NukeLight.frameExposure();
                }
            }
            assertTrue(Math.pow(daylight[2][29], 1 / 2.2) < 0.5, "half a second after the burst the sky is less than half as bright on screen: " + daylight[2][29]);
            for (int i = 0; i < 120; i++) for (int k = 1; k < 3; k++) {
                assertEquals(daylight[0][i], daylight[k][i], 1e-3 * daylight[0][i], "setting " + k + ", frame " + i);
                assertTrue(ball[k][i] <= ball[0][i] * (1 + 1e-9), "the ball's own light is no brighter for it");
            }
        }
        start(0, 0.17);
        NukeLight.update(100.5, 0.17, 100);
        assertEquals(1, NukeLight.daylight(), 1e-9, "a clear night stays as it was");
    }

    /** Each ball has its own rise: a second burst is as slow as the first, and takes nothing from the first's ceiling. */
    @Test void aBallRisesByItsOwnAge() {
        NukeLight.setting = 0;
        assertTrue(Math.pow(NukeLight.ceiling(0.1), 1 / 2.2) < 0.2);
        assertEquals(NukeLight.GENTLE, NukeLight.ceiling(3), 1e-9);
        assertTrue(Math.pow(held(held(1e6, NukeLight.GENTLE) + held(1e6, NukeLight.GENTLE), 0.7), 1 / 2.2) < 0.85, "two at once are not white either");
    }

    @Test void onlyForAFlashSwitchedOff() {
        for (double k : new double[]{0.05, 0.3, 1}) {
            NukeLight.setting = k;
            assertEquals(0, NukeLight.ceiling(0.1));
            assertEquals(1, NukeLight.rise(0.1));
        }
    }
}
