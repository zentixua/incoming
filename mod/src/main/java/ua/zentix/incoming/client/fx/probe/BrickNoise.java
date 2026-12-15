package ua.zentix.incoming.client.fx.probe;

import java.util.SplittableRandom;

/**
 * Detail noise of the world bricks ({@code docs/design/smoke-options.md} section 2, "Detail"): one tiling 128^3 RGBA8
 * volume of inverted Worley fBm (billows) packing four octaves for one fetch a sample (Nubis's packing): R at a wavelength
 * of 128 texels, G 64, B 16, A 4. The march reads it at a tile of 32 times the matter's own cell c, so the octaves' periods
 * are 32 c, 16 c, 4 c and c. The erosion's factor ({@link #factor}) keeps each eroded sample's transmittance over its path.
 * A strike's cap edge rides on B as the young cloud's domes (two per cap radius, {@link #capKeep}). Minecraft-free.
 */
public final class BrickNoise {
    private BrickNoise() {}

    public static final int N = 128;
    /** Channel wavelengths in texels (R, G, B, A). */
    static final int[] WAVE = {128, 64, 16, 4};
    /** Octave weights (coarse to fine). */
    public static final double[] OCTAVE = {0.25, 0.3, 0.3, 0.15};
    /** Erosion strength: cut = ERODE (1 - fbm). */
    public static final double ERODE = 0.7;
    /**
     * Contrast of the summed octaves about 0.5 (march.fsh NOISE_CONTRAST): four octaves summed span only 0.39-0.62 (5-95 %),
     * so the cut held to 0.27-0.43 of the density share, erased every puff's tail below it and kept every core above it
     * whole: a hard silhouette on one smooth isoline and a flat interior. Stretched, 5-95 % span about 0.05-0.95.
     */
    public static final double CONTRAST = 3.9;
    /**
     * Factor table: density share v in [0, 1] by KEEP_V, octave spread in [0, 1] by KEEP_S, the sample's smooth optical
     * depth tau = TAU0 2^i by KEEP_T.
     */
    public static final int KEEP_V = 64, KEEP_S = 9, KEEP_T = 16;
    public static final double TAU0 = 0.004;
    /** The factor's ceiling: past it a sample's holes pass more light than its smooth matter would, whatever the rest. */
    public static final double FACTOR_MAX = 16;

    /** The volume, RGBA interleaved, x fastest. Deterministic. */
    public static byte[] volume() {
        byte[] out = new byte[N * N * N * 4];
        for (int c = 0; c < 4; c++) {
            float[] v = worleyFbm(WAVE[c], 11 + 12L * c);
            for (int i = 0; i < N * N * N; i++) out[4 * i + c] = (byte) Math.round(Math.clamp(v[i], 0, 1) * 255);
        }
        return out;
    }

    /** Inverted Worley F1 fBm of three octaves (wavelength w, w/2, w/4 texels), normalised to 0..1 over the volume. */
    static float[] worleyFbm(int w, long seed) {
        float[] a = worley(w, seed), b = worley(Math.max(2, w / 2), seed + 1), c = worley(Math.max(2, w / 4), seed + 2);
        float[] v = new float[a.length];
        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
        for (int i = 0; i < v.length; i++) {
            v[i] = 0.625f * a[i] + 0.25f * b[i] + 0.125f * c[i];
            lo = Math.min(lo, v[i]);
            hi = Math.max(hi, v[i]);
        }
        for (int i = 0; i < v.length; i++) v[i] = (v[i] - lo) / (hi - lo);
        return v;
    }

    /** Inverted Worley F1, one feature point per cell of w texels, tiling over N. */
    static float[] worley(int w, long seed) {
        int cells = N / w;
        float[] pts = new float[cells * cells * cells * 3];
        SplittableRandom rnd = new SplittableRandom(seed);
        for (int i = 0; i < pts.length; i++) pts[i] = (float) rnd.nextDouble();
        float[] out = new float[N * N * N];
        for (int z = 0; z < N; z++)
            for (int y = 0; y < N; y++)
                for (int x = 0; x < N; x++) {
                    float px = (x + 0.5f) / w, py = (y + 0.5f) / w, pz = (z + 0.5f) / w;
                    int cx = (int) px, cy = (int) py, cz = (int) pz;
                    float best = Float.MAX_VALUE;
                    for (int dz = -1; dz <= 1; dz++)
                        for (int dy = -1; dy <= 1; dy++)
                            for (int dx = -1; dx <= 1; dx++) {
                                int ix = cx + dx, iy = cy + dy, iz = cz + dz;
                                int wx = Math.floorMod(ix, cells), wy = Math.floorMod(iy, cells), wz = Math.floorMod(iz, cells);
                                int o = ((wz * cells + wy) * cells + wx) * 3;
                                float fx = ix + pts[o] - px, fy = iy + pts[o + 1] - py, fz = iz + pts[o + 2] - pz;
                                best = Math.min(best, fx * fx + fy * fy + fz * fz);
                            }
                    out[(z * N + y) * N + x] = 1 - (float) Math.min(1, Math.sqrt(best));
                }
        return out;
    }

    /** The fbm of the four octaves at independent places ({@code samples} of them, deterministic), 0..1. */
    static double[] fbmSamples(byte[] vol, int samples) {
        double[] fbm = new double[samples];
        SplittableRandom rnd = new SplittableRandom(5);
        double sum = 0;
        for (double a : OCTAVE) sum += a;
        for (int i = 0; i < samples; i++) {
            double f = 0;
            for (int k = 0; k < 4; k++) f += OCTAVE[k] * ((vol[4 * rnd.nextInt(N * N * N) + k] & 0xFF) / 255.0);
            fbm[i] = f / sum;
        }
        return fbm;
    }

