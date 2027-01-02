package ua.zentix.scene;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.base.api.Vent;
import ua.zentix.base.api.Vents;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Emitter;

/** What an opening gives is what it is told to let out, no more and no less. */
class GasShownTest {
    private static final Vent WINDOW = new Vent(new Vec3(10, 5, 3), new Vec3(1, 0, 0), 2, 1, 40, 120, 588.15, .01, .2);

    private static Emitter of(Vent v, double more) {
        return GasShown.emitter(new Vec3(8, 5, 3), new GasShown.Jet(v, .1, true, 1), more);
    }

    @Test
    void kilogramsOutAreKilogramsInTheAir() {
        Amounts a = of(WINDOW, 0).total();
        assertEquals(4 * .01 * 1e4, a.soot(), 1e-6);
        assertEquals(4 * .2 * 107, a.fine(), 1e-6);
        assertEquals(4 * 1005 * 300 * 9.80665 / (1.225 * 1005 * 288.15), a.heat(), 1e-6);
        // its own volume in the cold, and what its heat makes of it
        assertEquals(4 / 1.225 * 588.15 / 288.15, a.gas(), 1e-6);
        assertEquals(4 * 120 / 1.225, a.pushX(), 1e-6);
        assertEquals(0, a.pushY());
        // what others beside it let out goes with it
        assertEquals(2 * a.soot(), of(WINDOW, 4).total().soot(), 1e-6);
    }

    @Test
    void whatGoesInGivesNothingAndDrawsBack() {
        Amounts a = of(WINDOW.times(-.5), 0).total();
        assertEquals(0, a.matter());
        assertEquals(0, a.gas());
        assertTrue(a.pushX() < 0);
    }

    @Test
    void itIsBornBeforeTheHole() {
        var s = of(WINDOW, 0).keys().getFirst().shape();
        assertTrue(s.x() > 2 && s.x() < 3, "" + s.x());
        assertTrue(s.ax() > 0);
    }

    /** Out of reach or after a jump nobody says that it has ended: it is silent and still from then on, and its last sound still comes. */
    @Test
    void whatIsClosedBlowsNoMore() {
        var o = new GasShown.Opening();
        o.said.add(new Vents.Said(1, WINDOW, Double.POSITIVE_INFINITY, 100));
        o.close(140);
        assertEquals(0, o.last().vent().kg());
        assertEquals(40, GasShown.at(o, 139).kg(), 1e-9);
        assertNull(GasShown.at(o, 140));
        assertNull(GasShown.at(o, 9999));
    }
}
