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
 * dust's own moments (written only by {@link #write} with {@code ground} true, the whole-life volume).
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
        if (t < 0 || t >= m.life) return false;
        java.util.Arrays.fill(out, at, at + TEXELS * 4, 0f);
        Parts p = PARTS.get();
        p.clear(SmokeGrid.dustK(capW[0], capW[1], capW[2]), SmokeGrid.dustK(stemW[0], stemW[1], stemW[2]),
                skirtFine * SmokeGrid.dustK(skirtW[0], skirtW[1], skirtW[2]), m.hob);
        p.groundOn = ground;
        // the wave-lifted ground dust at its law's extinction: GroundDust lofts and settles it by size bins (DustModel), so the
        // skirt's sand-size share does not apply; at that share the layer drew 5 % of its law (a Shahed-136 over a meadow: foot
        // τ 0.07 at 2 s, 0.02 at 8 s against the law's 1.5 and 0.38) and differed from the same matter as puffs
        p.kGround = p.kStem;
        double w = Math.hypot(m.air.windX(), m.air.windZ()), ux = w > 0 ? m.air.windX() / w : 0, uz = w > 0 ? m.air.windZ() / w : 0;
        p.ux = ux;
        p.uz = uz;
        m.blobs(t, p);
        double torus = torus(m, t);
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE,
                maxZ = -Double.MAX_VALUE;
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
            double z0 = Math.max(m.height(m.fireSeconds), 1), z = Math.max(cy, z0);
            double roll = ROLL_SHARE * Math.log(z / z0) / (CloudModel.ALPHA * (1 - RING * TORUS_MAX));
            // erosion: presentation, billows bite as deep through the cap's whole life as while it churns (judge round 1: a cap
            // whose billows faded with the handoff read as smooth fog at 20–60 s, footage keeps its cauliflower edge)
            double erosion = 0.55 + 0.25 * torus;
            put(out, at, 0, cx, cy, cz, r);
            put(out, at, 1, rv, torus, sigma, ext > 0 ? p.capSoot / ext : 0);
            put(out, at, 2, ux * topShift, uz * topShift, roll, Math.min(erosion, 0.85));
            // billows push the edge out by up to LOBES × erosion / 0.55 cap radii (hero.glsl HERO_LOBES)
            double pad = 1 + 2 * LOBES * Math.min(erosion, 0.85) / 0.55 * 0.5 + 0.05, sx = Math.abs(topShift) * 1.5;
            minX = cx - pad * r - sx; maxX = cx + pad * r + sx; minY = cy - pad * rv; maxY = cy + pad * rv; minZ = cz - pad * r - sx; maxZ = cz + pad * r + sx;
        } else {
            put(out, at, 0, 0, 0, 0, 1);
            put(out, at, 1, 1, 0, 0, 0);
        }
        double stemLambda = 0;
        if (p.stemLen > 0 && p.stemExt > 0) {
            // tapered tube: profile radius rs = √6·σ at each end (second moment per axis), extinction per metre of axis held
            double ra = TUBE_SIGMAS * p.stemA[3], rb = TUBE_SIGMAS * p.stemB[3];
            stemLambda = p.stemExt / p.stemLen;
            put(out, at, 3, p.stemA[0], p.stemA[1], p.stemA[2], ra);
            put(out, at, 4, p.stemB[0], p.stemB[1], p.stemB[2], stemLambda);
            put(out, at, 12, rb, p.stemSoot / p.stemExt, 0, 0);
            double rm = Math.max(ra, rb);
            minX = Math.min(minX, Math.min(p.stemA[0], p.stemB[0]) - rm);
            maxX = Math.max(maxX, Math.max(p.stemA[0], p.stemB[0]) + rm);
            minY = Math.min(minY, Math.min(p.stemA[1], p.stemB[1]) - rm);
            maxY = Math.max(maxY, Math.max(p.stemA[1], p.stemB[1]) + rm);
            minZ = Math.min(minZ, Math.min(p.stemA[2], p.stemB[2]) - rm);
            maxZ = Math.max(maxZ, Math.max(p.stemA[2], p.stemB[2]) + rm);
        }
        double colX0 = minX, colX1 = maxX, colZ0 = minZ, colZ1 = maxZ, lowTop = -Double.MAX_VALUE;
        double skirt = 0;
        if (p.skirtW > 0) {
            double sx = p.skirt[0] / p.skirtW, sz = p.skirt[2] / p.skirtW;
            double rho2 = p.skirt[3] / p.skirtW - sx * sx - sz * sz + p.skirt[4] / p.skirtW;
            double sy = p.skirtLow.base(m.hob), h2 = p.skirtLow.h2(sy);
            double rs = Math.sqrt(Math.max(rho2, 0.25) / SKIRT_RHO2), hs = Math.max(0.5, Math.sqrt(h2 / SKIRT_Y2));
            skirt = p.skirtDust / (SKIRT_VOLUME * rs * rs * hs);
            put(out, at, 5, sx, sy, sz, rs);
            put(out, at, 6, hs, skirt, p.kelvin(), (seed >>> 40) / (double) (1L << 24));
            minX = Math.min(minX, sx - rs);
            maxX = Math.max(maxX, sx + rs);
            minY = Math.min(minY, sy);
            maxY = Math.max(maxY, sy + hs);
            lowTop = Math.max(lowTop, sy + hs);
            minZ = Math.min(minZ, sz - rs);
            maxZ = Math.max(maxZ, sz + rs);
        } else {
            put(out, at, 6, 1, 0, p.kelvin(), (seed >>> 40) / (double) (1L << 24));
        }
        double wave = 0;
        if (ground && p.groundW > 0) {
            double gx = p.ground[0] / p.groundW, gz = p.ground[2] / p.groundW;
            double rho2 = p.ground[3] / p.groundW - gx * gx - gz * gz + p.ground[4] / p.groundW;
            double gy = p.groundLow.base(m.hob), h2 = p.groundLow.h2(gy);
            double rg = Math.sqrt(Math.max(rho2, 0.25) / SKIRT_RHO2), hg = Math.max(0.5, Math.sqrt(h2 / SKIRT_Y2));
            wave = p.groundW / (SKIRT_VOLUME * rg * rg * hg);
            put(out, at, 13, gx, gy, gz, rg);
            put(out, at, 14, hg, wave, 1, 0);
            minX = Math.min(minX, gx - rg);
            maxX = Math.max(maxX, gx + rg);
            minY = Math.min(minY, gy);
            maxY = Math.max(maxY, gy + hg);
            lowTop = Math.max(lowTop, gy + hg);
            minZ = Math.min(minZ, gz - rg);
            maxZ = Math.max(maxZ, gz + rg);
        } else {
            put(out, at, 14, 1, 0, 1, 0);
        }
        if (DIAG && (out[at + 5 * 4 + 3] > 150 || out[at + 13 * 4 + 3] > 150) && DIAG_WIDE < 4000) {
            Double last = DIAG_LAST.get(seed);
            if (last == null || t - last >= 2 || t < last) {
                DIAG_LAST.put(seed, t);
                DIAG_WIDE++;
                org.slf4j.LoggerFactory.getLogger("incoming-diag-wide").info(String.format(java.util.Locale.ROOT,
                        "seed %d t %.1f hob %.2f | skirt base %.2f min %.2f h %.2f r %.1f peak %.4g at %.0f %.0f | wave base %.2f min %.2f h %.2f r %.1f peak %.4g at %.0f %.0f | box %.0f %.0f %.0f %.0f %.0f %.0f",
                        seed, t, m.hob, out[at + 5 * 4 + 1], p.skirtLow.lowest(), out[at + 6 * 4], out[at + 5 * 4 + 3], skirt, out[at + 5 * 4], out[at + 5 * 4 + 2],
                        out[at + 13 * 4 + 1], p.groundLow.lowest(), out[at + 14 * 4], out[at + 13 * 4 + 3], wave, out[at + 13 * 4], out[at + 13 * 4 + 2],
                        minX, minY, minZ, maxX, maxY, maxZ));
            }
        }
        if (DIAG && DIAG_LINES < 400) {
            double sy = out[at + 5 * 4 + 1], hs = out[at + 6 * 4], rs = out[at + 5 * 4 + 3], gy = out[at + 13 * 4 + 1], hg = out[at + 14 * 4], rg = out[at + 13 * 4 + 3];
            boolean odd = !(Double.isFinite(skirt) && Double.isFinite(wave) && Double.isFinite(sy) && Double.isFinite(gy) && Double.isFinite(hs) && Double.isFinite(hg))
                    || Math.abs(sy + m.hob) > 20 || Math.abs(gy + m.hob) > 20 || hs > 40 || hg > 40 || rs > 300 || rg > 300 || skirt * hs > 3 || wave * hg > 3;
            if (odd) {
                DIAG_LINES++;
                org.slf4j.LoggerFactory.getLogger("incoming-diag-low").info(String.format(java.util.Locale.ROOT,
                        "t %.2f hob %.2f life %.1f | skirt w %.4g base %.2f h %.2f r %.1f peak %.4g n %d | wave w %.4g base %.2f h %.2f r %.1f peak %.4g n %d | %s",
                        t, m.hob, m.life, p.skirtW, sy, hs, rs, skirt, p.skirtLow.n, p.groundW, gy, hg, rg, wave, p.groundLow.n, p.groundLow.dump()));
            }
        }
        if (!(sigma > 0 || stemLambda > 0 || skirt > 0 || wave > 0)) return false;
        double cy = p.capW > 0 ? p.cap[1] / p.capW : 0;
        put(out, at, 7, capW[0], capW[1], capW[2], 1);
        put(out, at, 8, stemW[0], stemW[1], stemW[2], MushroomModel.STEM_INFLOW * Math.max(0, cy - m.height(0)));
        put(out, at, 9, skirtW[0], skirtW[1], skirtW[2], t);
        put(out, at, 10, minX, minY, minZ, 0);
        put(out, at, 11, maxX, maxY, maxZ, 0);
        boolean column = colX1 >= colX0 && colZ1 >= colZ0;
        put(out, at, 15, column ? 0.5 * (colX0 + colX1) : 0, lowTop > -Double.MAX_VALUE ? lowTop : minY, column ? 0.5 * (colZ0 + colZ1) : 0,
                column ? 0.5 * Math.max(colX1 - colX0, colZ1 - colZ0) : 0);
        return true;
    }

    /**
     * Heights of a low dust part's clumps (skirt or wave layer, {@link GroundDust#emit}: centre 0.8·σv over the surface it
     * rests on, or falling from an edge toward a lower one), relative to the blast base point, for the part's base and height.
     * The base is the burst's own ground less the extinction-weighted mean drop of the dust below it: dust that fell off a
     * roof or a tower top pulls the part down to the street by its share, a small low cell by its small share (the lowest
     * clump's surface made a 6 m ditch holding 2 % of the dust the base of a 14 m dome; review of #873), and dust on higher
     * ground leaves it where it was. The height is each clump's top over that base (its own height over its surface at
     * least), as its second moment: on level ground, and for dust on ground above the burst's, exactly the base and height
     * of the burst's own ground.
     */
    static final class Low {
        private double[] y = new double[64], sv = new double[64], e = new double[64];
        private int n;
        private double w, drop;

        void clear() {
            n = 0;
            w = drop = 0;
        }

        void add(double e, double y, double sv, double hob) {
            if (n == this.y.length) {
                this.y = java.util.Arrays.copyOf(this.y, 2 * n);
                this.sv = java.util.Arrays.copyOf(this.sv, 2 * n);
                this.e = java.util.Arrays.copyOf(this.e, 2 * n);
            }
            this.y[n] = y;
            this.sv[n] = sv;
            this.e[n++] = e;
            w += e;
            drop += e * Math.min(y - 0.8 * sv + hob, 0);
        }

        double lowest() {
            double v = Double.MAX_VALUE;
            for (int i = 0; i < n; i++) v = Math.min(v, y[i] - 0.8 * sv[i]);
            return n > 0 ? v : 0;
        }

        String dump() {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(n, 48); i++) sb.append(String.format(java.util.Locale.ROOT, "[%.1f %.1f %.3g]", y[i], sv[i], e[i]));
            return sb.toString();
        }

        /** Base height relative to the blast base point. */
        double base(double hob) {
            return -hob + (w > 0 ? drop / w : 0);
        }

        /** E[h² + σv²], h the clump's top over {@code base}, at least its own height over its surface. */
        double h2(double base) {
            if (!(w > 0)) return 0;
            double s = 0;
            for (int i = 0; i < n; i++) {
                double h = Math.max(y[i] - base, 0.8 * sv[i]);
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
        private double kCap, kStem, kSkirt, hob;
        /** Ground dust extinction per kg: the surface dust's, at the skirt's fine share (the same coarse surface grains). */
        double kGround;

        void clear(double kCap, double kStem, double kSkirt, double hob) {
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
            this.hob = hob;
        }

        double kelvin() {
            return kelvinW > 0 ? kelvinSum / kelvinW : CloudModel.T_AIR;
        }

        @Override
        public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double kelvin, double rise) {
            double ks = CloudModel.SOOT_K * soot, kd = kCap * dust, e = ks + kd;
            if (!(e > 0)) return;
            capSoot += ks;
            capDust += kd;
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
            groundW += e;
            flat(ground, e, x, z, sh);
            groundLow.add(e, y, sv, hob);
        }

        @Override
        public void crushed(double x, double y, double z, double sh, double sv, double dust, double kelvin) {
            double e = kSkirt * dust;
            if (!(e > 0)) return;
            skirtDust += e;
            skirtW += e;
            flat(skirt, e, x, z, sh);
            skirtLow.add(e, y, sv, hob);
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

    private static final boolean DIAG = System.getenv("INCOMING_DIAG_LOW") != null;
    private static int DIAG_LINES;
    private static int DIAG_WIDE;
    private static final java.util.Map<Long, Double> DIAG_LAST = new java.util.HashMap<>();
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
