package ua.zentix.incoming.client.far;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The flipbook's ground dust is a light haze: never denser than the strike footage at the foot (optical depth 0.35–0.55). */
class FlipbookGroundTest {
    @Test
    void groundDustStaysAsLightAsTheFootage() {
        // the matter law gave optical depths 2–15 at the foot of a skirt
        for (double tau : new double[] {2, 5, 15, 1e3}) assertTrue(FlipbookClouds.groundTau(tau) <= 0.55, "τ " + tau);
        assertTrue(FlipbookClouds.groundTau(2) >= 0.35);
    }

    @Test
    void thinDustKeepsTheLaw() {
        // the card still fades on the law's time: shown τ follows the matter where it is thin, without a step
        assertEquals(0.02, FlipbookClouds.groundTau(0.02), 0.001);
        double last = 0;
        for (double tau = 0; tau < 20; tau += 0.01) {
            double shown = FlipbookClouds.groundTau(tau);
            assertTrue(shown >= last && shown - last < 0.011);
            last = shown;
        }
    }
}
