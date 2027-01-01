package ua.zentix.scene.light;

import java.util.Arrays;
import ua.zentix.base.api.Curves;
import ua.zentix.matter.MatterPicture;

/**
 * The far air of a finished picture, read from the picture itself, for a shader pack tells none of it: its light by the way it is seen, that of the lowest sky, just over the land; and how thick it is, by how
 * fast the land gives way to that light with distance. What was read is kept by the way in the world, not in the frame, so turning the eye or a hill before the horizon changes nothing;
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

    /**
     * The heights in which a pack's air may thin to a third, m; that which the land agrees with best is taken. Photon's has half of itself 30 m higher by day and 7 m in the evening, Complementary's ends 90 m up: the foot of a far column sinks into such air, and a cloud kilometres high
     * stands over it. By one even air hills read a third of what the plain before them does.
     */
    static final double[] LOWS = {12, 25, 45, 90, 180, 600};
    /**
     * Of the land at one distance the darkest part so large tells: shadows and dark blocks show the air before them best (after the dark channel of He, Sun and Tang 2009), while by the land's mean brightness, which goes up and down by half with the
     * clouds' shadows, one and the same air read 5 to 12 times ours. Every colour for itself, and then their mean: an evening's low haze is red, and by blue alone half of it was missed.
     */
    static final double DARK = .3;
    /** Land is sorted by halves of an octave of the air before it from {@link #NEAR} m on; what is farther than this share of the farthest may be hidden by the fog that closes a pack's world. */
    static final int STEPS = 18;
    static final double NEAR = 32, EDGE = .6;
    /** Less of its dark than this is none; and land that has none nearer than so many m never had any. */
    private static final double LEAST = .04, NEARS = 300;
    /** So far apart, m, the land has to be seen to tell of its air; nearer together it tells of itself, and our own air counts for as much. */
    static final double APART = 150;
    /** The air is never believed thicker than this, 1/m: sight of a kilometre. Seconds in which its thickness goes over. */
    static final double MOST = 3.9e-3, SLOW = 3;

    /** Land at one distance is parted by how high it stands against the eye, m. */
    private static final double[] BANDS = {-45, -15, 15, 60};
    private static final int BINS = STEPS * (BANDS.length + 1);

    /** By each of {@link #LOWS}, for air at the level of the sea: mean squares and products, off their means, of the air before the land and of what the land lost in it. */
    private final double[] sxx = new double[LOWS.length], sxy = new double[LOWS.length], syy = new double[LOWS.length];
    private double thick, high, far, eye;
    /** Of {@link #LOWS}; over a plain, where every one fits, that of 90 m. */
    private int law = PLAIN;
    private static final int PLAIN = 3;
    private final float[][] land = new float[3 * BINS][64];
    private final int[] lands = new int[BINS];
    private final double[] landOff = new double[BINS], landUp = new double[BINS];

    /** By the way, in shares of the open sky's light then: what was read, how good the look was, and what is shown. */
    private final double[] read = new double[3 * WAYS], known = new double[WAYS], shown = new double[3 * WAYS];
    private boolean begun;
    private double lit;

    // one frame's
    private final float[][] sky = new float[WAYS][4 * 64];
    private final int[] skies = new int[WAYS];
    private double sunX, sunY, sunZ;

    boolean begun() { return begun; }

    void reset() { Arrays.fill(known, 0); Arrays.fill(read, 0); begun = false; lit = 0; Arrays.fill(sxx, 0); Arrays.fill(sxy, 0); Arrays.fill(syy, 0); thick = high = far = 0; law = PLAIN; }

    /** A frame begins; the sun, and the moon opposite it; the eye's height over the sea, m. */
    void begin(double x, double y, double z, double up) {
        eye = up;
        sunX = x; sunY = y; sunZ = z; Arrays.fill(skies, 0); Arrays.fill(lands, 0); Arrays.fill(landOff, 0); Arrays.fill(landUp, 0);
    }

    /** One place of its sky: the direction (unit) and linear light. */
    void add(double x, double y, double z, float r, float g, float b) {
        double up = Math.toDegrees(Math.asin(Math.clamp(y, -1, 1)));
        if (up < LOWEST || up > HIGHEST + BAND || Math.abs(x * sunX + y * sunY + z * sunZ) > Math.cos(Math.toRadians(DISC))) return;
        int w = Math.round(MatterPicture.way((float) x, (float) z)) % WAYS, n = skies[w]++; float[] s = sky[w]; if (4 * n + 4 > s.length) sky[w] = s = Arrays.copyOf(s, 2 * s.length);
        s[4 * n] = (float) up; s[4 * n + 1] = r; s[4 * n + 2] = g; s[4 * n + 3] = b;
    }

    /** One place of its land, {@code off} m away. {@code light}: of the open sky then. */
    void land(double x, double y, double z, double off, float r, float g, float b, double light) {
        int w = Math.round(MatterPicture.way((float) x, (float) z)) % WAYS; if (known[w] < .1 || off < NEAR) return;
        int k = (int) (2 * Math.log(off / NEAR) / Math.log(2)); if (k >= STEPS) return;
        int band = 0; while (band < BANDS.length && y * off > BANDS[band]) band++; k = k * (BANDS.length + 1) + band;
        int n = lands[k]++; float[] seen = {r, g, b};
        for (int c = 0; c < 3; c++) { int at = 3 * k + c; if (n >= land[at].length) land[at] = Arrays.copyOf(land[at], 2 * n); land[at][n] = (float) (1 - seen[c] / (read[3 * w + c] * light)); }
        landOff[k] += off; landUp[k] += y * off;
    }

    /** Mean of an air that thins to a third in a height of 1, on a way that rises by {@code u}: {@code along} of the shaders. */
    static double along(double u) { return Math.abs(u) < 1e-4 ? 1 : (1 - Math.exp(-Math.max(u, -20))) / Math.max(u, -20); }

    /** The land is darker than the air before it by a share that falls with that air: how fast, by each height the air may have. */
    private void thickness(double seconds) {
        far *= Math.exp(-seconds / FORGETS); for (int k = 0; k < BINS; k++) if (lands[k] >= 8) far = Math.max(far, landOff[k] / lands[k]);
        int bins = 0; double[] of = new double[BINS], off = new double[BINS], up = new double[BINS], lost = new double[BINS];
        for (int band = 0; band <= BANDS.length; band++) for (int k = band; k < BINS; k += BANDS.length + 1) {
            int n = lands[k]; if (n < 12 || landOff[k] / n > EDGE * far) continue;
            double l = 0; boolean gone = false;
            for (int c = 0; c < 3; c++) { float[] all = land[3 * k + c]; Arrays.sort(all, 0, n); double dark = all[(int) ((1 - DARK / 2) * n)]; gone |= dark < LEAST; l -= Math.log(Math.max(dark, LEAST)) / 3; }
            if (gone && landOff[k] / n < NEARS) continue;      // as bright as the air itself: snow, and no air before it
            of[bins] = Math.min(n / 60., 1); off[bins] = landOff[k] / n; up[bins] = landUp[k] / n; lost[bins++] = l;
            if (gone) break;      // what is farther is all gone in the air, and tells no more than this
        }
        for (int h = 0; h < LOWS.length; h++) {
            double here = Math.exp(-eye / LOWS[h]), w = 0, x = 0, y = 0, xx = 0, xy = 0, yy = 0; if (Math.abs(eye) > STANDS * LOWS[h]) continue;
            for (int k = 0; k < bins; k++) { double q = of[k], at = off[k] * along(up[k] / LOWS[h]) * here, l = lost[k]; w += q; x += q * at; y += q * l; xx += q * at * at; xy += q * at * l; yy += q * l * l; }
            if (w <= 0) continue;
            x /= w; y /= w; double vx = Math.max(xx / w - x * x, 0), a = 1 - Math.exp(-Math.min(seconds, .25) / SLOW * Math.min(vx / (APART * APART * here * here), 1));
            sxx[h] += (vx - sxx[h]) * a; sxy[h] += (xy / w - x * y - sxy[h]) * a; syy[h] += (Math.max(yy / w - y * y, 0) - syy[h]) * a;
        }
    }

    /** The eye is never farther over or under the sea than so many such heights for the air to be told: numbers end there. */
    private static final double STANDS = 12;

    /** How much thicker than {@code own} the picture's air is at the eye, 1/m, and 1 / the height it thins in, into {@code to}; nothing where the land tells nothing. */
    private void told(double own, double[] to) {
        int best = -1; double least = 0, mine = -1;
        for (int h = 0; h < LOWS.length; h++) {
            if (sxx[h] <= 0 || Math.abs(eye) > STANDS * LOWS[h]) continue;
            double off = Math.max(syy[h] - sxy[h] * sxy[h] / sxx[h], 0) + .001; if (h == law) mine = off; if (best < 0 || off < least) { best = h; least = off; }
        }
        to[0] = to[1] = 0; if (best < 0) return;
        // over a plain all laws are alike, and a little better is no reason to change
        if (mine < 0 || least < .7 * mine) law = best;
        double here = Math.exp(-eye / LOWS[law]), x2 = sxx[law] / (here * here);
        to[0] = Math.clamp((sxy[law] / here - own * x2) / (x2 + APART * APART), 0, Math.max(MOST - own, 0)); to[1] = 1 / LOWS[law];
    }

    /** What is shown of that; goes on with {@link #go}. */
    double more() { return thick; }

    /** 1 / the height in which that thins, 1/m. */
    double high() { return high; }

    /** All of the frame is told. {@code light}: of the open sky then, which every reading is a share of; {@code seconds} since the last. */
    void end(double light, double seconds) {
        thickness(seconds);
        for (int w = 0; w < WAYS; w++) {
            known[w] *= Math.exp(-seconds / FORGETS); int n = skies[w]; if (n < 4) continue;
            float[] s = sky[w], ups = new float[n]; for (int i = 0; i < n; i++) ups[i] = s[4 * i];
            Arrays.sort(ups); double low = ups[n / 20]; int m = 0; long[] in = new long[n];
            for (int i = 0; i < n; i++) if (s[4 * i] >= low && s[4 * i] <= low + BAND) in[m++] = (long) Float.floatToIntBits(luma(s, i)) << 32 | i;
            // a cloud, a star or a drop of rain is not the air: the middle half by brightness
            Arrays.sort(in, 0, m); double[] c = new double[3]; int from = m / 4, to = Math.max(m - m / 4, from + 1);
            for (int i = from; i < to; i++) for (int k = 0; k < 3; k++) c[k] += s[4 * (int) in[i] + 1 + k] / (double) (to - from) / light;
            double good = Math.min(m / 16., 1) * (1 - Curves.smooth(0, HIGHEST / 2, low));
            // over a hill stands the sky and not the horizon, darker by a tenth at 2 degrees: while a better look is remembered a worse one is not asked
            if (good < .02 || good < WORSE * known[w]) continue;
            double a = known[w] < .02 ? 1 : 1 - Math.exp(-seconds / SOON);
            for (int k = 0; k < 3; k++) read[3 * w + k] += (c[k] - read[3 * w + k]) * a;
            known[w] = Math.max(known[w], good);
        }
    }

    /** So long after the last matter was seen nobody remembers its air: the new is taken at once, s. */
    static final double GAP = 2;

    /** What is shown goes on by {@code seconds}. {@code own}: our own far air, linear, for as long as nothing is known. */
    void go(float[] own, double light, double seconds, double ours) {
        boolean anew = !begun || seconds > GAP; if (lit > 0) { double keeps = Math.exp(-Math.abs(Math.log(light / lit)) / TURNS); for (int w = 0; w < WAYS; w++) known[w] *= keeps; for (int h = 0; h < LOWS.length; h++) { sxx[h] *= keeps; sxy[h] *= keeps; syy[h] *= keeps; } } lit = light;
        double a = begun && anew ? 1 : 1 - Math.exp(-seconds / SOON), all = 0; for (double k : known) all += k;
        for (int w = 0; w < WAYS; w++) {
            double sum = 1e-9; double[] c = {own[0] / light * sum, own[1] / light * sum, own[2] / light * sum};
            if (all > 0) for (int o = 0; o < WAYS; o++) {
                int by = Math.min(Math.abs(o - w), WAYS - Math.abs(o - w)); double q = known[o] * known[o] * (by == 0 ? 1 : .06 / Math.pow(by, 4));
                sum += q; for (int k = 0; k < 3; k++) c[k] += q * read[3 * o + k];
            }
            for (int k = 0; k < 3; k++) { double to = c[k] / sum, now = begun ? shown[3 * w + k] : own[k] / light; shown[3 * w + k] = now + (to - now) * a; }
        }
        double[] to = new double[2]; told(ours, to); double b = begun && anew ? 1 : 1 - Math.exp(-seconds / SLOW); thick += (to[0] - thick) * b; high += (to[1] - high) * b; begun = true;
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
        s.append(String.format(java.util.Locale.ROOT, "; %.6f 1/m more than ours, a third of it %.0f m higher, land to %.0f m", thick, 1 / Math.max(high, 1e-6), far));
        return s.toString();
    }

    private static float luma(float[] s, int i) { return (float) luma(s[4 * i + 1], s[4 * i + 2], s[4 * i + 3]); }
    static double luma(double r, double g, double b) { return .2126 * r + .7152 * g + .0722 * b; }
}
