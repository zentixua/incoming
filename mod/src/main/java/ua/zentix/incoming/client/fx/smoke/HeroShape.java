package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.incoming.nuclear.model.MushroomModel;

/**
 * Analytic volume of a young blast cloud ({@code hero.glsl}, drawn in the pall ray by {@code client/fx/layer/HeroVolumes}):
 * the cloud model's own parameters at age t laid out as three density functions, not puffs. Cap: an ellipsoid of the
 * thermal (centre, σh, σv and wind shear of {@link CloudModel#blobs}) that rolls up into a torus with a dome as the thermal
 * ages; stem: a tube from the stem base to the top its dust has reached ({@link CloudModel#stemTop}); skirt: the crushed
 * target dust lying on the ground ({@link GroundDust#moments}). Each part's profile is (1 − d²)₊ in its own normalised
 * coordinates; its peak extinction is the part's matter (soot {@link CloudModel#SOOT_K}, dust {@link SmokeGrid#dustK})
 * divided by the profile's volume, so a ray through the volume meets the same matter as through the model's Gaussians.
 * Sizes match the Gaussians' second moments (plateau cap: variance 0.1903·R² per axis, tube: rs²/6), so the shape is the
 * model's, with no size of its own. Billows (erosion noise in the cap's normalised frame) are presentation; matter and
 * where it is are the model's.
 * <p>
 * Layout: {@link #TEXELS} RGBA texels per cloud, positions relative to the blast base point in world axes:
 * <pre>
 * 0  cap centre xyz, R (horizontal, m)
 * 1  Rv (vertical, m), torus share 0..1, cap peak extinction (1/m), soot share of the cap's extinction
 * 2  shear at the cap top x, z (m), roll angle (rad), erosion 0..1
 * 3  stem base xyz, stem radius (m)
 * 4  stem top xyz, stem peak extinction (1/m)
 * 5  skirt centre xyz (on the ground), skirt radius (m)
 * 6  skirt height (m), skirt peak extinction (1/m), cap gas kelvin, seed fraction
 * 7  cap dust albedo ω' rgb, opacity weight (slot fade × smoke share of the glowing ball, set by HeroVolumes)
 * 8  stem dust albedo ω' rgb, stem matter rise since its birth (m, noise rides with it)
 * 9  skirt dust albedo ω' rgb, age (s)
 * 10 bounds min xyz, 0
 * 11 bounds max xyz, 0
 * </pre>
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
    /** Torus share at the end of rise: a thermal vortex ring is a cap-shaped ring (Scorer 1957; Turner 1957) (est.). */
    static final double TORUS_MAX = 0.8;
    /**
     * presentation: roll rate share. The vortex section turns by ∫U/(b·R)dt; with R = αz this is ln(z/z0)/(αb); half
     * of it reads as the slow overturning seen in strike footage (est.).
     */
    static final double ROLL_SHARE = 0.3;
    /** presentation: billow amplitude in cap radii at erosion 0.55 ({@code hero.glsl} HERO_LOBES). */
    static final double LOBES = 0.32;

    private static final int NODES = 11;
    /** Cap profile volume (in R²·Rv) by torus share, numerically from the same d as the shader. */
    private static final double[] CAP_VOLUME = new double[NODES];
    /** Skirt profile: volume (in Rs²·Hs) and mean ρ² (in Rs²) and mean height (in Hs) of the half superellipsoid. */
    static final double SKIRT_VOLUME, SKIRT_RHO2, SKIRT_MEAN_Y;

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
        double v = 0, r2 = 0, my = 0, h = 1.2 / n;
        for (int i = 0; i < 2 * n; i++) for (int j = 0; j < n; j++) for (int l = 0; l < 2 * n; l++) {
            double x = -1.2 + (i + 0.5) * h, y = (j + 0.5) * h, z = -1.2 + (l + 0.5) * h;
            double d = skirtDistance(Math.hypot(x, z), y);
            if (d >= 1) continue;
            double w = (1 - d * d) * h * h * h;
            v += w;
            r2 += w * (x * x + z * z);
            my += w * y;
        }
        SKIRT_VOLUME = v;
        SKIRT_RHO2 = r2 / v;
        SKIRT_MEAN_Y = my / v;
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

    /** Cap distance in normalised units (1 at the edge): ρ, y in cap radii (R, Rv). Same as {@code heroCapD}. */
    static double capDistance(double rho, double y, double torus) {
        double a = RING * torus, b = 1 - a;
        double ring = Math.hypot(rho - a, y) / b;
        double dome = Math.hypot(rho / DOME_R, (y - DOME_Y * torus) / DOME_H);
        return smin(ring, dome, 0.15 * torus + 1e-3);
    }

    /** Skirt distance: superellipse (ρ⁴ + y⁴)^¼ in skirt units (Rs, Hs). Same as {@code heroSkirtD}. */
    static double skirtDistance(double rho, double y) {
        return Math.pow(Math.pow(rho, 4) + Math.pow(Math.abs(y), 4), 0.25);
    }

    static double capVolume(double torus) {
        double f = Math.max(0, Math.min(1, torus)) * (NODES - 1);
        int i = (int) Math.min(NODES - 2, Math.floor(f));
        return CAP_VOLUME[i] + (CAP_VOLUME[i + 1] - CAP_VOLUME[i]) * (f - i);
    }

    /** Torus share at age t: from the end of the fire stage, the thermal's vortex rolls up over its rise (est.). */
    static double torus(CloudModel m, double t) {
        double from = m.fireSeconds, to = Math.max(m.topSeconds, from + 1);
        double u = Math.max(0, Math.min(1, (t - from) / (0.35 * (to - from))));
        return TORUS_MAX * u * u * (3 - 2 * u);
    }

    /**
     * Hero shape of model {@code m} at age t into {@code out} at {@code at} ({@link #TEXELS}×4 floats). Albedos ω': cap
     * dust (target matter and lifted dust mixed by the model's share), the stem's and the skirt's. False: nothing to draw.
     */
    public static boolean write(CloudModel m, double t, float[] capW, float[] stemW, float[] skirtW, long seed, float[] out, int at) {
        if (t < 0 || t >= m.life) return false;
        java.util.Arrays.fill(out, at, at + TEXELS * 4, 0f);
        double fade = m.fade(t);
        double cx = m.driftX(t), cz = m.driftZ(t), cy = m.height(t), sh = m.sigmaH(t), sv = m.sigmaV(t);
        double he = m.heBallRadius(t), fuel = m.fuelBallRadius(t);
        double soot = m.sootBurnt(t), dust = m.capDust(t);
        double entered = m.stemEntered(t), stem = Math.max(0, m.ground.drawn(t) - m.ground.drawn(entered));
        double bottom = cy - 1.5 * sv + m.hob, ss = Math.max(0.35 * sh, 1), h0 = Math.min(ss, 0.5 * bottom),
                top = Math.min(bottom, h0 + m.stemTop(t));
        boolean stemShown = bottom > 2 && stem > 0 && top > h0;
        if (!stemShown) dust += stem;
        double ccx, ccy, ccz, sgh, sgv, lean = 0;
        if (he > 0 || fuel > 0) {
            double r = Math.max(he, fuel) / Math.sqrt(5);
            ccx = cx;
            ccz = cz;
            ccy = he > fuel ? m.heBallHeight(t) : m.fuelBallHeight(t);
            sgh = sgv = r;
        } else {
            double hand = m.handoff(t), ball = m.ballRadius(t) / Math.sqrt(5), by = m.ballHeight(t);
            ccx = cx;
            ccz = cz;
            ccy = by + hand * (cy - by);
            sgh = ball + hand * (sh - ball);
            // three layers' second moment: SLICE²σv² + (2/6)·q²σv² = σv² (Gauss–Hermite, CloudModel.LAYER_Q)
            sgv = ball + hand * (sv - ball);
            lean = hand * m.shear(t);
        }
        double torus = torus(m, t);
        double r = BALL_SIGMAS * sgh, rv = BALL_SIGMAS * sgv;
        float kd = (float) SmokeGrid.dustK(capW[0], capW[1], capW[2]);
        double ks = CloudModel.SOOT_K * soot * fade, kdust = kd * dust * fade, ext = ks + kdust;
        double sigma = ext / (capVolume(torus) * r * r * rv);
        double w = Math.hypot(m.air.windX(), m.air.windZ()), ux = w > 0 ? m.air.windX() / w : 0, uz = w > 0 ? m.air.windZ() / w : 0;
        // shear: a layer σv above the centre outruns it by shear(t) (CloudModel.shear); at the cap top (Rv) √7 times that
        double topShift = lean * BALL_SIGMAS;
        // roll: ln of the rise since the fire stage over α·(tube radius share)
        double z0 = Math.max(m.height(m.fireSeconds), 1), z = Math.max(cy, z0);
        double roll = ROLL_SHARE * Math.log(z / z0) / (CloudModel.ALPHA * (1 - RING * TORUS_MAX));
        // erosion: presentation, billows bite deeper while the thermal churns and fade as it settles (handoff to puffs)
        double erosion = 0.55 * (1 - 0.6 * m.handoff(t)) + 0.25 * torus;
        put(out, at, 0, ccx, ccy, ccz, r);
        put(out, at, 1, rv, torus, sigma, ext > 0 ? ks / ext : 0);
        put(out, at, 2, ux * topShift, uz * topShift, roll, Math.min(erosion, 0.85));
        // billows push the edge out by up to LOBES × erosion / 0.55 cap radii (hero.glsl HERO_LOBES)
        double pad = 1 + 2 * LOBES * Math.min(erosion, 0.85) / 0.55 * 0.5 + 0.05;
        double minX = ccx - pad * r - Math.abs(topShift), maxX = ccx + pad * r + Math.abs(topShift), minY = ccy - pad * rv, maxY = ccy + pad * rv,
                minZ = ccz - pad * r - Math.abs(topShift), maxZ = ccz + pad * r + Math.abs(topShift);
        if (stemShown) {
            double kst = SmokeGrid.dustK(stemW[0], stemW[1], stemW[2]);
            double perHeight = stem * fade / (top - h0), rs = TUBE_SIGMAS * ss;
            double lean0 = m.air.wind(h0) / m.air.wind(cy + m.hob), lean1 = m.air.wind(top) / m.air.wind(cy + m.hob);
            double ax = cx * lean0, ay = h0 - m.hob, az = cz * lean0, bx = cx * lean1, by = top - m.hob, bz = cz * lean1;
            double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
            // dust per metre of axis (per height × height / axis), tube profile area π·rs²/2
            double lambda = kst * perHeight * (by - ay) / Math.max(len, 1e-3);
            put(out, at, 3, ax, ay, az, rs);
            put(out, at, 4, bx, by, bz, 2 * lambda / (Math.PI * rs * rs));
            minX = Math.min(minX, Math.min(ax, bx) - rs);
            maxX = Math.max(maxX, Math.max(ax, bx) + rs);
            minY = Math.min(minY, Math.min(ay, by) - rs);
            maxY = Math.max(maxY, Math.max(ay, by) + rs);
            minZ = Math.min(minZ, Math.min(az, bz) - rs);
            maxZ = Math.max(maxZ, Math.max(az, bz) + rs);
        }
        double[] mo = MOMENTS.get();
        m.crushed.moments(t, mo);
        if (mo[0] > 0) {
            double ksk = SmokeGrid.dustK(skirtW[0], skirtW[1], skirtW[2]) * mo[0] * fade;
            double rs = Math.sqrt(mo[1] / SKIRT_RHO2), hs = Math.max(0.5, 2 * mo[2] * 0.8 / SKIRT_MEAN_Y * 0.5);
            double[] d = m.crushed.drift(t, 0.8 * mo[2]);
            double sx = d[0], sy = -m.hob, sz = d[1];
            put(out, at, 5, sx, sy, sz, rs);
            put(out, at, 6, hs, ksk / (SKIRT_VOLUME * rs * rs * hs), m.kelvin(t), (seed >>> 40) / (double) (1L << 24));
            minX = Math.min(minX, sx - rs);
            maxX = Math.max(maxX, sx + rs);
            minY = Math.min(minY, sy);
            maxY = Math.max(maxY, sy + hs);
            minZ = Math.min(minZ, sz - rs);
            maxZ = Math.max(maxZ, sz + rs);
        } else {
            put(out, at, 6, 1, 0, m.kelvin(t), (seed >>> 40) / (double) (1L << 24));
        }
        put(out, at, 7, capW[0], capW[1], capW[2], 1);
        put(out, at, 8, stemW[0], stemW[1], stemW[2], MushroomModel.STEM_INFLOW * Math.max(0, cy - m.height(0)));
        put(out, at, 9, skirtW[0], skirtW[1], skirtW[2], t);
        put(out, at, 10, minX, minY, minZ, 0);
        put(out, at, 11, maxX, maxY, maxZ, 0);
        return sigma > 0 || out[at + 4 * 4 + 3] > 0 || out[at + 6 * 4 + 1] > 0;
    }

    private static final ThreadLocal<double[]> MOMENTS = ThreadLocal.withInitial(() -> new double[3]);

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
