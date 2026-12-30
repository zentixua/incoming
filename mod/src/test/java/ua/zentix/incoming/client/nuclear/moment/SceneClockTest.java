package ua.zentix.incoming.client.nuclear.moment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.List;
import java.util.function.ToDoubleFunction;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.Atmosphere.Length;
import ua.zentix.incoming.nuclear.model.MushroomModel;

/** The scene of a flash: every phase in its order, nothing jumps, the wave always wins. Its sweeps look at millions of moments: they write a message only for one that fails. */
class SceneClockTest {
    private static final SceneClock.Devices CINEMA = new SceneClock.Devices(Length.LONG, Length.LONG, true, true), LIFE = new SceneClock.Devices(Length.SHORT, Length.SHORT, false, false);
    private static final double[] WAVES = {1, 4, 12, 30, 90}, YIELDS = {1, 15, 100, 1000};
    private static final List<ToDoubleFunction<Weights>> EACH = List.of(Weights::power, Weights::ears, Weights::eyesShut, Weights::glare, Weights::armUp, Weights::armHeld, Weights::cutOff, Weights::roar, Weights::hush);

    private static double roll(double kt) { return MushroomModel.rollUpSeconds(kt, true); }

    private static Weights at(double t, double wave, double kt, double strength, SceneClock.Devices on) {
        return SceneClock.at(List.of(new SceneClock.Flash(t, wave, roll(kt), strength)), on);
    }

    /** The first moment the weight is over {@code level}, and the last; NaN: never. */
    private static double[] span(ToDoubleFunction<Weights> of, double level, double wave, double kt, SceneClock.Devices on) {
        double from = Double.NaN, to = Double.NaN;
        for (double t = 0; t <= wave + 5; t += .01) if (of.applyAsDouble(at(t, wave, kt, 1, on)) > level) { if (Double.isNaN(from)) from = t; to = t; }
        return new double[]{from, to};
    }

    private static double top(ToDoubleFunction<Weights> of, double wave, double kt, SceneClock.Devices on) {
        double most = 0;
        for (double t = 0; t <= wave; t += .01) most = Math.max(most, of.applyAsDouble(at(t, wave, kt, 1, on)));
        return most;
    }

    @Test
    void boundedAndNeverJumps() {
        for (var on : List.of(CINEMA, LIFE)) for (double wave : WAVES) for (double kt : YIELDS) for (double strength : new double[]{.1, .4, 1}) {
            Weights last = at(0, wave, kt, strength, on);
            for (int i = 1; i <= (wave + 2) * 1000; i++) {
                Weights w = at(i / 1000.0, wave, kt, strength, on);
                if (!(w.armHeld() >= w.armUp())) fail("the arm sinks under the view it freed, " + w);
                for (var of : EACH.subList(2, EACH.size())) {
                    double v = of.applyAsDouble(w);
                    if (!(v >= 0 && v <= 1)) fail(wave + " s " + kt + " kt: " + w);
                    if (!(Math.abs(v - of.applyAsDouble(last)) <= .025)) fail("a jump at " + i / 1000.0 + " s, wave " + wave + " s, " + kt + " kt: " + last + " " + w);
                }
                last = w;
            }
        }
    }

    /** The wave's foretelling moves with the player: a hundredth of a second of it never switches a weight, not even when the wave is a blink away. */
    @Test
    void smoothInTheWaveToo() {
        for (var on : List.of(CINEMA, LIFE)) for (double t = 0; t < 40; t += .25) for (double wave = 1; wave < 60; wave += .01) {
            Weights a = at(t, wave, 15, 1, on), b = at(t, wave + .01, 15, 1, on);
            for (var of : EACH) if (!(Math.abs(of.applyAsDouble(a) - of.applyAsDouble(b)) <= .25)) fail(t + " s, wave " + wave + ": " + a + " " + b);
        }
    }

