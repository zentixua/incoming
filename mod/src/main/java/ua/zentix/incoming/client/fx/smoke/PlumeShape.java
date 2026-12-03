package ua.zentix.incoming.client.fx.smoke;

/**
 * A fire's smoke plume as one row of the volume table ({@code hero.glsl}, kind 2 in texel 10.w): the Gaussian plume of
 * {@link FirePlume} (Briggs rise, Pasquill–Gifford spread, soot per metre of wind path ṁ/u) evaluated in the ray, not cut into
 * pieces. Without Minecraft.
 * <p>
 * The plume is held at {@link #KNOTS} knots along the downwind path at x_k = far·(k/(K−1))² (dense near the source, where the
 * axis bends): each knot the axis rise, σ_y, σ_z and the extinction per metre of path λ = K_soot·ṁ/u of the source as it was
 * x_k/u seconds ago. Between knots the values are interpolated in √(x/far) (the rise ∝ x^⅔ is near linear there). A point is
 * placed in the plume's frame: x downwind, c crosswind, and n the distance from the axis across it in the vertical plane,
 * (y − h(x))·cos θ, θ the axis slope; the density λ·cos θ/(2π σ_y σ_z)·exp(−c²/2σ_y² − n²/2σ_z²) carries exactly λ per metre of
 * path at every slope (the slope's cos θ thins the line and widens the vertical cut alike). Where the source began or went
 * out, the smoke's edges ({@code from}, {@code to} metres of path) move downwind with the wind, soft over the local σ_y.
 * <p>
 * Texels (row layout, eye-relative): knots in {@link #KNOT_TEXELS} (rise above the source, σ_y, σ_z, λ); 7 albedo of non-soot
 * matter (none) and the row's weight; 9 soot share 1, noise size, near edge, far edge; 10/11 bounds, kind 2; 13 the source and
 * the path length far; 14 the wind's unit direction x, z, the glow's smoke share 1, the noise phase (cycles of the wind's
 * travel over 4 noise sizes); 15 one column box (screen tiles bin the plume by {@link #segmentBox}).
 */
public final class PlumeShape {
    /** Knots along the path. */
    public static final int KNOTS = 9;
    /** Texels of the knots (the matter row's capsule texels, the meta texels 7, 9, 10, 11 left free). */
    public static final int[] KNOT_TEXELS = {0, 1, 2, 3, 4, 5, 6, 8, 12};
    /** Kind of a plume row in texel 10.w (matter rows 1, blast clouds 0). */
    public static final float KIND = 2f;

    private PlumeShape() {}

    /** Path of knot k, m. */
    public static double knotX(int k, double far) {
        double f = (double) k / (KNOTS - 1);
        return far * f * f;
    }

    /**
     * The plume row into {@code out} at {@code at} (HeroShape.TEXELS × 4 floats): source (sx, sy, sz) eye-relative, wind unit
     * direction (wx, wz), path length far, knot arrays (rise, σ_y, σ_z, λ), smoke edges from/to (m of path), noise size and phase.
     * False: nothing to draw.
     */
    public static boolean write(double sx, double sy, double sz, double wx, double wz, double far, double[] rise, double[] sy0, double[] sz0,
                                double[] lambda, double from, double to, double noise, double phase, float[] out, int at) {
        java.util.Arrays.fill(out, at, at + HeroShape.TEXELS * 4, 0f);
        if (!(far > 0) || !(to > from)) return false;
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE,
                maxZ = -Double.MAX_VALUE, any = 0;
        for (int k = 0; k < KNOTS; k++) {
            int t = at + KNOT_TEXELS[k] * 4;
            out[t] = (float) rise[k];
            out[t + 1] = (float) sy0[k];
            out[t + 2] = (float) sz0[k];
            out[t + 3] = (float) lambda[k];
            any = Math.max(any, lambda[k]);
            double x = knotX(k, far), cx = sx + wx * x, cy = sy + rise[k], cz = sz + wz * x;
            double r = reach(lambda[k], sy0[k], sz0[k]);
            minX = Math.min(minX, cx - r); maxX = Math.max(maxX, cx + r);
            minY = Math.min(minY, cy - r); maxY = Math.max(maxY, cy + r);
            minZ = Math.min(minZ, cz - r); maxZ = Math.max(maxZ, cz + r);
        }
        if (!(any > 0)) return false;
        // 7: no non-soot matter (albedo unused), weight 1
        out[at + 28] = 0.5f; out[at + 29] = 0.5f; out[at + 30] = 0.5f; out[at + 31] = 1f;
        // 9: soot share, noise size (also the light sample spacing), smoke edges
        out[at + 36] = 1f; out[at + 37] = (float) noise; out[at + 38] = (float) from; out[at + 39] = (float) to;
        // 10, 11: bounds, kind
        out[at + 40] = (float) minX; out[at + 41] = (float) minY; out[at + 42] = (float) minZ; out[at + 43] = KIND;
        out[at + 44] = (float) maxX; out[at + 45] = (float) maxY; out[at + 46] = (float) maxZ;
        // 13: source, path length
        out[at + 52] = (float) sx; out[at + 53] = (float) sy; out[at + 54] = (float) sz; out[at + 55] = (float) far;
        // 14: wind direction, the glow's smoke share (no glow: fire light reaches smoke through SmokeBalls), noise phase
        out[at + 56] = (float) wx; out[at + 57] = (float) wz; out[at + 58] = 1f; out[at + 59] = (float) phase;
        // 15: one column box over the bounds
        out[at + 60] = (float) (0.5 * (minX + maxX)); out[at + 61] = (float) minY; out[at + 62] = (float) (0.5 * (minZ + maxZ));
        out[at + 63] = (float) (0.5 * Math.max(maxX - minX, maxZ - minZ));
        return true;
    }

