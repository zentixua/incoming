package ua.zentix.incoming.nuclear.model;

/** How high a burst of a yield goes off. */
public final class Yield {
    private Yield() {}

    /** Burst height maximizing 5 psi area, m: 240·Y^(1/3) (15 kt → ~590 m, 1 Mt → 2.4 km). */
    public static double optimalBurstHeight(double yieldKt) {
        return 240 * Math.cbrt(yieldKt);
    }
}
