package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.base.api.BlackBody;
/**
 * A fire's heat and light over its source, without Minecraft: flame height, hot gas over it, luminous soot. Its smoke is the matter
 * engine's ({@code client.matter.source.Fires}). Metres, seconds, watts.
 * <ul>
 * <li><b>Source.</b> Fire block is a burning ~1 m² face: (est.) {@value #BLOCK_WATTS} W (wood peak heat release
 * 100–250 kW/m², Babrauskas, SFPE Handbook, 5th ed., ch. 26, midpoint). Convection carries {@value #CONVECTIVE}
 * (radiation 0.3 is a model estimate (est.), not a fixed wood property). Soot yield 0.015 kg/kg and chemical heat
 * 12.4 MJ/kg: Tewarson and Haskell, “Fire hardening of composite systems”, NISTIR 5499 (1994), p. 118,
 * table 1, red-oak row. Applying that sample to all burning blocks is an estimate (est.).</li>
 * <li><b>Temperature</b> near source: Heskestad axis excess, ΔT = 9.1·(T/(g·c_p²·ρ²))^⅓·Q_c^⅔·z^(−5/3).
 * Peacock et al., CFAST Technical Reference Guide, NIST TN 1889v1 (October 2015), §3.4, eq. 3.20,
 * doi:10.6028/NIST.TN.1889v1, uses z−z₀. Here z₀ = 0, the 0.1 m height floor and the flame cap
 * ({@link #FLAME_K}, 75 kW/m²) are near-source approximations (est.); the plume law applies above the flame.
 * Visible flame light comes from luminous soot ({@link #flameLight}).</li>
 * </ul>
 */
public final class FirePlume {
    /** Heat release per fire block, W (est.). */
    public static final double BLOCK_WATTS = 175e3;
    /** Heat fraction carried by convection. */
    public static final double CONVECTIVE = 0.7;
    /** Soot per joule of heat: 0.015 kg/kg / 12.4 MJ/kg. */
    public static final double SOOT_PER_JOULE = 0.015 / 12.4e6;
    /** Flame is black body with σT⁴ = 75 kW/m² (radiative flux, gas heating above source), K. */
    public static final double FLAME_K = Math.pow(75e3 / 5.670374e-8, 0.25);
    /**
     * Luminous hydrocarbon flame: 140 kW/m² (Mudan, Croce, SFPE Handbook, "Fire hazard calculations for large open
     * hydrocarbon fires": E = 140·e^(−0.12D) + 20·(1 − e^(−0.12D)) kW/m²; 20 is smoke over flame, producing average
     * {@link #FLAME_K}), σT⁴ at ~1250 K, K.
     */
    public static final double LUMINOUS_K = Math.pow(140e3 / 5.670374e-8, 0.25);
    /**
     * Luminous flame temperature fluctuation scale, K. Gritzo, Sivathanu and Gill, “Transient Measurements
     * of Radiative Properties, Soot Volume Fraction and Soot Temperature in a Large Pool Fire”,
     * Combust. Sci. Technol. 139 (1998), 113–136, doi:10.1080/00102209808952083, reports in its abstract
     * an approximately normal temperature distribution: mean 1400 K, standard deviation about 67 K,
     * measured in a 6 m × 6 m JP-8 pool fire. Here the Gaussian standard deviation remains 200 K
     * (est.; presentation: roughly three times that measurement), about {@link #LUMINOUS_K} (~1250 K).
     * Assessing this presentation choice requires a separate visual comparison; it is not a measured 200 K spread.
     * Visible brightness rises steeply with T (Wien ∝ e^(−c₂/λT)), so mean flame brightness is that of its hot regions.
     */
    public static final double FLUCTUATION_K = 200;
    /**
     * Visible flame light (linear r, g, b, luminance Y; noon white wall 1, as {@code BlackBody.light}): black-body mean
     * over {@link #FLUCTUATION_K} fluctuations about {@link #LUMINOUS_K}, like black body ~1450 K, ~0.1 white wall
     * (~3·10³ cd/m²; (est.) candle ~10⁴). Using only {@link #FLAME_K} made daytime flame black (3·10⁻⁴ wall),
     * and at night 300 m away a dark red point.
     */
    private static final double[] FLAME_LIGHT = visibleFlame();
    /** Visible flame luminance (noon white wall 1) and colour (sRGB, largest channel 255). */
    public static final double FLAME_LUMINANCE = FLAME_LIGHT[3];
    public static final int FLAME_COLOR = pack(FLAME_LIGHT);

