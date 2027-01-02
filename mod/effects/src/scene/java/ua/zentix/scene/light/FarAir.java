package ua.zentix.scene.light;

import java.util.Arrays;
import ua.zentix.base.api.Curves;
import ua.zentix.matter.MatterPicture;

/**
 * The light of the far air of a finished picture, read from the picture itself by the way it is seen: that of the lowest sky, just over the land. A shader pack does not tell it. How thick the air is
 * stays ours: the picture tells of that over the land alone, and unsteadily. What was read is kept by the way in the world, not in the frame, so turning the eye or a hill before the horizon changes nothing;
 * a way never seen takes the nearest known ones'. Pure: {@link PackAir} brings the frame.
 */
final class FarAir {
    static final int WAYS = MatterPicture.WAYS;
    /** Sky is asked between these heights over the level, degrees: under the first it is what a pack paints below the world, over the second no horizon. */
    static final double LOWEST = -2, HIGHEST = 14, BAND = 3;
    /** Nearer the sun or the moon than this, degrees, is their light and not the air's. */
    static final double DISC = 8;
    /** What was read is a share of the open sky's light, and a horizon at dawn or in rain is no such share of a noon's: by a change of that light of this much (natural logarithm) it is forgotten as by {@link #FORGETS}. */
    static final double TURNS = .25;
    /** A look less good than this share of the one remembered is left. */
    static final double WORSE = .85;
    /** Seconds in which a reading and what is shown go over to the new; in which what was read from under a clear edge gives way to a worse look. */
    static final double SOON = .4, FORGETS = 240;

    /** By the way, in shares of the open sky's light then: what was read, how good the look was, and what is shown. */
    private final double[] read = new double[3 * WAYS], known = new double[WAYS], shown = new double[3 * WAYS];
    private boolean begun;
    private double lit;

    // one frame's
    private final float[][] sky = new float[WAYS][4 * 64];
    private final int[] skies = new int[WAYS];
    private double sunX, sunY, sunZ;

    void reset() { Arrays.fill(known, 0); Arrays.fill(read, 0); begun = false; lit = 0; }

    /** A frame begins; the sun, and the moon opposite it. */
    void begin(double x, double y, double z) {
        sunX = x; sunY = y; sunZ = z; Arrays.fill(skies, 0);
    }

    /** One place of its sky: the direction (unit) and linear light. */
    void add(double x, double y, double z, float r, float g, float b) {
        double up = Math.toDegrees(Math.asin(Math.clamp(y, -1, 1)));
        // a direction that is no number passes every comparison turned round: one such place, once, and nothing read was ever shown again
        if (!(up >= LOWEST && up <= HIGHEST + BAND) || Math.abs(x * sunX + y * sunY + z * sunZ) > Math.cos(Math.toRadians(DISC))) return;
        int w = Math.round(MatterPicture.way((float) x, (float) z)) % WAYS, n = skies[w]++; float[] s = sky[w]; if (4 * n + 4 > s.length) sky[w] = s = Arrays.copyOf(s, 2 * s.length);
        s[4 * n] = (float) up; s[4 * n + 1] = r; s[4 * n + 2] = g; s[4 * n + 3] = b;
    }

