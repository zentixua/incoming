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

    /**
     * By film of Fizeau, 11 kt on a tower: the bell is the lower half of the ball, seen as wide as the cap to 5 s (its gas goes further out, thinned), stays behind as that goes up, and later is the narrower. It burns hotter than the cap, both cool without
     * a leap, and nothing burns after 14 s. A high burst has none.
     */
    @Test
    void theBellBurnsUnderTheCap() {
        for (double scale : new double[]{.1, 1}) {
            var cap = Mushroom.cap(11, 152, false, scale, 1 / scale, 0, 0); var bell = Mushroom.bell(11, 152, false, 1 / scale, cap); double last = 1e9;
            assertEquals(1.25, bell.apply(5 * scale).radius() / cap.apply(5 * scale).radius(), .08); assertEquals(.47, bell.apply(5 * scale).y() / cap.apply(5 * scale).y(), .08); assertTrue(bell.apply(14 * scale).radius() < .95 * cap.apply(14 * scale).radius());
            for (double t = 0; t < 14; t += .1) {
                float[] hot = Mushroom.hot(t * scale, 11, false, scale, 1 / scale, cap, bell); double k = hot.length == 0 ? 0 : hot[4]; assertTrue(k <= last, "at " + t); assertTrue(k == 0 ? last < 1100 : last > 1e8 || last - k < 400, "at " + t + " s " + last + " to " + k); last = k;
                if (hot.length == 14) assertTrue(hot[11] > hot[4]);
            }
            assertEquals(0, last, 0); assertEquals(0, Mushroom.bell(21, 432, false, 1 / scale, cap).apply(6 * scale).radius(), 0);
        }
    }

    /** By film of Fizeau at 11 to 30 s: the ring under the cap keeps its width while the cap grows away from it; one that grew with the cap made a thick even trunk of the stem from 17 s on. */
    @Test
    void theRingUnderTheCapKeepsItsWidth() {
        for (double scale : new double[]{.1, 1}) {
            var cap = Mushroom.cap(11, 152, false, scale, 1 / scale, 0, 0); var bell = Mushroom.bell(11, 152, false, 1 / scale, cap);
            for (double t = 11; t <= 30; t++) assertEquals(bell.apply(20 * scale).radius(), bell.apply(t * scale).radius(), .06 * bell.apply(20 * scale).radius(), "at " + t);
            assertTrue(bell.apply(30 * scale).radius() < .6 * cap.apply(30 * scale).radius()); assertEquals(310, 1.4 * bell.apply(20 * scale).radius() / scale, 40, "its lobes stand out over it");
        }
    }

    /** The cap of the smallest burst hardly widens as it rises: its ring keeps under it all the same. */
    @Test
    void noRingIsWiderThanItsCap() {
        for (double kt : new double[]{.1, 1, 2, 15, 100, 1000}) for (boolean surface : new boolean[]{true, false}) {
            double hob = surface ? 0 : 60 * Math.pow(kt, .4), seconds = ua.zentix.incoming.nuclear.model.MushroomModel.rollUpSeconds(kt, surface); var cap = Mushroom.cap(kt, hob, surface, 1, 1, 0, 0); var bell = Mushroom.bell(kt, hob, surface, 1, cap);
            for (double t = seconds; t < 6 * seconds; t += .1 * seconds) assertTrue(bell.apply(t).radius() <= .89 * cap.apply(t).radius(), kt + " kt, " + t + " s: " + bell.apply(t).radius() + " under " + cap.apply(t).radius());
        }
    }

    /** Dust far away is lit by what comes out of the cloud, not by the core inside it: at night, to an eye that adapts to the same light, it got brighter from 5 s to 9 s beside a cloud that had gone dark. */
    @Test
    void theCoreInsideTheCloudLightsNoFarDust() {
        var cap = Mushroom.cap(15, 0, true, 1, 1, 0, 0); double[] light = new double[8]; double last = 1e9;
        for (double t = 3; t <= 16; t++) {
            var s = ua.zentix.incoming.nuclear.model.MushroomModel.shape(t, 15, 0, true); Mushroom.shine(s, 15, true, cap.apply(t), 1, light); double[] skin = new double[4]; ua.zentix.incoming.nuclear.model.FlashLight.source(s, 15, true, skin);
            double away = 1500, dark = 1 / 1200., seen = light[4] * (1 - light[7]) * Math.pow(light[3] / away, 2) / (dark + skin[3] * ua.zentix.incoming.nuclear.model.FlashLight.dilution(s.capR(), away));
            assertTrue(seen <= 1.05 * last || t < 7 && seen < 4, "at " + t + " s " + seen + " after " + last); if (t >= 9) assertTrue(seen < 1, "at " + t + " s " + seen); last = seen;
        }
    }

    /** While the ball is drawn whole its gas shines to its top and sides, but not what is thrown out along the ground beside its foot: that stood there as white scraps. Once the ball has given way cap and bell shine to their sides. */
    @Test
    void gasBesideTheFootOfAWholeBallIsDark() {
        var cap = Mushroom.cap(15, 0, true, 1, 1, 0, 0); var bell = Mushroom.bell(15, 0, true, 1, cap); double seconds = ua.zentix.incoming.nuclear.model.MushroomModel.rollUpSeconds(15, true);
        for (double t = 1.8; t < .2 * seconds; t += .1) {
            float[] hot = Mushroom.hot(t, 15, true, 1, 1, cap, bell); var ball = cap.apply(t); double r = ball.radius();
            for (double up = 0; up < .28; up += .05) assertTrue(far(hot, 1.07 * r, up * r) > Mushroom.EDGE, "scraps at " + t + ", " + up); assertTrue(far(hot, 0, ball.y() + 1.1 * r) < Mushroom.FULL, "top at " + t); assertTrue(far(hot, 1.05 * r, ball.y()) < Mushroom.EDGE, "side at " + t);
        }
        for (double hob : new double[]{160, 600}) {
            var high = Mushroom.cap(15, hob, false, 1, 1, 0, 0); assertEquals(high.apply(2.6).y(), Mushroom.hot(2.6, 15, false, 1, 1, high, Mushroom.bell(15, hob, false, 1, high))[1], .05 * high.apply(2.6).radius(), "a ball clear of the ground shines all round, burst at " + hob);
        }
        float[] open = Mushroom.hot(.35 * seconds, 15, true, 1, 1, cap, bell); assertTrue(open[3] > 1.2 * cap.apply(.35 * seconds).radius()); assertTrue(open[10] > .9 * bell.apply(.35 * seconds).radius());
    }

    /** Under a high burst there is no bell to shine from little heat: its whole ball does, down to its lower side, but not the stem's top that comes up to it. */
    @Test
    void highBallShinesAllRoundAndItsStemDoesNot() {
        var cap = Mushroom.cap(15, 590, false, 1, 1, 0, 0); var bell = Mushroom.bell(15, 590, false, 1, cap);
        for (double t = 1.5; t < 9; t += .5) {
            float[] hot = Mushroom.hot(t, 15, false, 1, 1, cap, bell); var ball = cap.apply(t); float[] warm = java.util.Arrays.copyOfRange(hot, 7, 14); double r = ball.radius();
            assertTrue(warm[5] < .2 * hot[5], "little heat at " + t); assertTrue(far(warm, 0, ball.y() - .9 * r) < Mushroom.FULL, "lower side at " + t); assertTrue(far(warm, 1.1 * r, ball.y()) < Mushroom.FULL, "sides at " + t);
            assertTrue(far(warm, 0, ball.y() - 1.1 * r) > Mushroom.EDGE, "stem at " + t);
        }
    }

    /** How far a place {@code out} of the axis is from the nearest hot body, of its radius. */
    private static double far(float[] hot, double out, double y) { double d = 1e9; for (int i = 0; i < hot.length; i += 7) d = Math.min(d, Math.hypot(out - hot[i], y - hot[i + 1]) / hot[i + 3]); return d; }

    /** By film: under a cloud from near the ground a second, smaller cap hangs apart from the first; under one from high up there is none, and its stem is the thinner. */
    @Test
    void lowBurstHasASecondCapAndAHighOneAThinnerStem() {
        for (double scale : new double[]{.1, 1}) {
            var low = Mushroom.cap(15, 160, false, scale, 1 / scale, 0, 0); var high = Mushroom.cap(21, 432, false, scale, 1 / scale, 0, 0);
            for (double t : new double[]{12, 30}) {
                Shape cap = low.apply(t * scale), bell = Mushroom.bell(15, 160, false, 1 / scale, low).apply(t * scale); assertTrue(bell.radius() > .3 * cap.radius() && bell.radius() < cap.radius(), "at " + t + " s " + bell.radius());
                assertTrue(bell.y() < cap.y() - cap.height(), "its middle is under the cap"); assertEquals(0, Mushroom.bell(21, 432, false, 1 / scale, high).apply(t * scale).radius(), 0);
                float[] a = Mushroom.fine(15, 160, false, scale, cap, bell), b = Mushroom.fine(21, 432, false, scale, high.apply(t * scale), Mushroom.bell(21, 432, false, 1 / scale, high).apply(t * scale)); assertTrue(b[4] / high.apply(t * scale).radius() < a[4] / cap.radius());
            }
        }
    }

    /** The stem's dust given in the second cap would bleach its brown: it is given up to its foot. */
    @Test
    void stemEndsUnderTheSecondCap() {
        var cap = Mushroom.cap(15, 160, false, 1, 1, 0, 0); var bell = Mushroom.bell(15, 160, false, 1, cap); int seen = 0;
        for (var e : Mushroom.of(15, 160, false, 1, 1, 0, 0, Ground.SOIL).emitters()) for (double t = 12; t < 40; t += 4) {
            Shape at = e.shape(t); if (at.kind() != Shape.Kind.COLUMN) continue; Shape b = bell.apply(t); seen++;
            assertTrue((at.y() + at.ay()) <= b.y() - .5 * b.height(), t + " s: " + (at.y() + at.ay()) + " of " + b.y());
        }
        assertTrue(seen > 0);
    }

    /** Its top must not rise out of the finer cells before they are asked for there: three steps of a tenth of a second and a cell more. */
    @Test
    void finerCellsAreAskedForAheadOfTheRisingTop() {
        for (double kt : new double[]{1, 15, 300}) {
            var law = Mushroom.cap(kt, 0, true, 1, 1, 0, 0);
            for (double t = 1; t < 60; t += .5) {
                Shape now = law.apply(t), soon = law.apply(t + .3); float[] f = Mushroom.fine(kt, 0, true, 1, now, Mushroom.bell(kt, 0, true, 1, law).apply(t));
                assertTrue(f[9] > soon.y() + soon.height() && f[10] > soon.radius(), kt + " kt, " + t + " s: " + f[9] + " of " + (soon.y() + soon.height()));
            }
        }
    }

    /** The second cap comes at once in its full size: the engine must not take that for a gust. Wider than the first while young, it widens so much faster and no more. */
    @Test
    void secondCapWidensNoFasterThanTheFirst() {
        for (double kt : new double[]{1, 15, 100, 1000}) for (boolean surface : new boolean[]{true, false}) {
            var cap = Mushroom.cap(kt, surface ? 0 : 60 * Math.pow(kt, .4), surface, 1, 1, 0, 0); var bell = Mushroom.bell(kt, surface ? 0 : 60 * Math.pow(kt, .4), surface, 1, cap); float[] of = new float[8];
            for (double t = .1; t < 90; t += .1) {
                MatterEngine.rolls(cap, t, of, 0); MatterEngine.rolls(bell, t, of, 4);
                assertTrue(of[4] <= 1.3 * Math.abs(of[0]) + 1e-3 && of[6] <= Math.abs(of[2]) + .1 * of[1], kt + " kt, " + t + " s: " + of[4] + " of " + of[0] + ", high " + of[6] + " of " + of[2] + ", rises " + of[1]);
            }
        }
    }

    /** Of the hot dust only: the cap's lift is by the engine's own air, which does not shrink with the map. */
    private static double heat(double hob, double scale) {
        return Mushroom.of(15, hob, hob == 0, scale, 1 / scale, 0, 0, Ground.SOIL).emitters().stream().map(e -> e.total()).filter(a -> a.fine() > 0).mapToDouble(a -> a.heat()).sum();
    }

    @Test
    void skinIsDarkWhileTheCapIsABallAndPaleOnceItHasRolledUp() {
        var cap = Mushroom.cap(15, 160, false, 1, 1, 4, 0); float was = 1;
        for (double t = 1; t <= 60; t += .5) {
            float[] skin = Mushroom.skin(ua.zentix.incoming.nuclear.model.MushroomModel.shape(t, 15, 160, false), 15, false, cap.apply(t), false);
            assertEquals(cap.apply(t).radius(), skin[3], .4 * skin[3], "no wider than the cap, or the smoke beside it is burnt too"); assertTrue(skin[7] <= was, "younger at " + t); was = skin[7];
            if (t <= 14) assertTrue(was > .9, was + " at " + t); if (t >= 30) assertTrue(skin[4] > .6, skin[4] + " at " + t); if (t >= 58) assertTrue(was < .65, was + " at " + t);
        }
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
            double depth = dust / (2 * wide * high); assertTrue(depth > 20 && depth < 2000, kt + " kt, map " + scale + ": " + depth);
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
