package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.layer.FxQuads;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;

/**
 * Prototype (strike-smoke review, alternative "flipbook"): a conventional blast cloud drawn as a few large baked sprites of a
 * whole simulated explosion cloud, as studio VFX play an EmberGen/Houdini flipbook, instead of hundreds of puffs. The cloud's
 * matter law ({@link CloudModel}, {@code GroundDust}) still decides where, how big, how dense, what colour and how long: this
 * sink receives the same clumps the puffs would get and reduces them to two moments sets, the column (cap and stem) and the
 * ground dust (skirt, wave layer, ejecta curtain, crushed dust); the column is one upright sprite of {@link FxAtlas#plume},
 * as wide and tall as the cap's matter ({@link #EDGE_SIGMAS} σ of its moments) from the ground, its frame the simulation frame
 * of the same height-to-width ratio; the ground dust is one wide low card of the simulation's young dome, upright as seen from
 * the side and lying (the ejecta frames, shot from above) in the share the eye sees it from above, its optical depth saturating
 * at the footage's light dust ({@link #GROUND_TAU}). Opacity is the clumps' opaque area over the sprite's silhouette; colour,
 * six-way shade and sun are the puffs' laws ({@link SmokePuffs#thick}, {@link
 * SmokePuffs#shade}). Mode by {@code -Dincoming.smoke.flipbook} or {@code INCOMING_FLIPBOOK}: {@code real} (128-pixel frames
 * blended along motion vectors), {@code pixel} (32 texels, binary opacity, frames step), {@code off} (the puffs); this branch defaults to {@code real}.
 * <p>
 * Limits of the prototype: no eye-in-cloud veil, no merge of neighbouring clouds, the column is one camera-facing card (from
 * high above it shows the side view). Its cards share the frame's flipbook budget ({@link FlipbookTubes#flush}).
 */
public final class FlipbookClouds {
    public enum Mode { OFF, REAL, PIXEL }

    public static final Mode MODE = switch (System.getProperty("incoming.smoke.flipbook", System.getenv().getOrDefault("INCOMING_FLIPBOOK", "real"))) {
        case "real" -> Mode.REAL;
        case "pixel" -> Mode.PIXEL;
        default -> Mode.OFF;
    };

    static {
        if (MODE != Mode.OFF) ua.zentix.incoming.Incoming.LOG.info("Strike smoke: whole-cloud flipbook prototype, mode {}", MODE);
    }

    private static final Sink SINK = new Sink();
    private static final double[] INFO = new double[4];
    /** Quads drawn in the last frame (scenario log). */
    static int lastQuads, quads;

    private FlipbookClouds() {}

    public static boolean on() {
        return MODE != Mode.OFF;
    }

    /** The sink for this source, or null: the source draws as puffs. */
    static SmokeGrid.Sink take(FarView view, SmokePuffs.Out out, SmokeGrid.Source source, double seconds) {
        if (!on() || !source.flipbook(seconds, INFO)) return null;
        SINK.finish();
        SINK.begin(view, out, source, seconds, INFO[0], INFO[1], INFO[2]);
        return SINK;
    }

    /** End of the frame's sources. */
    static void finish() {
        SINK.finish();
        lastQuads = quads;
        quads = 0;
    }

    /** Matter moments of one part (column or ground): extinction-weighted. */
    static final class Part {
        double w, x, y, z, xx, zz, yy, ks, kd, kw, dr, dg, db, top, reach, low, cover;

        void clear() {
            w = x = y = z = xx = zz = yy = ks = kd = kw = dr = dg = db = cover = 0;
            top = -1e9;
            low = 1e9;
            reach = 0;
        }

