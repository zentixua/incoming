package ua.zentix.incoming.warhead;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ua.zentix.destruction.law.Cut;
import ua.zentix.destruction.law.Opening;
import ua.zentix.incoming.strike.WeaponType;

/** Our warheads by the library's law of what a charge that touches cuts through. */
class WarheadCutTest {
    /**
     * Mod warheads on rock (stone, ordinary masonry) without driving: a rocket (150 kg) penetrates a meter, not three (R ≈ 2,7 m);
     * shahed (50 kg) - a meter, not two (≈ 1,75 m); “Grad” (6,4 kg) does not penetrate the meter (≈ 0,77 m). The earth is loose: the rocket
     *  pierces ~4,2 m above the void.
     */
    @Test
    void warheadsInRock() {
        Cut rock = Cut.ROCK;
        double missile = rock.depth(WeaponType.MISSILE.spec().charge(), Cut.ON_FACE);
        assertEquals(2.68, missile, 0.01);
        double drone = rock.depth(WeaponType.DRONE.spec().charge(), Cut.ON_FACE);
        assertEquals(1.75, drone, 0.01);
        double grad = rock.depth(WeaponType.ROCKET.spec().charge(), Cut.ON_FACE);
        assertTrue(grad < 1, "\"Grad\" breaks through a meter of stone: " + grad);
        assertEquals(4.21, Cut.EARTH.depth(WeaponType.MISSILE.spec().charge(), Cut.ON_FACE), 0.01);
        assertTrue(Cut.REINFORCED.depth(150, Cut.ON_FACE) < missile);
    }

    /**
     * Two independent laws agree: a tamped charge in soil penetrates to a void as far as the depth from which an
     * underground explosion still ejects soil (TM 5-855-1, λ = 1 m/kg^⅓, {@link BuriedBlast}), within 10%.
     */
    @Test
    void tampedEarthBreachMatchesBuriedBlast() {
        for (double k : new double[]{50, 150, 2423}) {
            double r = Cut.EARTH.depth(k, Cut.INSIDE);
            double breach = ua.zentix.destruction.law.Crater.HELD * Math.cbrt(k);
            assertEquals(breach, r, 0.1 * breach, k + " kg");
        }
    }

    /** Charge ball: 150 kg cast TNT - 0,28 m. */
    @Test
    void chargeRadius() {
        assertEquals(0.28, Opening.ball(150), 0.005);
    }
}
