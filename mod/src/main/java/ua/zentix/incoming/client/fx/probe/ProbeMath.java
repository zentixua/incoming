package ua.zentix.incoming.client.fx.probe;

/**
 * Closed-form integrals of Gaussian puffs shared by the ledger, the tests and the probe's GLSL ({@code probe_common.glsl}
 * holds the same formulas): cell averages for the clipmap fill, optical depth between two depths along a ray for the
 * froxel slices, and the exact ray integral for the haze. Minecraft-free.
 */
public final class ProbeMath {
    private ProbeMath() {}

    private static final double SQRT2 = Math.sqrt(2), SQRT2PI = Math.sqrt(2 * Math.PI);

    /**
     * Error function, Abramowitz and Stegun 7.1.26 (|error| below 1.5e-7): the GLSL uses the same polynomial, so Java
     * and GPU integrals agree to float precision.
     */
    public static double erf(double x) {
        double s = Math.signum(x), a = Math.abs(x);
        double t = 1 / (1 + 0.3275911 * a);
        double y = 1 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * Math.exp(-a * a);
        return s * y;
    }

    /** Share of a unit 1D Gaussian (centre c, deviation s) between a and b. */
    public static double share(double a, double b, double c, double s) {
        return 0.5 * (erf((b - c) / (SQRT2 * s)) - erf((a - c) / (SQRT2 * s)));
    }

    /**
     * Mean density in the axis-aligned cell [x0, x0 + w] x [y0, y0 + w] x [z0, z0 + w] of a Gaussian of total amount m,
     * horizontal deviation sh and vertical sv centred at (cx, cy, cz): exact (amount in the cell / cell volume).
     */
    public static double cellMean(double m, double cx, double cy, double cz, double sh, double sv, double x0, double y0, double z0, double w) {
        return m * share(x0, x0 + w, cx, sh) * share(y0, y0 + w, cy, sv) * share(z0, z0 + w, cz, sh) / (w * w * w);
    }

    /**
     * Optical depth along the ray o + t d (d unit) between t0 and t1 of an isotropic-per-axis Gaussian puff of extinction
     * cross-section e (m^2), centre c, deviations sh (x, z) and sv (y). Exact: the density along a line is a Gaussian in t.
     */
    public static double rayTau(double e, double ox, double oy, double oz, double dx, double dy, double dz, double cx, double cy, double cz,
                                double sh, double sv, double t0, double t1) {
        // the density is e / ((2 pi)^(3/2) sh^2 sv) exp(-q(t)/2) with q(t) = A t^2 - 2 B t + C in the scaled metric
        double ih = 1 / (sh * sh), iv = 1 / (sv * sv);
        double px = ox - cx, py = oy - cy, pz = oz - cz;
        double a = (dx * dx + dz * dz) * ih + dy * dy * iv;
        double b = -((px * dx + pz * dz) * ih + py * dy * iv);
        double c = (px * px + pz * pz) * ih + py * py * iv;
        if (a <= 0) return 0;
        double tm = b / a, qmin = Math.max(0, c - b * b / a), sa = 1 / Math.sqrt(a);
        double norm = e / (Math.pow(2 * Math.PI, 1.5) * sh * sh * sv);
        // integral of exp(-a (t - tm)^2 / 2) from t0 to t1 = sqrt(2 pi / a) * share(t0, t1, tm, 1/sqrt(a))
        return norm * Math.exp(-qmin / 2) * SQRT2PI * sa * share(t0, t1, tm, sa);
    }

    /** {@link #rayTau} plus the image puff mirrored below the floor (ground reflection, Gaussian plume practice). */
    public static double rayTauGround(double e, double ox, double oy, double oz, double dx, double dy, double dz, double cx, double cy, double cz,
                                      double sh, double sv, double floor, double t0, double t1) {
        return rayTau(e, ox, oy, oz, dx, dy, dz, cx, cy, cz, sh, sv, t0, t1)
                + rayTau(e, ox, oy, oz, dx, dy, dz, cx, 2 * floor - cy, cz, sh, sv, t0, t1);
    }

    /** Density (extinction, 1/m) of the puff at a point. */
    public static double density(double e, double x, double y, double z, double cx, double cy, double cz, double sh, double sv) {
        double qx = (x - cx) / sh, qy = (y - cy) / sv, qz = (z - cz) / sh;
        return e / (Math.pow(2 * Math.PI, 1.5) * sh * sh * sv) * Math.exp(-0.5 * (qx * qx + qy * qy + qz * qz));
    }

