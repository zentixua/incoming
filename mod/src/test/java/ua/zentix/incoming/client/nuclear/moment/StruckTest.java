package ua.zentix.incoming.client.nuclear.moment;

import java.util.List;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.Atmosphere.Length;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.nuclear.model.ThermalModel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** One decision for the whole scene, at the flash: what hides the young ball under the open sky changes nothing, and nothing rings without its blow. */
class StruckTest {
    private static final SceneClock.Devices CINEMA = new SceneClock.Devices(Length.LONG, Length.LONG, true, true);
    private static final double VISIBILITY = 20_000;

    /** What a person has of a ground burst {@code kt} at {@code metres}, {@code share} of the ball in sight, under a sky of that light level. */
    private static double light(double kt, double metres, double share, double sky) {
        double total = ThermalModel.transmittance(metres, VISIBILITY);
        return FlashLight.Person.of(FlashLight.finds(share, sky), ThermalModel.fluenceCalPerCm2(metres, kt, true, VISIBILITY), total, 1).strength();
    }

    private static Weights at(double t, double wave, double kt, Struck s) {
        return SceneClock.at(List.of(new SceneClock.Flash(t, wave, MushroomModel.rollUpSeconds(kt, true), s.strength(), s.ears(), s.since())), CINEMA);
    }

    /**
     * The strikes of the evening of 29.12: a ground ball that a ridge hides until it is hundreds of blocks across. The scene is the one of open ground in every weight and every
     * frame; it was a ring without a blow, no arm, lids that shut as the ball rose.
     */
    @Test
    void aRidgeChangesNothing() {
        for (double[] strike : new double[][]{{15, 2250, 8.9}, {15, 3860, 16.7}, {25, 5950, 26.7}}) {
            Struck open = new Struck(), ridge = new Struck();
            for (double t = 0; t < strike[2]; t += .05) {
                double burns = 1 - SceneClock.smooth(4, 10, t);
                open.light(t, light(strike[0], strike[1], 1, 15) * burns, true);
                ridge.light(t, light(strike[0], strike[1], SceneClock.smooth(1.5, 3, t), 15) * burns, true);
                assertEquals(at(t, strike[2], strike[0], open), at(t, strike[2], strike[0], ridge), "at " + t);
            }
            FlashLaw.Blows blows = new FlashLaw.Blows();
            assertTrue(blows.admit(FlashLaw.blow(at(0, strike[2], strike[0], ridge).ears(), ridge.ears(), Double.POSITIVE_INFINITY) * FlashLaw.before(strike[2])) > .9, "the blow of " + strike[1] + " blocks");
        }
    }

    @Test
    void aHouseUnderTheOpenSkyHidesNoFlashAndAClosedRoomDoes() {
        assertEquals(1, FlashLight.finds(0, 15), 1e-9);
        assertEquals(1, FlashLight.finds(1, 0), 1e-9);
        assertEquals(0, FlashLight.finds(0, 0), 0);
        assertTrue(FlashLight.finds(0, 14) > .7, "under a crown");
        for (int sky = 0; sky <= 7; sky++) assertEquals(0, FlashLight.finds(0, sky), 1e-9, "deep in a house or a mine's mouth, level " + sky);
        double last = 0;
        for (double sky = 0; sky <= 15; sky += .1) {
            double now = FlashLight.finds(.3, sky);
            assertTrue(now >= last && now - last < .5);
            last = now;
        }
    }

    /** No light, no blow, no ring; the light a room lets in later than a second leaves the ears alone and the eyes answer it. */
    @Test
    void nothingRingsWithoutItsBlow() {
        Struck s = new Struck();
        for (double t = 0; t < 1.5; t += .05) s.light(t, 0, true);
        assertEquals(0, s.ears(), 0);
        assertTrue(Double.isNaN(s.since()));
        s.light(1.5, 1, true);
        assertEquals(0, s.ears(), 0, "no second explosion a second and a half after the flash");
        assertEquals(1.5, s.since(), 1e-9);
        for (double t = 1.5; t < 9; t += .1) assertEquals(0, at(t, 9, 15, s).ears() + at(t, 9, 15, s).cutOff(), 0);
        assertTrue(at(1.7, 9, 15, s).eyesShut() > .9);
    }

    /** Within the first second a step out of a house still strikes, once. */
    @Test
    void aStepOutStrikesOnce() {
        Struck s = new Struck();
        s.light(0, 0, true);
        int blows = 0;
        double before = 0;
        for (double t = .05; t < 3; t += .05) {
            s.light(t, SceneClock.smooth(.2, .6, t), true);
            if (s.ears() > before) blows++;
            before = s.ears();
        }
        assertTrue(blows >= 1 && blows <= 2, blows + " blows");
        assertTrue(SceneClock.felt(s.ears()) > .3);
    }

    /** With the back to the flash the blow is less and stays the only one; turning round then shuts the eyes at that moment. */
    @Test
    void turningRound() {
        Struck s = new Struck();
        for (double t = 0; t < .5; t += .05) s.light(t, .35, false);
        double ears = s.ears();
        assertEquals(.35, ears, 0);
        assertTrue(Double.isNaN(s.since()));
        for (double t = .5; t < 4; t += .05) s.light(t, 1, true);
        assertEquals(.5, s.since(), 1e-9);
        assertEquals(ears, s.ears(), 0, "no second blow");
        assertTrue(at(1, 9, 15, s).ears() < at(1, 9, 15, s).power());
    }

    /** The first frame may be long: it is the flash all the same. */
    @Test
    void aLongFirstFrameIsStillTheFlash() {
        for (double frame : new double[]{0, .2, .5}) {
            Struck s = new Struck();
            s.light(frame, 1, true);
            assertEquals(0, s.since(), 0);
            assertEquals(1, s.ears(), 0);
        }
    }

    @Test
    void aBlowThatCouldNotSoundLeavesNoRing() {
        Struck s = new Struck();
        s.light(0, 1, true);
        s.unheard();
        for (double t = 1; t < 4; t += .1) s.light(t, 1, true);
        assertEquals(0, s.ears(), 0);
        assertFalse(at(1, 9, 15, s).quiet());
    }

    @Test
    void aReplaySoughtBehindTheFlashIsAsIfOneHadStoodThere() {
        Struck s = new Struck();
        s.stood(1, true);
        s.light(2, 1, true);
        Struck live = new Struck();
        live.light(0, 1, true);
        assertEquals(at(2, 9, 15, live), at(2, 9, 15, s));
    }

    /** Out of a mine onto the ground in one step, two seconds after the flash: light for the eyes from then on, and no ring that had no blow. */
    @Test
    void aCameraPutElsewhereBringsNoRing() {
        Struck s = new Struck();
        s.light(0, 0, true);
        s.moved(2, 1, true);
        assertEquals(0, s.ears(), 0);
        assertEquals(2, s.since(), 0);
        assertEquals(1, s.strength(), 0);
        Struck gone = new Struck();
        gone.light(0, 1, true);
        gone.moved(1.5, 0, true);
        assertEquals(0, gone.strength(), 0);
        assertEquals(1, gone.ears(), 0);
    }

    /** Who looks aside and back has the light come before the eyes anew: a body may answer it then, the lids go on by the clock. */
    @Test
    void asideAndBack() {
        Struck s = new Struck();
        s.light(0, 1, true);
        s.light(.3, 1, true);
        assertEquals(0, s.lately(), 0);
        s.light(.5, 0, false);
        assertFalse(s.stands());
        s.light(1.2, 1, true);
        assertTrue(s.stands());
        assertEquals(1.2, s.lately(), 0);
        assertEquals(0, s.since(), 0);
    }
}
