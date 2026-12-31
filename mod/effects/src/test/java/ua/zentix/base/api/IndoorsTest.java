package ua.zentix.base.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class IndoorsTest {
    /** Whatever is worth counting, a room lets go little by little and holds nothing where the count ends. */
    @Test
    void aRoomPassesIntoTheOpenWithoutAStep() {
        for (int most : new int[]{6001, 9600, 25_600, 100_000}) {
            Indoors in = Indoors.of(most);
            assertTrue(in.most >= most && in.sure >= Indoors.WHOLE, in.sure + " of " + in.most);
            assertEquals(0, in.open(in.sure));
            double last = 1;
            for (int n = in.sure + 1; n <= in.most; n++) {
                double now = Indoors.holds(n, in.open(n));
                assertTrue(now <= last && last - now < .01, "from " + last + " to " + now + " at " + n + " of " + most);
                last = now;
            }
            assertEquals(0, last, 1e-9);
        }
    }

    @Test
    void whatIsNotWorthMoreIsCountedWhole() {
        Indoors in = Indoors.of(1500.7);
        assertEquals(1500, in.most);
        assertEquals(0, in.open(5000));
    }
}
