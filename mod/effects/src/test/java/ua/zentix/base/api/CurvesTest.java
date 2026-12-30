package ua.zentix.base.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;
import org.junit.jupiter.api.Test;

class CurvesTest {
    @Test
    void goesFromOneEndToTheOther() {
        assertEquals(0, Curves.smooth(2, 4, 1));
        assertEquals(.5, Curves.smooth(2, 4, 3));
        assertEquals(1, Curves.smooth(2, 4, 9));
        assertEquals(1, Curves.smooth(4, 2, 1));
    }

    /** The other way to write it, which stood in a dozen places: the same number to the last bit, or a law that takes this one would change. */
    @Test
    void theSameToTheLastBitAsMinAndMax() {
        Random r = new Random(1);
        for (int i = 0; i < 1_000_000; i++) {
            double a = r.nextGaussian() * 100, b = i % 50 == 0 ? a : r.nextGaussian() * 100, x = i % 7 == 0 ? a : r.nextGaussian() * 150;
            double t = Math.max(0, Math.min(1, (x - a) / (b - a)));
            assertEquals(Double.doubleToLongBits(t * t * (3 - 2 * t)), Double.doubleToLongBits(Curves.smooth(a, b, x)), a + " " + b + " " + x);
        }
    }
}