        void add(double px, double py, double pz, double ax, double ay, double az, double sh, double sv, double s, double d, double wt,
                 float r, float g, float b) {
            double e = s + d + wt;
            if (!(e > 0)) return;
            w += e;
            x += e * px;
            y += e * py;
            z += e * pz;
            // horizontal second moment: the clump's own σ plus the segment's spread (uniform along ±a: a²/3)
            xx += e * (px * px + sh * sh + ax * ax / 3);
            zz += e * (pz * pz + sh * sh + az * az / 3);
            yy += e * (py * py + sv * sv + ay * ay / 3);
            ks += s;
            kd += d;
            kw += wt;
            dr += d * r;
            dg += d * g;
            db += d * b;
            // visible extent: the clump's edge where its own optical depth falls to the threshold (SmokePuffs.edge)
            double tau = e / (2 * Math.PI * sh * sv);
            double edge = SmokePuffs.edge(tau);
            // opaque area of the clump seen from the side: ∫(1 − e^(−τ₀g)) dA of a Gaussian ≈ 2πσhσv·ln(1 + τ₀) (exact in both limits
            // up to Euler's constant), plus the segment's length
            double len = 2 * Math.hypot(ax, az);
            cover += (2 * Math.PI * sh * sv + len * 2.5 * sv) * Math.log1p(tau);
            if (tau > 0.02) {
                top = Math.max(top, py + Math.abs(ay) + edge * sv);
                low = Math.min(low, py - Math.abs(ay) - edge * sv);
            }
            pending(px, pz, Math.hypot(ax, az) + edge * sh, tau);
        }

        // reach about the part's centre needs the centre: kept as raw extremes, resolved in reach()
        double minX = 1e9, maxX = -1e9, minZ = 1e9, maxZ = -1e9;

        private void pending(double px, double pz, double r, double tau) {
            if (tau <= 0.02) return;
            minX = Math.min(minX, px - r);
            maxX = Math.max(maxX, px + r);
            minZ = Math.min(minZ, pz - r);
            maxZ = Math.max(maxZ, pz + r);
        }

        void reset() {
            clear();
            minX = minZ = 1e9;
            maxX = maxZ = -1e9;
        }

        /**
         * Visible half-width and height from the moments: {@link #EDGE_SIGMAS} σ of the part's whole matter (clumps' own σ and their spread)
         * about its middle. Extremes of single clumps' edges (a dense clump's 3.7σ) put a Shahed-136 cap at 68 m half-width at 20 s.
         */
        double sigmaH() {
            double mx = x / w, mz = z / w;
            return Math.sqrt(Math.max(0.5 * (xx / w - mx * mx + zz / w - mz * mz), 0));
        }

        double sigmaV() {
            double my = y / w;
            return Math.sqrt(Math.max(yy / w - my * my, 0));
        }

        /** Half-width of the visible extent across the view (the larger horizontal half-span). */
        double halfWidth() {
            return maxX < minX ? 0 : 0.5 * Math.max(maxX - minX, maxZ - minZ);
        }
    }

    /**
     * presentation: the ground card's optical depth saturates at the strike footage's dust at the foot (optical depth 0.35–0.55,
     * lead's launch-report measurement; the matter law gave 2–15 there): ground dust is a light, see-through haze over the
     * site (client-smoke.md, look reference). Thin dust keeps the law (τ ≪ {@link #GROUND_TAU}: shown τ ≈ τ), so the
     * card still fades on the law's time. Not a fix of the matter: the skirt partition is shared with the puffs.
     */
    static final double GROUND_TAU = 0.5;

    static double groundTau(double tau) {
        return GROUND_TAU * (1 - Math.exp(-tau / GROUND_TAU));
    }

    /**
     * Water's shape share, height over width: below {@link #SPRAY_FROM} the mist card alone, above {@link #SPRAY_FULL} the
     * spray column alone (presentation, est.: jets stand several times taller than wide, the mist lies wider than tall).
     */
    static final double SPRAY_FROM = 0.6, SPRAY_FULL = 1.4;
    /** Condensation frames a second of its age (est.: the shell forms and thins within about two seconds). */
    static final double CONDENSATION_FRAMES = 6;
    private static final double[] FRAME = new double[2];

    private static double sq(double v) {
        return v * v;
    }

    /** The visible edge of a part, in σ of its matter (est.: a Gaussian of a few optical depths fades to the 0.02 threshold near 2.2σ). */
    static final double EDGE_SIGMAS = 2.2;

    static final class Sink implements SmokeGrid.Sink {
        private FarView view;
        private SmokePuffs.Out out;
        private SmokeGrid.Source source;
        private double seconds, base, rise, age;
        private int slot;
        private SmokeGrid.Look look = SmokeGrid.Look.SMOKE;
        private final Part column = new Part(), cap = new Part(), ground = new Part(), spray = new Part(), condensation = new Part(), ejecta = new Part();
        private boolean open;

