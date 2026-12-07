package ua.zentix.incoming.nuclear.model;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ear ringing after a close blast (guide: faint, heard only when it is quiet, short): its loudness goes through the same
 * recruitment as game sound ({@link HearingModel#loudnessLoss}), it stays well under game sound, and it fades within
 * tens of seconds of real time while the muffling keeps its hours-long recovery.
 */
class RingingTest {
    /** Ringing level re game sound, dB; −∞ when silent. */
    private static double db(double ratio) {
        return ratio > 0 ? 20 * Math.log10(ratio) : Double.NEGATIVE_INFINITY;
    }

    /** Real seconds the ring stays audible after a blast giving shift {@code shift} dB. */
    private static double audibleSeconds(double shift) {
        double t = 0;
        while (HearingModel.ringingAfter(shift, t) > 0) t += 0.05;
        return t;
    }

    @Test
    void ringingHearsTheShiftThroughRecruitment() {
        // a tone at shift + 15 dB, heard as game sound is: L' = (L − s)·100/(100 − s)
        for (double s = 1; s <= 70; s += 1) {
            double heard = (s + HearingModel.TINNITUS_SL - s) * HearingModel.DISCOMFORT / (HearingModel.DISCOMFORT - s);
            assertEquals(heard - HearingModel.LEVEL, db(HearingModel.ringing(s)), 1e-9);
            // the same law as the muffling: a game sound at LEVEL comes out quieter by loudnessLoss
            double game = (HearingModel.LEVEL - s) * HearingModel.DISCOMFORT / (HearingModel.DISCOMFORT - s);
            assertEquals(HearingModel.LEVEL - HearingModel.loudnessLoss(s), game, 1e-9);
        }
        assertEquals(-48.6, db(HearingModel.ringing(30)), 0.1);
        assertEquals(-40, db(HearingModel.ringing(50)), 1e-9);
        assertEquals(-20, db(HearingModel.ringing(70)), 1e-9);
        // beyond the game level the shift is capped as for the muffling: no louder than −20 dB at any dose
        assertEquals(HearingModel.ringing(70), HearingModel.ringing(99), 0);
        assertEquals(0, HearingModel.ringing(0), 0);
    }

    @Test
    void ringingIsFaintAndShortAfterCloseBlasts() {
        double shahed = WeaponType.DRONE.spec().charge(), missile = WeaponType.MISSILE.spec().charge(), grad = WeaponType.ROCKET.spec().charge();
        double[][] cases = {{shahed, 30}, {missile, 30}, {missile, 13}, {grad, 13}};
        for (double[] c : cases) {
            double shift = HearingModel.shift(HearingModel.blastExposureAt(c[0], c[1]));
            double peak = db(HearingModel.ringingAfter(shift, 0)), seconds = audibleSeconds(shift);
            System.out.printf(Locale.ROOT, "RINGING %.1f kg at %.0f m: shift %.1f dB, ring %.1f dB re game, audible %.1f s%n", c[0], c[1], shift, peak, seconds);
            assertTrue(peak <= -20 + 1e-9, "ring never louder than 20 dB under game sound");
            assertTrue(seconds > 0 && seconds <= 40, "rings, and only for seconds to tens of seconds: " + seconds);
        }
        // the hardest dose rings longest, about half a minute
        assertEquals(34.5, audibleSeconds(99), 0.1);
        // a Shahed 100 blocks away muffles but does not ring
        double far = HearingModel.shift(HearingModel.blastExposureAt(shahed, 100));
        assertFalse(HearingModel.rings(far));
    }

    /** Guide (nuke.md): at 15 kt the ears ring within about 2 km of a surface burst, in the open. */
    @Test
    void fifteenKilotonsRingWithinAboutTwoKilometres() {
        double lo = 500, hi = 5000;
        for (int i = 0; i < 60; i++) {
            double mid = 0.5 * (lo + hi);
            double pa = 1000 * BlastModel.kpa(HobBlast.psi(mid, 0, 15));
            if (HearingModel.rings(HearingModel.shift(HearingModel.exposure(pa)))) lo = mid;
            else hi = mid;
        }
        System.out.printf(Locale.ROOT, "RINGING 15 kt surface burst rings out to %.0f m%n", lo);
        double range = lo;
        assertTrue(range > 1700 && range < 2300, () -> "ring range " + range);
    }

    @Test
    void ringingFadesWhileTheMufflingStays() {
        double shift = 60;
        assertTrue(HearingModel.ringingAfter(shift, 0) > HearingModel.ringingAfter(shift, 10));
        assertEquals(0, HearingModel.ringingAfter(shift, 60), 0);
        // the threshold shift (muffling) after a minute is unchanged
        assertTrue(HearingModel.shiftAfter(shift, 1 / 60.0) > 55);
    }
}
