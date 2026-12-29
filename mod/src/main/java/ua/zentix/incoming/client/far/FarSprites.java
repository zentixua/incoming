package ua.zentix.incoming.client.far;

import net.minecraft.client.renderer.LightTexture;
import org.joml.Vector3f;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.layer.FxQuads;
import ua.zentix.incoming.client.fx.layer.RibbonNoise;
import ua.zentix.incoming.client.fx.layer.SourceProbes;
import ua.zentix.incoming.client.render.FarDraw;
import ua.zentix.incoming.client.render.FarModels;
import ua.zentix.incoming.client.render.ProjectilePose;
import ua.zentix.incoming.client.render.WeaponModels;
import ua.zentix.scene.light.Sight;

import java.util.Arrays;

/**
 * All distant things are squares in the shared frame of the effects layer ({@link FxQuads}): trails (as ribbons), projectile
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
 * {@code far/glow} — Gaussian, without core; ribbons — its middle row; fireball — frames {@code fx/particle/fireball},
 * fire — baked frames. How much of the square the texture covers is how much light it carries — the
 * factors
 * {@link #DISC}, {@link #GLOW}, {@link #FIREBALL} convert the radius of a disc of the same luminous flux
 * into the square's half-size ({@code FarSpritesTest}).
 */
public final class FarSprites implements SmokeRibbons.Out {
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
    /** Toward the frame's direct light (sun, moon at night: {@code FxSun}), unit; a ribbon's shading takes it per vertex. */
    private float lx, ly = 1, lz;
    /** Direct light's share of the sky's, the ribbons' {@code FxSun.w} (the moon's at night): an end disc shades as its strip. */
    private float lw;
    /** How many puffs, discs, lights, ribbons, models and substance veils at the eye are recorded in this frame. */
    private final int[] counts = new int[5];

    /** New frame: quads to out, bright sources to probes; direct: the ribbons' {@code FxSun.w} ({@code FxLayer.sunLight}). */
    void begin(FarView view, FxQuads out, SourceProbes probes, float direct) {
        this.out = out;
        this.probes = probes;
        far = view.far();
        pixel = view.pixel();
        fx = view.forward().x();
        fy = view.forward().y();
        fz = view.forward().z();
        FarView.Sun sun = view.sun();
        lw = direct;
        float sl = (float) Math.sqrt(sun.x() * sun.x() + sun.y() * sun.y() + sun.z() * sun.z());
        if (sl > 1e-6f) {
            lx = sun.x() / sl;
            ly = sun.y() / sl;
            lz = sun.z() / sl;
        } else {
            lx = lz = 0;
            ly = 1;
        }
        Arrays.fill(counts, 0);
        models.begin();
    }

    public boolean isEmpty() {
        return counts[0] + counts[1] + counts[2] + counts[3] + counts[4] == 0;
    }

    /** How much of each (discs, lights, ribbons, models, veils) is in the frame — in out, without allocating memory. */
    void counts(int[] into) {
        System.arraycopy(counts, 0, into, 0, counts.length);
    }

    /**
     * Veil of cloud material near the eye ({@link SmokeRibbons.Veil}): a full-screen grid at one depth, with opacity,
     * color (optical depth along its ray) and terrain softness (material location along the ray) at each vertex,
     * interpolated linearly; empty cells are not drawn. The mesh blends at the material's depth, not the nearby grid's
     * depth (otherwise the veil from distant budget entries erased the lighting and texture of puffs in front of them),
     * one depth for all its cells ({@link SmokeRibbons.Veil#depth}).
     */
    @Override
    public void veil(SmokeRibbons.Veil veil, int light) {
        FxAtlas.Sprite w = FxAtlas.white();
        float u = (w.u0() + w.u1()) / 2, v = (w.v0() + w.v1()) / 2;
        int n = SmokeRibbons.Veil.N;
        float depth = veil.depth();
        FxQuads.Part was = out.part(FxQuads.Part.VEIL);
        for (int j = 0; j + 1 < n; j++) {
            for (int i = 0; i + 1 < n; i++) {
                int a = SmokeRibbons.Veil.index(i, j), b = SmokeRibbons.Veil.index(i + 1, j), c = SmokeRibbons.Veil.index(i + 1, j + 1),
                        d = SmokeRibbons.Veil.index(i, j + 1);
                if (Math.max(Math.max(veil.alpha(a), veil.alpha(b)), Math.max(veil.alpha(c), veil.alpha(d))) < 0.002f) continue;
                out.quad(depth);
                veilCorner(veil, i, j, a, u, v);
                veilCorner(veil, i, j + 1, d, u, v);
                veilCorner(veil, i + 1, j + 1, c, u, v);
                veilCorner(veil, i + 1, j, b, u, v);
            }
        }
        out.endVeil();
        out.part(was);
        counts[4]++;
    }