    @Test
    void theAuthorsScene() {
        double r = at(2, 15, 15, 1, CINEMA).reveal();
        assertTrue(r >= 4 && r <= 5, "reveal " + r);
        assertTrue(at(.5, 15, 15, 1, CINEMA).eyesShut() > .95);
        assertTrue(at(.5, 15, 15, 1, CINEMA).cutOff() > .95);
        // a slit through the hold, wider only towards the first sight; past it everything is overexposed until the eyes get used to it
        for (double t = 1.8; t < 2.8; t += .05) { double e = at(t, 15, 15, 1, CINEMA).eyesShut(); assertTrue(e > .7 && e < .86, "lids at " + t + ": " + e); }
        assertTrue(at(r - .2, 15, 15, 1, CINEMA).eyesShut() < .5);
        assertTrue(at(r, 15, 15, 1, CINEMA).glare() > .99 && at(r + 2, 15, 15, 1, CINEMA).glare() < .01 && at(1, 15, 15, 1, LIFE).glare() == 0);
        assertTrue(at(3, 15, 15, 1, CINEMA).armUp() > .95);
        // the ear is led to the ball: silent a second before the first sight, most of the roar at it, all of it half a second on, when the arm is all but down
        assertEquals(0, at(r - 1, 15, 15, 1, CINEMA).roar(), 1e-9);
        assertTrue(at(r, 15, 15, 1, CINEMA).roar() > .7 && at(r, 15, 15, 1, CINEMA).cutOff() < .3);
        assertTrue(at(r, 15, 15, 1, CINEMA).armUp() > .85 && at(r + .5, 15, 15, 1, CINEMA).armUp() < .15);
        assertTrue(at(r + .5, 15, 15, 1, CINEMA).roar() > .95);
        for (double kt : new double[]{15, 100, 1000}) assertTrue(at(2, 40, kt, 1, CINEMA).reveal() + .65 < .38 * roll(kt), kt + " kt: the ball is whole when the view is free");
        assertTrue(at(13.5, 15, 15, 1, CINEMA).hush() > .95);
        assertTrue(at(13.5, 15, 15, 1, CINEMA).roar() < .02);
        // life: a reflex, the ball almost at once, no device of film
        assertTrue(at(.2, 15, 15, 1, LIFE).eyesShut() > .95);
        assertEquals(0, at(.6, 15, 15, 1, LIFE).eyesShut(), 1e-9);
        assertTrue(at(1, 15, 15, 1, LIFE).reveal() <= 1);
        for (double t = 0; t < 16; t += .1) { Weights w = at(t, 15, 15, 1, LIFE); assertEquals(0, w.cutOff() + w.roar() + w.hush(), 1e-12); }
    }

    /** Hit, dark, reveal, roar, hush, wave, at every yield; the arm sinks, hearing returns and the roar rises from one instant. */
    @Test
    void phasesInTheirOrder() {
        for (double kt : YIELDS) for (double wave : new double[]{4, 12, 30, 90}) {
            String here = kt + " kt, wave " + wave + " s"; double r = at(1, wave, kt, 1, CINEMA).reveal();
            assertTrue(r <= .4 * wave + 1e-9 && r < .8 * roll(kt), here + ": revealed at " + r + " s, the ball gone by " + .8 * roll(kt));
            Weights before = at(r - 1, wave, kt, 1, CINEMA), at = at(r, wave, kt, 1, CINEMA), after = at(r + .3, wave, kt, 1, CINEMA);
            assertTrue(after.armUp() < at.armUp() && after.cutOff() < at.cutOff() && at.cutOff() < .5 * Math.max(before.cutOff(), .1) && at.roar() > 0, here);
            assertEquals(0, before.roar(), 1e-9, here);
            double[] roar = span(Weights::roar, .05, wave, kt, CINEMA), hush = span(Weights::hush, .05, wave, kt, CINEMA);
            assertTrue(span(Weights::eyesShut, .05, wave, kt, CINEMA)[0] < roar[0] && roar[0] < r && roar[1] > r, here);
            if (!Double.isNaN(hush[0])) assertTrue(roar[1] < hush[0] + 1 && hush[1] < wave, here);
        }
    }

    /** At the wave nothing is left that could muffle it or hide it, however near. */
    @Test
    void theWaveAlwaysWins() {
        for (var on : List.of(CINEMA, LIFE)) for (double kt : YIELDS) for (double wave = .02; wave < 90; wave += .13) for (double t = wave; t < wave + 3; t += .5)
            assertTrue(at(t, wave, kt, 1, on).quiet(), kt + " kt, wave " + wave + " s, at " + t + ": " + at(t, wave, kt, 1, on));
    }

