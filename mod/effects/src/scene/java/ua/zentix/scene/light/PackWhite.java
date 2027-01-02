package ua.zentix.scene.light;

import java.util.Arrays;
import org.jetbrains.annotations.Nullable;
import ua.zentix.matter.MatterPicture;

/**
 * How white a finished picture shows white matter. A shader pack tones its picture and colours its evening by laws nobody tells, but every frame has white matter in that very light: its clouds, and where there are none the low air. So the bright part of
 * the sky is read by the way it is seen, and kept by the way, so that turning the eye changes nothing. Pure: {@link PackAir} brings the frame.
 */
final class PackWhite {
    private static final int WAYS = MatterPicture.WAYS;
    /** Nearer the sun or the moon than this, degrees, is their glow; lower than this is what a pack paints below the world. */
    private static final double GLOW = 20, LOWEST = -2;
    /** This share of the sky a way is no brighter than what is read of it; a thick cloud of spray in the open shows so much more light than that (by the brightest places of Photon's clouds at noon and in the evening: spray is no darker than they are). */
    private static final double SHARE = .9, OVER = 1.55;
    /** Seconds in which a reading goes over to a new one; in which an old one is forgotten; by what change of the sine of the sun's height, and of the open sky's light (natural logarithm), it is as well. */
    private static final double SOON = 2, FORGETS = 240, MOVES = .1, TURNS = .25;
    /** White is never told to be darker than this share of ours: grey dust, which keeps our light ({@code PALE} in march.csh), shows as much, and spray would be darker than it. */
    private static final double LEAST = .5;
    private static final int FEWEST = 8;

    /** By the way, shares of the open sky's light then, and how far each is believed. */
    private final double[] read = new double[3 * WAYS], known = new double[WAYS];
    /** Of all ways together, what {@link #of} goes by: it goes over to what is read in {@link #SOON}, and stays while no sky is seen. */
    private final double[] mean = new double[3];
    private boolean told;
    private double sunX, sunY, sunZ, was;
    // one frame's: brightness and place in `light` of each piece of sky
    private final long[][] order = new long[WAYS][64];
    private final float[][] light = new float[WAYS][3 * 64];
    private final int[] many = new int[WAYS];

    void reset() { Arrays.fill(known, 0); was = 0; told = false; }

    /** A frame begins; the sun, and the moon opposite it. */
    void begin(double x, double y, double z) {
        keep(Math.exp(-Math.abs(y - sunY) / MOVES)); sunX = x; sunY = y; sunZ = z; Arrays.fill(many, 0);
    }

    private void keep(double share) { for (int w = 0; w < WAYS; w++) known[w] *= share; }

    /** One place of its sky: the direction (unit) and linear light. */
    void add(double x, double y, double z, float r, float g, float b) {
        if (!(y >= Math.sin(Math.toRadians(LOWEST))) || !(Math.abs(x * sunX + y * sunY + z * sunZ) <= Math.cos(Math.toRadians(GLOW)))) return;
        int w = Math.round(MatterPicture.way((float) x, (float) z)) % WAYS, n = many[w]++;
        if (n == order[w].length) { order[w] = Arrays.copyOf(order[w], 2 * n); light[w] = Arrays.copyOf(light[w], 6 * n); }
        order[w][n] = (long) Float.floatToIntBits((float) FarAir.luma(r, g, b)) << 32 | n; light[w][3 * n] = r; light[w][3 * n + 1] = g; light[w][3 * n + 2] = b;
    }

    /** All of the frame is told. {@code open}: light of the open sky then; {@code seconds} since the last. */
    void end(double open, double seconds) {
        if (was > 0) keep(Math.exp(-Math.abs(Math.log(open / was)) / TURNS - seconds / FORGETS)); was = open;
        for (int w = 0; w < WAYS; w++) {
            int n = many[w]; if (n < FEWEST) continue;
            // some pieces round that place, or the noise of one would be the answer
            Arrays.sort(order[w], 0, n); int at = (int) (SHARE * n), half = Math.max(n / 20, 1), from = at - half, to = Math.min(at + half, n); double a = known[w] < .02 ? 1 : 1 - Math.exp(-seconds / SOON);
            for (int k = 0; k < 3; k++) {
                double sum = 0; for (int i = from; i < to; i++) sum += light[w][3 * (int) order[w][i] + k];
                read[3 * w + k] += (sum / (to - from) / open - read[3 * w + k]) * a;
            }
            known[w] += (1 - known[w]) * Math.max(1 - Math.exp(-seconds / SOON), .05);       // little by little: an eye that turns brings new ways in without a step
        }
        double all = 0; double[] c = new double[3]; for (int w = 0; w < WAYS; w++) { double q = known[w] * known[w]; all += q; for (int k = 0; k < 3; k++) c[k] += q * read[3 * w + k]; }
        if (!(all > 1e-4) || !Double.isFinite(c[0] + c[1] + c[2])) return;
        double a = told ? 1 - Math.exp(-seconds / SOON) : 1; told = true; for (int k = 0; k < 3; k++) mean[k] += (c[k] / all - mean[k]) * a;
    }

    String describe() {
        StringBuilder s = new StringBuilder("the bright of the sky by the way");
        for (int w = 0; w < WAYS; w++) if (known[w] > .02) s.append(String.format(java.util.Locale.ROOT, " %d: %.2f %.2f %.2f (%.1f)", w, read[3 * w], read[3 * w + 1], read[3 * w + 2], known[w]));
        return s.toString();
    }

    /**
     * The share of its daylight that white matter shows in this picture, by colour; null as long as no sky has been seen. No more than all of it: where the pack's white is ours nothing changes.
     *
     * @param open light of the open sky now
     * @param ours what it shows by our light ({@link Daylight#onWhite})
     */
    float @Nullable [] of(double open, double[] ours) {
        if (!told) return null;
        double lifted = OVER * FarAir.lifted(Math.max(mean[0], Math.max(mean[1], mean[2])) * open);       // what is read is shown already, and ours is yet to be
        double[] shows = new double[3]; for (int k = 0; k < 3; k++) shows[k] = mean[k] * open * lifted;
        double less = LEAST * FarAir.luma(ours[0], ours[1], ours[2]) / Math.max(FarAir.luma(shows[0], shows[1], shows[2]), 1e-9);
        float[] out = new float[3]; for (int k = 0; k < 3; k++) out[k] = (float) Math.clamp(shows[k] * Math.max(less, 1) / Math.max(ours[k], 1e-6), 0, 1);
        return out;
    }
}
