package ua.zentix.incoming.client.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
}
