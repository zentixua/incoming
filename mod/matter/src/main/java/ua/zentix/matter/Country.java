package ua.zentix.matter;

import java.util.Arrays;

/**
 * The ground of a wave's map as its dust takes it. Dense dust is heavier than air: it lies in the low ground, fills valleys, and a hill higher than the layer stands out of it. So the layer has a level of its own, that goes with the country and not with
 * its hills (small rises it covers, {@link #lifted}): the mean of the ground over some crests, and then once more of that ground alone which lies no higher than it. On a long even slope the level is the slope; of hills it is near their valleys; a lone ridge or ravine is hardly in it.
 */
final class Country {
    /** Width of the bell the country is seen by, in crests (presentation: by the picture agreed, a layer over valleys out of which hills stand). */
    private static final double WIDE = 8;
    /** Over so many crests about the mean ground goes from counting whole to not at all; and deeper than so many under it it counts no more: a gorge would draw the level down about it. */
    private static final double EDGE = .2, DEEPEST = 1.5;
    /** The bell ends so many of its widths out. */
    private static final double ENDS = 1.8;

    /** Ground whose highest place round about, {@link #ABOUT} m to each side, stands so many metres over the level, or so many crests where that is more, is no hill yet: the layer goes over it. Higher than that by {@link #HILL} times it is one and comes out of the layer. On a small rise lie so many
     * crests of dust, but no more than {@link #DEEP} m, at least: a high crest covers it as it is (presentation: far from a burst the crest is low, and gentle land of five to fifteen metres stood bare behind the front). */
    private static final double RISE = 18, RISES = 1.2, HILL = 1.6, COVER = .5, DEEP = 5, ABOUT = 110;

    /** The crest of the dust so far from the burst, m. */
    private final java.util.function.DoubleUnaryOperator top;
    final int side; final float cell;
    /** Height of each cell's ground, m; NaN: not read. */
    final float[] floor;
    private final double edge, deepest; private final double[] bell;

    Country(int side, float cell, double crest) { this(side, cell, crest, r -> crest); }
    Country(int side, float cell, double crest, java.util.function.DoubleUnaryOperator top) {
        this.top = top; this.side = side; this.cell = cell; floor = new float[side * side]; Arrays.fill(floor, Float.NaN); edge = Math.max(EDGE * crest, .5); deepest = Math.max(DEEPEST * crest, 5); double wide = Math.clamp(WIDE * crest / cell, .5, 12);
        bell = new double[(int) Math.ceil(ENDS * wide) + 1]; for (int i = 0; i < bell.length; i++) bell[i] = Math.exp(-.5 * i * i / (wide * wide));
    }

    /** So many cells round one its level goes by. */
    int reach() { return 2 * (bell.length - 1); }