    /** Near, the hush goes first, then the roar, then the arm; the lids stay. */
    @Test
    void nearPhasesDropOutInOrder() {
        assertTrue(top(Weights::eyesShut, 1, 15, CINEMA) > .8);
        assertTrue(top(Weights::armUp, 1, 15, CINEMA) < .1);
        assertEquals(0, top(Weights::roar, 1, 15, CINEMA) + top(Weights::hush, 1, 15, CINEMA), 1e-9);
        assertTrue(top(Weights::hush, 4, 15, CINEMA) < top(Weights::roar, 4, 15, CINEMA));
        assertTrue(top(Weights::roar, 4, 15, CINEMA) < top(Weights::armUp, 4, 15, CINEMA));
        assertTrue(top(Weights::roar, 12, 15, CINEMA) > .95 && top(Weights::hush, 12, 15, CINEMA) > .95);
    }

    /** However late the wave, the roar is over within half a minute, and the hush keeps to the last seconds. */
    @Test
    void farNothingDrags() {
        assertTrue(span(Weights::roar, .05, 90, 15, CINEMA)[1] < 30);
        assertTrue(span(Weights::hush, .05, 90, 15, CINEMA)[0] > 85);
        assertTrue(span(Weights::cutOff, .05, 90, 1000, CINEMA)[1] < 9);
    }

    @Test
    void noLightNoScene() {
        assertTrue(at(1, 15, 15, 0, CINEMA).quiet());
        assertTrue(at(1, 15, 15, .04, CINEMA).quiet());
        assertTrue(SceneClock.at(List.of(), CINEMA) == Weights.QUIET);
    }

    /** A second flash of a salvo takes less and is shorter, the lids and the arm as whole as ever; half a minute after the last one it is an event of its own, whole; one that never reached the eye taught it nothing. */
    @Test
    void repeats() {
        Weights first = at(.5, 15, 15, 1, CINEMA), soon = after(10, 1), later = after(30, 1), unseen = after(10, 0), midway = after(25, 1);
        assertTrue(soon.power() < .5 * first.power() && soon.power() > .2);
        assertEquals(first.eyesShut(), soon.eyesShut(), 1e-9);
        assertEquals(first.armUp(), soon.armUp(), 1e-9);
        assertTrue(soon.reveal() < first.reveal());
        assertEquals(first, later);
        for (double quiet : new double[]{60, 200, 324}) assertEquals(first, after(quiet, 1), quiet + " s after another");
        assertEquals(first, unseen);
        assertTrue(midway.power() > soon.power() && midway.power() < first.power());
    }

    /** One seen before a respawn has no wave for this body any more: it makes the next weaker and nothing else, alone nothing at all. */
    @Test
    void rememberedWithoutAWave() {
        var old = new SceneClock.Flash(10.5, Double.NEGATIVE_INFINITY, roll(15), 1);
        assertEquals(after(10, 1), SceneClock.at(List.of(old, new SceneClock.Flash(.5, 15, roll(15), 1)), CINEMA));
        assertTrue(SceneClock.at(List.of(old), CINEMA) == Weights.QUIET);
    }

    private static Weights after(double quiet, double strength) {
        return SceneClock.at(List.of(new SceneClock.Flash(.5 + quiet, Math.min(20, quiet - 1), roll(15), strength), new SceneClock.Flash(.5, 15, roll(15), 1)), CINEMA);
    }

    /** A salvo is one row: at once it is the row of one, a moment apart the scene does not start again, and the first wave ends it. */
    @Test
    void severalAtOnceAreOneRow() {
        for (double t = 0; t < 16; t += .05) {
            var f = new SceneClock.Flash(t, 15, roll(15), 1);
            assertEquals(at(t, 15, 15, 1, CINEMA), SceneClock.at(List.of(f, new SceneClock.Flash(t, 15, roll(15), 1), new SceneClock.Flash(t, 15, roll(15), 1)), CINEMA));
            if (t < 2) continue;
            Weights two = SceneClock.at(List.of(f, new SceneClock.Flash(t - 2, 20, roll(15), 1)), CINEMA), one = at(t, 15, 15, 1, CINEMA);
            assertEquals(one.roar(), two.roar(), 1e-9);
            assertEquals(one.cutOff(), two.cutOff(), 1e-9);
            assertEquals(one.hush(), two.hush(), 1e-9);
            assertEquals(one.reveal(), two.reveal(), 1e-9);
            if (t > 9) { Weights near = SceneClock.at(List.of(f, new SceneClock.Flash(t - 2, 7, roll(15), 1)), CINEMA); assertTrue(near.quiet(), t + ": " + near); }
        }
    }

