package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Shape;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** A small fire in large cells ({@link Release#fitted}). */
class ReleaseFittedTest {
    private static final MatterBlocks OPEN = blocks(1000);

    /** Ground under y = 0 and a roof at {@code roof}, open to the sides. */
    private static MatterBlocks blocks(int roof) {
        return new MatterBlocks() {
            @Override public float height(float x, float z) { return 0; }
            @Override public Dust kind(float x, float z) { return Dust.EARTH; }
            @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
            @Override public boolean fill(int level, int bx, int by, int bz, ByteBuffer out) { return true; }
            @Override public boolean full(int x, int y, int z) { return y < 0 || y == roof; }
        };
    }

    private static Release fire(Amounts a) { return new Release(0, 0, 0, Shape.column(0, 0, 0, 0, 3, 0, .8), a, 0, 1, Dust.GREY, false); }

    /** Its smoke is given along the way its plume takes until it is five cells wide; its amounts stay, it moves as fast as its plume does there, and near by nothing changes. */
    @Test
    void aSmallFireInLargeCellsIsGivenHigher() {
        Release r = fire(Amounts.heat(1e5));
        assertSame(r, r.fitted(OPEN, 1, .05, 3, 0));
        Release far = r.fitted(OPEN, 4, .05, 3, 0); double f = 1e5 / .05 * 9.81 / (1.2 * 1005 * 293) / Math.PI;
        assertEquals(2.5 * 4 / .6, far.shape().ay(), 1e-6); assertEquals(1.6 * Math.cbrt(f) * Math.pow(far.shape().ax(), 2 / 3.) / 3, far.shape().ay(), .1);
        // the push its heat gave it on the way: half of what it has at the end, x / u seconds old
        double push = .5 * r.amounts().heat() * far.shape().ax() / 3;
        assertEquals(push, far.amounts().pushY(), 1e-9 * push); assertEquals(r.amounts(), far.amounts().plus(Amounts.push(0, -far.amounts().pushY(), 0))); assertSame(far, far.fitted(OPEN, 4, .05, 3, 0));
        // a weak one would creep over twelve cells: it stays as it is
        Release weak = fire(Amounts.heat(1e3)); assertSame(weak, weak.fitted(OPEN, 8, .05, 3, 0));
    }

    /** Under a canopy open to the sides nothing is given above it. */
    @Test
    void aFireUnderARoofStaysUnderIt() {
        Release r = fire(Amounts.heat(1e5));
        assertSame(r, r.fitted(blocks(5), 4, .05, 3, 0));
    }

    @Test
    void aJetStaysWhereItIs() {
        Release jet = fire(Amounts.heat(1e5).plus(Amounts.gas(50)));
        assertSame(jet, jet.fitted(OPEN, 8, .05, 3, 0));
    }
}
