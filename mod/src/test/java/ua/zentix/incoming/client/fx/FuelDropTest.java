package ua.zentix.incoming.client.fx;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.model.FuelPool;

import static org.junit.jupiter.api.Assertions.assertTrue;

class FuelDropTest {
    /** A thrown drop burns from its own surface: with a pool's worth of fuel a second its thread of smoke was a black bar a metre thick. */
    @Test
    void aDropBurnsFromItsSurface() {
        double still = Math.PI * Explosions.FUEL_DROP * Explosions.FUEL_DROP * FuelPool.Fuel.PETROL.poolBurn;
        assertTrue(Explosions.FUEL_DROP_BURN >= still && Explosions.FUEL_DROP_BURN <= 5 * still, "kg/s " + Explosions.FUEL_DROP_BURN);
        // and holds the fuel for the few seconds it flies
        assertTrue(700 * Math.PI / 6 * Math.pow(Explosions.FUEL_DROP, 3) > Explosions.FUEL_DROP_BURN * 2.6);
    }
}
