package ua.zentix.incoming.client.far;

import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.fx.smoke.SmokePreparation;

/**
 * One cloud's volume shape over its age ({@link HeroShape} floats). A rebuild at age t takes the shape on screen and
 * the model's shape one interval ahead, and the frames until then move from the one to the other, so a rebuild never moves
 * what is drawn (extrapolating and then snapping to the model stepped every cloud's edge at each rebuild: raid pops). A
 * starved track moves on past its target by the rate between its last two targets, both the model's own shapes (moving on
 * by the drawn rate fed each rebuild's correction back into the next: the shape swung ever wider), at most
 * {@link #PAST} of its span, and its next target lies as much farther ahead as it waited. A track no frame drew for over
 * {@link #GAP} of its age (a minimized window, a cloud back in view) starts afresh at the present: the
 * shape the player last saw is gone, and moving from it toward the present ran the hidden time as a fast-forward
 * ({@code ShapeTrackTest.aTrackNoFrameDrewShowsThePresentAtOnce}). Render thread only.
 */
final class ShapeTrack {
    /** The model's shape at an age into {@code out}; false: nothing to draw. */
    interface Model {
        boolean write(double age, float[] out);
    }

    static final int FLOATS = HeroShape.TEXELS * 4;
    /** Longest lead of a starved track, intervals (est.: a straight move over 4 × 4 % of the age is within 2 % of the shape). */
    static final double LEAD_MAX = 4;
    /** Longest lead of a starved young track, s (a frame or two of a raid's first second, when intervals are milliseconds). */
    static final double LEAD_MIN = 0.1;
    /** Extinction floats (cap σ, stem λ, skirt, ground dust): zero draws nothing of that part. */
    static final int[] EXTINCTIONS = {1 * 4 + 2, 4 * 4 + 3, 6 * 4 + 1, 14 * 4 + 1};
    /**
     * Each part's shape floats, in {@link #EXTINCTIONS}' order ({@link HeroShape} layout): cap centre, radii, torus, soot share,
     * shear, roll, erosion; stem ends, radii, soot share; skirt and ground dust base centre, radius, height, floor. A part one end lacks
     * (no extinction, its floats the empty part's) keeps the other end's shape while its extinction fades: moved toward the
     * empty floats, a stem ending slid down to the blast point and shrank.
     */
    static final int[][] SHAPES = {{0, 1, 2, 3, 4, 5, 7, 8, 9, 10, 11}, {12, 13, 14, 15, 16, 17, 18, 48, 49}, {20, 21, 22, 23, 24, 50},
            {52, 53, 54, 55, 56, 51}};
    /** Signed floats (positions relative to the blast base, the cap's shear): the non-negative hold never applies to them. */
    private static final boolean[] SIGNED = new boolean[HeroShape.TEXELS * 4];

    static {
        for (int texel : new int[]{0, 3, 4, 5, 10, 11, 13, 15}) for (int i = 0; i < 3; i++) SIGNED[texel * 4 + i] = true;
        SIGNED[8] = SIGNED[9] = true;
        // the low parts' floors (HeroShape texel 12.z, 12.w), moving with their bases
        SIGNED[50] = SIGNED[51] = true;
    }
    /** Age step between rebuilds, s: the cloud's own times grow with its age (a 1 s cloud doubles in a second, a 60 s one barely moves). */
    static double interval(double t) {
        return Math.clamp(0.04 * t, 0.0, 1.0);
    }

    private static final float[] NOW = new float[FLOATS];

    /**
     * Longest age between two draws over which the drawn shape still holds, s ({@link SmokePreparation#GAP}; a fresh
     * rebuild a frame then costs 20-40 µs a cloud).
     */
    static final double GAP = SmokePreparation.GAP;

    /** Spans a starved track moves on past its target. */
    static final double PAST = 2;

