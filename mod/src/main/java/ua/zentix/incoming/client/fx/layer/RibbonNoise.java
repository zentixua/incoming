package ua.zentix.incoming.client.fx.layer;

/**
 * Noisy smoke ribbon ({@code fx.fsh} {@code ribbonAlpha}, the same numbers; {@link FxQuads#ribbonNoise}): the trail-strip
 * technique of shipped games (a camera-facing strip whose texture is noise, widening and fading with age, breaking up as it
 * ages). The matter law decides where the strip lies, how wide it is and its opacity on the axis; this is only how that
 * opacity is spread over the strip. presentation: a smooth strip of one opacity across is a flat band with straight edges,
 * while real trails show eddies the size of their width that tear the old trail into clumps.
 * <p>
 * Across the strip the profile is the analytic halo ({@code glowAlpha}, as every ribbon): its edge wanders by
 * {@link #WOBBLE} of the strip's half-width along the trail. The opacity is multiplied by a clump factor g from value noise n
 * (two octaves, {@link #fbm}) over (across, along / L, age · {@link #BOIL}), with L the noise length: {@link #FINE} m on a thin
 * trail, {@link #COARSE} m once it is wide ({@link #scale}): two fixed fields cross-faded, so the pattern never slides. The
 * factor g = max(0, 1 − shift + contrast·z) / M, z = (n − ½)/{@link #SIGMA_N}, contrast {@link #CONTRAST} + {@link #CONTRAST_AGE}·s,
 * shift {@link #SHIFT}·s for the trail's sparseness s ({@link #sparse}); M is the mean of the numerator for a Gaussian z, so
 * the mean opacity over the strip is the law's (within 3 % at every s, {@code RibbonNoiseTest}) while an old trail is half
 * empty and its matter sits in clumps.
 */
public final class RibbonNoise {
    private RibbonNoise() {}

    /**
     * Strike-smoke review, technique "ribbon": projectile trails ({@code FarFlightView}) and the smoke and dust trails of
     * flying debris (fragment tails, burning debris, soil clods, spent boosters) are noisy strips at any width, never billows.
     * {@code -Dincoming.smoke.trails=ribbon|puffs} or {@code INCOMING_TRAILS}; this branch defaults to {@code ribbon}.
     */
    public static boolean trails = !"puffs".equals(System.getProperty("incoming.smoke.trails", System.getenv().getOrDefault("INCOMING_TRAILS", "ribbon")));

    static {
        if (trails) ua.zentix.incoming.Incoming.LOG.info("Strike smoke: trails and debris smoke as noisy ribbons");
    }

    /** Noise lengths along the trail, m (est.: eddies of a thin rocket trail a few metres, of an old wide one tens). */
    public static final double FINE = 4, COARSE = 16;
    /** Noise drift with the matter's age, cells per second (est.: an eddy turns over in a few seconds). */
    public static final double BOIL = 0.2;
    /** Noise cells across the whole strip half-width (the visible tube is about the inner half of it). */
    public static final double ACROSS = 1.2;
    /** Edge wander, share of the strip's half-width (u units), at full noise swing. */
    public static final double WOBBLE = 0.12;
    /** Clump contrast of a young trail and its growth with sparseness, and the threshold shift of an old one. */
    public static final double CONTRAST = 0.35, CONTRAST_AGE = 1.25, SHIFT = 1.0;
    /** Standard deviation of {@link #fbm} (measured over 60 000 points). */
    public static final double SIGMA_N = 0.1366;

