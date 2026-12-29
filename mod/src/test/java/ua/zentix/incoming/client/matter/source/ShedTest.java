package ua.zentix.incoming.client.matter.source;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.model.GroundTremor;
import ua.zentix.incoming.nuclear.model.HobBlast;
import ua.zentix.matter.source.Emitter;

import static org.junit.jupiter.api.Assertions.*;

class ShedTest {
    /** Burst on the ground, soil, the wave at .6 of the speed of sound; {@code front}: its arrival, s. */
    private static GroundTremor at(double kt, double m, double front) {
        return GroundTremor.of(kt, 0, m, HobBlast.psi(m, 0, kt), 0, false, front, 206, 1);
    }

    @Test
    void nearALittleFarNothing() {
        assertTrue(Shed.outside(at(15, 1000, 2.84)));
        assertTrue(Shed.outside(at(15, 1500, 5.27)));
        assertFalse(Shed.outside(at(100, 5500, 24.4)), "far off no dust at all");
        assertNull(Shed.film(at(100, 5500, 24.4), Ground.SAND, 0, 0, 0, 6, 1));
    }

    @Test
    void theFilmIsThinDryAndOverWithTheFront() {
        GroundTremor g = at(15, 1500, 5.27);
        Emitter sand = Shed.film(g, Ground.SAND, 0, 0, 0, 6, 1), turf = Shed.film(g, Ground.TURF, 0, 0, 0, 6, 1);
        double depth = sand.total().matter() / (Math.PI * 36);
        assertTrue(depth > .001 && depth < .02, "seen from above next to nothing: " + depth);
        assertTrue(turf == null || turf.total().matter() < .2 * sand.total().matter());
        for (Ground none : new Ground[]{Ground.WATER, Ground.SNOW, Ground.WOOD}) assertNull(Shed.film(g, none, 0, 0, 0, 6, 1));
        assertEquals(g.firstAt(), sand.start(), 1e-9);
        assertEquals(g.frontAt(), sand.end(), 1e-9);
    }

    @Test
    void grainsHopOnlyNear() {
        assertTrue(at(15, 1000, 2.84).hop(2.8) > .3);
        GroundTremor far = at(100, 5500, 24.4), mid = at(15, 3000, 12.56);
        for (double t = 0; t < 30; t += .1) {
            assertEquals(0, far.hop(t));
            assertEquals(0, mid.hop(t));
        }
    }
}
