package ua.zentix.incoming.client.matter.source;

import ua.zentix.incoming.nuclear.model.FuelPool;

/**
 * What explodes.
 *
 * @param tnt        charge, kg TNT
 * @param freeCarbon free carbon in its products, kg per kg ({@code BlastSource.Explosive.freeCarbon})
 * @param fuel       fuel left in the tank
 * @param fuelKg     its mass, kg
 */
public record Charge(double tnt, double freeCarbon, FuelPool.Fuel fuel, double fuelKg) {
    public static Charge bare(double tnt, double freeCarbon) {
        return new Charge(tnt, freeCarbon, FuelPool.Fuel.NONE, 0);
    }
}
