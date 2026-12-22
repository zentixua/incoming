package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import ua.zentix.incoming.client.far.Sight;
import ua.zentix.incoming.client.fx.layer.PallPass;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.BlackBody;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.HobBlast;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.nuclear.model.ThermalModel;
import ua.zentix.incoming.nuclear.model.WaterModel;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Frame mushrooms for the volume ({@code mushroom.glsl}, {@code PallPass} passes): up to {@link #MUSHROOMS} detonations covering the
 * most of the screen ({@link #screen}), then (by day) those with only their shadow in frame — shape parameters ({@link MushroomModel}; for a water burst also water column,
 * {@link WaterModel#column}) in blocks relative to eye, matter and temperature, sun-shadow map tile, one table row
 * per mushroom; last row is black-body light by temperature ({@link BlackBody}). Model meters → world blocks through
 * {@link Detonation#blocks}; time is detonation model seconds.
 */
public final class MushroomField {
    /** Maximum mushrooms per frame. */
    public static final int MUSHROOMS = 4;
    /** First texel of lofted-dust columns: 64 heights and 128 wall offsets, four per texel ({@link FootColumn}). */
    public static final int FOOT_COLUMNS = 20;
    /** RGBA texels per mushroom ({@code mushroom.glsl}: mushroom table). */
    public static final int TEXELS = FOOT_COLUMNS + (FootColumn.NODES + FootColumn.EDGE_NODES) / 4;
    /** Black-body light nodes (row {@link #BB_ROW}): temperatures from {@link #BB_FROM} to {@link #BB_TO} K, logarithmically spaced. */
    public static final int BB_NODES = 256;
    static final double BB_FROM = 500, BB_TO = 30_000;
    /**
     * Table width and rows: mushrooms, black-body light, and Minecraft's lightmap (row {@link #LIGHTMAP_ROW}: texel block + 16 ·
     * sky, the lightmap's bytes / 255, filled each frame by {@code PallPass}; the pall composite reads it there, its sixteenth
     * sampler being the dust's ray-frame read: {@code pall.glsl} PALL_LIGHTMAP_ROW).
     */
    public static final int WIDTH = BB_NODES, BB_ROW = MUSHROOMS, LIGHTMAP_ROW = MUSHROOMS + 1;
    /**
     * Hero volumes of blast clouds ({@code hero.glsl} HERO_ROW): {@link #HERO_ROWS} rows of 16 clouds, then the screen tile
     * lists ({@code fx/layer/HeroTiles}, {@link #HERO_LIST_ROWS} rows).
     */
    public static final int HERO_ROW = MUSHROOMS + 2, HERO_ROWS = 32, HERO_LIST_ROWS = 96;
    /**
     * The screen grid's cluster lists ({@code fx/layer/HeroTiles}, {@code hero_list.glsl} GRID_ROW): {@link #GRID_ROWS} rows after
     * the tile lists.
     */
    public static final int GRID_ROW = HERO_ROW + HERO_ROWS + HERO_LIST_ROWS, GRID_ROWS = 288;
    /**
     * The ground under each cloud's low dust ({@code fx/smoke/LowGround}, {@code hero_list.glsl} GROUND_ROW): a cloud a row after
     * the grid's lists, one block per volume slot ({@code FarBlasts.HERO_CAP}: only clouds' volumes have one, plumes and matter rows
     * none).
     */
    public static final int GROUND_ROW = GRID_ROW + GRID_ROWS,
            GROUND_ROWS = (ua.zentix.incoming.client.far.FarBlasts.HERO_CAP + ua.zentix.incoming.client.fx.smoke.LowGround.PER_ROW - 1)
                    / ua.zentix.incoming.client.fx.smoke.LowGround.PER_ROW;
    public static final int ROWS = GROUND_ROW + GROUND_ROWS;
    /**
     * Billow edge-displacement amplitude — cap, stem, skirt ({@code MUSH_*_LOBES}), in each part's billow units: cap — smaller
     * semiaxis of the ring cross-section; stem — radius at that height; skirt — smaller semiaxis of its cross-section. Cap billows are
     * bubbles half its cross-section, stem and skirt looser. Displacement up to ±{@link #LOBES_MAX} of the amplitude, in blocks (equal
     * in every direction: round billows, not stretched along the larger semiaxis).
     */
    static final double LOBES_CAP = 0.4, LOBES_STEM = 0.4, LOBES_SKIRT = 0.8;
    /** Edge softness — cap, stem, skirt ({@code MUSH_*_EDGE}), in billow units. */
    static final double EDGE_CAP = 0.07, EDGE_STEM = 0.2, EDGE_SKIRT = 0.25;
    /** Maximum billow edge displacement, fraction of amplitude: large noise ±0.5, small ±0.175 ({@code mushLobes}). */
    static final double LOBES_MAX = 0.68;
    /** Ring–dome union smoothing ({@code MUSH_BLEND}), in cap-billow units: smooth minimum lowers the edge by at most a quarter of it. */
    static final double BLEND = 0.25;
    /**
     * Matter reach beyond the edge without billows — cap (with smooth minimum), stem, skirt ({@code MUSH_*_REACH}), in
     * billow units: billow displacement plus edge softness. Mushroom bounds use these.
     */
    static final double REACH_CAP = LOBES_MAX * LOBES_CAP + EDGE_CAP + BLEND / 4, REACH_STEM = LOBES_MAX * LOBES_STEM + EDGE_STEM,
            REACH_SKIRT = LOBES_MAX * LOBES_SKIRT + EDGE_SKIRT;
    /**
     * Water column ({@code MUSH_COLUMN_*}): billow amplitude and edge softness in wall-thickness units — wall jets and crown
     * domes displace its surfaces by ±0.4 thickness without piercing the wall; matter reach includes the smooth minimum
     * of wall and crown.
     */
    static final double LOBES_COLUMN = 0.6, EDGE_COLUMN = 0.15, REACH_COLUMN = LOBES_MAX * LOBES_COLUMN + EDGE_COLUMN + BLEND / 4;
    /**
     * Optical depth across the column wall (σ' after delta-Eddington, like pall): Baker had ~10⁶ t of water in the wall over
     * ~3·10⁸ m³ — kilograms of drops per cubic meter, optical depth in the hundreds. Here, as for a mature cap: wall opaque, light
     * inside calculated without overflow. Decreases with water not yet fallen.
     */
    static final double COLUMN_TAU = 40;
    /** Column-drop scattering asymmetry, like pall mist. */
    static final double G_WATER = 0.85;
    /** Column billow tile is a fraction of its radius before narrowing: wall jets and crown domes as wide as wall thickness. */
    static final double COLUMN_TILE = 1.2;
    /**
     * Thick-layer color (on screen; albedo derived as for pall): soil-bearing cap ({@link MushroomModel#soil}) without
     * NO₂ is gray with dust (its absorption adds to NO₂, {@link #capMatter}); steam for a burst over water. A soil-free cap contains
     * drops and NO₂ ({@link #capMatter}), with no color of its own.
     */
    static final int CAP_DUSTY = 0xC9C4BE, STEAM = 0xD9D9D6;
    /**
     * Local burst dust in stem and skirt is the same matter as wave dust layer and pall ({@link NukePall#DUST}): the stem
     * is fed only by dust drawn from that layer by inflow ({@code StemDust}: "sweep-up and thermal dust", NRC 1985),
     * and skirt is the same at ground level. Previously the stem had a separate tuned "dust with smoke" color (0x8E7F70, darker and grayer than the layer
     * beneath it), although its model contains no smoke.
     */
    static final int DUST = display(NukePall.DUST);
    /** The same dust lofted from sand ({@link NukePall#SAND}): stem and skirt take the soil around ground zero ({@link PallGround#sand}). */
    static final int SAND = display(NukePall.SAND);
    /**
     * Steam share of cap extinction with full water beneath the burst and a rolled ring ({@link #capMatter}). (est.):
     * sources do not give how much water the ball lofts over water; value is the previous steam share in layer color.
     */
    static final double STEAM_SHARE = 0.45;
    /** Mushroom dust and smoke scattering asymmetry, like pall. */
    static final double G = 0.6;
    /**
     * Sun-shadow map ({@code mushroom.glsl}: {@code MUSH_SHADOW}): {@link #SHADOW}²-texel tile per mushroom in a plane
     * perpendicular to the sun; below elevation {@link #SHADOW_LOW} (sine), sun casts as if at that elevation ({@code MUSH_SHADOW_LOW}).
     */
    public static final int SHADOW = 128;
    static final double SHADOW_LOW = 0.05;
    /** Shadow-tile margin beyond projected bounds, texels per side: edge lines miss the mushroom. */
    static final int SHADOW_PAD = 2;
    /** Mushroom-row texel with shadow-map tile (side 0 — no shadow) and world top above ground zero. */
    public static final int SHADOW_RECT = 17, SHADOW_TOP = 18, FOOT = 19;
    /** Frame-queue priority offset for a mushroom with only its shadow in frame: larger than any angular size. */
    private static final double SHADOW_ONLY = 1e6;
    /**
     * Slot retention: a mushroom drawn last frame counts this much more of the screen (no flip-flop between two of equal
     * size, as the blast-cloud volume slots, {@code FarBlasts.HERO_KEEP}).
     */
    static final double KEEP = ua.zentix.incoming.client.far.FarBlasts.HERO_KEEP;
    /** Stem pieces of the body bound ({@link #body}): each a prism around the drift-tilted axis over its height. */
    static final int STEM_PIECES = 4;
    /**
     * Body parts at most ({@link #body}): cap, stem pieces, skirt, water column, each split once at the rise end; {@link #PART}
     * floats each.
     */
    static final int PARTS = 2 * (STEM_PIECES + 3), PART = 7;
    /** Parts start this far under ground zero's ground, blocks: the ground there is uneven. */
    static final double BELOW = 4;
    /** Parts reach this far under an eye below ground zero's ground, blocks: the ground the player stands on. */
    static final double FEET = 2;
    /** Clip-space w at which part edges are cut: Minecraft's near plane (0.05 blocks). */
    static final float NEAR_W = 0.05f;

    /** Maximum balls lighting the world ({@link #balls}). */
    public static final int BALLS = 4;
    /**
     * A ball lights the world while its light on ground directly below is at least this fraction of frame open-sky light: less cannot be
     * distinguished on screen (~12 s at night and ~9 s by day for 15 kt).
     */
    static final double BALL_SEEN = 0.005;

    private static final float[] BB = blackBody();
    private static final double[] BALL = new double[4], CENTRE = new double[3], BALL_WEIGHT = new double[BALLS];
    private static final Vector4f COLUMN = new Vector4f();
    private static final double[] BALL_SURFACE = new double[2];
    private static final double[] RGB = new double[3], CAP = new double[4], DRIFT = new double[2], RAYS = new double[3], AXIS_A = new double[3],
            AXIS_B = new double[3], RECT = new double[4];
    private static final Vector3f LO = new Vector3f(), HI = new Vector3f();
    private static final int[] ORDER = new int[MUSHROOMS];
    private static final Map<Detonation, MushroomModel.Churn> CHURN = new WeakHashMap<>();
    /** Detonations of frame rows ({@link #frame}): {@link #fire} writes fire light beneath them after frame lighting. */
    private static final ClientNuclear.Active[] ROW = new ClientNuclear.Active[MUSHROOMS];
    private static final double[] SIZE = new double[MUSHROOMS];
    /** Detonations drawn last frame ({@link #KEEP}), per view (primary, secondary: {@code FxViews}): each view keeps its own. */
    private static final ClientNuclear.Active[][] HELD = new ClientNuclear.Active[2][MUSHROOMS];
    private static final float[] PRISMS = new float[PARTS * PART];
    /**
     * Frustum planes except far (far plane is 4 render distances, mushroom visible tens of kilometers away).
     */
    private static final int SIDES_AND_NEAR = FrustumIntersection.PLANE_MASK_NX | FrustumIntersection.PLANE_MASK_PX
            | FrustumIntersection.PLANE_MASK_NY | FrustumIntersection.PLANE_MASK_PY | FrustumIntersection.PLANE_MASK_NZ;

    private MushroomField() {}

    /** Black-body light at table nodes: rgb and brightness Y in frame units (noon white wall = 1). */
    private static float[] blackBody() {
        float[] row = new float[BB_NODES * 4];
        double[] c = new double[4];
        for (int i = 0; i < BB_NODES; i++) {
            BlackBody.light(nodeKelvin(i), c);
            for (int k = 0; k < 4; k++) row[4 * i + k] = (float) c[k];
        }
        return row;
    }

    /** Table node i temperature, K. */
    static double nodeKelvin(int i) {
        return BB_FROM * Math.pow(BB_TO / BB_FROM, i / (double) (BB_NODES - 1));
    }

    /** Black-body light row into table {@code into} (WIDTH × ROWS × 4): unchanging, uploaded once. */
    public static void blackBodyRow(float[] into) {
        System.arraycopy(BB, 0, into, BB_ROW * WIDTH * 4, BB.length);
    }

    /**
     * Frame mushrooms into table {@code into} rows (0..{@link #MUSHROOMS}−1, {@link #TEXELS} texels each; rows without
     * a mushroom are zero): those covering the most of the screen ({@link #screen} through {@code view}, the layer's eye-relative
     * view-projection with bobbing and zoom; a mushroom drawn last frame by {@link #KEEP} more), then, while the sun lights
     * them, those whose world shadow enters the frame ({@code frustum}, eye frustum without far plane). {@code sun} is sun
     * direction and daylight strength ({@code PallSun}), {@code sunlit} — the sun lights some height
     * ({@code PallPass.Frame.sunUp}: shadow tiles); {@code bottom}, {@code top} are world bottom and top (y): shadow falls
     * on everything between. Returns mushroom count.
     */
    public static int frame(List<ClientNuclear.Active> all, Vec3 eye, float partial, Matrix4fc view, FrustumIntersection frustum,
                            Vector4f sun, boolean sunlit, double bottom, double top, float[] into) {
        for (int k = 0; k < MUSHROOMS; k++) java.util.Arrays.fill(into, k * WIDTH * 4, k * WIDTH * 4 + TEXELS * 4, 0f);
        shadowSun(sun.x, sun.y, sun.z, RAYS);
        shadowAxes(RAYS, AXIS_A, AXIS_B);
        boolean day = sunlit;
        ClientNuclear.Active[] held = HELD[ua.zentix.incoming.client.fx.layer.FxViews.secondary() ? 1 : 0];
        int n = 0;
        for (int i = 0; i < all.size(); i++) {
            ClientNuclear.Active a = all.get(i);
            MushroomModel.Shape s = shape(a, partial);
            if (s == null) continue;
            Detonation d = a.d;
            foot(a, s, partial, FOOT_LAYER);
            WaterModel.Column c = column(a, s);
            double size = screen(view, PRISMS, body(d, s, c, FOOT_LAYER, eye.x, eye.y, eye.z, PRISMS));
            if (size > 0) {
                if (held(held, a)) size *= KEEP;
            } else {
                if (!day || !shadowInView(d, s, c, FOOT_LAYER, eye, RAYS, bottom, frustum)) continue;
                // only its shadow in frame: after all directly visible ones (only this volume draws mushroom bodies, so a
                // mushroom behind the viewer must not displace a visible one), larger by angle first
                size = d.blocks(s.capR()) / Math.max(1, Math.hypot(Math.hypot(d.burst().x - eye.x, d.burst().z - eye.z),
                        d.groundY() + d.blocks(s.capY()) - eye.y)) - SHADOW_ONLY;
            }
            int at = slot(SIZE, n, size);
            if (at < 0) continue;
            if (at == n) n++;
            ORDER[at] = i;
            SIZE[at] = size;
        }
        for (int k = 0; k < MUSHROOMS; k++) {
            ClientNuclear.Active a = k < n ? all.get(ORDER[k]) : null;
            ROW[k] = a;
            held[k] = a;
            if (a != null) write(a, shape(a, partial), eye, partial, day, top, into, k * WIDTH * 4);
        }
        return n;
    }

    /**
     * Slot for a mushroom of rank {@code size} among {@code n} taken ones ({@code sizes}): the next free one, else the smallest
     * when this one is larger; −1 — none.
     */
    static int slot(double[] sizes, int n, double size) {
        if (n < MUSHROOMS) return n;
        int min = 0;
        for (int k = 1; k < MUSHROOMS; k++) if (sizes[k] < sizes[min]) min = k;
        return sizes[min] < size ? min : -1;
    }

    /**
     * The last frame's slots ({@link #frame}, {@code n} of them) for scenario lines: detonation id and its screen share
     * ({@link #screen}, with {@link #KEEP}), or "shadow" for one with only its shadow in frame.
     */
    public static String describe(int n) {
        StringBuilder out = new StringBuilder("[");
        for (int k = 0; k < Math.min(n, MUSHROOMS); k++) {
            if (ROW[k] == null) continue;
            if (out.length() > 1) out.append(", ");
            out.append('#').append(ROW[k].d.id()).append(' ')
                    .append(SIZE[k] < 0 ? "shadow" : String.format(java.util.Locale.ROOT, "%.4f", SIZE[k]));
        }
        return out.append(']').toString();
    }

    /**
     * Where this frame's mushrooms stand, for what is laid among them by depth: 8 floats each into {@code out}: the axis' x and z from the
     * eye, radii of the cap and of what is below it, the cap's bottom from the eye, blocks; the first 0-radius one ends them.
     */
    public static void places(Vec3 eye, float partial, float[] out) {
        java.util.Arrays.fill(out, 0); int at = 0;
        for (ClientNuclear.Active a : ROW) {
            MushroomModel.Shape s = a == null ? null : shape(a, partial);
            if (s == null || at == out.length) continue;
            centre(a, s, CENTRE);
            out[at] = (float) (CENTRE[0] - eye.x); out[at + 1] = (float) (CENTRE[2] - eye.z); out[at + 2] = (float) a.d.blocks(s.capR());
            out[at + 3] = (float) a.d.blocks(Math.max(s.stemR(), 1)); out[at + 4] = (float) (a.d.groundY() + a.d.blocks(s.capBottom()) - eye.y); at += 8;
        }
    }

    private static boolean held(ClientNuclear.Active[] held, ClientNuclear.Active a) {
        for (ClientNuclear.Active h : held) if (h == a) return true;
        return false;
    }

    /**
     * Mushroom body as eye-relative upright prisms into {@code out} ({@link #PART} floats each, {@link #prism}), blocks; returns
     * the count. The body is round around its axis, which drifts downwind with height ({@code mushLocal}: full drift above
     * rise-end height); each part is a prism over its own height range around the axis there, at the matter reach the
     * shader bounds use ({@code mushGap}): cap (ring and dome), stem in {@link #STEM_PIECES} pieces, each as wide as its own
     * heights make it (with the base inflow band, {@code foot}: {@link #foot}), skirt, water column {@code c}. Below ground zero's
     * ground the parts reach {@link #BELOW}, or down to {@link #FEET} under an eye standing lower (the stem goes on down to
     * the ground under it): the world hides the rest.
     */
    static int body(Detonation d, MushroomModel.Shape s, @Nullable WaterModel.Column c, double[] foot, double ex, double ey, double ez,
                    float[] out) {
        double[] w = DRIFT;
        drift(d, s.t(), w);
        double end = Math.max(d.blocks(s.endTop()), 1);
        double bx = d.burst().x - ex, bz = d.burst().z - ez, gy = d.groundY() - ey;
        int n = 0;
        // cap: ring section and dome, each to its billowed reach ({@link #reach}, {@link #top})
        double u = capUnit(s);
        double ring = 1 + REACH_CAP * u / Math.min(s.ringA(), s.ringB()), dome = 1 + REACH_CAP * u / Math.min(s.domeR(), s.domeH());
        double capR = d.blocks(Math.max(s.ringR() + s.ringA() * ring, s.domeR() * dome));
        double capLo = d.blocks(Math.min(s.capY() - s.ringB() * ring, s.domeY() - s.domeH() * dome));
        double capHi = d.blocks(Math.max(s.capY() + s.ringB() * ring, s.domeY() + s.domeH() * dome));
        n = prism(out, n, bx, bz, gy, w, end, capLo, capHi, capR);
        if (s.stemTau() > 0) {
            double flare = MushroomModel.dustFlare(s), bottom = Math.max(s.capBottom(), 1);
            double stemHi = d.blocks(stemTop(s));
            for (int k = 0; k < STEM_PIECES; k++) {
                double lo = stemHi * k / STEM_PIECES, hi = stemHi * (k + 1) / STEM_PIECES;
                // the stem radius is convex in height (MushroomModel.stemRadius): widest at one end of the piece
                double r = (1 + REACH_STEM) * Math.max(MushroomModel.stemRadius(d.metres(lo) / bottom, s.stemR(), flare),
                        MushroomModel.stemRadius(d.metres(hi) / bottom, s.stemR(), flare));
                // inflow band beyond the wall is widest at its piece's foot (footWidth falls with height), none above merge
                double band = foot[2] > 0 && lo < foot[4] ? foot[2] * footWidth(lo, foot[0]) : 0;
                n = prism(out, n, bx, bz, gy, w, end, lo, hi, d.blocks(r) + band);
            }
        }
        if (s.skirtTau() > 0) {
            double k = 1 + REACH_SKIRT * skirtUnit(s) / Math.min(s.skirtW(), s.skirtH());
            n = prism(out, n, bx, bz, gy, w, end, 0, d.blocks(s.skirtH() * k), d.blocks(s.skirtR() + s.skirtW() * k));
        }
        if (c != null) n = prism(out, n, bx, bz, gy, w, end, 0, d.blocks(top(s, c)), d.blocks(reach(s, c)));
        return n;
    }

    /**
     * Part {@code n} of {@link #body}: heights {@code lo}..{@code hi} above ground zero (eye-relative {@code gy}), radius {@code r}
     * around the axis from ({@code bx}, {@code bz}) drifted by {@code w} times its share at each height ({@link MushroomModel#driftShare},
     * rise end {@code end}): floats low y, high y, axis x, z at low, axis x, z at high, radius. The share is linear in height
     * below and constant above the rise end, so a part across it is split there: each prism's straight axis is the body's.
     * Returns the next part index.
     */
    private static int prism(float[] out, int n, double bx, double bz, double gy, double[] w, double end, double lo, double hi, double r) {
        if (lo < end && hi > end) {
            n = prism(out, n, bx, bz, gy, w, end, lo, end, r);
            return prism(out, n, bx, bz, gy, w, end, end, hi, r);
        }
        // from under the ground the axis continues its line (the share is linear up to the rise end)
        double below = Math.max(BELOW, gy + FEET);
        double a = lo <= 0 ? -below / end : MushroomModel.driftShare(lo, end), b = MushroomModel.driftShare(hi, end);
        int o = PART * n;
        out[o] = (float) (gy + Math.max(lo, 0) - (lo <= 0 ? below : 0));
        out[o + 1] = (float) (gy + Math.max(hi, 0));
        out[o + 2] = (float) (bx + a * w[0]);
        out[o + 3] = (float) (bz + a * w[1]);
        out[o + 4] = (float) (bx + b * w[0]);
        out[o + 5] = (float) (bz + b * w[1]);
        out[o + 6] = (float) r;
        return n + 1;
    }

    /**
     * Share of the screen the eye-relative parts cover together ({@link #body}; {@code n} of them in {@code parts}) through
     * {@code view} (eye-relative view-projection, zoom included). Each part is the hull of two octagons around its circular
     * cross-sections at its low and high heights ({@link #SIDES} sides, circumscribed), cut {@link #NEAR_W} in front of the eye;
     * its silhouette is the convex hull of the cut solid's corners on screen. The share is the area of the union of the
     * silhouettes inside the screen, exact along {@link #SCAN_ROWS} rows across their height: overlapping parts (skirt and cap over
     * the stem, the pieces of a split part) count once. A part around the eye covers it all. 0: none on screen.
     */
    static double screen(Matrix4fc view, float[] parts, int n) {
        int hulls = 0, at = 0;
        double y0 = 1, y1 = -1;
        for (int b = 0; b < n; b++) {
            int v = silhouette(view, parts, PART * b, at);
            if (v < 0) return 1;
            if (v < 3) continue;
            HULL_AT[hulls] = at;
            HULL_N[hulls++] = v;
            for (int k = 0; k < v; k++) {
                y0 = Math.min(y0, HULL[2 * (at + k) + 1]);
                y1 = Math.max(y1, HULL[2 * (at + k) + 1]);
            }
            at += v;
        }
        y0 = Math.max(y0, -1);
        y1 = Math.min(y1, 1);
        if (hulls == 0 || y1 <= y0) return 0;
        double h = (y1 - y0) / SCAN_ROWS, area = 0;
        for (int r = 0; r < SCAN_ROWS; r++) {
            double y = y0 + (r + 0.5) * h;
            int m = 0;
            for (int q = 0; q < hulls; q++) {
                double lo = Double.POSITIVE_INFINITY, hi = Double.NEGATIVE_INFINITY;
                int first = HULL_AT[q], v = HULL_N[q];
                for (int k = 0; k < v; k++) {
                    int e = first + k, f = first + (k + 1) % v;
                    double ya = HULL[2 * e + 1], yb = HULL[2 * f + 1];
                    if ((ya <= y) == (yb <= y)) continue;
                    double x = HULL[2 * e] + (y - ya) / (yb - ya) * (HULL[2 * f] - HULL[2 * e]);
                    lo = Math.min(lo, x);
                    hi = Math.max(hi, x);
                }
                lo = Math.max(lo, -1);
                hi = Math.min(hi, 1);
                if (hi <= lo) continue;
                // insertion by left end: the row's intervals in order
                int k = m++;
                for (; k > 0 && SPAN[2 * (k - 1)] > lo; k--) {
                    SPAN[2 * k] = SPAN[2 * (k - 1)];
                    SPAN[2 * k + 1] = SPAN[2 * (k - 1) + 1];
                }
                SPAN[2 * k] = lo;
                SPAN[2 * k + 1] = hi;
            }
            double reach = -1, covered = 0;
            for (int k = 0; k < m; k++) {
                double lo = Math.max(SPAN[2 * k], reach), hi = SPAN[2 * k + 1];
                if (hi > lo) {
                    covered += hi - lo;
                    reach = hi;
                }
            }
            area += covered * h;
        }
        // NDC screen is 2 × 2
        return area / 4;
    }

    /** Prism sides ({@link #screen}): the circumscribed octagon's corners lie 8 % beyond the circle. */
    static final int SIDES = 8;
    /** Rows across the silhouettes' height ({@link #screen}): a mushroom's share is exact to about 1 % at any size on screen. */
    static final int SCAN_ROWS = 32;
    /** Circumscribed octagon corners of a unit circle: x, z. */
    private static final float[] OCTAGON = new float[2 * SIDES];

    static {
        for (int k = 0; k < SIDES; k++) {
            double angle = 2 * Math.PI * (k + 0.5) / SIDES, out = 1 / Math.cos(Math.PI / SIDES);
            OCTAGON[2 * k] = (float) (out * Math.cos(angle));
            OCTAGON[2 * k + 1] = (float) (out * Math.sin(angle));
        }
    }

    /** Prism corners in clip space (x, y, w): low ring then high ring. */
    private static final float[] CORNERS = new float[2 * SIDES * 3];
    /** Corners of the near-cut prism on screen (in front: 2 × {@link #SIDES}; cut edges: 3 × {@link #SIDES}), x, y. */
    private static final double[] POINTS = new double[2 * 5 * SIDES];
    private static final int[] SORTED = new int[5 * SIDES];
    /** Silhouettes of {@link #screen}: convex polygons on screen, x, y per corner, counter-clockwise. */
    private static final double[] HULL = new double[2 * PARTS * (5 * SIDES + 1)], SPAN = new double[2 * PARTS];
    private static final int[] HULL_AT = new int[PARTS], HULL_N = new int[PARTS];

    /**
     * Silhouette of the part at {@code o} on screen into {@link #HULL} from corner {@code at}: the convex hull of the corners
     * of the prism cut {@link #NEAR_W} in front of the eye (perspective keeps a solid in front of the eye convex). Returns its
     * corner count (under 3: nothing on screen), −1: the part is around the eye.
     */
    private static int silhouette(Matrix4fc m, float[] part, int o, int at) {
        float lo = part[o], hi = part[o + 1], r = part[o + 6];
        if (lo <= 0 && hi >= 0) {
            float f = hi > lo ? -lo / (hi - lo) : 0;
            float cx = part[o + 2] + f * (part[o + 4] - part[o + 2]), cz = part[o + 3] + f * (part[o + 5] - part[o + 3]);
            if (cx * cx + cz * cz <= r * r) return -1;
        }
        float[] c = CORNERS;
        for (int i = 0; i < 2 * SIDES; i++) {
            int ring = i / SIDES, k = i % SIDES;
            float x = part[o + 2 + 2 * ring] + r * OCTAGON[2 * k], y = ring == 0 ? lo : hi, z = part[o + 3 + 2 * ring] + r * OCTAGON[2 * k + 1];
            c[3 * i] = m.m00() * x + m.m10() * y + m.m20() * z + m.m30();
            c[3 * i + 1] = m.m01() * x + m.m11() * y + m.m21() * z + m.m31();
            c[3 * i + 2] = m.m03() * x + m.m13() * y + m.m23() * z + m.m33();
        }
        if (outside(c, 0, 0, NEAR_W) || outside(c, 1, 0, 0) || outside(c, -1, 0, 0) || outside(c, 0, 1, 0) || outside(c, 0, -1, 0)) return 0;
        int p = 0;
        for (int i = 0; i < 2 * SIDES; i++) if (c[3 * i + 2] >= NEAR_W) p = point(p, c[3 * i], c[3 * i + 1], c[3 * i + 2]);
        // edges crossing the near plane: both rings around, then the sides
        for (int k = 0; k < SIDES; k++) {
            int l = (k + 1) % SIDES;
            p = cut(p, k, l);
            p = cut(p, SIDES + k, SIDES + l);
            p = cut(p, k, SIDES + k);
        }
        return hull(p, at);
    }

    private static int point(int p, double x, double y, double w) {
        POINTS[2 * p] = x / w;
        POINTS[2 * p + 1] = y / w;
        return p + 1;
    }

    /** The point where corner edge {@code a}–{@code b} crosses the near plane, if it does. */
    private static int cut(int p, int a, int b) {
        float[] c = CORNERS;
        double da = c[3 * a + 2] - NEAR_W, db = c[3 * b + 2] - NEAR_W;
        if ((da >= 0) == (db >= 0)) return p;
        double f = da / (da - db);
        return point(p, c[3 * a] + f * (c[3 * b] - c[3 * a]), c[3 * a + 1] + f * (c[3 * b + 1] - c[3 * a + 1]), NEAR_W);
    }

    /** Convex hull of {@link #POINTS} ({@code p} of them) into {@link #HULL} from corner {@code at} (monotone chain); its corner count. */
    private static int hull(int p, int at) {
        int[] s = SORTED;
        for (int i = 0; i < p; i++) {
            int k = i;
            for (; k > 0 && before(i, s[k - 1]); k--) s[k] = s[k - 1];
            s[k] = i;
        }
        if (p < 3) return 0;
        int h = 0;
        for (int pass = 0; pass < 2; pass++) {
            int start = h;
            for (int q = 0; q < p; q++) {
                int i = s[pass == 0 ? q : p - 1 - q];
                while (h - start >= 2 && turn(at + h - 2, at + h - 1, i) <= 0) h--;
                HULL[2 * (at + h)] = POINTS[2 * i];
                HULL[2 * (at + h) + 1] = POINTS[2 * i + 1];
                h++;
            }
            h--; // the chain's last point starts the other chain
        }
        return h;
    }

    private static boolean before(int i, int j) {
        return POINTS[2 * i] < POINTS[2 * j] || POINTS[2 * i] == POINTS[2 * j] && POINTS[2 * i + 1] < POINTS[2 * j + 1];
    }

    /** Cross product of hull corners {@code a} → {@code b} and point {@code i}: positive for a left turn. */
    private static double turn(int a, int b, int i) {
        return (HULL[2 * b] - HULL[2 * a]) * (POINTS[2 * i + 1] - HULL[2 * a + 1])
                - (HULL[2 * b + 1] - HULL[2 * a + 1]) * (POINTS[2 * i] - HULL[2 * a]);
    }

    /** All clip-space corners {@code c} beyond one plane {@code w − a·x − b·y ≥ near}. */
    private static boolean outside(float[] c, float a, float b, float near) {
        for (int i = 0; i < c.length / 3; i++) if (c[3 * i + 2] - a * c[3 * i] - b * c[3 * i + 1] - near >= 0) return false;
        return true;
    }

    /**
     * Fire light beneath frame mushrooms (after {@link #frame} and frame lighting: {@code f.sun}, {@code f.fireLight}) — texel
     * 12 (rgb, retaining churn time), at ground level, on screen, like pall glow from below: storm glow
     * ({@link FireStorms#glow}: fire-model trust, day and night) per mean flame over the fire zone from the fire map (water and unburned
     * areas emit no light); until the map is trusted, use haze-table glow like the pall-slot haze row
     * ({@code FireStorms.slot}: × (1 − trust)). Above, light from the fire disk and storm smoke below the point ({@code mushAt}).
     */
    static void fire(float partial, PallPass.Frame f) {
        double night = 1 - f.sun.w;
        for (int k = 0; k < MUSHROOMS; k++) {
            ClientNuclear.Active a = ROW[k];
            if (a == null) continue;
            // fire map for this frame: a storm without a pall slot (third detonation) does not update it itself
            a.storm.refresh(a.ticks(partial));
            double gate = a.storm.gate(), storm = FireStorms.glow(gate, night) * a.storm.meanFlame();
            double table = (1 - gate) * a.pall.fireBelow(a.ticks(partial));
            // texel w holds cap churn time (write): leave it intact or the cap will stop
            int o = k * WIDTH * 4;
            float churn = f.mushrooms[o + 4 * 12 + 3];
            put(f.mushrooms, o, 12, storm * FireStorms.FIRE_R + table * f.fireLight.x, storm * FireStorms.FIRE_G + table * f.fireLight.y,
                    storm * FireStorms.FIRE_B + table * f.fireLight.z, churn);
        }
    }

    /**
     * Fireballs and caps as world light sources ({@code fx_pall_composite}: {@code PallBalls}, {@code PallBallLight}):
     * up to {@link #BALLS} strongest at the eye, from all detonations — ground in frame is lit even if the ball is behind the viewer.
     * Column i of {@code balls} — cap center relative to eye (xyz), cap radius (w), blocks; {@code light} — black-body light at its
     * visible temperature on a white wall at its surface, with eye adaptation ({@code exposure}, rgb, like the beam in
     * {@code fx_pall}), and air extinction, 1/block (w). Empty columns are zero. Returns whether any ball lights the ground
     * directly beneath it (nearest to it) by at least {@link #BALL_SEEN} of frame open-sky light {@code open}
     * (brightness, linear); otherwise the composite pass skips it.
     */
    static boolean balls(List<ClientNuclear.Active> all, Vec3 eye, float partial, double airSigma, double exposure, double open,
                         Matrix4f balls, Matrix4f light) {
        balls.zero();
        light.zero();
        java.util.Arrays.fill(BALL_WEIGHT, 0);
        boolean seen = false;
        for (ClientNuclear.Active a : all) {
            MushroomModel.Shape s = shape(a, partial);
            if (s == null) continue;
            Detonation d = a.d;
            FlashLight.source(s, d.yieldKt(), d.surface(), BALL);
            double r = d.blocks(s.capR()), h = Math.max(d.blocks(s.capY()), r), surface = BALL[3] * exposure;
            // ground directly below ball is nearest to it
            boolean lit = surface * r * r / (h * h) >= BALL_SEEN * Math.max(open, 1e-4);
            if (!lit) continue;
            centre(a, s, CENTRE);
            double dx = CENTRE[0] - eye.x, dy = CENTRE[1] - eye.y, dz = CENTRE[2] - eye.z;
            double w = surface * r * r / Math.max(dx * dx + dy * dy + dz * dz, r * r);
            int slot = 0;
            for (int i = 1; i < BALLS; i++) if (BALL_WEIGHT[i] < BALL_WEIGHT[slot]) slot = i;
            if (w <= BALL_WEIGHT[slot]) continue;
            BALL_WEIGHT[slot] = w;
            seen = true;
            balls.setColumn(slot, COLUMN.set((float) dx, (float) dy, (float) dz, (float) r));
            light.setColumn(slot, COLUMN.set((float) (BALL[0] * exposure), (float) (BALL[1] * exposure), (float) (BALL[2] * exposure),
                    (float) (airSigma / d.scale())));
        }
        return seen;
    }

    /**
     * Ball light on a world face ({@code mushBallFace} in {@code mushroom.glsl}), fraction of ball light on a white wall facing it
     * without air: direct beam e^(−σd) by face cosine {@code nv}; air-scattered light is combined direct and
     * scattered transmission ({@link ThermalModel#transmittance}, Glasstone fig. 7.104) minus direct, from sky around the ball, onto
     * the face by (1 + nv)/2 (est.) (forward scatter lights from the ball side); ball light reflected by ground of albedo {@code albedo}
     * onto horizontal (ball elevation sine {@code vy}) uses the face's visible ground share, (1 − ny)/2. Under
     * pall — direct and scattered near the ball through pall ({@code through}), and pall-scattered light downward onto horizontal
     * ({@code diffuse} per unit light above pall), onto face by (1 + ny)/2; without pall — 1 and 0. {@code sd} is air σd to
     * the ball (σ = 3.912/V).
     * <p>
     * Without scatter and reflection, faces turned away from the ball stayed in daylight alone, while faces toward it at 3–5 km
     * from 15 kt at the second maximum were ~250 times brighter than noon (18.10 complaint: "second sun", hard shadows over the whole
     * map): in clear weather at 4 km, scattered light is 0.2 of ball light (direct 0.46); ground reflects one fifth of the light
     * falling on it. Below ~0.05 V (1 km in clear weather), Glasstone's formula gives less transmittance than direct light — no scattered light
     * there, leaving ground reflection (deviation: nearby direct light is already much stronger).
     */
    static double ballFace(double nv, double vy, double ny, double sd, double albedo, double through, double diffuse) {
        double direct = Math.exp(-sd);
        double scattered = Math.max(ThermalModel.transmittance(Math.max(sd, 0), Sight.KOSCHMIEDER) - direct, 0);
        double beam = direct * Math.max(nv, 0) + scattered * 0.5 * (1 + nv);
        double ground = direct * Math.max(vy, 0) + scattered * 0.5 * (1 + vy);
        double sky = (direct + scattered) * diffuse;
        return beam * through + sky * 0.5 * (1 + ny) + albedo * (ground * through + sky) * 0.5 * (1 - ny);
    }

    /**
     * One linear world-pixel channel under ball light ({@code relit} in {@code fx_pall_composite}): on-screen world
     * {@code world}, share of its previous on-screen light {@code kept} (shadow), on-screen open-sky light on a white block
     * {@code open} (Minecraft lightmap), ball light on a white wall {@code added} (linear). Block color is pixel
     * divided by open-sky light, capped at white.
     */
    static double relit(double world, double kept, double open, double added) {
        double lin = PallLight.linear(world);
        return lin * PallLight.linear(kept) + Math.min(lin / Math.max(PallLight.linear(open), 1e-4), 1) * added;
    }

    /** Detonation mushroom at frame time, on its motion age; null — not yet present or dispersed. */
    static MushroomModel.Shape shape(ClientNuclear.Active a, float partial) {
        Detonation d = a.d;
        // the mushroom is in the air: its motion age (real time plus the jumps counted since the detonation)
        double t = a.airSeconds(partial);
        // ground front reach (skirt is dust at the stem base, no farther than the front)
        double front = d.metres(d.frontRadius(a.ticks(partial)));
        double hob = Math.max(0, d.hobMetres());
        return MushroomModel.shape(t, d.yieldKt(), hob, d.surface(), Math.sqrt(Math.max(0, front * front - hob * hob)),
                ua.zentix.incoming.nuclear.model.StemDust.ready(d.yieldKt(), hob, d.surface(), d.visibility()));
    }

    /**
     * World cap center (ball center while a ball), blocks: x, y, z into {@code out}; mushroom axis at this height has drifted
     * by its wind share ({@code mushLocal}). Ball light source ({@link MushroomModel#light}).
     */
    static void centre(ClientNuclear.Active a, MushroomModel.Shape s, double[] out) {
        Detonation d = a.d;
        double along = driftAlong(d, s);
        out[0] = d.burst().x + Math.cos(d.windDir()) * along;
        out[1] = d.groundY() + d.blocks(s.capY());
        out[2] = d.burst().z + Math.sin(d.windDir()) * along;
    }

    /** Downwind cap-center drift, blocks: mushroom axis at its height ({@link #centre}). */
    static double driftAlong(Detonation d, MushroomModel.Shape s) {
        double share = MushroomModel.driftShare(d.blocks(s.capY()), Math.max(d.blocks(s.endTop()), 1));
        return d.blocks(d.windSpeed() * s.t()) * share;
    }

    /** Full-share wind drift, blocks: x, z into {@code out}. */
    private static void drift(Detonation d, double t, double[] out) {
        double w = d.blocks(d.windSpeed() * t);
        out[0] = Math.cos(d.windDir()) * w;
        out[1] = Math.sin(d.windDir()) * w;
    }

    /**
     * Mushroom bound radius around its axis, m (without drift): matter reach of cap, stem and skirt with billows. A part's
     * billowed edge is where its measure is no greater than 1 + {@code REACH}·unit/smaller semiaxis ({@code mushGap}: measure grows no
     * faster than distance divided by the smaller semiaxis). Stem is widest at ground or cap ({@link MushroomModel#stemRadius}
     * is convex).
     */
    static double reach(MushroomModel.Shape s) {
        double u = capUnit(s);
        double cap = Math.max(s.ringR() + s.ringA() * (1 + REACH_CAP * u / Math.min(s.ringA(), s.ringB())),
                s.domeR() * (1 + REACH_CAP * u / Math.min(s.domeR(), s.domeH())));
        double flare = MushroomModel.dustFlare(s);
        double stem = s.stemTau() > 0
                ? (1 + REACH_STEM) * Math.max(MushroomModel.stemRadius(0, s.stemR(), flare), MushroomModel.stemRadius(1, s.stemR(), flare)) : 0;
        double skirt = s.skirtTau() > 0 ? s.skirtR() + s.skirtW() * (1 + REACH_SKIRT * skirtUnit(s) / Math.min(s.skirtW(), s.skirtH())) : 0;
        return Math.max(1, Math.max(cap, Math.max(stem, skirt)));
    }

    /** Mushroom bound top above ground zero, m: cap with dome, stem, skirt. */
    static double top(MushroomModel.Shape s) {
        double u = capUnit(s);
        double cap = Math.max(s.capY() + s.ringB() * (1 + REACH_CAP * u / Math.min(s.ringA(), s.ringB())),
                s.domeY() + s.domeH() * (1 + REACH_CAP * u / Math.min(s.domeR(), s.domeH())));
        double skirt = s.skirtTau() > 0 ? s.skirtH() * (1 + REACH_SKIRT * skirtUnit(s) / Math.min(s.skirtW(), s.skirtH())) : 0;
        return Math.max(1, Math.max(cap, Math.max(stemTop(s), skirt)));
    }

    /** Transported dust front plus its existing billow/soft-edge reach, as in {@code mushGap}. */
    static double stemTop(MushroomModel.Shape s) {
        double flare = MushroomModel.dustFlare(s);
        double radius = Math.max(MushroomModel.stemRadius(0, s.stemR(), flare), MushroomModel.stemRadius(1, s.stemR(), flare));
        return s.stemTop() + REACH_STEM * radius;
    }

    /** Detonation water column at mushroom time; null — not a "water burst", column not yet risen or already fallen. */
    @Nullable
    static WaterModel.Column column(ClientNuclear.Active a, MushroomModel.Shape s) {
        return a.water.wet() > 0 ? WaterModel.column(s.t(), a.d.yieldKt()) : null;
    }

    /**
     * Bound radius with water column, m: billowed wall and crown, like mushroom parts, using the elliptical cross-section measure of the crown
     * ring ({@code mushGap}); wall uses distance.
     */
    static double reach(MushroomModel.Shape s, @Nullable WaterModel.Column c) {
        if (c == null) return reach(s);
        double r = REACH_COLUMN * columnUnit(c), a = c.crownA();
        return Math.max(reach(s), Math.max(c.mid() + c.half() + r, c.mid() + a * (1 + r / Math.min(a, c.crownH()))));
    }

    /** Bound top with water column above water, m. */
    static double top(MushroomModel.Shape s, @Nullable WaterModel.Column c) {
        if (c == null) return top(s);
        double r = REACH_COLUMN * columnUnit(c);
        return Math.max(top(s), c.wallTop() + c.crownH() * (1 + r / Math.min(c.crownA(), c.crownH())));
    }

    /** Column billow unit, m ({@code mushColumnUnit}): wall thickness. */
    static double columnUnit(WaterModel.Column c) {
        return 2 * c.half();
    }

    /**
     * Bounds ({@code mushSpan}): cylinder along an axis tilted by {@code drift} at rise-end height {@code end}.
     * Drift fraction grows with height only up to {@code end} ({@code mushShare}); above the top and below ground (down to 0.05 top), the mushroom
     * axis no longer tilts, while the inclined axis keeps receding: widen bounds by that amount. All values use the same units.
     */
    static double boundRadius(double reach, double drift, double top, double end) {
        return reach + drift * Math.max(0.05 * top, top - end) / end;
    }

    /** Cap billow unit, m ({@code mushCapUnit}): smaller semiaxis of ring cross-section. */
    static double capUnit(MushroomModel.Shape s) {
        return Math.min(s.ringA(), s.ringB());
    }

    /** Skirt billow unit, m ({@code mushSkirtUnit}): smaller semiaxis of its cross-section. */
    static double skirtUnit(MushroomModel.Shape s) {
        return Math.min(s.skirtW(), s.skirtH());
    }

    /**
     * Mushroom shadow in frustum ({@code rays}: daytime shadow direction, {@link #shadowSun}): its whole-life bound box (body
     * reach around the half-drifted axis) extended away from the sun to world bottom {@code bottom} (y) — mushroom shadow falls
     * on ground even if the mushroom itself is out of frame (looking down while in its shadow). Coarse: it only fills slots no
     * mushroom on screen takes ({@link #frame}). {@code c}: its water column, {@code foot}: its base inflow ({@link #foot}).
     */
    private static boolean shadowInView(Detonation d, MushroomModel.Shape s, @Nullable WaterModel.Column c, double[] foot, Vec3 eye,
                                        double[] rays, double bottom, FrustumIntersection frustum) {
        double[] w = DRIFT;
        drift(d, s.t(), w);
        double r = reach(d, s, c, foot) + 0.5 * Math.hypot(w[0], w[1]);
        float cx = (float) (d.burst().x + 0.5 * w[0] - eye.x), cz = (float) (d.burst().z + 0.5 * w[1] - eye.z), ground = (float) (d.groundY() - eye.y);
        LO.set((float) (cx - r), (float) (ground - BELOW), (float) (cz - r));
        HI.set((float) (cx + r), (float) (ground + d.blocks(top(s, c))), (float) (cz + r));
        // bound top descends along sunlight to world bottom: horizontal distance is height divided by tangent of sun elevation
        double fall = (HI.y - (bottom - eye.y)) / rays[1];
        float sx = (float) (-rays[0] * fall), sz = (float) (-rays[2] * fall);
        LO.set(Math.min(LO.x, LO.x + sx), (float) Math.min(LO.y, bottom - eye.y), Math.min(LO.z, LO.z + sz));
        HI.set(Math.max(HI.x, HI.x + sx), HI.y, Math.max(HI.z, HI.z + sz));
        return frustum.intersectAab(LO, HI, SIDES_AND_NEAR) < 0;
    }

    /**
     * Unit sun direction for shadow ({@code mushShadowSun}): elevation sine at least {@link #SHADOW_LOW},
     * horizontal direction matches sun. Into {@code out}.
     */
    static void shadowSun(double x, double y, double z, double[] out) {
        double e = Math.clamp(y, SHADOW_LOW, 1), h = Math.hypot(x, z);
        if (h < 1e-6) {
            out[0] = 0;
            out[1] = 1;
            out[2] = 0;
            return;
        }
        double c = Math.sqrt(1 - e * e) / h;
        out[0] = x * c;
        out[1] = e;
        out[2] = z * c;
    }

    /** Axes of the plane perpendicular to direction {@code s} ({@code mushShadowAxes}): a across s and world z axis, b = s × a. */
    static void shadowAxes(double[] s, double[] a, double[] b) {
        double cx = s[1], cy = -s[0], cz = 0;
        if (cx * cx + cy * cy < 0.01) {
            cx = 0;
            cy = s[2];
            cz = -s[1];
        }
        double l = Math.sqrt(cx * cx + cy * cy + cz * cz);
        a[0] = cx / l;
        a[1] = cy / l;
        a[2] = cz / l;
        b[0] = s[1] * a[2] - s[2] * a[1];
        b[1] = s[2] * a[0] - s[0] * a[2];
        b[2] = s[0] * a[1] - s[1] * a[0];
    }

    /**
     * Sun light above a point at height h over ground zero from three shadow-map layers ({@code mushShadowLayer}):
     * t0 above ground zero, t1 midway between it and world top, t2 above world top ({@code top} — world top above that same ground).
     */
    static double shadowLayer(double h, double top, double t0, double t1, double t2) {
        double x = Math.clamp(h / Math.max(top, 1), 0, 1);
        return x < 0.5 ? t0 + (t1 - t0) * 2 * x : t1 + (t2 - t1) * (2 * x - 1);
    }

    /**
     * Cloud half-width across the sun ({@code mushAcross}): radius of a circle with the same area as the shadow of a column of radius r
     * and height h on a plane perpendicular to the sun at elevation {@code mu} (sine): πr²·μ from top, 2rh·√(1 − μ²) from side.
     */
    static double across(double r, double h, double mu) {
        return Math.sqrt(r * (r * mu + 2 / Math.PI * h * Math.sqrt(Math.max(1 - mu * mu, 0))));
    }

    /**
     * Fraction of cloud-forward-scattered light reaching horizontal ground, in units of incident beam on it (beam cosine
     * {@code mu}), relative to an edgeless layer ({@code mushSeen}): a cloud of half-width w across at distance d along the
     * sun direction appears as a disk with hemispherical flux fraction v = w²/(w² + d²); onto ground, v·(μ + (1 − μ)·v/2) (infinite
     * layer (1 + μ)/2, narrow cloud like a beam, v·μ).
     */
    static double seen(double w, double d, double mu) {
        double v = w * w / Math.max(w * w + d * d, 1e-6);
        return v * (mu + (1 - mu) * 0.5 * v) / mu;
    }

    /**
     * Fraction of sunlight transmitted by mushroom matter to a shadow-map layer ({@code through} in {@code fx_mush_shadow}):
     * direct beam through optical depth {@code tau}, plus light scattered forward by it (two streams in a column along the sun, albedo {@code w},
     * asymmetry {@code g} after peak truncation), with {@link #seen} fraction — cloud of half-width {@code width}, centered
     * {@code d} from the layer.
     */
    static double shadowThrough(double tau, double d, double width, double w, double g, double mu) {
        if (tau < 1e-4) return 1;
        double scattered = Math.max(PallLight.diffuse(w, g, tau, tau, 0, 1, 1, 1, 0, 0, 0, -2.0 / 3), 0);
        return Math.exp(-tau) + scattered * seen(width, d, mu);
    }

    /**
     * Mushroom shadow-map tile in the plane across the sun (axes {@code a}, {@code b}, {@link #shadowAxes}), relative to ground zero:
     * projection of bounds ({@code mushLine}: cylinder of radius {@code boundR} around an axis tilted by drift {@code dx}, {@code dz}
     * at height {@code end}, from −0.05 top {@code top} to top), with {@link #SHADOW_PAD} texel margin on each side.
     * Into {@code out}: u, v origin and sides. All values in blocks.
     */
    static void shadowRect(double[] a, double[] b, double boundR, double dx, double dz, double top, double end, double[] out) {
        double kx = dx / Math.max(end, 1), kz = dz / Math.max(end, 1), lo = -0.05 * top;
        for (int i = 0; i < 2; i++) {
            double[] e = i == 0 ? a : b;
            // axis is a line from bottom to top: projection extrema at endpoints; cross-section circle gives ± radius × plane-axis horizontal component
            double p0 = e[0] * kx * lo + e[1] * lo + e[2] * kz * lo, p1 = e[0] * kx * top + e[1] * top + e[2] * kz * top;
            double r = boundR * Math.hypot(e[0], e[2]);
            double min = Math.min(p0, p1) - r, size = Math.max(Math.abs(p1 - p0) + 2 * r, 1);
            double padded = size * SHADOW / (SHADOW - 2.0 * SHADOW_PAD);
            out[i] = min - SHADOW_PAD * padded / SHADOW;
            out[2 + i] = padded;
        }
    }

    /**
     * Ball surface pattern at t (detonation seconds), into {@code out}: pattern frame position and its cap share
     * ({@code mushroom.glsl}: texel 16 z, w). Position: −1 before brightness minimum (surface is the smooth shock front,
     * no pattern); −1 to 0 until breakaway (uneven interior emerges through the clearing front,
     * {@code FireballModel.unmasked}); then frame follows rise distance ({@code FireballModel.surfaceRise}). Share while the ball is
     * a ball: 1 − ring fraction ({@code MushroomModel.rollUp}); billow tongues color ring edges (MUSH_SKIN). Pattern not loaded
     * ({@code ready}) means share 0: ball as before.
     */
    static void ballSurface(double t, double hobM, double yieldKt, boolean surface, boolean ready, double[] out) {
        ballSurface(t, hobM, yieldKt, surface, ready ? NukeBallSurface.rises() : null, out);
    }

    /** Same from pattern frame distances {@code rises} (null — pattern not loaded). */
    static void ballSurface(double t, double hobM, double yieldKt, boolean surface, float[] rises, double[] out) {
        double unmasked = FireballModel.unmasked(t, yieldKt);
        double frame = rises == null ? 0 : NukeBallSurface.frame(rises, FireballModel.surfaceRise(t, hobM, yieldKt, surface));
        out[0] = unmasked < 1 ? unmasked - 1 : frame;
        out[1] = rises != null ? 1 - MushroomModel.rollUp(t, yieldKt, surface) : 0;
    }

    /** Emission texels 10.xy / 16.x consumed by mushAt: source temperature and cooling-constrained edge contrast. */
    static void emission(MushroomModel.Shape s, double y, boolean surface, float[] into, int o) {
        double core = FlashLight.coreTemperature(s, y, surface);
        into[o + 10 * 4] = (float) MushroomModel.AMBIENT_K;
        into[o + 10 * 4 + 1] = (float) (core - MushroomModel.AMBIENT_K);
        into[o + 16 * 4] = (float) FlashLight.edgeShare(s, y, surface, core);
    }

    /**
     * Mushroom into a table row starting at {@code o} ({@code mushroom.glsl}: mushroom table); by day ({@code day}) also its shadow-map
     * tile, whose upper layer is world top {@code worldTop} (y).
     */
    private static void write(ClientNuclear.Active a, MushroomModel.Shape s, Vec3 eye, float partial, boolean day, double worldTop,
                              float[] into, int o) {
        Detonation d = a.d;
        double t = s.t(), y = d.yieldKt();
        double[] w = DRIFT;
        drift(d, t, w);
        WaterModel.Column c = column(a, s);
        double top = d.blocks(top(s, c)), end = Math.max(d.blocks(s.endTop()), 1);
        foot(a, s, partial, FOOT_LAYER);
        double boundR = boundRadius(reach(d, s, c, FOOT_LAYER), Math.hypot(w[0], w[1]), top, end);
        double ringA = d.blocks(s.ringA()), ringB = d.blocks(s.ringB());
        // cap matter (drops, NO₂, soil; over water the ball lofts water, not soil), and its extinction: optical depth across
        // the smaller ring-section diameter divided by that diameter in blocks
        double wet = a.water.wet(), soil = MushroomModel.soil(y, d.hobMetres(), d.surface()) * (1 - a.water.under());
        double across = 2 * Math.min(ringA, ringB);
        // steam follows water picked up by the rolling ring: absent for the ball
        double capSigma = capTau(s, capMatter(s, soil, wet * MushroomModel.rollUp(t, y, d.surface()), CAP)) / Math.max(across, 1);
        double skirtSigma = s.skirtTau() / Math.max(2 * d.blocks(Math.min(s.skirtW(), s.skirtH())), 1);
        put(into, o, 0, d.burst().x - eye.x, d.burst().z - eye.z, d.groundY() - eye.y, 1);
        put(into, o, 1, w[0], w[1], d.blocks(s.endTop()), boundR);
        put(into, o, 2, d.blocks(s.capY()), d.blocks(s.capR()), d.blocks(s.ringR()), top);
        put(into, o, 3, ringA, ringB, d.blocks(s.domeY()), d.blocks(s.domeR()));
        // cap billow tile is two smaller cross-section diameters: each billow a bubble half the cross-section
        put(into, o, 4, d.blocks(s.domeH()), capSigma, Math.max(across, 1), t);
        put(into, o, 5, CAP[0], CAP[1], CAP[2], CAP[3]);
        put(into, o, 6, d.blocks(s.stemTop()), d.blocks(s.stemR()), d.blocks(MushroomModel.dustFlare(s)), s.stemTau());
        // stem and skirt dust is the layer's around ground zero: its soil's colour
        int dust = mix(DUST, SAND, a.ground.hasSand() ? a.ground.sand(d.burst().x, d.burst().z) : 0);
        matter(into, o, 7, mix(dust, STEAM, 0.8 * wet));
        put(into, o, 8, d.blocks(s.skirtR()), d.blocks(s.skirtW()), d.blocks(s.skirtH()), skirtSigma);
        matter(into, o, 9, mix(dust, CloudPuffs.SPRAY, a.water.under()));
        put(into, o, 10, 0, 0, d.blocks(s.capBottom()), Math.max(1, 3 * d.blocks(s.stemR())));
        // stem jets rise with air drawn by the ring (MushroomModel.stemRise); fires below mushroom: storm smoke top
        // (the same top reached by its pall columns, FireStorms.slot), and fire-zone radius (light is fire, after frame
        // lighting)
        put(into, o, 11, d.blocks(MushroomModel.stemRise(t, d.hobMetres(), y, d.surface())), a.pall.hazeTop(), a.pall.fireReach(), FOOT_LAYER[4]);
        // cap churn time (fire light beneath mushroom is fire, after frame lighting)
        put(into, o, 12, 0, 0, 0, churn(d).at(t));
        // water column: wall extinction is transverse optical depth divided by wall thickness, × water not yet fallen and no longer steam, × degree of
        // "water burst"; wall jets move with water — vertical noise offset by column top (up while growing, down
        // while falling)
        if (c != null) {
            double half = d.blocks(c.half()), water = c.water() * WaterModel.columnShow(t, y) * wet;
            put(into, o, 13, d.blocks(c.mid()), half, d.blocks(c.wallTop()), COLUMN_TAU * water / Math.max(2 * half, 1));
            matter(into, o, 14, CloudPuffs.SPRAY, G_WATER);
            put(into, o, 15, d.blocks(c.crownR()), d.blocks(c.crownH()), d.blocks(c.top()), d.blocks(COLUMN_TILE * WaterModel.columnRadius(y)));
        }
        // ball and cap outside: edge share of core temperature contrast (full for ball), edge-billow amplitude (smooth sphere for ball);
        // ball surface pattern (NukeBallSurface): frame position and pattern share versus billow tongues (ballSurface)
        double[] ball = BALL_SURFACE;
        ballSurface(t, d.hobMetres(), y, d.surface(), NukeBallSurface.ready(), ball);
        put(into, o, 16, 0, MushroomModel.billows(t, y, d.surface()), ball[0], ball[1]);
        emission(s, y, d.surface(), into, o);
        if (day) {
            // sun shadow: map tile projects bounds across the sun; layers above ground zero, midway
            // between it and world top, and above world top
            shadowRect(AXIS_A, AXIS_B, boundR, w[0], w[1], top, end, RECT);
            put(into, o, SHADOW_RECT, RECT[0], RECT[1], RECT[2], RECT[3]);
        }
        // ground beneath mushroom is dust-layer top at stem base (reflection from below onto stem, skirt and cap underside)
        groundUnder(a, d.blocks(s.stemR()), partial, GROUND);
        put(into, o, SHADOW_TOP, Math.max(worldTop - d.groundY(), 16), GROUND[0], GROUND[1], GROUND[2]);
        put(into, o, FOOT, FOOT_LAYER[0], FOOT_LAYER[1], FOOT_LAYER[2], FOOT_LAYER[3]);
        new FootColumn(FOOT_LAYER[0], FOOT_LAYER[1], FOOT_LAYER[2], Math.min(FOOT_LAYER[3], d.blocks(s.stemTop())), FOOT_LAYER[4])
                .pack(FOOT_LAYER[4], into, o + 4 * FOOT_COLUMNS);
    }

    private static final double[] FOOT_LAYER = new double[5], LAYER_AT = new double[2];

    /**
     * Stem-base inflow into {@code out} ({@code mushroom.glsl}: texel 19), blocks: wave dust-layer top at stem
     * wall, ground extinction × mushroom share (1/block; {@link PallField#footLayer}; inflow disperses with mushroom),
     * inflow share at wall ({@link DustModel#stemShare}: same as dust carried by stem), and how far stem air has risen since inflow began at
     * the wall ({@link MushroomModel#stemRise} since front arrival + {@link DustModel#stemFrom}: immediate for surface burst, for
     * airburst after the ball downdraft subsides). Without stem dust or pall, no inflow (share 0).
     */
    static void foot(ClientNuclear.Active a, MushroomModel.Shape s, float partial, double[] out) {
        foot(a.d, a.pall, NukePall.water(a), s, a.ticks(partial), out);
    }

    /** Same for detonation {@code d} with pall {@code pall} and water beneath it {@code water} at {@code ticks} (client ticks). */
    static void foot(Detonation d, PallField pall, PallField.Water water, MushroomModel.Shape s, double ticks, double[] out) {
        out[0] = 1;
        out[1] = out[2] = out[3] = out[4] = 0;
        if (s.stemTau() <= 0 || !pall.visible(ticks)) return;
        double hob = Math.max(0, d.hobMetres()), y = d.yieldKt(), t = s.t();
        double wall = MushroomModel.stemRadius(0, s.stemR(), MushroomModel.dustFlare(s));
        pall.footLayer(d.blocks(wall), ticks, water, LAYER_AT);
        double from = HobBlast.arrivalSeconds(wall, hob, y) + DustModel.stemFrom(hob, y, FireballModel.maxRadius(y, d.surface()));
        if (t <= from || LAYER_AT[0] <= 0) return;
        out[0] = LAYER_AT[1];
        out[1] = LAYER_AT[0] * s.life();
        out[2] = DustModel.stemShare(wall, y);
        out[3] = d.blocks(MushroomModel.stemRise(t, hob, y, d.surface()) - MushroomModel.stemRise(from, hob, y, d.surface()));
        out[4] = footMerge(out[0], out[1], Math.min(out[3], d.blocks(s.stemTop())),
                s.stemTau() / (2 * d.blocks(MushroomModel.stemRadius(d.metres(out[0]) / Math.max(s.capBottom(), 1), s.stemR(), MushroomModel.dustFlare(s)))));
    }

    /**
     * Height at which inflow merges into stem, blocks: where layer plus inflow at wall ({@link #footBoth}: σ/(1 + (h/top)²), below inflow
     * dust front {@code rise}) matches stem {@code stem} (extinction at layer top, 1/block; barely varies with height at the
     * base); above this, layer dust is mixed into the stem and the band behind the wall has faded
     * ({@link #footBand}). No higher than the inflow dust front.
     */
    static double footMerge(double top, double sigma, double rise, double stem) {
        double t = Math.max(top, 1), ratio = stem > 0 ? sigma / stem : Double.POSITIVE_INFINITY;
        double h = ratio > 1 ? t * Math.sqrt(ratio - 1) : 0;
        return Math.max(0, Math.min(h, rise));
    }

    /**
     * Mushroom bound radius in blocks including base inflow ({@link #foot}: {@code foot}): inflow band beyond the stem wall
     * is no wider than layer top ({@link #footWidth} at ground); billowed stem no wider than at ground or cap.
     */
    static double reach(Detonation d, MushroomModel.Shape s, @Nullable WaterModel.Column c, double[] foot) {
        double r = d.blocks(reach(s, c));
        if (foot[2] <= 0) return r;
        double flare = MushroomModel.dustFlare(s);
        double stem = (1 + REACH_STEM) * Math.max(MushroomModel.stemRadius(0, s.stemR(), flare), MushroomModel.stemRadius(1, s.stemR(), flare));
        return Math.max(r, d.blocks(stem) + foot[2] * footWidth(0, foot[0]));
    }

    /**
     * Inflow band beyond the stem wall at height {@code h} above ground, for a layer of height {@code top} (same units;
     * {@code mushFootWidth}): ground-level wind toward the stem carries wave dust into it and turns upward along its wall —
     * flow in a "ground–wall" corner (stream function ψ = x·z): the streamline along the distant layer top turns upward
     * at the wall, x·z → top². Smoothed near ground: top/√(1 + (h/top)²). (est.) Planar corner, while stem radius is of the same order as the layer.
     */
    static double footWidth(double h, double top) {
        double t = Math.max(top, 1), u = h / t;
        return t / Math.sqrt(1 + u * u);
    }

    /**
     * Fraction of ground-level layer extinction carried by inflow at height {@code h} ({@code mushFootShare}): a thinner band means
     * 1/(1 + (h/top)²), also diluted by the stem (est.).
     */
    static double footShare(double h, double top) {
        double u = h / Math.max(top, 1);
        return 1 / (1 + u * u);
    }

    /** Layer plus inflow at wall at height {@code h} ({@code mushFootBoth}): below inflow dust front {@code rise}, layer dust; above, none yet. */
    static double footBoth(double h, double top, double sigma, double rise) {
        double t = Math.max(top, 1);
        return sigma * footShare(h, t) * Math.max(0, Math.min(1, (rise - h) / t));
    }

    /**
     * Inflow extinction at height {@code h} without edge fraction ({@code mushFootDensity}): ground-level layer dust {@code sigma} ×
     * {@link #footShare} minus what the layer itself holds at this height ({@link PallField#profile}); at the wall, layer plus
     * inflow give sigma·footShare, without a step at layer top (air carries dust without dilution: inflow share
     * {@code share} sets band width, {@link #footBand}, not density; without inflow, 0); above {@code rise} (stem-air rise
     * since inflow began), no layer dust yet.
     */
    static double footDensity(double h, double top, double sigma, double share, double rise) {
        if (h < 0 || share <= 0) return 0;
        return Math.max(footBoth(h, top, sigma, rise) - sigma * PallField.profile(h / Math.max(top, 1)), 0);
    }

    /**
     * Inflow band beyond the stem wall at height {@code h} ({@code mushFootBand}): {@link #footWidth} × inflow share; from layer
     * top (or half merge height if lower), narrows toward the wall up to merge height {@code merge}
     * ({@link #footMerge}): above it, layer dust is mixed into the stem (carried by the stem, {@code StemDust}). Thus the inflow surface
     * merges into the stem surface rather than ending at a ledge (est.) (narrowing shape).
     */
    static double footBand(double h, double top, double share, double merge) {
        if (share <= 0) return 0;
        return share * footWidth(Math.max(h, 0), top) * footNarrow(h, top, merge);
    }

    /**
     * Inflow share at height {@code h} ({@code mushFootNarrow}): from layer top (or half merge height if lower)
     * fades by merge height {@code merge} (band beyond wall, {@link #footBand}; not density, which already matches
     * the stem there). No merge height (the carpet at the wall no denser than the stem): no band, the stem stands on the carpet.
     */
    static double footNarrow(double h, double top, double merge) {
        if (merge <= 0) return 0;
        return 1 - smooth(Math.min(top, 0.5 * merge), merge + 1e-6, h);
    }

    /**
     * Inflow share at {@code rho} from axis for stem radius {@code r} ({@code mushFootWall}): at the wall and outward; inside
     * the stem, dust is its own ({@code StemDust}). Inflow throughout the stem would fill it at blanket density up to the inflow dust
     * front — a ring across the stem (sandbox frames, review).
     */
    static double footWall(double rho, double r) {
        return smooth(0.6 * r, r, rho);
    }

    private static double smooth(double e0, double e1, double x) {
        double f = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
        return f * f * (3 - 2 * f);
    }

    /** Where around the stem the mushroom samples the underlying dust layer, in stem radii ({@link #groundUnder}). (est.). */
    static final double GROUND_AT = 2;
    private static final double[] GROUND = new double[3];

    /**
     * Ground reflectance beneath mushroom per channel (rgb into {@code out}, linear, in diffuse light): what stem, skirt and cap
     * underside see below is not bare ground ({@code PALL_LAND}, {@code PALL_SEA} over water), but the top of the wave dust layer
     * lying on it ({@link PallField#drawnTau}: dust and spray optical depth as the dust wave draws it, no haze, at {@link #GROUND_AT} stem radii from ground zero; (est.) location
     * is estimated: stem bottom mostly sees nearby ground). Layer above ground uses two streams: ground at τ = 0 toward dust R∞
     * (thick-layer color is dust color itself, {@link NukePall#DUST}; spray over water), as e^(−2kτ) ({@link #slabOver}).
     */
    static void groundUnder(ClientNuclear.Active a, double stemR, float partial, double[] out) {
        double under = a.water.under(), land = PallLight.LAND + (PallLight.SEA - PallLight.LAND) * under, ticks = a.ticks(partial);
        double tau = a.pall.visible(ticks) ? a.pall.drawnTau(GROUND_AT * stemR, 0, ticks, NukePall.water(a)) : 0;
        int top = mix(DUST, CloudPuffs.SPRAY, under);
        double g = PallLight.truncated(G);
        for (int i = 0; i < 3; i++) out[i] = slabOver(PallLight.linear(channel(top, i)), g, tau, land);
    }

    /**
     * Diffuse-light reflectance of a layer of optical depth tau above ground of albedo ground: thin layer gives ground, thick layer gives its R∞
     * (linear thick-layer color r), between them e^(−2kτ) (two streams: light to ground and back decays as e^(−kτ)
     * on each trip; (est.) no multiple reflection between layer and ground — upper estimate of ground share).
     */
    static double slabOver(double r, double g, double tau, double ground) {
        double k = PallLight.k(PallLight.albedo(r, g), g);
        return r + (ground - r) * Math.exp(-2 * k * Math.max(tau, 0));
    }

    /**
     * Air from eye to detonation d's mushroom ({@link Sight.Air}: haze thins with height), in model meters: in blocks the mushroom
     * is effects_scale times smaller, but haze to it is as for the real mushroom at its real altitude above sea level.
     */
    static Sight.Air air(Detonation d, Vec3 eye, double range) {
        return Sight.Air.at(d.metres(eye.y - ua.zentix.incoming.client.fx.ClientAir.now().sea()), range);
    }

    /**
     * Same for shaders ({@code pall.glsl}: {@code PallAir}) in blocks: haze, clean air and weather at eye, 1 / haze-height
     * scale.
     */
    static void air(Detonation d, Vec3 eye, double range, Vector4f out) {
        Sight.Air a = air(d, eye, range);
        double scale = d.scale();
        out.set((float) (a.haze() / scale), (float) (a.clean() / scale), (float) (a.weather() / scale), (float) (1 / (Sight.HAZE_HEIGHT * scale)));
    }

    /** Detonation cap churn clock ({@link MushroomModel#churn}): one table per detonation for its lifetime. */
    static MushroomModel.Churn churn(Detonation d) {
        return CHURN.computeIfAbsent(d, k -> MushroomModel.churn(k.yieldKt(), k.hobMetres(), k.surface()));
    }

    /**
     * Cap matter from its contents ({@link MushroomModel}: drops, NO₂) and soil fraction {@code soil}: into {@code out},
     * albedo ω' per R, G, B channel and asymmetry g' (delta-Eddington, {@link PallLight}); returns extinction σ',
     * 1/m. Drops scatter (σ, asymmetry {@link #G_WATER}); NO₂ absorbs per channel (cross-section × molecules per cubic meter);
     * soil absorbs like a cap of color {@link #CAP_DUSTY} without NO₂. After forward-peak truncation, scattering is σ·(1 − g²), while
     * absorption remains: ω' = σ(1 − g²) / (σ(1 − g²) + Σ absorption) — same as (1 − f)ω/(1 − fω).
     * <p>
     * (est.): soil shifts asymmetry from drops toward pall dust ({@link #G} = 0.6) by soil fraction — no scattering measurements
     * for a dusty cap. After truncation, scattering is σ(1 − 0.36) versus σ(1 − 0.72): a surface-burst cap has
     * σ' 2.3 times that of a drop-only cap of equal water content.
     * <p>
     * One extinction for all channels (shader ray uses one optical depth), from green. NO₂ absorption in red and blue differs
     * from it: by multiples in the ball (no drops); in a freshly rolled 15 kt ring, red σ' is 17 % below
     * green, blue 74 % above; after a minute, 1.4 and 6 %. Color still uses each channel's ω'.
     * Ball before drops is NO₂ only: absorbs and emits its own light (ω' = 0).
     * <p>
     * Steam over water is drops of water picked up by the rolling ring: {@code steam} is water fraction beneath burst × ring
     * fraction ({@link MushroomModel#rollUp}). Material mixture: ω' = (σs₁ + σs₂)/(σe₁ + σe₂), mean ω' weighted by extinction
     * shares; steam gets {@link #STEAM_SHARE}·steam of cap extinction, its ω' from thick-layer color {@link #STEAM}.
     * Extinction and asymmetry stay the cap's: steam is drops like the cap's own drops. Previously steam mixed into on-screen layer color, and
     * inverting Eddington reflectance clamped to zero (negative at ω' &lt; 1/(4 − 3g'), {@link #wallReflectance})
     * raised every channel to ω' = 0.38 in the first steam frame: edge glow fell to ×0.77, and a fresh 1 kt ring turned gray.
     */
    static double capMatter(MushroomModel.Shape s, double soil, double steam, double[] out) {
        double g = G_WATER + (G - G_WATER) * Math.clamp(soil, 0, 1), gt = PallLight.truncated(g);
        double scatter = s.capDrops() * (1 - g * g), green = 0, share = Math.clamp(STEAM_SHARE * steam, 0, 1);
        for (int i = 0; i < 3; i++) {
            double dusty = PallLight.albedo(PallLight.linear(channel(CAP_DUSTY, i)), gt);
            double absorb = MushroomModel.capAbsorption(s, i) + soil * scatter * (1 / dusty - 1);
            double w = scatter / Math.max(scatter + absorb, 1e-30);
            out[i] = w + (steamAlbedo(i, gt) - w) * share;
            if (i == 1) green = absorb;
        }
        out[3] = gt;
        return scatter + green;
    }

    /** Steam albedo ω' in channel i at asymmetry g', from thick-layer color {@link #STEAM}. */
    static double steamAlbedo(int i, double g) {
        return PallLight.albedo(PallLight.linear(channel(STEAM, i)), g);
    }

    /**
     * Diffuse-light reflectance of a semi-infinite cap-matter layer, R∞ ({@code mushWallR} in {@code mushroom.glsl}:
     * walls of hollows between billows): two streams with hemispheric-mean closure (Toon et al. 1989, table 1),
     * (1 − s)/(1 + s), s = √((1 − ω')/(1 − ω'g')), from 0 for pure absorption to 1 for pure scattering. With Eddington closure
     * ({@link PallLight#reflectance}), backscatter γ₂ = (ω(4 − 3g) − 1)/4 is negative at ω' &lt; 1/(4 − 3g'), making R∞
     * negative (down to −0.07 at ω' = 0): a fresh 1 kt ring would have green and blue −0.02 and −0.06 instead of 0.05
     * and 0.02; 15 kt blue, 0.006 instead of 0.08.
     */
    static double wallReflectance(double w, double g) {
        double s = Math.sqrt(Math.max(1 - w, 0) / Math.max(1 - w * g, 1e-4));
        return (1 - s) / (1 + s);
    }

    /** Per-channel screen color 0..1 → RGB. */
    private static int display(double[] rgb) {
        int out = 0;
        for (int i = 0; i < 3; i++) out = out << 8 | (int) Math.round(255 * Math.clamp(rgb[i], 0, 1));
        return out;
    }

    /** Channel i (0 — R, 1 — G, 2 — B) of RGB color, 0..1. */
    private static double channel(int rgb, int i) {
        return ((rgb >> (16 - 8 * i)) & 0xFF) / 255.0;
    }

    /** Cap optical depth across the smaller ring-section diameter at extinction {@code sigma} (1/m, {@link #capMatter}). */
    static double capTau(MushroomModel.Shape s, double sigma) {
        return sigma * 2 * Math.min(s.ringA(), s.ringB());
    }

    /** Matter from thick-layer color (on screen): per-channel albedo ω' and asymmetry g', like pall ({@link PallLight}). */
    private static void matter(float[] into, int o, int texel, int rgb) {
        matter(into, o, texel, rgb, G);
    }

    /** Same with matter scattering asymmetry g. */
    private static void matter(float[] into, int o, int texel, int rgb, double asymmetry) {
        double g = PallLight.truncated(asymmetry);
        for (int i = 0; i < 3; i++) RGB[i] = PallLight.albedo(PallLight.linear(channel(rgb, i)), g);
        put(into, o, texel, RGB[0], RGB[1], RGB[2], g);
    }

    private static void put(float[] into, int o, int texel, double x, double y, double z, double w) {
        int i = o + 4 * texel;
        into[i] = (float) x;
        into[i + 1] = (float) y;
        into[i + 2] = (float) z;
        into[i + 3] = (float) w;
    }

    /** RGB color blend: fraction f of the second. */
    static int mix(int a, int b, double f) {
        double t = Math.max(0, Math.min(1, f));
        int r = 0;
        for (int sh = 16; sh >= 0; sh -= 8) {
            double c = ((a >> sh) & 0xFF) * (1 - t) + ((b >> sh) & 0xFF) * t;
            r |= (int) Math.round(c) << sh;
        }
        return r;
    }
}