        void begin(FarView view, SmokePuffs.Out out, SmokeGrid.Source source, double seconds, double base, double rise, double age) {
            this.view = view;
            this.out = out;
            this.source = source;
            this.seconds = seconds;
            this.base = base;
            this.rise = rise;
            this.age = age;
            this.slot = 0;
            this.look = SmokeGrid.Look.SMOKE;
            column.reset();
            cap.reset();
            ground.reset();
            spray.reset();
            ejecta.reset();
            condensation.reset();
            open = true;
        }

        @Override
        public void look(SmokeGrid.Look look, double frame) {
            this.look = look;
        }

        @Override
        public void slot(int id) {
            slot = id;
        }

        @Override
        public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                            double water, float dustR, float dustG, float dustB, double kelvin, double rise) {
            // glowing gas is the fire body (FarBlasts draws it); it shows as smoke in the share the body melts
            double smoke = SmokePuffs.smokeShare(source.drawsGlow(), kelvin, view.skyLuminance());
            if (smoke <= 0 || !(sh > 0) || !(sv > 0)) return;
            double s = SmokeGrid.SOOT_K * soot * smoke, d = SmokeGrid.dustK(dustR, dustG, dustB) * dust * smoke, w = SmokeGrid.DROP_K * water * smoke;
            // a water strike's jets, crown and mist, and the condensation cloud, are their own cards (group 4: water)
            if (slot >= FarBlasts.SLOT_WATER || slot >= FarBlasts.SLOT_CONDENSATION) {
                (slot >= FarBlasts.SLOT_WATER ? spray : condensation).add(x, y, z, ax, ay, az, sh, sv, s, d, w, dustR, dustG, dustB);
                slot++;
                return;
            }
            // the ejecta curtain is its own card (group 2): soil thrown up by the crater, not the light dust layer
            if (look == SmokeGrid.Look.EJECTA) {
                ejecta.add(x, y, z, ax, ay, az, sh, sv, s, d, w, dustR, dustG, dustB);
                slot++;
                return;
            }
            boolean low = slot >= CloudModel.SLOT_GROUND || look == SmokeGrid.Look.EJECTA || look == SmokeGrid.Look.CRUSH;
            (low ? ground : column).add(x, y, z, ax, ay, az, sh, sv, s, d, w, dustR, dustG, dustB);
            // the cap alone sets the card's width and place: the stem leans downwind, and its foot widened a whole-cloud card
            if (!low && slot < CloudModel.SLOT_STEM) cap.add(x, y, z, ax, ay, az, sh, sv, s, d, w, dustR, dustG, dustB);
            slot++;
        }

        void finish() {
            if (!open) return;
            open = false;
            long seed = source.seed();
            drawColumn(seed);
            drawGround(seed);
            drawWater(seed);
            drawCondensation(seed);
            drawEjecta(seed);
        }

        private void drawColumn(long seed) {
            Part p = column;
            if (p.w <= 0 || p.top <= base) return;
            Part c = cap.w > 0 ? cap : p;
            double cx = c.x / c.w, cz = c.z / c.w;
            // the card: as wide as the cap's visible edge, from the base to the cap's visible top
            double half = EDGE_SIGMAS * c.sigmaH(), height = c.y / c.w + EDGE_SIGMAS * c.sigmaV() - base;
            if (half <= 0 || height <= 0) return;
            // frame by shape: the simulation frame whose matter box has the cloud's height-to-width ratio (the simulated cloud
            // grows from a wide dome to a tall mushroom; its own time is not the strike's)
            double frame = FxAtlas.plumeFrameByAspect(height / (2 * half));
            int f0 = (int) frame;
            float mix = MODE == Mode.PIXEL ? 0 : (float) (frame - f0);
            // the matter box of the frames as shown (f0 blended into f0 + 1): the box of f0 alone resized the card by up to a tenth
            // on the frame the shown frame stepped
            float[] box = box(f0, mix);
            double quadW = 2 * half / Math.max(box[1] - box[0], 0.05), quadH = height / Math.max(box[3] - box[2], 0.05);
            // the frame's ground (tile bottom below the matter's bottom by 1 − box bottom) at the base
            double bottom = base - (1 - box[3]) * quadH, cy = bottom + quadH / 2;
            // mean optical depth over the opaque area: the matter's extinction over its silhouette (box × solid share ≈ the
            // silhouette's area; the frame's own mean opacity is FxAtlas.plumeSolid)
            double area = Math.max(2 * half * height * 0.7, 1e-3);
            double tau = p.cover / area;
            draw(seed, cx, cy, cz, quadW / 2, quadH / 2, FxAtlas.plume(f0, (seed >>> 7 & 1) == 1), 0, 1, FxQuads.ENV_PLUME, mix, tau, solid(f0, mix), p, 1);
        }

