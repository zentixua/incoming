package ua.zentix.incoming.client.fx.smoke;

/**
 * Closed-form smooth smoke along one pixel ray (prototype of evaluator (b) of the conventional-smoke design review): old
 * haze and thin ground-dust layers are axis-aligned Gaussians of extinction (σh, σh, σv), and the ray's optical depth
 * through each is exact (erf), with no march and no grid, so nothing limits its resolution at any range. Java mirror of
 * {@code hazeClosed} in {@code fx_pall.glsl} ({@code HazeGlslMirrorTest}).
 * <p>
 * <b>Depth.</b> Along p(t) = o + t·d the exponent is −½(A t² − 2B t + C) (A = Σ d_a²/σ_a², B = Σ d_a r_a/σ_a², C = Σ r_a²/σ_a²,
 * r = centre − o), so τ(t0, t1) = k·e^(−(C − B²/A)/2)·√(π/(2A))·[erf(√(A/2)(t1 − m)) − erf(√(A/2)(t0 − m))], m = B/A: the
 * clump's depth along the ray is itself a Gaussian in t with mean m and spread s = 1/√A.
 * <p>
 * <b>Order.</b> Clump i scatters its light J_i (per unit extinction) along its own depth; the others' depth in front of it is
 * read at its near and far edges and taken as growing through it in step with its own ({@link #weight}): exact for clumps wholly
 * in front of or behind each other and for clumps sharing one profile, order-free. Total transmittance e^(−Σ τ) is exact. The
 * error against an exact-order march is experiment E7 ({@code HazeRayTest}); the edge {@link #EDGE} is the value that met it on
 * two independent synthetic sets.
 */
public final class HazeRay {
    private HazeRay() {}

    /** Floats per clump: centre (3), σh, σv, peak extinction k (1/m) at the centre. */
    public static final int STRIDE = 6;

    /** Abramowitz–Stegun 7.1.26 (|error| ≤ 1.5·10⁻⁷), as the shader. */
    public static double erf(double x) {
        return SmokeGrid.erf(x);
    }

    /** Standard normal CDF via the same erf. */
    public static double phi(double x) {
        return 0.5 * (1 + erf(x * 0.7071067811865476));
    }

    /**
     * Ray parameters of clump {@code at} in {@code c} for the ray o + t·d: out = {τ over [t0, t1], m, s, τ over [0, ∞)}.
     * The total depth beyond the world behind the pixel is cut at t1 (scene depth).
     */
    public static void along(float[] c, int at, double ox, double oy, double oz, double dx, double dy, double dz, double t0, double t1,
                             double[] out) {
        // in the clump's own units (σ = 1); the exponent's minimum is the squared offset of the closest point, not C − B²/A
        // (cancels in float32, the shader's precision, for thin far layers)
        double ih = 1.0 / c[at + 3], iv = 1.0 / c[at + 4];
        double ux = dx * ih, uy = dy * iv, uz = dz * ih;
        double vx = (c[at] - ox) * ih, vy = (c[at + 1] - oy) * iv, vz = (c[at + 2] - oz) * ih;
        double a = ux * ux + uy * uy + uz * uz, m = (ux * vx + uy * vy + uz * vz) / a, q = Math.sqrt(0.5 * a);
        double fx = vx - ux * m, fy = vy - uy * m, fz = vz - uz * m;
        double amp = c[at + 5] * Math.exp(-0.5 * (fx * fx + fy * fy + fz * fz)) * Math.sqrt(Math.PI / (2 * a));
        out[0] = amp * Math.max(0, erf(q * (t1 - m)) - erf(q * (t0 - m)));
        out[1] = m;
        out[2] = 1 / Math.sqrt(a);
        out[3] = amp * (1 + erf(q * m));
    }

    /**
     * Smooth smoke on one ray: the clumps listed in {@code list[0..n)} (indices into {@code c}), light per clump {@code j}
     * (rgb, the source function J: light scattered toward the eye per unit extinction), ray o + t·d up to {@code scene}.
     * Returns into out: light (rgb, linear, premultiplied), transmittance.
     */
    public static void shade(float[] c, float[] j, int[] list, int n, double ox, double oy, double oz, double dx, double dy, double dz,
                             double near, double scene, double[] out) {
        double[] tau = new double[n], m = new double[n], s2 = new double[n];
        double[] p = new double[4];
        double total = 0;
        for (int k = 0; k < n; k++) {
            along(c, list[k] * STRIDE, ox, oy, oz, dx, dy, dz, near, scene, p);
            tau[k] = p[0];
            m[k] = p[1];
            s2[k] = p[2] * p[2];
            total += p[0];
        }
        double r = 0, g = 0, b = 0;
        for (int i = 0; i < n; i++) {
            if (tau[i] <= 1e-7) continue;
            double w = weight(tau, m, s2, n, i);
            int at = list[i] * 3;
            r += w * j[at];
            g += w * j[at + 1];
            b += w * j[at + 2];
        }
        out[0] = r;
        out[1] = g;
        out[2] = b;
        out[3] = Math.exp(-total);
    }

