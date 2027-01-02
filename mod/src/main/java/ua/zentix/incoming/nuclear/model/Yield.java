package ua.zentix.incoming.nuclear.model;

/**
 * Optimal airburst height of a yield. Ceiling 1 Mt
 * ({@code Loadout.Nuke.MAX_YIELD}): heavy zone (ground pressure from 5 psi) grows as Y^⅔; for 15 kt at 592 m it reaches
 * 1.6 km — about 33 thousand chunks.
 */
public final class Yield {
    private Yield() {}

    /** Burst height maximizing 5 psi area, m: 240·Y^(1/3) (15 kt → ~590 m, 1 Mt → 2.4 km). */
    public static double optimalBurstHeight(double yieldKt) {
        return 240 * Math.cbrt(yieldKt);
    }
}
