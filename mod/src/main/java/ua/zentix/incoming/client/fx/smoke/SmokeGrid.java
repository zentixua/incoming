package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.incoming.client.TickTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Client cloud sources and their clock. A source ({@link Source}: explosion cloud, launch cloud, fire smoke, {@link #add})
 * emits Gaussian matter clumps by its law ({@link Sink}); the effects layer draws them as baked clumps
 * ({@code far/SmokePuffs}, {@link #quads}). Without Minecraft or OpenGL.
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
         * The source's matter lies in many small parts far apart (front dust patches around a blast, breach streaks and flash
         * smoke over a nuclear city): each part, the matter from one {@link Sink#slot} call to the next, is its own capsule of the
         * matter rows ({@code MatterRows}). Ten capsules in emission order over hundreds of such clumps smeared them into
         * 300–660 m blobs over clear air.
         */
        default boolean scattered() { return false; }

        /**
         * Source has spray: water thrown upward and falling back (water explosion); clumps with more drops than
         * soot and dust use spray frames ({@code FxAtlas.spray6}). Otherwise all use smoke frames: launch-cloud water
         * and condensation clouds are mist rising with gas, not falling.
         */
        default boolean sprayClubs() {
            return false;
        }

        /** At age seconds: after water-explosion jets fall, remaining mist needs clumps without falling streaks. */
        default boolean sprayClubs(double seconds) {
            return sprayClubs();
        }

        /**
         * Source draws glowing gas itself as fire body (explosion cloud as fireball); effects layer does not draw hot clumps
         * as smoke; smoke appears by same share as body fades ({@code CloudModel.glowShare}). Otherwise
         * clumps are smoke at any temperature (launch cloud, fire smoke).
         */
        default boolean drawsGlow() {
            return false;
        }

        /** Share of its hero parts the source's hero volume draws now (0..1, slot fade): their puffs take the rest of the opacity. */
        default double heroShare() {
            return 0;
        }

        /** Clump seed: effects-layer child quad positions and frames. */
        default long seed() {
            return 0;
        }

        /**
         * Growth factor since emission (current σ against initial σ): baked effects-layer clump frame
         * where simulation grew by same factor ({@code FxAtlas.puffFrame}).
         */
        default double puffGrowth(double seconds) {
            return 2;
        }

        /**
         * How settled its smoke is at this time, 0…1 ({@code SmokePuffs.settled}): 0 — a young buoyant cloud, drawn with
         * the baked billow's folds; 1 — passive drifting smoke, drawn soft. A source without a rising thermal stays 0.
         */
        default double settled(double seconds) {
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
         * The state {@link #visible} reads that the client tick changes (a terrain trace), saved at {@code out[at]} when the
         * source is drawn, so a frame planned off the client thread reads it as it was ({@link #visible(double, double, double[], int)}).
         */
        default void visibility(double[] out, int at) {}

        /** {@link #visible} from the state {@link #visibility} saved. */
        default double visible(double y, double r, double[] saved, int at) {
            return visible(y, r);
        }

        /** Source exhausted even without frames ({@link #tick} removes it even with no frames). */
        default boolean ended() {
            return false;
        }
    }

    /**
     * Effects-layer clump appearance (baked simulation frames, {@code FxAtlas}): shape is presentation, matter and
     * size follow model. {@link #SMOKE}: explosion, fire, launch cloud (cloud-cap frames; source with spray renders drop
     * clumps as spray, {@link Source#sprayClubs}); {@link #EJECTA}: soil ejecta curtain ({@link Ejecta}: dust-impact
     * frames, JangaFX “Grenade Dust Impact”); {@link #CRUSH}: cohesive crushed dust (concrete, stone, masonry, slab:
     * building-collapse dust frames, “Building Implosion”); {@link #AIRBURST}: airburst cloud (airburst
     * frames, “Mid-Air Explosion”).
     */
    public enum Look { SMOKE, EJECTA, CRUSH, AIRBURST }

    /** Where source deposits clumps. */
    public interface Sink {
        /**
         * Following source clumps use {@code look} and {@code frame} (fractional; {@link Look#SMOKE} frame
         * follows source growth, {@link Source#puffGrowth}, ignoring {@code frame}). Before first
         * call, each source uses {@link Look#SMOKE}.
         */
        default void look(Look look, double frame) {}

        /**
         * Identity of the following matter: the next clump, segment or tube piece is number {@code id} of its source, later
         * ones count on from it. The identity holds a puff's own look (cluster offsets, sizes, frames, mirroring), so it
         * must name the same matter every frame: a group whose member count changes (dust sectors the front has not yet
         * reached, curtain jets that have landed) would otherwise renumber everything after it, and those puffs jump to
         * other places, sizes and frames in one frame. Without a call, clumps are numbered by emission order.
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
         * Smoke strip piece between ends a and b (world cross-section centres of a trail of smoke: burning debris, a spent booster,
         * a fire plume with the volume off): each end has horizontal and vertical σ, m, soot and dust per piece-axis metre (not
         * downwind path), kg/m; dust albedo ω' by channel; a matter-free piece is empty (retains its number at the sink); gas
         * temperature, K; rise, m/s; each end's place along the trail's matter, m, and its age, s (the strip's noise moves with
         * them). The effects layer draws it as a projectile's trail is drawn, a ribbon ({@code SmokePuffs.strip}); a sink without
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
    }

    /** World change, replay seek: no sources. */
    public static void reset() {
        SOURCES.clear();
        Puffs.forgetTrails();
        PREPARATION.reset();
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
     * s² = (1 − ω')/(1 − ω'g') (hemispheric-mean closure, as effects-layer clump color, {@code SmokePuffs.thick}).
     */
    public static float dustAlbedo(float display) {
        double r = Math.pow(Math.max(display, 0), 2.2);
        double u = (1 - r) / (1 + r), v = u * u;
        return (float) ((1 - v) / (1 - DUST_G * v));
    }

    /** Every source to the effects layer: each receives source and returns whether alive (false means exhausted, leaves). */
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
