package ua.zentix.fire.law;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.HashSet;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** What was agreed about fires, held by the law alone. */
class FireTest {
    /** Minutes, not seconds and not an hour; the frame of logs is left, and the last of it glows on for a while. */
    @Tag("manual")
    @Test
    void aHouseBurnsDownFromItsHearth() {
        Yard y = new Yard().house(0, 0);
        int fuel = y.fuel();
        y.start(7);
        y.spark();
        double most = 0;
        while (most < 480 && (most < 120 || y.burning() > 20)) {
            y.fire.step(Yard.STEP);
            most += Yard.STEP;
        }
        assertTrue(most > 180 && most < 480, "burnt down after " + most + " s");
        double out = most + y.burn(Yard.STEP, 1200);
        assertTrue(out < 900, "out after " + out + " s");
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
        assertTrue(y.burning() > 0 && y.burning() < 50, y.burning() + " blocks burn");
        for (Cell c : List.copyOf(y.fire.cells())) y.fire.douse(c.x, c.y, c.z, 1);
        y.fire.step(Yard.STEP);
        assertEquals(0, y.burning());
        for (double t = 0; t < 120; t += Yard.STEP) y.fire.step(Yard.STEP);
        assertEquals(0, y.burning(), "it must not start again by itself");
    }

    /** Whoever sets one block alight has lit a fire: on a heap, a floor or logs it goes on to the next before the first is burnt out, whatever the chance of the place. */
    @Tag("manual")
    @Test
    void oneBlockIsEnough() {
        assertEquals(200, holds(2, 3, Stuff.BOARDS), "heap of boards");
        assertEquals(200, holds(4, 1, Stuff.BOARDS), "floor of boards");
        assertEquals(200, holds(2, 3, Stuff.LOG), "heap of logs");
    }

    /** Of 200 fires lit at one block on top, those that take hold. */
    private static int holds(int half, int high, Stuff s) {
        int hold = 0;
        for (int seed = 0; seed < 200; seed++) {
            Yard y = new Yard();
            for (int x = -half; x <= half; x++) for (int h = 0; h < high; h++) for (int z = -half; z <= half; z++) y.put(x, h, z, s);
            y.start(seed * 7919L);
            y.fire.light(0, high - 1, 0, 0);
            for (double t = 0; t < 300 && y.burning() > 0 && y.burning() < 4; t += Yard.STEP) y.fire.step(Yard.STEP);
            if (y.burning() >= 4) hold++;
        }
        return hold;
    }

    /** What burns through falls burning on what is under it: lit at one block of its ridge in a wind that keeps the flames up there, the house burns down all the same. */
    @Tag("manual")
    @Test
    void aFireOnTheRoofComesDown() {
        Yard y = new Yard().house(0, 0);
        int fuel = y.fuel();
        y.start(7);
        y.fire.windX = 4;
        y.fire.light(7, 13, 4, 0);
        // down a roof a fire goes row by row, and while it grows the day takes none of its fuel
        y.burn(Yard.STEP, 2400);
        assertTrue(y.fuel() < .6 * fuel, y.fuel() + " of " + fuel + " blocks left");
    }

    /** A wind may blow out some and leave others; what it leaves burns on. */
    @Test
    void oneIsBlownOutAndItsNeighbourBurnsOn() {
        Yard y = new Yard().put(0, 0, 0, Stuff.LOG).put(9, 0, 0, Stuff.LOG);
        y.start(7);
        y.fire.light(0, 0, 0, 0);
        y.fire.light(9, 0, 0, 0);
        y.fire.out(0, 0, 0);
        assertEquals(Cell.Stage.WHOLE, y.fire.at(0, 0, 0).stage());
        assertEquals(Cell.Stage.BURNS, y.fire.at(9, 0, 0).stage());
        y.fire.step(Yard.STEP);
        assertEquals(1, y.burning());
    }

    /** A house in full flame, its rooms full of hot gas, its walls smouldering: once all of it is put out nothing of it lights again, and what is left stands. */
    @Test
    void allOfItGoesOutForGood() {
        Yard y = new Yard().house(0, 0);
        y.start(7);
        y.spark();
        for (double t = 0; t < 90; t += Yard.STEP) y.fire.step(Yard.STEP);
        assertTrue(y.burning() > 50, y.burning() + " blocks burn");
        y.fire.out();
        y.fire.step(Yard.STEP);
        assertEquals(0, y.burning());
        int left = y.fuel();
        for (double t = 0; t < 300; t += Yard.STEP) {
            y.fire.step(Yard.STEP);
            assertEquals(0, y.burning(), "it lights again after " + t + " s");
        }
        assertEquals(left, y.fuel());
    }

