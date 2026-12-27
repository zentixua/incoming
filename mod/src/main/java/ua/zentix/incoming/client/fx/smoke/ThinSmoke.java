package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.incoming.client.fx.layer.RibbonNoise;

import java.util.ArrayList;
import java.util.List;

/**
 * What the matter engine does not hold: trails thinner than its cells (burning pieces, clods, spent boosters: {@link Puffs}) and
 * water that condenses and goes with the pressure (a blast's fog, a vapour collar: {@link Wisps}). Drawn as ribbons
 * ({@code far/SmokeRibbons}), as the projectiles' trails are.
 */
public final class ThinSmoke {
    /** A source of strips: asked every frame at the {@link SmokeClock}'s time. */
    public interface Source {
        /** Its strips at {@code seconds}; false: exhausted, it leaves. */
        boolean draw(double seconds, Strips out);

        /** Exhausted even without frames ({@link #tick}). */
        boolean ended();

        /** Of its ribbons' noise. */
        long seed();
    }

    /** Where a source lays its strips. */
    @FunctionalInterface
    public interface Strips {
        /**
         * A piece between two cross-sections of a trail: each end's centre, σ, m, soot and dust, kg per metre of axis; the dust's albedo ω'
         * by channel (after delta-Eddington, {@link SmokeOptics#dustAlbedo}); each end's place along the trail's matter, m, and age, s
         * (the noise moves with them).
         */
        void strip(double ax, double ay, double az, double sigmaA, double sootA, double dustA, double bx, double by, double bz, double sigmaB,
                   double sootB, double dustB, float albedoR, float albedoG, float albedoB, double alongA, double alongB, double ageA, double ageB);
    }

    private static final List<Source> SOURCES = new ArrayList<>();

    private ThinSmoke() {}

    public static void add(Source s) {
        SOURCES.add(s);
    }

    /** Still drawn (a world change or replay seek clears it). */
    public static boolean holds(Source s) {
        for (Source x : SOURCES) if (x == s) return true;
        return false;
    }

    public static int sources() {
        return SOURCES.size();
    }

    /** Every source to the frame; one that returns false leaves. */
    public static void each(java.util.function.Predicate<Source> draws) {
        SOURCES.removeIf(s -> !draws.test(s));
    }

    /** Client tick (unpaused): exhausted sources leave even when nothing is drawn. */
    public static void tick() {
        SOURCES.removeIf(Source::ended);
    }

    /** World change, replay seek. */
    public static void reset() {
        SOURCES.clear();
        Puffs.forgetTrails();
    }

    /**
     * A lone ball of fog, half-size twice {@code sigma}: {@code area} m² of extinction of water drops as a tube's two ends through its
     * centre, upright, holding it whole ({@link RibbonNoise#endMatter}).
     */
    static void fog(Strips out, double x, double y, double z, double sigma, double area, double age) {
        if (!(area > 0) || !(sigma > 0)) return;
        // centre depth across the tube from the matter over the axis its ends cover (two steps settle it, as Puffs.endTau)
        double across = area / (Math.sqrt(2 * Math.PI) * sigma), tau = across / (2 * sigma * Math.sqrt(Math.PI / 2));
        for (int n = 0; n < 2; n++) tau = across / (2 * sigma * RibbonNoise.endMatter(tau));
        float w = SmokeOptics.DROP_W;
        double perMetre = area / SmokeOptics.dustK(w, w, w) / (2 * sigma * RibbonNoise.endMatter(tau));
        int n = RibbonNoise.END_PIECES;
        double[] at = new double[n + 1], share = new double[n + 1];
        RibbonNoise.end(tau, at, share);
        for (int side = -1; side <= 1; side += 2) {
            for (int m = 1; m <= n; m++) {
                int ka = side < 0 ? n - m + 1 : m - 1, kb = side < 0 ? n - m : m;
                double a = side * at[ka] * sigma, b = side * at[kb] * sigma;
                out.strip(x, y + a, z, sigma, 0, perMetre * share[ka], x, y + b, z, sigma, 0, perMetre * share[kb],
                        w, w, w, a, b, age, age);
            }
        }
    }
}