    /**
     * How far the trail has broken up, 0…1, at a share {@code f} of its visible life: whole while young, half-empty clumps from
     * {@code to} (presentation, est.: footage of rocket salvo trails stays a continuous line for the first seconds and is torn
     * into clumps near its end).
     */
    public static double sparse(double f, double from, double to) {
        double t = Math.clamp((f - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Share of the coarse noise length for a strip {@code width} m wide (fine below {@link #FINE}, coarse from {@link #COARSE}). */
    public static double scale(double width) {
        return Math.clamp(Math.log(Math.max(width, 1e-6) / FINE) / Math.log(COARSE / FINE), 0, 1);
    }

    /**
     * Strip opacity share at a place ({@code fx.fsh} {@code ribbonAlpha}): u across −1…1, {@code along} m, coarse-scale share,
     * sparseness, matter age, s, seed 0…255; before the shader's cap at full opacity.
     */
    public static double alpha(double u, double along, double coarse, double sparse, double seconds, int seed) {
        double t = seconds * BOIL + seed * 7.1, c = u * ACROSS, a1 = along / FINE, a2 = along / COARSE;
        // as the shader: a field whose share is under a thousandth is not evaluated
        double n = coarse < 0.001 ? fbm(c, a1, t) : coarse > 0.999 ? fbm(c, a2, t + 31) : lerp(fbm(c, a1, t), fbm(c, a2, t + 31), coarse);
        double w = coarse < 0.001 ? value(a1 * 1.3, t, 50) : coarse > 0.999 ? value(a2 * 1.3, t, 81)
                : lerp(value(a1 * 1.3, t, 50), value(a2 * 1.3, t, 81), coarse);
        double r = Math.min(Math.abs(u + WOBBLE * 2 * (w - 0.5)), 1);
        return halo(r) * clump(n, sparse);
    }

    /** The halo profile across a ribbon ({@code fx.fsh} {@code glowAlpha}) at r of its half-width. */
    public static double halo(double r) {
        double e = Math.clamp((1 - r) / 0.25, 0, 1);
        return Math.exp(-(r / 0.42) * (r / 0.42)) * e * e * (3 - 2 * e) / 0.997147;
    }

    /** Clump factor g of the opacity at noise value n and sparseness s (mean 1 over the noise). */
    public static double clump(double n, double s) {
        double c = CONTRAST + CONTRAST_AGE * s, mu = 1 - SHIFT * s, z = (n - 0.5) / SIGMA_N;
        return Math.max(0, mu + c * z) / mean(mu, c);
    }

    /** E[max(0, μ + c·z)] for a standard normal z. */
    static double mean(double mu, double c) {
        double x = mu / c;
        return mu * phiCdf(x) + c * Math.exp(-0.5 * x * x) / Math.sqrt(2 * Math.PI);
    }

    /** Standard normal distribution function (Abramowitz–Stegun 7.1.26 erf, |error| below 1.5·10⁻⁷; the shader's). */
    static double phiCdf(double x) {
        double z = Math.abs(x) / Math.sqrt(2), t = 1 / (1 + 0.3275911 * z);
        double erf = 1 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * Math.exp(-z * z);
        return 0.5 * (1 + (x < 0 ? -erf : erf));
    }

    /** Two-octave value noise, mean ½ ({@code fx.fsh} {@code ribbonFbm}). */
    public static double fbm(double x, double y, double z) {
        return 0.65 * value(x, y, z) + 0.35 * value(2 * x + 17.3, 2 * y + 17.3, 2 * z + 17.3);
    }

    /** Value noise on the integer lattice with smoothstep interpolation, 0…1 ({@code fx.fsh} {@code ribbonValue}). */
    public static double value(double x, double y, double z) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y), k = (int) Math.floor(z);
        double fx = x - i, fy = y - j, fz = z - k;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        fz = fz * fz * (3 - 2 * fz);
        double x00 = lerp(hash(i, j, k), hash(i + 1, j, k), fx), x10 = lerp(hash(i, j + 1, k), hash(i + 1, j + 1, k), fx);
        double x01 = lerp(hash(i, j, k + 1), hash(i + 1, j, k + 1), fx), x11 = lerp(hash(i, j + 1, k + 1), hash(i + 1, j + 1, k + 1), fx);
        return lerp(lerp(x00, x10, fy), lerp(x01, x11, fy), fz);
    }

    /** Lattice hash, 0…1 (32-bit unsigned arithmetic, as GLSL {@code uint}). */
    static double hash(int i, int j, int k) {
        int h = i * 0x8da6b343 ^ j * 0xd8163841 ^ k * 0xcb1ab31f;
        h ^= h >>> 16;
        h *= 0x7feb352d;
        h ^= h >>> 15;
        h *= 0x846ca68b;
        h ^= h >>> 16;
        return (h & 0xFFFFFFFFL) / 4294967295.0;
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }
}
