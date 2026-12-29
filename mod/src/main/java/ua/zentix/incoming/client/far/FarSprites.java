package ua.zentix.incoming.client.far;

import net.minecraft.client.renderer.LightTexture;
import org.joml.Vector3f;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.layer.FxQuads;
import ua.zentix.incoming.client.fx.layer.SourceProbes;
import ua.zentix.incoming.client.render.FarDraw;
import ua.zentix.incoming.client.render.FarModels;
import ua.zentix.incoming.client.render.ProjectilePose;
import ua.zentix.incoming.client.render.WeaponModels;
import ua.zentix.scene.light.Sight;

import java.util.Arrays;

/**
 * All distant things are squares in the shared frame of the effects layer ({@link FxQuads}): trails (as tubes of smoke: {@link SmokeTubes}), projectile
 * models
 * (atlas tiles {@link FarModels}), fireballs and fires — as animation frames and flame puffs; bodies smaller than a few
 * pixels — as circles (projectile bodies smaller than the model, distant balls and torches); light — as halos (glare
 * and veil
 * around flashes, balls and torches, glow). The layer sorts them together with the near particles from
 * far to near by true distance, so a fireball and a model behind a near smoke column are hidden by the smoke,
 * and a launch within ten blocks is in front of the distant columns.
 * Coordinates are relative to the camera; beyond the far plane a point is moved closer at the same angular size,
 * and the layer is told by how many times (by true distance it hides distant things behind terrain and Distant Horizons
 * LOD).
 * <p>
 * Vertex colour is light already multiplied by opacity; alpha is how much of what is behind the sprite is covered.
 * Smoke and body
 * cover and shine in their own colour; hot matter covers and shines; a halo only shines (alpha 0 — addition). Haze of
 * the
 * air is in the opacity ({@link Sight}: L = L₀·t + sky·(1 − t)).
 * <p>
 * Textures ({@code tools/gen_particles.py}, on the layer's sheet): disc {@code far/disc} — solid, soft edge; halo
 * {@code far/glow} — Gaussian, without core; trails — its middle row; fireball — frames {@code fx/particle/fireball},
 * fire — baked frames. How much of the square the texture covers is how much light it carries — the
 * factors
 * {@link #DISC}, {@link #GLOW}, {@link #FIREBALL} convert the radius of a disc of the same luminous flux
 * into the square's half-size ({@code FarSpritesTest}).
 */
public final class FarSprites {
    /**
     * Half-size of the square per radius of a disc of the same flux: the disc {@code far/disc} covers 0.632 of a square
     * (√(π/(4·0.632))),
     * halo {@code far/glow} — 0.133 (peak in the middle — 1).
     */
    public static final double DISC = 1.115, GLOW = 2.43;
    /**
     * Half-size of the fireball frame per its radius: a glowing ball in the frame is 0.72–0.79 half-size (later the
     * smoke
     * bumps are wider).
     */
    public static final double FIREBALL = 1.3;
    /**
     * A fireball is a volume: its frame stands this many radii nearer than the middle, at the front half ({@link
     * #front}).
     * A plane through the middle would from above drop the half nearer the eye into the ground beneath it (a ground
     * ball is a hemisphere,
     * the middle is 0.45 radius above the ground: at 54° it would cut a third of the ball), while a real dome is seen
     * whole from above.
     */
    public static final double BALL_FRONT = 0.5;
    /**
     * A body smaller than this many pixels (radius) is a circle: the shape is not visible, but the light of a point is
     * right; larger — an animation frame.
     */
    private static final double SHAPE_FROM = 2, SHAPE_FULL = 4;
    /**
     * Glare and veil — light scattered in the eye itself: their square is moved toward the eye by this many blocks at
     * the same
     * angular size, and near terrain and buildings do not cut it (otherwise at the edge of a loaded world the halo
     * would end in a
     * straight line).
     * Whether the body itself is covered: in the frame — by what is on screen ({@link SourceProbes}: Minecraft depth
     * and the LOD of
     * Distant Horizons at the source itself); outside the frame — by the caller's rays (beyond the draw distance — by
     * terrain, within it — by blocks).
     */
    static final double EYE = 0.25;
    /**
     * The halo at the eye — in the screen plane at depth {@link #EYE}·cos θ; at the side (θ above ~78°) that is nearer
     * than the Minecraft near
     * plane (0.05), and the square would be cut entirely. The depth is not less than this.
     */
    static final double EYE_DEPTH = 0.1;
    /** A halo in the air ({@link #glow}) — not nearer than this many blocks along the view axis. */
    static final double AIR_NEAR = 1.5;
    /**
     * Softness of the edge at terrain: a puff — {@link FxQuads#SOFT} of the half-size, a body — a quarter of the
     * radius.
     */
    private static final float BODY_SOFT = 0.25f;
    /**
     * The same of a tile laid before the body it stands for ({@link #model}, nearer), per model size: less than what lies between them ({@link
     * FarModels#TILE_RADIUS} less half the size), so that the whole tile covers the body by one share.
     */
    private static final double NEARER_SOFT = 0.05;

