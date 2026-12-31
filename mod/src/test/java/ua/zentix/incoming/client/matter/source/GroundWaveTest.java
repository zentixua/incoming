package ua.zentix.incoming.client.matter.source;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.matter.source.Front;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroundWaveTest {
    /** A meadow that this burst's own flash burnt to earth before the wave came gives a meadow's dust; far off bare earth is a field, and there is no step between. */
    @Test
    void earthBaredByTheBurstItselfDustsAsTurf() {
        double kt = 15, seen = 20_000; Front w = GroundWave.nuclear(kt, 0, true, seen, 100, false);
        double[] soil = w.fine()[Ground.SOIL.ordinal()], turf = w.fine()[Ground.TURF.ordinal()], r = w.r(); double before = -1;
        for (int i = 0; i < r.length - 1; i++) {
            double bared = GroundWave.bared(r[i], 0, kt, true, seen), field = new DustModel.Place(r[i], 0, kt, true, seen).mass(DustModel.Surface.FIELD);
            if (bared > .98) assertEquals(turf[i], soil[i], .03 * Math.max(turf[i], field * Grains.MIX_FINE), r[i] + " m");
            if (r[i] > 4000) assertTrue(bared < .05, r[i] + " m: " + bared);
            if (before >= 0) assertTrue(bared <= before + 1e-9 && before - bared < .5, r[i] + " m: " + before + " to " + bared);
            before = bared;
        }
        assertTrue(GroundWave.bared(945, 0, kt, true, seen) > .98);
    }

    /** The wall is opaque over a meadow as over a town, stands a tree and a half high and is lower far out; most of its dust falls (the reference, 15 kt on the ground). */
    @Test
    void theWallStandsOverAMeadowToo() {
        Front w = GroundWave.nuclear(15, 0, true, 20_000, 100, false); double[] r = w.r(); int turf = Ground.TURF.ordinal(); double was = 0;
        for (int i = 0; i < r.length - 1; i++) {
            double depth = w.fine()[turf][i] + w.coarse()[turf][i];
            if (r[i] < 2000) assertTrue(depth > .05 * DustModel.K_MIX, r[i] + " m: depth " + depth);
            if (r[i] > 1300 && r[i] < 1700) assertEquals(24, w.top()[i], 4, r[i] + " m");
            if (r[i] > 1000 && r[i] < 4000 && was > 0) assertTrue(w.top()[i] < was, r[i] + " m");
            if (r[i] > 1000 && depth > 1) assertTrue(w.fine()[turf][i] < .4 * depth, r[i] + " m: hangs");
            was = w.top()[i];
        }
        for (int i = 0; i < r.length - 1; i++) assertTrue(w.up()[i] > 0 && w.up()[i] == w.ahead()[i], r[i] + " m: thrown ahead and up");
        assertEquals("wave", w.dusts().get(turf).name());
        assertEquals("wave", GroundWave.left(w, 30).dusts().get(turf).name(), "one who comes later sees the same dust");
        assertEquals(49, GroundWave.thrown(50), 2);
        assertTrue(GroundWave.thrown(550) < 91);
    }

    /** Over a lake the wall that has come from land is still a wall: a meadow's dust, a little less. A burst over the sea begins with spray. */
    @Test
    void overALakeTheWallStaysAndOverTheSeaItIsSpray() {
        Front land = GroundWave.nuclear(15, 0, true, 20_000, 100, false), sea = GroundWave.nuclear(15, 0, true, 20_000, 100, true); double[] r = land.r(); int turf = Ground.TURF.ordinal(), water = Ground.WATER.ordinal();
        for (int i = 0; i < r.length - 1; i++) if (r[i] < 2500) {
            double lake = land.fine()[water][i] + land.coarse()[water][i], meadow = land.fine()[turf][i] + land.coarse()[turf][i];
            // nearer to the burst a meadow gives its torn soil too, which a lake has not
            assertTrue(lake > (r[i] < 900 ? 10 : .7 * meadow), r[i] + " m: " + lake + " of " + meadow);
            if (r[i] < 2000) assertTrue(sea.sprayed(r[i]) > .1 * lake, r[i] + " m: spray " + sea.sprayed(r[i]));
        }
        assertFalse(land.water().begins()); assertTrue(sea.water().begins());
    }

    /** Where a wall still stands over a man it leaves dust behind it: 20 kt from 4290 m had a wall of ten metres and bare grass after it. Near a burst the law of what breaks gives more, and nothing is added. */
    @Test
    void aWallLeavesDustBehindIt() {
        for (double kt : new double[]{5, 20, 1000}) for (Ground g : new Ground[]{Ground.TURF, Ground.SOIL}) {
            Front w = GroundWave.nuclear(kt, 0, true, 20_000, 100, false); double[] r = w.r();
            for (int i = 0; i < r.length - 1; i++) if (r[i] > 500 && w.top()[i] > 8) {
                double depth = w.fine()[g.ordinal()][i] + w.coarse()[g.ordinal()][i];
                assertTrue(depth > 1.9, kt + " kt, " + r[i] + " m, " + g + ": a wall of " + w.top()[i] + " m left " + depth);
            }
        }
        assertEquals(0, GroundWave.left(2)); assertEquals(5, GroundWave.left(60));
        for (double h = 0; h < 60; h += .5) assertTrue(GroundWave.left(h + .5) >= GroundWave.left(h) && GroundWave.left(h + .5) - GroundWave.left(h) < .4, "no step at " + h);
    }
}
