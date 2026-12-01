package ua.zentix.incoming.client.far;

import ua.zentix.incoming.client.fx.layer.FxAtlas;

/**
 * Smoke tubes in the flipbook technique (strike-smoke review, groups 3 and 4: fire smoke columns, projectile trails, smoke
 * trails of burning debris): every tube piece is one camera-facing strip of a baked six-way smoke column section
 * ({@link FxAtlas#strip}: periodic along its length, one period a piece), at every width and distance, instead of puffs near
 * and a flat ribbon far. The tube laws are unchanged: where (the piece's ends), how wide (σ and the visible edge of its
 * optical depth across, {@link SmokePuffs#edge}), how dense (extinction per metre e: optical depth across the axis
 * e/(√(2π)σ)), colour and shade (the caller's thick-layer law), haze and the pixel floor of thin far trails (the caller's
 * ribbon opacity).
 * <p>
 * No twitch by construction: a piece spans exactly one period, so the texture meets itself at every joint whatever the
 * pieces' lengths do; the opacity is per vertex, continuous along the tube; a tube shows one frame at a time, the same on all
 * its pieces, moving through the sequence back and forth by its clock and blending between frames along their motion vectors
 * ({@link #frame}); fire plumes scroll their texture up the plume at one rate for the whole tube ({@link #FIRE_SCROLL}).
 */
public final class FlipbookTubes {
    private FlipbookTubes() {}

    /** Real seconds per strip frame (presentation: the simulated column churns ~60 frames over the sequence). */
    static final double FRAME_SECONDS = 1.5;
    /**
     * Periods a second the texture of a fire plume moves up its axis (presentation, est.: billows rise along the plume; one rate
     * for the whole tube keeps its joints matched).
     */
    static final double FIRE_SCROLL = 0.12;
    /**
     * Terrain softness of a strip, m (est.): a tube that meets the ground (a plume at its hearth, a trail at its launcher)
     * must not fade over half its width.
     */
    static final double SOFT = 1.5;

    /** Grid clock of the frame, s ({@link SmokePuffs#collect}). */
    static double now;
    /** The next pieces are a source's plume (they scroll) rather than a trail laid in the world. */
    static boolean flowing;
    /** Seed of the source whose plume is laid ({@link #flowing}): the plume's frame and mirror. */
    static long source;

    /** Strip frame of a tube at the frame's clock: back and forth through the sequence; {@code out[0]} frame, {@code out[1]} mix. */
    static void frame(long tube, double[] out) {
        int last = FxAtlas.PUFF6_FRAMES - 1;
        double phase = now / FRAME_SECONDS + (mix(tube) >>> 11) * 0x1.0p-53 * 2 * last;
        double t = phase % (2 * last);
        if (t < 0) t += 2 * last;
        double x = t <= last ? t : 2 * last - t;
        int f0 = Math.min((int) x, last - 1);
        out[0] = f0;
        out[1] = x - f0;
    }

    private static final double[] FRAME = new double[2];

    /**
     * Piece a–b of a tube (ends camera-relative, {@link FarFlightView.Tube}): colour (cr, cg, cb) of its thick layer, map shade
     * exponent shade, identity tube (frame and mirror). Returns whether something was drawn.
     */
    static boolean piece(FarView view, SmokePuffs.Out out, FarFlightView.Tube a, FarFlightView.Tube b, float cr, float cg, float cb, double shade,
                         long tube) {
        if (flowing) tube = source;
        key = tube;
        frame(tube, FRAME);
        int f0 = (int) FRAME[0];
        float mix = FlipbookClouds.MODE == FlipbookClouds.Mode.PIXEL ? 0 : (float) FRAME[1];
        double wf = FxAtlas.stripWidth(f0), solid = FxAtlas.stripSolid(f0);
        // visible half-width: the tube's own visible edge, never under the ribbon's pixel floor (a sub-pixel trail stays a
        // 1.5-pixel line, fainter by the same share: its ribbon opacity)
        double ha = half(a), hb = half(b);
        float aa = (float) Math.min(1, a.alpha / solid), ab = (float) Math.min(1, b.alpha / solid);
        if (aa < 0.002f && ab < 0.002f) return false;
        double tx = b.x - a.x, ty = b.y - a.y, tz = b.z - a.z;
        double reach = 0.5 * Math.sqrt(tx * tx + ty * ty + tz * tz) + Math.max(ha, hb) / wf;
        double mx = a.x + 0.5 * tx, my = a.y + 0.5 * ty, mz = a.z + 0.5 * tz, md = Math.sqrt(mx * mx + my * my + mz * mz);
        if (md > reach && !FarFlightView.inFrame(view, mx, my, mz, md, reach)) return false;
        float lit = (float) (0.94 * view.skyLight());
        FxAtlas.Sprite sprite = FxAtlas.strip(f0, (mix(tube) & 1) == 1);
        // one period a piece, from the tube's phase: a plume scrolls up its axis, a trail stays laid in the world
        double phase = flowing ? -now * FIRE_SCROLL : 0;
        phase -= Math.floor(phase);
        // the piece's period [phase, phase + 1] crosses the tile's edge once: two quads (one if the phase is whole)
        double cut = 1 - phase;
        draw(out, a, b, 0, cut, ha / (2 * wf), hb / (2 * wf), aa, ab, (float) phase, 1, sprite, mix, (float) shade, cr * lit, cg * lit, cb * lit);
        if (cut < 1) draw(out, a, b, cut, 1, ha / (2 * wf), hb / (2 * wf), aa, ab, 0, (float) phase, sprite, mix, (float) shade, cr * lit, cg * lit,
                cb * lit);
        return true;
    }