    /** Visible flame light ({@link #FLAME_LIGHT}) into out: r, g, b, Y. */
    public static void flameLight(double[] out) {
        System.arraycopy(FLAME_LIGHT, 0, out, 0, 4);
    }

    private static double[] visibleFlame() {
        double[] sum = new double[4], l = new double[4];
        double weights = 0;
        for (int i = -40; i <= 40; i++) {
            double z = i / 10.0, w = Math.exp(-z * z / 2), t = LUMINOUS_K + FLUCTUATION_K * z;
            ua.zentix.base.api.BlackBody.light(t, l);
            for (int k = 0; k < 4; k++) sum[k] += w * l[k];
            weights += w;
        }
        for (int k = 0; k < 4; k++) sum[k] /= weights;
        return sum;
    }

    private static int pack(double[] rgb) {
        double max = Math.max(rgb[0], Math.max(rgb[1], rgb[2]));
        int out = 0;
        for (int i = 0; i < 3; i++) out = out << 8 | (int) Math.round(255 * ua.zentix.incoming.client.fx.plume.FlameModel.srgb(rgb[i] / max));
        return out;
    }

    /** Heat release, W; half the source's radius, m. */
    public final double watts, size;

    /** Fire over {@code blocks} burning blocks: source area ~ blocks m², radius √(N/π). */
    public FirePlume(double blocks) {
        this(blocks * BLOCK_WATTS, Math.sqrt(blocks / Math.PI));
    }

    /** Fire of {@code watts} over a source of {@code radius}, m: crater fuel, a substation's oil. */
    public FirePlume(double watts, double radius) {
        this.watts = watts;
        size = 0.5 * radius;
    }

    /** Heskestad axis temperature excess at height z above source, K (capped at flame). */
    public double excess(double z) {
        double c = 9.1 * Math.cbrt(CloudModel.T_AIR / (CloudModel.G * CloudModel.CP * CloudModel.CP * CloudModel.RHO * CloudModel.RHO));
        double dt = c * Math.pow(CONVECTIVE * watts, 2.0 / 3) * Math.pow(Math.max(z, 0.1), -5.0 / 3);
        return Math.min(dt, FLAME_K - CloudModel.T_AIR);
    }

    /**
     * Heskestad axis gas speed at height z above source, m/s: u = 3.4·(g/(c_p·ρ·T))^⅓·Q_c^⅓·z^(−⅓).
     * NIST TN 1889v1 (October 2015), §3.4, eq. 3.21 (citation above). Setting virtual origin z₀ = 0 and
     * using a 0.1 m height floor instead of its flame-region speed cap are approximations (est.), as for {@link #excess}.
     */
    public double axisSpeed(double z) {
        double c = 3.4 * Math.cbrt(CloudModel.G / (CloudModel.CP * CloudModel.RHO * CloudModel.T_AIR));
        return c * Math.cbrt(CONVECTIVE * watts) * Math.pow(Math.max(z, 0.1), -1.0 / 3);
    }

    /** Heskestad flame height, m: L = 0.235·Q^⅖ − 1.02·D (Q kW, D source diameter); at least half a metre. */
    public double flameHeight() {
        return Math.max(0.5, 0.235 * Math.pow(watts / 1e3, 0.4) - 1.02 * 4 * size);
    }
}