        private void drawGround(long seed) {
            Part p = ground;
            if (p.w <= 0) return;
            double half = EDGE_SIGMAS * p.sigmaH(), height = Math.max(p.y / p.w + EDGE_SIGMAS * p.sigmaV() - base, 0.5);
            if (!(half > 0)) return;
            // side view: optical depth through the layer's height band; from above, through its thickness over the disc
            double tauSide = groundTau(p.cover / Math.max(2 * half * height * 0.7, 1e-3));
            double tauTop = groundTau(p.w / Math.max(Math.PI * half * half * 0.7, 1e-3));
            layer(seed, p, p.x / p.w, p.z / p.w, base, half, height, tauSide, tauTop, (seed >>> 9 & 1) == 1, true, 1);
        }

        /**
         * A low wide layer standing on the ground (the ground dust, a water strike's mist) from {@code bottom}, {@code half} of
         * its visible half-width and {@code height} of its visible top over its bottom: as seen from the side, the dense foot of
         * the simulation's young dome (the lower {@link #LAYER_BAND} of its matter, without the dome's own top silhouette, which
         * squashed to the layer's height read as a flat disc with a crisp straight top edge), its opacity shaped by the layer's
         * Gaussian across and up from the ground ({@code FxQuads.ENV_LAYER}: zero at the card's edge, the visible edge {@link
         * #EDGE_SIGMAS} σ out); from above ({@code lying}, in the share the eye sees it from above), a lying card of the ejecta
         * frames shot from above, its opacity a radial Gaussian ({@code FxQuads.ENV_DISC}).
         */
        private void layer(long seed, Part p, double cx, double cz, double bottom, double half, double height, double tauSide, double tauTop,
                           boolean mirror, boolean lying, double share) {
            // the simulated cloud's young wide dome (plume frames 0–3) by the layer's age
            double frame = Math.min(age / 20 * 3, 3);
            int f0 = (int) frame;
            float mix = MODE == Mode.PIXEL ? 0 : (float) (frame - f0);
            Vec3 cam = view.camera();
            double dy = bottom + height / 2 - cam.y, dx = cx - cam.x, dz = cz - cam.z, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double above = lying ? SmokePuffs.lyingShare(half / EDGE_SIGMAS, height / EDGE_SIGMAS, dy, d) : 0;
            if (above < 1) {
                float[] box = box(f0, mix);
                float v1 = box[3], v0 = box[3] - LAYER_BAND * (box[3] - box[2]);
                // the band is the bake's dense foot: opaque where the envelope peaks (its alpha ~1 there, not the frame's mean solid
                // share: dividing by that drew the foot at full opacity, a beige wall instead of the footage's light dust), and lit
                // as deep in the dome's shadow as the bake's optical depth: the layer's own, thin, darkens it that much less
                draw(seed + 1, cx, bottom + height / 2, cz, half, height / 2, FxAtlas.plume(f0, mirror), v0, v1, FxQuads.ENV_LAYER, mix, tauSide,
                        1, Math.min(1, tauSide / BAKED_TAU), p, (1 - above) * share);
            }
            if (above > 0) {
                // its frame by age, blended along the motion vectors (a step every 4 s would pop the whole layer)
                double top = Math.min(age / 4, FxAtlas.PUFF6_FRAMES - 1.001);
                int t0 = (int) top;
                drawFlat(seed + 2, cx, bottom + height * 0.3, cz, half, FxAtlas.club(SmokeGrid.Look.EJECTA, t0, mirror),
                        MODE == Mode.PIXEL ? 0 : (float) (top - t0), tauTop, p, above * share);
            }
        }

