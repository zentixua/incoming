package ua.zentix.base.api;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** How fast a stream is by what goes through its opening. */
class VentTest {
    private static Vent mouth(double kg, double kelvin) {
        return new Vent(Vec3.ZERO, new Vec3(1, 0, 0), 9, 3, kg, kelvin);
    }

    /** Ideal gas at rest at p and T behind a sharp mouth: what goes through and how fast it is, by the tables (Anderson, Modern Compressible Flow, A.1). */
    @Test
    void asTheTablesHaveIt() {
        // at Mach .5 the pressure behind is 1.186 of that before, the density of the stream 1.0502 of that of gas at rest at the pressure before
        double c = Math.sqrt(1.4 * 287 * 900 / 1.05), dense = 101_325 / (287 * 900 / 1.05);
        Vent half = mouth(dense * .5 * c * 9 * .7, 900);
        assertEquals(.5 * c, half.speed(), .01 * c);
        assertEquals(dense, half.density(), .01 * dense);
        // ten times the air's pressure behind it: let out to the air it runs at 2.157 times its speed of sound there
        double rest = Math.sqrt(1.4 * 287 * 1500), through = 10. * 101_325 / (287 * 1500) * rest / 1.728 * 9 * .7;
        assertEquals(2.157 * rest / Math.sqrt(1 + .2 * 2.157 * 2.157), mouth(through, 1500).speed(), .01 * rest);
    }

    /** No stream is faster than its heat can make it, and none jumps where it reaches the speed of sound. */
    @Test
    void itGrowsWithoutAJumpAndNotForEver() {
        double was = 0, most = Math.sqrt(2 * 1005 * 1600.);
        for (double kg = 1; kg < 50_000; kg *= 1.02) {
            double v = mouth(kg, 1600).speed();
            assertTrue(v > was && v < most && v < 1.021 * was + 1, kg + " kg/s: " + was + ", " + v);
            was = v;
        }
        assertEquals(mouth(300, 900).speed(), mouth(-300, 900).speed());
        assertEquals(0, mouth(0, 900).speed());
        assertEquals(9, mouth(100, 900).spread(), 1e-6);
        assertTrue(mouth(5000, 1500).spread() > 10);
    }

    /** However strong it has been: the end of a cave's roar came a third of a second late and then all at once, 23 dB in a tick. */
    @Test
    void theEndOfARoarIsToldAsCloselyAsItsBeginning() {
        for (double kg = 6000; kg > 120; kg *= .9) assertTrue(!mouth(.7 * kg, 900).like(mouth(kg, 900)) || mouth(kg, 900).speed() > 550, kg + " kg/s");
        assertTrue(mouth(290, 900).like(mouth(300, 900)));
        assertFalse(mouth(-300, 900).like(mouth(300, 900)), "it turns");
        assertTrue(mouth(5, 900).like(mouth(20, 900)), "nobody hears that");
    }
}
