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
        // silent at first: it rises out of the dullness
        double t = HearingModel.RING_FROM_S + 0.05;
        while (HearingModel.ringingAfter(shift, t) > 0) t += 0.05;
        return t;
    }

    /** The tinnitus match heard through recruitment, at fixed points (the law: HearingModel.ringing). */
    @Test
    void ringingHearsTheShiftThroughRecruitment() {
        assertEquals(0, HearingModel.ringing(0), 0);
        assertEquals(-48.6, db(HearingModel.ringing(30)), 0.05);
        assertEquals(-40, db(HearingModel.ringing(50)), 1e-9);
        assertEquals(-20, db(HearingModel.ringing(70)), 1e-9);
        // beyond the game level the shift is capped as for the muffling: no louder than −20 dB at any dose
        assertEquals(-20, db(HearingModel.ringing(99)), 1e-9);
        assertEquals(-50, db(HearingModel.RING_QUIET), 1e-9);
    }

    @Test
    void ringingIsFaintAndShortAfterCloseBlasts() {
        double shahed = WeaponType.DRONE.spec().charge(), missile = WeaponType.MISSILE.spec().charge(), grad = WeaponType.ROCKET.spec().charge();
        double[][] cases = {{shahed, 30}, {missile, 30}, {missile, 13}, {grad, 13}};
        for (double[] c : cases) {
            double shift = HearingModel.shift(HearingModel.blastExposureAt(c[0], c[1]));
            double peak = db(HearingModel.ringPlayed(shift)), seconds = audibleSeconds(shift);
            System.out.printf(Locale.ROOT, "RINGING %.1f kg at %.0f m: shift %.1f dB, ring %.1f dB re game, audible %.1f s%n", c[0], c[1], shift, peak, seconds);
            assertTrue(HearingModel.rings(shift) && HearingModel.ringingAfter(shift, 3) > 0, "rings");
            assertTrue(peak <= -20 + 1e-9, "ring never louder than 20 dB under game sound");
            assertTrue(seconds > 0 && seconds <= 40, "rings, and only for seconds to tens of seconds: " + seconds);
        }
        // the hardest dose rings longest, about half a minute
        assertEquals(34.5, audibleSeconds(99), 0.1);
        // a Shahed 100 blocks away muffles but does not ring
        double far = HearingModel.shift(HearingModel.blastExposureAt(shahed, 100));
        assertFalse(HearingModel.rings(far));
    }

    /**
     * Played, the ring reaches the law's ceiling at the trauma threshold (5 psi) and starts where the law does: never above it, so never
     * longer than the hardest dose rang. It comes up between 0.6 and 2.8 s after the blast.
     */
    @Test
    void ringRisesOutOfTheDullnessUpToTheCeiling() {
        assertEquals(-20, db(HearingModel.ringPlayed(HearingModel.TRAUMA_SHIFT)), 1e-9);
        for (double shift = 0; shift < 100; shift++) {
            double played = HearingModel.ringPlayed(shift);
            assertEquals(HearingModel.rings(shift), played > 0);
            assertTrue(db(played) <= -20 + 1e-9);
            assertEquals(0, HearingModel.ringingAfter(shift, 0.5), 0);
        }
        assertTrue(HearingModel.ringingAfter(50, 1) < 0.2 * HearingModel.ringingAfter(50, 3));
        assertEquals(34.5, audibleSeconds(50), 0.1);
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

    /**
     * The ear as Deafness runs it ({@link HearingModel.Ear} for the muffling, {@link HearingModel.Ring} for the ringing),
     * a cruise missile 30 blocks away, the recovery clock in real time (the strike's show): the ring is gone within a
     * minute while the muffling stays; a far Shahed afterwards adds to the dose but does not ring again.
     */
    @Test
    void ringingEndsWhileTheMufflingStays() {
        HearingModel.Ear ear = new HearingModel.Ear();
        HearingModel.Ring ring = new HearingModel.Ring();
        double close = HearingModel.blastExposureAt(WeaponType.MISSILE.spec().charge(), 30);
        ear.blast(close, 0, 0);
        ring.blast(close);
        double loudest = 0, last = 0;
        int ticks = 0;
        for (; ticks < 60 * 20; ticks++) {
            double hour = ticks / 20.0 / 3600;
            last = ring.tick(ear.shift(hour, hour));
            loudest = Math.max(loudest, last);
            if (ticks == 30 * 20) {
                // a far Shahed: more dose, no new ring
                double far = HearingModel.blastExposureAt(WeaponType.DRONE.spec().charge(), 60);
                ear.blast(far, hour, hour);
                ring.blast(far);
            }
        }
        double first = loudest, hour = ticks / 20.0 / 3600, shift = ear.shift(hour, hour);
        assertTrue(first > HearingModel.RING_QUIET, () -> "rings at first: " + db(first));
        assertEquals(0, last, 0, "ring gone after a minute");
        assertTrue(HearingModel.loudnessLoss(shift) > 10, () -> "still muffled: " + HearingModel.loudnessLoss(shift) + " dB");
        // a new close blast rings again
        ring.blast(close);
        double again = 0;
        for (int i = 0; i < 40; i++) again = ring.tick(shift);
        assertTrue(again > 0);
        // another one while they ring renews the ring without a gap
        ring.blast(close);
        assertTrue(ring.tick(shift) >= again);
        ring.clear();
        assertEquals(0, ring.tick(shift), 0);
    }
}
