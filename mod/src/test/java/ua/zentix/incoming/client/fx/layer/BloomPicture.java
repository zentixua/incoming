package ua.zentix.incoming.client.fx.layer;

import static ua.zentix.incoming.client.fx.layer.FxBloom.*;

/** The glow's passes over a picture on the processor, with the same samples as the shaders {@code fx_bloom*}: what becomes of the light's energy, for {@link FxBloomTest}. */
final class BloomPicture {
    private BloomPicture() {}

    /** Film curve of the bake: shown linear light 0…1 for light x. */
    static double film(double x) {
        x = Math.max(0, x);
        return Math.min(1, x * (FA * x + FB) / (x * (FC * x + FD) + FE));
    }

    /** Halo curve: light x (white screen — 1) → share up to white; "screen" blending — addition of light before it. */
    static double curve(double x) {
        return -Math.expm1(-Math.max(0, x));
    }

    /** Pixels of a level: light of one channel by rows, width and height. */
    record Image(float[] v, int w, int h) {
        static Image of(int w, int h) {
            return new Image(new float[w * h], w, h);
        }

        float at(int x, int y) {
            return v[Math.max(0, Math.min(h - 1, y)) * w + Math.max(0, Math.min(w - 1, x))];
        }

        /** Sample with a linear filter and clamp-to-edge at point (x, y) in pixels (centre of pixel i — i + ½). */
        float sample(double x, double y) {
            double u = x - 0.5, t = y - 0.5;
            int i = (int) Math.floor(u), j = (int) Math.floor(t);
            double fu = u - i, ft = t - j;
            return (float) ((at(i, j) * (1 - fu) + at(i + 1, j) * fu) * (1 - ft) + (at(i, j + 1) * (1 - fu) + at(i + 1, j + 1) * fu) * ft);
        }

        double sum() {
            double s = 0;
            for (float f : v) s += f;
            return s;
        }
    }

    /**
     * Down ({@code fx_bloom_down}): pixel (x, y) of the level — point (2x + 1, 2y + 1) of the previous one, 13 samples.
     */
    static Image down(Image s) {
        Image o = Image.of((s.w + 1) / 2, (s.h + 1) / 2);
        for (int y = 0; y < o.h; y++) {
            for (int x = 0; x < o.w; x++) {
                double cx = 2 * x + 1, cy = 2 * y + 1;
                double e = s.sample(cx, cy);
                double corners = s.sample(cx - 2, cy + 2) + s.sample(cx + 2, cy + 2) + s.sample(cx - 2, cy - 2) + s.sample(cx + 2, cy - 2);
                double sides = s.sample(cx, cy + 2) + s.sample(cx - 2, cy) + s.sample(cx + 2, cy) + s.sample(cx, cy - 2);
                double inner = s.sample(cx - 1, cy + 1) + s.sample(cx + 1, cy + 1) + s.sample(cx - 1, cy - 1) + s.sample(cx + 1, cy - 1);
                o.v[y * o.w + x] = (float) (e * 0.125 + corners * 0.03125 + sides * 0.0625 + inner * 0.125);
            }
        }
        return o;
    }

    /** Up ({@code fx_bloom_up}): a 3×3 tent over the pixels of the finest level s into a level of size w×h. */
    static Image tent(Image s, int w, int h) {
        Image o = Image.of(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double cx = (x + 0.5) / 2, cy = (y + 0.5) / 2;
                double corners = s.sample(cx - 1, cy - 1) + s.sample(cx + 1, cy - 1) + s.sample(cx - 1, cy + 1) + s.sample(cx + 1, cy + 1);
                double sides = s.sample(cx, cy - 1) + s.sample(cx - 1, cy) + s.sample(cx + 1, cy) + s.sample(cx, cy + 1);
                o.v[y * w + x] = (float) ((corners + 2 * sides + 4 * s.sample(cx, cy)) / 16);
            }
        }
        return o;
    }

    /**
     * Light of the halo on the frame before the curve ({@code fx_bloom.fsh}: {@code light}) from the halo ({@link
     * #halo}) — with the output numbers that the pass sets ({@link #outputUniforms}); there is no glowing-object share
     * here.
     */
    static Image light(Image halo, int w, int h, int g) {
        float[] share = new float[1];
        outputUniforms((name, v) -> {
            if (name.equals("BloomStep")) share[0] = v[2];
        }, size(w, 1), size(h, 1), g, size(w, g), size(h, g), 0, 0);
        Image out = Image.of(w, h);
        for (int i = 0; i < out.v.length; i++) out.v[i] = halo.v[i] * share[0];
        return out;
    }

    /** Cubic B-spline over pixels m at point (x, y) in its pixels (centre of pixel i — i + ½), clamp-to-edge. */
    static double bspline(Image m, double x, double y) {
        double tx = x - 0.5, ty = y - 0.5;
        int ix = (int) Math.floor(tx), iy = (int) Math.floor(ty);
        double[] wx = basis(tx - ix), wy = basis(ty - iy);
        double sum = 0;
        for (int j = 0; j < 4; j++) {
            for (int i = 0; i < 4; i++) sum += wx[i] * wy[j] * m.at(ix - 1 + i, iy - 1 + j);
        }
        return sum;
    }

    /** Cubic B-spline weights of the four neighbours at fraction f. */
    static double[] basis(double f) {
        double f2 = f * f, f3 = f2 * f;
        return new double[]{(-f3 + 3 * f2 - 3 * f + 1) / 6, (3 * f3 - 6 * f2 + 4) / 6, (-3 * f3 + 3 * f2 + 3 * f + 1) / 6, f3 / 6};
    }

    /**
     * Halo over the whole frame w×h from the emission of the glow pass e at level g — light before the curve (without
     * the share {@link #SHARE}): descent in 13 samples down to {@link #last}, gathering of levels {@link #first} …
     * {@link #last} with equal weights in one pass with a B-spline (4 samples each), a tent up to half the frame, to
     * the frame — linearly; the same samples as the passes. The sum over the frame is the sum of emission in the
     * frame's pixels (energy is preserved).
     */
    static Image halo(Image e, int w, int h, int g) {
        int first = first(h), last = last(w, h), n = last - first + 1;
        float[] count = new float[1];
        gatherUniforms((name, v) -> count[0] = v[0], n);
        Image[] level = new Image[last + 1];
        level[g] = e;
        for (int k = g + 1; k <= last; k++) level[k] = down(level[k - 1]);
        Image f = level[first];
        Image gather = Image.of(f.w, f.h);
        for (int y = 0; y < f.h; y++) {
            for (int x = 0; x < f.w; x++) {
                double sum = 0;
                for (int k = first; k <= last; k++) {
                    double s2 = 1 << (k - first);
                    sum += bspline(level[k], (x + 0.5) / s2, (y + 0.5) / s2);
                }
                gather.v[y * f.w + x] = (float) (sum / count[0]);
            }
        }
        Image up = gather;
        for (int k = first - 1; k >= 1; k--) up = tent(up, size(w, k), size(h, k));
        Image out = Image.of(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) out.v[y * w + x] = up.sample((x + 0.5) / 2, (y + 0.5) / 2);
        }
        return out;
    }
}
