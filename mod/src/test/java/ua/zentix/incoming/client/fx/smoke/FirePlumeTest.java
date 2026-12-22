package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A fire's hot gas and its visible flame. */
class FirePlumeTest {
    /** A flame's hot gas is hot at its tip and nearly the air's fifty metres up; twenty blocks burn metres high. */
    @Test
    void hotGasCoolsWithHeight() {
        FirePlume p = new FirePlume(20);
        assertTrue(p.excess(1) > 100 && p.excess(50) < 10, p.excess(1) + " " + p.excess(50));
        assertTrue(p.flameHeight() > 0.5 && p.flameHeight() < 10, "flame " + p.flameHeight());
        assertTrue(p.axisSpeed(2) > p.axisSpeed(20), "the axis slows with height");
    }

    /**
     * Visible flame ({@link FirePlume#flameLight}) - luminous soot, not the average radiation flux: ~0,1 of a white wall at
     * noon (10³–10⁴ cd/m² - order of brightness of an open flame; one {@link FirePlume#FLAME_K} came out 3·10⁻⁴ —
     *  tongues are black during the day), color is orange (red is the largest, there is almost no blue).
     */
    @Test
    void visibleFlameIsTheLuminousSoot() {
        double[] l = new double[4];
        FirePlume.flameLight(l);
        assertTrue(l[3] > 0.03 && l[3] < 0.3, "flame brightness during the day: " + l[3]);
        assertEquals(l[3], FirePlume.FLAME_LUMINANCE, 1e-12);
        int c = FirePlume.FLAME_COLOR;
        assertEquals(255, c >> 16 & 255);
        assertTrue((c & 255) < 64 && (c >> 8 & 255) > 64, "orange: " + Integer.toHexString(c));
    }
}
