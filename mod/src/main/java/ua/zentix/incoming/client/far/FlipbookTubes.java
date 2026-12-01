package ua.zentix.incoming.client.far;

import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.layer.FxQuads;

/**
 * Smoke tubes in the flipbook technique, and the frame budget of all flipbook smoke ({@link #flush}), (strike-smoke review, groups 3 and 4: fire smoke columns, projectile trails, smoke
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
    /** Seed of the source whose pieces are laid ({@link #sourced}): the tube's frame, mirror and budget group. */
    static long source;
    /**
     * The next pieces belong to a cloud source ({@code SmokePuffs}: fire plumes, debris trails, burning-piece chains): their
     * identity is the source's seed, never the caller's per-frame tube number (the source's place among the frame's
     * sources, which shifts as other clouds come and go: the tube's frame and mirror swapped on one frame).
     */
    static boolean sourced;
    /**
     * A strip seen along its axis turns edge-on (it faces the eye only about its axis, and its across direction, the axis
     * times the ray, turns fast as the ray nears the axis): its opacity fades between these sines of the angle between the
     * axis and the ray to its end (est.: 3–9°; beyond, the strips of a tube seen nearly end-on overlap on screen and their
     * shown opacity adds up as the tube's longer path does).
     */
    static final double EDGE_FROM = 0.05, EDGE_FULL = 0.15;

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
        if (sourced) tube = source;
        key = tube;
        frame(tube, FRAME);
        int f0 = (int) FRAME[0];
        float mix = FlipbookClouds.MODE == FlipbookClouds.Mode.PIXEL ? 0 : (float) FRAME[1];
        // the band and the solid share of the frames as shown (f0 blended into f0 + 1): of f0 alone, every strip stepped in width
        // and opacity at each frame change
        double wf = stripWidth(f0, mix), solid = stripSolid(f0, mix);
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
        float band = (float) (2 * wf);
        draw(out, a, b, 0, cut, ha / (2 * wf), hb / (2 * wf), aa, ab, (float) phase, 1, sprite, mix, (float) shade, cr * lit, cg * lit, cb * lit, band);
        if (cut < 1) draw(out, a, b, cut, 1, ha / (2 * wf), hb / (2 * wf), aa, ab, 0, (float) phase, sprite, mix, (float) shade, cr * lit, cg * lit,
                cb * lit, band);
        return true;
    }

    /** Visible half-width over the tile width of strip frame f0 blended by {@code mix} into the next. */
    static double stripWidth(int f0, double mix) {
        return FxAtlas.stripWidth(f0) + (FxAtlas.stripWidth(f0 + 1) - FxAtlas.stripWidth(f0)) * mix;
    }

    /** Mean opacity inside the silhouette of strip frame f0 blended by {@code mix} into the next. */
    static double stripSolid(int f0, double mix) {
        return FxAtlas.stripSolid(f0) + (FxAtlas.stripSolid(f0 + 1) - FxAtlas.stripSolid(f0)) * mix;
    }

    /**
     * Sub-piece from fraction u0 to u1 of a–b, sheet v from v0 to v1 (fractions of the tile). Its ends at the piece's ends are the
     * pieces' own numbers, not interpolated to them: a + (b − a)·1 may miss b by a rounding step, and the joint must be one point.
     */
    private static void draw(SmokePuffs.Out out, FarFlightView.Tube a, FarFlightView.Tube b, double u0, double u1, double qa, double qb, float aa,
                             float ab, float v0, float v1, FxAtlas.Sprite sprite, float mix, float shade, float r, float g, float bl, float band) {
        if (u1 - u0 < 1e-4) return;
        double x0 = at(a.x, b.x, u0), y0 = at(a.y, b.y, u0), z0 = at(a.z, b.z, u0);
        double x1 = at(a.x, b.x, u1), y1 = at(a.y, b.y, u1), z1 = at(a.z, b.z, u1);
        hold(out, x0, y0, z0, at(qa, qb, u0), x1, y1, z1, at(qa, qb, u1), v0, v1, sprite, mix, shade, r, g, bl, (float) at(aa, ab, u0),
                (float) at(aa, ab, u1), FxQuads.ENV_STRIP, band);
    }

    /** a to b at fraction u, exactly a at 0 and b at 1. */
    private static double at(double a, double b, double u) {
        return u <= 0 ? a : u >= 1 ? b : a + (b - a) * u;
    }

    // ---------------------------------------------------------------- frame budget

    /**
     * Screens of fill the frame's flipbook smoke may take, strips and cards together: the puff renderer's {@code
     * SmokePuffs.FILL_BUDGET} (about 4.8 ms on the RTX 4060 at 2560×1600). Over it, whole tubes and clouds fade by their rank
     * ({@link #flush}), never single quads: a tube or a cloud fades as one.
     */
    static final double BUDGET = SmokePuffs.FILL_BUDGET;
    /** Time constant of the budget's threshold, s: a tube crossing it fades over about this long. */
    static final double SETTLE = 0.5;
    /**
     * Numbers a held entry keeps. A strip: a (0–2), its half-width (3), b (4–6), its half-width (7), sheet v at a and b (8, 9), mix,
     * shade, colour (10–14), opacity at a and b (15, 16), envelope kind and band (18, 19), the unit across vector at a (20–22) and
     * at b (23–25), the share seen from the side at a and b (26, 27). A card: place (0–2), half-sizes (3, 4), softness (5), lying
     * angle (6), rows shown (7, 8), mix, shade, colour (10–14), opacity (15), sun (16), blur (17), envelope kind (18).
     */
    private static final int Q = 28;
    private static int[] kinds = new int[1024];
    private static long[] keys = new long[1024];
    /** Held kinds: a strip, a card facing the eye, a lying card, a noisy trail strip (technique "ribbon", {@link #ribbon}). */
    private static final int STRIP = 0, CARD = 1, FLAT = 2, RIBBON = 3;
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
    /**
     * Across vectors of the strip being drawn, at a (0–2) and b (3–5), and its envelope t at a and b (6, 7: the distance to the
     * tube's free end in visible half-widths, {@link #END_FAR} where none is near) ({@link SmokePuffs.Out#strip}).
     */
    private static final double[] ACROSS = new double[8];
    /**
     * Envelope t of a strip end that no free tube end is near ({@code fx.fsh} {@code cardEnvelope}: a free end rounds off over
     * one visible half-width; the envelope byte holds up to about 2.5).
     */
    static final double END_FAR = 2.5;
    /** Across vector in the middle of a one-piece tube ({@link #flush}). */
    private static final double[] MID = new double[3];
    /** Strips drawn in the last frame, their fill, the threshold (scenario log). */
    static int lastStrips;
    static double lastFill, lastThreshold;

    private static void hold(SmokePuffs.Out out, double ax, double ay, double az, double ha, double bx, double by, double bz, double hb, float va,
                             float vb, FxAtlas.Sprite sprite, float mix, float shade, float r, float g, float bl, float aa, float ab, int kind, float band) {
        int o = slot(out, STRIP, sprite, key);
        double[] h = held;
        double tx = bx - ax, ty = by - ay, tz = bz - az, tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (tl > 0) {
            tx /= tl;
            ty /= tl;
            tz /= tl;
        }
        // a joint: the tube's previous strip ends where this one starts. One point, one width and one across vector there, about
        // the mean of both axes: each strip turned about its own axis left a wedge gap (a light tick) or a doubled overlap (a dark
        // one) at every joint, a comb where the pieces are short and bend
        int p = count - 1, q = Q * p;
        if (p >= 0 && kinds[p] == STRIP && keys[p] == key && near(h[q + 4], h[q + 5], h[q + 6], ax, ay, az)) {
            ax = h[q + 4];
            ay = h[q + 5];
            az = h[q + 6];
            ha = h[q + 7];
            double px = h[q + 4] - h[q], py = h[q + 5] - h[q + 1], pz = h[q + 6] - h[q + 2], pl = Math.sqrt(px * px + py * py + pz * pz);
            double jx = tx, jy = ty, jz = tz;
            if (pl > 0) {
                jx += px / pl;
                jy += py / pl;
                jz += pz / pl;
            }
            across(jx, jy, jz, ax, ay, az, h, q + 23, q + 27);
            across(jx, jy, jz, ax, ay, az, h, o + 20, o + 26);
        } else {
            across(tx, ty, tz, ax, ay, az, h, o + 20, o + 26);
        }
        across(tx, ty, tz, bx, by, bz, h, o + 23, o + 27);
        h[o] = ax; h[o + 1] = ay; h[o + 2] = az; h[o + 3] = ha; h[o + 4] = bx; h[o + 5] = by; h[o + 6] = bz; h[o + 7] = hb;
        h[o + 8] = va; h[o + 9] = vb; h[o + 10] = mix; h[o + 11] = shade; h[o + 12] = r; h[o + 13] = g; h[o + 14] = bl; h[o + 15] = aa; h[o + 16] = ab;
        h[o + 18] = kind; h[o + 19] = band;
        double fill = heldView == null ? 0 : fillOf(heldView, ax, ay, az, ha, bx, by, bz, hb);
        double d = Math.sqrt(0.25 * ((ax + bx) * (ax + bx) + (ay + by) * (ay + by) + (az + bz) * (az + bz)));
        group(key, fill, Math.max(aa, ab), d);
    }

    /** Whether eye-relative points p and q are one joint (equal but for rounding). */
    private static boolean near(double px, double py, double pz, double qx, double qy, double qz) {
        double tol = 1e-6 * (1 + Math.abs(qx) + Math.abs(qy) + Math.abs(qz));
        return Math.abs(px - qx) <= tol && Math.abs(py - qy) <= tol && Math.abs(pz - qz) <= tol;
    }

    /**
     * The across vector of a strip at its end p (eye-relative) about axis direction t: the unit t × p (the strip faces the eye
     * about its axis there), into h[at…at + 2], and the share seen from the side ({@link #sideOn}) into h[side].
     */
    static void across(double tx, double ty, double tz, double px, double py, double pz, double[] h, int at, int side) {
        double cx = ty * pz - tz * py, cy = tz * px - tx * pz, cz = tx * py - ty * px, cl = Math.sqrt(cx * cx + cy * cy + cz * cz);
        double tl = Math.sqrt(tx * tx + ty * ty + tz * tz), pl = Math.sqrt(px * px + py * py + pz * pz);
        if (!(cl > 1e-9 * tl * pl) || !(cl > 0)) {
            // the eye on the axis: any direction across it (the share seen from the side is 0 there)
            cx = Math.abs(ty) < 0.9 * tl ? tz : -ty;
            cy = Math.abs(ty) < 0.9 * tl ? 0 : tx;
            cz = Math.abs(ty) < 0.9 * tl ? -tx : 0;
            cl = Math.max(Math.sqrt(cx * cx + cy * cy + cz * cz), 1e-12);
            h[side] = 0;
        } else {
            h[side] = sideOn(cl / (tl * pl));
        }
        h[at] = cx / cl;
        h[at + 1] = cy / cl;
        h[at + 2] = cz / cl;
    }

    /**
     * How much of a strip shows at an end whose ray makes an angle of this sine with the strip's axis: 1 seen from the side,
     * fading to 0 as the eye looks along the axis ({@link #EDGE_FROM}, {@link #EDGE_FULL}), where the strip turns edge-on.
     */
    static double sideOn(double sine) {
        double x = Math.clamp((sine - EDGE_FROM) / (EDGE_FULL - EDGE_FROM), 0, 1);
        return x * x * (3 - 2 * x);
    }

    /** Next held entry of this kind: its offset in {@link #held}. */
    private static int slot(SmokePuffs.Out out, int kind, FxAtlas.Sprite sprite, long key) {
        if (count == sprites.length) {
            held = java.util.Arrays.copyOf(held, 2 * Q * count);
            fills = java.util.Arrays.copyOf(fills, 2 * count);
            sprites = java.util.Arrays.copyOf(sprites, 2 * count);
            groupOf = java.util.Arrays.copyOf(groupOf, 2 * count);
            kinds = java.util.Arrays.copyOf(kinds, 2 * count);
            keys = java.util.Arrays.copyOf(keys, 2 * count);
        }
        heldOut = out;
        sprites[count] = sprite;
        kinds[count] = kind;
        keys[count] = key;
        return Q * count;
    }

    /** The held entry joins its tube's or cloud's group: fill and rank (the densest opacity, nearer first). */
    private static void group(long key, double fill, double alpha, double d) {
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
        fills[count] = fill;
        groupFill[gi] += fill;
        // rank: the densest opacity, nearer first (est.: a far faint tube or cloud is the first to give way)
        groupRank[gi] = Math.max(groupRank[gi], alpha / (1 + d / 300));
        count++;
    }

    private static final double[] FACE = new double[12];

    /**
     * A whole-cloud card ({@link SmokePuffs.Out#card}) of cloud {@code key} into the frame's budget: it fades with its cloud
     * ({@link #flush}).
     */
    static void card(SmokePuffs.Out out, long key, double dx, double dy, double dz, double halfA, double halfB, double soft, FxAtlas.Sprite sprite,
                     float mix, float shade, float r, float g, float b, float a, float sun, float blur) {
        card(out, key, dx, dy, dz, halfA, halfB, soft, sprite, 0, 1, FxQuads.ENV_NONE, mix, shade, r, g, b, a, sun, blur);
    }

    /** {@link #card} of rows {@code v0}…{@code v1} of its frame, its opacity shaped by envelope {@code kind} ({@link SmokePuffs.Out#softCard}). */
    static void card(SmokePuffs.Out out, long key, double dx, double dy, double dz, double halfA, double halfB, double soft, FxAtlas.Sprite sprite,
                     float v0, float v1, int kind, float mix, float shade, float r, float g, float b, float a, float sun, float blur) {
        int o = slot(out, CARD, sprite, key);
        double[] h = held;
        h[o] = dx; h[o + 1] = dy; h[o + 2] = dz; h[o + 3] = halfA; h[o + 4] = halfB; h[o + 5] = soft; h[o + 6] = 0; h[o + 7] = v0; h[o + 8] = v1;
        h[o + 10] = mix; h[o + 11] = shade; h[o + 12] = r; h[o + 13] = g; h[o + 14] = b; h[o + 15] = a; h[o + 16] = sun; h[o + 17] = blur; h[o + 18] = kind;
        double fill = 0;
        if (heldView != null) {
            ua.zentix.incoming.client.fx.layer.PuffGeometry.face(dx, dy, dz, halfA, halfB, FACE);
            fill = SmokePuffs.polygonFill(heldView, FACE);
        }
        group(key, fill, a, Math.sqrt(dx * dx + dy * dy + dz * dz));
    }

    /** A lying card ({@link SmokePuffs.Out#softCard}) of cloud {@code key} into the frame's budget, its opacity shaped by envelope {@code kind}. */
    static void flat(SmokePuffs.Out out, long key, double dx, double dy, double dz, double halfA, double halfB, double soft, double angle,
                     FxAtlas.Sprite sprite, int kind, float mix, float shade, float r, float g, float b, float a, float sun, float blur) {
        int o = slot(out, FLAT, sprite, key);
        double[] h = held;
        h[o] = dx; h[o + 1] = dy; h[o + 2] = dz; h[o + 3] = halfA; h[o + 4] = halfB; h[o + 5] = soft; h[o + 6] = angle; h[o + 7] = 0; h[o + 8] = 1;
        h[o + 10] = mix; h[o + 11] = shade; h[o + 12] = r; h[o + 13] = g; h[o + 14] = b; h[o + 15] = a; h[o + 16] = sun; h[o + 17] = blur; h[o + 18] = kind;
        double fill = 0;
        if (heldView != null) {
            ua.zentix.incoming.client.fx.layer.PuffGeometry.flat(dx, dy, dz, halfA, halfB, angle, FACE);
            fill = SmokePuffs.polygonFill(heldView, FACE);
        }
        group(key, fill, a, Math.sqrt(dx * dx + dy * dy + dz * dz));
    }

    /** A strip of cloud {@code key} (a water strike's spray column) into the frame's budget. */
    static void strip(SmokePuffs.Out out, long key, double ax, double ay, double az, double ha, double bx, double by, double bz, double hb, float va,
                      float vb, FxAtlas.Sprite sprite, float mix, float shade, float r, float g, float bl, float aa, float ab, int kind, float band) {
        FlipbookTubes.key = key;
        hold(out, ax, ay, az, ha, bx, by, bz, hb, va, vb, sprite, mix, shade, r, g, bl, aa, ab, kind, band);
    }

    private static final FarSprites.RibbonShape SHAPE = new FarSprites.RibbonShape();

    /**
     * Technique "ribbon": a noisy strip piece of tube {@code tube} (a cloud source's pieces: its seed, {@link #sourced}) into the
     * frame's flipbook budget, with the look {@code noise} ({@link SmokePuffs#setNoise} fields) — the same whole-tube fade over
     * {@link #SETTLE} as the flipbook strips it stands for ({@link #flush}). Under the puff plan's budget a ribbon that does
     * not fit is dropped on the frame its rank falls past the cut: a wide near debris strip vanished on one frame (rig,
     * street 74.93 s). Returns whether the strip lies; joint as {@link SmokePuffs.Out#ribbon} (across at b).
     */
    static boolean ribbon(FarView view, SmokePuffs.Out out, long tube, double ax, double ay, double az, double halfA, float alphaA, int lightA, double bx,
                          double by, double bz, double halfB, float alphaB, int lightB, float r, float g, float b, float[] joint, double[] noise) {
        if (sourced) tube = source;
        FarSprites.RibbonShape q = SHAPE;
        org.joml.Vector3f f = view.forward();
        float j0 = joint[0], j1 = joint[1], j2 = joint[2];
        boolean strip = q.set(view.far(), f.x, f.y, f.z, ax, ay, az, halfA, alphaA, bx, by, bz, halfB, alphaB, joint);
        double fill = q.fill(view, strip);
        if (fill > 0) {
            int o = slot(out, RIBBON, null, tube);
            double[] h = held;
            h[o] = ax; h[o + 1] = ay; h[o + 2] = az; h[o + 3] = bx; h[o + 4] = by; h[o + 5] = bz; h[o + 6] = halfA; h[o + 7] = halfB;
            h[o + 8] = alphaA; h[o + 9] = alphaB; h[o + 10] = lightA; h[o + 11] = lightB; h[o + 12] = r; h[o + 13] = g; h[o + 14] = b;
            h[o + 15] = j0; h[o + 16] = j1; h[o + 17] = j2;
            System.arraycopy(noise, 0, h, o + 18, SmokePuffs.NOISE_FIELDS);
            double mx = 0.5 * (ax + bx), my = 0.5 * (ay + by), mz = 0.5 * (az + bz);
            group(tube, fill, Math.max(Math.max(q.alphaA, q.alphaB), Math.max(q.capAlpha, q.veil)), Math.sqrt(mx * mx + my * my + mz * mz));
        }
        noise[0] = Double.NaN;
        if (strip) {
            joint[0] = q.nx;
            joint[1] = q.ny;
            joint[2] = q.nz;
        } else if (q.cap) joint[0] = Float.NaN;
        return strip;
    }

    /** Across at a of the held ribbon being drawn ({@link #flush}). */
    private static final float[] RIBBON_JOINT = new float[3];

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
            if (kinds[i] == RIBBON) {
                float[] j = RIBBON_JOINT;
                j[0] = (float) h[o + 15];
                j[1] = (float) h[o + 16];
                j[2] = (float) h[o + 17];
                SmokePuffs.ribbonNoise(out, h, o + 18);
                out.ribbon(h[o], h[o + 1], h[o + 2], h[o + 6], (float) (h[o + 8] * w), (int) h[o + 10], h[o + 3], h[o + 4], h[o + 5], h[o + 7],
                        (float) (h[o + 9] * w), (int) h[o + 11], (float) h[o + 12], (float) h[o + 13], (float) h[o + 14], j);
                continue;
            }
            if (kinds[i] == CARD || kinds[i] == FLAT) {
                boolean lying = kinds[i] == FLAT;
                int env = (int) h[o + 18];
                if (env == FxQuads.ENV_NONE && !lying)
                    out.card(h[o], h[o + 1], h[o + 2], h[o + 3], h[o + 4], h[o + 5], sprites[i], (float) h[o + 10], (float) h[o + 11], (float) h[o + 12],
                            (float) h[o + 13], (float) h[o + 14], (float) (h[o + 15] * w), (float) h[o + 16], (float) h[o + 17]);
                else
                    out.softCard(h[o], h[o + 1], h[o + 2], h[o + 3], h[o + 4], h[o + 5], lying, h[o + 6], sprites[i], (float) h[o + 7], (float) h[o + 8],
                            env, (float) h[o + 10], (float) h[o + 11], (float) h[o + 12], (float) h[o + 13], (float) h[o + 14], (float) (h[o + 15] * w),
                            (float) h[o + 16], (float) h[o + 17]);
                continue;
            }
            double[] n = ACROSS;
            System.arraycopy(h, o + 20, n, 0, 6);
            int kind = (int) h[o + 18];
            float alphaA = (float) (h[o + 15] * h[o + 26] * w), alphaB = (float) (h[o + 16] * h[o + 27] * w);
            if (kind != FxQuads.ENV_STRIP) {
                n[6] = -1;
                n[7] = 1;
                emit(out, i, h[o], h[o + 1], h[o + 2], h[o + 3], h[o + 4], h[o + 5], h[o + 6], h[o + 7], h[o + 8], h[o + 9], alphaA, alphaB, n);
                continue;
            }
            // a free tube end (no strip of the tube joins it) rounds off over one visible half-width (the quad's half times the
            // band): cut straight across, a trail's head and tail showed as the square end of a plank
            boolean freeA = !(i > 0 && joins(i - 1, i)), freeB = !(i + 1 < count && joins(i, i + 1));
            double len = Math.sqrt(sq(h[o + 4] - h[o]) + sq(h[o + 5] - h[o + 1]) + sq(h[o + 6] - h[o + 2]));
            double visA = Math.max(h[o + 3] * h[o + 19], 1e-6), visB = Math.max(h[o + 7] * h[o + 19], 1e-6);
            if (freeA && freeB) {
                // both ends free (a tube of one piece): two halves meeting in the middle, each rounding off at its own end
                double mx = 0.5 * (h[o] + h[o + 4]), my = 0.5 * (h[o + 1] + h[o + 5]), mz = 0.5 * (h[o + 2] + h[o + 6]), mh = 0.5 * (h[o + 3] + h[o + 7]);
                double mv = 0.5 * (h[o + 8] + h[o + 9]);
                float am = 0.5f * (alphaA + alphaB);
                double cx = n[0] + n[3], cy = n[1] + n[4], cz = n[2] + n[5], cl = Math.sqrt(cx * cx + cy * cy + cz * cz);
                double[] m = MID;
                if (cl > 1e-9) {
                    m[0] = cx / cl; m[1] = cy / cl; m[2] = cz / cl;
                } else {
                    m[0] = n[0]; m[1] = n[1]; m[2] = n[2];
                }
                double tm = Math.min(0.5 * len / Math.max(visA, visB), END_FAR);
                double bx = n[3], by = n[4], bz = n[5];
                n[3] = m[0]; n[4] = m[1]; n[5] = m[2]; n[6] = 0; n[7] = tm;
                emit(out, i, h[o], h[o + 1], h[o + 2], h[o + 3], mx, my, mz, mh, h[o + 8], mv, alphaA, am, n);
                n[0] = m[0]; n[1] = m[1]; n[2] = m[2]; n[3] = bx; n[4] = by; n[5] = bz; n[6] = tm; n[7] = 0;
                emit(out, i, mx, my, mz, mh, h[o + 4], h[o + 5], h[o + 6], h[o + 7], mv, h[o + 9], am, alphaB, n);
                continue;
            }
            n[6] = freeA ? 0 : freeB ? Math.min(len / visB, END_FAR) : END_FAR;
            n[7] = freeB ? 0 : freeA ? Math.min(len / visA, END_FAR) : END_FAR;
            emit(out, i, h[o], h[o + 1], h[o + 2], h[o + 3], h[o + 4], h[o + 5], h[o + 6], h[o + 7], h[o + 8], h[o + 9], alphaA, alphaB, n);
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

    /** Held strip i from a to b (eye-relative ends and quad half-widths, sheet v, opacity), across vectors and envelope t {@code n}. */
    private static void emit(SmokePuffs.Out out, int i, double ax, double ay, double az, double ha, double bx, double by, double bz, double hb,
                             double va, double vb, float alphaA, float alphaB, double[] n) {
        int o = Q * i;
        double[] h = held;
        out.strip(ax, ay, az, ha, bx, by, bz, hb, (float) va, (float) vb, sprites[i], (float) h[o + 10], (float) h[o + 11], (float) h[o + 12],
                (float) h[o + 13], (float) h[o + 14], alphaA, alphaB, 1, 0, SOFT, (int) h[o + 18], (float) h[o + 19], n);
    }

    /** Whether held strip j starts where held strip i of the same tube ends (one joint, {@link #hold}). */
    private static boolean joins(int i, int j) {
        if (kinds[i] != STRIP || kinds[j] != STRIP || keys[i] != keys[j]) return false;
        int p = Q * i, q = Q * j;
        return near(held[p + 4], held[p + 5], held[p + 6], held[q], held[q + 1], held[q + 2]);
    }

    private static double sq(double v) {
        return v * v;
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