    /** Edge of a clump's depth distribution, in its spreads s, where the others' depth in front of it is read ({@link #weight}). */
    public static double EDGE = 0.75;

    /**
     * Share of clump i's light J_i that reaches the eye: through clump i the depth of the others grows from F⁻ (in front of its
     * near edge m_i − {@link #EDGE}·s_i) to F⁺ (behind its far edge), taken as linear in i's own depth x, so
     * w = e^(−F⁻)·(1 − e^(−(τ_i + ΔF)))·τ_i/(τ_i + ΔF): exact for clumps wholly in front or behind (ΔF = 0) and for clumps
     * sharing one profile (others' depth in step with i's).
     */
    static double weight(double[] tau, double[] m, double[] s2, int n, int i) {
        double si = Math.sqrt(s2[i]), lo = 0, hi = 0;
        for (int k = 0; k < n; k++) {
            if (k == i || tau[k] <= 1e-7) continue;
            double sk = Math.sqrt(s2[k]);
            lo += tau[k] * phi((m[i] - EDGE * si - m[k]) / sk);
            hi += tau[k] * phi((m[i] + EDGE * si - m[k]) / sk);
        }
        double grow = Math.max(hi - lo, 0), all = tau[i] + grow;
        return Math.exp(-lo) * -Math.expm1(-all) * tau[i] / all;
    }

    /**
     * Reference: the same clumps marched front to back in {@code steps} equal steps (midpoint), exact order; the source
     * function at a point is the extinction-weighted mean of the clumps' J there.
     */
    public static void march(float[] c, float[] j, int[] list, int n, double ox, double oy, double oz, double dx, double dy, double dz,
                             double near, double scene, int steps, double[] out) {
        double ds = (scene - near) / steps, tr = 1, r = 0, g = 0, b = 0;
        for (int i = 0; i < steps; i++) {
            double t = near + (i + 0.5) * ds, x = ox + dx * t, y = oy + dy * t, z = oz + dz * t;
            double sig = 0, jr = 0, jg = 0, jb = 0;
            for (int k = 0; k < n; k++) {
                int at = list[k] * STRIDE;
                double qx = (x - c[at]) / c[at + 3], qy = (y - c[at + 1]) / c[at + 4], qz = (z - c[at + 2]) / c[at + 3];
                double e = c[at + 5] * Math.exp(-0.5 * (qx * qx + qy * qy + qz * qz));
                sig += e;
                jr += e * j[list[k] * 3];
                jg += e * j[list[k] * 3 + 1];
                jb += e * j[list[k] * 3 + 2];
            }
            if (sig <= 0) continue;
            double step = Math.exp(-sig * ds), w = tr * (1 - step) / sig;
            r += w * jr;
            g += w * jg;
            b += w * jb;
            tr *= step;
        }
        out[0] = r;
        out[1] = g;
        out[2] = b;
        out[3] = tr;
    }

    /** Henyey–Greenstein phase ({@code fx_pall}: {@code hg}). */
    static double hg(double g, double c) {
        double k = 1 + g * g - 2 * g * c;
        return (1 - g * g) / (k * Math.sqrt(k));
    }

    /**
     * Light of smoke matter per unit extinction before albedo ({@code fx_pall}: {@code smokeLit}), into {@code out} (rgb): albedo
     * ω' {@code w}, asymmetry {@code g}, its optical depths toward the sun, away, up and down; view ray {@code d} (unit, from the
     * eye), sun {@code s} (unit) with {@code sunUp} (PallSun.w > 0), sun beam and sky light (linear, the frame's
     * {@code PallSunLight}, {@code PallSkyLight}).
     */
    public static void lit(double[] w, double g, double toSun, double away, double up, double down, double[] d, double[] s, boolean sunUp,
                           double[] sun, double[] sky, double[] out) {
        double land = ua.zentix.incoming.client.nuclear.PallLight.LAND_ALBEDO;
        double muS = Math.max(s[1], 0.12), cv = g * -d[1];
        for (int c = 0; c < 3; c++) {
            double light = 0;
            if (sunUp) {
                double cs = g * -(d[0] * s[0] + d[1] * s[1] + d[2] * s[2]);
                light += ua.zentix.incoming.client.nuclear.PallLight.diffuse(w[c], g, toSun, toSun + away, 0, 1, sun[c], 1, 0, 0, 0, cs);
                light += sun[c] * (0.25 * hg(g, d[0] * s[0] + d[1] * s[1] + d[2] * s[2]) * Math.exp(-toSun));
            }
            double bottom = sun[c] * (land * Math.max(s[1], 0)) * Math.exp(-Math.min((up + down) / muS, 30));
            double vertical = ua.zentix.incoming.client.nuclear.PallLight.diffuse(w[c], g, up, up + down, land, 1, 0, 1, 0, sky[c], bottom, cv);
            out[c] = light + Math.max(vertical, 0);
        }
    }
}
