package ua.zentix.incoming.client.fx.smoke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;

/**
 * A conventional cloud is seen for minutes by footage, not the 30–60 min of the contrast law (Artem, 29.11.2026: hundreds of
 * long clouds over a raid stood as one opaque layer), and thins out smoothly instead of vanishing.
 */
class CloudShownLifeTest {
    private static CloudModel cloud(WeaponType w) {
        return new CloudModel(BlastSource.of(w, false), CloudModel.Air.STANDARD);
    }

    @Test
    void cloudsAreSeenForMinutesGrowingWithCharge() {
        double shahed = cloud(WeaponType.DRONE).life, missile = cloud(WeaponType.MISSILE).life;
        // the B-2 bomb's 2.4 t charge in the air (its breach cloud is built from the share that reaches air)
        double bomb = new CloudModel(BlastSource.air(2400), CloudModel.Air.STANDARD).shownLife;
        assertTrue(shahed > 60 && shahed < 180, "Shahed-136 " + shahed);
        assertTrue(missile > shahed && missile < 300, "cruise missile " + missile);
        assertEquals(360, bomb, 15, "B-2 bomb");
        for (WeaponType w : new WeaponType[]{WeaponType.ROCKET, WeaponType.LOITER}) {
            double life = cloud(w).life;
            assertTrue(life >= cloud(w).fireSeconds && life <= 180, w + " " + life);
        }
    }

    @Test
    void cloudThinsOutWithoutAJump() {
        CloudModel m = cloud(WeaponType.MISSILE);
        assertEquals(1, m.fade(0.5 * m.life), 1e-9, "dense through the first part of its life");
        double prev = 1;
        for (int i = 0; i <= 1000; i++) {
            double f = m.fade(m.life * (0.6 + 0.4 * i / 1000.0));
            assertTrue(prev - f < 0.01, "a step at " + i + ": " + prev + " -> " + f);
            prev = f;
        }
        assertEquals(0, m.fade(m.life), 1e-9);
    }
}