    /** A knot's visible reach around the axis, m ({@code MatterRows.reach} of its peak and larger σ). */
    static double reach(double lambda, double sy, double sz) {
        double s = Math.max(sy, sz), peak = lambda / (2 * Math.PI * Math.max(sy * sz, 1e-6));
        double tau = Math.sqrt(2 * Math.PI) * s * peak;
        double k = tau > 0.01 ? Math.sqrt(2 * Math.log(tau / 0.01)) : 0;
        return s * Math.clamp(k, 1.5, 3);
    }

    /**
     * Box of the knots k0…k1 (eye-relative, padded by their reach) into box (min x, y, z, max x, y, z): the screen tiles bin a
     * plume by its segments ({@code HeroTiles}: one box around a bent plume listed every tile under its bend).
     */
    public static void segmentBox(float[] t, int at, int k0, int k1, float[] box) {
        float sx = t[at + 52], sy = t[at + 53], sz = t[at + 54], far = t[at + 55], wx = t[at + 56], wz = t[at + 57];
        box[0] = box[1] = box[2] = Float.MAX_VALUE;
        box[3] = box[4] = box[5] = -Float.MAX_VALUE;
        for (int k = k0; k <= k1; k++) {
            int q = at + KNOT_TEXELS[k] * 4;
            double x = knotX(k, far), r = reach(t[q + 3], t[q + 1], t[q + 2]);
            double cx = sx + wx * x, cy = sy + t[q], cz = sz + wz * x;
            box[0] = (float) Math.min(box[0], cx - r); box[3] = (float) Math.max(box[3], cx + r);
            box[1] = (float) Math.min(box[1], cy - r); box[4] = (float) Math.max(box[4], cy + r);
            box[2] = (float) Math.min(box[2], cz - r); box[5] = (float) Math.max(box[5], cz + r);
        }
    }

    /**
     * The plume's support along the eye ray t·(dx, dy, dz) within [lo, hi], as {@code hero.glsl} plumeSpan: the union of the
     * ray's crossings of its eight path pieces' boxes in the plume's frame (downwind x over the piece, behind the source the
     * first knot's 3σ_y and past the path's end the last knot's σ_y, cut at the smoke's edges; crosswind within 3σ_y; height
     * within 3σ_z·√(1 + slope²) of the axis' lowest and highest knot, the slope the largest chord slope beside the piece).
     * Returns {in, out}; empty: in ≥ out.
     */
    public static double[] span(float[] t, int at, double dx, double dy, double dz, double lo, double hi) {
        double ox = t[at + 52], oy = t[at + 53], oz = t[at + 54], far = Math.max(t[at + 55], 1e-3), wx = t[at + 56], wz = t[at + 57];
        double from = t[at + 38], to = t[at + 39];
        double[] e = {-(ox * wx + oz * wz), ox * wz - oz * wx, -oy};
        double[] d = {dx * wx + dz * wz, dz * wx - dx * wz, dy};
        double in = 1e9, out = -1e9;
        double sPrev = 0, sCur = (knot(t, at, 1, 0) - knot(t, at, 0, 0)) / Math.max(knotX(1, far), 1e-3);
        for (int i = 0; i < KNOTS - 1; i++) {
            double x0 = knotX(i, far), x1 = knotX(i + 1, far), sNext = sCur;
            if (i < KNOTS - 2) sNext = (knot(t, at, i + 2, 0) - knot(t, at, i + 1, 0)) / Math.max(knotX(i + 2, far) - x1, 1e-3);
            double sy = Math.max(knot(t, at, i, 1), knot(t, at, i + 1, 1)), sz = Math.max(knot(t, at, i, 2), knot(t, at, i + 1, 2));
            double edge = Math.max(sy, 1), slope = Math.max(Math.abs(sCur), Math.max(i > 0 ? Math.abs(sPrev) : 0, i < KNOTS - 2 ? Math.abs(sNext) : 0));
            double xa = i == 0 ? -3 * knot(t, at, 0, 1) : x0, xb = i == KNOTS - 2 ? far + edge : x1;
            if (from > 0) xa = Math.max(xa, from - edge);
            xb = Math.min(xb, to + edge);
            double up = 3 * sz * Math.sqrt(1 + slope * slope);
            double ha = knot(t, at, i, 0), hb = knot(t, at, i + 1, 0);
            double[] min = {xa, -3 * sy, Math.min(ha, hb) - up}, max = {xb, 3 * sy, Math.max(ha, hb) + up};
            if (Math.max(knot(t, at, i, 3), knot(t, at, i + 1, 3)) > 0 && xb > xa) {
                double tn = lo, tf = hi;
                for (int k = 0; k < 3; k++) {
                    double inv = 1 / (Math.abs(d[k]) > 1e-6 ? d[k] : 1e-6), a = (min[k] - e[k]) * inv, b = (max[k] - e[k]) * inv;
                    tn = Math.max(tn, Math.min(a, b));
                    tf = Math.min(tf, Math.max(a, b));
                }
                if (tf > tn) {
                    in = Math.min(in, tn);
                    out = Math.max(out, tf);
                }
            }
            sPrev = sCur;
            sCur = sNext;
        }
        return new double[]{in, out};
    }

