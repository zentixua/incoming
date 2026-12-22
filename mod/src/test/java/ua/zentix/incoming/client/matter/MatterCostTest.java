package ua.zentix.incoming.client.matter;

import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL30;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatterCostTest {
    @Test
    void aSlowCardGetsLargerCellsUntilItKeepsUpAndNeverSwings() {
        double c = 1, before = 0; int turns = 0;
        for (int i = 0; i < 200; i++) {
            double n = MatterCost.next(c, 28 / (c * c), 7);          // cost falls with the square of the cell
            if ((n - c) * before < 0) turns++;
            if (n != c) before = n - c;
            c = n;
        }
        assertTrue(28 / (c * c) <= 7.01, "keeps up: " + c); assertTrue(turns <= 1, "settles");
        assertEquals(1, MatterCost.next(1, 1, 7)); assertEquals(MatterCost.MOST, MatterCost.next(4, 900, 7));
    }

    /** Seconds a driver takes to compile are no stall of the card; a stall is, whatever the thread did. */
    @Test
    void compilingIsNoStall() {
        assertEquals(20, MatterCost.card(3020, 3000)); assertEquals(1190, MatterCost.card(1200, 10)); assertEquals(0, MatterCost.card(5, 9));
    }

    /** A camera on a missile keeps its past; an eye put elsewhere has none that fits. */
    @Test
    void aFlyingCameraIsNoJump() {
        assertFalse(MatterPass.jumped(12, 1 / 60.));                 // a missile's camera, a frame at 60 a second
        assertFalse(MatterPass.jumped(240, .5));
        assertTrue(MatterPass.jumped(17, 1 / 60.)); assertTrue(MatterPass.jumped(1500, 1));
    }

    /** The memory written in docs/design/matter/picture.md is counted by these sizes. */
    @Test
    void theBytesOfATexelAreCounted() {
        assertEquals(8, MatterGl.texel(GL30.GL_RGBA16F)); assertEquals(16, MatterGl.texel(GL30.GL_RGBA32F));
        assertEquals(4, MatterGl.texel(GL30.GL_R32F)); assertEquals(2, MatterGl.texel(GL30.GL_R16UI));
    }
}
