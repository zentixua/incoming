package ua.zentix.blast.law;

import org.junit.jupiter.api.Test;
import ua.zentix.base.api.LocalWind;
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

    /** So is the drift, and a cloud that lives for seconds has no tables for minutes. */
    @Test
    void theDriftIsTheSameInWhateverOrderItIsAsked() {
        SiteAir air = new SiteAir(.012, 3, -4, .14, 3, .5);
        Thermal step = new Thermal(Thermal.buoyancy(1e7), 20, .5, air), once = new Thermal(Thermal.buoyancy(1e7), 20, .5, air);
        step.driftX(5);
        assertEquals(Thermal.FIRST, step.room());
        double[] x = new double[3000], z = new double[3000];
        for (int i = 0; i < 3000; i++) {
            x[i] = step.driftX(i * .13);
            z[i] = step.driftZ(i * .13);
        }
        for (int i = 2999; i >= 0; i--) {
            assertEquals(x[i], once.driftX(i * .13));
            assertEquals(z[i], once.driftZ(i * .13));
        }
    }

    /** A puff's place and width by one look into the tables are those of the laws one by one: in calm, in wind over a field and among houses, past the table's end too. */
    @Test
    void oneLookTellsWhatTheLawsTell() {
        LocalWind houses = new LocalWind(64, 1, 8, 5.6, .8, 2, .3, 60);
        SiteAir[] airs = {SiteAir.STANDARD, new SiteAir(.012, 3, -4, .14, 3, .5), new SiteAir(.02, -6, 2, .3, 5, .5, houses), new SiteAir(.012, 9, 1, .1, 0, .5, houses)};
        double[] at = new double[5];
        for (SiteAir air : airs) for (double heat : new double[]{0, 1e5, 1e8}) {
            Thermal asked = new Thermal(Thermal.buoyancy(heat), 5, .1, air), laws = new Thermal(Thermal.buoyancy(heat), 5, .1, air);
            for (double t = 0; t < 700; t += t < 5 ? .013 : 1.37) {
                asked.at(t, at, 1);
                assertEquals(laws.driftX(t), at[1], 1e-9 * (1 + Math.abs(at[1])));
                assertEquals(laws.height(t), at[2], 0);
                assertEquals(laws.driftZ(t), at[3], 1e-9 * (1 + Math.abs(at[3])));
                double sigma = Math.sqrt(laws.sigmaH(t) * laws.sigmaV(t));
                assertEquals(sigma, at[4], 1e-3 * sigma, "at " + t + " s of " + heat + " J");
            }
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
