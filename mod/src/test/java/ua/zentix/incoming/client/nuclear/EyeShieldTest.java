package ua.zentix.incoming.client.nuclear;

import java.util.List;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.Atmosphere.Length;
import ua.zentix.incoming.client.nuclear.moment.SceneClock;
import ua.zentix.incoming.client.nuclear.moment.Weights;
import ua.zentix.incoming.nuclear.model.MushroomModel;

import static org.junit.jupiter.api.Assertions.*;

class EyeShieldTest {
    private static final double DT = 0.005;
    private static final List<Length> LENGTHS = List.of(Length.SHORT, Length.LONG);

    /** The arm of one who took the flash whole, by the scene's clock, {@code wave} s before the front. */
    static EyeShield.Arm at(double t, double wave, double kt, double strength, Length hand, double phase) {
        Weights w = SceneClock.at(List.of(new SceneClock.Flash(t, wave, MushroomModel.rollUpSeconds(kt, true), strength)), new SceneClock.Devices(Length.OFF, hand, false, false));
        return EyeShield.arm(w.armUp(), w.armHeld(), t, phase);
    }

    @Test
    void theArmComesUpHidesTheBallAndEndsAtRestInTime() {
        for (Length hand : LENGTHS) for (double kt : new double[]{1, 15, 1000}) for (double wave : new double[]{5, 13, 60}) {
            assertTrue(at(0.1, wave, kt, 1, hand, 1).down(), "a reaction first");
            assertTrue(at(0.7, wave, kt, 1, hand, 1).cover() > (kt == 1 ? 0 : 0.95));
            assertTrue(at(EyeShield.LONGEST, wave, kt, 1, hand, 1).down());
            assertTrue(at(wave, wave, kt, 1, hand, 1).down(), "the wave meets no arm");
        }
        assertTrue(at(3.5, 13, 15, 1, Length.LONG, 1).cover() > 0.99);
        assertEquals(0, at(2.2, 13, 15, 1, Length.SHORT, 1).cover(), 1e-9);
    }

    /** The view is free first; the arm sinks on under it. */
    @Test
    void itSinksOnUnderTheFreeView() {
        EyeShield.Arm free = at(4.85, 13, 15, 1, Length.LONG, 0);
        assertTrue(free.cover() < 0.01 && free.lift() > 0.5, free.toString());
    }

    @Test
    void theMovementIsContinuousAndBounded() {
        for (Length hand : LENGTHS) for (double s : new double[]{0.2, 0.5, 1}) for (double phase : new double[]{0, 2, 5}) {
            EyeShield.Arm before = at(0, 13, 15, s, hand, phase);
            for (double t = DT; t < 11; t += DT) {
                EyeShield.Arm a = at(t, 13, 15, s, hand, phase);
                assertEquals(before.lift(), a.lift(), 0.04, "lift at " + t);
                assertEquals(before.cover(), a.cover(), 0.04, "cover at " + t);
                for (double[] d : new double[][]{{before.x(), a.x()}, {before.y(), a.y()}, {before.roll(), a.roll()}}) {
                    assertEquals(d[0], d[1], 0.05, "drift at " + t);
                    assertTrue(Math.abs(d[1]) <= 1.1);
                }
                assertTrue(a.lift() >= 0 && a.lift() <= 1.07 && a.cover() >= 0 && a.cover() <= a.lift() + 1e-9);
                before = a;
            }
        }
    }

    @Test
    void aCutFromAnyMomentGoesDownWithoutAJump() {
        for (double from = 0; from < 7; from += 0.1) {
            double last = at(from, 13, 15, 1, Length.LONG, 3).lift();
            for (double u = DT; u <= EyeShield.CUT + DT; u += DT) {
                double now = at(from + u, 13, 15, 1, Length.LONG, 3).times(EyeShield.cut(u, EyeShield.CUT)).lift();
                assertEquals(last, now, 0.09);
                last = now;
            }
            assertEquals(0, last);
        }
        assertTrue(EyeShield.CUT <= 0.2);
    }

    /** The situation chooses the gesture: where the light is from the raised arm, and how bright. */
    @Test
    void theGestureFollowsTheLight() {
        assertEquals(EyeShield.Gesture.BROW, EyeShield.gesture(450, 0));
        assertEquals(EyeShield.Gesture.CLOSE, EyeShield.gesture(1050, 0));
        assertEquals(EyeShield.Gesture.STEEP, EyeShield.gesture(1050, 40));
        assertEquals(EyeShield.Gesture.OVER, EyeShield.gesture(450, -40));
    }

    /** Light at the eye, noons: 15 kt at 2 km 1050, at 10 km 31, at 25 km 3; 100 kt at 4 km 1050, at 40 km 4. */
    @Test
    void onlyABrightFlashBeforeTheEyesMakesOneFlinch() {
        assertEquals(1, EyeShield.strength(1050, 1, 0, true), 1e-9);
        double far = EyeShield.strength(31, 1, 0, true);
        assertTrue(far > 0.4 && far < 0.9, "15 kt at 10 km: " + far);
        assertEquals(0, EyeShield.strength(3, 1, 0, true));
        assertTrue(EyeShield.strength(3, 0, 0, true) > 0.4, "an eye open for the night");
        assertEquals(0, EyeShield.strength(0.2, 0, 0, true));
        assertEquals(0, EyeShield.strength(1050, 1, 0, false), "behind a wall");
        assertEquals(0, EyeShield.strength(1050, 1, 110, true), "behind the back");
        assertEquals(0, EyeShield.strength(1050, 1, 180, true));
        assertEquals(0, EyeShield.strength(0, 0, 0, true));
        double aside = EyeShield.strength(1050, 1, 80, true);
        assertTrue(aside > 0.3 && aside < 0.7, "beside the view: " + aside);
    }

    @Test
    void theStrengthIsSmooth() {
        for (double day : new double[]{0, 0.5, 1}) {
            double before = EyeShield.LEAST;
            for (double x = -1; x < 4; x += 0.01) {
                double s = EyeShield.strength(Math.pow(10, x), day, 0, true);
                if (s == 0) continue;
                assertEquals(before, s, 0.03);
                before = s;
            }
        }
        double before = 1;
        for (double angle = 0; angle <= 180; angle++) {
            double s = EyeShield.aside(angle);
            assertTrue(s <= before && before - s < 0.06);
            before = s;
        }
        assertEquals(0, before);
    }
}
