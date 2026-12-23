package ua.zentix.fire.law;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** What was agreed about fires, held by the law alone. */
class FireTest {
    /** Minutes, not seconds and not an hour; the frame of logs is left. */
    @Test
    void aHouseBurnsDownFromItsHearth() {
        Yard y = new Yard().house(0, 0);
        int fuel = y.fuel();
        y.start(7);
        y.spark();
        double out = y.burn(Yard.STEP, 1200);
        assertTrue(out > 180 && out < 480, "out after " + out + " s");
        assertTrue(y.fuel() < .6 * fuel, y.fuel() + " of " + fuel + " blocks left");
        long logs = y.blocks.values().stream().filter(s -> s == Stuff.LOG).count(), had = new Yard().house(0, 0).blocks.values().stream().filter(s -> s == Stuff.LOG).count();
        assertTrue(logs > .85 * had, logs + " of " + had + " logs left");
        assertTrue(y.fire.cells().stream().filter(c -> c.stuff == Stuff.LOG).allMatch(c -> c.charred() == 1));
    }

    /** It starts small: there is time to see it and to put it out. */
    @Test
    void theFirstMinuteIsSmall() {
        Yard y = new Yard().house(0, 0);
        y.start(7);
        y.spark();
        for (double t = 0; t < 40; t += Yard.STEP) y.fire.step(Yard.STEP);
        assertTrue(y.burning() > 0 && y.burning() < 40, y.burning() + " blocks burn");
        for (Cell c : List.copyOf(y.fire.cells())) y.fire.douse(c.x, c.y, c.z, 1);
        y.fire.step(Yard.STEP);
        assertEquals(0, y.burning());
        for (double t = 0; t < 120; t += Yard.STEP) y.fire.step(Yard.STEP);
        assertEquals(0, y.burning(), "it must not start again by itself");
    }

    @Test
    void theStepChangesLittle() {
        double[] out = new double[2];
        int[] left = new int[2];
        for (int i = 0; i < 2; i++) {
            Yard y = new Yard().house(0, 0);
            y.start(7);
            y.spark();
            out[i] = y.burn(i == 0 ? .1 : 1.2, 1200);
            left[i] = y.fuel();
        }
        assertEquals(out[0], out[1], .2 * out[0]);
        assertEquals(left[0], left[1], .05 * left[0]);
    }

    @Test
    void theSameFireBurnsTheSame() {
        double[] out = new double[2];
        for (int i = 0; i < 2; i++) {
            Yard y = new Yard().house(0, 0);
            y.start(3);
            y.spark();
            out[i] = y.burn(Yard.STEP, 1200);
        }
        assertEquals(out[0], out[1]);
    }

    @Test
    void fireGoesUpFasterThanDown() {
        assertTrue(tower(0) * 2 < tower(19), "up " + tower(0) + " s, down " + tower(19) + " s");
    }

    /** Seconds until a wall 20 high burns along its whole height, lit at {@code from}. */
    private static double tower(int from) {
        Yard y = new Yard();
        for (int h = 0; h < 20; h++) for (int x = 0; x < 3; x++) y.put(x, h, 0, Stuff.LOG);
        y.start(1);
        for (int x = 0; x < 3; x++) y.fire.light(x, from, 0);
        for (double t = 0; t < 2000; t += Yard.STEP) {
            y.fire.step(Yard.STEP);
            Cell end = y.fire.at(1, 19 - from, 0);
            if (end != null && end.stage().compareTo(Cell.Stage.BURNS) >= 0) return t;
        }
        return 2000;
    }

    @Test
    void aNeighbourCatchesCloseByOrDownwindOnly() {
        assertTrue(neighbour(2, 0), "2 m off in still air");
        assertFalse(neighbour(6, 0), "6 m off in still air");
        assertFalse(neighbour(10, 8), "10 m off downwind");
        assertFalse(neighbour(4, -8), "4 m off upwind");
    }

    /** Whether a wooden wall {@code gap} blocks behind the eaves of a burning house catches; {@code wind}: m/s toward it. */
    private static boolean neighbour(int gap, double wind) {
        Yard y = new Yard().house(0, 0);
        int z0 = 9 + gap;
        for (int x = 0; x < 15; x++) for (int h = 0; h < 10; h++) for (int z = z0; z < z0 + 2; z++) y.put(x, h, z, Stuff.BOARDS);
        y.start(7);
        y.fire.windZ = wind;
        y.spark();
        for (double t = 0; t < 420; t += Yard.STEP) {
            y.fire.step(Yard.STEP);
            for (Cell c : y.fire.cells()) if (c.z >= z0 && c.stage() == Cell.Stage.BURNS) return true;
        }
        return false;
    }

    @Test
    void aDryWoodBurnsWideAndAWetOneHardly() {
        assertTrue(wood(0) > .8);
        assertTrue(wood(.9) < .02);
    }

    /** Share of a wood that is gone, lit by a heap of boards. */
    private static double wood(double damp) {
        Yard y = new Yard().wood(40);
        int all = y.fuel();
        y.start(7);
        y.fire.damp = damp;
        for (int k = 0; k < 4; k++) {
            y.put(8 + k, 0, 20, Stuff.BOARDS);
            y.fire.light(8 + k, 0, 20);
        }
        y.burn(1, 900);
        return 1 - y.fuel() / (double) all;
    }

    /** Crouch and get out: the smoke hangs from the ceiling first. */
    @Test
    void smokeFillsARoomFromTheCeiling() {
        Yard y = new Yard().house(0, 0);
        y.start(7);
        y.spark();
        boolean high = false;
        for (double t = 0; t < 60; t += Yard.STEP) {
            y.fire.step(Yard.STEP);
            if (y.fire.smoke(4, 3, 4) > 0 && y.fire.smoke(4, 1, 4) == 0) high = true;
        }
        assertTrue(high);
    }

    @Test
    void fireGoesAlongWithAPiece() {
        Yard y = new Yard().put(0, 5, 0, Stuff.LOG).put(9, 0, 0, Stuff.BOARDS);
        Fire f = y.start(1);
        f.light(0, 5, 0);
        f.step(Yard.STEP);
        Cell c = f.take(0, 5, 0);
        y.put(0, 5, 0, Stuff.AIR).put(8, 0, 0, Stuff.LOG);
        f.lay(8, 0, 0, c);
        for (double t = 0; t < 60; t += Yard.STEP) f.step(Yard.STEP);
        assertEquals(Cell.Stage.BURNS, f.at(9, 0, 0).stage(), "it lights what it fell beside");
    }

    @Test
    void anUnknownPlaceIsWaitedFor() {
        Yard y = new Yard().put(0, 0, 0, Stuff.LOG).put(1, 0, 0, Stuff.BOARDS);
        boolean[] ready = {false};
        Fire f = new Fire((a, b, c) -> a > 0 && !ready[0] ? null : y.get(a, b, c), c -> {}, 1);
        f.light(0, 0, 0);
        for (double t = 0; t < 30; t += Yard.STEP) f.step(Yard.STEP);
        assertEquals(1, f.cells().size());
        ready[0] = true;
        for (double t = 0; t < 60; t += Yard.STEP) f.step(Yard.STEP);
        assertEquals(Cell.Stage.BURNS, f.at(1, 0, 0).stage());
    }
}
