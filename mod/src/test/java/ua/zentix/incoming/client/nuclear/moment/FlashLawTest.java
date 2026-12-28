package ua.zentix.incoming.client.nuclear.moment;

import java.util.List;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.Atmosphere.Length;
import ua.zentix.incoming.nuclear.model.MushroomModel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Loudness of the sounds of a flash's scene: from the clock's weights, the light and the cloud, and never above one near blast however many. */
class FlashLawTest {
    private static final SceneClock.Devices CINEMA = new SceneClock.Devices(Length.LONG, Length.LONG, true, true);

    private static double db(double v) { return 20 * Math.log10(v); }

    @Test
    void theWorldIsItselfWithoutAScene() {
        assertEquals(1f, FlashLaw.gain(0, 0));
        assertEquals(1f, FlashLaw.highs(0, 0));
    }

    /** Over the whole scene, wherever the wave comes: what is left of the world never jumps, and at the wave it is whole. */
    @Test
    void theWorldGoesAndComesWithoutAJump() {
        for (double wave : new double[]{0.5, 1.5, 2.8, 7.7, 12.6, 22, 37, 90}) {
            double g = 0, h = 0;
            for (double t = 0; t < wave - .15; t += .05) {
                Weights w = SceneClock.at(List.of(new SceneClock.Flash(t, wave, 12.8, 1)), CINEMA);
                double ng = db(FlashLaw.gain(w.cutOff(), w.hush())), nh = db(FlashLaw.highs(w.cutOff(), w.hush()));
                assertTrue(ng <= 0 && ng > -FlashLaw.DEEP - FlashLaw.HUSHED - .1 && nh <= 0);
                assertTrue(Math.abs(ng - g) < 7 && Math.abs(nh - h) < 14, "at " + t + " of " + wave);
                g = ng;
                h = nh;
            }
            Weights w = SceneClock.at(List.of(new SceneClock.Flash(wave, wave, 12.8, 1)), CINEMA);
            assertEquals(1f, FlashLaw.gain(w.cutOff(), w.hush()), 1e-6);
        }
    }

    @Test
    void midsComeBackBeforeHighs() {
        for (double c = .1; c < .95; c += .1) assertTrue(-db(FlashLaw.gain(c, 0)) / FlashLaw.DEEP < -db(FlashLaw.highs(c, 0)) / FlashLaw.DEEP_HIGHS);
    }

    @Test
    void theRingComesUpAsTheBlowDiesAndSlidesDown() {
        double last = 0, pitch = 2;
        assertEquals(0, FlashLaw.ring(.2));
        for (double t = 0; t < 6; t += .05) {
            assertTrue(FlashLaw.ring(t) >= last && FlashLaw.ring(t) - last < .12);
            assertTrue(FlashLaw.ringPitch(t) <= pitch && FlashLaw.ringPitch(t) >= 1);
            last = FlashLaw.ring(t);
            pitch = FlashLaw.ringPitch(t);
        }
        assertEquals(1, last);
        assertEquals(1, pitch, .001);
    }

    @Test
    void nearTheBurstTheWaveIsTheOneBlow() {
        assertEquals(0, FlashLaw.before(0.1));
        double last = 0;
        for (double w = 0; w < 8; w += 0.05) {
            double k = FlashLaw.before(w);
            assertTrue(k >= last - 1e-9 && k - last < 0.25);
            last = k;
        }
        assertEquals(1, FlashLaw.before(12));
        assertEquals(1, FlashLaw.before(Double.NaN));
    }

    @Test
    void aSecondFlashStrikesLess() {
        assertEquals(1, FlashLaw.blow(1, 1, true));
        assertEquals(SceneClock.EXPECTED, FlashLaw.blow(1, 1, false));
        assertEquals(0, FlashLaw.blow(1, 0, false));
    }

    /** A flash long after another begins whole too, whatever the frame rate: the blow is taken from its first frame. */
    @Test
    void powerBeginsAtOnce() {
        Weights flash = SceneClock.at(List.of(new SceneClock.Flash(0, 12.6, 12.8, 1), new SceneClock.Flash(420, Double.NEGATIVE_INFINITY, 12.8, 1)), CINEMA);
        assertTrue(flash.power() > .9);
        assertEquals(flash.power(), flash.near(Weights.QUIET, 25 / 240.0).power());
        assertTrue(Weights.QUIET.near(flash, .1).power() > .7, "but it does not break off");
    }

    @Test
    void tenBlowsStayUnderOne() {
        for (double apart : new double[]{0, 0.3, 1, 2.1, 3, 5}) {
            FlashLaw.Blows s = new FlashLaw.Blows();
            double[] at = new double[10], v = new double[10];
            double now = 0;
            int heard = 0;
            for (int i = 0; i < 10; i++) {
                at[i] = now;
                v[i] = s.admit(1);
                if (v[i] > 0) heard++;
                double end = now + apart;
                while (now < end - 1e-9) {
                    s.tick();
                    now += 0.05;
                }
            }
            for (double t = 0; t < now + 7; t += 0.1) {
                double sum = 0;
                for (int i = 0; i < 10; i++) sum += Math.pow(v[i] * FlashLaw.fall(t - at[i]), 2);
                assertTrue(sum <= 1.02, apart + " s apart: power " + sum + " at " + t);
            }
            if (apart == 0) assertEquals(1, heard);
            if (apart >= 3) assertEquals(10, heard, "each flash apart has its blow");
        }
    }

    @Test
    void theRoarFollowsTheCloud() {
        for (double kt : new double[]{1, 15, 100, 1000}) {
            double last = 2;
            // the clock lets it sound for some 25 s at most
            for (double t = 10; t < 30; t += 1) {
                double b = FlashLaw.burns(t, 300, kt, false);
                assertTrue(b >= 0 && b <= last + 1e-9 && (t <= 10 || last - b < 0.05), "dies away, " + kt + " kt at " + t);
                last = b;
            }
        }
        MushroomModel.Shape s = MushroomModel.shape(30, 15, 300, false);
        double near = FlashLaw.looms(s.capR(), s.top(), 2_500), far = FlashLaw.looms(s.capR(), s.top(), 20_000);
        assertEquals(1, near, 0.05);
        assertTrue(far < 0.5 && far > 0.02);
        assertEquals(0, FlashLaw.looms(s.capR(), s.top(), 90_000));
    }

    @Test
    void theRoarGrowsToTheFlashsOwnPower() {
        assertEquals(1, FlashLaw.swell(1, 1));
        assertEquals(.4, FlashLaw.swell(.4, .4), 1e-9);
        assertTrue(FlashLaw.swell(.5, 1) < .2);
        assertEquals(0, FlashLaw.swell(0, 0));
    }

    @Test
    void manyCloudsUnderOneCeiling() {
        for (double t = 0; t < 120; t += 0.5) for (long seed : new long[]{0, 77, -1}) {
            double db = FlashLaw.unrest(t, seed);
            assertTrue(db > -4 && db < 3);
            assertTrue(FlashLaw.roar(10, db) <= 1);
        }
        assertEquals(0, FlashLaw.roar(0, 3));
    }
}