    /** Smoothstep 0..1. */
    public static double smoothstep(double u) {
        u = Math.clamp(u, 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** The probe's noise tile, texels per side. */
    public static final int NOISE_N = 32;

    /**
     * Tiling value noise {@link #NOISE_N}^3 (smoothed 8^3 lattice plus a 16^3 octave, deterministic seed), R8 values: the
     * probe's detail and billow noise ({@code Noise} in the probe shaders).
     */
    public static byte[] noise() {
        int n = NOISE_N;
        float[] lattice = new float[8 * 8 * 8];
        java.util.Random r = new java.util.Random(0x5EED5EEDL);
        for (int i = 0; i < lattice.length; i++) lattice[i] = r.nextFloat();
        byte[] b = new byte[n * n * n];
        int k = 0;
        for (int z = 0; z < n; z++)
            for (int y = 0; y < n; y++)
                for (int x = 0; x < n; x++) {
                    float v = 0.65f * value(lattice, 8, x / 4f, y / 4f, z / 4f) + 0.35f * value(lattice, 8, x / 2f, y / 2f, z / 2f);
                    b[k++] = (byte) Math.round(Math.clamp(v, 0, 1) * 255);
                }
        return b;
    }

    private static float value(float[] l, int m, float x, float y, float z) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        float fx = smooth(x - ix), fy = smooth(y - iy), fz = smooth(z - iz), v = 0;
        for (int c = 0; c < 8; c++) {
            int dx = c & 1, dy = (c >> 1) & 1, dz = (c >> 2) & 1;
            float wgt = (dx == 0 ? 1 - fx : fx) * (dy == 0 ? 1 - fy : fy) * (dz == 0 ? 1 - fz : fz);
            v += wgt * l[(Math.floorMod(iz + dz, m) * m + Math.floorMod(iy + dy, m)) * m + Math.floorMod(ix + dx, m)];
        }
        return v;
    }

    private static float smooth(float u) {
        return u * u * (3 - 2 * u);
    }

    /** Billow erosion of a puff's profile (the young cloud's matter rows, {@code hero.glsl} heroErode with e = 0.5). */
    public static final double ERODE = 0.5;

    /** The profile base g (0..1) eroded by noise n (0..1): {@code hero.glsl} heroErode. */
    public static double erode(double g, double n, double e) {
        double cut = e * (1 - n);
        return Math.clamp((g - cut) / Math.max(1 - cut, 1e-3), 0, 1);
    }

    /**
     * The share of a Gaussian ball's matter the erosion keeps, on average over the probe's noise read trilinearly (the
     * young cloud's HERO_KEEP_BALL for its own noise): the fill divides by it, so an eroded puff carries its extinction.
     */
    public static double keepBall(byte[] noise) {
        return keep(noise, 3);
    }

    /**
     * The same over a Gaussian disc: the froxels erode a puff where it is densest on each ray, so its column's profile
     * across the screen is the eroded two-dimensional Gaussian.
     */
    public static double keepDisc(byte[] noise) {
        return keep(noise, 2);
    }

    private static double keep(byte[] noise, int dims) {
        int n = NOISE_N, samples = 4096;
        double[] v = new double[samples];
        java.util.Random r = new java.util.Random(7);
        for (int i = 0; i < samples; i++) v[i] = trilinear(noise, n, r.nextDouble() * n, r.nextDouble() * n, r.nextDouble() * n);
        double kept = 0, all = 0, dr = 0.02;
        for (double x = dr / 2; x < 6; x += dr) {
            double g = Math.exp(-0.5 * x * x), w = Math.pow(x, dims - 1) * dr, e = 0;
            for (double nv : v) e += erode(g, nv, ERODE);
            kept += w * e / samples;
            all += w * g;
        }
        return kept / all;
    }

    private static double trilinear(byte[] t, int n, double x, double y, double z) {
        // GL texel centres at i + 0.5
        x -= 0.5;
        y -= 0.5;
        z -= 0.5;
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        double fx = x - ix, fy = y - iy, fz = z - iz, v = 0;
        for (int c = 0; c < 8; c++) {
            int dx = c & 1, dy = (c >> 1) & 1, dz = (c >> 2) & 1;
            double wgt = (dx == 0 ? 1 - fx : fx) * (dy == 0 ? 1 - fy : fy) * (dz == 0 ? 1 - fz : fz);
            v += wgt * (t[(Math.floorMod(iz + dz, n) * n + Math.floorMod(iy + dy, n)) * n + Math.floorMod(ix + dx, n)] & 0xFF) / 255.0;
        }
        return v;
    }
}
