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
}
