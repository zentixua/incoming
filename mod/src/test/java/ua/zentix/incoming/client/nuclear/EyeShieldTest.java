package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EyeShieldTest {
    private static final double DT = 0.005;

    private static EyeShield.Arm at(EyeShield.Flinch f, double t, double left) {
        return new EyeShield.Sum().add(f, t, left).arm();
    }

    @Test
    void theArmComesUpHoldsAndEndsAtRestInTime() {
        for (double s = EyeShield.LEAST; s <= 1; s += 0.05) for (double angle : new double[]{0, 60, 85}) {
            EyeShield.Flinch f = EyeShield.flinch(s, angle, 1);
            assertTrue(f.delay() >= 0.15 && f.delay() <= (angle == 0 ? 0.25 : 0.4), "reaction " + f.delay());
            assertTrue(f.hold() >= 1.5 && f.hold() <= 2.5);
            assertTrue(f.ends() <= EyeShield.LONGEST, "lasts " + f.ends());
            assertTrue(at(f, f.delay(), 1).down());
            assertTrue(at(f, f.ends(), 1).down());
            assertTrue(at(f, f.ends() + 3, 1).down());
            assertTrue(at(f, f.delay() + EyeShield.RISE, 1).lift() > 0.95 * f.lift());
        }
    }

    @Test
    void theMovementIsContinuousAndBounded() {
        for (double s : new double[]{0.2, 0.5, 1}) {
            EyeShield.Flinch f = EyeShield.flinch(s, 0, 2);
            EyeShield.Arm before = at(f, 0, 1);
            for (double t = DT; t < EyeShield.LONGEST + 1; t += DT) {
                EyeShield.Arm a = at(f, t, 1);
                // 0.3 s up: at most a few hundredths in 5 ms
                assertEquals(before.lift(), a.lift(), 0.045, "lift at " + t);
                assertEquals(before.cover(), a.cover(), 0.045, "cover at " + t);
                for (double[] d : new double[][]{{before.x(), a.x()}, {before.y(), a.y()}, {before.roll(), a.roll()}}) {
                    assertEquals(d[0], d[1], 0.12, "tremble at " + t);
                    assertTrue(Math.abs(d[1]) <= 1.1);
                }
                assertTrue(a.lift() >= 0 && a.lift() <= 1.07 && a.cover() >= 0 && a.cover() <= a.lift() + 1e-9);
                before = a;
            }
        }
    }

    /** First the arm leaves the brow, still raised; then it sinks. */
    @Test
    void itOpensInTwoStages() {
        EyeShield.Flinch f = EyeShield.flinch(1, 0, 0);
        double opened = f.delay() + EyeShield.RISE + f.hold() + 0.8 * EyeShield.OPEN;
        assertTrue(at(f, opened, 1).cover() < 0.15);
        assertTrue(at(f, opened, 1).lift() > 0.85);
    }

    @Test
    void aCutFromAnyMomentGoesDownWithoutAJump() {
        EyeShield.Flinch f = EyeShield.flinch(1, 0, 3);
        for (double from = 0; from < f.ends(); from += 0.1) {
            double last = at(f, from, 1).lift();
            for (double u = DT; u <= EyeShield.CUT + DT; u += DT) {
                double now = at(f, from + u, EyeShield.cut(u, EyeShield.CUT)).lift();
                assertEquals(last, now, 0.09);
                last = now;
            }
            assertEquals(0, last);
        }
        assertTrue(EyeShield.CUT <= 0.2);
    }

    /** A salvo: the arm stays up through all of it, whenever the next one comes, and comes down once. */
    @Test
    void aSalvoIsOneMovement() {
        EyeShield.Flinch f = EyeShield.flinch(1, 0, 3), g = EyeShield.flinch(1, 0, 4);
        for (double gap = 0.1; gap < f.ends(); gap += 0.2) {
            double before = 0;
            boolean up = false;
            for (double t = 0; t < gap + g.ends() + 0.1; t += DT) {
                double now = new EyeShield.Sum().add(f, t, 1).add(g, t - gap, 1).arm().lift();
                assertEquals(before, now, 0.045);
                if (gap < f.delay() + f.hold() && t > f.delay() + EyeShield.RISE && t < gap + g.delay() + EyeShield.RISE + g.hold())
                    assertTrue(now > 0.97, "gap " + gap + " at " + t + ": " + now);
                before = now;
                up |= now > 0.9;
            }
            assertTrue(up);
            assertEquals(0, before);
        }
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
        assertTrue(EyeShield.flinch(aside, 80, 0).delay() > EyeShield.flinch(1, 0, 0).delay() + 0.1, "and later");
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
