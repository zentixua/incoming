package ua.zentix.incoming.client.fx.layer;

/** Laws of {@code fx_heat}, {@code fx_heat_shadow} and {@code heat.glsl} worked out on the processor, for the tests alone: what a shader may leave out and where it may not differ. */
public final class HeatLaws {
    private HeatLaws() {}

    /** Maximum shadow-ray cells (beyond is clear): diagonal through whole window can take 480. */
    static final int SHADOW_CELLS = 160;

    /**
     * Ray inside column: f(t) = a·t² − 2b·t + c < 0 on [t0, t1]; {@code hazeIn}/{@code hazeOut} in {@code fx_heat.fsh}.
     * Cone |t·d⊥ − b⊥|² < (R₀ + G·t)²: a = d⊥² − G², b = d⊥·b⊥ + R₀G, c = b⊥² − R₀². Truncated cone is convex; on
     * [t0, t1] (between base/end planes with positive radius), one interval; empty if end no farther than start.
     */
    public static double[] coneSpan(double a, double b, double c, double t0, double t1) {
        double disc = b * b - a * c;
        if (a > CONE_FLAT) {
            if (disc <= 0) return new double[]{1, 0};
            double q = Math.sqrt(disc);
            return new double[]{Math.max(t0, (b - q) / a), Math.min(t1, (b + q) / a)};
        }
        if (a < -CONE_FLAT) {
            if (disc <= 0) return new double[]{t0, t1};
            double q = Math.sqrt(disc), r1 = (b + q) / a, r2 = (b - q) / a;
            return t0 < r1 ? new double[]{t0, Math.min(t1, r1)} : new double[]{Math.max(t0, r2), t1};
        }
        if (b > 1e-12) return new double[]{Math.max(t0, c / (2 * b)), t1};
        if (b < -1e-12) return new double[]{t0, Math.min(t1, c / (2 * b))};
        return c < 0 ? new double[]{t0, t1} : new double[]{1, 0};
    }

    /** Smaller |a| gives a linear cone equation (ray nearly along generator). */
    public static final double CONE_FLAT = 1e-6;

    /**
     * Direct uniform emissive-segment light on face: ∫ cos θ / d² along segment, 1/m (light per meter × this = light on
     * white wall); segment from point a (relative to face point) along unit u over [t0, t1], face normal n; only part above
     * face (face cannot see source below it). w2 is squared jet half-width: a face inside jet does not see a singularly
     * bright source. Primitive of (c₀ + c₁τ)/(τ² + h²)^{3/2} for τ = t + a·u: c₀τ/(h²√(τ² + h²)) − c₁/√(τ² + h²), c₀ = n·a − (a·u)(n·u),
     * c₁ = n·u, h distance to line; differences avoid subtracting near-equal numbers (shader float). Same calculation:
     * {@code heatSegment} in {@code include/heat.glsl}.
     */
    static double segment(double ax, double ay, double az, double ux, double uy, double uz, double t0, double t1, double nx, double ny,
                                 double nz, double w2) {
        double[] t = above(ax, ay, az, ux, uy, uz, t0, t1, nx, ny, nz);
        if (t[1] <= t[0]) return 0;
        double na = nx * ax + ny * ay + nz * az, nu = nx * ux + ny * uy + nz * uz;
        double b = ax * ux + ay * uy + az * uz, h2 = Math.max(ax * ax + ay * ay + az * az - b * b, 0) + w2;
        double c0 = na - b * nu, s0 = t[0] + b, s1 = t[1] + b;
        double q0 = 1 / (s0 * s0 + h2), q1 = 1 / (s1 * s1 + h2), r0 = Math.sqrt(q0), r1 = Math.sqrt(q1);
        // (s1·r1 − s0·r0)/h² and r1 − r0 without near-equal subtraction: s²r² = 1 − h²r²
        double k = s0 * s1 > 0 ? (s1 - s0) * (s1 + s0) * q0 * q1 / (s1 * r1 + s0 * r0) : (s1 * r1 - s0 * r0) / h2;
        double dr = (s0 - s1) * (s0 + s1) * q0 * q1 / (r0 + r1);
        return Math.max(c0 * k - nu * dr, 0);
    }

    /** Part [t0, t1] of segment from a along unit u above face with normal n ({@code heatAbove}); empty if t1 ≤ t0. */
    static double[] above(double ax, double ay, double az, double ux, double uy, double uz, double t0, double t1, double nx, double ny,
                                 double nz) {
        double na = nx * ax + ny * ay + nz * az, nu = nx * ux + ny * uy + nz * uz;
        if (Math.abs(nu) > 1e-6) {
            double ts = -na / nu;
            if (nu > 0) t0 = Math.max(t0, ts);
            else t1 = Math.min(t1, ts);
        } else if (na <= 0) {
            t1 = t0;
        }
        return new double[]{t0, t1};
    }