    /**
     * A veil vertex: opacity and colour, where its matter lies along the ray ({@link SmokeRibbons.Veil#middle}: the light
     * word, the mode byte and the softness; {@code fx.vsh} for {@link FxQuads#veil}).
     */
    private void veilCorner(SmokeRibbons.Veil veil, int i, int j, int k, float u, float v) {
        float a = Math.min(1, veil.alpha(k));
        // the veil's light is open sky (the only light its caller gives, SmokeRibbons.OPEN_SKY): fx.vsh takes it for the
        // veil mode, whose light word carries where the matter ahead lies; the near part's share in the mode's byte, its
        // width in the softness, the ray's depth beyond the opacity byte in the fog byte
        out.veil(veil.near[k]);
        out.vertex((float) veil.place(i, j, 0), (float) veil.place(i, j, 1), (float) veil.place(i, j, 2), u, v, Math.min(1, veil.r[k] * a),
                Math.min(1, veil.g[k] * a), Math.min(1, veil.b[k] * a), a, SmokeRibbons.Veil.sixteenths(veil.nearWidth[k], 1 / 16.0) / 16f, 1,
                veil.packed(k), (float) SmokeRibbons.Veil.deeperByte(veil.deeper[k]));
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
        counts[3]++;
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

    /**
     * One end of a ribbon piece ({@link #ribbon}), camera-relative: the trail's tube there and how its strip looks. Callers fill it
     * through {@link Ribbons#end}.
     */
    public static final class End {
        public double x, y, z;
        /** Drawn cross-section σ, m, and centre optical depth across (the pixel floor in, {@link Ribbons#end}). */
        public double sigma, tau;
        /** Share of the strip that reaches the eye (the air's haze), the matter's colour per opacity (sRGB), packed world light. */
        public float share, r, g, b;
        /**
         * The smoke's single-scattering albedo after delta-Eddington, ω' (the sun's light through it, {@code fx.fsh} {@code ribbonSun});
         * white smoke unless the caller sets it.
         */
        public float albedo = 0.98f;
        public int light;
        /** Place along the trail's matter, m; its age, ticks; how far it is torn, 0…1; its law width, m (noise scale). */
        public double along, ticks, sparse, width;
        /**
         * Its place in the air it was born in, m from a point of its trail near by ({@code NaN} in x: not known): the pattern of an end-on capsule lies by it ({@link #blob}).
         */
        public double atX = Double.NaN, atY, atZ;
        /**
         * The strip's across vector at this end when it is a mitred node ({@code NaN} in x — none): the bisector of the across vectors
         * of the pieces on both sides, which both take here ({@link RibbonShape#set}), as long as the strip's half-width there grows
         * (1/cos of half the turn: as wide across each piece as elsewhere).
         */
        public float miterX = Float.NaN, miterY, miterZ;
        /**
         * A mitred node's side inside the turn, shortened to keep the pieces' inner sides from folding: the share of the half-width
         * it keeps, signed by the side (+ along the mitre vector, − against it); 0 — both whole.
         */
        public float miterIn;
        /**
         * The strip share every piece meeting at this node takes here ({@link RibbonShape#stripShare}; {@code NaN} — each piece its
         * own): at a mitred node the lesser of the two pieces' own, so a strip piece fades into its end-on neighbour's disc; on a
         * tube's drawn end ({@code SmokeRibbons.taper}) the share of the piece it closes. With each piece's own, a strip running into
         * an end-on piece keeps its full depth up to the node and ends there in a straight cut across its width.
         */
        public float strip = Float.NaN;
        /**
         * A tube's drawn end lies at this node ({@code SmokeRibbons.taper}): nothing beyond it covers the rim of its disc, so a piece
         * here narrowing faster on screen than a strip draws it is its end-on disc ({@link RibbonShape#stripShare}); between
         * pieces of a run the neighbour's strip lies there.
         */
        public boolean tip;
        /**
         * What the piece from this end lays ({@link RibbonShape#set}): {@link #BOTH}, its strip and its end-on capsule;
         * {@link #STRIP}, the strip alone (a sub-piece of a curved piece, {@code FarFlightView.curve}: the piece lays its end-on share
         * as one capsule over its whole span, {@link #CAPSULE}, so splitting shapes its strip only and its matter splits between
         * strip and capsule as the unsplit piece's).
         */
        public byte lays = BOTH;
        public static final byte BOTH = 0, STRIP = 1, CAPSULE = 2;
        /**
         * The strip share the piece drawn into this node this frame had here ({@link RibbonShape#shareB}; {@code NaN} — none): the
         * share its end keeps where the next piece cannot share its across vector ({@code SmokeRibbons.Draw.elbow}). Not stored.
         */
        public float arrive = Float.NaN;
        /** The trail's direction at a mitred node (the pieces' mean, unit; {@code NaN} in x — the piece's own): its shading. */
        public float tanX = Float.NaN, tanY, tanZ;
        /**
         * The share of the direct light an end-on capsule's matter gets ({@link FarSprites#capsuleSun}; {@code NaN} — a strip, lit
         * across its own axes, {@link #sunWord}). Not stored: capsules are laid when their piece is drawn.
         */
        public float sunMean = Float.NaN;

        /** Opacity at the strip's centre as the eye gets it. */
        float alpha() {
            return (float) (share * (1 - Math.exp(-tau)));
        }

        /** Half-width of the strip's quad, m: where its depth falls to {@link RibbonNoise#EDGE_TAU} (the code the shader decodes). */
        double half() {
            return sigma * RibbonNoise.edgeOf(RibbonNoise.code(tau));
        }

        public End copy(End o) {
            x = o.x; y = o.y; z = o.z; sigma = o.sigma; tau = o.tau; share = o.share; r = o.r; g = o.g; b = o.b; light = o.light;
            along = o.along; ticks = o.ticks; sparse = o.sparse; width = o.width; albedo = o.albedo; atX = o.atX; atY = o.atY; atZ = o.atZ;
            miterX = o.miterX; miterY = o.miterY; miterZ = o.miterZ; miterIn = o.miterIn; strip = o.strip; tip = o.tip; lays = o.lays; arrive = o.arrive;
            tanX = o.tanX; tanY = o.tanY; tanZ = o.tanZ; sunMean = o.sunMean;
            return this;
        }
    }

    /**
     * Sine of the angle between a piece and the view ray from which it is a strip whatever its length on screen ({@link RibbonShape#set}),
     * from {@code TILT_FROM} smoothly: from the side a short piece of a wide old trail is a strip, or the discs of neighbouring
     * pieces would lie over each other and thicken the trail.
     */
    static final double TILT_FROM = 0.35, TILT_TO = 0.5;
    /**
     * Narrowing on screen, as a share of the piece's length there, from which a cone is only its end-on disc; a strip up to {@code TILT_TO}. Any
     * trail widens by up to half its length near its start: a cone beginning lower took ordinary pieces for one, and more or less of them with every new cut.
     */
    static final double CONE_TO = 0.8;

    /** Least cosine between a piece's across vector and the previous piece's for the joint to be shared ({@link RibbonShape#set}). */
    static final double JOINT_COS = Math.sqrt(0.5);

    /** Half-width of a Gaussian tube at half its peak depth, σ: √(2 ln 2). */
    static final double HALF_DEPTH = Math.sqrt(2 * Math.log(2));

    /** Ribbon ends from a trail's law ({@link End}): one rule for projectile trails and the strips of smoke sources. */
    public static final class Ribbons {
        private Ribbons() {}

        /**
         * End at (x, y, z) from the eye d away of a Gaussian tube of cross-section σ, m, and extinction e per metre of axis (the law's
         * matter: centre depth across τ₀ = e/(√(2π)σ)); colour per opacity (r, g, b) on screen (sRGB, {@link #colour}), share of it
         * the air passes to the eye, world light, place along the matter, m, its age, ticks; pixel angle pixel, rad. A tube
         * narrower than {@link Sight#MIN_PIXELS} on screen is drawn that wide with its depth lowered by as much: the same matter
         * across, as for every subpixel body ({@link Sight}). Break-up is the law's ({@code TrailModel.torn} of τ₀). presentation:
         * over its last doubling of depth before the visibility threshold ({@code TrailModel.THRESHOLD}…2×) the strip fades to
         * nothing ({@link #FADE_FROM}): there a fully torn trail's clumps carry up to five times the mean depth, and each point
         * crossing the threshold took its clumps off in one frame (centre opacity up to 0.17, `RibbonFadeTest`).
         */
        public static End end(End out, double x, double y, double z, double sigma, double e, float r, float g, float b, double share, int light,
                              double along, double ticks, double pixel) {
            double d = Math.sqrt(x * x + y * y + z * z), tau = sigma > 0 ? e / (Math.sqrt(2 * Math.PI) * sigma) : 0;
            double floor = Sight.MIN_PIXELS * pixel * d / (2 * HALF_DEPTH), drawn = Math.max(sigma, floor);
            out.x = x;
            out.y = y;
            out.z = z;
            out.sigma = drawn;
            out.tau = drawn > 0 ? tau * sigma / drawn * smoothstep(THRESHOLD, FADE_FROM * THRESHOLD, tau) : 0;
            out.share = (float) share;
            out.r = r;
            out.g = g;
            out.b = b;
            out.light = light;
            out.along = along;
            out.ticks = ticks;
            out.atX = Double.NaN;
            out.miterX = Float.NaN;
            out.miterIn = 0;
            out.strip = Float.NaN;
            out.tip = false;
            out.lays = End.BOTH;
            out.arrive = Float.NaN;
            out.tanX = Float.NaN;
            out.sunMean = Float.NaN;
            out.sparse = ua.zentix.incoming.client.fx.plume.TrailModel.torn(tau);
            out.width = 2 * HALF_DEPTH * sigma;
            return out;
        }

        private static final double THRESHOLD = ua.zentix.incoming.client.fx.plume.TrailModel.THRESHOLD;
        /** The strip's depth fades in from the visibility threshold to this many times it ({@link #end}). */
        public static final double FADE_FROM = 2;

        /** Screen colour of a grey matter of albedo ω and depth tau across ({@code Smoke.perOpacity}, to sRGB). */
        public static float colour(double albedo, double tau) {
            return (float) Math.pow(ua.zentix.incoming.client.fx.plume.Smoke.perOpacity(albedo, tau), 1 / 2.2);
        }

        /** Numbers one end takes in a flat record ({@link #write}, {@link #read}). */
        public static final int FIELDS = 27;

        static void write(End e, double[] c, int o) {
            c[o] = e.x;
            c[o + 1] = e.y;
            c[o + 2] = e.z;
            c[o + 3] = e.sigma;
            c[o + 4] = e.tau;
            c[o + 5] = e.share;
            c[o + 6] = e.r;
            c[o + 7] = e.g;
            c[o + 8] = e.b;
            c[o + 9] = e.light;
            c[o + 10] = e.along;
            c[o + 11] = e.ticks;
            c[o + 12] = e.sparse;
            c[o + 13] = e.width;
            c[o + 14] = e.albedo;
            c[o + 15] = e.miterX;
            c[o + 16] = e.miterY;
            c[o + 17] = e.miterZ;
            c[o + 18] = e.miterIn;
            c[o + 19] = e.tanX;
            c[o + 20] = e.tanY;
            c[o + 21] = e.tanZ;
            c[o + 22] = e.strip;
            c[o + 23] = (e.tip ? 1 : 0) + 2 * e.lays;
            c[o + 24] = e.atX;
            c[o + 25] = e.atY;
            c[o + 26] = e.atZ;
        }

        /** End from a flat record, moved by (ox, oy, oz) (a plan replayed at another eye) and its share scaled by keep. */
        static End read(End e, double[] c, int o, double ox, double oy, double oz, double keep) {
            e.x = c[o] + ox;
            e.y = c[o + 1] + oy;
            e.z = c[o + 2] + oz;
            e.sigma = c[o + 3];
            e.tau = c[o + 4];
            e.share = (float) (c[o + 5] * keep);
            e.r = (float) c[o + 6];
            e.g = (float) c[o + 7];
            e.b = (float) c[o + 8];
            e.light = (int) c[o + 9];
            e.along = c[o + 10];
            e.ticks = c[o + 11];
            e.sparse = c[o + 12];
            e.width = c[o + 13];
            e.albedo = (float) c[o + 14];
            e.miterX = (float) c[o + 15];
            e.miterY = (float) c[o + 16];
            e.miterZ = (float) c[o + 17];
            e.miterIn = (float) c[o + 18];
            e.tanX = (float) c[o + 19];
            e.tanY = (float) c[o + 20];
            e.tanZ = (float) c[o + 21];
            e.strip = (float) c[o + 22];
            int flags = (int) c[o + 23];
            e.tip = (flags & 1) != 0;
            e.lays = (byte) (flags >> 1);
            e.atX = c[o + 24];
            e.atY = c[o + 25];
            e.atZ = c[o + 26];
            return e;
        }
    }

    /**
     * A piece of a trail as a strip facing the camera from end a to end b ({@link End}): across it the law's Gaussian tube seen
     * across, with the matter's noise ({@link RibbonNoise}, seed 0…255 of the trail). Across: a perpendicular to the piece and
     * to the view ray; joint on input — across at end a, shared with the previous piece of the same trail (NaN in [0] — none),
     * on output — across at end b.
     * <p>
     * Looking along the piece, the tube is seen end-on: on screen it is shorter than its width, and a strip would degenerate
     * (the perpendicular to a piece and a ray almost parallel is arbitrary; neighbouring pieces lie in a fan of bands with a
     * straight edge). Its cross-section is seen instead: a disc of its width, the piece's length as its thickness along the view.
     * Shorter than the width on screen, the piece is that disc; longer, a strip; between, smoothly ({@link #endOn}). The matter
     * of a tube around the eye is the frame's veil, ray by ray ({@code SmokeRibbons.Draw.holdRibbon}), not the strip
     * ({@link RibbonShape#inside}).
     *
     * @return the piece is written as a strip (joint — new)
     */
    public boolean ribbon(End a, End b, int seed, float[] joint) {
        RibbonShape q = SHAPE;
        FxQuads.Part was = out.part(FxQuads.Part.RIBBONS);
        if (!q.set(far, fx, fy, fz, a, b, joint)) {
            if (q.cap) joint[0] = Float.NaN;
            out.part(was);
            if (q.blobShare > 0) blob(this, a, b, q.blobMatter, q.blobAir, q.blobWA, q.blobWB, q.blobSigma, seed, pixel, lx, ly, lz);
            return false;
        }
        double blobMatter = q.blobMatter, blobShare = q.blobShare, blobSigma = q.blobSigma, blobAir = q.blobAir, blobWA = q.blobWA, blobWB = q.blobWB;
        float soft = (float) Math.max(q.ha / q.ka, q.hb / q.kb), ka = (float) q.ka, kb = (float) q.kb;
        float sa = Math.min(1, q.keepA), sb = Math.min(1, q.keepB);
        out.quad((float) Math.max(q.da, q.db));
        int la = lightWord(q, a, b, true, lx, ly, lz), lb = lightWord(q, a, b, false, lx, ly, lz);
        float am = q.ha * q.uaM, ap = q.ha * q.uaP, bp = q.hb * q.ubP, bm = q.hb * q.ubM;
        float[] c = CORNERS;
        c[0] = q.x0 - q.px * am; c[1] = q.y0 - q.py * am; c[2] = q.z0 - q.pz * am;
        c[3] = q.x0 + q.px * ap; c[4] = q.y0 + q.py * ap; c[5] = q.z0 + q.pz * ap;
        c[6] = q.x1 + q.nx * bp; c[7] = q.y1 + q.ny * bp; c[8] = q.z1 + q.nz * bp;
        c[9] = q.x1 - q.nx * bm; c[10] = q.y1 - q.ny * bm; c[11] = q.z1 - q.nz * bm;
        // projective interpolation across the strip (the "q" of a tapered ribbon's texture, as trail renderers map a trapezoid):
        // the across coordinate is u = d/h, the distance from the axis over the local half-width, which no triangle interpolates
        // linearly where the two ends differ in width (a widening trail, ends moved nearer by different factors): split on a
        // diagonal, the profile kinks along it and each piece draws a straight hard wedge. The GPU weights a vertex by 1/its depth;
        // moving each end along its rays to depth ∝ 1/its half-width (on screen nothing moves) weights it by its width, so u·h and h
        // interpolate linearly and their ratio is u at every pixel. One factor per node end: neighbours agree along their shared
        // edge. The ends only move nearer (the unfold word carries it back to the real distance, as for ka, kb)
        double hMin = Math.min(q.ha, q.hb);
        float fa = q.ha > 0 ? (float) Math.min(1, Math.max(Math.max(MIN_UNFOLD, hMin / q.ha), MIN_WORD / q.ka)) : 1;
        float fb = q.hb > 0 ? (float) Math.min(1, Math.max(Math.max(MIN_UNFOLD, hMin / q.hb), MIN_WORD / q.kb)) : 1;
        for (int k = 0; k < 6; k++) c[k] *= fa;
        for (int k = 6; k < 12; k++) c[k] *= fb;
        float[] u = ACROSS_U;
        u[0] = -q.uaM;
        u[1] = q.uaP;
        u[2] = q.ubP;
        u[3] = -q.ubM;
        // the layer draws a quad as two triangles split on its corners 0–2: a corner pulled in past that diagonal (a mitre's
        // shortened inner side) makes the quad concave, and the split then lays a triangle outside it, at the strip's full depth
        // up to the diagonal (a straight cut) and folded back over its neighbour; split at the reflex corner instead
        int first = reflex(c) % 2;
        float scaleA = (float) RibbonNoise.scale(a.width), scaleB = b.width == a.width ? scaleA : (float) RibbonNoise.scale(b.width);
        float shadeA = shadeCode(a.albedo), shadeB = b.albedo == a.albedo ? shadeA : shadeCode(b.albedo);
        for (int i = 0; i < 4; i++) {
            int k = (first + i) & 3;
            boolean atA = k < 2;
            End e = atA ? a : b;
            float s = atA ? sa : sb;
            if (i == 0 || k == 0 || k == 2) out.ribbon(atA ? q.tauA : q.tauB, atA ? scaleA : scaleB, (float) e.sparse, e.ticks, seed);
            out.vertex(c[3 * k], c[3 * k + 1], c[3 * k + 2], u[k], (float) e.along, Math.min(1, e.r) * s, Math.min(1, e.g) * s, Math.min(1, e.b) * s,
                    s, soft, atA ? ka * fa : kb * fb, atA ? la : lb, atA ? shadeA : shadeB);
        }
        out.glowShape(false);
        out.part(was);
        counts[2]++;
        joint[0] = q.nx;
        joint[1] = q.ny;
        joint[2] = q.nz;
        if (blobShare > 0) {
            float jx = q.nx, jy = q.ny, jz = q.nz;
            blob(this, a, b, blobMatter, blobAir, blobWA, blobWB, blobSigma, seed, pixel, lx, ly, lz);
            joint[0] = jx;
            joint[1] = jy;
            joint[2] = jz;
        }
        return true;
    }

    /**
     * The end-on share of the piece a–b: its matter ({@code matter}, τ·m) as a soft capsule of the strip's own material over the
     * piece's span on screen (the standard way a camera-facing ribbon renderer keeps a trail seen along itself: overlapping soft
     * sprites where the ribbon degenerates, each fading into the next). Across the view ray along the piece's span
     * ({@link #blobNodes}: neighbours sum to the strip's even depth, seen end-on round), Gaussian of the tube's σ across, one light
     * for its whole body ({@link #capsuleSun}, {@code CapsuleLightTest}), noise and colour its own: from the side it is the strip,
     * seen along it gathers the piece's
     * length, so the crossfade ({@link RibbonShape#stripShare}) shows no seam and a column seen from under it stays one soft body.
     */
    static void blob(SmokeRibbons.Out out, End a, End b, double matter, double air, double wa, double wb, double sigma, int seed, double pixel,
                     double lx, double ly, double lz) {
        double[] axis = BLOB_AXIS;
        if (!blobAxis(a, b, axis)) return;
        double mx = axis[0], my = axis[1], mz = axis[2], ux = axis[3], uy = axis[4], uz = axis[5];
        End c = BLOB_C, p = BLOB_P, n = BLOB_N;
        c.copy(a);
        c.x = mx;
        c.y = my;
        c.z = mz;
        c.sigma = sigma;
        c.share = (float) air;
        c.r = 0.5f * (a.r + b.r);
        c.g = 0.5f * (a.g + b.g);
        c.b = 0.5f * (a.b + b.b);
        // where its middle lies across the view ray: capsules one behind another then show one pattern, and as a trail widens and its pieces are cut anew, the
        // new ones have the old ones' (by the place along the trail each cut changed it in one frame)
        c.along = Double.isNaN(a.atX) ? 0.5 * (a.along + b.along)
                : (a.atX + 0.5 * (b.x - a.x)) * ux + (a.atY + 0.5 * (b.y - a.y)) * uy + (a.atZ + 0.5 * (b.z - a.z)) * uz;
        c.ticks = 0.5 * (a.ticks + b.ticks);
        c.width = 0.5 * (a.width + b.width);
        c.sparse = 0.5 * (a.sparse + b.sparse);
        c.strip = 1;
        c.tip = false;
        c.lays = End.BOTH;
        c.miterX = c.miterY = c.miterZ = Float.NaN;
        c.miterIn = 0;
        c.tanX = Float.NaN;
        float[] joint = BLOB_JOINT;
        joint[0] = Float.NaN;
        double[] xs = BLOB_X, taus = BLOB_TAU;
        int nodes = blobNodes(matter, sigma, axis[6], blobPieces(sigma, axis, pixel), xs, taus);
        double h = axis[6];
        // one light for the whole capsule, the frame's sun around the piece's own axis at the tube's depth across (the light
        // crosses the tube from the side, as the strip's; the capsule's depth along the view ray gathers the piece's length)
        c.sunMean = (float) capsuleSun(b.x - a.x, b.y - a.y, b.z - a.z, lx, ly, lz, 0.5 * (a.tau + b.tau), shadeCode(c.albedo));
        // from one tip along the piece's span on screen to the other, at the share the strip leaves there (1 − its share at a,
        // to 1 − its share at b: a capsule meeting a strip's node takes there what the strip leaves, so the two sum whole)
        blobNode(p, c, xs[0], taus[0], ux, uy, uz);
        leave(p, air, leaves(xs[0], h, wa, wb));
        for (int j = 1; j < nodes; j++) {
            blobNode(n, c, xs[j], taus[j], ux, uy, uz);
            leave(n, air, leaves(xs[j], h, wa, wb));
            if (xs[j] - xs[j - 1] > 1e-6 * sigma) out.ribbon(p, n, seed, joint);
            End swap = p;
            p = n;
            n = swap;
        }
    }

    /** A capsule's node keeps {@code share} of its depth. */
    private static void leave(End n, double air, double share) {
        n.share = (float) layer(air, n.tau, share);
        n.tau *= (float) share;
    }

    /**
     * What a layer holding {@code share} of a piece's depth {@code tau} is drawn with in place of the piece's own {@code air} (haze before it, budget,
     * eye in the smoke): the light the whole piece lets through is the product of what its layers let through, each to the power of its share. With
     * {@code air} on every layer two halves of a dense trail in haze covered 1 − (1 − air)² instead of air.
     */
    static double layer(double air, double tau, double share) {
        if (air >= 1 || air <= 0 || share >= 1 || !(tau * share > 1e-6)) return air;
        return -Math.expm1(share * Math.log1p(air * Math.expm1(-tau))) / -Math.expm1(-tau * share);
    }

    /**
     * The blob's centre (the piece's middle) and its direction along, across the view ray at the centre: the piece's direction
     * there, exactly end-on the world's vertical across the ray; and half its span on screen, m at the centre (the piece across the
     * ray); into out (x y z, ux uy uz, h). False — the piece is at the eye.
     */
    static boolean blobAxis(End a, End b, double[] out) {
        double tx = b.x - a.x, ty = b.y - a.y, tz = b.z - a.z, tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
        double mx = 0.5 * (a.x + b.x), my = 0.5 * (a.y + b.y), mz = 0.5 * (a.z + b.z), ml = Math.sqrt(mx * mx + my * my + mz * mz);
        if (!(ml > 1e-9)) return false;
        double rx = mx / ml, ry = my / ml, rz = mz / ml;
        double ux = tx, uy = ty, uz = tz, along = ux * rx + uy * ry + uz * rz;
        ux -= along * rx;
        uy -= along * ry;
        uz -= along * rz;
        double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
        out[6] = 0.5 * ul;
        if (ul < 1e-3 * Math.max(tl, 1e-9)) {
            ux = -ry * rx;
            uy = 1 - ry * ry;
            uz = -ry * rz;
            ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
            if (ul < 1e-6) {
                ux = 1;
                uy = uz = 0;
                ul = 1;
            }
        }
        out[0] = mx;
        out[1] = my;
        out[2] = mz;
        out[3] = ux / ul;
        out[4] = uy / ul;
        out[5] = uz / ul;
        return true;
    }

    /**
     * The nodes of {@link #blob} along its axis: place x, m from its centre, and depth, into xs and taus (sorted along); their
     * count. The piece's matter {@code matter} (its strip's depth × its length, τ·m) spread along as C(x + h) − C(x − h) over the
     * span 2h: C a smoothstep from 0 to 1 over ±{@link #BLOB_RAMP}σ. Pieces meeting on screen share a junction, where one's
     * C falls as the next one's rises, so a chain of them sums to the strip's even depth (Gaussian tails each holding its
     * full depth at the junction doubled it there: a dark ring between beads); seen end-on (h → 0) the profile is C's slope,
     * spread as the tube's Gaussian across ({@link #BLOB_RAMP}).
     */
    static int blobNodes(double matter, double sigma, double h, double[] xs, double[] taus) {
        return blobNodes(matter, sigma, h, BLOB_RAMP_PIECES, xs, taus);
    }

    /** {@link #blobNodes} with n pieces a ramp. */
    static int blobNodes(double matter, double sigma, double h, int n, double[] xs, double[] taus) {
        double r = BLOB_RAMP * sigma, hh = Math.max(h, 1e-3 * r);
        int k = 0;
        for (int j = 0; j <= n; j++) xs[k++] = -hh + r * (-1 + 2.0 * j / n);
        for (int j = 0; j <= n; j++) xs[k++] = hh + r * (-1 + 2.0 * j / n);
        java.util.Arrays.sort(xs, 0, k);
        for (int j = 0; j < k; j++) taus[j] = matter * (ramp((xs[j] + hh) / r) - ramp((xs[j] - hh) / r)) / (2 * hh);
        // the two ramps' nodes fall together wherever the span 2h is near a multiple of a ramp step (end-on, h → 0, all of them):
        // a piece between two such nodes, millimetres long and metres wide, folded into a bow-tie on screen and drew a line
        // where it straddled a pixel row. They become one node at their middle, its depth keeping the matter of the pieces
        // around it (the drawn profile is linear between nodes)
        int m = 0;
        for (int j = 0; j < k; j++) {
            if (m == 0 || xs[j] - xs[m - 1] >= BLOB_MERGE * r) {
                xs[m] = xs[j];
                taus[m++] = taus[j];
                continue;
            }
            double xa = m >= 2 ? xs[m - 2] : xs[m - 1], ta = m >= 2 ? taus[m - 2] : 0;
            double xb = j + 1 < k ? xs[j + 1] : xs[j], tb = j + 1 < k ? taus[j + 1] : 0;
            double x1 = xs[m - 1], t1 = taus[m - 1], x2 = xs[j], t2 = taus[j], xm = 0.5 * (x1 + x2);
            double held = 0.5 * ((ta + t1) * (x1 - xa) + (t1 + t2) * (x2 - x1) + (t2 + tb) * (xb - x2));
            xs[m - 1] = xm;
            taus[m - 1] = xb > xa ? Math.max(0, (2 * held - ta * (xm - xa) - tb * (xb - xm)) / (xb - xa)) : 0.5 * (t1 + t2);
        }
        k = m;
        return k;
    }

    /**
     * Pieces of each ramp of the blob on {@link #blobAxis} axis, pixel angle pixel: one where the two ramps lie apart (the span's
     * half-length past the ramp's, so every node sits on a ramp's end and the linear ramps keep the matter whole) and a ramp spans
     * under {@link #BLOB_SMOOTH_PX} on screen (its smoothstep drawn linear is off by 0.096 of its depth, unseen there); else
     * {@link #BLOB_RAMP_PIECES}. Overlapping ramps (a piece seen along itself) need their inner nodes: on one piece the nodes
     * miss the centre, where all the depth is, and an end-on piece drew 0.3 % of its matter.
     */
    static int blobPieces(double sigma, double[] axis, double pixel) {
        double d = Math.sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]), r = BLOB_RAMP * sigma;
        return axis[6] >= r && 2 * r < BLOB_SMOOTH_PX * pixel * d ? 1 : BLOB_RAMP_PIECES;
    }

    /** The deepest of {@link #blobNodes}: the blob's centre depth. */
    static double blobPeak(double matter, double sigma, double h) {
        double r = BLOB_RAMP * sigma, hh = Math.max(h, 1e-3 * r);
        return matter * (ramp(hh / r) - ramp(-hh / r)) / (2 * hh);
    }

    /** The share of the piece the strip leaves at x along a span of half-length h: wa at its start, wb at its end, linear. */
    private static double leaves(double x, double h, double wa, double wb) {
        double t = h > 1e-9 ? Math.clamp((x + h) / (2 * h), 0, 1) : 0.5;
        return wa + (wb - wa) * t;
    }

    /** Smoothstep from 0 at u = −1 to 1 at u = 1. */
    private static double ramp(double u) {
        double t = Math.clamp((u + 1) / 2, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /**
     * Half-length of {@link #blobNodes}' ramp, σ: the slope of a smoothstep over ±r has the variance r²/5, the tube's σ² at √5, so
     * a piece seen end-on is as round along as across.
     */
    static final double BLOB_RAMP = Math.sqrt(5);
    /**
     * Nodes of {@link #blobNodes} nearer than this share of the ramp's half-length are one: a twentieth of a ramp piece (0.056σ);
     * the merged profile keeps the matter and stays within 1 % of the peak depth ({@code TubeEndTest.blobNodesNeverFallTogether}).
     */
    static final double BLOB_MERGE = 0.025;
    /** Pieces of each {@link #blobNodes} ramp ({@link #blobPieces}): its smoothstep drawn linear is off by 0.035 of its depth. */
    static final int BLOB_RAMP_PIECES = 4;
    /** Screens below which a blob's fill is its bounding box ({@code RibbonShape.fill}): a thousand of them miss a tenth of a screen. */
    static final double BLOB_FILL_BOUND = 1e-4;
    /** A ramp spanning fewer pixels than this is one piece ({@link #blobPieces}). */
    static final double BLOB_SMOOTH_PX = 12;

    /** Node of {@link #blob} at x along u from its centre c, depth tau. */
    private static void blobNode(End into, End c, double x, double tau, double ux, double uy, double uz) {
        into.copy(c);
        into.x += ux * x;
        into.y += uy * x;
        into.z += uz * x;
        into.along += x;
        into.tau = (float) tau;
    }

    /** {@link #blob}'s nodes and joint (the render thread, as {@link #SHAPE}; a blob's pieces lay no blob of their own). */
    private static final End BLOB_C = new End(), BLOB_P = new End(), BLOB_N = new End();
    private static final float[] BLOB_JOINT = new float[3];
    private static final double[] BLOB_AXIS = new double[7], BLOB_X = new double[2 * BLOB_RAMP_PIECES + 2], BLOB_TAU = new double[2 * BLOB_RAMP_PIECES + 2];

    private static final RibbonShape SHAPE = new RibbonShape();
    /** {@link #ribbon}'s corners, x y z each (the render thread). */
    private static final float[] CORNERS = new float[12];
    /** {@link #ribbon}'s corners' across coordinates (the render thread). */
    private static final float[] ACROSS_U = new float[4];

    /**
     * The nearest a ribbon end moves for its projective weight (its width against the piece's narrower end, ≥ 1/8), and the least
     * unfold word it leaves with an end already moved nearer ({@link FarDraw#fold}): the word is a 15-bit share, so the real
     * distance it carries back stays within ~1.5 % (presentation bound, est.).
     */
    private static final double MIN_UNFOLD = 0.125, MIN_WORD = 0.02;

    /**
     * The corner of the quad c (four corners x y z, relative to the eye, in order around it) at which it is concave as seen from the
     * eye: the turn there has the other sign than at the rest; 0 — none (convex, or no single such corner).
     */
    static int reflex(float[] c) {
        int pos = 0, neg = 0, lastPos = 0, lastNeg = 0;
        for (int k = 0; k < 4; k++) {
            int p = 3 * ((k + 3) & 3), m = 3 * k, n = 3 * ((k + 1) & 3);
            // orientation on screen of the corner's turn: the triple product of the three corners seen from the eye
            double ax = c[p], ay = c[p + 1], az = c[p + 2], bx = c[m], by = c[m + 1], bz = c[m + 2], dx = c[n], dy = c[n + 1], dz = c[n + 2];
            double t = ax * (by * dz - bz * dy) - ay * (bx * dz - bz * dx) + az * (bx * dy - by * dx);
            if (t > 0) {
                pos++;
                lastPos = k;
            } else if (t < 0) {
                neg++;
                lastNeg = k;
            }
        }
        if (pos == 3 && neg == 1) return lastNeg;
        if (neg == 3 && pos == 1) return lastPos;
        return 0;
    }

    /**
     * The light word ({@link #sunWord}, {@link #meanWord}) of strip piece a–b laid as {@code q} at its end a ({@code atA}) or b. A node
     * without a tangent of its own (a trail's end) takes the piece's direction as its ends lie, not as laid (each pulled in front of
     * the far plane by its own factor, the laid chord turns): the direction the tube's end beside it is lit by
     * ({@code SmokeRibbons.taper}). Lit by the laid chord, an ICBM column at 1.5 km and its end took different light at their shared
     * node, a step across the column there ({@code TubeEndTest.anEndIsLitAsThePieceItCloses}).
     */
    static int lightWord(RibbonShape q, End a, End b, boolean atA, float lx, float ly, float lz) {
        End e = atA ? a : b;
        if (!Float.isNaN(e.sunMean)) return meanWord(e.light, e.sunMean);
        boolean own = !Float.isNaN(e.tanX);
        float tx = own ? e.tanX : (float) (b.x - a.x), ty = own ? e.tanY : (float) (b.y - a.y), tz = own ? e.tanZ : (float) (b.z - a.z);
        return atA ? sunWord(e.light, q.px, q.py, q.pz, tx, ty, tz, q.x0, q.y0, q.z0, lx, ly, lz)
                : sunWord(e.light, q.nx, q.ny, q.nz, tx, ty, tz, q.x1, q.y1, q.z1, lx, ly, lz);
    }

    /**
     * A ribbon vertex's fog byte (ribbons take no Minecraft fog): the two-stream parameter s = √((1 − ω')/(1 − ω'g')) of its
     * smoke, from which {@code fx.fsh} {@code ribbonSun} takes the thick layer's R∞ and the attenuation k ({@link RibbonNoise#sunShare}).
     */
    static float shadeCode(float albedo) {
        double w = Math.clamp(albedo, 0, 1), g = RibbonNoise.SUN_G;
        return (float) Math.sqrt((1 - w) / (1 - w * g));
    }

    /**
     * A ribbon vertex's light word ({@code UV2}, decoded in {@code fx.vsh}): its world light levels (block, sky: 4 bits each) and
     * the direct light's part across the tube in the strip's own axes at this end, the shading's geometry ({@code fx.fsh}
     * {@code ribbonSun}, {@code ribbonSunLump}): signed bytes, bits 8–15 its part toward the eye's far side, 16–23 along the
     * strip's across vector (u = +1), 24–31 along the trail. The axes are this end's across vector {@code s} (shared with the neighbouring
     * piece at a joint), the piece's direction {@code t} and the vector across both pointing away from the eye; the parts
     * interpolate smoothly over the quad. Taken from the screen derivatives of each fragment, the axes differ between the
     * quad's two triangles wherever its ends differ in width or across vector: the shading steps along every quad's diagonal
     * (triangular facets).
     */
    static int sunWord(int light, float sx, float sy, float sz, float tx, float ty, float tz, float vx, float vy, float vz, float lx, float ly,
                       float lz) {
        double wx = sy * tz - sz * ty, wy = sz * tx - sx * tz, wz = sx * ty - sy * tx, w = Math.sqrt(wx * wx + wy * wy + wz * wz);
        double across = lx * sx + ly * sy + lz * sz, away = 0, tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
        double along = tl > 1e-9 ? (lx * tx + ly * ty + lz * tz) / tl : 0;
        if (w > 1e-9) {
            if (wx * vx + wy * vy + wz * vz < 0) w = -w;
            away = (lx * wx + ly * wy + lz * wz) / w;
        }
        int block = Math.clamp((light & 0xFFFF) >> 4, 0, 15), sky = Math.clamp((light >>> 16 & 0xFFFF) >> 4, 0, 15);
        return block | sky << 4 | (signedByte(away) & 0xFF) << 8 | (signedByte(across) & 0xFF) << 16 | (signedByte(along) & 0xFF) << 24;
    }

    /**
     * The share of the direct light an end-on capsule's matter gets: the strip's law ({@link RibbonNoise#sunShare}) at the tube's
     * centre depth {@code tau} and smoke parameter {@code s}, its matter's mean over the cross-section and over every side the light
     * can come from around the piece's direction t (the light l, unit). A strip is lit across the axes the eye sees its tube
     * from; a capsule stands where the piece runs along the view ray, so its axes across are only the wobble of the piece's
     * direction on screen, which turns from one capsule to the next: lit across them, overlapping capsules turn their dark halves
     * different ways, and a column seen along itself is a stack of crescents with hard rims (rings, beads). The mean depends on
     * the angle between the light and the axis and the depth across alone, so neighbouring capsules agree; the end-on body has no
     * sunlit side (a strip beside it keeps its own).
     */
    static double capsuleSun(double tx, double ty, double tz, double lx, double ly, double lz, double tau, double s) {
        double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
        double along = tl > 1e-9 ? (lx * tx + ly * ty + lz * tz) / tl : 0, f = Math.sqrt(Math.max(0, 1 - along * along));
        // a table over the light's angle, the depth (log) and s: the law costs ~10 µs a capsule (56 two-stream solutions)
        double fi = Math.clamp(f, 0, 1) * (CAPSULE_F - 1);
        double ti = (Math.log(Math.clamp(tau, CAPSULE_TAU_MIN, CAPSULE_TAU_MAX)) - LOG_TAU_MIN) / (LOG_TAU_MAX - LOG_TAU_MIN) * (CAPSULE_T - 1);
        double sf = Math.clamp(s, 0, 1) * (CAPSULE_S - 1);
        int f0 = Math.min((int) fi, CAPSULE_F - 2), t0 = Math.min((int) ti, CAPSULE_T - 2), s0 = Math.min((int) sf, CAPSULE_S - 2);
        double wf = fi - f0, wt = ti - t0, ws = sf - s0;
        return (1 - ws) * capsuleSlice(s0, t0, f0, wt, wf) + ws * capsuleSlice(s0 + 1, t0, f0, wt, wf);
    }

    /** {@link #capsuleSun}'s table at s node si, bilinear in depth and light across. */
    private static double capsuleSlice(int si, int t0, int f0, double wt, double wf) {
        return (1 - wt) * ((1 - wf) * capsuleNode(si, t0, f0) + wf * capsuleNode(si, t0, f0 + 1))
                + wt * ((1 - wf) * capsuleNode(si, t0 + 1, f0) + wf * capsuleNode(si, t0 + 1, f0 + 1));
    }

    /** {@link #capsuleSun}'s table node (filled at first use; a race writes the same value). */
    private static double capsuleNode(int si, int ti, int fi) {
        int k = (si * CAPSULE_T + ti) * CAPSULE_F + fi;
        float v = CAPSULE_TABLE[k];
        if (Float.isNaN(v)) {
            double tau = Math.exp(LOG_TAU_MIN + ti * (LOG_TAU_MAX - LOG_TAU_MIN) / (CAPSULE_T - 1));
            v = (float) capsuleLaw(fi / (double) (CAPSULE_F - 1), tau, si / (double) (CAPSULE_S - 1));
            CAPSULE_TABLE[k] = v;
        }
        return v;
    }

    /** The law {@link #capsuleSun} tabulates: the strip's share over the tube's section and a whole turn of sides, f the light across. */
    static double capsuleLaw(double f, double tau, double s) {
        double lit = 0, weight = 0;
        for (int i = 0; i < CAPSULE_Y.length; i++) {
            double y = CAPSULE_Y[i], w = 1 - Math.exp(-tau * Math.exp(-0.5 * y * y));
            for (int k = 0; k < CAPSULE_SIDES; k++) {
                double phi = 2 * Math.PI * (k + 0.5) / CAPSULE_SIDES;
                lit += w * RibbonNoise.sunShare(y, tau, Math.cos(phi), Math.sin(phi), f, s, 1, 0);
                weight += w;
            }
        }
        return weight > 0 ? lit / weight : 1;
    }

    /** {@link #capsuleSun}'s table, interpolated in all three: light across in 32 steps, depth 10⁻³ to the strip code's {@link RibbonNoise#TAU_MAX} in 100 log steps, s in 63. */
    private static final int CAPSULE_F = 33, CAPSULE_T = 101, CAPSULE_S = 64;
    private static final double CAPSULE_TAU_MIN = 1e-3, CAPSULE_TAU_MAX = RibbonNoise.TAU_MAX, LOG_TAU_MIN = Math.log(CAPSULE_TAU_MIN), LOG_TAU_MAX = Math.log(CAPSULE_TAU_MAX);
    private static final float[] CAPSULE_TABLE = new float[CAPSULE_S * CAPSULE_T * CAPSULE_F];

    static {
        java.util.Arrays.fill(CAPSULE_TABLE, Float.NaN);
    }

    /** {@link #capsuleSun}'s places across, σ (the tube to its 3σ edge), and its sides of the light around the axis: a whole turn. */
    private static final double[] CAPSULE_Y = {-2.25, -1.5, -0.75, 0, 0.75, 1.5, 2.25};
    private static final int CAPSULE_SIDES = 8;

    /**
     * A capsule vertex's light word: the world light levels as {@link #sunWord}'s, the direct light's share in its byte toward the
     * far side and −128 in its byte along the trail (a part of a unit vector never takes it): {@code fx.fsh} lights the fragment
     * by that share instead of the tube's own axes.
     */
    static int meanWord(int light, float share) {
        int block = Math.clamp((light & 0xFFFF) >> 4, 0, 15), sky = Math.clamp((light >>> 16 & 0xFFFF) >> 4, 0, 15);
        return block | sky << 4 | (signedByte(share) & 0xFF) << 8 | 0x80 << 24;
    }

    /** A part of a unit vector, −1…1, as a signed byte (×127). */
    private static int signedByte(double v) {
        return (int) Math.round(Math.clamp(v, -1, 1) * 127);
    }

    /**
     * What a ribbon piece ({@link #ribbon}) draws — one geometry for drawing and checks: ends (moved nearer,
     * {@link FarDraw#fold}), cross-sections at the ends, quad half-widths, the end disc's opacity, the share of the piece's matter
     * around the eye ({@link #inside}, the frame's veil draws it), the share of the strip each end keeps; {@link #set} — whether the
     * strip is laid.
     */
    static final class RibbonShape {
        float x0, y0, z0, x1, y1, z1, mx, my, mz, px, py, pz, nx, ny, nz, ha, hb, keepA, keepB, inside, capAlpha;
        /** The strip share at each end ({@link #stripShare}, or the node's own, {@link End#strip}; {@code NaN} — not reached). */
        float shareA = Float.NaN, shareB = Float.NaN;
        /** Share of the half-width each corner keeps (a −, a +, b +, b −), its across coordinate's magnitude: 1 but inside a turn. */
        float uaM = 1, uaP = 1, ubP = 1, ubM = 1;
        double da, db, ka, kb, halfW, tauA, tauB;
        /** The end-on blob ({@link FarSprites#blob}): its centre depth, its share of the piece's opacity, its σ, m. */
        double blobTau, blobShare, blobSigma;
        /** The end-on share's air share (haze) and the share of the piece the strip leaves at a and at b ({@link FarSprites#blob}). */
        double blobAir, blobWA, blobWB;
        /** The end-on share's matter: the piece's strip depth × its length, τ·m ({@link FarSprites#blobNodes}). */
        double blobMatter;
        /** The blob's centre and direction along ({@link FarSprites#blobAxis}), eye-relative, in the world. */
        final double[] blobAxis = new double[7];
        /** The piece entirely end-on (a disc without a strip): no cross-section at b. */
        boolean cap;
        /** A joint came in but the piece turns too far from it to share it ({@link #JOINT_COS}): both pieces end there. */
        boolean broke;

        /** Geometry of the piece a–b when looking at (fx, fy, fz) with the move far; joint — across at a (does not change). */
        boolean set(double far, float fx, float fy, float fz, End a, End b, float[] joint) {
            inside = capAlpha = 0;
            blobShare = 0;
            shareA = shareB = Float.NaN;
            cap = broke = false;
            keepA = a.share;
            keepB = b.share;
            int codeA = RibbonNoise.code(a.tau), codeB = RibbonNoise.code(b.tau);
            tauA = RibbonNoise.tau(codeA);
            tauB = RibbonNoise.tau(codeB);
            float alphaA = a.alpha(), alphaB = b.alpha();
            if (alphaA < 0.002f && alphaB < 0.002f) return false;
            da = Math.sqrt(a.x * a.x + a.y * a.y + a.z * a.z);
            db = Math.sqrt(b.x * b.x + b.y * b.y + b.z * b.z);
            ka = FarDraw.fold(da, far);
            kb = FarDraw.fold(db, far);
            x0 = (float) (a.x * ka);
            y0 = (float) (a.y * ka);
            z0 = (float) (a.z * ka);
            x1 = (float) (b.x * kb);
            y1 = (float) (b.y * kb);
            z1 = (float) (b.z * kb);
            float tx = x1 - x0, ty = y1 - y0, tz = z1 - z0;
            mx = (x0 + x1) * 0.5f;
            my = (y0 + y1) * 0.5f;
            mz = (z0 + z1) * 0.5f;
            nx = ty * mz - tz * my;
            ny = tz * mx - tx * mz;
            nz = tx * my - ty * mx;
            float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            // length of the piece on screen (across the ray to its midpoint) against its width: end-on — a disc
            double across = len / Math.max(Math.sqrt(mx * mx + my * my + mz * mz), 1e-9);
            // the tube's half-width at half its depth, in the moved-nearer frame
            double hw = HALF_DEPTH * 0.5 * (a.sigma * ka + b.sigma * kb), gap = distance(x0, y0, z0, tx, ty, tz);
            // the eye in the tube (within the strip's visible half-width of the piece's axis, smoothly from it): rays from the eye
            // cross the tube at every slant and a strip through its axis cannot stand for them, so this share of its matter is the
            // frame's veil instead, ray by ray through it (as the puffs of a cloud around the eye)
            // each end's strip half-width (End#half: its drawn depth code's edge), once a piece
            double halfA = a.sigma * RibbonNoise.edgeOf(codeA), halfB = b.sigma * RibbonNoise.edgeOf(codeB);
            double reach = 0.5 * (halfA * ka + halfB * kb), in = 1 - smoothstep(0.5 * reach, reach, gap);
            if (in > 0) {
                inside = (float) in;
                keepA *= 1 - inside;
                keepB *= 1 - inside;
                alphaA *= 1 - inside;
                alphaB *= 1 - inside;
                if (alphaA < 0.002f && alphaB < 0.002f) return false;
            }
            // end-on — only when the piece and the ray are almost parallel (sine up to 0.35, toward 0.5 smoothly to the strip):
            // from the side a short piece of a wide old trail is a strip, or the discs of neighbouring pieces would lie over each
            // other and thicken the trail; or when it narrows faster on screen than a strip can draw it
            // (the piece's own share only where an end has no node's: a mitred node and a capsule's pieces carry theirs)
            double side = Float.isNaN(a.strip) || Float.isNaN(b.strip) ? stripShare(across, sine(a, b), hw, narrows(a, b, ka, kb)) : Double.NaN;
            // a piece of a tube's drawn end (both nodes carry a share and no mitre, End#strip) is a strip at the share of the piece
            // it closes, whose disc, when it has one, stands for the end too
            boolean end = !Float.isNaN(a.strip) && Float.isNaN(a.miterX) && !Float.isNaN(b.strip) && Float.isNaN(b.miterX);
            if (end && a.strip <= 0 && b.strip <= 0) return false;
            // a node's share is every piece's there (End#strip)
            shareA = (float) (Float.isNaN(a.strip) ? side : a.strip);
            shareB = (float) (Float.isNaN(b.strip) ? side : b.strip);
            // the piece's matter the strip leaves at its ends' shares is its end-on disc (a strip between end-on neighbours, whose
            // nodes take their share, is wholly the disc)
            // a curved piece's sub-piece lays its strip alone: the piece's own capsule holds its end-on share (End#lays)
            double disc = end || a.lays == End.STRIP ? 0 : 1 - 0.5 * (shareA + shareB);
            if (disc > 0) {
                // the end-on share: the piece's matter as a soft blob of the tube's own material (#blob), a 2D Gaussian holding
                // what the piece holds, so the depth per path is the strip's whichever way the piece is seen
                blobSigma = 0.5 * (a.sigma + b.sigma);
                blobMatter = 0.5 * (tauA + tauB) * apart(a, b);
                double peak = blobAxis(a, b, blobAxis) ? blobPeak(blobMatter, blobSigma, blobAxis[6]) : 0;
                blobTau = disc * peak;
                blobAir = 0.5 * (a.share + b.share) * (1 - inside);
                blobWA = Math.clamp(1 - shareA, 0, 1);
                blobWB = Math.clamp(1 - shareB, 0, 1);
                blobShare = blobAir;
                halfW = blobSigma * RibbonNoise.edge(blobTau) * 0.5 * (ka + kb);
                capAlpha = (float) (layer(blobAir, peak, disc) * (1 - Math.exp(-blobTau)));
            }
            // the strip's share is a share of its depth, not of its opacity: strip and capsule lie over each other, and what both let through is then
            // what the whole piece lets through. As shares of opacity, two halves of a black trail let a quarter of the sky through, and a trail cut
            // anew at another share changed from pale blue to grey in one frame
            keepA = (float) layer(keepA, tauA, shareA);
            keepB = (float) layer(keepB, tauB, shareB);
            codeA = RibbonNoise.code(a.tau * shareA);
            codeB = RibbonNoise.code(b.tau * shareB);
            tauA = shareA > 0 ? RibbonNoise.tau(codeA) : 0;
            tauB = shareB > 0 ? RibbonNoise.tau(codeB) : 0;
            halfA = a.sigma * RibbonNoise.edgeOf(codeA);
            halfB = b.sigma * RibbonNoise.edgeOf(codeB);
            // a curved piece's capsule: its sub-pieces lay the strip (End#lays)
            if (a.lays == End.CAPSULE) return false;
            if ((shareA <= 0 && shareB <= 0) || len < 1e-6f) {
                cap = disc > 0;
                return false;
            }
            nx /= len;
            ny /= len;
            nz /= len;
            px = nx;
            py = ny;
            pz = nz;
            // the previous piece's across vector at the joint (no gap at a bend) while it is within 45° of this piece's own: a
            // wider turn twisted the strip's start across its width into a spike
            double wa = 1, wb = 1;
            if (!Float.isNaN(a.miterX)) {
                // a mitred node: the bisector, the strip as wide across each piece as elsewhere (one edge for both pieces)
                wa = Math.sqrt(a.miterX * a.miterX + a.miterY * a.miterY + a.miterZ * a.miterZ);
                px = (float) (a.miterX / wa);
                py = (float) (a.miterY / wa);
                pz = (float) (a.miterZ / wa);
            } else if (!Float.isNaN(joint[0])) {
                if (joint[0] * nx + joint[1] * ny + joint[2] * nz > JOINT_COS) {
                    px = joint[0];
                    py = joint[1];
                    pz = joint[2];
                } else broke = true;
            }
            if (!Float.isNaN(b.miterX)) {
                wb = Math.sqrt(b.miterX * b.miterX + b.miterY * b.miterY + b.miterZ * b.miterZ);
                nx = (float) (b.miterX / wb);
                ny = (float) (b.miterY / wb);
                nz = (float) (b.miterZ / wb);
            }
            ha = (float) (halfA * ka * wa);
            hb = (float) (halfB * kb * wb);
            uaM = uaP = ubP = ubM = 1;
            if (!Float.isNaN(a.miterX) && a.miterIn != 0) {
                if (a.miterIn > 0) uaP = a.miterIn;
                else uaM = -a.miterIn;
            }
            if (!Float.isNaN(b.miterX) && b.miterIn != 0) {
                if (b.miterIn > 0) ubP = b.miterIn;
                else ubM = -b.miterIn;
            }
            return true;
        }

        /**
         * Share of a piece drawn as a strip against its end-on disc: its length on screen across the view ray {@code across}, the
         * tube's half-width at half depth {@code hw} and how much wider its strip is at one end than at the other {@code narrows},
         * in the moved-nearer frame ({@link #endOn}), and a strip whatever its length from {@link #TILT_FROM} of the sine of its
         * angle to the ray {@code sin}, in the world ({@link #sine}). A tube narrowing along the piece is a cone, whose outline on screen is the hull
         * of its two end discs; the strip draws the trapezoid between their diameters, which leaves out the wide disc's rim beside
         * the narrow end. Narrowing by much of its length on screen (the hull's tangent to the axis), the rim shows as the
         * wide end's straight edge across the tube (a flat sheet where a launcher's broad first puff meets its trail seen nearly
         * end-on): the piece is its end-on disc instead, smoothly from {@link #TILT_TO} to {@link #CONE_TO}.
         */
        static double stripShare(double across, double sin, double hw, double narrows) {
            double tilt = Math.max(0, Math.min(1, (sin - TILT_FROM) / (TILT_TO - TILT_FROM)));
            double cone = Math.max(0, Math.min(1, (CONE_TO - narrows / Math.max(across, 1e-9)) / (CONE_TO - TILT_TO)));
            return Math.min(Math.max(endOn(across, hw), tilt * tilt * (3 - 2 * tilt)), cone * cone * (3 - 2 * cone));
        }

        /** The strip share the piece s–other has at s ({@link #set}): the node's own ({@link End#strip}), else the piece's. */
        static double shareAt(double far, End s, End other) {
            return Float.isNaN(s.strip) ? stripShare(far, s, other) : s.strip;
        }

        /** {@link #stripShare} of the piece a–b seen from the eye with the move far, as {@link #set} takes it. */
        static double stripShare(double far, End a, End b) {
            double da = Math.sqrt(a.x * a.x + a.y * a.y + a.z * a.z), db = Math.sqrt(b.x * b.x + b.y * b.y + b.z * b.z);
            double ka = FarDraw.fold(da, far), kb = FarDraw.fold(db, far);
            double x0 = a.x * ka, y0 = a.y * ka, z0 = a.z * ka, x1 = b.x * kb, y1 = b.y * kb, z1 = b.z * kb;
            double tx = x1 - x0, ty = y1 - y0, tz = z1 - z0, mx = 0.5 * (x0 + x1), my = 0.5 * (y0 + y1), mz = 0.5 * (z0 + z1);
            double nx = ty * mz - tz * my, ny = tz * mx - tx * mz, nz = tx * my - ty * mx;
            double across = Math.sqrt(nx * nx + ny * ny + nz * nz) / Math.max(Math.sqrt(mx * mx + my * my + mz * mz), 1e-9);
            return stripShare(across, sine(a, b), HALF_DEPTH * 0.5 * (a.sigma * ka + b.sigma * kb), narrows(a, b, ka, kb));
        }

        /**
         * Sine of the angle between the piece a–b and the view ray to its middle, in the world. Not in the moved-nearer frame:
         * {@link FarDraw#fold} sets every point past the fold distance at that distance, so there a piece lies across the ray
         * whatever its course, and a trail climbing away from the eye (an ICBM's column seen from under it) would be a fan of
         * strips a tenth as long on screen as they are wide (flat blades at the bends' angles) instead of its end-on discs.
         */
        static double sine(End a, End b) {
            double tx = b.x - a.x, ty = b.y - a.y, tz = b.z - a.z, mx = 0.5 * (a.x + b.x), my = 0.5 * (a.y + b.y), mz = 0.5 * (a.z + b.z);
            double nx = ty * mz - tz * my, ny = tz * mx - tx * mz, nz = tx * my - ty * mx;
            double t = Math.sqrt(tx * tx + ty * ty + tz * tz) * Math.sqrt(mx * mx + my * my + mz * mz);
            return t > 1e-12 ? Math.min(1, Math.sqrt(nx * nx + ny * ny + nz * nz) / t) : 0;
        }

        private static double apart(End a, End b) {
            return Math.sqrt((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y) + (b.z - a.z) * (b.z - a.z));
        }

        /** How much wider the piece a–b's strip is at one end than at the other, at a tube's drawn end ({@link End#tip}); else 0. */
        private static double narrows(End a, End b, double ka, double kb) {
            return a.tip || b.tip ? Math.abs(a.half() * ka - b.half() * kb) : 0;
        }

        /** Most visible opacity this piece shows: the strip's centre or the end disc (the plan's rank). */
        double shown(End a, End b) {
            double strip = Math.max(keepA * (1 - Math.exp(-tauA)), keepB * (1 - Math.exp(-tauB)));
            return Math.max(strip, capAlpha);
        }

        /**
         * How many screens the piece's quads fill in the view: the "eye in the tube" veil (a quad at the eye), the end disc, the
         * strip ({@code drawn} — {@link #set} returned true) — each by its own vertices on screen ({@code SmokeRibbons.polygonFill}).
         */
        double fill(FarView view, boolean drawn) {
            double f = 0;
            if (capAlpha > 0) {
                // a blob within a box of under BLOB_FILL_BOUND screens wholly in the frame takes the box: no outline to project (far
                // raids lay thousands)
                double[] c = blobAxis;
                double box = SmokeRibbons.boxFill(view, c[0], c[1], c[2], c[6] + BLOB_RAMP * blobSigma, RibbonNoise.EDGE_MAX * blobSigma);
                f += box >= 0 && box < BLOB_FILL_BOUND ? box : blobFill(view);
            }
            if (drawn) {
                double[] q = strip;
                // the corners as {@link FarSprites#ribbon} lays them, the same float products
                float am = ha * uaM, ap = ha * uaP, bp = hb * ubP, bm = hb * ubM;
                q[0] = x0 - px * am;
                q[1] = y0 - py * am;
                q[2] = z0 - pz * am;
                q[3] = x0 + px * ap;
                q[4] = y0 + py * ap;
                q[5] = z0 + pz * ap;
                q[6] = x1 + nx * bp;
                q[7] = y1 + ny * bp;
                q[8] = z1 + nz * bp;
                q[9] = x1 - nx * bm;
                q[10] = y1 - ny * bm;
                q[11] = z1 - nz * bm;
                f += SmokeRibbons.polygonFill(view, q);
            }
            return f;
        }

        /**
         * Screens the blob's pieces fill ({@link FarSprites#blob}): its pieces lie on one straight axis, so each one's across vector
         * (the axis × the ray to its middle) is the same and they tile one outline: each node's own half-width, nodes moved nearer
         * as {@link #set} lays them.
         */
        private double blobFill(FarView view) {
            double[] c = blobAxis;
            int nodes = FarSprites.blobNodes(blobMatter, blobSigma, c[6], FarSprites.blobPieces(blobSigma, c, view.pixel()), fillX, fillTau);
            double nx = c[4] * c[2] - c[5] * c[1], ny = c[5] * c[0] - c[3] * c[2], nz = c[3] * c[1] - c[4] * c[0], nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (nodes < 2 || !(nl > 1e-9)) return 0;
            nx /= nl;
            ny /= nl;
            nz /= nl;
            double[] q = outline[nodes];
            if (q == null) q = outline[nodes] = new double[6 * nodes];
            double far = view.far();
            for (int j = 0; j < nodes; j++) {
                double x = fillX[j];
                double wx = c[0] + c[3] * x, wy = c[1] + c[4] * x, wz = c[2] + c[5] * x, d = Math.sqrt(wx * wx + wy * wy + wz * wz);
                double kk = FarDraw.fold(d, far), tau = (float) (fillTau[j] * leaves(x, c[6], blobWA, blobWB));
                double h = blobSigma * RibbonNoise.edgeOf(RibbonNoise.code(tau)) * kk;
                double ox = wx * kk, oy = wy * kk, oz = wz * kk;
                int p = 3 * j, m = 3 * (2 * nodes - 1 - j);
                q[p] = ox + nx * h;
                q[p + 1] = oy + ny * h;
                q[p + 2] = oz + nz * h;
                q[m] = ox - nx * h;
                q[m + 1] = oy - ny * h;
                q[m + 2] = oz - nz * h;
            }
            return SmokeRibbons.polygonFill(view, q);
        }

        /** The strip's four vertices for {@link #fill}, without a per-call array. */
        private final double[] strip = new double[12];
        /** {@link #blobFill}'s nodes. */
        private final double[] fillX = new double[2 * BLOB_RAMP_PIECES + 2], fillTau = new double[2 * BLOB_RAMP_PIECES + 2];
        /** {@link #blobFill}'s outline by node count, without a per-call array. */
        private final double[][] outline = new double[2 * BLOB_RAMP_PIECES + 3][];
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

    /**
     * The veil of the trail's tube around the eye — this many blocks in front of it (as for clouds, {@link
     * SmokeRibbons#VEIL_AT}).
     */
    static final double VEIL_AT = SmokeRibbons.VEIL_AT;

    /** Distance from the eye (the origin) to a segment from (x0, y0, z0) of length (tx, ty, tz). */
    static double distance(double x0, double y0, double z0, double tx, double ty, double tz) {
        double t2 = tx * tx + ty * ty + tz * tz;
        double u = t2 < 1e-12 ? 0 : Math.max(0, Math.min(1, -(x0 * tx + y0 * ty + z0 * tz) / t2));
        double px = x0 + tx * u, py = y0 + ty * u, pz = z0 + tz * u;
        return Math.sqrt(px * px + py * py + pz * pz);
    }

    private static double sq(double v) {
        return v * v;
    }

    /**
     * Share of a trail segment drawn as a ribbon, at its length on screen across (across the view ray, blocks in place)
     * and the
     * half-width of the tube halfWidth: longer than two widths — all of it; shorter than the width — a disc of the end
     * ({@link #ribbon}), between — smoothly.
     */
    static double endOn(double across, double halfWidth) {
        double u = Math.max(0, Math.min(1, (across / Math.max(2 * halfWidth, 1e-9) - 1)));
        return u * u * (3 - 2 * u);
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
