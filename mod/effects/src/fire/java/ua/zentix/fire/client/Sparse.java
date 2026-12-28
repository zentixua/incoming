package ua.zentix.fire.client;

/**
 * Which flames of a large fire are shown: all near an eye, and further off so many that each doubling of the distance adds as many as the last. From the ground far flames
 * stand behind one another, so the edge of the fire stays closed, and the whole costs a bounded number. Each block has a rank of its own: one that is shown stays while the
 * eye comes nearer. No game classes.
 */
final class Sparse {
    /** Rings of distance from 1 m on, eight to a doubling. */
    static final int RINGS = 68;
    /** Steps of the distance within which all are shown, to a doubling of its square. A longer one is taken only when it leaves this share free, or the edge would swing. */
    private static final double STEPS = 8, SPARE = .1;

    private Sparse() {}

    /** @param d2 square of the distance, m² */
    static int ring(double d2) {
        // the exponent of the number and the first two bits after it
        return Math.min((Float.floatToRawIntBits((float) Math.max(d2, 1)) >> 21) - (127 << 2), RINGS - 1);
    }

    /** Where a ring begins, squared. */
    static double begins(int ring) {
        return Float.intBitsToFloat(ring + (127 << 2) << 21);
    }

    /** @param all2 square of the distance within which every flame is shown */
    static boolean shown(long at, double d2, double all2) {
        return d2 <= all2 || rank(at) * d2 < all2;
    }

    /** 0 to 1, the same for a place whoever looks. */
    private static double rank(long at) {
        long h = (at ^ at >>> 32) * 0x9E3779B97F4A7C15L;
        h = (h ^ h >>> 29) * 0xBF58476D1CE4E5B9L;
        return ((h ^ h >>> 32) >>> 11) * 0x1p-53;
    }

    /** How many would be shown of so many in each ring. */
    static double shown(int[] burn, double all2) {
        double n = 0;
        for (int i = 0; i < burn.length; i++) n += burn[i] * Math.min(1, 2 * all2 / (begins(i) + begins(i + 1)));
        return n;
    }

    /**
     * The square of the distance within which all are shown.
     *
     * @param was the last answer; 0: none yet
     * @param most how many flames there may be
     */
    static double all(int[] burn, double was, int most) {
        // down to where even a heap of fire at one's feet is thinned
        for (int i = (int) (STEPS * RINGS / 4); ; i--) {
            double all2 = Math.pow(2, i / STEPS);
            if (shown(burn, all2) <= (was > 0 && all2 > was * 1.01 ? most * (1 - SPARE) : most)) return all2;
        }
    }
}