    /** Share of its range at which a tile stands that is laid {@code nearer} blocks before its model, over and above the far plane's fold. */
    static double nearer(double d, double nearer) {
        return (d - nearer) / d;
    }

    /** Blocks over which the world behind a tile takes it away ({@link #BODY_SOFT}, {@link #NEARER_SOFT}). */
    static float soft(double size, double half, double nearer) {
        return (float) (nearer > 0 ? NEARER_SOFT * size : half * BODY_SOFT);
    }

    /** Model frames in the atlas. */
    final FarModels models = new FarModels();
    private final float[] tile = new float[FarModels.OUT];
    private FxQuads out;
    private SourceProbes probes;
    private double far, pixel;
    /** Where the camera looks (for the depth of the halo at the eye). */
    private float fx, fy, fz;
    /** How many discs, lights and models are recorded in this frame. */
    private final int[] counts = new int[3];

    /** New frame: quads to out, bright sources to probes. */
    void begin(FarView view, FxQuads out, SourceProbes probes) {
        this.out = out;
        this.probes = probes;
        far = view.far();
        pixel = view.pixel();
        fx = view.forward().x();
        fy = view.forward().y();
        fz = view.forward().z();
        Arrays.fill(counts, 0);
        models.begin();
    }

    public boolean isEmpty() {
        return counts[0] + counts[1] + counts[2] == 0;
    }

    /** How much of each (discs, lights, models) is in the frame — in out, without allocating memory. */
    void counts(int[] into) {
        System.arraycopy(counts, 0, into, 0, counts.length);
    }

