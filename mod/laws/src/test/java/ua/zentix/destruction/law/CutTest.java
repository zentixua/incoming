package ua.zentix.destruction.law;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** What a charge that touches cuts through: FM 5-250 (1992), formulas 3-6 and B-7, tables 3-4, 3-5, B-3, fig. 3-15. */
class CutTest {
    /** A package M112: 1.25 lb of C4, 1.34 of TNT each (FM 5-250, table 1-2), kg. */
    private static final double M112_TNT_KG = 1.25 * 1.34 * 0.45359237;
    private static final double FOOT = 0.3048;

    /** kg of TNT the manual asks for to cut {@code r} m. */
    private static double charge(Cut m, double r, double c) {
        return r * r * r * m.factor(r) * c;
    }

    /**
     * The metric table gives the same charges as the table. 3-5 FM (packages C4 for reinforced concrete, calculated according to the form 3-6 in
     *  feet): wall 7 feet, charge without driving above the ground (C = 1,8) - 200 packages; 5 feet - 85. The steps of the tables in meters
     *  and feet coincide with 1,5 m (5 feet) - we check there.
     */
    @Test
    void metricTableMatchesFieldTable() {
        Cut rc = Cut.REINFORCED;
        assertEquals(200, charge(rc, 7 * FOOT, Cut.ON_FACE) / M112_TNT_KG, 200 * 0.03);
        assertEquals(85, charge(rc, 5 * FOOT, Cut.ON_FACE) / M112_TNT_KG, 85 * 0.03);
        // same wall, charge filled (C = 1): 111 packages; at the center of mass (C = 1, R - half thickness): 21
        assertEquals(111, charge(rc, 7 * FOOT, Cut.INSIDE) / M112_TNT_KG, 111 * 0.03);
        assertEquals(21, charge(rc, 3.5 * FOOT, Cut.INSIDE) / M112_TNT_KG, 21 * 0.05);
    }

    /** The breach radius is an inversion of the formula: the charge required by FM for this radius breaks through it (inside the steps). */
    @Test
    void radiusInvertsCharge() {
        for (Cut m : Cut.values()) {
            for (double r : new double[]{0.2, 0.6, 1.2, 1.7, 2.5, 4}) {
                for (double c : new double[]{Cut.INSIDE, Cut.ON_FACE}) {
                    double k = charge(m, r, c);
                    assertEquals(r, m.depth(k, c), 1e-9, m + " R " + r + " C " + c);
                }
            }
        }
    }

    /** More charge - no less penetration; the one who is scored penetrates more than the one who is not scored. */
    @Test
    void radiusGrowsWithCharge() {
        for (Cut m : Cut.values()) {
            double last = 0;
            for (double k = 0.1; k < 5000; k *= 1.05) {
                double r = m.depth(k, Cut.ON_FACE);
                assertTrue(r >= last, m + " " + k + " kg: " + r + " < " + last);
                assertTrue(m.depth(k, Cut.INSIDE) > r, m + " " + k + " kg");
                assertTrue(charge(m, r, Cut.ON_FACE) <= k * (1 + 1e-9), m + " " + k + " kg: for R " + r + " need more");
                last = r;
            }
        }
    }

    /** Table steps B-3: "0,3 m or less" at the cliff includes 0,3; in weak masonry “less than 1,5 m” - 1,5 is already the second. */
    @Test
    void bandEdges() {
        assertEquals(14.09, Cut.ROCK.factor(0.3), 0);
        assertEquals(7.69, Cut.ROCK.factor(0.31), 0);
        assertEquals(6.41, Cut.ROCK.factor(1.0), 0);
        assertEquals(5.13, Cut.POOR.factor(1.49), 0);
        assertEquals(4.64, Cut.POOR.factor(1.5), 0);
        assertEquals(1.12, Cut.EARTH.factor(9), 0);
    }
}
