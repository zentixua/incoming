package ua.zentix.base.api;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import ua.zentix.base.api.Openings.Face;
import ua.zentix.base.api.Openings.One;

class OpeningsTest {
    private final Openings all = new Openings();

    private static Face out(int x, int y, double kg) {
        return new Face(x, y, 0, 5, kg, kg * 1005 * 300, kg * .01, 0);
    }

    private static List<Face> hole(int x0, int y0, int w, int h) {
        List<Face> l = new ArrayList<>();
        for (int x = x0; x < x0 + w; x++) for (int y = y0; y < y0 + h; y++) l.add(out(x, y, 2));
        return l;
    }

    @Test
    void facesSideBySideAreOneHole() {
        List<Face> l = hole(0, 0, 3, 2);
        l.addAll(hole(10, 1, 1, 1));
        List<One> o = all.tick(l, .05);
        assertEquals(2, o.size());
        Vent gate = o.getFirst().vent();
        assertEquals(6, gate.area());
        assertEquals(2, gate.wide());
        assertEquals(240, gate.kg(), 1e-9);
        assertEquals(588, gate.kelvin(), .5);
        assertEquals(1.5, gate.at().x, 1e-6);
        assertEquals(0, gate.at().z, 1e-6, "on the face, not in the block");
        assertEquals(-1, gate.way().z);
        assertEquals(.01, gate.soot(), 1e-9);
        // what it lets by by its law is what was said
        assertEquals(gate.kg(), gate.density() * gate.speed() * gate.area() * .7, 1e-6);
    }

    @Test
    void aHoleStaysTheSameWhileItGrowsAndJoins() {
        List<Face> two = hole(0, 0, 3, 3);
        two.addAll(hole(5, 0, 1, 1));
        List<One> first = all.tick(two, .05);
        int big = first.get(0).key(), small = first.get(1).key();
        List<One> grown = all.tick(hole(-1, 0, 7, 3), .05);
        assertEquals(1, grown.size());
        assertEquals(big, grown.getFirst().key());
        List<One> apart = all.tick(two, .05);
        assertEquals(big, apart.get(0).key());
        assertNotEquals(small, apart.get(1).key(), "what was shut and opens again is another");
    }

    /** A burning room with an open door: cold air in below, smoke out above. */
    @Test
    void inBelowAndOutAboveAreTwo() {
        List<One> o = all.tick(List.of(out(0, 0, -1), out(0, 1, 1)), .05);
        assertEquals(2, o.size());
        for (One one : o) assertEquals(one.vent().at().y > 1 ? 20 : -20, one.vent().kg(), 1e-9);
        assertEquals(0, o.stream().filter(x -> x.vent().kg() < 0).findFirst().orElseThrow().vent().soot());
    }

    @Test
    void aSlitIsAsNarrowAsItIs() {
        assertEquals(1, all.tick(hole(0, 0, 9, 1), .05).getFirst().vent().wide());
    }
}
