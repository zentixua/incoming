package ua.zentix.incoming.nuclear.model;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.Detonation;


import static org.junit.jupiter.api.Assertions.*;

class GroundTremorTest {
    /** The tremor {@code m} m from a burst on the ground in the default world: the game's own front. */
    private static GroundTremor at(double kt, double m, double depth, boolean rock) {
        Detonation d = Detonation.forecast(Vec3.ZERO, kt, false, 1, 0).withWave(.6f);
        double front = d.arrivalTicks(m) / 20, speed = 10 / (d.arrivalTicks(m + 5) - d.arrivalTicks(m - 5)) * 20;
        return GroundTremor.of(kt, 0, m, HobBlast.psi(m, 0, kt), depth, rock, front, speed, 1);
    }

    /** Peak ground speed measured at Sugar, 1.2 kt on the ground: 37.7, 24.5, 12.6 mm/s at 299, 457, 711 m (LLNL-TR-787576, table 5). */
    @Test
    void theMeasuredSurfaceBurst() {
        double[][] seen = {{299.4, .03767}, {457.3, .02447}, {710.7, .01265}};
        for (double[] s : seen) assertEquals(1, at(1.2, s[0], 0, false).frontMps() / s[1], .15, "at " + s[0]);
    }

    /** Sauer's law of outrunning in rock and soil of 2000 m/s and 2.1 t/m³ is within its own spread and ours: a factor of 3: it was drawn for far stronger waves. */
    @Test
    void besideSauer() {
        for (double[] c : new double[][]{{15, 1000}, {15, 1500}, {15, 3000}, {100, 5500}, {1000, 11000}}) {
            double r = c[1] / 304.8 / Math.cbrt(c[0] / 1000), sauer = 4e5 / (2.1 * .75 * 2000 / .3048 * r * r) * .3048;
            double ours = at(c[0], c[1], 0, false).frontMps();
            assertTrue(sauer / ours < 3 && ours / sauer < 3, sauer + " and " + ours);
        }
    }

    @Test
    void groundFirstThenTheWaveAndItGrowsUntilTheFront() {
        for (double[] c : new double[][]{{15, 1000}, {15, 1500}, {15, 3000}, {100, 5500}, {1000, 11000}}) for (double depth : new double[]{0, 20, 60}) {
            GroundTremor g = at(c[0], c[1], depth, depth > 0);
            assertTrue(g.firstAt() < g.frontAt() - 1, "time to feel it");
            assertTrue(g.frontMps() > g.firstMps() * .9, "the second is the heavier");
            assertEquals(0, g.mps(g.firstAt() - .01));
            double last = 0;
            for (double t = g.firstAt() + 1 / g.hz(); t < g.frontAt(); t += .05) {
                assertTrue(g.wave(t) >= last);
                last = g.wave(t);
            }
            assertEquals(g.frontMps(), g.wave(g.frontAt()), 1e-9);
            assertTrue(g.mps(g.end()) < .01 * g.frontMps() + 1e-3 * g.firstMps());
        }
    }

    /** The sound of the ground ({@code FrontLaw}) begins 1.2 s before the front: by then the wave's own trembling is the stronger one. */
    @Test
    void theShudderBeginsWithTheSecondPush() {
        for (double m : new double[]{1500, 2000, 3000}) {
            GroundTremor g = at(15, m, 0, false);
            assertTrue(g.wave(g.frontAt() - 1.2) > g.first(g.frontAt() - 1.2), "at " + m);
        }
    }

    @Test
    void deeperIsWeakerAndRockTooAndABurstInTheAirGivesNoFirstPush() {
        GroundTremor top = at(15, 1500, 0, true), mine = at(15, 1500, 20, true), deep = at(15, 1500, 60, true);
        assertTrue(top.frontMps() > mine.frontMps() && mine.frontMps() > deep.frontMps());
        assertTrue(mine.frontMps() > .8 * top.frontMps(), "twenty blocks are little against a wave of hundreds");
        assertEquals(.5, top.frontMps() / at(15, 1500, 0, false).frontMps(), 1e-9);
        double h = Yield.optimalBurstHeight(15), slant = Math.hypot(1500, h);
        GroundTremor air = GroundTremor.of(15, h, slant, HobBlast.psi(1500, h, 15), 0, false, 6, 205, 1);
        assertEquals(0, air.firstMps());
        assertTrue(air.frontMps() > 0);
        assertTrue(GroundTremor.coupling(15, 40) < 1 && GroundTremor.coupling(15, 40) > 0);
    }

    @Test
    void nearTheBurstNothingComesBeforeTheWave() {
        GroundTremor g = GroundTremor.of(15, 0, 100, 500, 0, false, .02, 5000, 1);
        assertEquals(g.frontAt(), g.firstAt());
        assertEquals(0, g.mps(.01));
    }

    @Test
    void farIsFelt() {
        double near = GroundTremor.felt(at(15, 1500, 0, false).frontMps()), far = GroundTremor.felt(at(100, 5500, 0, false).frontMps());
        assertTrue(near > 1.7 * far && far > .1, near + " " + far);
        assertEquals(0, GroundTremor.felt(.0009));
        assertEquals(1, GroundTremor.felt(.2));
    }

    /** On a smaller map all of it takes place in as much less time, and is as strong. */
    @Test
    void aSmallerMapIsTheSameSooner() {
        double k = .1;
        GroundTremor life = GroundTremor.of(15, 0, 1500, 3.6, 0, false, 5.3, 206, 1), small = GroundTremor.of(15, 0, 1500, 3.6, 0, false, k * 5.3, 206, k);
        for (double before : new double[]{3, 1.2, .5, 0})
            assertEquals(life.frontMps() / (1 + before / life.leadS()), small.frontMps() / (1 + k * before / small.leadS()), 1e-9);
        assertEquals(k * life.firstAt(), small.firstAt(), 1e-9);
    }

    /** A style shows it stronger or weaker; when it comes, and how it grows, no style changes. */
    @Test
    void aStyleChangesTheStrengthAlone() {
        GroundTremor law = at(15, 1500, 0, false), film = law.shown(2.2);
        assertEquals(law.firstAt(), film.firstAt());
        assertEquals(law.frontAt(), film.frontAt());
        for (double t = 0; t < film.end(); t += .1) assertEquals(2.2 * law.mps(t), film.mps(t), 1e-12);
        assertTrue(at(15, 3000, 0, false).shown(2.2).hop(12.56) > 0 && at(15, 3000, 0, false).shown(2.2).hop(12.56) < .3, "a pebble or two at 3 km");
        assertEquals(0, law.shown(0).mps(3));
    }

    @Test
    void grainsHopOnlyNear() {
        assertTrue(at(15, 1000, 0, false).hop(2.8) > .3);
        for (double t = 0; t < 30; t += .1) {
            assertEquals(0, at(100, 5500, 0, false).hop(t));
            assertEquals(0, at(15, 3000, 0, false).hop(t));
        }
    }
}
