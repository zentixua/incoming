package ua.zentix.scene.light;

import java.util.Arrays;
import ua.zentix.matter.MatterPicture;

/**
 * The far air of a finished picture, read from the picture itself: its light by the way it is seen (the lowest of the sky, just over the land), and how thick it is (how fast the land gives way to that
 * light with distance). A shader pack tells neither. What was read is kept by the way in the world, not in the frame, so turning the eye or a hill before the horizon changes nothing;
 * a way never seen takes the nearest known ones'. Pure: {@link PackAir} brings the frame.
 */
final class FarAir {
    static final int WAYS = MatterPicture.WAYS;
    /** Sky is asked between these heights over the level, degrees: under the first it is what a pack paints below the world, over the second no horizon. */
    static final double LOWEST = -2, HIGHEST = 14, BAND = 3;
    /** Nearer the sun or the moon than this, degrees, is their light and not the air's. */
    static final double DISC = 8;
    /** A look less good than this share of the one remembered is left. */
    static final double WORSE = .85;
    /** Seconds in which a reading and what is shown go over to the new; in which the thickness does; in which what was read from under a clear edge gives way to a worse look. */
    static final double SOON = .4, SLOW = 3, FORGETS = 240;
    /** Of the thickness, for our own: how much the land's own light and dark may pass for air: .15 of its brightness, against air up to some three times ours either way (est.), and the least and most it is believed. Over three times
     * what is read is the clouds' shadows on the land: Photon's one air read 5 to 12 times ours, by where the eye stood, and dust in it was whiter than the hills beside; BSL's reads 3. */
    static final double DOUBT = .003, THIN = .3, THICK = 3;
    /** Halves of an octave of distance the land is sorted by, from {@link #NEAR} m on, and the share of the farthest land beyond which a pack may hide the world's end in fog that is no air. */
    static final int STEPS = 18;
    static final double NEAR = 32, EDGE = .5;

    /** By the way, in shares of the open sky's light then: what was read, how good the look was, and what is shown. */
    private final double[] read = new double[3 * WAYS], known = new double[WAYS], shown = new double[3 * WAYS];
    private boolean begun;
    private double sxx, sxy, far, thick = 1;

    // one frame's
    private final float[][] sky = new float[WAYS][4 * 64];
    private final int[] skies = new int[WAYS];
    private final int[] lands = new int[STEPS];
    private final double[][] land = new double[STEPS][4];
    private double sunX, sunY, sunZ;

    void reset() { Arrays.fill(known, 0); Arrays.fill(read, 0); begun = false; sxx = sxy = far = 0; thick = 1; }

    /** A frame begins; the sun, and the moon opposite it. */
    void begin(double x, double y, double z) {
        sunX = x; sunY = y; sunZ = z; Arrays.fill(skies, 0); Arrays.fill(lands, 0); for (double[] l : land) Arrays.fill(l, 0);
    }

    /** One place of it: its direction (unit), distance, m (over 1e6: sky), linear light, and the depth of our own air up to it. */
    void add(double x, double y, double z, double distance, float r, float g, float b, double depth) {
        int w = Math.round(MatterPicture.way((float) x, (float) z)) % WAYS;
        if (distance > 1e6) {
            double up = Math.toDegrees(Math.asin(Math.clamp(y, -1, 1)));
            if (up < LOWEST || up > HIGHEST + BAND || Math.abs(x * sunX + y * sunY + z * sunZ) > Math.cos(Math.toRadians(DISC))) return;
            float[] s = sky[w]; int n = skies[w]++; if (4 * n + 4 > s.length) sky[w] = s = Arrays.copyOf(s, 2 * s.length);
            s[4 * n] = (float) up; s[4 * n + 1] = r; s[4 * n + 2] = g; s[4 * n + 3] = b; return;
        }
        if (distance < NEAR || known[w] < .1) return;
        int k = (int) (2 * Math.log(distance / NEAR) / Math.log(2)); if (k >= STEPS) return;
        double air = luma(read[3 * w], read[3 * w + 1], read[3 * w + 2]); if (!(air > 1e-6)) return;
        lands[k]++; land[k][0] += 1 - luma(r, g, b) / (air * bright); land[k][1] += depth; land[k][2] += distance;
    }

    private double bright = 1;

    /** All of the frame is told. {@code light}: of the open sky then, which every reading is a share of; {@code seconds} since the last. */
    void end(double light, double seconds) {
        thickness(seconds);
        bright = light;
        for (int w = 0; w < WAYS; w++) {
            known[w] *= Math.exp(-seconds / FORGETS); int n = skies[w]; if (n < 4) continue;
            float[] s = sky[w], ups = new float[n]; for (int i = 0; i < n; i++) ups[i] = s[4 * i];
            Arrays.sort(ups); double low = ups[n / 20]; int m = 0; long[] in = new long[n];
            for (int i = 0; i < n; i++) if (s[4 * i] >= low && s[4 * i] <= low + BAND) in[m++] = (long) Float.floatToIntBits(luma(s, i)) << 32 | i;
            // a cloud, a star or a drop of rain is not the air: the middle half by brightness
            Arrays.sort(in, 0, m); double[] c = new double[3]; int from = m / 4, to = Math.max(m - m / 4, from + 1);
            for (int i = from; i < to; i++) for (int k = 0; k < 3; k++) c[k] += s[4 * (int) in[i] + 1 + k] / (double) (to - from) / light;
            double good = Math.min(m / 16., 1) * (1 - smooth(0, HIGHEST / 2, low));
            // over a hill stands the sky and not the horizon, darker by a tenth at 2 degrees: while a better look is remembered a worse one is not asked
            if (good < .02 || good < WORSE * known[w]) continue;
            double a = known[w] < .02 ? 1 : 1 - Math.exp(-seconds / SOON);
            for (int k = 0; k < 3; k++) read[3 * w + k] += (c[k] - read[3 * w + k]) * a;
            known[w] = Math.max(known[w], good);
        }
    }