    @Test
    void theWatchedWeightsGoAsFastAsTheyMay() {
        Weights on = new Weights(1, 1, 1, 1, 1, 1, 1, 1, 1, 4, 5, 4);
        assertEquals(.1, on.near(Weights.QUIET, .1).eyesShut(), 1e-12);
        assertEquals(on, on.near(Weights.QUIET, 1));
        assertTrue(Weights.QUIET.near(on, 2).quiet());
        assertEquals(0, on.bodiless().eyesShut() + on.bodiless().glare() + on.bodiless().armUp() + on.bodiless().armHeld(), 0);
        assertEquals(1, on.bodiless().roar(), 0);
    }

    private static Weights met(double t, double since, double wave, double kt, SceneClock.Devices on) {
        return SceneClock.at(List.of(new SceneClock.Flash(t, wave, roll(kt), 1, 1, since)), on);
    }

    /** One who turns or steps out to a ball that still blinds: the lids shut from that moment, and open when everyone's do. */
    @Test
    void whoMeetsTheLightLateAnswersThenAndIsDoneWithTheClock() {
        for (double kt : YIELDS) for (double wave : new double[]{4, 9, 17, 27, 90}) {
            double r = at(1, wave, kt, 1, CINEMA).reveal();
            for (double since = .1; since < r - .7; since += .2) {
                String here = kt + " kt, wave " + wave + " s, met at " + since + " s";
                assertEquals(0, met(since - .01, since, wave, kt, CINEMA).eyesShut() + met(since - .01, since, wave, kt, CINEMA).armHeld() + met(since - .01, since, wave, kt, CINEMA).glare(), 0, here);
                double most = 0;
                for (double t = since; t < since + .2; t += .01) most = Math.max(most, met(t, since, wave, kt, CINEMA).eyesShut());
                assertTrue(most > .9, here + ": the lids shut to " + most);
                for (double t = r; t < wave; t += .05) assertTrue(met(t, since, wave, kt, CINEMA).eyesShut() <= at(t, wave, kt, 1, CINEMA).eyesShut() + 1e-9, here + ": the eyes open later than anyone's at " + t);
                assertEquals(r, met(1, since, wave, kt, CINEMA).reveal(), 0);
            }
            assertTrue(met(r + .05, r, wave, kt, CINEMA).eyesShut() < .01, "after the reveal nobody shuts them");
        }
    }

    @Test
    void aLateMeetingNeverJumps() {
        for (var on : List.of(CINEMA, LIFE)) for (double wave : new double[]{4, 9, 27}) for (double since = 0; since < 5; since += .23) {
            Weights last = met(0, since, wave, 15, on);
            for (int i = 1; i <= wave * 1000; i++) {
                Weights w = met(i / 1000.0, since, wave, 15, on);
                for (var of : EACH.subList(2, EACH.size())) {
                    double v = of.applyAsDouble(w);
                    if (!(v >= 0 && v <= 1 && Math.abs(v - of.applyAsDouble(last)) <= .03)) fail("met at " + since + ", wave " + wave + ", at " + i / 1000.0 + ": " + last + " " + w);
                }
                last = w;
            }
        }
    }

    /** Turned away the ears are struck and the eyes are not. */
    @Test
    void theEyesNeedTheLightBeforeThem() {
        Weights w = met(.5, Double.NaN, 9, 15, CINEMA);
        assertEquals(0, w.eyesShut() + w.glare() + w.armUp() + w.armHeld(), 0);
        assertTrue(w.cutOff() > .9 && w.ears() == 1);
    }

    /** Light without a blow leaves the ears alone, whatever the eyes have of it. */
    @Test
    void noDeafnessWithoutTheBlow() {
        for (double t = 0; t < 9; t += .1) {
            Weights w = SceneClock.at(List.of(new SceneClock.Flash(t, 9, roll(15), 1, 0, 1.5)), CINEMA);
            assertEquals(0, w.ears() + w.cutOff(), 0);
        }
    }
}
