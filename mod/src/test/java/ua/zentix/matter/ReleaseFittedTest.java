package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A small fire in large cells ({@link Release#fitted}). */
class ReleaseFittedTest {
    private static Release fire(Amounts a) { return new Release(0, 0, 0, Shape.column(0, 0, 0, 0, 3, 0, .8), a, 0, 1, Dust.GREY, false); }

    /** Its smoke is given along the way its plume takes until it is five cells wide; its amounts stay, and near by nothing changes. */
    @Test
    void aSmallFireInLargeCellsIsGivenHigher() {
        Release r = fire(Amounts.heat(1e5));
        assertSame(r, r.fitted(1, .05, 3, 0));
        Release far = r.fitted(4, .05, 3, 0); double f = 1e5 / .05 * 9.81 / (1.2 * 1005 * 293) / Math.PI;
        assertEquals(2.5 * 4 / .6, far.shape().ay(), 1e-6); assertEquals(1.6 * Math.cbrt(f) * Math.pow(far.shape().ax(), 2 / 3.) / 3, far.shape().ay(), .1);
        assertEquals(r.amounts(), far.amounts()); assertSame(far, far.fitted(4, .05, 3, 0));
        // a weak one stays low
        assertTrue(fire(Amounts.heat(1e3)).fitted(4, .05, 3, 0).shape().ay() < 5);
    }

    @Test
    void aJetStaysWhereItIs() {
        Release jet = fire(Amounts.heat(1e5).plus(Amounts.gas(50)));
        assertSame(jet, jet.fitted(8, .05, 3, 0));
    }
}
