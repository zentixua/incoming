package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.incoming.client.fx.probe.Guide;

/**
 * Read-only bridge from a conventional cloud model to the smoke matter probe ({@code docs/design/smoke-matter.md} section 4):
 * the young cloud's clumps as guide samples while it rises. Used only with the probe switch on; changes nothing in the
 * model.
 */
public final class ProbeSeeds {
    private ProbeSeeds() {}

    /** Share of the skirt's and wave dust's extinction that is fine (stays aloft for minutes), the rest coarse (settles in 1-2 min); est. */
    static final double SKIRT_FINE = 0.4;
    /** Cloud age at which a strike enters the ledger, s: its first guide sample, at the blast (one method from birth). */
    public static final double START = 0;

    /** The dusts' albedos of a strike as the young cloud draws them (the {@code FarBlasts} event's): wave dust, target matter. */
    public record Look(float dustR, float dustG, float dustB, float matterR, float matterG, float matterB) {}

    /**
     * End of the guided phase, s of cloud age: the young cloud's first minute (its rise and spread are the model's while a
     * cap still climbs: 60 s is past every conventional cap's fast rise), at most the model's life, on the 0.25 s step;
     * never before {@link #START}.
     */
    public static double end(CloudModel m) {
        return Math.max(START, Math.min(GUIDED, Math.floor(m.life() * 4) / 4));
    }

    /** Longest guided phase, s. */
    static final double GUIDED = 60;

    /**
     * The guide of model {@code m} (ready) for a strike at blast point (x, y, z): samples come from {@link #sample}.
     */
    public static Guide guide(CloudModel m, double x, double y, double z) {
        // the cloud's centre height to its visible end: freed cap and stem puffs rise as it does
        double life = Math.min(m.life(), CloudModel.LIFE_MAX);
        double[] heights = new double[(int) Math.ceil(life / Guide.RISE_STEP) + 1];
        for (int i = 0; i < heights.length; i++) heights[i] = m.height(i * Guide.RISE_STEP);
        // a heatless cloud's clumps lie on the floor as ground dust (the young cloud's HeroShape.cold): all ground, no cap
        boolean heatless = m.buoyancy <= 0;
        return new Guide(x, y, z, START, end(m), m.thinning(), heatless ? Double.NEGATIVE_INFINITY : CloudModel.SLOT_GROUND * (double) KEYS,
                heatless ? Double.NEGATIVE_INFINITY : CloudModel.SLOT_STEM * (double) KEYS, heights);
    }

    /**
     * The young cloud's clumps at age {@code t} as guide rows ({@link Guide#FIELDS}, sorted by identity), with the matter
     * the young cloud draws ({@code FarBlasts} event emit): the cap's soot at its seen share with the rest as cap dust of the
     * same extinction, heatless clumps on the floor at their seen share, wave dust whole, the skirt at its seen share, the
     * stem's soot and dust; extinction in m^2 (soot {@code SmokeGrid.SOOT_K}, dust {@code SmokeGrid.dustK} of its albedo).
     * Water stays with the young cloud. A pure function of the model and the age: the floor is the server-measured surface
     * ({@code floorRel}, relative to the blast point), never loaded terrain.
     */
    public static float[] sample(CloudModel m, double t, Look look, double floorRel) {
        return sample(m, t, look, floorRel, new Object[2]);
    }

    /**
     * {@link #sample} with the sampler's own ground-dust clump paths {@code paths} (wave dust, skirt; null at first, kept
     * by the caller between samples): the young cloud's frames keep theirs, so sampling ahead of them never restarts them.
     */
    public static float[] sample(CloudModel m, double t, Look look, double floorRel, Object[] paths) {
        GroundDust ground = m.ground(), crushed = m.crushed();
        paths[0] = ground.swapPaths(paths[0]);
        paths[1] = crushed.swapPaths(paths[1]);
        try {
            return sampled(m, t, look, floorRel);
        } finally {
            paths[0] = ground.swapPaths(paths[0]);
            paths[1] = crushed.swapPaths(paths[1]);
        }
    }

