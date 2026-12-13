package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.incoming.nuclear.model.MushroomModel;

/**
 * Analytic volume of a young blast cloud ({@code hero.glsl}, drawn in the pall ray, slots by {@code FarBlasts.heroes}):
 * the very Gaussians the cloud model emits for the puffs at age t ({@link CloudModel#blobs}), laid out as three density
 * functions instead of puffs. Cap: an ellipsoid with the second moments of the cap layers (centre, σh, σv and their wind
 * shear) that rolls up into a torus with a dome as the thermal ages; stem: a tube tapered as the model's stem pieces (foot σ
 * to top σ), with their dust and soot; skirt: the crushed target dust lying on the ground. Each part's profile is (1 − d²)₊ in
 * its own normalised coordinates; its peak extinction is the part's matter (soot {@link CloudModel#SOOT_K}, dust
 * {@link SmokeGrid#dustK}) divided by the profile's volume, so a ray through the volume meets the same matter as through the
 * model's Gaussians. Sizes match the Gaussians' second moments (plateau cap: variance 0.1903·R² per axis, tube: rs²/6), so
 * the shape is the model's, with no size of its own. The wave-lifted ground dust stays puffs. Billows (erosion noise in the
 * cap's normalised frame) are presentation; matter and where it is are the model's.
 * <p>
 * Layout: {@link #TEXELS} RGBA texels per cloud, positions relative to the blast base point in world axes:
 * <pre>
 * 0  cap centre xyz, R (horizontal, m)
 * 1  Rv (vertical, m), torus share 0..1, cap peak extinction (1/m), soot share of the cap's extinction
 * 2  shear at the cap top x, z (m), roll angle (rad), erosion 0..1
 * 3  stem foot xyz, foot radius (m)
 * 4  stem top xyz, stem extinction per metre of axis (1/m · m²)
 * 5  skirt centre xyz (on the ground), skirt radius (m)
 * 6  skirt height (m), skirt peak extinction (1/m), cap gas kelvin, seed fraction
 * 7  cap dust albedo ω' rgb, opacity weight (slot fade × smoke share of the glowing ball, set by FarBlasts.heroes)
 * 8  stem dust albedo ω' rgb, stem matter rise since its birth (m, noise rides with it)
 * 9  skirt dust albedo ω' rgb, age (s)
 * 10 bounds min xyz, 0
 * 11 bounds max xyz, 0
 * 12 stem top radius (m), soot share of the stem's extinction, 0, 0
 * 13 ground dust centre xyz (on the ground), ground dust radius (m)
 * 14 ground dust height (m), ground dust peak extinction (1/m), slot opacity weight (set by FarBlasts.heroes), 0
 * 15 column (cap and stem) centre x, top of the low parts (skirt, ground dust) y, column centre z, column half width (m; 0:
 *    no column); the screen tiles ({@code HeroTiles}) bin the column and the low parts as two boxes
 * </pre>
 * The wave-lifted ground dust ({@link CloudModel.Blobs#ground}) is a fourth part, the skirt's flat superellipsoid with that
 * dust's own moments (written only by {@link #write} with {@code ground} true, the whole-life volume). Both low parts lie on the
 * ground under each point ({@link LowGround}, {@link #ground}): their base y (texels 5, 13) is the burst's ground where the
 * world gives none.
 */
