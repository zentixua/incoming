package ua.zentix.incoming.client.fx.layer;

/**
 * A smoke ribbon's opacity across and along it ({@code fx.fsh} {@code ribbonAlpha}, the same numbers; {@link FxQuads#ribbon}):
 * every trail (projectile trails, burning debris, spent boosters, soil clods) is a camera-facing strip whose fragments draw the
 * trail's own Gaussian tube seen across, the technique of shipped games' trail renderers with the law's optics.
 * <p>
 * Optics: a view ray crossing a Gaussian tube of cross-section σ at y from its axis passes optical depth
 * τ(y) = τ₀·e^(−y²/2σ²) ({@code TrailModel}: τ₀ = E/(√(2π)σ)), so the strip draws opacity 1 − e^(−τ(y)·g): the law's depth across
 * the strip, its matter (∫τ dy = E) whole. The strip reaches {@link #edge}(τ₀)·σ to each side, where the depth is below
 * {@link #EDGE_TAU}, and its last quarter fades to the cut.
 * <p>
 * presentation: g is a clump factor of mean 1 from value noise n (two octaves, {@link #fbm}) over (across, along / L, age ·
 * {@link #BOIL}), L the noise length: {@link #FINE} m on a thin trail, {@link #COARSE} m once it is wide ({@link #scale}), two
 * fixed fields cross-faded, so the pattern never slides; the axis wanders by {@link #WOBBLE} σ. g = max(0, 1 − shift + c·z) / M,
 * z = (n − ½)/σ_n(p), c = {@link #CONTRAST} + {@link #CONTRAST_AGE}·s, shift {@link #SHIFT}·s for the trail's break-up s
 * ({@code TrailModel.torn}); M is the numerator's mean for a Gaussian z, and σ_n(p) is the noise's own spread at its place
 * ({@link #fbmSpread}: value noise is most varied on its lattice planes, so with one constant spread the clipping took up to a
 * fifth of a torn trail's matter where the strip lay along a plane). The noise moves matter, never adds it: the mean depth is
 * the law's at every s ({@code RibbonNoiseTest}); a torn trail's matter sits in clumps with clear air between, as eddies the size
 * of the trail tear real trails.
 */
public final class RibbonNoise {
    private RibbonNoise() {}

    /** Noise lengths along the trail, m (presentation, est.: eddies of a thin rocket trail a few metres, of an old wide one tens). */
    public static final double FINE = 4, COARSE = 16;
    /** Noise drift with the matter's age, cells per second (presentation, est.: an eddy turns over in a few seconds). */
    public static final double BOIL = 0.2;
    /** Noise cells per σ across the strip. */
    public static final double ACROSS = 0.4;
    /**
     * Shear of the across coordinate along the trail, noise cells per noise cell: value noise is most varied on its lattice planes,
     * and with the strip's axis on one the clumps' clipping took up to a fifth of a torn thin trail's matter; sheared, every place
     * across meets every lattice phase along the trail, so the matter stays whole on average along it.
     */
    public static final double SKEW = 0.37;
    /** Axis wander at full noise swing, σ. */
    public static final double WOBBLE = 0.4;
    /** Clump contrast of a whole trail and its growth with break-up, and the threshold shift of a torn one. */
    public static final double CONTRAST = 0.35, CONTRAST_AGE = 1.25, SHIFT = 1.0;
    /** Optical depth where the strip ends ({@link #edge}): below the 8-bit frame's step even in a clump. */
    public static final double EDGE_TAU = 0.004;
    /**
     * Strip half-width bounds, σ ({@link #edge}): at least 3σ, so the last quarter's fade (from 2.25σ) loses under 2 % of a thin
     * trail's matter (from 2σ it lost 12 %).
     */
    public static final double EDGE_MIN = 3, EDGE_MAX = 5;
    /** Centre depth code range ({@link #code}): log steps from {@link #TAU_MIN} to {@link #TAU_MAX} in a byte. */
    public static final double TAU_MIN = 0.002, TAU_MAX = 200;
    private static final double STEP = Math.log(TAU_MAX / TAU_MIN) / 254;

    /** Byte code of centre depth τ₀ (0 — none; 1…255 — log steps, 2.3 % apart): the vertex's {@code Emit} in ribbon mode. */
    public static int code(double tau) {
        if (!(tau >= TAU_MIN * Math.exp(-0.5 * STEP))) return 0;
        return Math.clamp(Math.round(Math.log(tau / TAU_MIN) / STEP) + 1, 1, 255);
    }

    /** Centre depth of byte code c ({@link #code}; {@code fx.vsh} {@code ribbonTau}). */
    public static double tau(int c) {
        return c <= 0 ? 0 : TAU_MIN * Math.exp((c - 1) * STEP);
    }

    /** Strip half-width in σ for centre depth τ₀ (where τ falls to {@link #EDGE_TAU}; {@code fx.vsh} the same). */
    public static double edge(double tau) {
        return Math.clamp(Math.sqrt(2 * Math.log(Math.max(tau, EDGE_TAU) / EDGE_TAU)), EDGE_MIN, EDGE_MAX);
    }

