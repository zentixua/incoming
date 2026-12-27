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
            double young = cap.apply(scale).radius(), grown = cap.apply(60 * scale).radius(); assertEquals(young / 10, cell.applyAsDouble(young), 1e-9);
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

    /** By film of Grable, 15 kt at 160 m: the skirt of fire under the cap comes out of the ball without a leap, is 400-500 m over the ground and some 720 m across from 6 to 8.7 s; a high burst has none. */
    @Test
    void theFireUnderTheCapHangsLikeASkirt() {
        for (double scale : new double[]{.1, 1}) {
            var low = Mushroom.cap(15, 160, true, scale, 1 / scale, 0, 0); var high = Mushroom.cap(21, 432, false, scale, 1 / scale, 0, 0); double before = 0;
            for (double[] at : new double[][]{{6, 400, 720}, {6.9, 400, 720}, {7.8, 450, 720}, {8.7, 500, 700}}) {
                Shape cap = low.apply(at[0] * scale), skirt = Mushroom.burning(MushroomModel.shape(at[0], 15, 160, true), 15, 160, true, cap, scale);
                assertEquals(at[1], skirt.y() / scale, .15 * at[1], "height at " + at[0]); assertEquals(at[2], 2 * skirt.radius() / scale, .15 * at[2], "width at " + at[0]);
            }
            for (double t = 3; t < 6; t += .05) {
                Shape cap = low.apply(t * scale), skirt = Mushroom.burning(MushroomModel.shape(t, 15, 160, true), 15, 160, true, cap, scale); double down = (cap.y() - skirt.y()) / scale;
                assertTrue(down - before < 30 && down >= before - 1, "at " + t + " s " + before + " to " + down); before = down;
            }
            assertEquals(0, Mushroom.burning(MushroomModel.shape(6, 21, 432, false), 21, 432, false, high.apply(6 * scale), scale).radius(), 0);
        }
    }

    /** By film: under a cloud from near the ground a second, smaller cap hangs apart from the first; under one from high up there is none, and its stem is the thinner. */
    @Test
    void lowBurstHasASecondCapAndAHighOneAThinnerStem() {
        for (double scale : new double[]{.1, 1}) {
            var low = Mushroom.cap(15, 160, false, scale, 1 / scale, 0, 0); var high = Mushroom.cap(21, 432, false, scale, 1 / scale, 0, 0);
            for (double t : new double[]{12, 30}) {
                Shape cap = low.apply(t * scale), bell = Mushroom.bell(15, 160, false, low).apply(t * scale); assertTrue(bell.radius() > .6 * cap.radius() && bell.radius() < cap.radius(), "at " + t + " s " + bell.radius());
                assertTrue(bell.y() < cap.y() - cap.height(), "its middle is under the cap"); assertEquals(0, Mushroom.bell(21, 432, false, high).apply(t * scale).radius(), 0);
                float[] a = Mushroom.fine(15, 160, false, scale, cap), b = Mushroom.fine(21, 432, false, scale, high.apply(t * scale)); assertTrue(b[4] / high.apply(t * scale).radius() < a[4] / cap.radius());
            }
        }
    }

    /** The stem's dust given in the second cap would bleach its brown: it is given up to its foot. */
    @Test
    void stemEndsUnderTheSecondCap() {
        var cap = Mushroom.cap(15, 160, false, 1, 1, 0, 0); var bell = Mushroom.bell(15, 160, false, cap); int seen = 0;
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
                Shape now = law.apply(t), soon = law.apply(t + .3); float[] f = Mushroom.fine(kt, 0, true, 1, now);
                assertTrue(f[9] > soon.y() + soon.height() && f[10] > soon.radius(), kt + " kt, " + t + " s: " + f[9] + " of " + (soon.y() + soon.height()));
            }
        }
    }

    /** The second cap comes at once in its full size: the engine must not take that for a gust. */
    @Test
    void secondCapWidensNoFasterThanTheFirst() {
        for (double kt : new double[]{1, 15, 100, 1000}) for (boolean surface : new boolean[]{true, false}) {
            var cap = Mushroom.cap(kt, surface ? 0 : 60 * Math.pow(kt, .4), surface, 1, 1, 0, 0); var bell = Mushroom.bell(kt, surface ? 0 : 60 * Math.pow(kt, .4), surface, cap); float[] of = new float[8];
            for (double t = .1; t < 90; t += .1) {
                MatterEngine.rolls(cap, t, of, 0); MatterEngine.rolls(bell, t, of, 4);
                assertTrue(of[4] <= Math.abs(of[0]) + 1e-3 && of[6] <= Math.abs(of[2]) + 1e-3, kt + " kt, " + t + " s: " + of[4] + " of " + of[0]);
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
        for (double t = 1; t <= 14; t += .5) {
            float[] skin = Mushroom.skin(ua.zentix.incoming.nuclear.model.MushroomModel.shape(t, 15, 160, false), 15, false, cap.apply(t));
            assertEquals(1.3 * cap.apply(t).radius(), skin[3], 1e-3); assertTrue(skin[7] <= was, "younger at " + t); was = skin[7];
            if (t <= 6) assertTrue(was > .9, was + " at " + t); if (t >= 13) assertEquals(0, was, .01);
        }
        // a cloud long dispersed, asked for by a joiner
        for (double kt : new double[]{.1, 15, 1000}) assertEquals(0, Mushroom.skin(ua.zentix.incoming.nuclear.model.MushroomModel.shape(1e6, kt, 0, true), kt, true, cap.apply(1e6))[7]);
    }

    /** A ball burst on the ground is but part of one: lifted as a whole one its smoke stood as a grey column out of the ball's top (100 kt from the fourth second). */
    @Test
    void aBallOnTheGroundIsLiftedLessThanAWholeOne() {
        double ground = lifted(100, 0, 4), air = lifted(100, 900, 4);
        assertTrue(ground < .8 * air, ground + " of " + air); assertTrue(ground > .1 * air, ground + " of " + air);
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
