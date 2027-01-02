package ua.zentix.incoming.client.nuclear;

import java.util.List;
import org.joml.Vector3f;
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
        EyeShieldPlan plan = plan(hand, new SceneClock.Flash(t, wave, MushroomModel.rollUpSeconds(kt, true), strength));
        return new Now(take.at(t, plan.down(), mirrored), plan.much());
    }

    private static EyeShieldPlan plan(Length hand, SceneClock.Flash... flashes) {
        return EyeShieldPlan.of(List.of(flashes), List.of(flashes), new SceneClock.Devices(Length.OFF, hand, false, false));
    }

    static List<EyeShieldTakes.Take> takes() {
        return java.util.stream.Stream.concat(EyeShieldTakes.of(false).stream(), EyeShieldTakes.of(true).stream()).toList();
    }

    /** The numbers of the recordings as they were baked, whole numbers in their order, have this SHA-256. */
    @Test
    void theTakesKeepEveryBit() throws Exception {
        var sum = java.security.MessageDigest.getInstance("SHA-256");
        for (boolean left : new boolean[]{false, true}) for (var take : EyeShieldTakes.of(left)) for (float[] row : take.up()) for (float v : row) {
            int i = Math.round(v * 4096);
            assertEquals(v, i / 4096f);
            sum.update((byte) (i >> 8));
            sum.update((byte) i);
        }
        assertEquals("f68b0c894e61f73833ab3947be739cb197d606a9050cb8f11cc7f4f90328f700", java.util.HexFormat.of().formatHex(sum.digest()));
    }

    @Test
    void fourOfTheRightArmTwoOfTheLeft() {
        assertEquals(4, EyeShieldTakes.of(false).size());
        assertEquals(2, EyeShieldTakes.of(true).size());
    }

    /** How far the ball's edge, 15 kt at 3 km, is from under the forearm, slopes of the view: 0 it is just met, below −.12 hidden whole. */
    private static double out(Now a, boolean left) {
        var ends = EyeShield.forearm(a.pose, a.much, left, new org.joml.Quaternionf());
        double ex = ends[0].x / -Math.min(ends[0].z, -.05f), ey = ends[0].y / -Math.min(ends[0].z, -.05f), dx = ends[1].x / -ends[1].z - ex, dy = ends[1].y / -ends[1].z - ey;
        double k = Math.clamp(-(ex * dx + ey * dy) / (dx * dx + dy * dy), 0, 1), depth = -(ends[0].z + (ends[1].z - ends[0].z) * k);
        return Math.hypot(ex + dx * k, ey + dy * k) - .125 * 1.15 / depth + .06;
    }

    /** Both lengths, each hand: hidden first, then the ball comes out from under the hand at the first sight and stays free, and the arm takes its time to leave the picture. */
    @Test
    void theBallIsMetUnderTheHandAndNeverHiddenAgain() {
        for (var take : takes()) for (boolean mirrored : new boolean[]{false, true}) for (Length hand : LENGTHS) for (double wave : new double[]{3, 5, 13, 60}) {
            String here = hand + ", wave " + wave + ", met at " + take.met() + (take.left() ? " left" : " right");
            Weights w = SceneClock.at(List.of(new SceneClock.Flash(1, wave, MushroomModel.rollUpSeconds(15, true), 1)), new SceneClock.Devices(Length.OFF, hand, false, false));
            double hidden = 0, met = Double.NaN, free = Double.NaN;
            for (double t = .3; t < w.gone(); t += DT) {
                double out = out(at(take, t, wave, 15, 1, hand, mirrored), take.left() != mirrored);
                if (out < -.02 && Double.isNaN(met) && t < w.letGo() + 1.5) hidden += DT;
                if (hidden > 0 && out > 0 && t > w.letGo() && Double.isNaN(met)) met = t;
                if (!Double.isNaN(met) && out > .12 && Double.isNaN(free)) free = t;
                if (!Double.isNaN(free)) assertTrue(out > .08, here + ": hidden again at " + t);
            }
            assertTrue(hidden > (wave > 6 ? .25 : .15), here + ": hidden for only " + hidden + " s");
            double lowers = w.gone() - w.letGo();
            // at the first sight; an actor whose arm lies lower shows its edge a little earlier, and so does one whom a near wave leaves no time to raise it whole
            assertTrue(met > w.letGo() + (hand == Length.LONG && w.letGo() > take.met() ? .2 : .05) * lowers && met < w.letGo() + .52 * lowers, here + ": met at " + met + ", let go at " + w.letGo() + " for " + lowers);
            assertTrue(free - met < .3 * lowers, here + ": met at " + met + ", free at " + free);
            if (hand == Length.LONG && wave > 10) assertTrue(lowers > 2.4 && lowers < 2.8);
            if (hand == Length.SHORT && wave > 10) assertTrue(lowers > 1 && lowers < 1.5);
            // out of the picture at the end, and nothing left of it at the wave
            Now last = at(take, w.gone(), 60, 15, 1, hand, mirrored);
            var ends = EyeShield.forearm(last.pose, last.much, take.left() != mirrored, new org.joml.Quaternionf());
            if (wave == 60) assertTrue(ends[1].y / -ends[1].z < -.9, here + ": " + ends[1]);
            assertEquals(0, at(take, wave, wave, 15, 1, hand, mirrored).much());
        }
    }

    /** The way down is no fall: it creeps first, then goes evenly. */
    @Test
    void theHandSinksAsThePersonMeasured() {
        assertEquals(0, EyeShieldTakes.sunk(0), 1e-9);
        assertEquals(1, EyeShieldTakes.sunk(1), 1e-9);
        double before = 0;
        for (double v = .01; v <= 1; v += .01) {
            double now = EyeShieldTakes.sunk(v);
            assertTrue(now >= before - 1e-3 && now - before < .02, "at " + v);
            before = now;
        }
        assertTrue(EyeShieldTakes.sunk(.2) < .1);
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

    /** Long after its wave, or with one that has none for this body, the arm is down and over: the game's own hand is where it was. */
    @Test
    void withoutASceneTheArmIsDown() {
        double roll = MushroomModel.rollUpSeconds(15, true);
        for (Length hand : LENGTHS) for (double age : new double[]{4, 6, 9}) {
            EyeShieldPlan p = plan(hand, new SceneClock.Flash(age, 3, roll, 1));
            assertTrue(p.over() && p.much() == 0 && p.hides() == 0, p.toString());
        }
        EyeShieldPlan p = plan(Length.LONG, new SceneClock.Flash(2, Double.NEGATIVE_INFINITY, roll, 1));
        assertTrue(p.over() && p.much() == 0, p.toString());
    }

    /** A salvo is one movement without a jump, whatever comes when, how strong and how near; and a flash that finds the arm coming down brings it up again. */
    @Test
    void aSalvoIsOneMovement() {
        for (var take : takes()) for (Length hand : LENGTHS) for (double first : new double[]{.3, 1}) for (double second : new double[]{.3, 1}) for (double gap = .3; gap < 7; gap += .2)
            salvo(take, hand, first, second, gap, 20 + gap, 20);
        // the second one is nearer: its wave ends the scene of both
        var take = EyeShieldTakes.of(false).getFirst();
        for (Length hand : LENGTHS) for (double second : new double[]{.6, 1}) for (double wave : new double[]{3, 4, 6}) for (double gap = .3; gap < 7; gap += .1) salvo(take, hand, 1, second, gap, 25, wave);
    }

    private static void salvo(EyeShieldTakes.Take take, Length hand, double first, double second, double gap, double wave1, double wave2) {
        double roll = MushroomModel.rollUpSeconds(15, true);
        String here = hand + ", " + first + " then " + second + " after " + gap + ", waves " + wave1 + " and " + wave2 + ", met at " + take.met();
        Vector3f before = null;
        boolean over = false, covered = false;
        for (double t = 0; t < gap + 5 && !over; t += DT) {
            var a = new SceneClock.Flash(t, wave1, roll, first);
            var b = new SceneClock.Flash(t - gap, wave2, roll, second);
            EyeShieldPlan p = t < gap ? plan(hand, a) : plan(hand, a, b);
            Vector3f tip = EyeShield.forearm(take.at(t, p.down(), false), p.much(), take.left(), new org.joml.Quaternionf())[1];
            // the space before the eyes is twice the real one: 3.8 m/s, a hand in a reflex
            if (before != null && !(tip.distance(before) < (wave2 < 6 ? .05 : .038))) fail(here + ": a jump of " + tip.distance(before) + " at " + t);
            before = tip;
            over = p.over();
            if (over && t < gap) covered = true; // the second gets a movement of its own
            if (t > gap + .4 && t < gap + .9) covered |= p.hides() > (second < 1 ? .35 : .85); // a weak light raises less than the whole arm
        }
        if (wave2 >= 6) assertTrue(covered, here + ": the second flash finds no arm");
    }

    /** What a person remembers makes the movement shorter from its beginning, never in the middle of it. */
    @Test
    void anOldFlashShortensFromTheStart() {
        double roll = MushroomModel.rollUpSeconds(15, true);
        for (Length hand : LENGTHS) for (double gap = 5; gap < 12; gap += .5) {
            double before = 0;
            for (double t = 0; t < 8; t += DT) {
                var b = new SceneClock.Flash(t, 20, roll, 1);
                EyeShieldPlan p = EyeShieldPlan.of(List.of(b), List.of(b, new SceneClock.Flash(t + gap, 20, roll, 1)), new SceneClock.Devices(Length.OFF, hand, false, false));
                assertTrue(p.down() >= before && p.down() - before < .02, hand + ", " + gap + " s after another: " + before + " to " + p.down() + " at " + t);
                before = p.down();
            }
        }
    }

    @Test
    void mirroredIsTheOtherSide() {
        var take = EyeShieldTakes.of(false).getFirst();
        float[] a = take.at(2, .3, false), b = take.at(2, .3, true);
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
        assertEquals(1, EyeShield.strength(1050, 1, 0), 1e-9);
        double far = EyeShield.strength(31, 1, 0);
        assertTrue(far > 0.4 && far < 0.9, "15 kt at 10 km: " + far);
        assertEquals(0, EyeShield.strength(3, 1, 0));
        assertTrue(EyeShield.strength(3, 0, 0) > 0.4, "an eye open for the night");
        assertEquals(0, EyeShield.strength(0.2, 0, 0));
        assertEquals(0, EyeShield.strength(1050, 1, 110), "behind the back");
        assertEquals(0, EyeShield.strength(1050, 1, 180));
        assertEquals(0, EyeShield.strength(0, 0, 0));
        double aside = EyeShield.strength(1050, 1, 80);
        assertTrue(aside > 0.3 && aside < 0.7, "beside the view: " + aside);
    }

    @Test
    void theStrengthIsSmooth() {
        for (double day : new double[]{0, 0.5, 1}) {
            double before = EyeShield.LEAST;
            for (double x = -1; x < 4; x += 0.01) {
                double s = EyeShield.strength(Math.pow(10, x), day, 0);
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

    /** An arm that begins late goes the same way up, without a jump, and lets go with the clock. */
    @Test
    void aLateArmIsTheSameMovement() {
        double roll = MushroomModel.rollUpSeconds(15, true);
        var take = EyeShieldTakes.of(false).getFirst();
        double letGo = SceneClock.of(new SceneClock.Flash(1, 9, roll, 1), List.of(new SceneClock.Flash(1, 9, roll, 1)), new SceneClock.Devices(Length.LONG, Length.LONG, true, true)).letGo();
        for (double since = .1; since < letGo - SceneClock.RAISES; since += .2) {
            Vector3f before = null;
            double hides = 0;
            for (double t = since; t < 7; t += DT) {
                var f = new SceneClock.Flash(t, 9, roll, 1, 0, since);
                EyeShieldPlan p = EyeShieldPlan.of(List.of(f), List.of(f), new SceneClock.Devices(Length.LONG, Length.LONG, true, true)), of = EyeShieldPlan.of(List.of(new SceneClock.Flash(t, 9, roll, 1)), List.of(f), new SceneClock.Devices(Length.LONG, Length.LONG, true, true));
                Vector3f tip = EyeShield.forearm(take.at(t - since, p.down(), false), p.much(), false, new org.joml.Quaternionf())[1];
                if (before != null) assertTrue(tip.distance(before) < .05, "from " + since + ": a jump of " + tip.distance(before) + " at " + t);
                else assertEquals(0, p.much(), 0);
                before = tip;
                hides = Math.max(hides, p.hides());
                assertEquals(of.down(), p.down(), 1e-9);
            }
            assertTrue(hides > .7, "from " + since + ": hides " + hides);
        }
    }
}
