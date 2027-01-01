package ua.zentix.incoming.client.matter.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ua.zentix.incoming.nuclear.model.MushroomModel;
import org.junit.jupiter.api.Test;
import ua.zentix.matter.MatterEngine;
import ua.zentix.matter.source.Shape;

class MushroomTest {
    /** A cap of a few cells is a box, one of very many falls apart: a tenth of the ball, a fifth of the grown cap, at every yield and map scale. */
    @Test
    void capIsAsManyCellsAcrossWhileItGrows() {
        for (double kt : new double[]{.1, 1, 15, 100, 1000}) for (double scale : new double[]{.1, 1}) {
            var cap = Mushroom.cap(kt, 0, true, scale, 1 / scale, 4, 0); var cell = Mushroom.cell(kt, 0, true, scale);
            double young = cap.apply(scale).radius(), grown = cap.apply(60 * scale).radius(); assertEquals(young / 10, cell.applyAsDouble(young), .003 * young);
            assertEquals(grown / 5, cell.applyAsDouble(grown), 1e-9);
        }
    }

    /** The engine turns the ring by the speed the law's cloud rises at: from the ball on, up, with the wind, slower as it nears its height, and none once there. */
    @Test
    void ringTurnsAsFastAsItRises() {
        for (double scale : new double[]{.1, 1}) {
            var cap = Mushroom.cap(15, 0, true, scale, 1 / scale, 4, 0); float[] young = new float[4], late = new float[4], still = new float[4];
            MatterEngine.rolls(cap, 15 * scale, young, 0); MatterEngine.rolls(cap, 120 * scale, late, 0); MatterEngine.rolls(cap, 3000 * scale, still, 0);
            assertTrue(young[1] > 50 && young[1] < 200, "at 15 s " + young[1]); assertTrue(late[1] < young[1] && late[1] > 0, "at 120 s " + late[1]); assertEquals(0, still[1], 1e-6);
            assertTrue(young[0] > 0 && young[0] < young[1], "widens " + young[0]); assertTrue(young[2] >= 0 && young[2] < young[1], "grows " + young[2]); assertTrue(young[3] > .4 * cap.apply(15 * scale).radius() && young[3] <= 1.01 * cap.apply(15 * scale).radius(), "flat " + young[3]);
        }
    }

    /** Buoyancy is a volume by an acceleration, m⁴/s²: at a tenth of the size and ten times the pace a heap of dust at the foot rises its own height in a tenth of the time. */
    @Test
    void heapsAtTheFootRiseByTheScale() {
        for (double hob : new double[]{0, 160}) {
            double large = heat(hob, 1), small = heat(hob, .1); assertTrue(large > 0); assertEquals(1, small / (large * Math.pow(.1, 4) * 100), .02, "burst at " + hob + " m");
        }
    }




    /** By film of Fizeau, 11 kt on a tower: the cloud cools without a leap, and nothing burns after 14 s. */
    @Test
    void theFireGoesOutWithoutALeap() {
        for (double scale : new double[]{.1, 1}) {
            var cap = Mushroom.cap(11, 152, false, scale, 1 / scale, 0, 0); double last = 1e9;
            for (double t = 0; t < 14; t += .1) {
                float[] hot = Mushroom.hot(t * scale, 11, false, scale, 1 / scale, cap); double k = hot.length == 0 ? 0 : hot[4]; assertTrue(k <= last, "at " + t); assertTrue(k == 0 ? last < 1100 : last > 1e8 || last - k < 400, "at " + t + " s " + last + " to " + k); last = k;
            }
            assertEquals(0, last, 0);
        }
    }

    /** One cap on one stem, whatever the height of the burst: the only gas given under the cap is what is left there of the ball in its first seconds, and the stem goes up into the cap. */
    @Test
    void oneCapOnOneStem() {
        for (double hob : new double[]{0, 160, 600}) {
            var cap = Mushroom.cap(15, hob, hob == 0, 1, 1, 0, 0); int columns = 0;
            for (var e : Mushroom.of(15, hob, hob == 0, 1, 1, 0, 0, Ground.SOIL).emitters()) for (double t = 14; t < 40; t += 2) {
                Shape at = e.shape(t), c = cap.apply(t); if (at.kind() == Shape.Kind.COLUMN) { columns++; continue; }
                if (e.share(t + .1) > e.share(t) && at.radius() > .5 * c.radius()) assertTrue(at.y() > c.y() - c.height() || at.y() < .2 * c.y(), "burst at " + hob + ", " + t + " s: " + at.y() + " under " + c.y());
            }
            assertTrue(hob > 500 || columns > 0);
        }
    }