    /** A puff ends what has just caught, and only that. */
    @Test
    void aPuffEndsASmallFlameOnly() {
        Yard y = new Yard().put(0, 0, 0, Stuff.LOG);
        y.start(7);
        y.fire.light(0, 0, 0, 0);
        y.fire.step(Yard.STEP);
        y.fire.puff(0, 0, 0);
        assertEquals(0, y.burning());
        y.fire.light(0, 0, 0, 0);
        while (y.burning() > 0 && y.fire.at(0, 0, 0).flames() < .9) y.fire.step(Yard.STEP);
        y.fire.puff(0, 0, 0);
        assertEquals(1, y.burning());
    }

    /** A burst's front tears the flames off: one that has just caught stays out, one that has burnt for a while comes back by its coals within a minute; a weak front does nothing. */
    @Test
    void aFrontBlowsOutAYoungFlameAndAnOldOneComesBack() {
        Yard y = new Yard().put(0, 0, 0, Stuff.LOG).put(9, 0, 0, Stuff.LOG);
        y.start(7);
        y.fire.day = 1;
        y.fire.light(0, 0, 0, 0);
        for (double t = 0; t < 60; t += Yard.STEP) y.fire.step(Yard.STEP);
        y.fire.light(9, 0, 0, 0);
        y.fire.step(Yard.STEP);
        y.fire.front(0, 0, 0, 10e3);
        assertEquals(2, y.burning());
        y.fire.front(0, 0, 0, 30e3);
        y.fire.front(9, 0, 0, 30e3);
        assertEquals(0, y.burning());
        y.fire.step(Yard.STEP);
        assertEquals(0, y.burning());
        for (double t = 0; t < 70; t += Yard.STEP) y.fire.step(Yard.STEP);
        assertEquals(Cell.Stage.BURNS, y.fire.at(0, 0, 0).stage());
        assertTrue(y.fire.at(9, 0, 0).stage() != Cell.Stage.BURNS);
    }

