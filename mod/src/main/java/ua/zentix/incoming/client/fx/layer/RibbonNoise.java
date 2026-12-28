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
 * presentation: g is a clump factor of mean 1 from value noise n (two octaves, {@link #fbm}) over (across / L, along / L, age ·
 * {@link #BOIL}), L the noise length stepping ×{@link #STEP} from {@link #LENGTH} m with the trail's width ({@link #scale}): the
 * two fixed fields about its width cross-faded, so the pattern never slides along and its lumps are as long as they are wide,
 * about the trail's own width (eddies of the trail's size tear it; one length along with cells fixed per σ across drew a wide
 * trail as streaks); the axis wanders by {@link #WOBBLE} σ. g = max(0, 1 − shift + c·z) / M,
 * z = (n − ½)/σ_n(p), c = {@link #CONTRAST} + {@link #CONTRAST_AGE}·s, shift {@link #SHIFT}·s for the trail's break-up s
 * ({@code TrailModel.torn}); M is the numerator's mean for a Gaussian z, and σ_n(p) is the noise's own spread at its place
 * ({@link #fbmSpread}: value noise is most varied on its lattice planes, so with one constant spread the clipping took up to a
 * fifth of a torn trail's matter where the strip lay along a plane). The noise moves matter, never adds it: the mean depth is
 * the law's at every s ({@code RibbonNoiseTest}); a torn trail's matter sits in clumps with clear air between, as eddies the size
 * of the trail tear real trails.
 */
public final class RibbonNoise {
    private RibbonNoise() {}

    /**
     * Noise lengths: {@link #LENGTH} m, then ×{@link #STEP} each of {@link #LEVELS} (4, 16, 64, 256 m), chosen by the trail's width
     * (presentation, est.: eddies of a trail's own size, from a thin rocket trail's metres to an old contrail's hundreds).
     */
    public static final double LENGTH = 4, STEP = 4;
    public static final int LEVELS = 4;
    /** Noise drift with the matter's age, cells per second (presentation, est.: an eddy turns over in a few seconds). */
    public static final double BOIL = 0.2;
    /** Noise cells per σ across when the noise length is the trail's width (2√(2 ln 2) σ): lumps as long as wide. */
    public static final double ACROSS = 1 / (2 * Math.sqrt(2 * Math.log(2)));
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
    private static final double CODE_STEP = Math.log(TAU_MAX / TAU_MIN) / 254;

    /** Least depth with a code ({@link #code}). */
    private static final double CODE_FLOOR = TAU_MIN * Math.exp(-0.5 * CODE_STEP);

    /** Byte code of centre depth τ₀ (0 — none; 1…255 — log steps, 2.3 % apart): the vertex's {@code Emit} in ribbon mode. */
    public static int code(double tau) {
        if (!(tau >= CODE_FLOOR)) return 0;
        return Math.clamp(Math.round(Math.log(tau / TAU_MIN) / CODE_STEP) + 1, 1, 255);
    }

    /** Centre depth of byte code c ({@link #code}; {@code fx.vsh} {@code ribbonTau}). */
    public static double tau(int c) {
        return c <= 0 ? 0 : c < CODES ? TAUS[c] : TAU_MIN * Math.exp((c - 1) * CODE_STEP);
    }

    /** Strip half-width in σ for centre depth τ₀ (where τ falls to {@link #EDGE_TAU}; {@code fx.vsh} the same). */
    public static double edge(double tau) {
        return Math.clamp(Math.sqrt(2 * Math.log(Math.max(tau, EDGE_TAU) / EDGE_TAU)), EDGE_MIN, EDGE_MAX);
    }

    /** {@link #edge} of code c's depth, {@code edge(tau(c))} (a strip's drawn half-width, σ, read for every ribbon end a frame). */
    public static double edgeOf(int c) {
        return c >= 0 && c < CODES ? EDGES[c] : edge(tau(c));
    }

    /** Depths and half-widths by code ({@link #tau}, {@link #edgeOf}): the same numbers, without their logarithm and exponents. */
    private static final int CODES = 256;
    private static final double[] TAUS = new double[CODES], EDGES = new double[CODES];

    static {
        for (int c = 1; c < CODES; c++) TAUS[c] = TAU_MIN * Math.exp((c - 1) * CODE_STEP);
        for (int c = 0; c < CODES; c++) EDGES[c] = edge(tau(c));
    }

    /**
     * Pieces of a tube's drawn end (a trail's ends, both sides of a bend too sharp to share a joint, a puff run's ends): its depth
     * falls along it as across it, the law's Gaussian e^(−x²/2σ²), out to the strip's half-width {@link #edge}·σ, laid as this many
     * pieces in line with depth linear between their nodes. Linear from τ₀ to nothing over 2σ, a trail of τ₀ 5 reaches opacity
     * 0.63 a fifth of the way in: a hard edge across it.
     */
    public static final int END_PIECES = 4;

    /**
     * Depths the end's inner nodes take ({@link #endAt}): where the eye sees the end fade (opacity 0.95, 0.55, 0.16). Nodes evenly
     * spaced in x put an ICBM column's whole fade (τ₀ 200: 116, 2.35, then nothing) into one node: opaque right above it, a thin
     * bulb below, a straight edge across the column; its opacity strayed from the Gaussian's by up to 0.35. These depths hold it
     * within 0.07 for every τ₀ ({@code TubeEndTest.endFadesAsTheGaussianAtEveryDepth}); the matter of an opaque end's core, which
     * no eye sees, is what they leave inexact ({@link #endMatter}).
     */
    private static final double[] END_DEPTHS = {3, 0.8, 0.18};

    /** Shortest end piece, share of an even split of the rest of the end. */
    static final double END_GAP = 0.5;

    /**
     * Node k's distance (0 … {@link #END_PIECES}) from the end's inner node, σ, for centre depth τ₀ {@code tau}: where the Gaussian
     * falls to its {@link #END_DEPTHS}, each piece at least {@link #END_GAP} of an even split of the rest of the way to the edge.
     * A switch to the even split where the depth's place fell short of the node before drew pieces a thousandth of σ long and
     * moved a node by 0.8σ between neighbouring τ₀ codes (a fading trail's end popped).
     */
    public static double endAt(int k, double tau) {
        double e = edge(tau), x = 0;
        if (k >= END_PIECES) return e;
        for (int i = 1; i <= k; i++) x = node(i, tau, e, x);
        return x;
    }

    /** {@link #endAt} of inner node k, the edge at e and the node before it at prev. */
    private static double node(int k, double tau, double e, double prev) {
        double target = END_DEPTHS[k - 1], gap = END_GAP * (e - prev) / (END_PIECES - k + 1);
        double x = tau > target ? Math.sqrt(2 * Math.log(tau / target)) : 0;
        return Math.clamp(x, prev + gap, e - (END_PIECES - k) * gap);
    }

    /** Node k's share of the inner node's depth: the Gaussian at {@link #endAt}, the last node nothing. */
    public static double endShare(int k, double tau) {
        if (k >= END_PIECES) return 0;
        double x = endAt(k, tau);
        return Math.exp(-0.5 * x * x);
    }

    /**
     * Matter an end holds as drawn (depth linear between its nodes), in σ lengths of the inner node's matter per metre: about
     * √(π/2), the Gaussian's, up to a fifth more for a deep tube's core (τ₀ 200: 1.48).
     */
    public static double endMatter(double tau) {
        double e = edge(tau), sum = 0, x = 0, share = 1;
        for (int k = 1; k <= END_PIECES; k++) {
            double next = k < END_PIECES ? node(k, tau, e, x) : e, left = k < END_PIECES ? Math.exp(-0.5 * next * next) : 0;
            sum += 0.5 * (share + left) * (next - x);
            x = next;
            share = left;
        }
        return sum;
    }

    /** Every node of an end at once ({@link #endAt}, {@link #endShare}), {@link #END_PIECES} + 1 of each. */
    public static void end(double tau, double[] at, double[] share) {
        double e = edge(tau);
        at[0] = 0;
        share[0] = 1;
        for (int k = 1; k < END_PIECES; k++) {
            at[k] = node(k, tau, e, at[k - 1]);
            share[k] = Math.exp(-0.5 * at[k] * at[k]);
        }
        at[END_PIECES] = e;
        share[END_PIECES] = 0;
    }

    /** Noise level of a trail {@code width} m wide, as a share of the top level, 0…1 (log of width/{@link #LENGTH} in {@link #STEP}s). */
    public static double scale(double width) {
        return Math.clamp(Math.log(Math.max(width, 1e-6) / LENGTH) / Math.log(STEP), 0, LEVELS - 1) / (LEVELS - 1);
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
    public static double depth(double u, double k, double tau, double along, double scale, double sparse, double seconds, int seed, double pxAlong,
                               double pxAcross) {
        double[] gw = new double[2];
        field(u * k, along, scale, sparse, seconds, seed, pxAlong, pxAcross, gw);
        return tau * profile(u * k + WOBBLE * 2 * (gw[1] - 0.5), Math.abs(u)) * gw[0];
    }

    /** The clump factor at y σ across and {@code along} m along a strip of noise level {@code scale}, sharp ({@link #depth}). */
    public static double lumps(double y, double along, double scale, double sparse, double seconds, int seed) {
        double[] gw = new double[2];
        field(y, along, scale, sparse, seconds, seed, 0, 0, gw);
        return gw[0];
    }

    /**
     * The clump factor half a noise cell toward the direct light from a place and its rise over the place's own ({@code fx.fsh}
     * {@code ribbonSunLump}, x and y): the light's direction in the strip's plane, unit sun, {@code sunAcross} along its across
     * vector and {@code sunAlong} along the trail; only the first octave (the lumps' own size), fading as {@link #depth}'s clumps
     * do. The matter the light crosses on its way to a place lies there: behind a lump the light comes through more of it, on a
     * lump's sunward flank through less ({@link #sunShare}'s {@code lump}, {@code rise}). Without it a thick trail draws a smooth
     * soft tube where real ones are billowed.
     */
    public static double[] sunLump(double y, double along, double scale, double sparse, double seconds, int seed, double sunAcross, double sunAlong,
                                   double pxAlong, double pxAcross) {
        double t = seconds * BOIL + seed * 7.1, level = scale * (LEVELS - 1);
        int base = Math.min((int) Math.floor(level), LEVELS - 2);
        double coarse = level - base, r = slant(pxAlong, pxAcross, level);
        int first = coarse > 0.999 ? 1 : 0, last = coarse < 0.001 ? 1 : 2;
        double n = 0, var = 0, here = 0, varHere = 0, detail = 0, near = 0, cum = 0, cumHere = 0;
        for (int f = first; f < last; f++) {
            int kk = base + f;
            double share = f == 0 ? 1 - coarse : coarse, span = LENGTH * Math.pow(STEP, kk), a = along / span + 0.5 * sunAlong, z = t + 31 * kk;
            double across = ACROSS * Math.pow(STEP, level - kk);
            double cells = Math.max(pxAlong / span, pxAcross * across);
            double c = y * across + 0.5, a0 = along / span, sc = c + 0.5 * sunAcross;
            double tc = turnX(sc, a), ta = turnY(sc, a), hc = turnX(c, a0), ha = turnY(c, a0);
            n += share * 0.65 * (value(tc, ta, z) - 0.5);
            var += share * share * 0.65 * 0.65 * valueVariance(tc, ta, z);
            cum += Math.pow(share * 0.65, 4) * valueCumulant(tc, ta, z);
            here += share * 0.65 * (value(hc, ha, z) - 0.5);
            varHere += share * share * 0.65 * 0.65 * valueVariance(hc, ha, z);
            cumHere += Math.pow(share * 0.65, 4) * valueCumulant(hc, ha, z);
            detail += share * octave(cells) * through(across, r);
            near += share * whole(cells);
        }
        double kept = first == 1 ? coarse : last == 1 ? 1 - coarse : 1;
        n /= kept;
        here /= kept;
        detail /= kept;
        near /= kept;
        sparse *= 1 - near;
        var /= kept * kept;
        varHere /= kept * kept;
        double k4 = Math.pow(kept, 4), toward = 1 + detail * (clump(n / Math.sqrt(var), sparse, cum / k4 / (var * var), near) - 1),
                at = 1 + detail * (clump(here / Math.sqrt(varHere), sparse, cumHere / k4 / (varHere * varHere), near) - 1);
        return new double[]{toward, toward - at};
    }

    /** Clump factor and axis wander noise at a place ({@link #depth}) into out[0], out[1]. */
    private static void field(double y, double along, double scale, double sparse, double seconds, int seed, double pxAlong, double pxAcross,
                              double[] out) {
        double t = seconds * BOIL + seed * 7.1, level = scale * (LEVELS - 1);
        int base = Math.min((int) Math.floor(level), LEVELS - 2);
        double coarse = level - base, r = slant(pxAlong, pxAcross, level);
        // as the shader: a field whose share is under a thousandth is not evaluated
        int first = coarse > 0.999 ? 1 : 0, last = coarse < 0.001 ? 1 : 2;
        double n = 0, var = 0, w = 0, detail = 0, near = 0, cum = 0;
        for (int f = first; f < last; f++) {
            int kk = base + f;
            double share = f == 0 ? 1 - coarse : coarse, span = LENGTH * Math.pow(STEP, kk), a = along / span, z = t + 31 * kk;
            // across cells per σ: the trail's width over this field's length, so a lump is as wide as it is long
            double across = ACROSS * Math.pow(STEP, level - kk);
            double cells = Math.max(pxAlong / span, pxAcross * across), fine = octave(2 * cells);
            // the axis half a cell off the lattice's origin; the turned lattice crosses its planes along the strip
            double c0 = y * across + 0.5, c = turnX(c0, a), b = turnY(c0, a);
            n += share * (0.65 * (value(c, b, z) - 0.5) + 0.35 * fine * (value(2 * c + 17.3, 2 * b + 17.3, 2 * z + 17.3) - 0.5));
            var += share * share * (0.65 * 0.65 * valueVariance(c, b, z) + 0.35 * 0.35 * fine * fine * valueVariance(2 * c + 17.3, 2 * b + 17.3, 2 * z + 17.3));
            cum += Math.pow(share, 4) * (Math.pow(0.65, 4) * valueCumulant(c, b, z)
                    + Math.pow(0.35 * fine, 4) * valueCumulant(2 * c + 17.3, 2 * b + 17.3, 2 * z + 17.3));
            w += share * value(a * 1.3, t, 50 + 31 * kk);
            detail += share * octave(cells) * through(across, r);
            near += share * whole(cells);
        }
        double kept = first == 1 ? coarse : last == 1 ? 1 - coarse : 1;
        n /= kept;
        w /= kept;
        detail /= kept;
        near /= kept;
        sparse *= 1 - near;
        var /= kept * kept;
        out[0] = 1 + detail * (clump(n / Math.sqrt(var), sparse, cum / Math.pow(kept, 4) / (var * var), near) - 1);
        out[1] = w;
    }

    /**
     * The tube's matter per its centre depth over half a clump cell (½/{@link #ACROSS} σ) at the matter shown, per unit of the
     * Gaussian's density e^(−z²/2): ½/(ACROSS·√(2π)) = √(ln 2/π). A lump's rise toward the light ({@link #sunShare}) adds that much
     * matter times its rise: the depth a lump half a cell sunward holds beside the matter shown, about one optical depth at any
     * thickness (the matter shown lies near half the view ray's opacity). A share of the centre depth instead grew without bound:
     * on a launch column (τ₀ 15–40) a lump's ±0.3 rise swung the light between full sun and a fifth of it, a stack of bright and
     * dark rings with a white oval at the foot (lit share spread 0.26 against 0.09).
     */
    public static final double RELIEF = Math.sqrt(Math.log(2) / Math.PI);
    /** Delta-Eddington share of the depth the sun's beam meets in the trail's smoke ({@link #sunShare}; white smoke, est.). */
    public static final double SUN_DEPTH = 0.5;
    /** Asymmetry after delta-Eddington of the trail's smoke, g/(1 + g) at g 0.7 ({@code Smoke.ASYMMETRY}; {@link #sunShare}). */
    public static final double SUN_G = 0.7 / 1.7;
    /**
     * Length of the beam's path toward the sun through the tube, σ ({@link #sunShare}; not physical: the endless tube's depth grows
     * as 1/f where the sun lines up with the trail, f its sine to the axis). Where the sun crosses the trail more than 30° off its
     * axis the depth is the endless tube's within 7 % (1 % past 45°); where it runs along the trail the depth is the matter's own
     * density × the path, alike on either side: no lit side to pick. 7σ: there a trail's matter takes the mean light of its lit and
     * shaded sides with the sun 6° off its axis (within 0.04 at τ₀ 1–8): a near-vertical column under the noon sun keeps its grey.
     */
    public static final double SUN_PATH = 7;
    /**
     * The sun's sine to the trail's axis below which the beam along it averages its clumps ({@link #sunShare}; presentation, est.):
     * the beam crosses a clump cell's width (1/{@link #ACROSS} σ, the strip's half-width) of the tube while that crossing,
     * 1/(ACROSS·f), fits in {@link #SUN_PATH}; nearer the axis it runs along the trail through more cells. 0.34, the sun 20° off the axis.
     */
    public static final double SUN_ALONG = 1 / (ACROSS * SUN_PATH);

    /**
     * Share of the direct light (sun, moon) that reaches the matter a strip shows at y σ across ({@code fx.fsh} {@code ribbonSun}):
     * a tube of centre depth tau across; the sun's direction across the tube's axis, unit, sp along the strip's across vector and
     * sv along the view ray (away from the eye), f the length of that part. The matter shown is the view ray's half-opacity depth z
     * (toward the eye in a thick tube: 1 − e^(−τ_y·Φ(z)) is half the ray's opacity); the beam reaches it through the Gaussian
     * tube's depth toward the sun over {@link #SUN_PATH}, τ₀·e^(−b²/2)·(Φ(−q) − Φ(−q − f·L))/f, q along the sun's direction, b
     * across it, Φ as the logistic 1/(1 + e^(−1.702x)); what of the sun's light passes that depth is the two-stream slab's
     * transmission of the smoke's own albedo (s = √((1 − ω')/(1 − ω'g')), {@link #SUN_G}: R∞ = (1 − s)/(1 + s), k = 2s(1 − g')/(1 − s²g'),
     * T = (1 − R∞²)e^(−kτ)/(1 − R∞²e^(−2kτ))): white smoke passes most of it on scattered and its far side is grey, soot's is dark.
     * With the beam alone the far side of a white SAM trail goes near black. A thick trail's sunlit side is bright,
     * its far side and core in its own shade; a thin one is lit through. {@code lump}: the clumps' share of that depth, {@code rise}
     * the lump's toward the light over the matter shown ({@link #sunLump}): the lumps' own relief. With the sun nearer the axis than
     * {@link #SUN_ALONG} both spread about their mean as √(f/SUN_ALONG), a beam along the trail crossing as many more clumps, and the
     * relief fades to the share of the tube the beam crosses (none on the sunlit face); farther off they are whole. One thin lump
     * sunward takes off at most its own share of the beam's depth: the whole across the trail, about a third along it.
     */
    public static double sunShare(double y, double tau, double sp, double sv, double f, double s, double lump, double rise) {
        double ty = Math.max(tau * Math.exp(-0.5 * y * y), 0.001);
        double x = Math.log(2 / (1 + Math.exp(-ty))) / ty, z = Math.log(x / (1 - x)) / 1.702;
        double q = y * sp + z * sv, b2 = Math.max(y * y + z * z - q * q, 0);
        // presentation: next to the matter shown, the lump the light crosses holds (rise) more or less than the matter shown: rise times
        // the tube's matter over half a cell there (RELIEF): a lump's far flank lies in its shade, its sunward flank is lit
        // the beam's path over SUN_PATH: the share of the tube's depth between the matter shown and f·L toward the sun, over f. A cap
        // on f alone keeps a lit side where the sun runs along the trail, picked by the sign of a vanishing part across it: a
        // near-vertical column under the noon sun flips between lit through and its own shade (hard white ovals)
        double crossed = 1 / (1 + Math.exp(1.702 * q)), fl = Math.max(f, 1e-4), path = crossed - 1 / (1 + Math.exp(1.702 * (q + fl * SUN_PATH)));
        // the clumps' one sample (half a cell toward the light, sunLump) stands for a beam across the tube; nearer the axis than
        // SUN_ALONG a beam along the trail crosses f/SUN_ALONG as many independent clumps: their mean's spread about 1 is √(f/SUN_ALONG).
        // One sample for the whole beam along a column under the noon sun clears its depth wherever the clump sunward is thin
        double along = Math.min(fl / SUN_ALONG, 1), spread = Math.sqrt(along);
        // there the relief also fades to the share of the tube the beam crosses (none on the sunlit face, where a thin lump sunward
        // lights a dense column's face flat white); across the trail a lump sunward shades the lit face as the far one
        double relief = RELIEF * ty * Math.exp(-0.5 * z * z) * rise * spread * (crossed + (1 - crossed) * along);
        // One thin lump sunward takes off at most its own share of the beam's depth. The beam's matter path holds 1/share clump
        // cells: one across the tube (share 1: a thin lump lights the face to the full), SUN_ALONG of the path along the trail,
        // where the beam runs through 1/along as many crossings (one sample emptying the beam drew flat white spots in a column
        // 10° off the noon sun)
        double column = tau * Math.exp(-0.5 * b2) * path / fl * (1 + (lump - 1) * spread), share = along * (SUN_ALONG + (1 - SUN_ALONG) * along);
        double depth = SUN_DEPTH * Math.max(column * (1 - share), column + relief);
        double r = (1 - s) / (1 + s), k = 2 * s * (1 - SUN_G) / (1 - s * s * SUN_G), e = Math.exp(-k * depth);
        // conservative scattering (s → 0): R∞ → 1, T → 1/(1 + (1 − g')·τ)
        if (s < 1e-3) return 1 / (1 + (1 - SUN_G) * depth);
        return (1 - r * r) * e / (1 - r * r * e * e);
    }

    /**
     * presentation: the noise lattice's turn against the strip's axes, rad ({@code fx.fsh} {@code RIBBON_TURN}). Sampled along the
     * axis, a lattice aligned with it repeats once a cell: the clumps string along a trail at one period (beads, a column's bands).
     */
    public static final double TURN = 0.5;
    private static final double TURN_COS = Math.cos(TURN), TURN_SIN = Math.sin(TURN);

    /** Lattice coordinates of a place c cells across, a along, turned by {@link #TURN}: first ({@code fx.fsh} {@code ribbonTurn}). */
    static double turnX(double c, double a) {
        return TURN_COS * c - TURN_SIN * a;
    }

    /** {@link #turnX}'s second coordinate. */
    static double turnY(double c, double a) {
        return TURN_SIN * c + TURN_COS * a;
    }

    /** presentation: the tube's depth a view ray crosses, σ: the matter within ±1σ of the axis (est.; {@link #through}). */
    public static final double DEPTH = 2;

    /**
     * The share of a noise octave's clump contrast a view ray keeps through the tube ({@code fx.fsh} {@code ribbonThrough}):
     * {@code across} cells per σ, the ray crossing the axis at sine 1/r. It runs {@link #DEPTH}·σ/sine through the tube and averages
     * the independent cells on its way, √((1 + DEPTH·across)/(1 + DEPTH·across·r)) of the contrast seen side-on. The strip shows
     * one cell where the ray averages several: a column turning toward the eye drew its compressed cells as a stack of bands.
     */
    public static double through(double across, double r) {
        return Math.sqrt((1 + DEPTH * across) / (1 + DEPTH * across * r));
    }

    /**
     * 1/sine of the axis to the view ray from a pixel's footprint ({@code fx.fsh}): metres along per pixel over metres across
     * (σ in metres: cells per σ times a cell's length, the same at every level); 1 without a footprint.
     */
    static double slant(double pxAlong, double pxAcross, double level) {
        return Math.max(pxAlong / Math.max(pxAcross * ACROSS * LENGTH * Math.pow(STEP, level), 1e-6), 1);
    }

    /**
     * How far a trail stays whole for a noise cell of {@code cells} per pixel: a torn trail has gaps, but no noise finer than half a cell,
     * and where a lump is over a hundred pixels wide its gap stood in the haze as a dark smooth object, much like a missile. 0: no pixel given.
     */
    static double whole(double cells) {
        double x = Math.clamp((cells - 0.008) / 0.022, 0, 1);
        return cells > 0 ? 1 - x * x * (3 - 2 * x) : 0;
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

    /** Clump factor g of the depth at standardized noise z ((n − ½)/σ_n) and break-up s (mean 1 over a normal noise). */
    public static double clump(double z, double s) {
        return clump(z, s, 0, 0);
    }

    /**
     * Clump factor g at standardized noise z and break-up s, its mean 1 over a noise of excess kurtosis {@code kurtosis} there
     * ({@link #valueCumulant} over the variance squared). The lattice turned off the strip's axes ({@link #TURN}) samples the
     * noise on its lattice planes too, where it is a few lattice values (one at a lattice point, kurtosis −1.2) and clips less
     * than a normal noise: normalized as normal, a torn trail kept 91-93 % of its matter ({@code RibbonNoiseTest}).
     * {@code whole}: {@link #whole}'s share; there a gap the noise tears in an unbroken trail once in five hundred places (z under −2.9) fills in too.
     */
    static double clump(double z, double s, double kurtosis, double whole) {
        double c = CONTRAST + CONTRAST_AGE * s, mu = 1 - SHIFT * s;
        return full(mu + c * z, whole) / mean(mu, c, kurtosis);
    }

    /** A clump's matter, never less than nothing; {@code whole} 1: a fifth of the even trail's where the noise would leave none ({@code fx.fsh} {@code ribbonFull}). */
    private static double full(double x, double whole) {
        return 0.5 * (x + Math.sqrt(x * x + 0.16 * whole * whole));
    }

    /**
     * E[max(0, μ + c·z)] for a standardized z of excess kurtosis κ, symmetric (Edgeworth: density φ(z)(1 + κ/24·He₄(z)), whose
     * term integrates to φ''(x) = (x² − 1)φ(x)); κ 0 — a standard normal.
     */
    static double mean(double mu, double c, double kurtosis) {
        double x = mu / c, phi = Math.exp(-0.5 * x * x) / Math.sqrt(2 * Math.PI);
        return mu * phiCdf(x) + c * phi * (1 + kurtosis / 24 * (x * x - 1));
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

    /**
     * Fourth cumulant of {@link #value} at its place: lattice values uniform on 0…1 (κ₄ −1/120), each to the fourth power of its
     * smoothstep weight, ((1 − s)⁴ + s⁴) per axis ({@code fx.fsh} {@code ribbonValueCum}).
     */
    static double valueCumulant(double x, double y, double z) {
        return -weight4(x) * weight4(y) * weight4(z) / 120;
    }

    private static double weight(double v) {
        double f = v - Math.floor(v);
        f = f * f * (3 - 2 * f);
        return (1 - f) * (1 - f) + f * f;
    }

    private static double weight4(double v) {
        double f = v - Math.floor(v);
        f = f * f * (3 - 2 * f);
        return Math.pow(1 - f, 4) + Math.pow(f, 4);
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