public final class HeroShape {
    public static final int TEXELS = 16;
    /** Torus ring radius at full roll-up, in cap radii (the hole closes at the axis: ring + tube = 1). */
    static final double RING = 0.5;
    /** Dome over the ring at full roll-up: centre height and radii, in cap radii (the cap stays a cap from the side). */
    static final double DOME_Y = 0.35, DOME_R = 0.8, DOME_H = 0.65;
    /** Plateau cap profile ({@link #capProfile}): R = 2.29·σ has the Gaussian's second moment per axis (⟨x²⟩ = 0.1903 R²). */
    static final double BALL_SIGMAS = 2.29;
    /** Tube profile (1 − r²/rs²): rs = √6·σ per axis. */
    static final double TUBE_SIGMAS = Math.sqrt(6);
    /** Torus share once rolled up ({@link #torus}): a thermal vortex ring is a cap-shaped ring (Scorer 1957; Turner 1957) (est.). */
    static final double TORUS_MAX = 0.8;
    /**
     * presentation: roll rate share of the vortex section's turn ({@link #turn}, MTT ln(R/R0)/(α·b), the cap's own roll-up
     * law); this share reads as the slow overturning seen in strike footage (est.).
     */
    static final double ROLL_SHARE = 0.3;
    /** presentation: billow amplitude in cap radii at erosion 0.55 ({@code hero.glsl} HERO_LOBES). */
    static final double LOBES = 0.32;
    /**
     * Share of the crushed skirt's dust extinction every path draws (the volume here, the matter rows and puffs through
     * {@code FarBlasts.Event.emit}; the model keeps the whole mass for its laws) (est., not physical: a calibration to footage pending the
     * skirt's own size bins). The skirt's mass is crushed target fines lofted by the wall jet; the model gives all of it the fine
     * dust's mass extinction ({@code DustModel.K_MIX}), so a Shahed-136 skirt on turf seen side-on at its foot has τ 15 at 2 s,
     * 8.6 at 5 s, 2.2 at 10 s, where the Mk-82 skirt in footage has τ ≈ 0.35–0.55 at +2…+16 s with the same height and width
     * (launch-report §3: excess is matter per metre). Most of that mass is sand-size grains whose extinction per kilogram is
     * ∝ 1/d, tens of times below the fines'; this share stands for the fines until COMBIC's size classes are sourced.
     */
    public static final double SKIRT_FINE = 0.05;
    /**
     * Share of the fines' dust extinction that dust raised without heat (a collapse, a bomb's entry; {@code CloudModel.dust})
     * draws on every path (est., not physical: a calibration to footage pending size bins). Street-level footage of building
     * collapses and of bombs in town shows a dense brown-grey mass at street level for tens of seconds, the street inside it
     * seen 10-20 m deep (est., read by eye): by Koschmieder (V = 3.9/σ) 0.2-0.4 /m. At this share a cruise missile's
     * 64-block town collapse (7.7 m³ of material) peaks at 0.78 /m 52 s on and 0.18 /m at 72 s; at the skirt's share it was a
     * faint wisp. A bunker-buster's 685-block collapse (82 m³) holds a player 45 m downwind in dust seen 12 m deep at 85 s,
     * 30 m at 104 s and 57 m at 120 s: ten times the material, more dust. At the fines' whole extinction that player stood in a
     * brown wall (2 /m).
     */
    public static final double HEATLESS_FINE = 0.15;

    private static final int NODES = 11;
    /** Cap profile volume (in R²·Rv) by torus share, numerically from the same d as the shader. */
    private static final double[] CAP_VOLUME = new double[NODES];
    /** Skirt profile: volume (in Rs²·Hs) and mean ρ² (in Rs²) and mean height (in Hs) of the half superellipsoid. */
    static final double SKIRT_VOLUME, SKIRT_RHO2, SKIRT_MEAN_Y, SKIRT_Y2;