    /** Sub-piece from fraction u0 to u1 of a–b, sheet v from v0 to v1 (fractions of the tile). */
    private static void draw(SmokePuffs.Out out, FarFlightView.Tube a, FarFlightView.Tube b, double u0, double u1, double qa, double qb, float aa,
                             float ab, float v0, float v1, FxAtlas.Sprite sprite, float mix, float shade, float r, float g, float bl) {
        if (u1 - u0 < 1e-4) return;
        double x0 = a.x + (b.x - a.x) * u0, y0 = a.y + (b.y - a.y) * u0, z0 = a.z + (b.z - a.z) * u0;
        double x1 = a.x + (b.x - a.x) * u1, y1 = a.y + (b.y - a.y) * u1, z1 = a.z + (b.z - a.z) * u1;
        hold(out, x0, y0, z0, qa + (qb - qa) * u0, x1, y1, z1, qa + (qb - qa) * u1, v0, v1, sprite, mix, shade, r, g, bl,
                (float) (aa + (ab - aa) * u0), (float) (aa + (ab - aa) * u1));
    }

    // ---------------------------------------------------------------- frame budget

    /**
     * Screens of fill the frame's strips may take (est.: puffs had 16 for all smoke; a strip is one layer, its transparent
     * sides discarded). Over it, whole tubes fade by their rank ({@link #flush}), never single quads: a tube fades as one.
     */
    static final double BUDGET = 6;
    /** Time constant of the budget's threshold, s: a tube crossing it fades over about this long. */
    static final double SETTLE = 0.5;
    private static final int Q = 17;
    private static double[] held = new double[Q * 1024], fills = new double[1024];
    private static FxAtlas.Sprite[] sprites = new FxAtlas.Sprite[1024];
    private static int[] groupOf = new int[1024];
    private static int count;
    private static final java.util.HashMap<Long, Integer> GROUPS = new java.util.HashMap<>();
    private static double[] groupFill = new double[256], groupRank = new double[256];
    private static int groups;
    /** Current tube key ({@link #piece}) and the threshold rank, smoothed over {@link #SETTLE}. */
    private static long key;
    private static double threshold, lastNow = Double.NaN;
    @org.jetbrains.annotations.Nullable
    private static SmokePuffs.Out heldOut;
    @org.jetbrains.annotations.Nullable
    private static FarView heldView;
    private static final double[] CORNERS = new double[12];
    /** Strips drawn in the last frame, their fill, the threshold (scenario log). */
    static int lastStrips;
    static double lastFill, lastThreshold;

    private static void hold(SmokePuffs.Out out, double ax, double ay, double az, double ha, double bx, double by, double bz, double hb, float va,
                             float vb, FxAtlas.Sprite sprite, float mix, float shade, float r, float g, float bl, float aa, float ab) {
        if (count == sprites.length) {
            held = java.util.Arrays.copyOf(held, 2 * Q * count);
            fills = java.util.Arrays.copyOf(fills, 2 * count);
            sprites = java.util.Arrays.copyOf(sprites, 2 * count);
            groupOf = java.util.Arrays.copyOf(groupOf, 2 * count);
        }
        heldOut = out;
        int o = Q * count;
        double[] h = held;
        h[o] = ax; h[o + 1] = ay; h[o + 2] = az; h[o + 3] = ha; h[o + 4] = bx; h[o + 5] = by; h[o + 6] = bz; h[o + 7] = hb;
        h[o + 8] = va; h[o + 9] = vb; h[o + 10] = mix; h[o + 11] = shade; h[o + 12] = r; h[o + 13] = g; h[o + 14] = bl; h[o + 15] = aa; h[o + 16] = ab;
        sprites[count] = sprite;
        Integer gi = GROUPS.get(key);
        if (gi == null) {
            gi = groups++;
            if (gi == groupFill.length) {
                groupFill = java.util.Arrays.copyOf(groupFill, 2 * gi);
                groupRank = java.util.Arrays.copyOf(groupRank, 2 * gi);
            }
            groupFill[gi] = 0;
            groupRank[gi] = 0;
            GROUPS.put(key, gi);
        }
        groupOf[count] = gi;
        double fill = heldView == null ? 0 : fillOf(heldView, ax, ay, az, ha, bx, by, bz, hb);
        fills[count] = fill;
        groupFill[gi] += fill;
        // rank: the tube's densest opacity, nearer first (est.: a far faint tube is the first to give way)
        double d = Math.sqrt(0.25 * ((ax + bx) * (ax + bx) + (ay + by) * (ay + by) + (az + bz) * (az + bz)));
        groupRank[gi] = Math.max(groupRank[gi], Math.max(aa, ab) / (1 + d / 300));
        count++;
    }