    /** Dust far away is lit by what comes out of the cloud, not by the core inside it: at night, to an eye that adapts to the same light, it got brighter from 5 s to 9 s beside a cloud that had gone dark. */
    @Test
    void theCoreInsideTheCloudLightsNoFarDust() {
        var cap = Mushroom.cap(15, 0, true, 1, 1, 0, 0); double[] light = new double[9]; double last = 1e9;
        for (double t = 3; t <= 16; t++) {
            var s = ua.zentix.incoming.nuclear.model.MushroomModel.shape(t, 15, 0, true); Mushroom.shine(s, 15, true, cap.apply(t), 1, light); double[] skin = new double[4]; ua.zentix.incoming.nuclear.model.FlashLight.source(s, 15, true, skin);
            double away = 1500, dark = 1 / 1200., seen = light[4] * (1 - light[7]) * Math.pow(light[3] / away, 2) / (dark + skin[3] * ua.zentix.incoming.nuclear.model.FlashLight.dilution(s.capR(), away));
            assertTrue(seen <= 1.05 * last || t < 7 && seen < 4, "at " + t + " s " + seen + " after " + last); if (t >= 9) assertTrue(seen < 1, "at " + t + " s " + seen); last = seen;
        }
    }

    /** While the ball is drawn whole its gas shines to its top and sides, but not what is thrown out along the ground beside its foot: that stood there as white scraps. Once the ball has given way the cap shines to its sides. */
    @Test
    void gasBesideTheFootOfAWholeBallIsDark() {
        var cap = Mushroom.cap(15, 0, true, 1, 1, 0, 0); double seconds = ua.zentix.incoming.nuclear.model.MushroomModel.rollUpSeconds(15, true);
        for (double t = 1.8; t < .2 * seconds; t += .1) {
            float[] hot = Mushroom.hot(t, 15, true, 1, 1, cap); var ball = cap.apply(t); double r = ball.radius();
            for (double up = 0; up < .28; up += .05) assertTrue(far(hot, 1.07 * r, up * r) > Mushroom.EDGE, "scraps at " + t + ", " + up); assertTrue(far(hot, 0, ball.y() + 1.1 * r) < Mushroom.FULL, "top at " + t); assertTrue(far(hot, 1.05 * r, ball.y()) < Mushroom.EDGE, "side at " + t);
        }
        for (double hob : new double[]{160, 600}) {
            var high = Mushroom.cap(15, hob, false, 1, 1, 0, 0); assertEquals(high.apply(2.6).y(), Mushroom.hot(2.6, 15, false, 1, 1, high)[1], .05 * high.apply(2.6).radius(), "a ball clear of the ground shines all round, burst at " + hob);
        }
        float[] open = Mushroom.hot(.35 * seconds, 15, true, 1, 1, cap); assertTrue(open[3] > 1.2 * cap.apply(.35 * seconds).radius());
    }

    /** A ball high over the ground shines from little heat all over, down to its lower side, but not the stem's top that comes up to it. */
    @Test
    void highBallShinesAllRoundAndItsStemDoesNot() {
        var cap = Mushroom.cap(15, 590, false, 1, 1, 0, 0);
        for (double t = 1.5; t < 9; t += .5) {
            float[] hot = Mushroom.hot(t, 15, false, 1, 1, cap); var ball = cap.apply(t); float[] warm = java.util.Arrays.copyOfRange(hot, 7, 14); double r = ball.radius();
            assertTrue(warm[5] < .2 * hot[5], "little heat at " + t); assertTrue(far(warm, 0, ball.y() - .9 * r) < Mushroom.FULL, "lower side at " + t); assertTrue(far(warm, 1.1 * r, ball.y()) < Mushroom.FULL, "sides at " + t);
            assertTrue(far(warm, 0, ball.y() - 1.1 * r) > Mushroom.EDGE, "stem at " + t);
        }
    }

    /** How far a place {@code out} of the axis is from the nearest hot body, of its radius. */
    private static double far(float[] hot, double out, double y) { double d = 1e9; for (int i = 0; i < hot.length; i += 7) d = Math.min(d, Math.hypot(out - hot[i], y - hot[i + 1]) / hot[i + 3]); return d; }



    /** Its top must not rise out of the finer cells before they are asked for there: three steps of a tenth of a second and a cell more. */
    @Test
    void finerCellsAreAskedForAheadOfTheRisingTop() {
        for (double kt : new double[]{1, 15, 300}) {
            var law = Mushroom.cap(kt, 0, true, 1, 1, 0, 0);
            for (double t = 1; t < 60; t += .5) {
                Shape now = law.apply(t), soon = law.apply(t + .3); float[] f = Mushroom.fine(kt, 0, true, 1, now);
                assertTrue(f[9] > soon.y() + soon.height() && f[10] > soon.radius(), kt + " kt, " + t + " s: " + f[9] + " of " + (soon.y() + soon.height()));
            }
        }
    }


