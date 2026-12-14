package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.incoming.client.TickTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Client cloud sources and their clock. A source ({@link Source}: explosion cloud, launch cloud, fire smoke, {@link #add})
 * emits Gaussian matter clumps by its law ({@link Sink}); the volume draws them as matter rows and its strips as ribbons
 * ({@code far/MatterRows}, {@code far/SmokeRibbons}, {@link #quads}). Without Minecraft or OpenGL.
 * <p>
 * <b>Matter</b> uses {@link CloudModel} optics: soot (albedo 0.25, asymmetry 0.5), dust (albedo from soil color,
 * asymmetry 0.6), drops (albedo ~1, asymmetry 0.85).
 */
public final class SmokeGrid {
    /** Air temperature, K (as cloud model). */
    public static final float AIR_K = (float) CloudModel.T_AIR;

    /** Soot, dust, drops: albedo ω' and asymmetry g' after delta-Eddington (f = g²), mass extinction σ', m²/kg. */
    public static final float SOOT_W, SOOT_G, DUST_G, DROP_W, DROP_G;
    public static final double SOOT_K, DROP_K;

    static {
        double f = CloudModel.SOOT_G * CloudModel.SOOT_G;
        SOOT_W = (float) ((1 - f) * CloudModel.SOOT_W / (1 - f * CloudModel.SOOT_W));
        SOOT_G = (float) (CloudModel.SOOT_G / (1 + CloudModel.SOOT_G));
        SOOT_K = CloudModel.SOOT_K * (1 - CloudModel.SOOT_W * f);
        DUST_G = (float) (0.6 / 1.6);
        // 5 µm drops barely absorb: ω = 0.9999 (water in visible spectrum), f = g²
        double fw = CloudModel.DROP_G * CloudModel.DROP_G, ww = 0.9999;
        DROP_W = (float) ((1 - fw) * ww / (1 - fw * ww));
        DROP_G = (float) (CloudModel.DROP_G / (1 + CloudModel.DROP_G));
        DROP_K = CloudModel.DROP_K * (1 - ww * fw);
    }

    /**
     * Matter source: explosion cloud (here), launch cloud, trail, fire smoke (added by other client parts).
     * Emits clumps in world coordinates each frame; false means exhausted, leaves.
     */
    public interface Source {
        boolean emit(double seconds, Sink out);

        /** Cheap support at absolute time. False leaves legacy/volume sources on their existing path. */
        default boolean bounds(double seconds, SmokeBounds out) { return false; }
        /** Absolute source age, used only to prioritize rapidly changing young clouds. */
        default double age(double seconds) { return Double.POSITIVE_INFINITY; }

        /** Incremental hidden history only, on the client thread under the shared preparation budget. */
        default void maintain(double seconds) {}

        /** Conventional source also uses the preparation budget when its short-lived support is not bounded. */
        default boolean budgeted() { return false; }

        /**
         * The source's matter lies in many small parts far apart (breach streaks and flash smoke over a nuclear city): each
         * part, the matter from one {@link Sink#part} call to the next, is its own capsule of the matter rows
         * ({@code MatterRows}). Ten capsules in emission order over hundreds of such clumps smeared them into 300–660 m blobs
         * over clear air.
         */
        default boolean scattered() { return false; }

        /** Share of its hero parts the source's hero volume draws now (0..1, slot fade): their matter rows take the rest. */
        default double heroShare() {
            return 0;
        }

        /** Source seed: its strips' ribbon noise. */
        default long seed() {
            return 0;
        }

        /**
         * Visible share of clump centered at world height y with radius r above terrain occluding distant source
         * (within render distance world depth clips clump): 1 means open.
         */
        default double visible(double y, double r) {
            return 1;
        }

        /**
         * World height its matter cannot lie below: a burst on water's surface (nothing it throws stays in air under the water),
         * else none. The matter rows' bounds end there ({@code MatterRows}), so the volume ray
         * draws none of a Gaussian's tail under the surface and the composite, which splits a volume at a see-through surface by
         * its bounds' length in front, lays no share of it behind the water (0.69-1 of a Grad's rows there, {@code WaterFloorTest}).
         */
        default double floor() {
            return Double.NEGATIVE_INFINITY;
        }

        /** Source exhausted even without frames ({@link #tick} removes it even with no frames). */
        default boolean ended() {
            return false;
        }
    }

    /** Where source deposits clumps. */
    public interface Sink {
        /**
         * Identity of the following matter: the next clump, segment or tube piece is number {@code id} of its source, later
         * ones count on from it. The preparation's replay moves each entry at the rate of the entry of the same identity in the
         * sample before ({@code SmokePreparation}), so it must name the same matter every frame: a group whose member count
         * changes (dust sectors the front has not yet reached, curtain jets that have landed) would otherwise renumber
         * everything after it, and that matter would move at another entry's rate. Without a call, clumps are numbered by
         * emission order.
         */
        default void slot(int id) {}

        /**
         * The following matter is a new part of a {@link Source#scattered} source: the matter rows draw each part as one capsule
         * of its own ({@code MatterRows}). A part's matter is emitted together; other sources' parts are ignored.
         */
        default void part() {}

        /**
         * The following matter is a part the source's hero volume draws ({@code HeroVolumes}: cap, stem, crushed skirt): the
         * sink shows it at the opacity share the hero leaves ({@link Source#heroShare}).
         */
        default void hero(boolean part) {}


        /**
         * Gaussian clump spread over segment center − (ax, ay, az) to center + (ax, ay, az):
         * world center (x, y, z), half-segment, m; horizontal and vertical σ, m; whole-segment soot, dust and drop masses, kg;
         * dust albedo ω' by channel (after delta-Eddington, {@link #dustAlbedo}); gas temperature, K; rise, m/s.
         */
        void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                     double water, float dustR, float dustG, float dustB, double kelvin, double rise);

        /**
         * {@link #segment} whose σ (both σh and σv) grows linearly along the row by {@code taper} (σ at +a over σ at −a), keeping
         * {@code sh}, {@code sv} as the row's mean: a stem narrow at its foot and as wide as the cap under it. Sinks that cannot
         * vary σ along a row take the mean.
         */
        default void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double taper, double soot,
                             double dust, double water, float dustR, float dustG, float dustB, double kelvin, double rise) {
            segment(x, y, z, ax, ay, az, sh, sv, soot, dust, water, dustR, dustG, dustB, kelvin, rise);
        }

        /**
         * Smoke strip piece between ends a and b (world cross-section centres of a trail of smoke: burning debris, a spent booster): each
         * end has horizontal and vertical σ, m, soot and dust per piece-axis metre (not
         * downwind path), kg/m; dust albedo ω' by channel; a matter-free piece is empty (retains its number at the sink); gas
         * temperature, K; rise, m/s; each end's place along the trail's matter, m, and its age, s (the strip's noise moves with
         * them). The effects layer draws it as a projectile's trail is drawn, a ribbon ({@code SmokeRibbons.strip}); a sink without
         * strips takes a segment with averaged ends.
         */
        default void strip(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                           double shb, double svb, double sootB, double dustB, float albedoR, float albedoG, float albedoB, double kelvin, double rise,
                           double alongA, double alongB, double ageA, double ageB) {
            double hx = 0.5 * (bx - ax), hy = 0.5 * (by - ay), hz = 0.5 * (bz - az), len = 2 * Math.sqrt(hx * hx + hy * hy + hz * hz);
            if (sootA + sootB + dustA + dustB <= 0) return;
            segment(ax + hx, ay + hy, az + hz, hx, hy, hz, 0.5 * (sha + shb), 0.5 * (sva + svb), 0.5 * (sootA + sootB) * len,
                    0.5 * (dustA + dustB) * len, 0, albedoR, albedoG, albedoB, kelvin, rise);
        }

        /** Gaussian clump at point (zero-length segment). */
        default void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water,
                          float dustR, float dustG, float dustB, double kelvin, double rise) {
            segment(x, y, z, 0, 0, 0, sh, sv, soot, dust, water, dustR, dustG, dustB, kelvin, rise);
        }
    }

    private static final List<Source> SOURCES = new ArrayList<>();
    private static SmokePreparation PREPARATION = new SmokePreparation();

    /** Dev diagnostics: every source's preparation state now ({@link SmokePreparation#describe}). */
    public static String describeSources() {
        return SOURCES.size() + " sources" + PREPARATION.describe(seconds(0));
    }
    /**
     * Grid clock: unpaused client ticks plus the jumps nobody in this dimension saw ({@link #jump}): the smoke's motion age M
     * ({@code util/StrikeClock}).
     */
    private static long ticks;

    private SmokeGrid() {}

    /** New matter source (explosion cloud, launch cloud, trail…). */
    public static void add(Source s) {
        SOURCES.add(s);
    }

    /** The grid still holds {@code s} (a world change or replay seek clears it). */
    public static boolean holds(Source s) {
        for (Source x : SOURCES) if (x == s) return true;
        return false;
    }

    /** Grid clock, s: unpaused client ticks and tick fraction. */
    public static double seconds(float partial) {
        return TickTime.at(ticks, partial) / 20.0;
    }

    /**
     * A jump nobody in this dimension saw ({@code CountedJump}): the grid clock moves by {@code by} real ticks, so every source's
     * smoke is that much older; sources whose life it passes leave on the next {@link #tick}.
     */
    public static void jump(long by) {
        ticks += Math.max(0, by);
    }

    /** Client tick (unpaused); exhausted sources leave even without frames (effects layer might not draw at all). */
    public static void tick() {
        ticks++;
        SOURCES.removeIf(Source::ended);
        ua.zentix.incoming.client.fx.probe.SmokeProbe.tick();
    }

    /** World change, replay seek: no sources. */
    public static void reset() {
        SOURCES.clear();
        Puffs.forgetTrails();
        PREPARATION.reset();
        ua.zentix.incoming.client.fx.probe.SmokeProbe.reset();
        ua.zentix.incoming.client.fx.grid.GridProbe.reset();
    }

    public static int sources() {
        return SOURCES.size();
    }

    /** Dust forward-scattering share f = g² (asymmetry 0.6), removed from extinction by delta-Eddington. */
    static final double DUST_F = 0.36;

    /**
     * Dust mass extinction σ' after delta-Eddington, m²/kg: {@code DustModel.K_MIX}·(1 − ωf), ω is single-scattering
     * albedo inverted from ω' ({@link #dustAlbedo}) of mean channel (one clump extinction for all
     * channels).
     */
    public static double dustK(float wr, float wg, float wb) {
        double wp = (wr + wg + wb) / 3.0, w = wp / (1 - DUST_F + DUST_F * wp);
        return ua.zentix.incoming.nuclear.model.DustModel.K_MIX * (1 - w * DUST_F);
    }

    /**
     * Dust albedo ω' from soil color (r, g, b on screen): inversion of thick-layer two-stream reflectance R∞ = (1 − s)/(1 + s),
     * s² = (1 − ω')/(1 − ω'g') (hemispheric-mean closure).
     */
    public static float dustAlbedo(float display) {
        double r = Math.pow(Math.max(display, 0), 2.2);
        double u = (1 - r) / (1 + r), v = u * u;
        return (float) ((1 - v) / (1 - DUST_G * v));
    }

    /** Every source to the frame: each receives source and returns whether alive (false means exhausted, leaves). */
    public static void quads(java.util.function.Predicate<Source> each) {
        SOURCES.removeIf(s -> !each.test(s));
    }

    public static void quads(double seconds, double x, double y, double z, java.util.function.Predicate<SmokeBounds> visible,
                             SmokePreparation.Draw draw) {
        PREPARATION.draw(SOURCES, seconds, x, y, z, visible, draw);
    }

    /** Abramowitz and Stegun 7.1.26 erf (error ≤ 1.5·10⁻⁷). */
    public static double erf(double x) {
        double ax = Math.abs(x), t = 1 / (1 + 0.3275911 * ax);
        double y = 1 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * Math.exp(-ax * ax);
        return Math.signum(x) * y;
    }

    /** Saved only for secondary views; swapping leaves the primary draw path and operation order unchanged. */
    public static final class ViewState {
        private SmokePreparation PREPARATION = new SmokePreparation();

        public void swap() {
            SmokePreparation oldPREPARATION = SmokeGrid.PREPARATION;
            SmokeGrid.PREPARATION = PREPARATION;
            PREPARATION = oldPREPARATION;
        }
    }
}