    /** Screen share of a strip quad (its corners as {@link FarSprites#strip} lays them, unfolded). */
    private static double fillOf(FarView view, double ax, double ay, double az, double ha, double bx, double by, double bz, double hb) {
        double tx = bx - ax, ty = by - ay, tz = bz - az, mx = 0.5 * (ax + bx), my = 0.5 * (ay + by), mz = 0.5 * (az + bz);
        double nx = ty * mz - tz * my, ny = tz * mx - tx * mz, nz = tx * my - ty * mx, nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (!(nl > 1e-12)) return 0;
        nx /= nl; ny /= nl; nz /= nl;
        double[] c = CORNERS;
        c[0] = ax - nx * ha; c[1] = ay - ny * ha; c[2] = az - nz * ha;
        c[3] = bx - nx * hb; c[4] = by - ny * hb; c[5] = bz - nz * hb;
        c[6] = bx + nx * hb; c[7] = by + ny * hb; c[8] = bz + nz * hb;
        c[9] = ax + nx * ha; c[10] = ay + ny * ha; c[11] = az + nz * ha;
        return SmokePuffs.polygonFill(view, c);
    }

    /** Start of the frame's strips ({@link SmokePuffs#collect}). */
    static void begin(FarView view, double seconds) {
        heldView = view;
        now = seconds;
    }

    /**
     * The frame's strips into the frame ({@code FarRenderer}, after trails): within {@link #BUDGET} all at full opacity; over
     * it, the rank r* where the most visible tubes fill the budget is the threshold (smoothed over {@link #SETTLE}), and each
     * tube takes the weight of its rank over it (smooth from 0.75 to 1.25 of it): a tube fades and returns over half a second
     * as the raid grows, never on one frame.
     */
    static void flush() {
        double total = 0;
        for (int g = 0; g < groups; g++) total += groupFill[g];
        double target = 0;
        if (total > BUDGET) {
            Integer[] order = new Integer[groups];
            for (int g = 0; g < groups; g++) order[g] = g;
            java.util.Arrays.sort(order, (x, y) -> Double.compare(groupRank[y], groupRank[x]));
            double sum = 0;
            for (Integer g : order) {
                sum += groupFill[g];
                if (sum > BUDGET) {
                    target = groupRank[g];
                    break;
                }
            }
        }
        double dt = Double.isNaN(lastNow) ? 1 : Math.max(0, now - lastNow);
        lastNow = now;
        threshold += (target - threshold) * (1 - Math.exp(-dt / SETTLE));
        double drawn = 0;
        SmokePuffs.Out out = heldOut;
        for (int i = 0; out != null && i < count; i++) {
            double w = weight(groupRank[groupOf[i]], threshold);
            if (w <= 0) continue;
            int o = Q * i;
            double[] h = held;
            drawn += fills[i] * w;
            out.strip(h[o], h[o + 1], h[o + 2], h[o + 3], h[o + 4], h[o + 5], h[o + 6], h[o + 7], (float) h[o + 8], (float) h[o + 9], sprites[i],
                    (float) h[o + 10], (float) h[o + 11], (float) h[o + 12], (float) h[o + 13], (float) h[o + 14], (float) (h[o + 15] * w),
                    (float) (h[o + 16] * w), 1, 0, SOFT);
        }
        lastStrips = count;
        lastFill = drawn;
        lastThreshold = threshold;
        count = 0;
        groups = 0;
        GROUPS.clear();
        heldOut = null;
        java.util.Arrays.fill(sprites, null);
    }

    /** A tube's budget weight at rank r against the threshold t: 1 well above it, 0 well below, smooth between. */
    static double weight(double r, double t) {
        if (!(t > 0)) return 1;
        double x = Math.clamp((r / t - 0.75) / 0.5, 0, 1);
        return x * x * (3 - 2 * x);
    }

    /** Visible half-width at a tube end, m: the edge of its optical depth across the axis, not under the ribbon floor. */
    static double half(FarFlightView.Tube t) {
        double tau = t.e / (Math.sqrt(2 * Math.PI) * Math.max(t.sigma, 1e-6));
        return Math.max(SmokePuffs.edge(Math.max(tau, 0.05)) * t.sigma, t.half / FarSprites.RIBBON);
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
