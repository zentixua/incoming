package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The slow laws' turns ({@link Shifts}): no time is left out, whatever the steps, and a usual step has one law at most. */
class ShiftsTest {
    @Test
    void allTimeIsGivenToEachLaw() {
        for (double[] steps : new double[][]{{.05}, {.1}, {.05, .05, .1}, {.05 / 6, .05}, {.3}, {8}}) {
            Shifts shifts = new Shifts(); double time = 0; double[] had = new double[Shifts.MANY]; int most = 0;
            for (int k = 0; k < 2000; k++) {
                double dt = steps[k % steps.length]; shifts.pass(dt); time += dt; int now = 0;
                for (int i = 0; i < Shifts.MANY; i++) { had[i] += shifts.of(i); if (shifts.of(i) > 0) now++; assertTrue(time - had[i] < 2 * Shifts.EVERY + dt, "law " + i + " waits at " + time); }
                most = Math.max(most, now);
            }
            if (steps[0] <= .1) assertEquals(1, most, "steps of " + steps[0]); if (steps[0] == 8) assertEquals(time, had[0], 1e-2);
        }
    }

    @Test
    void aTurnThatCouldNotBeTakenComesAgain() {
        Shifts shifts = new Shifts(); int k = 0; while (shifts.of(Shifts.RAYS) == 0) { shifts.pass(.05); k++; }
        assertEquals(8, k); shifts.later(Shifts.RAYS); assertEquals(0, shifts.of(Shifts.RAYS));
        int more = 0; while (shifts.of(Shifts.RAYS) == 0) { shifts.pass(.05); more++; }
        assertTrue(more <= 8); assertEquals((k + more) * .05, shifts.of(Shifts.RAYS), 1e-4);
    }

    /** A lagging card answers no reading for long: the rays wait, the matter's own laws do not. */
    @Test
    void whatIsPutOffHoldsNobodyBack() {
        Shifts shifts = new Shifts(); double time = 0, last = 0;
        for (int k = 0; k < 400; k++) {
            shifts.pass(.05); time += .05; if (shifts.of(Shifts.RAYS) > 0) shifts.later(Shifts.RAYS);
            if (shifts.of(1) > 0) { assertTrue(time - last < 1.5 * Shifts.EVERY, "at " + time + " after " + (time - last)); last = time; }
        }
    }

    /** A gap of the clock is crossed in strides, over as many frames as the card needs: a turn put off before it has all its time by its end. */
    @Test
    void aGapIsMadeUp() {
        Shifts shifts = new Shifts(); double time = 0; double[] had = new double[Shifts.MANY];
        for (int k = 0; k < 8; k++) { shifts.pass(.05); time += .05; for (int i = 0; i < Shifts.MANY; i++) had[i] += shifts.of(i); }
        had[Shifts.RAYS] -= shifts.of(Shifts.RAYS); shifts.later(Shifts.RAYS);
        for (double dt : Matter.strides(30)) { shifts.pass(dt); time += dt; for (int i = 0; i < Shifts.MANY; i++) had[i] += shifts.of(i); }
        assertTrue(time > 30); for (int i = 0; i < Shifts.MANY; i++) assertTrue(time - had[i] < 2 * Shifts.EVERY && had[i] <= time + 1e-3, "law " + i + ": " + had[i] + " of " + time);
    }
}