    /** Of the hot dust only: the cap's lift is by the engine's own air, which does not shrink with the map. */
    private static double heat(double hob, double scale) {
        return Mushroom.of(15, hob, hob == 0, scale, 1 / scale, 0, 0, Ground.SOIL).emitters().stream().map(e -> e.total()).filter(a -> a.fine() > 0).mapToDouble(a -> a.heat()).sum();
    }

    @Test
    void skinIsDarkWhileTheCapIsABallAndPaleOnceItHasRolledUp() {
        var cap = Mushroom.cap(15, 160, false, 1, 1, 4, 0); float was = 2; // 2 while the fire shows, 1 once it is out, 0 when paled
        for (double t = 1; t <= 60; t += .5) {
            float[] skin = Mushroom.skin(ua.zentix.incoming.nuclear.model.MushroomModel.shape(t, 15, 160, false), 15, false, cap.apply(t), false);
            assertEquals(cap.apply(t).radius(), skin[3], .4 * skin[3], "no wider than the cap, or the smoke beside it is burnt too"); assertTrue(skin[7] <= was, "younger at " + t); was = skin[7];
            if (t <= 14) assertTrue(was > .9, was + " at " + t); if (t >= 30) assertTrue(skin[4] > .6, skin[4] + " at " + t); if (t >= 58) assertTrue(was < .65, was + " at " + t);
        }
        // the stem keeps its knobs' light to 20 s of 15 kt, for they are the crust of it, and has its own form's by 36; at any yield by the same share of the roll-up
        for (double kt : new double[]{1, 15, 300}) { double roll = ua.zentix.incoming.nuclear.model.MushroomModel.rollUpSeconds(kt, true); var law = (java.util.function.DoubleUnaryOperator) at -> Mushroom.skin(ua.zentix.incoming.nuclear.model.MushroomModel.shape(at * roll, kt, 0, true), kt, true, cap.apply(at * roll), false)[8];
            assertEquals(0, law.applyAsDouble(1.3), 1e-6); assertTrue(law.applyAsDouble(1.55) < .15); assertEquals(1, law.applyAsDouble(2.8), 1e-6); }
        assertEquals(1, Mushroom.skin(ua.zentix.incoming.nuclear.model.MushroomModel.shape(5, 15, 0, true), 15, true, cap.apply(5), true)[4], 0, "water stays white");
        // a cloud long dispersed, asked for by a joiner
        for (double kt : new double[]{.1, 15, 1000}) assertEquals(0, Mushroom.skin(ua.zentix.incoming.nuclear.model.MushroomModel.shape(1e6, kt, 0, true), kt, true, cap.apply(1e6), false)[7]);
    }

    /** A ball burst on the ground is but part of one: lifted as a whole one its smoke stood as a grey column out of the ball's top (100 kt from the fourth second). */
    @Test
    void aBallOnTheGroundIsLiftedLessThanAWholeOne() {
        double ground = lifted(100, 0, 4), air = lifted(100, 900, 4);
        assertTrue(ground < .8 * air, ground + " of " + air); assertTrue(ground > .1 * air, ground + " of " + air);
    }

    /** One does not see through the stem, but does through a cell at its edge: with a hundred times the dust it was a pillar with the steps of the cells for sides. */
    @Test
    void theStemHasTheDustThatHidesItAndNoMore() {
        for (double kt : new double[]{.1, 1, 15, 100, 1000}) for (double scale : new double[]{.1, 1}) {
            double dust = 0, wide = 0, high = 0;
            for (var e : Mushroom.of(kt, 0, true, scale, 1 / scale, 0, 0, Ground.SOIL).emitters()) {
                Shape at = e.keys().getLast().shape(); if (at.kind() != Shape.Kind.COLUMN) continue;
                dust += e.total().fine(); wide = Math.max(wide, at.radius() + Math.hypot(at.x(), at.z())); high = Math.max(high, at.ay());
            }
            double depth = dust / (2 * wide * high); assertTrue(depth > 15 && depth < 2000, kt + " kt, map " + scale + ": " + depth);
        }
    }

    /** Lift of the cloud given by {@code age}, without the hot dust's. */
    private static double lifted(double kt, double hob, double age) {
        double sum = 0;
        for (var e : Mushroom.of(kt, hob, hob == 0, 1, 1, 0, 0, Ground.SOIL).emitters()) {
            if (e.total().heat() <= 0 || e.total().fine() > 0) continue;
            double share = 0; for (var k : e.keys()) if (k.age() <= age) share = k.share();
            sum += share * e.total().heat();
        }
        return sum;
    }
}