        /**
         * The ejecta curtain ({@code Ejecta}: soil and debris dust the crater throws up, and loose crushed dust): one card of the
         * simulation's early frames standing on the ground, as wide and tall as the curtain's matter, its frame by the matter's
         * height over width (the young dome first), opacity from its clumps' opaque area (a thrown curtain is dense for its
         * first seconds: the law's, not the ground layer's light haze).
         */
        private void drawEjecta(long seed) {
            Part p = ejecta;
            if (p.w <= 0) return;
            double half = EDGE_SIGMAS * p.sigmaH(), height = p.y / p.w + EDGE_SIGMAS * p.sigmaV() - base;
            if (!(half > 0) || !(height > 0.3)) return;
            double frame = Math.min(FxAtlas.plumeFrameByAspect(height / (2 * half)), 6);
            int f0 = (int) frame;
            float mix = MODE == Mode.PIXEL ? 0 : (float) (frame - f0);
            float[] box = box(f0, mix);
            double quadW = 2 * half / Math.max(box[1] - box[0], 0.05), quadH = height / Math.max(box[3] - box[2], 0.05);
            double bottom = base - (1 - box[3]) * quadH;
            double tau = p.cover / Math.max(2 * half * height * 0.7, 1e-3);
            draw(seed + 5, p.x / p.w, bottom + quadH / 2, p.z / p.w, quadW / 2, quadH / 2, FxAtlas.plume(f0, (seed >>> 10 & 1) == 1), 0, 1,
                    FxQuads.ENV_PLUME, mix, tau, solid(f0, mix), p, 1);
        }

        /**
         * A water strike's water ({@code WaterBlast}: jets, crown, then the mist they leave): while the matter stands taller than wide
         * it is the spray column, one upright strip of the column section ({@link FxAtlas#strip}, jets read as its vertical streaks)
         * from the water to the matter's visible top, its sides, top and foot thinning out ({@code FxQuads.ENV_COLUMN}: a jet
         * column ends in spray, not in a cut); as the jets fall back and the matter spreads, the low mist layer ({@link #layer},
         * as the ground dust's side view) takes over by the same shape share ({@link #SPRAY_FROM}…{@link #SPRAY_FULL} of height
         * over width): one continuous crossfade inside the technique, no step. Width, place, height, opacity and colour from the
         * moments (water drops: white, {@link SmokePuffs#thick}); its foot is the water ({@code base}) or the matter's own lower
         * edge above it, never the lowest single clump's (clumps crossing their visibility threshold moved it by metres from
         * one frame to the next, and the whole strip with it).
         */
        private void drawWater(long seed) {
            Part p = spray;
            if (p.w <= 0) return;
            double cx = p.x / p.w, cz = p.z / p.w, sv = p.sigmaV(), my = p.y / p.w;
            double half = EDGE_SIGMAS * Math.max(p.sigmaH(), 0.3), top = my + EDGE_SIGMAS * sv;
            double bottom = Math.max(base, my - EDGE_SIGMAS * sv);
            double height = top - bottom;
            if (!(height > 0.3) || !(half > 0)) return;
            double t = Math.clamp((height / (2 * half) - SPRAY_FROM) / (SPRAY_FULL - SPRAY_FROM), 0, 1), column = t * t * (3 - 2 * t);
            double tau = p.cover / Math.max(2 * half * height * 0.7, 1e-3);
            if (column > 0) {
                FlipbookTubes.frame(seed, FRAME);
                int f0 = (int) FRAME[0];
                float mix = MODE == Mode.PIXEL ? 0 : (float) FRAME[1];
                double wf = FlipbookTubes.stripWidth(f0, mix), q = half / (2 * wf);
                Vec3 cam = view.camera();
                double px = cx - cam.x, pz = cz - cam.z, d = Math.sqrt(px * px + sq(my - cam.y) + pz * pz);
                double air = view.air(d, my - cam.y);
                float a = (float) Math.min(1, (1 - Math.exp(-tau)) / FlipbookTubes.stripSolid(f0, mix) * air * column);
                if (a > 0.003f) {
                    float[] c = colour(p);
                    float shade = (float) (SmokePuffs.shade(p.ks, p.kd, p.kw, c[3]) / SmokePuffs.BAKED_K);
                    FlipbookTubes.strip(out, source.seed(), px, bottom - cam.y, pz, q, px, top - cam.y, pz, q, 0, 1, FxAtlas.strip(f0, (seed >>> 5 & 1) == 1),
                            mix, shade, c[0], c[1], c[2], a, a, FxQuads.ENV_COLUMN, (float) (2 * wf));
                    quads++;
                }
            }
            // the mist: a low layer over the water, as the ground dust: its side card by its optical depth seen from the side, its
            // lying card, in the share the eye sees it from above, by its thickness over the disc (the side card alone, seen
            // from above, showed the side's path length and the bake's shadowed foot: a dark disc on the water around the foot)
            double tauTop = p.w / Math.max(Math.PI * half * half * 0.7, 1e-3);
            if (column < 1) layer(seed + 2, p, cx, cz, bottom, half, Math.max(height, 0.5), tau, tauTop, (seed >>> 6 & 1) == 1, true, 1 - column);
        }

