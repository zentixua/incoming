package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Eddies of the world's wind ({@link Gusts}). */
class GustsTest {
    /** They neither gather air nor thin it, and their spread is the one asked for. */
    @Test
    void eddiesHoldTheirSpreadAndMakeNoAir() {
        Gusts gusts = new Gusts(); double sum = 0, off = 0, h = .01; int n = 0;
        for (int x = -10; x < 10; x++) for (int y = 0; y < 10; y++) for (int z = -10; z < 10; z++) {
            double px = 97 * x, py = 61 * y, pz = 83 * z; double[] v = gusts.at(px, py, pz, 2);
            sum += v[0] * v[0] + v[1] * v[1] + v[2] * v[2]; n++;
            off = Math.max(off, Math.abs(gusts.at(px + h, py, pz, 2)[0] - v[0] + gusts.at(px, py + h, pz, 2)[1] - v[1] + gusts.at(px, py, pz + h, 2)[2] - v[2]) / h);
        }
        assertEquals(2, Math.sqrt(sum / n), .2);
        assertEquals(0, off, 1e-3);
    }

    /** A client that joins later, with its zero elsewhere, and begins with the same strike finds the same eddies. */
    @Test
    void aLateClientHasTheSameEddies() {
        Gusts early = new Gusts(), late = new Gusts();
        early.begin(7, 0, 0, 1000, 3, 1); for (int i = 0; i < 400; i++) early.pass(.05, 3, 1);
        late.begin(7, 1024, -2048, 1020, 3, 1);
        assertArrayEquals(early.at(1100, 40, -2000, 1), late.at(76, 40, 48, 1), 1e-6);
    }
}
