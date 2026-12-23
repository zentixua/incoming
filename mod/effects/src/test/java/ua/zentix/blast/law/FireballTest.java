package ua.zentix.blast.law;

import org.junit.jupiter.api.Test;
import ua.zentix.base.api.BlackBody;
import ua.zentix.base.api.SiteAir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FireballTest {
    @Test
    void theTableOfGlowIsPlancksLaw() {
        for (double k = 3000; k > Fireball.DRAPER_K; k -= 5) assertEquals(BlackBody.luminance(k), Fireball.glowLuminance(k), .002 * BlackBody.luminance(k));
    }

    /** From a grenade to a heap of TNT: it rises, grows, runs through all its pictures and goes dark without a jump. */
    @Test
    void burnsAndCoolsWithoutJumps() {
        for (double kg : new double[]{.3, 8, 19.2, 500}) for (double high : new double[]{0, .5, 50}) {
            Fireball b = new Fireball(kg, 0, 0, high, SiteAir.STANDARD);
            double step = b.fireSeconds / 2000, r = 0, h = 0, picture = 0;
            for (double t = step; t < b.fireSeconds - step; t += step) {
                String where = kg + " kg, " + high + " m, at " + t;
                if (r > 0) {
                    assertTrue(Math.abs(b.ballRadius(t) - r) < .06 * b.heBall, where);
                    assertTrue(Math.abs(b.ballHeight(t) - h) < .06 * b.heBall, where);
                    assertTrue(b.picture(t) >= picture - 1e-9 && b.picture(t) - picture < 1.5, where);
                }
                r = b.ballRadius(t);
                h = b.ballHeight(t);
                picture = b.picture(t);
            }
            assertTrue(picture > Fireball.PICTURES - 2 && picture < Fireball.PICTURES, kg + " kg ends dark: " + picture);
        }
    }
}