    /**
     * A projectile model in pose pose centred at (dx, dy, dz) from the camera: an atlas tile {@link FarModels} as a
     * square across the ray
     * toward it, covers and shines the share a (air haze, visibility above terrain, transition from the point).
     *
     * @param size  model size ({@code FarLook.size})
     * @param camUp top of the screen: the tile is rotated as the screen is
     * @param nearer the tile stands this much nearer than the model, at the same size on the screen; the shader's distance, which softens it by the
     *               world behind, goes by where it stands, only the fold of the far plane is taken back
     * @return false — no model (atlas full, model too close to the camera): a point is needed
     */
    public boolean model(WeaponModels.Look look, ProjectilePose pose, double dx, double dy, double dz, double size, double pixel, Vector3f camUp,
                         float a, double nearer) {
        if (!models.add(look, pose, dx, dy, dz, size, pixel, camUp, tile)) return false;
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz), fold = FarDraw.fold(d, far), k = fold * nearer(d, nearer);
        float x = (float) (dx * k), y = (float) (dy * k), z = (float) (dz * k), h = (float) (tile[FarModels.HALF] * k);
        float rx = tile[FarModels.RIGHT] * h, ry = tile[FarModels.RIGHT + 1] * h, rz = tile[FarModels.RIGHT + 2] * h;
        float ux = tile[FarModels.UP] * h, uy = tile[FarModels.UP + 1] * h, uz = tile[FarModels.UP + 2] * h;
        float u0 = tile[FarModels.U0], v0 = tile[FarModels.V0], u1 = tile[FarModels.U1], v1 = tile[FarModels.V1];
        float c = Math.min(1, a), soft = soft(size, tile[FarModels.HALF], nearer), unfold = (float) fold;
        int light = LightTexture.FULL_BRIGHT;
        // lower-left corner — (u0, v0) of the atlas: the bottom of the atlas is the bottom of the tile
        out.modelTiles(true);
        out.quad((float) d);
        out.vertex(x - rx - ux, y - ry - uy, z - rz - uz, u0, v0, c, c, c, c, soft, unfold, light, 0);
        out.vertex(x + rx - ux, y + ry - uy, z + rz - uz, u1, v0, c, c, c, c, soft, unfold, light, 0);
        out.vertex(x + rx + ux, y + ry + uy, z + rz + uz, u1, v1, c, c, c, c, soft, unfold, light, 0);
        out.vertex(x - rx + ux, y - ry + uy, z - rz + uz, u0, v1, c, c, c, c, soft, unfold, light, 0);
        out.modelTiles(false);
        counts[2]++;
        return true;
    }

    /**
     * A disc of radius radius (of the same flux: the square is {@link #DISC} times larger) of its colour with opacity a
     * over
     * what is behind it: a projectile body, a fireball, a flash core.
     */
    public void disc(double dx, double dy, double dz, double radius, float r, float g, float b, float a) {
        if (billboard(dx, dy, dz, radius * DISC, 0, FxAtlas.disc(), r * a, g * a, b * a, a, (float) radius * BODY_SOFT)) counts[0]++;
    }

    /**
     * A halo in the air that carries the light of a disc of radius radius with brightness a (peak in the middle — a):
     * adds to what
     * is behind it — glow from over a ridge and on clouds. Air at depth deep in front of (dx, dy, dz) glows: the square
     * stands where
     * this air begins — what is nearer, it covers; what is inside, it covers smoothly (soft edge by distance to the
     * world, with DH LOD).
     * At the source's place the square would cut straight through the buildings at the same distance: at night the glow
     * from over a
     * ridge the width of the screen would lie on houses in patches and stripes, and on DH LODs, which the hardware
     * depth does not see, it would lie over them.
     * Glare and veil — at the eye ({@link #EYE}).
     */
    public void glow(double dx, double dy, double dz, double radius, double deep, float r, float g, float b, float a) {
        if (r * a + g * a + b * a < 0.006f) return;
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double cos = (dx * fx + dy * fy + dz * fz) / Math.max(d, 1e-9);
        // no nearer than the camera, any square of the layer fades (fx.fsh: fully visible from 1.5 blocks along the
        // view axis)
        double front = Math.max(d - deep, AIR_NEAR / Math.max(cos, 0.1));
        FxQuads.Part was = out.part(FxQuads.Part.GLARE);
        out.glowShape(true);
        if (front >= d) {
            if (billboard(dx, dy, dz, radius * GLOW, 0, FxAtlas.glow(), r * a, g * a, b * a, 0, 0)) counts[1]++;
        } else {
            double unfold = FarDraw.fold(front, far), k = front / d * unfold;
            out.billboard((float) (dx * k), (float) (dy * k), (float) (dz * k), (float) d, (float) (radius * GLOW * k), 0, FxAtlas.glow(), Math.min(1, r * a),
                    Math.min(1, g * a), Math.min(1, b * a), 0, (float) (d - front), (float) unfold, LightTexture.FULL_BRIGHT, 0);
            counts[1]++;
        }
        out.glowShape(false);
        out.part(was);
    }

    /**
     * A bright body centred at (dx, dy, dz) from the camera with radius radius, brightness seen against the white
     * screen (with eye adaptation
     * and air), colours (r, g, b) ({@link Sight#light}): the core — its own light over what is behind it (overexposure
     * goes to white,
     * dimmer than white — fades and melts: a cooled ball is already smoke), glare and veil — halos of the same colour.
     *
     * @param t     share of light that came through the air: how much the body covers what is behind it
     * @param w     share of the core (visible above terrain, transition to the near picture; 0: the caller draws the body itself)
     * @param glare share of glare and veil: their depth does not cut, so what is covered along the caller's rays is
     * here (in the frame, also
     *              the {@link SourceProbes} probe)
     * @param out   numbers of {@link Sight#light} (5) — for the log
     */
    public void light(double dx, double dy, double dz, double radius, double seen, double t, double pixel, float r, float g, float b, double w,
                      double glare, double[] out) {
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        Sight.light(radius, seen, d, pixel, out);
        if (w > 0) core(dx, dy, dz, out, t, r, g, b, w);
        glare(dx, dy, dz, radius, out, seen, r, g, b, glare, 1);
    }

    /**
     * A bright body with a shape, as {@link #light}: larger than {@link #SHAPE_FULL} pixels — a picture of half-size
     * half (a fireball frame,
     * a flame puff: the colour is in it); smaller than {@link #SHAPE_FROM} — a disc with the same light; between them —
     * a mix.
     * The body and the light at the eye — each with its own share: up close the body is drawn by particles, and glare
     * and veil here.
     *
     * @param radius radius of the glowing body now (light, glare, veil, point), blocks
     * @param half   half-size of the picture, blocks (whether the body grows — in its frames)
     * @param mix    mix of the fire frame with the next (one fragment, with multiplied alpha)
     * @param body   share of the body (visible above terrain, transition to particles, fading)
     * @param left   share of the body not yet melted into its smoke (its soot is lit as it goes)
     * @param glare  share of glare and veil
     * @param shown  the body on screen in the picture (share of white): glare and veil are not brighter — a ball cooled
     * to soot does not dazzle
     * @param hdr    how many times the body is brighter than its picture on screen (the fire frame is shown at its own
     * exposure): glow
     *               ({@code FxBloom}) takes the overexposure, not more than the white point
     */
    public void shaped(double dx, double dy, double dz, double radius, FxAtlas.Sprite sprite, double half, float mix, double seen, double t, double pixel,
                       float r, float g, float b, double body, double left, double glare, double shown, double hdr, double[] out) {
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        Sight.light(radius, seen, d, pixel, out);
        double shape = smoothstep(SHAPE_FROM, SHAPE_FULL, radius / Math.max(d * pixel, 1e-12));
        if (shape < 1) core(dx, dy, dz, out, t, r, g, b, body * (1 - shape));
        float a = (float) (t * body * shape);
        // the fire frame glows (FxBloom: the halo follows the fire's shape, with the model's overexposure against the
        // frame)
        FxQuads.Part was = this.out.part(FxQuads.Part.FIRE);
        this.out.fireballMix(mix, left);
        this.out.emission((float) Math.max(1, hdr));
        if (shape > 0 && billboard(dx, dy, dz, half, fireballRotation(), sprite, a, a, a, a, (float) (radius * BODY_SOFT), BALL_FRONT * radius)) counts[0]++;
        this.out.emission(0);
        this.out.fireballMix(-1);
        this.out.part(was);
        glare(dx, dy, dz, radius, out, seen, r, g, b, glare, shown);
    }

    /**
     * A standing flame, as {@link #shaped}: larger than {@link #SHAPE_FULL} pixels, baked flame frames side by side over the width
     * of its source; smaller than {@link #SHAPE_FROM}, a disc with the same light.
     *
     * @param dy     the flame's foot
     * @param height of the visible flame, blocks; {@code across}: width of its source
     * @param radius of a disc as large as the flame seen from the side
     * @param body   share of the body, {@code shown}: the frames on screen, share of white; {@code frame}: place in the flame loop
     */
    public void flame(double dx, double dy, double dz, double height, double across, double radius, double seen, double t, double pixel,
                      float r, float g, float b, double body, double shown, double frame, double[] out) {
        double mid = dy + 0.5 * height, d = Math.sqrt(dx * dx + mid * mid + dz * dz);
        Sight.light(radius, seen, d, pixel, out);
        double shape = smoothstep(SHAPE_FROM, SHAPE_FULL, radius / Math.max(d * pixel, 1e-12));
        if (body > 0 && shape < 1) core(dx, mid, dz, out, t, r, g, b, body * (1 - shape));
        if (body > 0 && shape > 0) {
            double half = height * FxAtlas.flameHalf(), level = Math.max(Math.sqrt(dx * dx + dz * dz), 1e-6);
            int n = flames(height, across);
            float a = (float) (t * body * shape);
            FxQuads.Part was = this.out.part(FxQuads.Part.FIRE);
            this.out.emission((float) Math.max(1, seen / Math.pow(shown, 2.2)));
            for (int i = 0; i < n; i++) {
                // side by side across the look, each at its own place in the loop
                double side = across * ((i + 0.5) / n - 0.5), at = frame + i * 0.37 * FxAtlas.FLAME_FRAMES;
                this.out.flameMix(FxAtlas.flameMix(at));
                if (billboard(dx - dz / level * side, dy + FxAtlas.flameBase() * half, dz + dx / level * side, half, 0, FxAtlas.flame(at), a, a, a, a,
                        (float) (radius * BODY_SOFT))) counts[0]++;
            }
            this.out.emission(0);
            this.out.flameMix(-1);
            this.out.part(was);
        }
        glare(dx, mid, dz, radius, out, seen, r, g, b, 1, shown);
    }

    /** Flames that stand side by side over a source {@code across} wide: a flame is about half as wide as high (est.), no more than four. */
    static int flames(double height, double across) {
        return Math.clamp(Math.round(2 * across / Math.max(height, 1e-6)), 1, 4);
    }

    /** A baked thermal has a top: a random rotation of the ball would point the flame sideways and down. */
    static float fireballRotation() {
        return 0;
    }

    /**
     * Glare and veil of a bright body ({@link #light}) without the body itself: the body is drawn by the volume (a nuke
     * fireball —
     * in the nuclear light pass, {@code fx_nuke_ball}); the light at the eye is here, with the body's visibility probe ({@link
     * SourceProbes}: world,
     * pall and dust wall, mushrooms in front of it).
     *
     * @param seen  brightness of the body against the white screen (with eye adaptation and air)
     * @param shown the body on screen (share of white): glare and veil are not brighter
     * @param out   numbers of {@link Sight#light} (5)
     */
    public void eyeLight(double dx, double dy, double dz, double radius, double seen, double pixel, float r, float g, float b, double shown,
                         double[] out) {
        eyeLight(dx, dy, dz, radius, seen, pixel, r, g, b, shown, 1, out);
    }

    /**
     * {@link #eyeLight} with its veil part at share {@code veil} (0..1): the nuclear ball by day leaves its veil to the pall
     * composite's eye veil, one model of one phenomenon (DESIGN fireball-light §4.3).
     */
    public void eyeLight(double dx, double dy, double dz, double radius, double seen, double pixel, float r, float g, float b, double shown,
                         double veil, double[] out) {
        Sight.light(radius, seen, Math.sqrt(dx * dx + dy * dy + dz * dz), pixel, out);
        glare(dx, dy, dz, radius, out, seen, r, g, b, 1, shown, veil);
    }

    /**
     * The core of {@link #light} as a disc: its own light over what is behind it; overexposure goes to white, dimmer
     * than white — darker in linear
     * light and to the screen in sRGB ({@link Sight#onScreen}, as a jet and flame tongues up close: at 0.8 of the draw
     * distance without a jump) and melts.
     */
    private void core(double dx, double dy, double dz, double[] o, double t, float r, float g, float b, double w) {
        double s = o[2];
        float[] c = Sight.onScreen(r, g, b, s, (float) w);
        float a = (float) (o[1] * t * Math.min(1, 4 * s) * w);
        // glows (FxBloom) with its own overexposure: the screen showed it white
        FxQuads.Part was = out.part(FxQuads.Part.FIRE);
        out.emission((float) Math.max(1, s));
        if (billboard(dx, dy, dz, o[0] * DISC, 0, FxAtlas.disc(), c[0], c[1], c[2], a, (float) (o[0] * BODY_SOFT))) counts[0]++;
        out.emission(0);
        out.part(was);
    }

    /**
     * Glare and veil of {@link #light} of a body with radius radius as halos of its colour at the eye itself ({@link
     * #EYE}), not brighter than the body on
     * the screen shown: share w — how much of the body is open along the caller's rays; in the frame — also the body's
     * probe ({@link SourceProbes}).
     */
    private void glare(double dx, double dy, double dz, double radius, double[] o, double seen, float r, float g, float b, double w, double shown) {
        glare(dx, dy, dz, radius, o, seen, r, g, b, w, shown, 1);
    }

    private void glare(double dx, double dy, double dz, double radius, double[] o, double seen, float r, float g, float b, double w, double shown,
                       double veil) {
        if (w <= 0) return;
        int probe = probes.add(dx, dy, dz, radius);
        FxQuads.Part was = out.part(FxQuads.Part.GLARE);
        eye(dx, dy, dz, o[3], r, g, b, (float) (Math.min(Math.min(Sight.HALO, Sight.SCATTER * seen), shown) * w), probe);
        if (o[4] > 0 && veil > 0) eye(dx, dy, dz, o[4], r, g, b, (float) (Math.min(Sight.VEIL_PEAK, shown) * w * veil), probe);
        out.part(was);
    }

    /**
     * A halo {@link #glow} moved to the eye: the same rays from the eye, sorted by true distance; depth
     * not less than {@link #EYE_DEPTH} (at the side — farther from the eye); visible as far as the source is seen
     * through the probe probe.
     */
    private void eye(double dx, double dy, double dz, double radius, float r, float g, float b, float a, int probe) {
        if (r * a + g * a + b * a < 0.006f) return;
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double cos = (dx * fx + dy * fy + dz * fz) / Math.max(d, 1e-9);
        double k = Math.max(EYE, EYE_DEPTH / Math.max(cos, 1e-3)) / Math.max(d, 1e-9);
        if (k >= 1) {
            glow(dx, dy, dz, radius, 0, r, g, b, a);
            return;
        }
        out.seenBy(probe);
        out.glowShape(true);
        out.billboard((float) (dx * k), (float) (dy * k), (float) (dz * k), (float) d, (float) (radius * GLOW * k), 0, FxAtlas.glow(), Math.min(1, r * a),
                Math.min(1, g * a), Math.min(1, b * a), 0, 0, (float) k, LightTexture.FULL_BRIGHT, 0);
        out.glowShape(false);
        out.seenBy(0);
        counts[1]++;
    }

    private static double smoothstep(double a, double b, double x) {
        double t = Math.max(0, Math.min(1, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    /** The frame's quads, for smoke tubes. */
    public SmokeTubes.Out quads() {
        return out;
    }

    /**
     * A glowing strip — a torch's jet up close ({@code PlumeRenderer}): corners a, b — at one end, c, d — at the other
     * (from the
     * camera), the light of these ends (on screen, with overexposure to white, multiplied by the share). Across — the
     * profile of the halo
     * {@code far/glow} (soft edge, like blending at a jet's edge), the square is wider by {@link #STRIP_CROSS} times:
     * the light across is
     * the same as for a flat strip of this width (with the disc {@code far/disc} the edge was hard, F6 frames). Only
     * shines (alpha 0):
     * what is behind it stays visible. Sorted by key key (all pieces of one jet have one: its nearest point minus the
     * puffs at the axis):
     * the smoke of its exhaust lies under the fire, not between its pieces; nearer smoke — over it. Glows (the {@code
     * FxBloom} glow):
     * hdr0, hdr1 — brightness of the ends against the white screen before the clip (zero skips bloom) ({@link Sight#onScreen}).
     */
    public void glowStrip(Vector3f a, Vector3f b, Vector3f c, Vector3f d, float r0, float g0, float b0, float r1, float g1, float b1, float soft,
                          float key, float hdr0, float hdr1) {
        if (r0 + g0 + b0 < 0.006f && r1 + g1 + b1 < 0.006f) return;
        widen(a, b);
        widen(d, c);
        double da = a.length(), db = b.length(), dc = c.length(), dd = d.length();
        float ka = (float) FarDraw.fold(da, far), kb = (float) FarDraw.fold(db, far), kc = (float) FarDraw.fold(dc, far), kd = (float) FarDraw.fold(dd, far);
        FxAtlas.Sprite s = FxAtlas.glow();
        float v = s.vMid();
        r0 = Math.min(1, r0);
        g0 = Math.min(1, g0);
        b0 = Math.min(1, b0);
        r1 = Math.min(1, r1);
        g1 = Math.min(1, g1);
        b1 = Math.min(1, b1);
        FxQuads.Part was = out.part(FxQuads.Part.FIRE);
        out.glowShape(true);
        out.quad(key);
        out.emission(hdr0 > 0 ? Math.max(1, hdr0) : 0);
        out.vertex(a.x * ka, a.y * ka, a.z * ka, s.u0(), v, r0, g0, b0, 0, soft, ka, LightTexture.FULL_BRIGHT, 0);
        out.vertex(b.x * kb, b.y * kb, b.z * kb, s.u1(), v, r0, g0, b0, 0, soft, kb, LightTexture.FULL_BRIGHT, 0);
        out.emission(hdr1 > 0 ? Math.max(1, hdr1) : 0);
        out.vertex(c.x * kc, c.y * kc, c.z * kc, s.u1(), v, r1, g1, b1, 0, soft, kc, LightTexture.FULL_BRIGHT, 0);
        out.vertex(d.x * kd, d.y * kd, d.z * kd, s.u0(), v, r1, g1, b1, 0, soft, kd, LightTexture.FULL_BRIGHT, 0);
        out.emission(0);
        out.glowShape(false);
        out.part(was);
        counts[1]++;
    }

    /**
     * How many times the {@code far/glow} strip is wider than a flat one of the same light across: the middle of the
     * disc {@code far/disc} across
     * covers ~0.93 of the width, the halo exp(−(u/0.42)²) — 0.42·√π/2 ≈ 0.372 (share of the width, not an integral over
     * it), ≈ 2.5.
     */
    static final float STRIP_CROSS = (float) (0.93 / (0.42 * Math.sqrt(Math.PI) / 2));

    /** A segment p–q across the jet — wider by {@link #STRIP_CROSS} times than its middle. */
    private static void widen(Vector3f p, Vector3f q) {
        float mx = 0.5f * (p.x + q.x), my = 0.5f * (p.y + q.y), mz = 0.5f * (p.z + q.z);
        p.set(mx + (p.x - mx) * STRIP_CROSS, my + (p.y - my) * STRIP_CROSS, mz + (p.z - mz) * STRIP_CROSS);
        q.set(mx + (q.x - mx) * STRIP_CROSS, my + (q.y - my) * STRIP_CROSS, mz + (q.z - mz) * STRIP_CROSS);
    }

    /**
     * A glowing disc of radius radius facing the camera (a cross-section of a torch's jet end-on, {@code
     * PlumeRenderer}): light (r, g, b)
     * on screen, it only shines; hdr — its brightness against the white screen before the clip (the {@code FxBloom}
     * glow).
     */
    public void glowDisc(double dx, double dy, double dz, double radius, float r, float g, float b, float soft, float hdr) {
        FxQuads.Part was = out.part(FxQuads.Part.FIRE);
        out.emission(Math.max(1, hdr));
        if (billboard(dx, dy, dz, radius * DISC, 0, FxAtlas.disc(), r, g, b, 0, soft)) counts[1]++;
        out.emission(0);
        out.part(was);
    }

    /**
     * A glowing disc in its plane (a cut of a hot nozzle, {@code PlumeRenderer}): centre c from the camera, a and b —
     * its
     * radii along the two axes of the plane (the disc {@code far/disc} of the same flux; the square is {@link #DISC}
     * times larger); at the side
     * it degenerates into a segment, like a real cut. Light (r, g, bl) on screen, it only shines; without softness at
     * terrain: beyond the
     * cut, centimetres away, is the body itself. Sorted by key key; hdr — brightness against the white screen before
     * the clip (the glow
     * {@code FxBloom}).
     */
    public void glowPlate(Vector3f c, Vector3f a, Vector3f b, float r, float g, float bl, float key, float hdr) {
        if (r + g + bl < 0.006f) return;
        FxAtlas.Sprite s = FxAtlas.disc();
        r = Math.min(1, r);
        g = Math.min(1, g);
        bl = Math.min(1, bl);
        FxQuads.Part was = out.part(FxQuads.Part.FIRE);
        out.quad(key);
        out.emission(Math.max(1, hdr));
        plateCorner(c, a, b, -1, -1, s.u0(), s.v0(), r, g, bl);
        plateCorner(c, a, b, -1, 1, s.u0(), s.v1(), r, g, bl);
        plateCorner(c, a, b, 1, 1, s.u1(), s.v1(), r, g, bl);
        plateCorner(c, a, b, 1, -1, s.u1(), s.v0(), r, g, bl);
        out.emission(0);
        out.part(was);
        counts[1]++;
    }

    private void plateCorner(Vector3f c, Vector3f a, Vector3f b, float sa, float sb, float u, float v, float r, float g, float bl) {
        float k = (float) DISC;
        float x = c.x + (a.x * sa + b.x * sb) * k, y = c.y + (a.y * sa + b.y * sb) * k, z = c.z + (a.z * sa + b.z * sb) * k;
        float f = (float) FarDraw.fold(Math.sqrt(x * x + y * y + z * z), far);
        out.vertex(x * f, y * f, z * f, u, v, r, g, bl, 0, 0, f, LightTexture.FULL_BRIGHT, 0);
    }

    /** Distance from the eye (the origin) to a segment from (x0, y0, z0) of length (tx, ty, tz). */
    static double distance(double x0, double y0, double z0, double tx, double ty, double tz) {
        double t2 = tx * tx + ty * ty + tz * tz;
        double u = t2 < 1e-12 ? 0 : Math.max(0, Math.min(1, -(x0 * tx + y0 * ty + z0 * tz) / t2));
        double px = x0 + tx * u, py = y0 + ty * u, pz = z0 + tz * u;
        return Math.sqrt(px * px + py * py + pz * pz);
    }

    /** Square: light (r, g, b) already multiplied by opacity a; with no light and no cover — it is not written. */
    private boolean billboard(double dx, double dy, double dz, double half, float rot, FxAtlas.Sprite sprite, float r, float g, float b, float a,
                              float soft) {
        return billboard(dx, dy, dz, half, rot, sprite, r, g, b, a, soft, 0);
    }

    /** A square of the same angular size moved {@code ahead} blocks nearer the eye ({@link #front}). */
    private boolean billboard(double dx, double dy, double dz, double half, float rot, FxAtlas.Sprite sprite, float r, float g, float b, float a,
                              float soft, double ahead) {
        if (a < 0.002f && r + g + b < 0.006f) return false;
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz), shift = front(d, ahead), unfold = FarDraw.fold(d * shift, far), k = shift * unfold;
        // the vertex colour is a byte: more than 1 would overflow
        out.billboard((float) (dx * k), (float) (dy * k), (float) (dz * k), (float) d, (float) (half * k), rot, sprite, Math.min(1, r), Math.min(1, g),
                Math.min(1, b), Math.min(1, a), soft, (float) unfold, LightTexture.FULL_BRIGHT, 0);
        return true;
    }

    /**
     * How many times nearer to the eye to place a square at distance d so that it stands ahead blocks nearer, with the
     * same
     * angular size (size × the same number); not nearer than {@link #AIR_NEAR}, at the eye itself — in place.
     */
    public static double front(double d, double ahead) {
        if (ahead <= 0 || d <= AIR_NEAR) return 1;
        return Math.max(d - ahead, AIR_NEAR) / d;
    }
}