    /** The fbm as the march takes it: octave spread s and {@link #CONTRAST} about 0.5, clamped to 0..1. */
    static double spread(double f, double s) {
        return Math.clamp(0.5 + s * CONTRAST * (f - 0.5), 0, 1);
    }

    /**
     * Half width of the erosion's soft edge in density share ({@code march.fsh} NOISE_SOFT). A hard cut (Schneider's remap)
     * left a thin edge a few survivors, which the factor made up to 16 times denser: dark beads under a 30 s cap. Soft, the
     * edge keeps its places at a modulated density and the factor at a tenth of the peak is 10.7. At 0.2 a rising cloud at
     * 25 m still drew salt-and-pepper grain over its edges in its first seconds (blind review); 0.35 takes a quarter to a
     * third of that fine contrast away (2-4 s, unchanged later), at the same shapes. The grain is the erosion's, not the
     * march's sampling: a longer history, a 3 x 3 tent on the march and an earlier octave fade left it unchanged.
     */
    public static final double SOFT = 0.35;

    /** The eroded share of matter at density share v and fbm f (spread applied): smoothstep(cut - SOFT, cut + SOFT, v). */
    static double eroded(double v, double f) {
        double cut = ERODE * (1 - f);
        double t = Math.clamp((v - cut + SOFT) / (2 * SOFT), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /**
     * The erosion's factor K on the eroded share x ({@link #eroded}, the soft cut of the density share): a sample of smooth
     * optical depth tau eroded to tau K x passes, on the mean over the noise, the light the smooth sample passes:
     * mean exp(-tau K x) = exp(-tau). At small tau K is 1 / mean x (the mean extinction kept); at larger tau K grows, since
     * speckled matter of the same mean extinction passes more light (Jensen). Capped at {@link #FACTOR_MAX}. Indexed [(t KEEP_S + s) KEEP_V + v].
     */
    public static float[] factor(byte[] vol) {
        double[] fbm = fbmSamples(vol, 4096);
        int bins = 128;
        float[] t = new float[KEEP_V * KEEP_S * KEEP_T];
        double[] x = new double[bins], w = new double[bins];
        for (int si = 0; si < KEEP_S; si++) {
            double s = si / (double) (KEEP_S - 1);
            // the spread fbm's histogram: a hundred bins stand for the 4096 samples
            java.util.Arrays.fill(w, 0);
            for (double f : fbm) w[Math.clamp((int) (spread(f, s) * bins), 0, bins - 1)] += 1.0 / fbm.length;
            for (int vi = 0; vi < KEEP_V; vi++) {
                double v = Math.max(1e-3, (vi + 0.5) / KEEP_V);
                for (int b = 0; b < bins; b++) x[b] = eroded(v, (b + 0.5) / bins);
                for (int ti = 0; ti < KEEP_T; ti++) t[(ti * KEEP_S + si) * KEEP_V + vi] = (float) solve(x, w, TAU0 * Math.pow(2, ti));
            }
        }
        return t;
    }

    /** K with mean exp(-tau K x) = exp(-tau) over the histogram (x, w), at most {@link #FACTOR_MAX}. */
    static double solve(double[] x, double[] w, double tau) {
        double goal = Math.exp(-tau), lo = 0, hi = FACTOR_MAX;
        if (passed(x, w, tau * hi) > goal) return FACTOR_MAX;
        for (int it = 0; it < 40; it++) {
            double mid = 0.5 * (lo + hi);
            if (passed(x, w, tau * mid) > goal) lo = mid;
            else hi = mid;
        }
        return 0.5 * (lo + hi);
    }

    /** Mean transmittance exp(-a x) over the histogram. */
    static double passed(double[] x, double[] w, double a) {
        double m = 0;
        for (int b = 0; b < x.length; b++) if (w[b] > 0) m += w[b] * Math.exp(-a * x[b]);
        return m;
    }

    /**
     * The young cloud's dome noise on the cap edge from channel B ({@code splat.csh} capLobes: a tap and a half-weight
     * octave at twice the frequency, centred), sampled at independent places for {@link ProbeMath#capKeep(double[], double)}.
     */
    public static double[] lobes(byte[] vol) {
        int samples = 4096;
        double[] v = new double[samples];
        java.util.Random r = new java.util.Random(11);
        for (int i = 0; i < samples; i++) {
            double x = r.nextDouble() * N, y = r.nextDouble() * N, z = r.nextDouble() * N;
            v[i] = trilinear(vol, 2, x, y, z) - 0.5 + 0.5 * (trilinear(vol, 2, 2 * x + 0.41 * N, 2 * y + 0.17 * N, 2 * z + 0.83 * N) - 0.5);
        }
        return v;
    }

    /** The cap edge's mean keep over the dome noise at torus share {@code torus}. */
    public static double capKeep(byte[] vol, double torus) {
        return ProbeMath.capKeep(lobes(vol), torus);
    }

    /** Channel {@code ch} of the volume at texel coordinates (x, y, z), GL trilinear with wrap. */
    static double trilinear(byte[] t, int ch, double x, double y, double z) {
        x -= 0.5;
        y -= 0.5;
        z -= 0.5;
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        double fx = x - ix, fy = y - iy, fz = z - iz, v = 0;
        for (int c = 0; c < 8; c++) {
            int dx = c & 1, dy = (c >> 1) & 1, dz = (c >> 2) & 1;
            double wgt = (dx == 0 ? 1 - fx : fx) * (dy == 0 ? 1 - fy : fy) * (dz == 0 ? 1 - fz : fz);
            int i = (Math.floorMod(iz + dz, N) * N + Math.floorMod(iy + dy, N)) * N + Math.floorMod(ix + dx, N);
            v += wgt * (t[4 * i + ch] & 0xFF) / 255.0;
        }
        return v;
    }
}
