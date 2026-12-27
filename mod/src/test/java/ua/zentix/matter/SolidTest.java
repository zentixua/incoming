package ua.zentix.matter;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SolidTest {
    private static final class MatterBlocksOpen implements MatterBlocks {
        @Override public boolean full(int x, int y, int z) { return false; }
        @Override public float height(float x, float z) { return 0; }
        @Override public ua.zentix.matter.source.Dust kind(float x, float z) { return ua.zentix.matter.source.Dust.GREY; }
        @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
        @Override public boolean fill(int level, int bx, int by, int bz, java.nio.ByteBuffer out) { return true; }
    }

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

    /** A cell between two moments shuts every face on the way; more of them only cost, and in a raid's coarse cells they were most of the price of falling pieces. */
    @Test
    void aLevelTakesNoMoreMomentsOfAWayThanItsCells() {
        for (double stride : new double[]{0, .01, .2, .5}) for (int l = 0; l < 6; l++) {
            int n = 9, last = -1, first = -1, many = 0; double cell = Math.min(MatterGrid.ACROSS[l], MatterGrid.UP[l]);
            for (int i = 0; i < n; i++) if (Bodies.drawn(i, n, stride, l)) { if (last >= 0) assertTrue((i - last) * stride <= cell + 1e-6, "level " + l); else first = i; last = i; many++; }
            assertEquals(n - 1, last, "the end of the step"); assertTrue(first * stride <= cell, "from the step before");
            assertTrue(many <= 1 + (n - 1) * stride / cell * 2, "level " + l + " takes " + many);
        }
    }

    /** Fast bodies leave no gap: two moments of the way are never farther apart than a fine cell, the spin counted, if the step is cut as asked. */
    @Test
    void theWayOfAFastBodyHasNoGaps() {
        MatterGrid grid = new MatterGrid(64, new MatterBlocksOpen()); grid.make(0, 0, 0, 0);
        for (double[] v : new double[][]{{0, 0}, {-4, 0}, {-15, 2}, {-39, 0}, {-60, 6}}) {
            Bodies.Held h = slab(v[0], v[1]); Bodies all = new Bodies(null); all.set(List.of(h)); double step = .1 / Math.max(1, Math.ceil(all.parts(grid, 1, .1)));
            List<Solid.Pose> way = Bodies.way(h, 1, 1 + step); assertTrue(way.size() <= Bodies.MOMENTS); assertEquals(1 + step, way.getLast().when, 1e-9);
            for (int i = 1; i < way.size(); i++) {
                Vector3d a = way.get(i - 1).turn.transform(new Vector3d(3, .5, 3)).add(0, way.get(i - 1).y, 0), b = way.get(i).turn.transform(new Vector3d(3, .5, 3)).add(0, way.get(i).y, 0);
                assertTrue(a.distance(b) <= Bodies.STRIDE * 1.05, v[0] + " m/s, " + v[1] + " rad/s: " + a.distance(b));
            }
            if (v[0] == 0) assertEquals(1, way.size());
        }
        // far from any matter it cuts no step
        Bodies.Held h = slab(-250, 0); h.pose.x = 500; Bodies all = new Bodies(null); all.set(List.of(h)); assertEquals(0, all.parts(grid, 1, .1)); h.pose.x = 0; assertTrue(all.parts(grid, 1, .1) > 6);
        // a crowded engine does not cut it: the way has no gaps all the same
        assertEquals(26, Bodies.way(slab(-124, 0), 1, 1.1).size());
    }

    /** A sheet counts however thin it is, a beam from a quarter of a metre at cells of half a metre; coarse cells leave out more. */
    @Test
    void whatIsSmallAgainstACellIsLeftOut() {
        Solid.Box sheet = new Solid.Box(0, 0, 0, 3, .01, 3), beam = new Solid.Box(0, 0, 0, 3, .1, .1), post = new Solid.Box(0, 0, 0, .125, 2, .125);
        assertTrue(Bodies.counts(sheet, .5f)); assertTrue(Bodies.counts(sheet, 8)); assertFalse(Bodies.counts(sheet, 16));
        assertFalse(Bodies.counts(beam, .5f)); assertTrue(Bodies.counts(post, .5f)); assertFalse(Bodies.counts(post, 1));
    }

    /** Of more than a step takes, those that look largest count; one in clean air, where no brick is, takes no place. */
    @Test
    void theLargestToTheEyeAreTaken() {
        MatterGrid grid = new MatterGrid(256, new MatterBlocksOpen());
        Brick near = grid.make(0, 0, 0, 0), far = grid.make(0, 12, 0, 0); Bodies all = new Bodies(null); List<Bodies.Held> many = new java.util.ArrayList<>();
        for (int i = 0; i < 40; i++) for (double x : new double[]{100, 4, 1000}) { Solid.Pose p = new Solid.Pose(); p.x = x; p.y = 4; p.z = 4; many.add(new Bodies.Held(Solid.box(1, 1, 1), p)); }
        all.set(many); var by = all.list(grid, 0, .05, false, 0, 0, 0);
        assertEquals(Bodies.MOST, all.bodies); assertEquals(40, by.get(near).size()); assertEquals(24, by.get(far).size());
        all.set(many.subList(2, 3)); assertTrue(all.list(grid, 0, .05, false, 0, 0, 0).isEmpty()); assertEquals(0, all.bodies); Bodies.warm();
    }

    @Test
    void aBodyHasOneToEightBoxesWithASize() {
        assertThrows(IllegalArgumentException.class, () -> new Solid(List.of())); assertThrows(IllegalArgumentException.class, () -> Solid.box(1, 0, 1));
        Solid.Box b = new Solid.Box(0, 0, 0, 1, 1, 1); assertThrows(IllegalArgumentException.class, () -> new Solid(java.util.Collections.nCopies(9, b)));
    }
}