    /** World occluders for {@link #blocked}: is window cell (x, y, z) an occluder, or outside window (clear then). */
    interface Cells {
        boolean solid(int x, int y, int z);
    }

    /**
     * Is path a to b occluded (occluder-window coordinates, blocks): mirrors {@code heatBlocked} in {@code fx_heat_shadow}
     * (opposite result there: 1 means clear path); visit cells
     * along segment in order (Amanatides, Woo, “A fast voxel traversal algorithm”, Eurographics 1987); part outside window
     * size is clear; cell containing point a is its face, not an occluder; at most {@link #SHADOW_CELLS} cells.
     */
    static boolean blocked(double ax, double ay, double az, double bx, double by, double bz, int[] size, Cells cells) {
        double[] a = {ax, ay, az}, d = {bx - ax, by - ay, bz - az};
        double t0 = 0, t1 = 1;
        for (int k = 0; k < 3; k++) {
            if (Math.abs(d[k]) < 1e-6) {
                if (a[k] < 0 || a[k] >= size[k]) return false;
            } else {
                double ta = -a[k] / d[k], tb = (size[k] - a[k]) / d[k];
                t0 = Math.max(t0, Math.min(ta, tb));
                t1 = Math.min(t1, Math.max(ta, tb));
            }
        }
        if (t1 <= t0) return false;
        int[] cell = new int[3], dir = new int[3];
        double[] inv = new double[3], next = {1e9, 1e9, 1e9};
        for (int k = 0; k < 3; k++) {
            cell[k] = Math.max(0, Math.min(size[k] - 1, (int) Math.floor(a[k] + d[k] * t0)));
            dir[k] = (int) Math.signum(d[k]);
            inv[k] = 1 / Math.max(Math.abs(d[k]), 1e-9);
            if (d[k] > 0) next[k] = (cell[k] + 1 - a[k]) * inv[k];
            else if (d[k] < 0) next[k] = (a[k] - cell[k]) * inv[k];
        }
        boolean own = t0 <= 0;
        for (int i = 0; i < SHADOW_CELLS; i++) {
            if (!own && cells.solid(cell[0], cell[1], cell[2])) return true;
            own = false;
            double t = Math.min(next[0], Math.min(next[1], next[2]));
            if (t >= t1) break;
            // step on every axis whose face is nearest (shader uses step: both on a tie)
            boolean out = false;
            for (int k = 0; k < 3; k++) {
                if (next[k] > t) continue;
                cell[k] += dir[k];
                next[k] += inv[k];
                out |= cell[k] < 0 || cell[k] >= size[k];
            }
            if (out) break;
        }
        return false;
    }

    /**
     * Visible share of ball disk centered at (bx, by, bz), radius r, from occluder-window point (ax, ay, az); mirrors
     * {@code heatBallSeen} ({@code fx_heat_shadow}): meter-scale ball near ground is extended; one ray to center at hill edge
     * would remove all light despite visible top. Ground occluder edge is nearly horizontal; disk share above edge
     * at height y is ∫ 2√(1 − y²): second-kind Gauss–Chebyshev quadrature along vertical diameter, nodes 0 and
     * ±r·cos(π/4), weights ½ and ¼. Edge from below: center visible implies upper node visible, test lower; hidden implies lower
     * hidden, test upper (two rays: shares 0, ¼, ¾, 1). Rays end at ball edge facing point.
     */
    static double ballSeen(double ax, double ay, double az, double bx, double by, double bz, double r, int[] size, Cells cells) {
        double vx = bx - ax, vy = by - ay, vz = bz - az, d = Math.sqrt(vx * vx + vy * vy + vz * vz);
        double end = 1 - r / Math.max(d, r);
        boolean mid = !blocked(ax, ay, az, ax + vx * end, ay + vy * end, az + vz * end, size, cells);
        vx /= Math.max(d, 1e-3);
        vy /= Math.max(d, 1e-3);
        vz /= Math.max(d, 1e-3);
        double ux = -vx * vy, uy = 1 - vy * vy, uz = -vz * vy;
        if (ux * ux + uy * uy + uz * uz < 1e-4) {
            ux = 1 - vx * vx;
            uy = -vy * vx;
            uz = -vz * vx;
        }
        double k = Math.sqrt(0.5) * r / Math.sqrt(ux * ux + uy * uy + uz * uz), s = mid ? -1 : 1;
        double tx = bx + s * ux * k - ax, ty = by + s * uy * k - ay, tz = bz + s * uz * k - az;
        boolean node = !blocked(ax, ay, az, ax + tx * end, ay + ty * end, az + tz * end, size, cells);
        return mid ? 0.75 + (node ? 0.25 : 0) : node ? 0.25 : 0;
    }
}