    /** A burst in a room on fire and that fire breathe the same air: it is hotter and poorer for it, and all that came is on the account. In a room with no fire it is nobody's here. */
    @Test
    void aBurstInABurningRoomIsInItsAir() {
        double[] hot = new double[2], oxygen = new double[2];
        for (int i = 0; i < 2; i++) {
            Yard y = new Yard();
            for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) for (int h = 0; h < 5; h++) if (x % 7 == 0 || z % 7 == 0 || h % 4 == 0) y.put(x, h, z, Stuff.STONE);
            y.put(0, 1, 3, Stuff.AIR).put(0, 2, 3, Stuff.AIR).put(5, 1, 5, Stuff.BOARDS);
            Fire f = y.start(7);
            f.gas(3, 2, 3, 1e6, .1, 0, 0);
            assertEquals(0, f.given);
            f.light(5, 1, 5, 0);
            for (double t = 0; t < 40; t += Yard.STEP) f.step(Yard.STEP);
            if (i == 1) f.gas(3, 2, 3, 4.6e6, .79, .05, 0);
            f.step(Yard.STEP);
            if (i == 1) assertTrue(f.given > 4.6e6 && f.given < 4.6e6 + .8 * 13.1e6, f.given + " J came");
            Halls.Hall h = f.halls().all.get(0);
            hot[i] = h.air.warmth(h.n - 1);
            oxygen[i] = h.air.holds(Draft.O2) / h.air.holds(-1);
        }
        assertTrue(hot[1] > hot[0] + 30, hot[0] + " K, with the burst " + hot[1]);
        assertTrue(oxygen[1] < oxygen[0] - .002, oxygen[0] + ", with the burst " + oxygen[1]);
    }

    /** However great the burst and wherever in the burning house, its air stays air and the step ends. */
    @Test
    void aGreatBurstInABurningHouseIsSurvivedByItsAir() {
        for (double kg : new double[]{6, 20, 100, 500}) for (int[] at : new int[][]{{3, 2, 5}, {3, 3, 5}, {11, 2, 2}, {4, 6, 4}}) {
            Yard y = new Yard().house(0, 0);
            y.start(7);
            y.spark();
            for (int t = 0; t < 60; t++) y.fire.step(1);
            for (int k = 0; k < 3; k++) y.fire.gas(at[0], at[1], at[2], 4.6e6 * kg, .79 * kg, .05 * kg, 0);
            for (int t = 0; t < 20; t++) {
                y.fire.begin(1);
                int parts = 0;
                while (!y.fire.work()) assertTrue(++parts < 20_000, kg + " kg: a step without an end");
                for (Halls.Hall h : y.fire.halls().all) for (int p = 0; p < h.n; p++) {
                    double k = h.air.warmth(p);
                    assertTrue(k > 200 && k < 3000 && h.air.mass[p] > 0, kg + " kg, after " + t + " s: " + k + " K");
                }
            }
        }
    }

    /** What ends under water is told as put out, what burns out is not: the one steams. */
    @Test
    void whatWaterEndsLooksWet() {
        Yard y = new Yard().put(0, 0, 0, Stuff.LOG).put(9, 0, 0, Stuff.LOG);
        y.start(7);
        y.fire.light(0, 0, 0, 0);
        y.fire.light(9, 0, 0, 0);
        y.fire.step(Yard.STEP);
        y.fire.douse(0, 0, 0, 1);
        y.fire.step(Yard.STEP);
        int out = y.fire.at(0, 0, 0).looks();
        assertTrue(Looks.flames(out) == 0 && Looks.wet(out));
        y.burn(Yard.STEP, 1200);
        assertFalse(Looks.wet(y.fire.at(9, 0, 0).looks()));
    }

    /** Where fire may not pass on, a house loses the block that was lit and no other. */
    @Test
    void fireThatMayNotSpreadStaysWhereItWasLit() {
        Yard y = new Yard().house(0, 0);
        int fuel = y.fuel();
        y.spread = by -> false;
        y.start(7);
        y.spark();
        int lit = y.burning();
        y.burn(Yard.STEP, 1200);
        assertTrue(y.fuel() >= fuel - lit, fuel - y.fuel() + " blocks gone of " + lit + " lit");
    }

    /** Hot gas under a low ceiling lights a whole room at once, but not for a fire that may not spread; the blocks it lights are the fire's own. */
    @Test
    void gasLightsNothingForFireThatMayNotSpread() {
        for (boolean spreads : new boolean[] {false, true}) {
            Yard y = new Yard();
            for (int x = 0; x < 6; x++) for (int z = 0; z < 6; z++) for (int h = 0; h < 5; h++) {
                boolean shell = x == 0 || x == 5 || z == 0 || z == 5 || h == 0 || h == 4;
                if (shell && !(x == 0 && z == 2 && (h == 1 || h == 2))) y.put(x, h, z, Stuff.BOARDS);
            }
            int fuel = y.fuel();
            y.spread = by -> spreads || by != 5;
            Fire f = y.start(7);
            for (int i = 0; i < 8; i++) f.light(1 + i % 4, 0, 3 + i / 4, 5);
            int most = 0;
            for (double t = 0; t < 1200 && y.burning() > 0; t += Yard.STEP) {
                f.step(Yard.STEP);
                most = Math.max(most, y.burning());
                for (Cell c : f.cells()) if (c.stage() == Cell.Stage.BURNS) assertEquals(5, c.by());
            }
            if (spreads) assertTrue(most > 60, most + " burnt at once");
            else assertTrue(most <= 8 && y.fuel() >= fuel - 8, most + " burnt at once, " + (fuel - y.fuel()) + " blocks gone");
        }
    }

    @Tag("manual")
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

    @Tag("manual")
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
    void aBurningBedLightsTheWallItStandsAt() {
        Yard y = new Yard();
        for (int x = 0; x < 6; x++) for (int h = 0; h < 3; h++) y.put(x, h, 1, Stuff.BOARDS);
        for (int x = 2; x < 4; x++) y.put(x, 0, 0, Stuff.CLOTH);
        y.start(1);
        for (int x = 2; x < 4; x++) y.fire.light(x, 0, 0, 0);
        boolean caught = false;
        for (double t = 0; t < 60 && !caught; t += Yard.STEP) {
            y.fire.step(Yard.STEP);
            for (Cell c : y.fire.cells()) caught |= c.stuff == Stuff.BOARDS && c.stage() == Cell.Stage.BURNS;
        }
        assertTrue(caught);
    }

    @Test
    void windDoesNotBlowIndoors() {
        double[] s = new double[2];
        for (int i = 0; i < 2; i++) {
            Yard y = new Yard();
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) y.put(x, 4, z, Stuff.STONE);
            for (int z = 0; z < 3; z++) y.put(0, 0, z, Stuff.BOARDS);
            y.start(1);
            y.fire.windZ = -6 * i;
            y.fire.light(0, 0, 0, 0);
            while (y.burning() < 2 && s[i] < 60) {
                y.fire.step(Yard.STEP);
                s[i] += Yard.STEP;
            }
        }
        assertEquals(s[0], s[1]);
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
        for (int x = 0; x < 3; x++) y.fire.light(x, from, 0, 0);
        for (double t = 0; t < 2000; t += Yard.STEP) {
            y.fire.step(Yard.STEP);
            Cell end = y.fire.at(1, 19 - from, 0);
            if (end != null && end.stage().compareTo(Cell.Stage.BURNS) >= 0) return t;
        }
        return 2000;
    }

    @Tag("manual")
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

    @Tag("manual")
    @Test
    void aDryWoodBurnsWideAndAWetOneHardly() {
        assertTrue(wood(0) > .8);
        assertTrue(wood(.9) < .02);
    }

    /** What the flames reach grows by the climate of its place, as what was lit does. */
    @Test
    void theClimateOfThePlaceCounts() {
        Yard wet = new Yard();
        wet.damp = .9;
        assertTrue(wood(wet, 0) < .02);
    }

    private static double wood(double damp) {
        return wood(new Yard(), damp);
    }

    /** Share of a wood that is gone, lit by a heap of boards. */
    private static double wood(Yard y, double damp) {
        y.wood(40);
        int all = y.fuel();
        y.start(7);
        y.fire.damp = damp;
        for (int k = 0; k < 4; k++) {
            y.put(8 + k, 0, 20, Stuff.BOARDS);
            y.fire.light(8 + k, 0, 20, 0);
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
        boolean high = false, crouched = false;
        for (double t = 0; t < 150; t += Yard.STEP) {
            y.fire.step(Yard.STEP);
            if (y.fire.smoke(4.5, 3.5, 4.5) > 0 && y.fire.smoke(4.5, 1.5, 4.5) == 0) high = true;
            // the eyes of one who stands and of one who crouches are in the same block
            if (y.fire.smoke(4.5, 1.62, 4.5) > 0 && y.fire.smoke(4.5, 1.27, 4.5) == 0) crouched = true;
        }
        assertTrue(high);
        assertTrue(crouched, "one who crouches breathes where one who stands does not");
    }

    /** Gas loses its heat to the walls on its way: a long passage boarded along one side catches from its fire on and not all in one step. */
    @Test
    void gasLightsNothingFarFromItsFire() {
        Yard y = new Yard();
        int far = 80;
        for (int x = -1; x <= far; x++) {
            for (int h = 0; h <= 6; h++) {
                for (int z = -1; z <= 5; z++) {
                    // a way in and a way out: shut in, a fire smothers
                    boolean wall = (x < 0 || x == far) && !(z == 2 && h > 1 && h < 5) || h == 0 || h == 6 || z < 0 || z > 4;
                    if (wall || h == 1 || z == 0) y.put(x, h, z, wall ? Stuff.STONE : Stuff.BOARDS);
                }
            }
        }
        y.start(7);
        for (int x = 3; x < 16; x += 4) for (int z = 0; z < 2; z++) y.fire.light(x, 1, z, 0);
        double[] first = new double[far];
        for (double t = 0; t < 1200; t += Yard.STEP) {
            y.fire.step(Yard.STEP);
            for (Cell c : y.fire.alight()) if (first[c.x] == 0) first[c.x] = t;
        }
        for (int x = 27; x + 16 < far; x += 16) {
            assertTrue(first[x + 16] == 0 || first[x + 16] > first[x] + 2, (x + 16) + " m along: after " + first[x + 16] + " s, 16 m nearer after " + first[x] + " s");
        }
        assertTrue(first[27] > 0 && (first[75] == 0 || first[75] > first[27] + 20), "the far end after " + first[75] + " s, near the fire after " + first[27] + " s");
    }

    /** The same upwards: a boarded stair well of nine floors between stone walls burns from floor to floor. */
    @Test
    void aStairWellDoesNotCatchOnAllFloorsAtOnce() {
        Yard y = new Yard();
        int high = 36;
        for (int h = 0; h <= high; h++) {
            for (int x = -1; x <= 5; x++) {
                for (int z = -1; z <= 5; z++) {
                    boolean wall = (h == high || x < 0 || x > 4 || z < 0 || z > 4) && !(x == 2 && z == 5 && (h % 4 == 1 || h % 4 == 2)), landing = h % 4 == 0 && z < 3, flight = (x == 0 || x == 4) && z == 3 + h % 2;
                    if (wall || landing || flight || z == 0) y.put(x, h, z, wall ? Stuff.STONE : landing || z == 0 ? Stuff.BOARDS : Stuff.THIN);
                }
            }
        }
        y.start(7);
        for (int x = 0; x < 5; x++) for (int h = 0; h < 8; h += 4) y.fire.light(x, h, 1, 0);
        double[] first = new double[9];
        for (double t = 0; t < 1200; t += Yard.STEP) {
            y.fire.step(Yard.STEP);
            for (Cell c : y.fire.alight()) if (first[c.y / 4] == 0) first[c.y / 4] = t;
        }
        assertTrue(first[3] > 0 && first[8] > first[3] + 8, "floors catch after " + java.util.Arrays.toString(first) + " s");
    }

    /** A room is kept while nothing round it changes: a hole in its roof lets the smoke out at the next look, and one nobody told of within a minute. */
    @Test
    void aHoleInTheRoofLetsTheSmokeOut() {
        for (boolean told : new boolean[]{true, false}) {
            Yard y = new Yard();
            for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int h = 0; h < 5; h++) if (x % 4 == 0 || z % 4 == 0 || h == 4) y.put(x, h, z, Stuff.STONE);
            y.put(1, 0, 1, Stuff.LOG).put(1, 1, 1, Stuff.LOG);
            y.start(7);
            for (int h = 0; h < 2; h++) y.fire.light(1, h, 1, 0);
            for (double t = 0; t < 60; t += Yard.STEP) y.fire.step(Yard.STEP);
            assertTrue(y.fire.smoke(2.5, 3.5, 2.5) > 0);
            for (int x = 1; x < 4; x++) {
                for (int z = 1; z < 4; z++) {
                    if (told) y.put(x, 4, z, Stuff.AIR);
                    else y.blocks.remove(Place.key(x, 4, z));
                }
            }
            double out = 0;
            while (y.fire.smoke(2.5, 3.5, 2.5) > 0 && out < 100) {
                y.fire.step(Yard.STEP);
                out += Yard.STEP;
            }
            assertTrue(out < (told ? 4 : 75), out + " s");
        }
    }

    /** Blocks round large rooms change all the time, so each search reads all of them anew: those read before are let go of as fast. */
    @Test
    void roomsReadAnewDoNotPileUp() {
        Yard y = new Yard();
        for (int r = 0; r < 8; r++) for (int x = 0; x < 32; x++) for (int z = 0; z < 32; z++) for (int h = 0; h < 6; h++)
            if (x == 0 || x == 31 || z == 0 || z == 31 || h == 0 || h == 5) y.put(r * 40 + x, h, z, Stuff.STONE);
        Fire f = y.start(1);
        for (int r = 0; r < 8; r++) {
            y.put(r * 40 + 5, 1, 5, Stuff.LOG);
            f.light(r * 40 + 5, 1, 5, 0);
        }
        for (int i = 0; i < 120; i++) {
            for (int r = 0; r < 8; r++) y.put(r * 40, 2, 9, i % 2 == 0 ? Stuff.BOARDS : Stuff.STONE);
            f.step(.5);
        }
        int all = 8 * (30 * 30 * 4 - 1);
        assertTrue(f.kept() >= all && f.kept() < 1.5 * all, f.kept() + " places kept of " + all);
    }

    @Test
    void fireGoesAlongWithAPiece() {
        Yard y = new Yard().put(0, 5, 0, Stuff.LOG).put(9, 0, 0, Stuff.BOARDS);
        Fire f = y.start(1);
        f.light(0, 5, 0, 0);
        f.step(Yard.STEP);
        Cell c = f.take(0, 5, 0);
        y.put(0, 5, 0, Stuff.AIR).put(8, 0, 0, Stuff.LOG);
        f.lay(8, 0, 0, c);
        for (double t = 0; t < 220; t += Yard.STEP) f.step(Yard.STEP);
        assertEquals(Cell.Stage.BURNS, f.at(9, 0, 0).stage(), "it lights what it fell beside");
    }

    @Test
    void anUnknownPlaceIsWaitedFor() {
        Yard y = new Yard().put(0, 0, 0, Stuff.LOG).put(1, 0, 0, Stuff.BOARDS);
        boolean[] ready = {false};
        Fire f = new Fire((a, b, c) -> a > 0 && !ready[0] ? null : y.get(a, b, c), c -> {}, 1);
        f.light(0, 0, 0, 0);
        for (double t = 0; t < 30; t += Yard.STEP) f.step(Yard.STEP);
        assertEquals(1, f.cells().size());
        ready[0] = true;
        for (double t = 0; t < 220; t += Yard.STEP) f.step(Yard.STEP);
        assertEquals(Cell.Stage.BURNS, f.at(1, 0, 0).stage());
    }

    @Test
    void whatIsNotInMemoryWaitsToo() {
        Yard y = new Yard().put(0, 0, 0, Stuff.CLOTH);
        boolean[] ready = {true};
        Fire f = new Fire((a, b, c) -> ready[0] ? y.get(a, b, c) : null, c -> y.gone++, 1);
        f.light(0, 0, 0, 0);
        f.step(Yard.STEP);
        double fuel = f.at(0, 0, 0).fuel;
        ready[0] = false;
        for (double t = 0; t < 100; t += Yard.STEP) assertTrue(f.step(Yard.STEP));
        assertEquals(fuel, f.at(0, 0, 0).fuel);
        assertEquals(0, y.gone);
    }

    @Test
    void stoneHoldsTheFlames() {
        // a stone wall and a stone floor between a burning stack and boards
        Yard y = new Yard();
        for (int a = -6; a <= 6; a++) for (int b = 0; b <= 9; b++) y.put(1, b, a, Stuff.STONE);
        for (int a = -6; a <= 0; a++) for (int c = -6; c <= 6; c++) y.put(a, 4, c, Stuff.STONE);
        for (int a = -1; a <= 1; a++) for (int b = 0; b < 3; b++) y.put(0, b, a, Stuff.LOG).put(2, b, a, Stuff.BOARDS);
        y.put(0, 5, 0, Stuff.CLOTH);
        Fire f = y.start(1);
        for (int a = -1; a <= 1; a++) for (int b = 0; b < 3; b++) f.light(0, b, a, 0);
        for (double t = 0; t < 300; t += Yard.STEP) f.step(Yard.STEP);
        assertEquals(Stuff.CLOTH, y.get(0, 5, 0));
        for (int a = -1; a <= 1; a++) for (int b = 0; b < 3; b++) assertEquals(Stuff.BOARDS, y.get(2, b, a));
        assertTrue(f.cells().stream().noneMatch(c -> c.x == 2 && c.charred() > .1));
    }

    @Test
    void whatWasPutOutEarlyIsStillGood() {
        Yard y = new Yard().put(0, 0, 0, Stuff.BOARDS);
        Fire f = y.start(1);
        f.light(0, 0, 0, 0);
        f.step(.2);
        f.douse(0, 0, 0, .75);
        for (double t = 0; t < 400; t += Yard.STEP) f.step(Yard.STEP);
        Cell c = f.at(0, 0, 0);
        assertTrue(c.strength() > .95, "strength " + c.strength());
        f.light(0, 0, 0, 0);
        f.step(Yard.STEP);
        assertEquals(Cell.Stage.BURNS, c.stage(), "dry again, it burns again");
    }

    /** Every creature asks in every tick whether its head is in smoke: in a hall that costs about what it does in a room, though the hall has ten times as many places. */
    @Test
    void aHallIsAskedForItsSmokeAsFastAsARoom() {
        double room = asked(14, 14, 10), hall = asked(50, 50, 8);
        assertTrue(hall < 3 * room, hall + " ns in a hall, " + room + " in a room");
    }

    /** Nanoseconds a question takes, the least of several rounds, asked all over the room right under its roof. */
    private static double asked(int wide, int deep, int high) {
        Fire f = burning(wide, deep, high, new HashSet<>());
        for (double t = 0; t < 120; t += Yard.STEP) f.step(Yard.STEP);
        double least = Double.MAX_VALUE;
        int n = 20_000;
        for (int round = 0; round < 8; round++) {
            int in = 0;
            long since = System.nanoTime();
            for (int i = 0; i < n; i++) if (f.smoke(.5 + i * 7 % wide, high - .1, .5 + i * 13 % deep) > 0) in++;
            least = Math.min(least, (System.nanoTime() - since) / (double) n);
            assertEquals(n, in);
        }
        assertEquals(0, f.smoke(-.5, high - .1, 1.5));
        assertEquals(0, f.smoke(1.5, high + .5, 1.5));
        return least;
    }

    /** 50 logs on fire in the middle of a closed room. */
    private static Fire burning(int wide, int deep, int high, Set<Long> logs) {
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int y = 0; y < 2; y++) logs.add(Place.key(wide / 2 - 2 + x, y, deep / 2 - 2 + z));
        Fire f = new Fire((x, y, z) -> logs.contains(Place.key(x, y, z)) ? Stuff.LOG : x >= 0 && x < wide && z >= 0 && z < deep && y >= 0 && y < high ? Stuff.AIR : Stuff.STONE, c -> logs.remove(Place.key(c.x, c.y, c.z)), 1);
        for (long k : logs) f.light(Place.x(k), Place.y(k), Place.z(k), 0);
        return f;
    }

    /** Smoke under the roof of a hall, of 50 burning logs, and none at the floor at first. */
    private static double smokeOf(int wide, int deep) {
        return smokeOf(wide, deep, 10);
    }

    private static double smokeOf(int wide, int deep, int high) {
        Fire f = burning(wide, deep, high, new HashSet<>());
        double most = 0;
        for (double t = 0; t < 120; t += Yard.STEP) {
            f.step(Yard.STEP);
            // all over the roof: a corner has it sooner or later, as the hall is cut
            double all = 0;
            for (int i = 0; i < 64; i++) all += f.smoke((i % 8 + .5) * wide / 8, high - .1, (i / 8 + .5) * deep / 8) / 64;
            most = Math.max(most, all);
            if (t < 14) assertEquals(0, f.smoke(1.5, .5, 1.5));
        }
        return most;
    }

    /** A hall has smoke under its roof however large it is, the thinner the larger, and there is no size at which it goes at once: it is the smoke that was made, over the roof there is. */
    @Test
    void aGreaterHallHasThinnerSmoke() {
        assertTrue(smokeOf(30, 30) > .15, "9000 m3: one who flies up there breathes it");
        double last = 1, first = 0;
        for (int side = 22; side <= 66; side += 2) {
            double now = smokeOf(side, side);
            if (first == 0) first = now;
            else assertTrue(now < last * 1.35 && last - now < .35 * first, side * side * 10 + " m3: " + now + " after " + last);
            last = now;
        }
        assertTrue(last < .5 * first, first + " in the smallest, " + last + " in the largest");
    }

    /** The same of its height. */
    @Test
    void aHigherHallHasThinnerSmoke() {
        double last = 1, first = 0;
        for (int high = 10; high <= 62; high += 2) {
            double now = smokeOf(14, 14, high);
            if (first == 0) first = now;
            else assertTrue(now < last * 1.1 && last - now < .2 * first, high + " high: " + now + " after " + last);
            last = now;
        }
        assertTrue(last < .5 * first, first + " in the lowest, " + last + " in the highest");
    }

    /** Poured fuel burns its time on stone, whatever rains on it, lies on slabs, falls with what held it and lights the floor it lies on. */
    @Test
    void fuelBurnsItsTimeWhereItLies() {
        Yard y = new Yard().put(0, 0, 0, Stuff.HOLDS).put(5, 0, 0, Stuff.HOLDS);
        Fire f = y.start(1);
        f.rain = true;
        f.pour(0, 1, 0, 60, 0);
        f.pour(5, 1, 0, 60, 0);
        f.pour(9, 0, 0, 60, 0);
        f.pour(5, 0, 0, 60, 0);
        assertNull(f.at(5, 0, 0), "there is no room in a slab");
        for (double t = 0; t < 50; t += Yard.STEP) {
            f.douse(0, 1, 0, 1);
            f.step(Yard.STEP);
            if (t < 20 && t + Yard.STEP >= 20) y.put(5, 0, 0, Stuff.AIR);
            if (t < 30 && t + Yard.STEP >= 30) y.put(9, 0, 0, Stuff.HOLDS);
        }
        assertTrue(f.at(0, 1, 0).flames() > 0);
        assertNull(f.at(5, 1, 0));
        assertTrue(f.at(5, 0, 0).flames() > 0, "it sank");
        assertNull(f.at(9, 0, 0), "a slab was laid on it");
        for (double t = 0; t < 15; t += Yard.STEP) f.step(Yard.STEP);
        assertNull(f.at(0, 1, 0));
        assertNull(f.at(5, 0, 0));
    }

    @Test
    void fuelLightsTheFloorUnderIt() {
        Yard y = new Yard().put(0, 0, 0, Stuff.BOARDS);
        Fire f = y.start(1);
        f.pour(0, 1, 0, 90, 0);
        for (double t = 0; t < 80; t += Yard.STEP) f.step(Yard.STEP);
        assertTrue(y.get(0, 0, 0) == Stuff.AIR || f.at(0, 0, 0).charred() > .5);
    }

    @Test
    void panesBurstBesideFlames() {
        Yard y = new Yard();
        for (int a = 0; a < 5; a++) for (int b = 0; b < 4; b++) y.put(0, b, a, Stuff.LOG).put(1, b, a, Stuff.GLASS);
        Fire f = y.start(1);
        for (int a = 0; a < 5; a++) for (int b = 0; b < 4; b++) f.light(0, b, a, 0);
        for (double t = 0; t < 90; t += Yard.STEP) f.step(Yard.STEP);
        assertTrue(y.blocks.values().stream().filter(s -> s == Stuff.GLASS).count() < 10);
    }

    /** A server cuts a step up, and saves between two: neither may show. */
    @Tag("manual")
    @Test
    void cutUpOrSavedItIsTheSameFire() {
        double[] end = new double[2], left = new double[2];
        for (int i = 0; i < 2; i++) {
            Yard y = new Yard().house(0, 0);
            y.start(7);
            y.fire.light(11, 0, 5, 4);
            for (int k = 0; k < 200; k++) {
                y.fire.begin(Yard.STEP);
                while (!y.fire.work()) if (i == 1) assertTrue(y.fire.busy());
            }
            assertTrue(y.fire.cells().stream().filter(c -> c.stage() == Cell.Stage.BURNS).allMatch(c -> c.by() == 4), "whose fire it is goes along");
            if (i == 1) {
                List<Cell.Saved> saved = y.fire.cells().stream().map(Cell::saved).toList();
                y.start(7);
                saved.forEach(y.fire::put);
                assertEquals(saved, y.fire.cells().stream().map(Cell::saved).toList());
            }
            // the last few logs go out when they please
            double out = 0;
            for (; out < 1200 && y.burning() > 20; out += Yard.STEP) y.fire.step(Yard.STEP);
            y.burn(Yard.STEP, 1200);
            end[i] = out;
            left[i] = y.fuel();
        }
        assertEquals(end[0], end[1], 60);
        assertEquals(left[0], left[1], 40);
    }

    /** Who asks where it burns goes by what the step noted: all that burns is in it, at the latest a step later, and nothing that falls burning is lost sight of. */
    @Test
    void whatBurnsIsNotedByTheStep() {
        Yard y = new Yard().house(0, 0);
        Fire f = y.start(1);
        y.spark();
        List<Cell> late = List.of();
        for (int i = 0; i < 400; i++) {
            f.step(.5);
            Set<Cell> noted = new HashSet<>(f.alight());
            for (Cell c : late) assertTrue(noted.contains(c) || c.gone() || c.stage() != Cell.Stage.BURNS, "burns for a step and is not noted");
            late = f.burning().stream().filter(c -> !noted.contains(c)).toList();
        }
        Fire fuel = new Yard().start(1);
        fuel.pour(0, 30, 0, 600, 0);
        for (int i = 0; i < 20; i++) {
            fuel.step(.5);
            assertEquals(fuel.burning(), fuel.alight());
        }
    }

    @Test
    void whatIsColdCostsNothing() {
        Yard y = new Yard().house(0, 0);
        y.start(7);
        y.spark();
        y.burn(Yard.STEP, 1200);
        // stone that stood in a fire is warm for half an hour
        for (double t = 0; t < 3600; t += 1) y.fire.step(1);
        assertFalse(y.fire.step(1));
        y.fire.begin(1);
        int parts = 1;
        while (!y.fire.work()) parts++;
        assertTrue(parts < 10, parts + " parts of work for a cold ruin of " + y.fire.cells().size());
    }
}