    /** All of the frame is told. {@code light}: of the open sky then, which every reading is a share of; {@code seconds} since the last. */
    void end(double light, double seconds) {
        for (int w = 0; w < WAYS; w++) {
            // whatever spoilt it, it is read anew and not for ever
            if (!Double.isFinite(known[w] + read[3 * w] + read[3 * w + 1] + read[3 * w + 2])) { known[w] = 0; Arrays.fill(read, 3 * w, 3 * w + 3, 0); }
            known[w] *= Math.exp(-seconds / FORGETS); int n = skies[w]; if (n < 4) continue;
            float[] s = sky[w], ups = new float[n]; for (int i = 0; i < n; i++) ups[i] = s[4 * i];
            Arrays.sort(ups); double low = ups[n / 20]; int m = 0; long[] in = new long[n];
            for (int i = 0; i < n; i++) if (s[4 * i] >= low && s[4 * i] <= low + BAND) in[m++] = (long) Float.floatToIntBits(luma(s, i)) << 32 | i;
            // a cloud, a star or a drop of rain is not the air: the middle half by brightness
            Arrays.sort(in, 0, m); double[] c = new double[3]; int from = m / 4, to = Math.max(m - m / 4, from + 1);
            for (int i = from; i < to; i++) for (int k = 0; k < 3; k++) c[k] += s[4 * (int) in[i] + 1 + k] / (double) (to - from) / light;
            double good = Math.min(m / 16., 1) * (1 - Curves.smooth(0, HIGHEST / 2, low));
            // over a hill stands the sky and not the horizon, darker by a tenth at 2 degrees: while a better look is remembered a worse one is not asked
            if (!(good >= .02 && good >= WORSE * known[w])) continue;
            double a = known[w] < .02 ? 1 : 1 - Math.exp(-seconds / SOON);
            for (int k = 0; k < 3; k++) read[3 * w + k] += (c[k] - read[3 * w + k]) * a;
            known[w] = Math.max(known[w], good);
        }
    }

    /** So long after the last matter was seen nobody remembers its air: the new is taken at once, s. */
    static final double GAP = 2;

    /** What is shown goes on by {@code seconds}. {@code own}: our own far air, linear, for as long as nothing is known. */
    void go(float[] own, double light, double seconds) {
        boolean anew = !begun || seconds > GAP; if (lit > 0) { double keeps = Math.exp(-Math.abs(Math.log(light / lit)) / TURNS); for (int w = 0; w < WAYS; w++) known[w] *= keeps; } lit = light;
        double a = begun && anew ? 1 : 1 - Math.exp(-seconds / SOON), all = 0; for (double k : known) all += k;
        for (int w = 0; w < WAYS; w++) {
            double sum = 1e-9; double[] c = {own[0] / light * sum, own[1] / light * sum, own[2] / light * sum};
            if (all > 0) for (int o = 0; o < WAYS; o++) {
                int by = Math.min(Math.abs(o - w), WAYS - Math.abs(o - w)); double q = known[o] * known[o] * (by == 0 ? 1 : .06 / Math.pow(by, 4));
                sum += q; for (int k = 0; k < 3; k++) c[k] += q * read[3 * o + k];
            }
            for (int k = 0; k < 3; k++) { double to = c[k] / sum, now = begun ? shown[3 * w + k] : own[k] / light; shown[3 * w + k] = now + (to - now) * a; }
        }
        begun = true;
    }

    /** The light of the far air, linear: its mean into {@code mean}, and what each way is more or less ({@code MatterPicture.View.round}). */
    float[] light(double light, float[] mean) {
        float[] by = new float[3 * WAYS]; Arrays.fill(mean, 0); for (int i = 0; i < by.length; i++) { by[i] = (float) (shown[i] * light); mean[i % 3] += by[i] / WAYS; }
        for (int i = 0; i < by.length; i++) by[i] -= mean[i % 3];
        return by;
    }

    String describe() {
        StringBuilder s = new StringBuilder("known");
        for (double k : known) s.append(String.format(java.util.Locale.ROOT, " %.1f", k));
        return s.toString();
    }

    /**
     * Which way a place of the frame is seen, of length 1. {@code rays}: from the screen back to the camera. From one point of the way to another: the far plane, where an LOD mod pushes it out, is no number, and the sway of a walk moves the eye off the
     * camera, so that a near point seen from the camera lies elsewhere.
     */
    static org.joml.Vector3f way(org.joml.Matrix4f rays, float x, float y, org.joml.Vector3f into) {
        float fromX = rays.transformProject(into.set(x, y, -1)).x, fromY = into.y, fromZ = into.z; return rays.transformProject(into.set(x, y, 0)).sub(fromX, fromY, fromZ).normalize();
    }

    private static float luma(float[] s, int i) { return (float) luma(s[4 * i + 1], s[4 * i + 2], s[4 * i + 3]); }
    static double luma(double r, double g, double b) { return .2126 * r + .7152 * g + .0722 * b; }
}
