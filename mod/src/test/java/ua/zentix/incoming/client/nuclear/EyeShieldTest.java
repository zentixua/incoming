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

    record Now(float[] pose, float much) {
        double up() { return Math.clamp(pose[EyeShieldTakes.RAISED] * much, 0, 1); }
    }

    /** The arm of one who took the flash, by the scene's clock, {@code wave} s before the front. */
    static Now at(EyeShieldTakes.Take take, double t, double wave, double kt, double strength, Length hand, boolean mirrored) {
        Weights w = SceneClock.at(List.of(new SceneClock.Flash(t, wave, MushroomModel.rollUpSeconds(kt, true), strength)), new SceneClock.Devices(Length.OFF, hand, false, false));
        return new Now(take.at(t, w.letGo(), mirrored), (float) (w.armHeld() * EyeShield.captured(t, w.letGo())));
    }

    static List<EyeShieldTakes.Take> takes() {
        return java.util.stream.Stream.concat(EyeShieldTakes.of(false).stream(), EyeShieldTakes.of(true).stream()).toList();
    }

    @Test
    void fourOfTheRightArmTwoOfTheLeft() {
        assertEquals(4, EyeShieldTakes.of(false).size());
        assertEquals(2, EyeShieldTakes.of(true).size());
    }

    @Test
    void everyTakeComesUpHidesTheBallAndEndsInTime() {
        for (var take : takes()) for (Length hand : LENGTHS) for (double kt : new double[]{15, 1000}) for (double wave : new double[]{13, 60}) {
            assertTrue(at(take, 0.1, wave, kt, 1, hand, false).up() < 0.05, "a reaction first");
            assertTrue(at(take, 0.75, wave, kt, 1, hand, false).up() > 0.7, "up");
            assertEquals(0, at(take, EyeShield.LONGEST, wave, kt, 1, hand, false).much());
            assertEquals(0, at(take, wave, wave, kt, 1, hand, false).much(), "the wave meets no arm");
        }
        for (var take : takes()) {
            // the forearm before the middle of the view as long as the ball is to be hidden: elbow on the arm's own side and low, the hand beyond the middle, near
            for (double t = 1.5; t < 3.9; t += 0.1) {
                float[] c = at(take, t, 13, 15, 1, Length.LONG, false).pose;
                float m = take.left() ? -1 : 1;
                assertTrue(m * c[0] > 0.12 && c[1] < -0.25 && m * c[3] < 0 && c[4] > 0.05 && c[2] < -0.3 && c[5] < -0.25, "at " + t + ": " + java.util.Arrays.toString(c));
                float k = (c[4]) / (c[4] - c[1]), x = c[3] + (c[0] - c[3]) * k, z = c[5] + (c[2] - c[5]) * k;
                assertTrue(Math.abs(x / z) < 0.45, "off the ball at " + t + ": " + x + " " + z);
            }
            assertTrue(at(take, 4.8, 13, 15, 1, Length.LONG, false).up() < 0.15, "the view is free");
            assertTrue(at(take, 1.75, 13, 15, 1, Length.SHORT, false).up() < 0.15);
        }
    }

    /** A reflex too covers the ball before it sinks: by every recording, on either side, for .3 s at least. */
    @Test
    void everyReflexCoversTheBall() {
        for (var take : takes()) for (boolean mirrored : new boolean[]{false, true}) {
            double covered = 0;
            for (double t = 0; t < 2; t += DT) {
                Now a = at(take, t, 13, 15, 1, Length.SHORT, mirrored);
                var ends = EyeShield.forearm(a.pose, a.much, take.left() != mirrored, new org.joml.Quaternionf());
                // where the forearm's axis passes the middle of the view, as slopes of it; its half thickness less the ball's radius at 3 km
                double ex = ends[0].x / -ends[0].z, ey = ends[0].y / -ends[0].z, dx = ends[1].x / -ends[1].z - ex, dy = ends[1].y / -ends[1].z - ey;
                double k = -(ex * dx + ey * dy) / (dx * dx + dy * dy), depth = -(ends[0].z + (ends[1].z - ends[0].z) * k);
                if (ends[0].z < -.05 && k > 0 && k < 1 && Math.hypot(ex + dx * k, ey + dy * k) < .125 * 1.15 / depth - .06) covered += DT;
            }
            assertTrue(covered > 0.3, "recording met at " + take.met() + (take.left() ? " left" : " right") + ": covered for " + covered + " s");
        }
    }

    @Test
    void theMovementIsContinuous() {
        for (var take : takes()) for (Length hand : LENGTHS) for (double wave : new double[]{4, 13}) {
            Now before = at(take, 0, wave, 15, 1, hand, false);
            for (double t = DT; t < 11; t += DT) {
                Now a = at(take, t, wave, 15, 1, hand, false);
                assertEquals(before.much, a.much, 0.05, "at " + t);
                for (int c = 0; c < EyeShieldTakes.CHANNELS; c++) assertEquals(before.pose[c] * before.much, a.pose[c] * a.much, 0.09, "channel " + c + " at " + t);
                before = a;
            }
        }
    }

    /** A second after its wave a scene is no more, and its instants are not numbers: the arm is down, the game's own hand where it was, and a new flash gets its own movement. */
    @Test
    void withoutASceneTheArmIsDown() {
        Weights none = Weights.QUIET;
        assertEquals(0, EyeShield.captured(3, none.letGo()));
        assertEquals(0, (float) (none.armHeld() * EyeShield.captured(3, none.letGo())));
        assertTrue(EyeShield.over(3, none.letGo()));
        assertTrue(EyeShield.over(6, 4) && !EyeShield.over(3, 4));
    }

    /** A second flash after the first arm is down holds it up by its own instant. */
    @Test
    void aLaterFlashLetsGoByItself() {
        var on = new SceneClock.Devices(Length.OFF, Length.LONG, false, false);
        double roll = MushroomModel.rollUpSeconds(15, true);
        var first = new SceneClock.Flash(10, 40, roll, 1);
        var second = new SceneClock.Flash(1, 40, roll, 1);
        Weights w = SceneClock.at(List.of(first, second), on);
        assertTrue(w.armHeld() > 0.99 && w.letGo() < 3.5, w.toString());
    }

    @Test
    void mirroredIsTheOtherSide() {
        var take = EyeShieldTakes.of(false).getFirst();
        float[] a = take.at(2, 4, false), b = take.at(2, 4, true);
        assertEquals(-a[0], b[0]);
        assertEquals(a[1], b[1]);
        assertEquals(-a[EyeShieldTakes.ASIDE], b[EyeShieldTakes.ASIDE]);
        assertEquals(a[EyeShieldTakes.BOW], b[EyeShieldTakes.BOW]);
    }

    @Test
    void aCutIsQuickAndWhole() {
        assertEquals(1, EyeShield.cut(0, EyeShield.CUT));
        assertEquals(0, EyeShield.cut(EyeShield.CUT, EyeShield.CUT));
        assertTrue(EyeShield.CUT <= 0.2);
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