    /**
     * The thermal that moves the cloud's matter at age {@code t} ({@link ua.zentix.incoming.client.fx.probe.FlowField}),
     * relative to the blast point: the glowing ball until it cools, the cloud's thermal after, blended by the model's own
     * handoff as {@code CloudModel.blobs} places the cap (one centre: the matter and its vortex never part). Radius is the
     * sphere's (sqrt 5 sigma); speeds are central differences over 0.05 s. Null for a heatless cloud (it never rises).
     */
    public static float[] thermal(CloudModel m, double t) {
        if (m.buoyancy <= 0) return null;
        double[] c = centre(m, t), lo = centre(m, Math.max(0, t - DT)), hi = centre(m, t + DT);
        double span = t + DT - Math.max(0, t - DT);
        float[] th = new float[ua.zentix.incoming.client.fx.probe.FlowField.FIELDS];
        th[ua.zentix.incoming.client.fx.probe.FlowField.CX] = (float) c[0];
        th[ua.zentix.incoming.client.fx.probe.FlowField.CY] = (float) c[1];
        th[ua.zentix.incoming.client.fx.probe.FlowField.CZ] = (float) c[2];
        th[ua.zentix.incoming.client.fx.probe.FlowField.A] = (float) c[3];
        th[ua.zentix.incoming.client.fx.probe.FlowField.U] = (float) ((hi[1] - lo[1]) / span);
        th[ua.zentix.incoming.client.fx.probe.FlowField.ADOT] = (float) ((hi[3] - lo[3]) / span);
        th[ua.zentix.incoming.client.fx.probe.FlowField.VX] = (float) ((hi[0] - lo[0]) / span);
        th[ua.zentix.incoming.client.fx.probe.FlowField.VZ] = (float) ((hi[2] - lo[2]) / span);
        return th;
    }

    /** Central difference half-step for {@link #thermal}, s. */
    static final double DT = 0.05;

    /** The thermal's centre (x, y, z) and sphere radius at age t: {@code blobs}' blend of ball and cloud. */
    private static double[] centre(CloudModel m, double t) {
        double hand = m.handoff(t), ball = m.ballRadius(t) / Math.sqrt(5), by = m.ballHeight(t);
        double sh = m.sigmaH(t), cy = m.height(t);
        double s = ball + hand * (sh - ball);
        return new double[] {m.driftX(t), by + hand * (cy - by), m.driftZ(t), Math.sqrt(5) * s};
    }