    /** The land is darker than the air before it by a share that falls with the air's depth: how fast, against our own air. Where nothing tells, what was known stays. */
    private void thickness(double seconds) {
        double old = Math.exp(-seconds / FORGETS); sxx *= old; sxy *= old; seconds = Math.min(seconds, .25);      // after a gap one frame tells no more than any other
        double most = 0; for (int k = 0; k < STEPS; k++) if (lands[k] >= 8) most = land[k][2] / lands[k];
        far = Math.max(far * old, most);
        double w = 0, x = 0, y = 0, xx = 0, xy = 0;
        for (int k = 0; k < STEPS; k++) {
            int n = lands[k]; if (n < 12 || land[k][2] / n > EDGE * far) continue;
            double dark = land[k][0] / n, depth = land[k][1] / n; if (dark < .05) continue;      // white land, or all of it gone in the air
            double q = Math.min(n / 100., 1), l = -Math.log(dark); w += q; x += q * depth; y += q * l; xx += q * depth * depth; xy += q * depth * l;
        }
        if (w <= 0) return;
        double vx = Math.max(xx - x * x / w, 0), vy = xy - x * y / w, a = 1 - Math.exp(-seconds / SLOW * Math.min(vx / DOUBT, 1));
        sxx += (vx - sxx) * a; sxy += (vy - sxy) * a;
    }

    /** So long after the last matter was seen nobody remembers its air: the new is taken at once, s. */
    static final double GAP = 2;

    /** What is shown goes on by {@code seconds}. {@code own}: our own far air, linear, for as long as nothing is known. */
    void go(float[] own, double light, double seconds) {
        boolean anew = !begun || seconds > GAP; double a = begun && anew ? 1 : 1 - Math.exp(-seconds / SOON), all = 0; for (double k : known) all += k;
        for (int w = 0; w < WAYS; w++) {
            double sum = 1e-5; double[] c = {own[0] / light * sum, own[1] / light * sum, own[2] / light * sum};
            if (all > 0) for (int o = 0; o < WAYS; o++) {
                int by = Math.min(Math.abs(o - w), WAYS - Math.abs(o - w)); double q = known[o] * known[o] * (by == 0 ? 1 : .06 / Math.pow(by, 4));
                sum += q; for (int k = 0; k < 3; k++) c[k] += q * read[3 * o + k];
            }
            for (int k = 0; k < 3; k++) { double to = c[k] / sum, now = begun ? shown[3 * w + k] : own[k] / light; shown[3 * w + k] = now + (to - now) * a; }
        }
        boolean begun_ = begun; begun = true; double to = Math.clamp((sxy + DOUBT) / (sxx + DOUBT), THIN, THICK); thick += (to - thick) * (begun_ && anew ? 1 : 1 - Math.exp(-seconds / SLOW));
    }

    /** The light of the far air, linear: its mean into {@code mean}, and what each way is more or less ({@code MatterPicture.View.round}). */
    float[] light(double light, float[] mean) {
        float[] by = new float[3 * WAYS]; Arrays.fill(mean, 0); for (int i = 0; i < by.length; i++) { by[i] = (float) (shown[i] * light); mean[i % 3] += by[i] / WAYS; }
        for (int i = 0; i < by.length; i++) by[i] -= mean[i % 3];
        return by;
    }

    /** How many times thicker than ours the air is. */
    double thick() { return thick; }

    String describe() {
        StringBuilder s = new StringBuilder(String.format(java.util.Locale.ROOT, "air x%.2f by %.3f, land to %.0f m; known", thick, sxx, far));
        for (double k : known) s.append(String.format(java.util.Locale.ROOT, " %.1f", k));
        s.append("; land m:dark:depth:n"); for (int k = 0; k < STEPS; k++) if (lands[k] > 0) s.append(String.format(java.util.Locale.ROOT, " %.0f:%.3f:%.3f:%d", land[k][2] / lands[k], land[k][0] / lands[k], land[k][1] / lands[k], lands[k]));
        return s.toString();
    }

    private static double smooth(double from, double to, double x) { double t = Math.clamp((x - from) / (to - from), 0, 1); return t * t * (3 - 2 * t); }
    private static float luma(float[] s, int i) { return (float) luma(s[4 * i + 1], s[4 * i + 2], s[4 * i + 3]); }
    static double luma(double r, double g, double b) { return .2126 * r + .7152 * g + .0722 * b; }
}
