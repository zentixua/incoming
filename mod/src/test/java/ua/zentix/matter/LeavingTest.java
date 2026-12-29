package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The law by which matter leaves the air ({@link Leaving}): it stands on known grain sizes, and is whole over a step of any length. */
class LeavingTest {
    /** Grains of the fine dust, m, and the share of its light each size takes (DustModel's bins, by mass .2, .3, .3). */
    private static final double[] SIZE = {3e-6, 15e-6, 40e-6}, SHARE = {.2 / 3, .3 / 15, .3 / 40};

    /** Stokes with Cunningham's slip and the drag of Schiller and Naumann, quartz in air. */
    private static double stokes(double d) {
        double slip = 1 + 2 * 6.6e-8 / d * (1.257 + .4 * Math.exp(-.55 * d / 6.6e-8)), v = 2650 * 9.81 * d * d * slip / 18 / 1.81e-5, still = v;
        for (int i = 0; i < 60; i++) v = still / (1 + .15 * Math.pow(1.2 * v * d / 1.81e-5, .687));
        return v;
    }

    private static double sum() { double s = 0; for (double v : SHARE) s += v; return s; }

    @Test void itsSpeedsAreThoseOfItsGrains() {
        double mean = 0; for (int i = 0; i < 3; i++) mean += SHARE[i] / sum() * stokes(SIZE[i]);
        assertEquals(mean, Leaving.fall(1), .03 * mean, "fresh"); assertEquals(stokes(SIZE[0]), Leaving.fall(0), .1 * stokes(SIZE[0]), "the finest that are left");
    }

    /** One density a cell beside each size by itself, in layers that thin as clouds do: a TNT's, a tower's, a great wave's, an evening's haze. */
    @Test void oneNumberSettlesAsSeparateSizesDo() {
        double[][] clouds = {{15, .15, 20, 2}, {40, .3, 30, 2}, {150, .02, 300, 1}, {300, 3e-4, 600, 1}}; double worst = 0;
        for (double[] c : clouds) {
            double left = 1;
            for (int t = 5; t <= 3600; t += 5) {
                left *= Math.exp(-Leaving.fall(c[1] * left * Math.pow(1 + t / c[2], -c[3])) * 5 / c[0]);
                double sizes = 0; for (int i = 0; i < 3; i++) sizes += SHARE[i] / sum() * Math.exp(-stokes(SIZE[i]) * t / c[0]);
                worst = Math.max(worst, Math.abs(left - sizes));
            }
        }
        assertTrue(worst < .08, "the shares settled differ by " + worst);
    }

    @Test void twoStepsTakeWhatOneOfTheirSumTakes() {
        for (double density : new double[]{3, .08, .051, .01, 1e-4, 1e-7}) for (double high : new double[]{.5, 4, 64}) for (double dt : new double[]{.05, 1, 60, 900}) {
            double once = Leaving.left(density, high, dt), twice = Leaving.left(Leaving.left(density, high, .3 * dt), high, .7 * dt);
            assertEquals(once, twice, 1e-9 * density); assertTrue(once <= density && once >= 0);
            double small = density; for (int i = 0; i < 20000; i++) small -= dt / 20000 * (Leaving.fall(small) + Leaving.DUST_LAID) / high * small;
            assertEquals(small, once, 2e-3 * density, "it is the law of its own small steps");
        }
        for (int pace = 0; pace <= Leaving.STEPS; pace++) assertEquals(Leaving.left(pace, 70), Leaving.left(pace, 25) * Leaving.left(pace, 45), 1e-12);
    }

    @Test void onlyWhatNobodySeesGoesIntoTheHaze() {
        assertEquals(0, Leaving.pace(Leaving.SEEN)); assertEquals(0, Leaving.pace(1)); assertEquals(Leaving.STEPS, Leaving.pace(Leaving.UNSEEN)); assertEquals(Leaving.STEPS, Leaving.pace(0));
        int was = Leaving.STEPS; for (double c = 0; c < .1; c += .001) { int is = Leaving.pace(c); assertTrue(is <= was && was - is <= 1, "no leap at " + c); was = is; }
    }

    /** Beside the wind's own eddies: cells that hold them all are not mixed besides, wide ones by all of them, some tens of m²/s as measured in the lowest kilometre. */
    @Test void wideCellsAreMixedByTheEddiesTheyCannotHold() {
        Gusts g = new Gusts(); double spread = Gusts.spread(5.4, 0); assertTrue(g.mixes(1, spread) < .05, "near the eye nothing changes: " + g.mixes(1, spread));
        double was = 0; for (float h : MatterGrid.ACROSS) { double k = g.mixes(h, spread); assertTrue(k >= was); was = k; } assertTrue(was > 10 && was < 100, "all of them: " + was);
    }
}