    private static float[] sampled(CloudModel m, double t, Look look, double floorRel) {
        double share = m.capMatterShare(t);
        float cr = mix(look.matterR(), look.dustR(), share), cg = mix(look.matterG(), look.dustG(), share), cb = mix(look.matterB(), look.dustB(), share);
        double capK = SmokeGrid.dustK(cr, cg, cb), groundK = SmokeGrid.dustK(look.dustR(), look.dustG(), look.dustB()),
                matterK = SmokeGrid.dustK(look.matterR(), look.matterG(), look.matterB());
        boolean heatless = m.buoyancy <= 0;
        Rows out = new Rows();
        m.blobs(t, new CloudModel.Blobs() {
            @Override
            public void slot(int id) {
                out.slot(id);
            }

            @Override
            public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double kelvin, double rise) {
                if (heatless) out.add(x, floorRel + 0.8 * sv, z, sh, sv, SmokeGrid.SOOT_K * soot, groundK * dust * HeroShape.HEATLESS_FINE, 0, 0);
                else out.add(x, y, z, sh, sv, SmokeGrid.SOOT_K * CloudModel.seenSoot(soot), capK * (dust + CloudModel.sootAsDust(soot, capK)), 0, rise);
            }

            @Override
            public void ground(double x, double y, double z, double sh, double sv, double dust, double kelvin) {
                double k = groundK * dust;
                out.add(x, y, z, sh, sv, 0, k * SKIRT_FINE, k * (1 - SKIRT_FINE), 0);
            }

            @Override
            public void crushed(double x, double y, double z, double sh, double sv, double dust, double kelvin) {
                double k = matterK * dust * HeroShape.SKIRT_FINE;
                out.add(x, y, z, sh, sv, 0, k * SKIRT_FINE, k * (1 - SKIRT_FINE), 0);
            }

            @Override
            public void stem(double ax, double ay, double az, double sa, double sootA, double dustA, double bx, double by, double bz, double sb,
                             double sootB, double dustB, double kelvin, double rise) {
                pieces(ax, ay, az, sa, sootA, dustA, bx, by, bz, sb, sootB, dustB, rise);
            }

            @Override
            public void tube(double ax, double ay, double az, double sa, double dustA, double bx, double by, double bz, double sb, double dustB,
                             double kelvin, double rise) {
                pieces(ax, ay, az, sa, 0, dustA, bx, by, bz, sb, 0, dustB, rise);
            }

            /**
             * A stem piece as Gaussians spaced by sigma along its axis (the sink default), each with the piece's soot and dust
             * at its place: one clump per place keeps one identity per place between samples.
             */
            private void pieces(double ax, double ay, double az, double sa, double sootA, double dustA, double bx, double by, double bz, double sb,
                                double sootB, double dustB, double rise) {
                double tx = bx - ax, ty = by - ay, tz = bz - az, len = Math.sqrt(tx * tx + ty * ty + tz * tz);
                int n = (int) Math.max(1, Math.ceil(len / Math.max(Math.min(sa, sb), 1e-3)));
                for (int i = 0; i < n; i++) {
                    double f = (i + 0.5) / n, sg = sa + (sb - sa) * f;
                    double soot = (sootA + (sootB - sootA) * f) * len / n, dust = (dustA + (dustB - dustA) * f) * len / n;
                    out.add(ax + tx * f, ay + ty * f, az + tz * f, sg, sg, SmokeGrid.SOOT_K * soot, groundK * dust, 0, rise);
                }
            }
        });
        return out.sorted();
    }

    /** Extinction-weighted centre of the cap's clumps (relative to the blast point), null without a cap. */
    public static double[] capCentre(float[] rows) {
        double w = 0, x = 0, y = 0, z = 0;
        for (int o = 0; o < rows.length; o += Guide.FIELDS) {
            if (rows[o + Guide.KEY] >= CloudModel.SLOT_STEM * (float) KEYS) continue;
            double e = rows[o + Guide.GSOOT] + rows[o + Guide.GFINE];
            w += e;
            x += e * rows[o + Guide.GX];
            y += e * rows[o + Guide.GY];
            z += e * rows[o + Guide.GZ];
        }
        return w > 0 ? new double[] {x / w, y / w, z / w} : null;
    }

    /** Clump identities per slot (key = slot * KEYS + ordinal). */
    static final int KEYS = 1024;

    private static float mix(float a, float b, double share) {
        return (float) (b + (a - b) * Math.clamp(share, 0, 1));
    }

    /** Guide rows in emission order with their identities: slot and ordinal within it. */
    private static final class Rows {
        float[] r = new float[64 * Guide.FIELDS];
        int n, slot, ordinal;

        void slot(int id) {
            slot = id;
            ordinal = 0;
        }

        void add(double x, double y, double z, double sh, double sv, double soot, double fine, double coarse, double rise) {
            int k = ordinal++;
            if (!(soot + fine + coarse > 0) || k >= KEYS) return;
            if ((n + 1) * Guide.FIELDS > r.length) r = java.util.Arrays.copyOf(r, r.length * 2);
            int o = n++ * Guide.FIELDS;
            r[o + Guide.KEY] = slot * KEYS + k;
            r[o + Guide.GX] = (float) x;
            r[o + Guide.GY] = (float) y;
            r[o + Guide.GZ] = (float) z;
            r[o + Guide.GSH] = (float) sh;
            r[o + Guide.GSV] = (float) sv;
            r[o + Guide.GSOOT] = (float) soot;
            r[o + Guide.GFINE] = (float) fine;
            r[o + Guide.GCOARSE] = (float) coarse;
            r[o + Guide.GRISE] = (float) rise;
        }

        /** Rows sorted by identity. */
        float[] sorted() {
            Integer[] idx = new Integer[n];
            for (int i = 0; i < n; i++) idx[i] = i;
            java.util.Arrays.sort(idx, (a, b) -> Float.compare(r[a * Guide.FIELDS], r[b * Guide.FIELDS]));
            float[] s = new float[n * Guide.FIELDS];
            for (int i = 0; i < n; i++) System.arraycopy(r, idx[i] * Guide.FIELDS, s, i * Guide.FIELDS, Guide.FIELDS);
            return s;
        }
    }

    /**
     * {@code out} with every soot and dust amount times {@code keep} (water, condensation and spray stay: the seed
     * carries none of them): the young cloud's share while the probe's
     * puffs draw it ({@code SmokeProbe.keep}: none while they draw); {@code out} itself at keep 1 (always with the probe off).
     */
    public static SmokeGrid.Sink faded(SmokeGrid.Sink out, double keep) {
        if (keep >= 1) return out;
        double k = Math.max(0, keep);
        return new SmokeGrid.Sink() {
            @Override
            public void slot(int id) {
                out.slot(id);
            }

            @Override
            public void part() {
                out.part();
            }

            @Override
            public void hero(boolean part) {
                out.hero(part);
            }

            @Override
            public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                double water, float dustR, float dustG, float dustB, double kelvin, double rise) {
                out.segment(x, y, z, ax, ay, az, sh, sv, soot * k, dust * k, water, dustR, dustG, dustB, kelvin, rise);
            }

            @Override
            public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double taper, double soot,
                                double dust, double water, float dustR, float dustG, float dustB, double kelvin, double rise) {
                out.segment(x, y, z, ax, ay, az, sh, sv, taper, soot * k, dust * k, water, dustR, dustG, dustB, kelvin, rise);
            }

            @Override
            public void strip(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                              double shb, double svb, double sootB, double dustB, float albedoR, float albedoG, float albedoB, double kelvin,
                              double rise, double alongA, double alongB, double ageA, double ageB) {
                out.strip(ax, ay, az, sha, sva, sootA * k, dustA * k, bx, by, bz, shb, svb, sootB * k, dustB * k, albedoR, albedoG, albedoB, kelvin, rise,
                        alongA, alongB, ageA, ageB);
            }

            @Override
            public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, float dustR, float dustG,
                             float dustB, double kelvin, double rise) {
                out.blob(x, y, z, sh, sv, soot * k, dust * k, water, dustR, dustG, dustB, kelvin, rise);
            }
        };
    }
}
