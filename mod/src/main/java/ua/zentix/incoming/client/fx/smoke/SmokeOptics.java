package ua.zentix.incoming.client.fx.smoke;

/**
 * Optics of thin smoke and fog (ribbons): soot (albedo 0.25, asymmetry 0.5), dust (albedo from its colour, asymmetry 0.6), drops
 * (albedo ~1, asymmetry 0.85), after delta-Eddington. Without Minecraft or OpenGL.
 */
public final class SmokeOptics {
    private SmokeOptics() {}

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

    /** Abramowitz and Stegun 7.1.26 erf (error ≤ 1.5·10⁻⁷). */
    public static double erf(double x) {
        double ax = Math.abs(x), t = 1 / (1 + 0.3275911 * ax);
        double y = 1 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * Math.exp(-ax * ax);
        return Math.signum(x) * y;
    }
}