        /**
         * The condensation cloud (droplets the blast's rarefaction condenses in humid air, {@code CloudModel.condensation}): one
         * card of the mid-air cloud frames ({@link FxAtlas#air}) over its moments, its frame by its age (it lives under a second
         * or two: frames blend along their motion vectors).
         */
        private void drawCondensation(long seed) {
            Part p = condensation;
            if (p.w <= 0) return;
            double half = EDGE_SIGMAS * p.sigmaH(), halfV = EDGE_SIGMAS * p.sigmaV();
            if (!(half > 0) || !(halfV > 0)) return;
            double frame = Math.min(age * CONDENSATION_FRAMES, FxAtlas.PUFF6_FRAMES - 1.001);
            int f0 = (int) frame;
            float mix = MODE == Mode.PIXEL ? 0 : (float) (frame - f0);
            double tau = p.cover / Math.max(Math.PI * half * halfV * 0.7, 1e-3);
            // the frames' matter fills about 0.7 of the tile (est.): the card is that much larger than the matter's edge
            draw(seed + 4, p.x / p.w, p.y / p.w, p.z / p.w, half / 0.7, halfV / 0.7, FxAtlas.air(f0, (seed >>> 8 & 1) == 1), 0, 1, FxQuads.ENV_NONE, mix,
                    tau, 0.7, p, 1);
        }

        private final float[] tint = new float[4];

        /** Thick-layer colour of a part in the sky's light (r, g, b) and the dust's green albedo. */
        private float[] colour(Part p) {
            float lit = (float) (0.94 * view.skyLight());
            float dw = (float) (p.kd > 0 ? p.dg / p.kd : 0.5);
            tint[0] = SmokePuffs.thick(p.ks, p.kd, p.kw, (float) (p.kd > 0 ? p.dr / p.kd : 0.5)) * lit;
            tint[1] = SmokePuffs.thick(p.ks, p.kd, p.kw, dw) * lit;
            tint[2] = SmokePuffs.thick(p.ks, p.kd, p.kw, (float) (p.kd > 0 ? p.db / p.kd : 0.5)) * lit;
            tint[3] = dw;
            return tint;
        }

        /** A card facing the eye: rows v0…v1 of its frame, envelope {@code kind}, opacity by {@code share}. */
        private void draw(long seed, double x, double y, double z, double halfA, double halfB, FxAtlas.Sprite sprite, float v0, float v1, int kind,
                          float mix, double tau, double solid, Part p, double share) {
            draw(seed, x, y, z, halfA, halfB, sprite, v0, v1, kind, mix, tau, solid, 1, p, share);
        }

