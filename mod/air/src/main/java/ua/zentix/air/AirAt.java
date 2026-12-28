package ua.zentix.air;

/**
 * The air at a point at a moment.
 *
 * @param kelvin    temperature, K
 * @param humidity  relative humidity, 0..1
 * @param pascal    pressure, Pa
 * @param windX     wind along x (east), m/s
 * @param windZ     wind along z (south), m/s
 * @param stability Pasquill class of the air near the ground, 0 (A) .. 5 (F) ({@code Stability})
 * @param cloud     cover of the sky over the point, 0..1
 * @param rain      rain of the air masses over the point, 0..1 (not the game's)
 * @param front     difference between the masses that meet here, K: 0 inside a mass
 * @param warming   how fast the masses change the temperature here, K/min: above 0 a warm front comes, below 0 a cold one
 */
public record AirAt(double kelvin, double humidity, double pascal, double windX, double windZ, double stability,
                    double cloud, double rain, double front, double warming) {
    public double speed() {
        return Math.hypot(windX, windZ);
    }
}