    /** Share of the coarse noise length for a trail {@code width} m wide (fine below {@link #FINE}, coarse from {@link #COARSE}). */
    public static double scale(double width) {
        return Math.clamp(Math.log(Math.max(width, 1e-6) / FINE) / Math.log(COARSE / FINE), 0, 1);
    }

    /**
     * Strip opacity at a place ({@code fx.fsh} {@code ribbonAlpha}): u across −1…1 of the strip's half-width, k its half-width in
     * σ ({@link #edge}), centre depth tau, {@code along} m, coarse-scale share, break-up 0…1, matter age, s, seed 0…255.
     */
    public static double alpha(double u, double k, double tau, double along, double coarse, double sparse, double seconds, int seed) {
        return 1 - Math.exp(-depth(u, k, tau, along, coarse, sparse, seconds, seed));
    }

    /** Optical depth of the strip's view ray at a place ({@link #alpha}), sharp (a pixel finer than every noise cell). */
    public static double depth(double u, double k, double tau, double along, double coarse, double sparse, double seconds, int seed) {
        return depth(u, k, tau, along, coarse, sparse, seconds, seed, 0, 0);
    }

    /**
     * {@link #depth} seen through a pixel spanning {@code pxAlong} m along the matter and {@code pxAcross} σ across ({@code fx.fsh}
     * takes them from {@code fwidth}): an octave whose cells are finer than two pixels fades to its mean ({@link #octave}), the
     * clumps to 1 where the first octave does; the mean depth stays the law's.
     */
    public static double depth(double u, double k, double tau, double along, double coarse, double sparse, double seconds, int seed, double pxAlong,
                               double pxAcross) {
        double y = u * k, t = seconds * BOIL + seed * 7.1;
        // as the shader: a field whose share is under a thousandth is not evaluated
        int first = coarse > 0.999 ? 1 : 0, last = coarse < 0.001 ? 1 : 2;
        double n = 0, var = 0, w = 0, detail = 0;
        for (int f = first; f < last; f++) {
            double share = f == 0 ? 1 - coarse : coarse, span = f == 0 ? FINE : COARSE, a = along / span, z = t + 31 * f;
            double cells = Math.max(pxAlong / span * (1 + SKEW), pxAcross * ACROSS), fine = octave(2 * cells);
            double c = y * ACROSS + a * SKEW;
            n += share * (0.65 * (value(c, a, z) - 0.5) + 0.35 * fine * (value(2 * c + 17.3, 2 * a + 17.3, 2 * z + 17.3) - 0.5));
            var += share * share * (0.65 * 0.65 * valueVariance(c, a, z) + 0.35 * 0.35 * fine * fine * valueVariance(2 * c + 17.3, 2 * a + 17.3, 2 * z + 17.3));
            w += share * value(a * 1.3, t, 50 + 31 * f);
            detail += share * octave(cells);
        }
        double kept = first == 1 ? coarse : last == 1 ? 1 - coarse : 1;
        n /= kept;
        w /= kept;
        detail /= kept;
        var /= kept * kept;
        double g = 1 + detail * (clump(n / Math.sqrt(var), sparse) - 1);
        return tau * profile(y + WOBBLE * 2 * (w - 0.5), Math.abs(u)) * g;
    }

    /** Weight of a noise octave whose cells span {@code cells} per pixel: 1 to a quarter, 0 from half ({@code fx.fsh} {@code ribbonOctave}). */
    public static double octave(double cells) {
        double x = Math.clamp((cells - 0.25) / 0.25, 0, 1);
        return 1 - x * x * (3 - 2 * x);
    }

    /** Depth share across: the Gaussian at y σ from the axis, its last quarter of the strip (|u| from 0.75) fading to the cut. */
    public static double profile(double y, double u) {
        double e = Math.clamp((1 - u) / 0.25, 0, 1);
        return Math.exp(-0.5 * y * y) * e * e * (3 - 2 * e);
    }

    /** Clump factor g of the depth at standardized noise z ((n − ½)/σ_n) and break-up s (mean 1 over the noise). */
    public static double clump(double z, double s) {
        double c = CONTRAST + CONTRAST_AGE * s, mu = 1 - SHIFT * s;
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

    /**
     * Variance of {@link #fbm} at its place: lattice values uniform on 0…1 (1/12), each octave weighted by its smoothstep
     * interpolation, ((1 − s)² + s²) per axis ({@code fx.fsh} {@code ribbonFbmVar}).
     */
    public static double fbmVariance(double x, double y, double z) {
        return 0.65 * 0.65 * valueVariance(x, y, z) + 0.35 * 0.35 * valueVariance(2 * x + 17.3, 2 * y + 17.3, 2 * z + 17.3);
    }

    /** Standard deviation of {@link #fbm} at its place ({@link #fbmVariance}). */
    public static double fbmSpread(double x, double y, double z) {
        return Math.sqrt(fbmVariance(x, y, z));
    }

    static double valueVariance(double x, double y, double z) {
        return weight(x) * weight(y) * weight(z) / 12;
    }

    private static double weight(double v) {
        double f = v - Math.floor(v);
        f = f * f * (3 - 2 * f);
        return (1 - f) * (1 - f) + f * f;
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
