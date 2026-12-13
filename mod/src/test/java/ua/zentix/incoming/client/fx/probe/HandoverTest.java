package ua.zentix.incoming.client.fx.probe;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HandoverTest {
    /** The seeded puffs carry the young cloud's extinction, so (1 − h) young + h puffs is that extinction at every age. */
    @Test
    void drawnExtinctionIsConserved() {
        double soot = 420, fine = 1300;
        PuffLedger.Seed s = PuffLedger.conventional(1, 0, 0, 64, 0, 90, 0, 8, 5, 2, soot, fine, 0, 0, 10);
        double puffs = 0;
        for (int i = 0; i < s.count(); i++) puffs += s.rows()[i * PuffLedger.STRIDE + PuffLedger.SOOT] + s.rows()[i * PuffLedger.STRIDE + PuffLedger.FINE];
        double start = Handover.start(6, 8 * PuffLedger.CAP_PUFF, PuffLedger.GROW_H, 300), len = Handover.length(6);
        for (double t = 0; t < 30; t += 0.05) {
            double h = Handover.share(t, start, len);
            assertEquals(soot + fine, (1 - h) * (soot + fine) + h * puffs, 1e-9);
        }
    }

    @Test
    void handoverTakesTwoToFiveSecondsAndStartsWhenResolved() {
        assertEquals(2, Handover.length(1));
        assertEquals(5, Handover.length(60));
        // near: 1 m cells, a 4.8 m puff is resolved at once; at 1 km froxels (~8.8 m) need more growth
        assertEquals(6, Handover.start(6, 4.8, 0.5, 30));
        assertTrue(Handover.start(6, 4.8, 0.5, 1000) > 6);
        double prev = -1;
        for (double t = 0; t < 20; t += 0.1) {
            double h = Handover.share(t, 6, 3);
            assertTrue(h >= prev);
            prev = h;
        }
        assertEquals(0, Handover.share(6, 6, 3));
        assertEquals(1, Handover.share(9, 6, 3));
    }
}
