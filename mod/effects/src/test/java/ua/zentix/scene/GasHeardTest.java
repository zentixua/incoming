package ua.zentix.scene;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.base.api.Vent;
import ua.zentix.base.api.Vents;

/** What is heard of an opening is what went through it then. */
class GasHeardTest {
    private static final Vent WINDOW = new Vent(new Vec3(10, 5, 3), new Vec3(1, 0, 0), 2, 1, 40, 120, 588.15);

    /** Out of reach or after a jump nobody says that it has ended: it is silent and still from then on, and its last sound still comes. */
    @Test
    void whatIsClosedBlowsNoMore() {
        var o = new GasHeard.Opening();
        o.said.add(new Vents.Said(1, WINDOW, Double.POSITIVE_INFINITY, 100));
        o.close(140);
        assertEquals(0, o.last().vent().kg());
        assertEquals(40, GasHeard.at(o, 139).kg(), 1e-9);
        assertNull(GasHeard.at(o, 140));
        assertNull(GasHeard.at(o, 9999));
    }
}