    static {
        int n = 96;
        for (int k = 0; k < NODES; k++) {
            double torus = (double) k / (NODES - 1), sum = 0, h = 2.4 / n;
            for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) for (int l = 0; l < n; l++) {
                double x = -1.2 + (i + 0.5) * h, y = -1.2 + (j + 0.5) * h, z = -1.2 + (l + 0.5) * h;
                double d = capDistance(Math.hypot(x, z), y, torus);
                if (d < 1) sum += capProfile(d) * h * h * h;
            }
            CAP_VOLUME[k] = sum;
        }
        double v = 0, r2 = 0, my = 0, y2 = 0, h = 1.2 / n;
        for (int i = 0; i < 2 * n; i++) for (int j = 0; j < n; j++) for (int l = 0; l < 2 * n; l++) {
            double x = -1.2 + (i + 0.5) * h, y = (j + 0.5) * h, z = -1.2 + (l + 0.5) * h;
            double d = skirtDistance(Math.hypot(x, z), y);
            if (d >= 1) continue;
            double w = (1 - d * d) * h * h * h;
            v += w;
            r2 += w * (x * x + z * z);
            my += w * y;
            y2 += w * y * y;
        }
        SKIRT_VOLUME = v;
        SKIRT_RHO2 = r2 / v;
        SKIRT_MEAN_Y = my / v;
        SKIRT_Y2 = y2 / v;
    }

    private HeroShape() {}

    /**
     * presentation: the cap's edge band in cap radii ({@code hero.glsl} HERO_EDGE). The model's Gaussian is the ensemble
     * mean of a thermal; one thermal at one instant has a sharp turbulent/non-turbulent interface with nearly even matter
     * inside (Westerweel et al. 2005), so the cap is a plateau with a smooth step at its edge, holding the same matter.
     */
    static final double EDGE = 0.05;

    /** Cap profile at normalised distance d: 1 inside, a smoothstep over the edge band to 0 at 1 ({@code heroCapProfile}). */
    static double capProfile(double d) {
        double u = Math.max(0, Math.min(1, (d - (1 - EDGE)) / EDGE));
        return 1 - u * u * (3 - 2 * u);
    }

    /** Polynomial smooth minimum (Quilez), k the blend width. */
    static double smin(double a, double b, double k) {
        double h = Math.max(k - Math.abs(a - b), 0) / k;
        return Math.min(a, b) - h * h * k * 0.25;
    }

    /** The cap's torus share at cloud age {@code t} ({@link #torus}), for the smoke matter probe's cap kernel. */
    public static double capTorus(CloudModel m, double t) {
        return torus(m, t);
    }

    /** Cap distance in normalised units (1 at the edge): ρ, y in cap radii (R, Rv). Same as {@code heroCapD}. */
    static double capDistance(double rho, double y, double torus) {
        double a = RING * torus, b = 1 - a;
        double ring = Math.hypot(rho - a, y) / b;
        double dome = Math.hypot(rho / DOME_R, (y - DOME_Y * torus) / DOME_H);
        return smin(ring, dome, 0.15 * torus + 1e-3);
    }

    /**
     * Skirt distance: superellipse (ρ⁴ + s⁴)^¼ in skirt units (Rs, Hs), s the height over the ground the layer stands on, nothing
     * below level ground. Same as {@code heroFlatD} (which also fills the hollows under the stand, {@link LowGround}). The moments
     * above ({@link #SKIRT_VOLUME}, {@link #SKIRT_RHO2}, {@link #SKIRT_Y2}) are this shape's over level ground.
     */
    static double skirtDistance(double rho, double y) {
        return y < 0 ? 1 - y : Math.pow(Math.pow(rho, 4) + Math.pow(y, 4), 0.25);
    }

    /**
     * Noise-free extinction of the low parts written at {@code at} (skirt texels 5, 6; ground dust 13, 14) at x, y, z in the same
     * frame, over the ground there ({@code hero.glsl} heroSmooth's low share; {@link LowGround#at} the stand its profile stands on,
     * {@link LowGround#floorAt} the floor it fills down to at its foot's density).
     */
    public static double lowSmooth(float[] out, int at, double x, double y, double z, double stand, double floor) {
        if (y < floor) return 0;
        double s = 0;
        for (int k = 0; k < 2; k++) {
            int c = at + (k == 0 ? 20 : 52);
            double peak = out[c + 5];
            if (!(peak > 0)) continue;
            double d = skirtDistance(Math.hypot(x - out[c], z - out[c + 2]) / Math.max(out[c + 3], 1e-3), Math.max(y - stand, 0) / Math.max(out[c + 4], 1e-3));
            s += peak * Math.max(1 - d * d, 0);
        }
        return s;
    }

    static double capVolume(double torus) {
        double f = Math.max(0, Math.min(1, torus)) * (NODES - 1);
        int i = (int) Math.min(NODES - 2, Math.floor(f));
        return CAP_VOLUME[i] + (CAP_VOLUME[i + 1] - CAP_VOLUME[i]) * (f - i);
    }

    /**
     * The vortex section's turn at which the cap has rolled up ({@link #TORUS_MAX}), rad: a quarter turn, its outer edge curled
     * under (est.).
     */
    static final double ROLLED = Math.PI / 2;

    /**
     * The thermal vortex section's turn at age t, rad: ∫U/(b·R)dt = ln(R/R0)/(α·b) of the model's own radius (R0 at birth, b the
     * ring's share of the radius). One law for the cap's roll-up ({@link #torus}) and its billows' roll ({@link #ROLL_SHARE}).
     */
    static double turn(CloudModel m, double t) {
        double r0 = Math.max(m.radius(0), 1e-3), r = Math.max(m.radius(t), r0);
        return Math.log(r / r0) / (CloudModel.ALPHA * (1 - RING * TORUS_MAX));
    }

    /**
     * Torus share at age t: the thermal's own vortex rolls its cap up as its section turns. A thermal is a vortex ring from its
     * start, the same shape at every height (Scorer 1957; Turner 1957), and the burning fuel ball is one as it lifts (CCPS's
     * rising, mushrooming fireball); its section turns by ∫U/(b·R)dt, and with dR/dz = α that is ln(R/R0)/(α·b) of the model's
     * own radius (R0 at birth, b the ring's share of the radius), so the cap has rolled up ({@link #ROLLED}) once its radius has
     * grown by e^(α·b·ROLLED) (1.3): while its fireball burns and glows (Grad 0.85 s, cruise missile 2.45 s).
     */
    static double torus(CloudModel m, double t) {
        double u = Math.min(1, turn(m, t) / ROLLED);
        return TORUS_MAX * u * u * (3 - 2 * u);
    }

    /**
     * Volume shape of model {@code m} at age t into {@code out} at {@code at} ({@link #TEXELS}×4 floats), moment-matched to the
     * very Gaussians {@link CloudModel#blobs} emits: cap layers ({@code blob}), the tapered stem pieces with their soot
     * ({@code stem}), the crushed skirt ({@code crushed}) at {@code skirtFine} of its extinction ({@link #SKIRT_FINE}: its whole
     * mass has the fines' extinction, most of it sand-size grains) and, with {@code ground}, the wave-lifted ground dust as the
     * fourth part (albedo of the stem: the same surface dust) at its law's extinction (its size bins are the law's,
     * {@code DustModel}). Albedos ω': cap dust (target matter and lifted dust mixed by the model's share), the stem's and the
     * skirt's. False: nothing to draw.
     */
    public static boolean write(CloudModel m, double t, float[] capW, float[] stemW, float[] skirtW, long seed, boolean ground, double skirtFine,
                                float[] out, int at) {
        if (t < 0 || t >= m.life()) return false;
        java.util.Arrays.fill(out, at, at + TEXELS * 4, 0f);
        Parts p = PARTS.get();
        double kMatter = SmokeGrid.dustK(skirtW[0], skirtW[1], skirtW[2]);
        p.clear(SmokeGrid.dustK(capW[0], capW[1], capW[2]), SmokeGrid.dustK(stemW[0], stemW[1], stemW[2]), skirtFine * kMatter);
        p.kHeatless = HEATLESS_FINE * kMatter;
        p.groundOn = ground;
        p.cold = !(m.buoyancy > 0);
        // the wave-lifted ground dust at its law's extinction: GroundDust lofts and settles it by size bins (DustModel), so the
        // skirt's sand-size share does not apply; at that share the layer drew 5 % of its law (a Shahed-136 over a meadow: foot
        // τ 0.07 at 2 s, 0.02 at 8 s against the law's 1.5 and 0.38) and differed from the same matter as puffs
        p.kGround = p.kStem;
        double w = Math.hypot(m.air.windX(), m.air.windZ()), ux = w > 0 ? m.air.windX() / w : 0, uz = w > 0 ? m.air.windZ() / w : 0;
        p.ux = ux;
        p.uz = uz;
        m.blobs(t, p);
        double torus = torus(m, t);
        double sigma = 0;
        if (p.capW > 0) {
            double cx = p.cap[0] / p.capW, cy = p.cap[1] / p.capW, cz = p.cap[2] / p.capW;
            double vx = p.cap[3] / p.capW - cx * cx, vy = p.cap[4] / p.capW - cy * cy, vz = p.cap[5] / p.capW - cz * cz;
            // per axis: the Gaussians' own σ² plus the spread of their centres (a layer stack's second moment)
            double sgh = Math.sqrt(Math.max(0.5 * (vx + vz) + p.cap[6] / p.capW, 1e-6)), sgv = Math.sqrt(Math.max(vy + p.cap[7] / p.capW, 1e-6));
            // shear: downwind offset of the layers per metre of height (their regression), at the cap top Rv above the centre
            double cov = p.cap[8] / p.capW - cy * (cx * ux + cz * uz), slope = vy > 1e-6 ? cov / vy : 0;
            double r = BALL_SIGMAS * sgh, rv = BALL_SIGMAS * sgv, topShift = slope * rv;
            double ext = p.capSoot + p.capDust;
            sigma = ext / (capVolume(torus) * r * r * rv);
            double roll = ROLL_SHARE * turn(m, t);
            // erosion: presentation, billows bite as deep through the cap's whole life as while it churns (judge round 1: a cap
            // whose billows faded with the handoff read as smooth fog at 20–60 s, footage keeps its cauliflower edge)
            double erosion = 0.55 + 0.25 * torus;
            put(out, at, 0, cx, cy, cz, r);
            put(out, at, 1, rv, torus, sigma, ext > 0 ? p.capSoot / ext : 0);
            put(out, at, 2, ux * topShift, uz * topShift, roll, Math.min(erosion, 0.85));
        } else {
            put(out, at, 0, 0, 0, 0, 1);
            put(out, at, 1, 1, 0, 0, 0);
        }
        double stemLambda = 0, stemTop = 0, stemSoot = 0;
        if (p.stemLen > 0 && p.stemExt > 0) {
            // tapered tube: profile radius rs = √6·σ at each end (second moment per axis), extinction per metre of axis held
            double ra = TUBE_SIGMAS * p.stemA[3], rb = TUBE_SIGMAS * p.stemB[3];
            stemLambda = p.stemExt / p.stemLen;
            put(out, at, 3, p.stemA[0], p.stemA[1], p.stemA[2], ra);
            put(out, at, 4, p.stemB[0], p.stemB[1], p.stemB[2], stemLambda);
            stemTop = rb;
            stemSoot = p.stemSoot / p.stemExt;
        }
        double skirt = 0;
        if (p.skirtW > 0) {
            double sx = p.skirt[0] / p.skirtW, sz = p.skirt[2] / p.skirtW;
            double rho2 = p.skirt[3] / p.skirtW - sx * sx - sz * sz + p.skirt[4] / p.skirtW;
            double sy = p.skirtLow.base(m.hob), h2 = p.skirtLow.h2();
            double rs = Math.sqrt(Math.max(rho2, 0.25) / SKIRT_RHO2), hs = Math.max(0.5, Math.sqrt(h2 / SKIRT_Y2));
            skirt = p.skirtDust / (SKIRT_VOLUME * rs * rs * hs);
            put(out, at, 5, sx, sy, sz, rs);
            put(out, at, 6, hs, skirt, p.kelvin(), (seed >>> 40) / (double) (1L << 24));
        } else {
            put(out, at, 6, 1, 0, p.kelvin(), (seed >>> 40) / (double) (1L << 24));
        }
        double wave = 0;
        if (p.groundW > 0) {
            double gx = p.ground[0] / p.groundW, gz = p.ground[2] / p.groundW;
            double rho2 = p.ground[3] / p.groundW - gx * gx - gz * gz + p.ground[4] / p.groundW;
            double gy = p.groundLow.base(m.hob), h2 = p.groundLow.h2();
            double rg = Math.sqrt(Math.max(rho2, 0.25) / SKIRT_RHO2), hg = Math.max(0.5, Math.sqrt(h2 / SKIRT_Y2));
            wave = p.groundW / (SKIRT_VOLUME * rg * rg * hg);
            put(out, at, 13, gx, gy, gz, rg);
            put(out, at, 14, hg, wave, 1, 0);
        } else {
            put(out, at, 14, 1, 0, 1, 0);
        }
        put(out, at, 12, stemTop, stemSoot, 0, 0);
        if (!(sigma > 0 || stemLambda > 0 || skirt > 0 || wave > 0)) return false;
        double cy = p.capW > 0 ? p.cap[1] / p.capW : 0;
        put(out, at, 7, capW[0], capW[1], capW[2], 1);
        put(out, at, 8, stemW[0], stemW[1], stemW[2], MushroomModel.STEM_INFLOW * Math.max(0, cy - m.height(0)));
        put(out, at, 9, skirtW[0], skirtW[1], skirtW[2], t);
        bounds(out, at);
        return true;
    }

    /**
     * The bounds of the parts written at {@code at} (texels 10, 11: box corners; 15: the cap and stem column's centre, its half
     * width, and the low parts' top), from the parts' own floats: what the ray marches and the tiles list is what is drawn.
     * {@code ShapeTrack} calls it on every shape it moves between or past its targets: corners carried along with the parts
     * floated free of them (a stem fading out slid with its zero target toward the blast point, out of its box; a starved
     * track moving on carried a low part hundreds of metres past its face) and the ray cut the part on the box's flat faces: a
     * raid's old clouds drew as flat sheets with straight edges. A part with no extinction has no bounds.
     */
    public static void bounds(float[] out, int at) {
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE,
                maxZ = -Double.MAX_VALUE;
        int o = at;
        if (out[o + 6] > 0) {
            // the cap: billows push the edge out by up to LOBES × erosion / 0.55 cap radii (hero.glsl HERO_LOBES); the shear moves
            // its layers downwind by up to 1.5 × the top's shift (hero.glsl heroCapU)
            double pad = 1 + LOBES * out[o + 11] / 0.55 + 0.05, r = pad * out[o + 3], rv = pad * out[o + 4];
            double sx = 1.5 * Math.abs(out[o + 8]), sz = 1.5 * Math.abs(out[o + 9]);
            minX = out[o] - r - sx; maxX = out[o] + r + sx; minY = out[o + 1] - rv; maxY = out[o + 1] + rv; minZ = out[o + 2] - r - sz; maxZ = out[o + 2] + r + sz;
        }
        if (out[o + 19] > 0) {
            // the stem: its axis from foot to top, the larger end radius around it
            double rm = Math.max(out[o + 15], out[o + 48]);
            minX = Math.min(minX, Math.min(out[o + 12], out[o + 16]) - rm);
            maxX = Math.max(maxX, Math.max(out[o + 12], out[o + 16]) + rm);
            minY = Math.min(minY, Math.min(out[o + 13], out[o + 17]) - rm);
            maxY = Math.max(maxY, Math.max(out[o + 13], out[o + 17]) + rm);
            minZ = Math.min(minZ, Math.min(out[o + 14], out[o + 18]) - rm);
            maxZ = Math.max(maxZ, Math.max(out[o + 14], out[o + 18]) + rm);
        }
        double colX0 = minX, colX1 = maxX, colZ0 = minZ, colZ1 = maxZ, lowBase = -Double.MAX_VALUE, lowH = 0;
        // the low parts (skirt: texels 5, 6; ground dust: 13, 14): base centre and radius, height, over the burst's ground until
        // the ground under them is known ({@link #ground}); their top (15.y) is the highest base plus the larger height, as
        // ground() lays it (its highest stand plus the larger height): each part's own top is that less the other's excess
        // height (hero.glsl heroFlatChord)
        for (int k = 0; k < 2; k++) {
            int c = o + (k == 0 ? 20 : 52);
            if (!(out[c + 5] > 0)) continue;
            double r = out[c + 3], h = out[c + 4];
            minX = Math.min(minX, out[c] - r);
            maxX = Math.max(maxX, out[c] + r);
            minY = Math.min(minY, out[c + 1]);
            maxY = Math.max(maxY, out[c + 1] + h);
            lowBase = Math.max(lowBase, out[c + 1]);
            lowH = Math.max(lowH, h);
            minZ = Math.min(minZ, out[c + 2] - r);
            maxZ = Math.max(maxZ, out[c + 2] + r);
        }
        double lowTop = lowBase > -Double.MAX_VALUE ? lowBase + lowH : -Double.MAX_VALUE;
        if (!(maxX >= minX)) {
            minX = minY = minZ = maxX = maxY = maxZ = 0;
            lowTop = -Double.MAX_VALUE;
        }
        out[o + 40] = (float) minX; out[o + 41] = (float) minY; out[o + 42] = (float) minZ;
        out[o + 44] = (float) maxX; out[o + 45] = (float) maxY; out[o + 46] = (float) maxZ;
        boolean column = colX1 >= colX0 && colZ1 >= colZ0;
        put(out, at, 15, column ? 0.5 * (colX0 + colX1) : 0, lowTop > -Double.MAX_VALUE ? lowTop : minY, column ? 0.5 * (colZ0 + colZ1) : 0,
                column ? 0.5 * Math.max(colX1 - colX0, colZ1 - colZ0) : 0);
    }


    /**
     * The low parts written at {@code at} (eye-relative, as the frame's table holds them) lie on {@code ground}: its block goes to
     * {@code blocks} at {@code bat} ({@link LowGround#TEXELS}, relative to the eye at ex, ey, ez) and their bounds reach from its
     * lowest floor to their height over its highest stand (texels 10.y, 11.y, 15.y: the ray marches and the tiles list what is
     * drawn).
     */
    public static void ground(float[] out, int at, float[] blocks, int bat, LowGround ground, double ex, double ey, double ez) {
        ground.write(blocks, bat, ex, ey, ez);
        double h = 0;
        boolean low = false;
        for (int k = 0; k < 2; k++) {
            int c = at + (k == 0 ? 20 : 52);
            if (!(out[c + 5] > 0)) continue;
            low = true;
            h = Math.max(h, out[c + 4]);
        }
        if (!low) return;
        double bottom = ground.min() - ey, top = ground.max() - ey + h;
        out[at + 41] = (float) Math.min(out[at + 41], bottom);
        out[at + 45] = (float) Math.max(out[at + 45], top);
        out[at + 61] = (float) top;
    }

    /**
     * Where a clump of dust raised without heat (its model's buoyancy 0; absolute x, y, z, σh, σv) is drawn as a matter row: on the
     * ground under it, as the volume lays it ({@link Parts#blob}: the ground dust part, its profile over the ground under each
     * point, its centre 0.8·σv over the surface its clumps rest on, {@link GroundDust#emit}). The surface is the one its footprint
     * rests on ({@link LowGround#rest}); where none is known the clump's own, the burst's ground {@code burst} at most
     * ({@link Low#base}). At the height it started, a collapse's dust drifted over lower ground hung there as round blobs while
     * its volume lay on the ground: one dust, two shapes at the handover.
     */
    public static double[] cold(LowGround.Surface surface, double x, double y, double z, double sh, double sv, double burst) {
        double ground = LowGround.rest(surface, x, z, sh);
        if (Double.isNaN(ground)) ground = Math.min(y - 0.8 * sv, burst);
        return new double[] {x, ground + 0.8 * sv, z};
    }

    /** Share of a low part's dust whose surface sets the part's base ({@link Low#base}): a ditch's few percent stay out of it. */
    static final double LOW_SHARE = 0.1;

    /**
     * Heights of a low dust part's clumps (skirt or wave layer, {@link GroundDust#emit}: centre 0.8·σv over the surface it
     * rests on, or falling from an edge toward a lower one), relative to the blast base point. The part lies on the ground under
     * each point ({@link LowGround}); its height is its clumps' own over the surfaces they rest on, as its second moment. The base
     * (the lowest surface under at least {@link #LOW_SHARE} of the dust, by extinction; the burst's ground at most) is the ground
     * where the world gives none.
     */
    static final class Low {
        private double[] y = new double[64], sv = new double[64], e = new double[64], surface = new double[64];
        private int[] order = new int[64];
        private int n;
        private double w;

        void clear() {
            n = 0;
            w = 0;
        }

        void add(double e, double y, double sv) {
            if (n == this.y.length) {
                this.y = java.util.Arrays.copyOf(this.y, 2 * n);
                this.sv = java.util.Arrays.copyOf(this.sv, 2 * n);
                this.e = java.util.Arrays.copyOf(this.e, 2 * n);
                surface = new double[2 * n];
                order = new int[2 * n];
            }
            this.y[n] = y;
            this.sv[n] = sv;
            this.e[n++] = e;
            w += e;
        }

        /** Base height relative to the blast base point: the lowest surface under {@link #LOW_SHARE} of the dust, the burst's ground at most. */
        double base(double hob) {
            // clumps by resting surface, lowest first (insertion sort: a part holds tens of clumps)
            for (int i = 0; i < n; i++) {
                double s = y[i] - 0.8 * sv[i];
                int j = i;
                for (; j > 0 && surface[order[j - 1]] > s; j--) order[j] = order[j - 1];
                surface[i] = s;
                order[j] = i;
            }
            double below = 0;
            for (int k = 0; k < n; k++) {
                below += e[order[k]];
                if (below >= LOW_SHARE * w) return Math.min(surface[order[k]], -hob);
            }
            return -hob;
        }

        /** E[h² + σv²], h the clump's centre over the surface it rests on (0.8·σv, {@link GroundDust#emit}). */
        double h2() {
            if (!(w > 0)) return 0;
            double s = 0;
            for (int i = 0; i < n; i++) {
                double h = 0.8 * sv[i];
                s += e[i] * (h * h + sv[i] * sv[i]);
            }
            return s / w;
        }
    }

    /** Moments of the model's emitted Gaussians by part (extinction-weighted, 1/m·m³ units: SOOT_K·kg, dustK·kg). */
    static final class Parts implements CloudModel.Blobs {
        final double[] cap = new double[9], skirt = new double[5], stemA = new double[4], stemB = new double[4];
        final double[] ground = new double[5];
        final Low skirtLow = new Low(), groundLow = new Low();
        double capW, capSoot, capDust, stemExt, stemSoot, stemLen, skirtW, skirtDust, kelvinW, kelvinSum, groundW;
        boolean groundOn;
        /** The model has no heat ({@link CloudModel#buoyancy} 0): its clumps are ground dust ({@link #blob}). */
        boolean cold;
        private double kCap, kStem, kSkirt;
        /** Ground dust extinction per kg: the surface dust's, at the skirt's fine share (the same coarse surface grains). */
        double kGround;
        /** Extinction per kg of dust raised without heat ({@link #HEATLESS_FINE} of the target matter's fines'). */
        double kHeatless;

        void clear(double kCap, double kStem, double kSkirt) {
            java.util.Arrays.fill(cap, 0);
            java.util.Arrays.fill(skirt, 0);
            java.util.Arrays.fill(ground, 0);
            skirtLow.clear();
            groundLow.clear();
            groundW = 0;
            groundOn = false;
            capW = capSoot = capDust = stemExt = stemSoot = stemLen = skirtW = skirtDust = kelvinW = kelvinSum = 0;
            this.kCap = kCap;
            this.kStem = kStem;
            this.kSkirt = kSkirt;
        }

        double kelvin() {
            return kelvinW > 0 ? kelvinSum / kelvinW : CloudModel.T_AIR;
        }

        @Override
        public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double kelvin, double rise) {
            double ks = CloudModel.SOOT_K * soot, kd = kCap * dust, e = ks + kd;
            if (!(e > 0)) return;
            if (cold) {
                // dust raised without heat (a collapse, a bomb's entry) does not rise as a thermal: it is ground dust, lying on the
                // ground under it as the wave-lifted dust does. A cap is a plateau with a sharp edge at the height the dust started:
                // drifted over lower ground it draws a flat underside with clear air under it (ColdDustTest). Its extinction per
                // kilogram is HEATLESS_FINE's, held to collapse footage
                low(ks + kHeatless * dust, x, y, z, sh, sv);
                return;
            }
            // presentation: the cap's soot drawn in soot's colour only by its seen share, the rest in the cap dust's at the same
            // extinction (CloudModel.CAP_SOOT_SEEN; the matter rows take the same split, FarBlasts)
            capSoot += ks * CloudModel.CAP_SOOT_SEEN;
            capDust += kd + ks * (1 - CloudModel.CAP_SOOT_SEEN);
            capW += e;
            cap[0] += e * x; cap[1] += e * y; cap[2] += e * z;
            cap[3] += e * x * x; cap[4] += e * y * y; cap[5] += e * z * z;
            cap[6] += e * sh * sh; cap[7] += e * sv * sv;
            kelvinSum += e * kelvin;
            kelvinW += e;
            // downwind offset × height, for the shear regression (wind axis applied by the caller)
            cap[8] += e * y * (x * ux + z * uz);
        }

        double ux, uz;

        @Override
        public void ground(double x, double y, double z, double sh, double sv, double dust, double kelvin) {
            if (!groundOn) return;
            double e = kGround * dust;
            if (!(e > 0)) return;
            low(e, x, y, z, sh, sv);
        }

        /** A clump of the ground dust part (texels 13, 14). */
        private void low(double e, double x, double y, double z, double sh, double sv) {
            groundW += e;
            flat(ground, e, x, z, sh);
            groundLow.add(e, y, sv);
        }

        @Override
        public void crushed(double x, double y, double z, double sh, double sv, double dust, double kelvin) {
            double e = kSkirt * dust;
            if (!(e > 0)) return;
            skirtDust += e;
            skirtW += e;
            flat(skirt, e, x, z, sh);
            skirtLow.add(e, y, sv);
        }

        /** A low dust clump's horizontal moments (x, z, their spread; its heights: {@link Low}). */
        private static void flat(double[] f, double e, double x, double z, double sh) {
            f[0] += e * x; f[2] += e * z;
            f[3] += e * (x * x + z * z);
            f[4] += e * 2 * sh * sh;
        }

        @Override
        public void stem(double ax, double ay, double az, double sa, double sootA, double dustA, double bx, double by, double bz, double sb,
                         double sootB, double dustB, double kelvin, double rise) {
            double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
            if (!(len > 0)) return;
            if (stemLen == 0) { stemA[0] = ax; stemA[1] = ay; stemA[2] = az; stemA[3] = sa; }
            stemB[0] = bx; stemB[1] = by; stemB[2] = bz; stemB[3] = sb;
            double ks = CloudModel.SOOT_K * 0.5 * (sootA + sootB) * len, kd = kStem * 0.5 * (dustA + dustB) * len;
            stemSoot += ks;
            stemExt += ks + kd;
            stemLen += len;
        }

        @Override
        public void tube(double ax, double ay, double az, double sa, double dustA, double bx, double by, double bz, double sb, double dustB,
                         double kelvin, double rise) {
            stem(ax, ay, az, sa, 0, dustA, bx, by, bz, sb, 0, dustB, kelvin, rise);
        }
    }

    private static final ThreadLocal<Parts> PARTS = ThreadLocal.withInitial(Parts::new);

    private static void put(float[] out, int at, int texel, double a, double b, double c, double d) {
        int i = at + texel * 4;
        out[i] = (float) a;
        out[i + 1] = (float) b;
        out[i + 2] = (float) c;
        out[i + 3] = (float) d;
    }

    /** Cap radius at age t (m), for screen priority before the full shape. */
    public static double capRadius(CloudModel m, double t) {
        double he = m.heBallRadius(t), fuel = m.fuelBallRadius(t);
        if (he > 0 || fuel > 0) return BALL_SIGMAS * Math.max(he, fuel) / Math.sqrt(5);
        double hand = m.handoff(t), ball = m.ballRadius(t) / Math.sqrt(5);
        return BALL_SIGMAS * (ball + hand * (m.sigmaH(t) - ball));
    }
}