    /**
     * Light cache node coordinates (0 … n − 1 each) of eye-relative p, as {@code hero.glsl} plumeLightCell: crosswind within 3σ_y,
     * across the axis within 3σ_z (n = (y − h)·cos θ), along the path in √(x/far).
     */
    public static double[] lightCell(float[] t, int at, int n, double px, double py, double pz) {
        double sx = t[at + 52], sy = t[at + 53], sz = t[at + 54], far = Math.max(t[at + 55], 1e-3), wx = t[at + 56], wz = t[at + 57];
        double qx = px - sx, qy = py - sy, qz = pz - sz;
        double x = qx * wx + qz * wz, c = qz * wx - qx * wz;
        double[] axis = axis(t, at, x);
        double across = Math.clamp(c / (6 * Math.max(axis[1], 1e-3)) + 0.5, 0, 1);
        double up = Math.clamp((qy - axis[0]) * axis[3] / (6 * Math.max(axis[2], 1e-3)) + 0.5, 0, 1);
        return new double[]{across * (n - 1), up * (n - 1), Math.sqrt(Math.clamp(x, 0, far) / far) * (n - 1)};
    }

    /** Eye-relative point of light cache node (cx, cy, cz) of n a side, as {@code hero.glsl} plumeLightPoint. */
    public static double[] lightPoint(float[] t, int at, int n, double cx, double cy, double cz) {
        double sx = t[at + 52], sy = t[at + 53], sz = t[at + 54], far = Math.max(t[at + 55], 1e-3), wx = t[at + 56], wz = t[at + 57];
        double ux = cx / (n - 1), uy = cy / (n - 1), uz = cz / (n - 1), x = far * uz * uz;
        double[] axis = axis(t, at, x);
        double across = (ux - 0.5) * 6 * axis[1], up = (uy - 0.5) * 6 * axis[2];
        return new double[]{sx + wx * x - wz * across, sy + axis[0] + up / axis[3], sz + wz * x + wx * across};
    }

    /** The axis at path x: rise, σ_y, σ_z and cos θ of its slope. */
    static double[] axis(float[] t, int at, double x) {
        double far = Math.max(t[at + 55], 1e-3), u = Math.sqrt(Math.clamp(x, 0, far) / far) * (KNOTS - 1);
        int i = Math.min((int) u, KNOTS - 2);
        double f = u - i;
        int a = at + KNOT_TEXELS[i] * 4, b = at + KNOT_TEXELS[i + 1] * 4;
        return new double[]{mix(t[a], t[b], f), mix(t[a + 1], t[b + 1], f), mix(t[a + 2], t[b + 2], f), 1 / Math.sqrt(1 + sq(slope(t, at, i, f, far)))};
    }

    /** Knot k's value v (0 rise, 1 σ_y, 2 σ_z, 3 λ). */
    static double knot(float[] t, int at, int k, int v) {
        return t[at + KNOT_TEXELS[k] * 4 + v];
    }

    /** Segments the tiles bin (knot ranges): the first ones short (the source's bend), the last ones long and straight. */
    public static final int[][] SEGMENTS = {{0, 3}, {3, 5}, {5, 6}, {6, 7}, {7, 8}};

