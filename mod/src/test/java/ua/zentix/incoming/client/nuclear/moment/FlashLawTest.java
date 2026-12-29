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
        assertEquals(1f, FlashLaw.gain(0));
        assertEquals(1f, FlashLaw.highs(0));
    }

    /** Over the whole scene, wherever the wave comes: what is left of the world never jumps, and at the wave it is whole. */
    @Test
    void theWorldGoesAndComesWithoutAJump() {
        for (double wave : new double[]{0.5, 1.5, 2.8, 7.7, 12.6, 22, 37, 90}) {
            double g = 0, h = 0;
            for (double t = 0; t < wave - .15; t += .05) {
                Weights w = SceneClock.at(List.of(new SceneClock.Flash(t, wave, 12.8, 1)), CINEMA);
                double ng = db(FlashLaw.gain(w.cutOff())), nh = db(FlashLaw.highs(w.cutOff()));
                assertTrue(ng <= 0 && ng > -FlashLaw.DEEP - .1 && nh <= 0);
                assertTrue(Math.abs(ng - g) < 7 && Math.abs(nh - h) < 14, "at " + t + " of " + wave);
                g = ng;
                h = nh;
            }
            Weights w = SceneClock.at(List.of(new SceneClock.Flash(wave, wave, 12.8, 1)), CINEMA);
            assertEquals(1f, FlashLaw.gain(w.cutOff()), 1e-6);
        }
    }

    @Test
    void midsComeBackBeforeHighs() {
        for (double c = .1; c < .95; c += .1) assertTrue(-db(FlashLaw.gain(c)) / FlashLaw.DEEP < -db(FlashLaw.highs(c)) / FlashLaw.DEEP_HIGHS);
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
        assertEquals(1, FlashLaw.blow(1, 1, Double.POSITIVE_INFINITY));
        for (double gap : new double[]{0, 3, 10, 20}) assertEquals(SceneClock.EXPECTED, FlashLaw.blow(1, 1, gap), 1e-9);
        assertEquals(1, FlashLaw.blow(1, 1, 30), "the next strike, though the wave of the last is still on its way");
        assertEquals(0, FlashLaw.blow(1, 0, 3));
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
    void theRoarIsAsLargeAsTheCloudStands() {
        MushroomModel.Shape s = MushroomModel.shape(30, 15, 300, false);
        double last = 2;
        for (double d = 500; d < 100_000; d *= 1.1) {
            double v = FlashLaw.looms(s.capR(), s.top(), d);
            assertTrue(v <= last && last - Math.max(v, last - 1.5) < .2 || last == 2, "at " + d);
            last = v;
        }
        assertEquals(1, FlashLaw.looms(s.capR(), s.top(), 2_500), .05);
        assertEquals(0, FlashLaw.looms(s.capR(), s.top(), 90_000));
    }

    /** Only a track that still sounds at the wave draws back, and only just before it. */
    @Test
    void theTrackDrawsOneBreath() {
        for (double wave : new double[]{2.8, 7.7, 12.6, 24.4}) {
            double last = 1;
            for (double until = wave; until >= 0; until -= .05) {
                double b = FlashLaw.breath(until, wave);
                assertTrue(b <= last + 1e-9 && last - b < .25);
                if (until > FlashLaw.BREATH_FROM) assertEquals(1, b);
                last = b;
            }
            assertTrue(last < .25 && last > .05, "drawn back, not gone");
        }
        assertEquals(1, FlashLaw.breath(Double.NaN, 5));
    }

    /** Hearing comes back once, after the blow and the silence; to a wave that is nearer it does not. */
    @Test
    void hearingReturnsWhereThereIsTime() {
        assertEquals(Double.POSITIVE_INFINITY, FlashLaw.returns(1.14, 2.84));
        assertEquals(4.85, FlashLaw.returns(6, 24.4), 1e-9);
        for (double wave = 4; wave < 60; wave += .5) {
            double reveal = SceneClock.reveal(wave, 12.8, 1, CINEMA), at = FlashLaw.returns(reveal, wave);
            assertTrue(at >= FlashLaw.BLOWN && at < wave - FlashLaw.WORTH + 1e-9);
        }
        assertEquals(Double.POSITIVE_INFINITY, FlashLaw.returns(Double.NaN, 9));
    }

    private static FlashLaw.Seen seen(int id, double age, double felt, boolean met) { return new FlashLaw.Seen(id, age, felt, met); }

    /** The track goes over to a second burst that comes while the first one's wave is still on its way, and to no other. */
    @Test
    void theTrackIsOfTheYoungestEvent() {
        assertEquals(null, FlashLaw.scene(List.of()));
        assertEquals(1, FlashLaw.scene(List.of(seen(1, 15, 1, false))).id());
        assertEquals(2, FlashLaw.scene(List.of(seen(1, 15.1, 1, false), seen(2, .1, 1, false))).id());
        assertEquals(1, FlashLaw.scene(List.of(seen(1, 2, 1, false), seen(2, .1, 1, false))).id(), "a salvo is one event");
        assertEquals(1, FlashLaw.scene(List.of(seen(1, 15, 1, false), seen(2, .1, .2, false))).id(), "a weak far flash takes nothing over");
        assertEquals(2, FlashLaw.scene(List.of(seen(1, 25, 1, true), seen(2, 10, .4, false))).id(), "after its wave the first has no scene");
        assertEquals(null, FlashLaw.scene(List.of(seen(1, 25, 1, true), seen(2, 3, .01, false))));
    }

    /** What is over keeps its pitch: the ring does not begin its slide again. */
    @Test
    void theRingSlidesOnce() {
        assertTrue(FlashLaw.ringPitch(0) > 1.1);
        assertEquals(1, FlashLaw.ringPitch(2.84), .005);
    }

    /** One ring: it melts into the roar and is gone, or goes as it is into a near wave. */
    @Test
    void theRingIsOne() {
        double never = Double.POSITIVE_INFINITY;
        for (double t = 0; t < 2.84; t += .1) {
            assertEquals(1, FlashLaw.ringLeft(t, never, 2.84));
            assertEquals(1, FlashLaw.ringBends(t, never));
            assertEquals(1, FlashLaw.holds(t, never, 2.84));
        }
        assertEquals(1, FlashLaw.ringLeft(2, 4.85, 24.4), 1e-9);
        double last = FlashLaw.ringLeft(3.6, 4.85, 24.4), loud = last, bent = 1;
        assertEquals(FlashLaw.LOUDER, db(last), .01);
        for (double t = 0; t < 14; t += .05) {
            double v = FlashLaw.ringLeft(t, 4.85, 24.4), b = FlashLaw.ringBends(t, 4.85);
            if (t >= 3.6) assertTrue(v <= last + 1e-9 && last - v < .1 * loud);
            assertTrue(Math.abs(b - bent) < .0015 && Math.abs(b - 1) < .02);
            if (t >= 3.6) last = v;
            bent = b;
        }
        assertEquals(0, last, "no steady tone is left under the roar");
    }

    /** The nearer the wave, the less of the melting; no step on the way. */
    @Test
    void aNearerWaveLeavesLessTime() {
        double last = 0, ring = 1, held = 1;
        for (double wave = 2.7; wave < 40; wave += .05) {
            double reveal = SceneClock.reveal(wave, 12.8, 1, CINEMA), back = FlashLaw.returns(reveal, wave), l = FlashLaw.leisure(back, wave), r = FlashLaw.ringLeft(3.6, back, wave) * FlashLaw.ring(3.6);
            assertTrue(l >= last - .02 && l - last < .05, "at " + wave);
            assertTrue((wave < 3.8 || Math.abs(r - ring) < .12), "at " + wave + ": " + ring + " to " + r);
            double h = FlashLaw.holds(4, back, wave);
            assertTrue(Math.abs(h - held) < .1, "at " + wave);
            last = l;
            ring = r;
            held = h;
        }
        assertEquals(1, last);
    }

    /** The eyes are at the flash whose scene goes on: not at the first one of two for as long as its wave is on the way. */
    @Test
    void theEyesAreAtTheFlashThatIsNow() {
        assertEquals(null, FlashLaw.lead(List.of()));
        assertEquals(1, FlashLaw.lead(List.of(seen(1, 3, 1, false))).id());
        assertEquals(2, FlashLaw.lead(List.of(seen(1, 15, 1, false), seen(2, .1, 1, false))).id());
        assertEquals(3, FlashLaw.lead(List.of(seen(1, 2, .7, false), seen(2, 1.5, .8, false), seen(3, .1, 1, false))).id(), "the strongest of a salvo");
        assertEquals(1, FlashLaw.lead(List.of(seen(1, 20, 1, true))).id());
        assertEquals(1, FlashLaw.lead(List.of(seen(1, 1, 0, false))).id());
    }
}
