package ua.zentix.air;

/** Air somebody else knows better: a weather mod. It is asked at every point, so it answers from what it has at hand. */
@FunctionalInterface
public interface AirSource {
    /** The air at a point {@code altitude} m above sea level, or null where or when the source has none. */
    Offer at(double x, double altitude, double z, Moment moment);

    /**
     * @param windX    wind along x, m/s; with {@code windZ}, NaN: does not say
     * @param windZ    wind along z, m/s
     * @param kelvin   temperature, K; NaN: does not say
     * @param humidity relative humidity, 0..1; NaN: does not say
     * @param trust    0..1: 1 replaces our air, less mixes with it; falls to 0 towards the edge of what the source covers, so that nothing jumps there
     */
    record Offer(double windX, double windZ, double kelvin, double humidity, double trust) {
        public static Offer wind(double x, double z, double trust) {
            return new Offer(x, z, Double.NaN, Double.NaN, trust);
        }
    }
}