        /**
         * {@link #draw} of a card whose matter is {@code thin} of the bake's optical depth ({@link #BAKED_TAU}): its maps'
         * self-shadow, the light's attenuation through the baked matter, scales by it in the shade exponent (never under one
         * step of it: shade 0 is the lying card's lit top, {@code fx.fsh}).
         */
        private void draw(long seed, double x, double y, double z, double halfA, double halfB, FxAtlas.Sprite sprite, float v0, float v1, int kind,
                          float mix, double tau, double solid, double thin, Part p, double share) {
            Vec3 cam = view.camera();
            double px = x - cam.x, py = y - cam.y, pz = z - cam.z, d = Math.sqrt(px * px + py * py + pz * pz);
            double air = view.air(d, py);
            if (air < Sight.THRESHOLD) return;
            double vis = source.visible(y, Math.max(halfA, halfB));
            if (vis <= 0) return;
            float a = (float) Math.min(1, (1 - Math.exp(-tau)) / Math.max(solid, 0.3) * air * vis * share);
            if (a < 0.003f) return;
            float lit = (float) (0.94 * view.skyLight());
            float dw = (float) (p.kd > 0 ? p.dg / p.kd : 0.5);
            float cr = SmokePuffs.thick(p.ks, p.kd, p.kw, (float) (p.kd > 0 ? p.dr / p.kd : 0.5)) * lit,
                    cg = SmokePuffs.thick(p.ks, p.kd, p.kw, dw) * lit,
                    cb = SmokePuffs.thick(p.ks, p.kd, p.kw, (float) (p.kd > 0 ? p.db / p.kd : 0.5)) * lit;
            float shade = (float) Math.max(SmokePuffs.shade(p.ks, p.kd, p.kw, dw) / SmokePuffs.BAKED_K * thin, FxQuads.SHADE_MAX / FxQuads.SHADE_STEPS);
            float sun = (float) SmokePuffs.sootSun(1, p.ks / Math.max(p.ks + p.kd + p.kw, 1e-12), view.sun());
            // presentation: a whole-cloud frame blurred as far as a puff's (SIX_BLUR) is mush; a third of it softens an old cloud
            float blur = MODE == Mode.PIXEL ? 0 : (float) (0.3 * source.settled(seconds));
            // terrain softness 2 m (est.): the card stands on the ground; its stem foot must not fade over half the card
            FlipbookTubes.card(out, source.seed(), px, py, pz, halfA, halfB, 2, sprite, v0, v1, kind, mix, shade, cr, cg, cb, a, sun, blur);
            quads++;
        }

        private void drawFlat(long seed, double x, double y, double z, double half, FxAtlas.Sprite sprite, float mix, double tau, Part p, double share) {
            Vec3 cam = view.camera();
            double px = x - cam.x, py = y - cam.y, pz = z - cam.z, d = Math.sqrt(px * px + py * py + pz * pz);
            double air = view.air(d, py);
            if (air < Sight.THRESHOLD) return;
            float a = (float) Math.min(1, (1 - Math.exp(-tau)) / 0.8 * air * share);
            if (a < 0.003f) return;
            float lit = (float) (0.94 * view.skyLight());
            float dw = (float) (p.kd > 0 ? p.dg / p.kd : 0.5);
            float cr = SmokePuffs.thick(p.ks, p.kd, p.kw, (float) (p.kd > 0 ? p.dr / p.kd : 0.5)) * lit,
                    cg = SmokePuffs.thick(p.ks, p.kd, p.kw, dw) * lit,
                    cb = SmokePuffs.thick(p.ks, p.kd, p.kw, (float) (p.kd > 0 ? p.db / p.kd : 0.5)) * lit;
            FlipbookTubes.flat(out, source.seed(), px, py, pz, half, half, Math.max(half * 0.1, 0.5), (seed & 1023) / 1023.0 * Math.PI, sprite,
                    FxQuads.ENV_DISC, mix, 0, cr, cg, cb, a, 1, 0);
            quads++;
        }
    }

    private static final float[] BOX = new float[4];

    /** Matter box of plume frame f0 blended by {@code mix} into the next ({@link FxAtlas#plumeBox}). */
    static float[] box(int f0, float mix) {
        float[] a = FxAtlas.plumeBox(f0), b = FxAtlas.plumeBox(f0 + 1);
        for (int i = 0; i < 4; i++) BOX[i] = a[i] + (b[i] - a[i]) * mix;
        return BOX;
    }

    /** Opaque share of plume frame f0 blended by {@code mix} into the next ({@link FxAtlas#plumeSolid}). */
    static double solid(int f0, float mix) {
        return FxAtlas.plumeSolid(f0) + (FxAtlas.plumeSolid(f0 + 1) - FxAtlas.plumeSolid(f0)) * mix;
    }

    /**
     * The share of the young dome's matter height a layer's side card shows, from the matter's foot up (est.: its lower part is
     * its dense, churning foot, wider than the dome's top; above it the dome's own silhouette would cut the layer straight).
     */
    static final float LAYER_BAND = 0.4f;

    /** Optical depth over the silhouette the plume frames are baked at ({@code tools/bake_fx/sixway_np.py} {@code --tau}, default 12). */
    static final double BAKED_TAU = 12;
}
