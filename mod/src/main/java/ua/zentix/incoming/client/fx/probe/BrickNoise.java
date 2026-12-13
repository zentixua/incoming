package ua.zentix.incoming.client.fx.probe;

import java.util.SplittableRandom;

/**
 * Detail noise of the world bricks ({@code docs/design/smoke-options.md} section 2, "Detail"): one tiling 128^3 RG8 volume
 * of inverted Worley fBm (billows), R at a wavelength of 32 texels, G at 8. The march reads it twice, at tiles of 4 times
 * the two coarser octave periods, so four octaves of periods 64 c, 16 c, 4 c and c ride with the matter's own cell c; the
 * erosion's mean keep over the noise ({@link #keep}) keeps each eroded sample's extinction. Minecraft-free.
 */
public final class BrickNoise {
    private BrickNoise() {}

    public static final int N = 128;
    /** Octave weights (coarse to fine). */
    public static final double[] OCTAVE = {0.25, 0.3, 0.3, 0.15};
    /** Erosion strength: cut = ERODE (1 - fbm). */
    public static final double ERODE = 0.7;
    /** Keep table size: density v in [0, 1] by KEEP_V, octave spread in [0, 1] by KEEP_S. */
    public static final int KEEP_V = 64, KEEP_S = 9;

    /** The volume, R and G interleaved, x fastest. Deterministic. */
    public static byte[] volume() {
        byte[] out = new byte[N * N * N * 2];
        float[] r = worleyFbm(32, 11), g = worleyFbm(8, 23);
        for (int i = 0; i < N * N * N; i++) {
            out[2 * i] = (byte) Math.round(Math.clamp(r[i], 0, 1) * 255);
            out[2 * i + 1] = (byte) Math.round(Math.clamp(g[i], 0, 1) * 255);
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

    /**
     * Mean keep of the erosion: for density share v (row) and octave spread s (column, the share of the octaves' amplitude
     * the footprint resolves), the mean over the noise of e(v, fbm) / v, e = clamp((v - cut) / (1 - cut)), cut = ERODE (1 -
     * (0.5 + s (fbm - 0.5))), fbm the four octaves from independent places. The march divides by it.
     */
    public static float[] keep(byte[] vol) {
        int samples = 4096;
        double[] fbm = new double[samples];
        SplittableRandom rnd = new SplittableRandom(5);
        double sum = 0;
        for (double a : OCTAVE) sum += a;
        for (int i = 0; i < samples; i++) {
            double f = 0;
            for (int k = 0; k < 4; k++) {
                int idx = rnd.nextInt(N * N * N);
                f += OCTAVE[k] * ((vol[2 * idx + (k & 1)] & 0xFF) / 255.0);
            }
            fbm[i] = f / sum;
        }
        float[] t = new float[KEEP_V * KEEP_S];
        for (int si = 0; si < KEEP_S; si++) {
            double s = si / (double) (KEEP_S - 1);
            for (int vi = 0; vi < KEEP_V; vi++) {
                double v = Math.max(1e-3, (vi + 0.5) / KEEP_V), m = 0;
                for (double f : fbm) {
                    double cut = ERODE * (1 - (0.5 + s * (f - 0.5)));
                    m += Math.clamp((v - cut) / (1 - cut), 0, 1) / v;
                }
                t[si * KEEP_V + vi] = (float) Math.max(m / samples, 1e-3);
            }
        }
        return t;
    }
}
