package ua.zentix.incoming.client.fx.smoke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The thinned launch cloud (Artem, 29.11): a quarter of its matter, gone by 40 s, with no step on the way. */
class LaunchCloudThinTest {
    @Test
    void aQuarterThenAFadeToNothing() {
        assertEquals(0.25, LaunchCloud.thin(0), 1e-12);
        assertEquals(0.25, LaunchCloud.thin(LaunchCloud.THIN_SHOWN), 1e-12);
        assertEquals(0, LaunchCloud.thin(LaunchCloud.THIN_SHOWN + LaunchCloud.THIN_FADE), 1e-12);
        double last = LaunchCloud.thin(0);
        for (double t = 0; t <= 45; t += 0.05) {
            double s = LaunchCloud.thin(t);
            assertTrue(s <= last + 1e-12, "the share never grows back");
            assertTrue(last - s < 0.002, "no step at " + t);
            last = s;
        }
    }
}
