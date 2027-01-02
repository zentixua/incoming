package ua.zentix.destruction.law;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CraterTest {
    /** Ambrosini, Luccioni, Danesi 2003: 250 kg on the ground (EMRTC), their table 5 b, and the spread of some 200 bursts of Kinney and Graham. */
    @Test
    void aChargeOnTheGroundDigsWhatWasMeasured() {
        assertEquals(3.8, 2 * Crater.of(250, 0, 1).radius(), .15 * 3.8);
        double[][] table = {{50, 2.76}, {100, 2.92}, {150, 3.40}, {200, 3.58}, {250, 3.78}, {300, 3.94}, {400, 4.50}, {500, 4.60}};
        for (double[] row : table) assertEquals(row[1], 2 * Crater.of(row[0], 0, 1).radius(), .15 * row[1], row[0] + " kg");
        for (double kg : new double[]{3, 6.4, 50, 150, 2423}) {
            Crater c = Crater.of(kg, 0, 1);
            double d = 2 * c.radius() / Math.cbrt(kg);
            assertTrue(d >= .8 * .7 && d <= .8 * 1.3, kg + " kg: " + d);
            assertEquals(.25, c.depth() / (2 * c.radius()), 1e-9);
        }
    }

    @Test
    void deeperItDigsMoreAndThenNothing() {
        double w = Math.cbrt(2423), on = Crater.of(2423, 0, 1).radius();
        assertEquals(on, Crater.of(2423, -3, 1).radius());
        assertTrue(Crater.of(2423, .5 * w, 1).radius() > 1.4 * on && Crater.of(2423, .95 * w, 1).radius() < .4 * on);
        assertEquals(0, Crater.of(2423, Crater.HELD * w, 1).volume());
        assertFalse(Crater.of(2423, 2 * w, 1).digs(0));
        assertEquals(0, Crater.of(0, 0, 1).radius());
    }

    /** What is thrown out is what the bowl has lost. */
    @Test
    void theBowlHoldsItsVolume() {
        Crater c = Crater.of(450, 0, Cut.ROCK.crater);
        double v = 0, step = .001;
        for (double r = step / 2; r < c.radius(); r += step) v += 2 * Math.PI * r * step * c.bowl(r);
        assertEquals(c.volume(), v, .001 * v);
        assertEquals(0, c.bowl(c.radius()));
    }
}
