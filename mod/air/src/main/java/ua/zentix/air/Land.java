package ua.zentix.air;

/** What lies under the air, in features of a kilometre and more. Asked about places nobody has loaded: an answer never loads a chunk. */
@FunctionalInterface
public interface Land {
    /** Open plain at sea level, everywhere: for whoever knows nothing of the land. */
    Land PLAIN = (x, z) -> Place.PLAIN;

    Place at(double x, double z);

    /**
     * @param celsius usual temperature of the biome at sea level, °C ({@link #celsius})
     * @param height  ground above sea level, m
     * @param sea     share of water around, 0..1
     */
    record Place(double celsius, double height, double sea) {
        static final Place PLAIN = new Place(Place.celsius(.8), 0, 0);

        /** From the game's biome temperature: .15, below which it snows, is 0 °C, plains (.8) are 15 °C. */
        public static double celsius(double biome) {
            return (biome - .15) * 23;
        }
    }
}