    /** Of the cells {@code x..x+n}, {@code z..z+n}: the level the dust rests on and the ground itself, m, by what is read; where nothing is, {@code bare}. */
    float[] of(int x, int z, int n, float bare) {
        int r = bell.length - 1, a = n + 4 * r, b = n + 2 * r; double[] h = new double[a * a], has = new double[a * a];
        for (int j = 0; j < a; j++) for (int i = 0; i < a; i++) { int u = x - 2 * r + i, v = z - 2 * r + j; if (u < 0 || v < 0 || u >= side || v >= side) continue; float f = floor[v * side + u]; if (!Float.isNaN(f)) { h[j * a + i] = f - bare; has[j * a + i] = 1; } }
        double[] mean = spread(h, a), of = spread(has, a), lower = new double[b * b], counts = new double[b * b];
        for (int j = 0; j < b; j++) for (int i = 0; i < b; i++) { int k = j * b + i, c = (j + r) * a + i + r; if (has[c] == 0) continue; double m = mean[k] / of[k]; counts[k] = 1 / (1 + Math.exp(Math.clamp((h[c] - m) / edge, -30, 30))); lower[k] = counts[k] * Math.max(h[c], m - deepest); }
        double[] sum = spread(lower, b), all = spread(counts, b); float[] out = new float[2 * n * n], summits = summits(x, z, n);
        for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
            int k = j * n + i; float own = settled(floor, side, x + i, z + j);
            out[2 * k] = all[k] > 0 ? (float) (bare + sum[k] / all[k]) : bare; out[2 * k + 1] = Float.isNaN(own) ? bare : own;
            out[2 * k] += (float) lifted(out[2 * k + 1] - out[2 * k], summits[k] - out[2 * k], top.applyAsDouble(Math.hypot(x + i + .5 - side / 2., z + j + .5 - side / 2.) * cell));
        }
        return out;
    }

    /** How much higher than its level the layer rests, m, where the ground rises by {@code rise} over that and by {@code summit} at the highest place about, by a crest of {@code crest}: on a small rise so much that dust lies on it, by a hill nothing, its foot too, or the layer climbed it. */
    static double lifted(double rise, double summit, double crest) {
        double most = Math.max(RISE, RISES * crest), u = Math.clamp((summit - most) / ((HILL - 1) * most), 0, 1); return Math.max(rise - crest + Math.min(COVER * crest, DEEP), 0) * (1 - u * u * (3 - 2 * u));
    }

    /** The highest ground about each of the cells {@code x..x+n}, {@code z..z+n}, m, evened with that of the cells beside; not read: far down. */
    private float[] summits(int x, int z, int n) {
        int far = Math.clamp((int) Math.ceil(ABOUT / cell), 1, 6), a = n + 2, b = a + 2 * far; float[] own = new float[b * b], along = new float[a * b], high = new float[a * a], out = new float[n * n];
        for (int j = 0; j < b; j++) for (int i = 0; i < b; i++) { float h = settled(floor, side, x - 1 - far + i, z - 1 - far + j); own[j * b + i] = Float.isNaN(h) ? -1e6f : h; }
        for (int j = 0; j < b; j++) for (int i = 0; i < a; i++) { float m = -1e6f; for (int k = 0; k <= 2 * far; k++) m = Math.max(m, own[j * b + i + k]); along[j * a + i] = m; }
        for (int j = 0; j < a; j++) for (int i = 0; i < a; i++) { float m = -1e6f; for (int k = 0; k <= 2 * far; k++) m = Math.max(m, along[(j + k) * a + i]); high[j * a + i] = m; }
        for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) { float s = 0; for (int v = 0; v < 3; v++) for (int u = 0; u < 3; u++) s += high[(j + v) * a + i + u]; out[j * n + i] = s / 9; }
        return out;
    }

    /** The bell laid over a square {@code a} wide, first along it and then across; what comes is less by its reach on every side. */
    private double[] spread(double[] v, int a) {
        int r = bell.length - 1, b = a - 2 * r; double[] along = new double[a * b], out = new double[b * b];
        for (int j = 0; j < a; j++) for (int i = 0; i < b; i++) { int c = j * a + i + r; double s = bell[0] * v[c]; for (int k = 1; k <= r; k++) s += bell[k] * (v[c - k] + v[c + k]); along[j * b + i] = s; }
        for (int j = 0; j < b; j++) for (int i = 0; i < b; i++) { int c = (j + r) * b + i; double s = bell[0] * along[c]; for (int k = 1; k <= r; k++) s += bell[k] * (along[c - k * b] + along[c + k * b]); out[j * b + i] = s; }
        return out;
    }

    /** The ground of a cell with the eight round it, the nearer the more, of those read: no terraces of single blocks and roofs. NaN: it is not read. */
    static float settled(float[] floor, int side, int i, int j) {
        if (i < 0 || j < 0 || i >= side || j >= side || Float.isNaN(floor[j * side + i])) return Float.NaN; double sum = 0, all = 0;
        for (int b = Math.max(j - 1, 0); b <= Math.min(j + 1, side - 1); b++) for (int a = Math.max(i - 1, 0); a <= Math.min(i + 1, side - 1); a++) { float h = floor[b * side + a]; if (Float.isNaN(h)) continue; int n = (a == i ? 2 : 1) * (b == j ? 2 : 1); sum += n * h; all += n; }
        return (float) (sum / all);
    }
}