    /** Shape on screen at the last rebuild (null: hold the target), the target and the target before; their ages, s. */
    private float[] a, b, c;
    private double ta = -1, tb = -1, tc = -1;
    /** Age the track was last drawn or rebuilt at (a rebuild holds the present shape), s. */
    private double seen = -1;

    boolean empty() {
        return b == null;
    }

    /** No shape yet, the age ran back (a rewind) or no frame drew it lately: the next rebuild starts afresh at once. */
    boolean fresh(double t) {
        return b == null || t < ta || t - seen > GAP;
    }

    /** Age past the target in intervals (≥ 0 when due), NaN while on the way. */
    double overdue(double t, double interval) {
        return b == null || t < tb ? Double.NaN : (t - tb) / Math.max(interval, 1e-3);
    }

    void clear() {
        a = b = c = null;
        ta = tb = tc = seen = -1;
    }

    /**
     * Rebuild at age t toward the model's shape at t + interval (clamped to the life's end); false: nothing to draw (the
     * track is empty). At the cloud's end the target is the drawn shape with no extinction: it fades out over the interval.
     */
    boolean rebuild(double t, double interval, double life, Model model) {
        boolean fresh = fresh(t);
        double late = fresh ? 0 : Math.max(0, t - tb);
        double lead = Math.min(interval + late, Math.max(LEAD_MAX * interval, LEAD_MIN));
        double ahead = fresh ? t : Math.min(t + lead, life - 1e-3);
        if (!fresh) draw(t, NOW, 0);
        float[] next = a != null ? a : c != null ? c : new float[FLOATS];
        boolean ok = model.write(ahead, next);
        if (!ok && (fresh || ahead <= t)) {
            clear();
            return false;
        }
        if (!ok) {
            System.arraycopy(NOW, 0, next, 0, FLOATS);
            for (int q : EXTINCTIONS) next[q] = 0;
        }
        float[] spare = next == a ? c : a;
        if (fresh) {
            a = c = null;
            tc = -1;
        } else {
            // the old target becomes the one before; the spare array keeps what was on screen (one copy, no allocation)
            c = b;
            tc = tb;
            if (spare == null) spare = new float[FLOATS];
            System.arraycopy(NOW, 0, spare, 0, FLOATS);
            a = spare;
        }
        b = next;
        tb = ahead;
        ta = t;
        seen = t;
        return true;
    }

    /** The drawn shape at age t into {@code out} at {@code at}: from the shape at the last rebuild toward the target, then on. */
    void draw(double t, float[] out, int at) {
        seen = t;
        double span = tb - ta;
        float[] from = a;
        double u = span > 0 ? (t - ta) / span : 1;
        if (u >= 1) {
            // past the target: on by the model's rate between its last two targets
            if (c == null || !(tb > tc) || !(span > 0) || t <= tb) {
                System.arraycopy(b, 0, out, at, FLOATS);
                return;
            }
            from = c;
            u = 1 + Math.min(t - tb, PAST * span) / (tb - tc);
        } else if (a == null || u <= 0) {
            System.arraycopy(u <= 0 && a != null ? a : b, 0, out, at, FLOATS);
            return;
        } else {
            u = (t - ta) / span;
        }
        for (int i = 0; i < FLOATS; i++) {
            float v = (float) (from[i] + (b[i] - from[i]) * u);
            // quantities that are never negative (radii, extinctions, shares) stay so
            out[at + i] = !SIGNED[i] && from[i] >= 0 && b[i] >= 0 ? Math.max(v, 0f) : v;
        }
        for (int k = 0; k < EXTINCTIONS.length; k++) {
            int q = EXTINCTIONS[k];
            float[] keep = from[q] > 0 == b[q] > 0 ? null : from[q] > 0 ? from : b;
            if (keep != null) for (int i : SHAPES[k]) out[at + i] = keep[i];
        }
        // the bounds of what is drawn (moved along with the parts, the corners floated free of them)
        HeroShape.bounds(out, at);
    }
}