    /**
     * Noise-free extinction at eye-relative p (1/m), as {@code hero.glsl} plumeSmooth: the Java twin the tests integrate.
     */
    public static double extinction(float[] t, int at, double px, double py, double pz) {
        double sx = t[at + 52], sy = t[at + 53], sz = t[at + 54], far = Math.max(t[at + 55], 1e-3), wx = t[at + 56], wz = t[at + 57];
        double qx = px - sx, qy = py - sy, qz = pz - sz;
        double x = qx * wx + qz * wz, c = qz * wx - qx * wz;
        double xc = Math.clamp(x, 0, far);
        double u = Math.sqrt(xc / far) * (KNOTS - 1);
        int i = Math.min((int) u, KNOTS - 2);
        double f = u - i;
        int a = at + KNOT_TEXELS[i] * 4, b = at + KNOT_TEXELS[i + 1] * 4;
        double h = mix(t[a], t[b], f), sigY = mix(t[a + 1], t[b + 1], f), sigZ = mix(t[a + 2], t[b + 2], f), lambda = mix(t[a + 3], t[b + 3], f);
        double cos = 1 / Math.sqrt(1 + sq(slope(t, at, i, f, far)));
        double n = (qy - h) * cos;
        double win = window(t, at, x, sigY);
        double g = Math.exp(-Math.min(c * c / (2 * sigY * sigY) + n * n / (2 * sigZ * sigZ), 30));
        return lambda * win * cos / (2 * Math.PI * sigY * sigZ) * g;
    }

    /**
     * Squared distance from the smoke at eye-relative p in its σ: (c/σ_y)² + (n/σ_z)² across the axis, plus (x/σ_y)² behind a
     * burning source; infinite beyond the smoke's hard edges ({@link #window}). The law's Gaussian exponent × 2.
     */
    public static double across(float[] t, int at, double px, double py, double pz) {
        double sx = t[at + 52], sy = t[at + 53], sz = t[at + 54], far = Math.max(t[at + 55], 1e-3), wx = t[at + 56], wz = t[at + 57];
        double qx = px - sx, qy = py - sy, qz = pz - sz;
        double x = qx * wx + qz * wz, c = qz * wx - qx * wz;
        double u = Math.sqrt(Math.clamp(x, 0, far) / far) * (KNOTS - 1);
        int i = Math.min((int) u, KNOTS - 2);
        double f = u - i;
        int a = at + KNOT_TEXELS[i] * 4, b = at + KNOT_TEXELS[i + 1] * 4;
        double h = mix(t[a], t[b], f), sigY = mix(t[a + 1], t[b + 1], f), sigZ = mix(t[a + 2], t[b + 2], f);
        double n = (qy - h) / Math.sqrt(1 + sq(slope(t, at, i, f, far)));
        double from = t[at + 38], to = t[at + 39], e = Math.max(sigY, 1), along = 0;
        if (from > 0 && x <= from - e) return Double.POSITIVE_INFINITY;
        if (x >= to + e) return Double.POSITIVE_INFINITY;
        if (from <= 0 && x < 0) along = x * x / (sigY * sigY);
        return c * c / (sigY * sigY) + n * n / (sigZ * sigZ) + along;
    }

    /** Axis slope dh/dx at segment i, fraction f: the knots' central slopes, interpolated (continuous across knots). */
    static double slope(float[] t, int at, int i, double f, double far) {
        double x0 = knotX(i, far), x1 = knotX(i + 1, far);
        double hA = t[at + KNOT_TEXELS[i] * 4], hB = t[at + KNOT_TEXELS[i + 1] * 4];
        double s = (hB - hA) / Math.max(x1 - x0, 1e-3), s0 = s, s1 = s;
        if (i > 0) s0 = 0.5 * (s + (hA - t[at + KNOT_TEXELS[i - 1] * 4]) / Math.max(x0 - knotX(i - 1, far), 1e-3));
        if (i < KNOTS - 2) s1 = 0.5 * (s + (t[at + KNOT_TEXELS[i + 2] * 4] - hB) / Math.max(knotX(i + 2, far) - x1, 1e-3));
        return mix(s0, s1, f);
    }

    /** The smoke's extent along the path: behind the source the source's own width; its edges soft over σ_y. */
    static double window(float[] t, int at, double x, double sigY) {
        double from = t[at + 38], to = t[at + 39], e = Math.max(sigY, 1);
        double near = from > 0 ? smoothstep(from - e, from + e, x) : (x < 0 ? Math.exp(-x * x / (2 * sigY * sigY)) : 1);
        return near * (1 - smoothstep(to - e, to + e, x));
    }

    static double smoothstep(double a, double b, double x) {
        double u = Math.clamp((x - a) / (b - a), 0, 1);
        return u * u * (3 - 2 * u);
    }

    static double mix(double a, double b, double f) {
        return a + (b - a) * f;
    }

    static double sq(double v) {
        return v * v;
    }
}
