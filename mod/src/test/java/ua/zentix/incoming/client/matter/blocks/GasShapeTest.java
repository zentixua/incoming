package ua.zentix.incoming.client.matter.blocks;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static ua.zentix.incoming.client.matter.blocks.BlockWorld.box;

/** Which lines of a block its shape leaves free, and that gas never leaks around the middle of a pane or door. */
class GasShapeTest {
    private static int open(short lines) {
        return Integer.bitCount(lines & 0xFFFF);
    }

    private static int[] open(GasShape s) {
        return new int[]{open(s.minusX()), open(s.plusX()), open(s.minusY()), open(s.plusY()), open(s.minusZ()), open(s.plusZ())};
    }

    private static void lines(GasShape s, int... expected) {
        org.junit.jupiter.api.Assertions.assertArrayEquals(expected, open(s), s.toString());
    }

    @Test
    void emptyAndFull() {
        assertSame(GasShape.OPEN, GasShape.of(new double[0][]));
        assertSame(GasShape.CLOSED, GasShape.of(new double[][]{box(0, 0, 0, 16, 16, 16)}));
        // two halves make a full block; parts beyond the block (a fence's 1.5 height) are not its matter
        assertSame(GasShape.CLOSED, GasShape.of(new double[][]{box(0, 0, 0, 16, 8, 16), box(0, 8, 0, 16, 24, 16)}));
    }

    @Test
    void slabsAndStairs() {
        GasShape bottom = GasShape.of(new double[][]{box(0, 0, 0, 16, 8, 16)}), top = GasShape.of(new double[][]{box(0, 8, 0, 16, 16, 16)});
        lines(bottom, 8, 8, 0, 16, 8, 8);
        lines(top, 8, 8, 16, 0, 8, 8);
        assertEquals(GasShape.VOLUME / 2, bottom.air());
        assertEquals(0, bottom.plusX() & top.minusX(), "a bottom slab beside a top slab: they meet along an edge only");
        // stairs up toward +x: open on the low side and above it, shut behind and below
        lines(GasShape.of(new double[][]{box(0, 0, 0, 16, 8, 16), box(8, 8, 0, 16, 16, 16)}), 8, 0, 0, 8, 4, 4);
    }

    @Test
    void doorLeafHoldsOnItsSideOnly() {
        lines(GasShape.of(new double[][]{box(0, 0, 0, 3, 16, 16)}), 0, 16, 12, 12, 12, 12);
        lines(GasShape.of(new double[][]{box(13, 0, 0, 16, 16, 16)}), 16, 0, 12, 12, 12, 12);
        // a closed trapdoor on the floor of its block
        lines(GasShape.of(new double[][]{box(0, 0, 0, 16, 3, 16)}), 12, 12, 0, 16, 12, 12);
    }

    @Test
    void paneHoldsAndKeepsOneSide() {
        GasShape pane = GasShape.of(new double[][]{box(7, 0, 0, 9, 16, 16)});
        lines(pane, 0, 0, 8, 8, 8, 8);
        assertEquals(GasShape.VOLUME * 14 / 16, pane.air());
        assertEquals(GasShape.VOLUME * 7 / 16, pane.body());
        // a lone post lets gas by
        lines(GasShape.of(new double[][]{box(7, 0, 7, 9, 16, 9)}), 16, 16, 16, 16, 16, 16);
    }

    @Test
    void aPlateThinnerThanAVoxelStillHolds() {
        lines(GasShape.of(new double[][]{box(4.2, 0, 0, 4.4, 16, 16)}), 0, 16, 12, 12, 12, 12);
    }
}
