package ua.zentix.matter;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SolidTest {
    private static Bodies.Held slab(double vy, double spin) {
        Solid.Pose p = new Solid.Pose(); p.when = 1; p.y = 10; p.vy = vy; p.wx = spin; return new Bodies.Held(Solid.box(3, .5, 3), p);
    }

    /** A pose known for one moment is moved on by its speed and spin, both ways. */
    @Test
    void aPoseGoesOnByItsSpeedAndSpin() {
        Solid.Pose p = slab(-4, Math.PI / 2).pose, q = p.on(2); assertEquals(6, q.y, 1e-9); assertEquals(2, q.when);
        // a quarter turn about x takes the body's z to minus y
        Vector3d z = q.turn.transform(new Vector3d(0, 0, 1)); assertEquals(-1, z.y, 1e-9); assertEquals(0, z.z, 1e-9);
        Solid.Pose back = q.on(1); assertEquals(10, back.y, 1e-9); assertEquals(1, Math.abs(back.turn.w), 1e-9);
        assertTrue(p.sound()); p.vx = Double.NaN; assertFalse(p.sound());
    }

    /** Fast bodies leave no gap: two moments of the way are never farther apart than a fine cell, the spin counted, if the step is cut as asked. */
    @Test
    void theWayOfAFastBodyHasNoGaps() {
        for (double[] v : new double[][]{{0, 0}, {-4, 0}, {-15, 2}, {-40, 0}, {-60, 6}}) {
            Bodies.Held h = slab(v[0], v[1]); Bodies all = new Bodies(null); all.set(List.of(h)); double step = .1 / Math.max(1, Math.ceil(all.parts(.1)));
            List<Solid.Pose> way = Bodies.way(h, 1, 1 + step); assertTrue(way.size() <= Bodies.MOMENTS); assertEquals(1 + step, way.getLast().when, 1e-9);
            for (int i = 1; i < way.size(); i++) {
                Vector3d a = way.get(i - 1).turn.transform(new Vector3d(3, .5, 3)).add(0, way.get(i - 1).y, 0), b = way.get(i).turn.transform(new Vector3d(3, .5, 3)).add(0, way.get(i).y, 0);
                assertTrue(a.distance(b) <= Bodies.STRIDE * 1.05, v[0] + " m/s, " + v[1] + " rad/s: " + a.distance(b));
            }
            if (v[0] == 0) assertEquals(1, way.size());
        }
    }

    /** A sheet counts however thin it is, a beam from a quarter of a metre at cells of half a metre; coarse cells leave out more. */
    @Test
    void whatIsSmallAgainstACellIsLeftOut() {
        Solid.Box sheet = new Solid.Box(0, 0, 0, 3, .01, 3), beam = new Solid.Box(0, 0, 0, 3, .1, .1), post = new Solid.Box(0, 0, 0, .125, 2, .125);
        assertTrue(Bodies.counts(sheet, .5f)); assertTrue(Bodies.counts(sheet, 8)); assertFalse(Bodies.counts(sheet, 16));
        assertFalse(Bodies.counts(beam, .5f)); assertTrue(Bodies.counts(post, .5f)); assertFalse(Bodies.counts(post, 1));
    }

    @Test
    void aBodyHasOneToEightBoxesWithASize() {
        assertThrows(IllegalArgumentException.class, () -> new Solid(List.of())); assertThrows(IllegalArgumentException.class, () -> Solid.box(1, 0, 1));
        Solid.Box b = new Solid.Box(0, 0, 0, 1, 1, 1); assertThrows(IllegalArgumentException.class, () -> new Solid(java.util.Collections.nCopies(9, b)));
    }
}
