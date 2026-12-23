package ua.zentix.blast.law;

import org.junit.jupiter.api.Test;
import ua.zentix.base.api.SiteAir;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ThermalTest {
    /** The rise is followed only as far as it is asked for: in whatever order that is, the numbers are the same. */
    @Test
    void theRiseIsTheSameInWhateverOrderItIsAsked() {
        for (double heat : new double[]{0, 1e5, 1e9}) {
            Thermal early = thermal(heat), late = forgotten(heat);
            double[] height = new double[4000], radius = new double[4000], speed = new double[4000];
            for (int i = 0; i < 4000; i++) {
                height[i] = early.height(i * .13);
                radius[i] = early.radius(i * .13);
                speed[i] = early.rise(i * .13);
            }
            double top = late.topZ(), fastest = late.maxRise();
            for (int i = 3999; i >= 0; i--) {
                assertEquals(height[i], late.height(i * .13));
                assertEquals(radius[i], late.radius(i * .13));
                assertEquals(speed[i], late.rise(i * .13));
            }
            assertEquals(early.topZ(), top);
            assertEquals(early.maxRise(), fastest);
        }
    }

    private static Thermal thermal(double heat) {
        return new Thermal(Thermal.buoyancy(heat), 5, .1, SiteAir.STANDARD);
    }

    /** One with a table of its own: 32 others have pushed the last one out. */
    private static Thermal forgotten(double heat) {
        for (int i = 1; i <= 32; i++) new Thermal(1000 + i, 5, .1, SiteAir.STANDARD);
        return thermal(heat);
    }
}
