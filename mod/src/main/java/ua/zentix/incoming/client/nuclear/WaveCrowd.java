package ua.zentix.incoming.client.nuclear;

/**
 * Several nuclear waves at one ear within seconds: together they are as loud as one, the newest over the tails of the others, as the
 * mix of ordinary explosions does it. Without it a dozen fronts add up into the output limiter, which flattens and pumps all of them.
 */
final class WaveCrowd {
    /** A wave's weight falls by e in this many ticks. */
    private static final double FALL = 80;
    /** The common volume comes back by at most this share a tick (it gives way at once). */
    private static final double BACK = 0.02;
    /** Waves that came this close together, ticks, are one burst of cracks: after this many, no more of the three-sided ones. */
    private static final int CRACKS = 3;
    /** Sum of squares of the waves' volumes now, and the common factor. */
    private static double sum, factor = 1;

    private WaveCrowd() {}

    /** A wave of volume {@code v} (0..1) has come. */
    static void add(double v) {
        sum += v * v;
        factor = Math.min(factor, of(sum));
    }

    /** Client tick. */
    static void tick() {
        sum *= Math.exp(-2 / FALL);
        if (sum < 1e-6) sum = 0;
        double to = of(sum);
        factor = to < factor ? to : Math.min(to, factor * (1 + BACK));
    }

    /** Volume of each wave's sounds now. */
    static double factor() {
        return factor;
    }

    /** Whether so many loud waves sound already that a new one brings its crack from one side only. */
    static boolean dense() {
        return sum > CRACKS;
    }

    /** The common factor for a sum of squares. */
    static double of(double sum) {
        return 1 / Math.sqrt(Math.max(1, sum));
    }

    static void reset() {
        sum = 0;
        factor = 1;
    }
}
