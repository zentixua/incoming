package ua.zentix.blast.client;

import ua.zentix.blast.law.FuelBall;

/**
 * What goes off.
 *
 * @param kg     TNT
 * @param carbon free carbon in its gas, kg a kilogram
 * @param fuel   that burns in the ball, kg ({@link FuelBall#ballKg})
 * @param joules heat a kilogram of it gives
 * @param soot   a kilogram of it gives over a pool, kg
 * @param vx     m/s, the way the fuel flew
 */
public record Shot(double kg, double carbon, double fuel, double joules, double soot, double vx, double vy, double vz) {
    /** Free carbon of TNT: half of all it has. */
    public static final double TNT = .185;

    public static Shot bare(double kg, double carbon) {
        return new Shot(kg, carbon, 0, 0, 0, 0, 0, 0);
    }

    Shot times(double air) {
        return new Shot(kg * air, carbon, fuel * air, joules, soot, vx, vy, vz);
    }
}
