package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How settled a blast cloud's smoke is ({@link SmokePuffs#settled}): a young rising cap keeps its billows. */
class SettledSmokeTest {
    @Test
    void rampFollowsTheThermalsRise() {
        double top = 200;
        assertEquals(0, SmokePuffs.settled(0, top));
        assertEquals(0, SmokePuffs.settled(0.3 * top, top), 1e-12, "the fast-rising cap keeps its billows");
        assertEquals(1, SmokePuffs.settled(top, top), 1e-12, "smoke that stopped rising is settled");
        assertEquals(1, SmokePuffs.settled(10 * top, top), 1e-12);
        assertEquals(0, SmokePuffs.settled(100, 0), "no thermal — no ramp");
        double last = 0;
        for (double t = 0; t <= top; t += 1) {
            double s = SmokePuffs.settled(t, top);
            assertTrue(s >= last && s - last < 0.02, "continuous and monotone at " + t);
            last = s;
        }
    }
}
