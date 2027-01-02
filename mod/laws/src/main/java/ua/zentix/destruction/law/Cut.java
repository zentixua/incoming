package ua.zentix.destruction.law;

/**
 * Material groups of the breaching charge rule, FM 5-250 "Explosives and Demolitions" (1992), app. B: K = R³·M·C, K kg TNT, R m of
 * material cut through to a free rear face, M by table B-3 in steps of R (metres), C by how the charge is placed.
 * The rule names the charge; the inverse, the thickness a given charge cuts, is ours: the largest R the charge pays for.
 */
public enum Cut {
    /** Soil, sand, snow. */
    EARTH(false, 1, new double[]{}, 1.12),
    /** Timber, poor masonry, dried clay. */
    POOR(false, .8, new double[]{1.5}, 5.13, 4.64),
    /** Brick, stone, plain concrete, rock. */
    ROCK(true, .7, new double[]{.3, 1, 1.5, 2}, 14.09, 7.69, 6.41, 5.13, 4.32),
    /** Dense concrete, dressed stone. */
    DENSE(true, .6, new double[]{.3, 1, 1.5, 2}, 18.26, 9.93, 8.33, 6.57, 5.61),
    /** Reinforced concrete. */
    REINFORCED(true, .5, new double[]{.3, 1, 1.5, 2}, 28.19, 15.38, 12.81, 10.09, 8.65);

    /** C of fig. 3-15: a charge lying on the face; a charge inside the mass. */
    public static final double ON_FACE = 1.8, INSIDE = 1;

    /** Crater size against dry soil: soil 1, rock 0.7 (TM 23-200: 0.8 for granite); the rest est. */
    public final double crater;
    private final boolean firstInclusive;
    private final double[] bounds, factor;

    Cut(boolean firstInclusive, double crater, double[] bounds, double... factor) {
        this.firstInclusive = firstInclusive;
        this.crater = crater;
        this.bounds = bounds;
        this.factor = factor;
    }

    /** M for a cut {@code r} m deep. */
    double factor(double r) {
        int i = 0;
        while (i < bounds.length && (i == 0 && firstInclusive ? r > bounds[0] : r >= bounds[i])) i++;
        return factor[i];
    }

    /** Metres of this material {@code kg} of TNT cuts, placed with factor {@code c}. */
    public double depth(double kg, double c) {
        if (!(kg > 0)) return 0;
        double best = 0;
        for (int i = 0; i < factor.length; i++) {
            double lo = i == 0 ? 0 : bounds[i - 1], hi = i < bounds.length ? bounds[i] : Double.POSITIVE_INFINITY, r = Math.cbrt(kg / (factor[i] * c));
            if (r >= lo) best = Math.max(best, Math.min(r, hi));
        }
        return best;
    }
}
